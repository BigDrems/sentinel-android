package com.makersphere.biomapleyte.data.auth

import com.makersphere.biomapleyte.data.remote.FakeTransport
import com.makersphere.biomapleyte.data.remote.NetworkFailure
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.offline
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.respond
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.tokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The three Supabase Auth calls: what is sent (and what never is), and how answers are sorted. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SupabaseAuthClientTest {

    private val transport = FakeTransport()
    private val client = SupabaseAuthClient("https://sb.test/", "sb_publishable_test", transport, Dispatchers.Unconfined)

    @Test
    fun idTokenSignIn_postsProviderTokenAndRawNonce_withTheKeyAsApikeyOnly() = runBlocking {
        transport.on("POST", "/auth/v1/token?grant_type=id_token", respond(200, tokens("access-1", "refresh-1")))

        val result = client.signInWithIdToken("google-id-token", "raw-nonce")

        val request = transport.requests.single()
        assertEquals("https://sb.test/auth/v1/token?grant_type=id_token", request.url)
        assertEquals("sb_publishable_test", request.headers["apikey"])
        assertFalse("the publishable key is not a user token", request.headers.containsKey("Authorization"))
        val body = JSONObject(request.body!!)
        assertEquals(setOf("provider", "id_token", "nonce"), body.keys().asSequence().toSet())
        assertEquals("google", body.getString("provider"))
        assertEquals("google-id-token", body.getString("id_token"))
        assertEquals("raw-nonce", body.getString("nonce"))
        val tokens = (result as AuthCallResult.Success).tokens
        assertEquals("access-1", tokens.accessToken)
        assertEquals("refresh-1", tokens.refreshToken)
        assertEquals(3600L, tokens.expiresInSeconds)
        assertFalse(tokens.toString().contains("access-1"))
    }

    @Test
    fun refresh_postsTheRefreshToken() = runBlocking {
        transport.on("POST", "/auth/v1/token?grant_type=refresh_token", respond(200, tokens("access-2", "refresh-2")))

        val result = client.refresh("refresh-1")

        assertEquals("refresh-1", JSONObject(transport.requests.single().body!!).getString("refresh_token"))
        assertEquals("access-2", (result as AuthCallResult.Success).tokens.accessToken)
    }

    @Test
    fun answers_areSorted_4xxRejected_5xxUnavailable_offlineIsNoNetwork() = runBlocking {
        transport.on(
            "POST", "/auth/v1/token?grant_type=refresh_token",
            respond(400, """{"error":"invalid_grant"}"""),
            respond(503, "Service Unavailable"),
            offline(),
            respond(200, """{"access_token":"a"}"""),
        )
        assertEquals(AuthCallResult.Rejected(400), client.refresh("r"))
        assertEquals(AuthCallResult.ServerUnavailable, client.refresh("r"))
        assertEquals(AuthCallResult.NetworkError(NetworkFailure.NoNetwork), client.refresh("r"))
        assertEquals(AuthCallResult.Malformed, client.refresh("r"))
    }

    @Test
    fun signOut_sendsTheUserToken_andIsBestEffort() = runBlocking {
        transport.on("POST", "/auth/v1/logout?scope=local", respond(204, ""), offline())

        assertTrue(client.signOut("access-1"))
        assertEquals("Bearer access-1", transport.requests.single().headers["Authorization"])
        assertFalse(client.signOut("access-1"))
    }

    @Test
    fun neverCallsTheDatabaseDirectly() = runBlocking {
        transport.on("POST", "/auth/v1/token?grant_type=id_token", respond(200, tokens("a", "r")))
        transport.on("POST", "/auth/v1/token?grant_type=refresh_token", respond(200, tokens("a", "r")))
        transport.on("POST", "/auth/v1/logout?scope=local", respond(204, ""))
        client.signInWithIdToken("t", "n")
        client.refresh("r")
        client.signOut("a")
        assertTrue(transport.requests.all { it.url.startsWith("https://sb.test/auth/v1/") })
    }
}
