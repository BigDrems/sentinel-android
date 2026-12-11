package com.makersphere.biomapleyte.data.auth

import com.makersphere.biomapleyte.data.remote.ApiResult
import com.makersphere.biomapleyte.data.remote.NetworkFailure
import com.makersphere.biomapleyte.data.remote.OpCodes
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Whether someone is signed in on this phone. */
enum class AuthState { SignedOut, SignedIn }

/**
 * The result of exchanging a Google ID token for a session. [NoNetwork]: truly offline;
 * [Unreachable]: the network is up but Supabase couldn't be reached or answered 5xx.
 */
enum class SignInResult { Success, Rejected, NoNetwork, Unreachable, Malformed, StorageFailed }

/** An access token to send to the API, or why there is none. */
sealed interface TokenResult {
    class Token(val value: String) : TokenResult {
        override fun toString() = "Token(hidden)"
    }

    /** Nobody is signed in (or the session just ended). */
    data object SignedOut : TokenResult

    /** The token needed refreshing and Supabase couldn't be reached ([failure] says why). Still signed in. */
    data class NetworkError(val failure: NetworkFailure) : TokenResult
}

interface ApiAuthorizer {
    fun hasSession(): Boolean
    suspend fun <T> authorized(call: suspend (accessToken: String) -> ApiResult<T>): ApiResult<T>
}

/**
 * The one place that owns the signed-in session (A1). Everything else asks it for a token.
 *
 * - The session is kept encrypted by [SessionStore] and survives restarts.
 * - The access token (about 1 hour) is refreshed 60 s before it expires. Expiry is counted from
 *   Supabase's `expires_in` and this phone's clock when the answer arrived, so a phone whose
 *   clock is wrong still refreshes on time.
 * - Supabase rotates refresh tokens: two refreshes at once would make the second fail. A [Mutex]
 *   makes sure only one runs.
 * - A failed network never signs anyone out. Only Supabase refusing the refresh token, or the
 *   API refusing a freshly refreshed token, ends the session ([sessionEnded]).
 */
class AuthRepository(
    private val store: SessionStore,
    private val client: SupabaseAuthClient,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Long = System::currentTimeMillis,
) : ApiAuthorizer {
    private val mutex = Mutex()

    // The decrypted session, once read. Only touched while holding [mutex].
    private var cached: StoredSession? = null

    private val _state = MutableStateFlow(if (store.hasSession()) AuthState.SignedIn else AuthState.SignedOut)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    private val _sessionEnded = MutableStateFlow(false)

    /** True when the session ended on its own (not by "Sign out"), so the app can say "sign in again". */
    val sessionEnded: StateFlow<Boolean> = _sessionEnded.asStateFlow()

    override fun hasSession(): Boolean = _state.value == AuthState.SignedIn

    /** Exchanges Google's ID token for a Supabase session and keeps it. The ID token itself is not kept. */
    suspend fun signInWithIdToken(idToken: String, rawNonce: String): SignInResult =
        when (val result = client.signInWithIdToken(idToken, rawNonce)) {
            is AuthCallResult.Success -> mutex.withLock {
                val session = result.tokens.toStored()
                if (!withContext(io) { store.write(session) }) return SignInResult.StorageFailed
                cached = session
                _sessionEnded.value = false
                _state.value = AuthState.SignedIn
                SignInResult.Success
            }
            is AuthCallResult.Rejected -> SignInResult.Rejected
            is AuthCallResult.NetworkError ->
                if (result.failure == NetworkFailure.NoNetwork) SignInResult.NoNetwork else SignInResult.Unreachable
            AuthCallResult.ServerUnavailable -> SignInResult.Unreachable
            AuthCallResult.Malformed -> SignInResult.Malformed
        }

    /** A valid access token, refreshing it first if it is about to expire. */
    suspend fun accessToken(): TokenResult = mutex.withLock {
        val session = loadLocked() ?: return TokenResult.SignedOut
        if (session.expiresAtMillis - REFRESH_MARGIN_MS > now()) TokenResult.Token(session.accessToken) else refreshLocked(session)
    }

    /**
     * Runs one API call with the access token (acceptance A1-5). On 401 it refreshes once and
     * retries once; a second 401 ends the session. Signed out → a synthetic 401 AUTH_REQUIRED.
     */
    override suspend fun <T> authorized(call: suspend (accessToken: String) -> ApiResult<T>): ApiResult<T> {
        val token = when (val first = accessToken()) {
            is TokenResult.Token -> first.value
            TokenResult.SignedOut -> return SIGNED_OUT
            is TokenResult.NetworkError -> return ApiResult.NetworkError(first.failure)
        }
        val firstTry = call(token)
        if (!firstTry.isUnauthorized()) return firstTry

        val retryToken = when (val refreshed = refreshAfterRejection(token)) {
            is TokenResult.Token -> refreshed.value
            TokenResult.SignedOut -> return firstTry
            is TokenResult.NetworkError -> return ApiResult.NetworkError(refreshed.failure)
        }
        val secondTry = call(retryToken)
        if (secondTry.isUnauthorized()) mutex.withLock { endLocked() }
        return secondTry
    }

    /**
     * "Sign out": forgets the session on this phone first, then tells Supabase (best effort; a
     * failure there doesn't bring the session back). Drafts are not touched.
     */
    suspend fun signOut() {
        val session = mutex.withLock {
            val current = cached ?: withContext(io) { store.read() }
            withContext(io) { store.clear() }
            cached = null
            _sessionEnded.value = false
            _state.value = AuthState.SignedOut
            current
        }
        session?.let { client.signOut(it.accessToken) }
    }

    private suspend fun refreshAfterRejection(rejected: String): TokenResult = mutex.withLock {
        val session = loadLocked() ?: return TokenResult.SignedOut
        // Another call may have refreshed while this one waited: use its token.
        if (session.accessToken != rejected) TokenResult.Token(session.accessToken) else refreshLocked(session)
    }

    private suspend fun loadLocked(): StoredSession? {
        cached?.let { return it }
        val session = withContext(io) { store.read() }
        if (session == null) _state.value = AuthState.SignedOut
        cached = session
        return session
    }

    private suspend fun refreshLocked(session: StoredSession): TokenResult =
        when (val result = client.refresh(session.refreshToken)) {
            is AuthCallResult.Success -> {
                val renewed = result.tokens.toStored()
                // If the phone can't save it, the session still works until the app closes.
                withContext(io) { store.write(renewed) }
                cached = renewed
                TokenResult.Token(renewed.accessToken)
            }
            is AuthCallResult.Rejected -> {
                endLocked()
                TokenResult.SignedOut
            }
            is AuthCallResult.NetworkError -> TokenResult.NetworkError(result.failure)
            AuthCallResult.ServerUnavailable, AuthCallResult.Malformed -> TokenResult.NetworkError(NetworkFailure.Other)
        }

    private suspend fun endLocked() {
        withContext(io) { store.clear() }
        cached = null
        _sessionEnded.value = true
        _state.value = AuthState.SignedOut
    }

    private fun AuthTokens.toStored() = StoredSession(accessToken, refreshToken, now() + expiresInSeconds * 1_000)

    private fun ApiResult<*>.isUnauthorized() = this is ApiResult.Failure && httpStatus == 401

    companion object {
        /** Refresh this long before the access token expires. */
        const val REFRESH_MARGIN_MS = 60_000L

        /** What an API call "returns" when nobody is signed in. */
        val SIGNED_OUT = ApiResult.Failure(401, OpCodes.AUTH_REQUIRED, null)
    }
}
