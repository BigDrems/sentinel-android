package com.makersphere.biomapleyte.data.auth

import com.makersphere.biomapleyte.data.remote.HttpRequest
import com.makersphere.biomapleyte.data.remote.HttpTransport
import com.makersphere.biomapleyte.data.remote.NetworkFailure
import com.makersphere.biomapleyte.data.remote.classifyNetworkFailure
import com.makersphere.biomapleyte.data.remote.requireString
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** A Supabase session as Supabase sends it. [toString] never shows the tokens. */
class AuthTokens(val accessToken: String, val refreshToken: String, val expiresInSeconds: Long) {
    override fun toString() = "AuthTokens(expiresInSeconds=$expiresInSeconds)"
}

/** The result of one Supabase Auth call. */
sealed interface AuthCallResult {
    data class Success(val tokens: AuthTokens) : AuthCallResult

    /** Supabase said no (4xx): a bad or reused token, a nonce mismatch, a client-ID mismatch. Not retried. */
    data class Rejected(val httpStatus: Int) : AuthCallResult

    /** No answer at all; [failure] says why. The session is kept. */
    data class NetworkError(val failure: NetworkFailure) : AuthCallResult

    /** Supabase answered 5xx: try again later. The session is kept. */
    data object ServerUnavailable : AuthCallResult

    /** A 2xx this app can't read. */
    data object Malformed : AuthCallResult
}

/**
 * The three Supabase Auth (GoTrue) calls the app needs, over plain HTTPS. This is what the
 * Supabase SDKs call "signInWithIdToken": `POST /auth/v1/token?grant_type=id_token`.
 *
 * Only `/auth/v1` is called. The app never reads or writes Supabase tables (`/rest/v1`):
 * the BioMap Leyte API is the only way to the data (skills 01, hard boundaries).
 * The publishable key goes in the `apikey` header only; it is not a user token.
 */
class SupabaseAuthClient(
    supabaseUrl: String,
    private val publishableKey: String,
    private val transport: HttpTransport,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val authUrl = "${supabaseUrl.trimEnd('/')}/auth/v1"

    /**
     * Exchanges a Google ID token for a Supabase session. The first sign-in also creates the
     * account (and the database trigger creates its profile row). [rawNonce] is the nonce
     * before hashing: Google got its SHA-256, Supabase checks that they match.
     */
    suspend fun signInWithIdToken(idToken: String, rawNonce: String): AuthCallResult = tokenCall(
        grantType = "id_token",
        body = JSONObject().put("provider", "google").put("id_token", idToken).put("nonce", rawNonce),
    )

    /** A new access token. Supabase rotates refresh tokens: the old one stops working after this. */
    suspend fun refresh(refreshToken: String): AuthCallResult =
        tokenCall(grantType = "refresh_token", body = JSONObject().put("refresh_token", refreshToken))

    /** Ends this session on the server (this phone only). Best effort: false if it couldn't. */
    suspend fun signOut(accessToken: String): Boolean = withContext(io) {
        try {
            val headers = baseHeaders() + ("Authorization" to "Bearer $accessToken")
            transport.execute(HttpRequest("POST", "$authUrl/logout?scope=local", headers)).status in 200..299
        } catch (_: IOException) {
            false
        }
    }

    private suspend fun tokenCall(grantType: String, body: JSONObject): AuthCallResult = withContext(io) {
        val response = try {
            transport.execute(HttpRequest("POST", "$authUrl/token?grant_type=$grantType", baseHeaders(), body.toString()))
        } catch (e: IOException) {
            return@withContext AuthCallResult.NetworkError(classifyNetworkFailure(e, elapsedMs = 0))
        }
        when (response.status) {
            in 200..299 -> parseTokens(response.body)
            in 400..499 -> AuthCallResult.Rejected(response.status)
            else -> AuthCallResult.ServerUnavailable // 5xx: Supabase is having trouble; keep the session
        }
    }

    private fun baseHeaders() = mapOf(
        "apikey" to publishableKey,
        "Content-Type" to "application/json",
        "Accept" to "application/json",
    )

    private fun parseTokens(body: String): AuthCallResult = try {
        val json = JSONObject(body)
        val expiresIn = json.optLong("expires_in", 0L)
        if (expiresIn <= 0L) {
            AuthCallResult.Malformed
        } else {
            AuthCallResult.Success(AuthTokens(json.requireString("access_token"), json.requireString("refresh_token"), expiresIn))
        }
    } catch (_: JSONException) {
        AuthCallResult.Malformed
    }
}
