package com.makersphere.biomapleyte.data.auth

import com.makersphere.biomapleyte.data.account.TestAccount
import com.makersphere.biomapleyte.data.remote.ApiResult
import com.makersphere.biomapleyte.data.remote.FakeTransport
import com.makersphere.biomapleyte.data.remote.NetworkFailure
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.envelope
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.offline
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.profile
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.respond
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.tokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The session rules (acceptance A1-4, A1-5): refresh before expiry, one refresh and one retry
 * on 401, a second 401 signs out, a dead network never does, and only one refresh at a time.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthRepositoryTest {

    private var harness: TestAccount? = null

    @After
    fun tearDown() {
        harness?.close()
    }

    private fun harness(stored: StoredSession? = TestAccount.freshSession()) =
        TestAccount(stored).also { harness = it }

    private val refreshRoute = "/auth/v1/token?grant_type=refresh_token"

    @Test
    fun signIn_keepsTheSessionEncrypted_andMarksSignedIn() = runBlocking {
        val h = harness(stored = null)
        assertEquals(AuthState.SignedOut, h.auth.state.value)
        h.transport.on("POST", "/auth/v1/token?grant_type=id_token", respond(200, tokens("access-9", "refresh-9", expiresIn = 3600)))

        assertEquals(SignInResult.Success, h.auth.signInWithIdToken("id", "nonce"))

        assertEquals(AuthState.SignedIn, h.auth.state.value)
        assertTrue(h.store.hasSession())
        val raw = org.robolectric.RuntimeEnvironment.getApplication()
            .getSharedPreferences(SessionStore.FILE, 0).all.values.joinToString()
        assertFalse("tokens are not stored in plain text", raw.contains("access-9") || raw.contains("refresh-9"))
        // Expiry counted from this phone's clock when the answer came.
        assertEquals(h.now + 3_600_000L, h.store.read()!!.expiresAtMillis)
    }

    @Test
    fun signIn_rejectedOrOffline_staysSignedOut() = runBlocking {
        val h = harness(stored = null)
        h.transport.on("POST", "/auth/v1/token?grant_type=id_token", respond(400, "{}"), offline())
        assertEquals(SignInResult.Rejected, h.auth.signInWithIdToken("id", "n"))
        assertEquals(SignInResult.NoNetwork, h.auth.signInWithIdToken("id", "n"))
        assertEquals(AuthState.SignedOut, h.auth.state.value)
        assertFalse(h.store.hasSession())
    }

    @Test
    fun aFreshToken_isUsedAsIs() = runBlocking {
        val h = harness()
        assertEquals("access-1", (h.auth.accessToken() as TokenResult.Token).value)
        assertEquals(0, h.transport.count("POST", refreshRoute))
    }

    @Test
    fun aTokenAboutToExpire_isRefreshedFirst_once() = runBlocking {
        val h = harness()
        h.transport.on("POST", refreshRoute, respond(200, tokens("access-2", "refresh-2")))
        h.now = TestAccount.freshSession().expiresAtMillis - 30_000L // inside the 60 s margin

        assertEquals("access-2", (h.auth.accessToken() as TokenResult.Token).value)
        assertEquals("access-2", (h.auth.accessToken() as TokenResult.Token).value)
        assertEquals(1, h.transport.count("POST", refreshRoute))
        assertEquals("refresh-2", h.store.read()!!.refreshToken) // rotated token kept
    }

    @Test
    fun unauthorized_refreshesOnce_andRetriesOnce() = runBlocking {
        val h = harness()
        h.transport.on("POST", refreshRoute, respond(200, tokens("access-2", "refresh-2")))
        h.transport.on("GET", "/v1/me", respond(401, envelope(null, "AUTH_REQUIRED")), respond(200, envelope(profile(), "PROFILE_OK")))

        val result = h.account.refreshProfile()

        assertTrue(result is ApiResult.Success)
        assertEquals(1, h.transport.count("POST", refreshRoute))
        val tokensSent = h.transport.requests.filter { it.url.endsWith("/v1/me") }.map { it.headers["Authorization"] }
        assertEquals(listOf("Bearer access-1", "Bearer access-2"), tokensSent)
        assertEquals(AuthState.SignedIn, h.auth.state.value)
    }

    @Test
    fun aSecond401_endsTheSession() = runBlocking {
        val h = harness()
        h.transport.on("POST", refreshRoute, respond(200, tokens("access-2", "refresh-2")))
        h.transport.on("GET", "/v1/me", respond(401, envelope(null, "AUTH_REQUIRED")))

        val result = h.account.refreshProfile()

        assertEquals(401, (result as ApiResult.Failure).httpStatus)
        assertEquals(2, h.transport.count("GET", "/v1/me"))
        assertEquals(AuthState.SignedOut, h.auth.state.value)
        assertTrue(h.auth.sessionEnded.value)
        assertFalse(h.store.hasSession())
    }

    @Test
    fun aRefusedRefreshToken_endsTheSession() = runBlocking {
        val h = harness()
        h.transport.on("POST", refreshRoute, respond(400, """{"error":"invalid_grant"}"""))
        h.now = TestAccount.freshSession().expiresAtMillis + 1

        assertEquals(TokenResult.SignedOut, h.auth.accessToken())
        assertEquals(AuthState.SignedOut, h.auth.state.value)
        assertTrue(h.auth.sessionEnded.value)
    }

    @Test
    fun offlineDuringRefresh_keepsTheSession() = runBlocking {
        val h = harness()
        h.transport.on("POST", refreshRoute, offline())
        h.now = TestAccount.freshSession().expiresAtMillis + 1

        assertEquals(TokenResult.NetworkError(NetworkFailure.NoNetwork), h.auth.accessToken())
        assertEquals(ApiResult.NetworkError(NetworkFailure.NoNetwork), h.auth.authorized { ApiResult.Success(1, "X") })
        assertEquals(AuthState.SignedIn, h.auth.state.value)
        assertFalse(h.auth.sessionEnded.value)
        assertTrue(h.store.hasSession())
    }

    @Test
    fun fiveCallsAtOnce_shareOneRefresh() = runBlocking {
        // A slow transport on real threads, so the five calls really overlap.
        val slow = FakeTransport(delayMs = 50)
        val h = TestAccount(TestAccount.freshSession(), slow, Dispatchers.IO).also { harness = it }
        slow.on("POST", refreshRoute, respond(200, tokens("access-2", "refresh-2")))
        h.now = TestAccount.freshSession().expiresAtMillis + 1

        val results = List(5) { async(Dispatchers.Default) { h.auth.accessToken() } }.awaitAll()

        assertEquals(1, slow.count("POST", refreshRoute))
        assertTrue(results.all { (it as TokenResult.Token).value == "access-2" })
    }

    @Test
    fun signOut_forgetsTheSession_tellsSupabase_andClearsGoogle_butIsNotSessionEnded() = runBlocking {
        val h = harness()
        h.transport.on("POST", "/auth/v1/logout?scope=local", offline()) // best effort: still signed out
        h.transport.on("GET", "/v1/me", respond(200, envelope(profile(), "PROFILE_OK")))
        h.account.refreshProfile()

        h.account.signOut()

        assertEquals(AuthState.SignedOut, h.auth.state.value)
        assertFalse(h.auth.sessionEnded.value)
        assertFalse(h.store.hasSession())
        assertEquals(1, h.transport.count("POST", "/auth/v1/logout?scope=local"))
        assertEquals(1, h.googleCleared)
        assertNull(h.account.needsConsent)
    }

    @Test
    fun signedOut_apiCallsAreNotSent() = runBlocking {
        val h = harness(stored = null)
        val result = h.account.refreshProfile()
        assertEquals(401, (result as ApiResult.Failure).httpStatus)
        assertTrue(h.transport.requests.isEmpty())
    }

    @Test
    fun anUnreadableStoredSession_meansSignedOut_notACrash() = runBlocking {
        val h = harness()
        h.cipher.failDecrypt = true

        assertEquals(TokenResult.SignedOut, h.auth.accessToken())
        assertEquals(AuthState.SignedOut, h.auth.state.value)
        assertFalse(h.store.hasSession())
    }

    @Test
    fun storedSession_toStringHidesTokens() {
        assertFalse(TestAccount.freshSession().toString().contains("access-1"))
        assertFalse(TestAccount.freshSession().toString().contains("refresh-1"))
    }
}
