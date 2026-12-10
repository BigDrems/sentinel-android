package com.makersphere.biomapleyte.data.remote

import com.makersphere.biomapleyte.data.account.AccountProblem
import com.makersphere.biomapleyte.data.account.toAccountError
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.NOTICE
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.connectionLost
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.dnsTimeout
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.envelope
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.offline
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.profile
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.respond
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A1 hand-check fix 1: a slow DNS lookup on a working network is not "No connection", and only
 * a GET whose connection broke is retried, once. Never a POST.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NetworkFailureTest {

    // ---- Sorting the exceptions HttpURLConnection throws ----

    @Test
    fun dnsFailure_fast_isNoNetwork_slow_isDnsFailed() {
        val dns = UnknownHostException("Unable to resolve host \"api.test\": No address associated with hostname")
        assertEquals(NetworkFailure.NoNetwork, classifyNetworkFailure(dns, elapsedMs = 20))
        // The SM-A176B case: the lookup timed out after about 6 s with Wi-Fi working.
        assertEquals(NetworkFailure.DnsFailed, classifyNetworkFailure(dns, elapsedMs = 6_011))
        assertEquals(NetworkFailure.DnsFailed, classifyNetworkFailure(dns, elapsedMs = FAST_DNS_FAILURE_MS))
    }

    @Test
    fun unreachableNetwork_isNoNetwork() {
        assertEquals(NetworkFailure.NoNetwork, classifyNetworkFailure(NoRouteToHostException("No route to host"), 5))
        assertEquals(NetworkFailure.NoNetwork, classifyNetworkFailure(ConnectException("failed to connect: connect failed: ENETUNREACH (Network is unreachable)"), 5))
    }

    @Test
    fun timeouts_areTimedOut_notNoNetwork() {
        assertEquals(NetworkFailure.TimedOut, classifyNetworkFailure(SocketTimeoutException("failed to connect after 10000ms"), 10_000))
        assertEquals(NetworkFailure.TimedOut, classifyNetworkFailure(SocketTimeoutException("timeout"), 15_000))
    }

    @Test
    fun brokenConnections_areConnectionLost_alsoInsideTls() {
        listOf<IOException>(
            SocketException("Software caused connection abort"),
            SocketException("Connection reset"),
            SocketException("Broken pipe"),
            EOFException(),
            IOException("unexpected end of stream on Connection{api.test:443}"),
            SSLException("Read error: ssl=0x7b: I/O error during system call, Software caused connection abort"),
            SSLException("TLS failed", SocketException("recvfrom failed: ECONNRESET (Connection reset by peer)")),
        ).forEach { assertEquals(it.toString(), NetworkFailure.ConnectionLost, classifyNetworkFailure(it, 300)) }
    }

    @Test
    fun anythingElse_isOther() {
        assertEquals(NetworkFailure.Other, classifyNetworkFailure(ConnectException("ECONNREFUSED (Connection refused)"), 40))
        assertEquals(NetworkFailure.Other, classifyNetworkFailure(SSLException("Handshake failed"), 40))
    }

    @Test
    fun alreadySorted_keepsItsKind() {
        assertEquals(NetworkFailure.DnsFailed, classifyNetworkFailure(NetworkFailureException(NetworkFailure.DnsFailed), 0))
    }

    // ---- The retry rule ----

    private val pauses = mutableListOf<Long>()

    private fun retrying(vararg answers: () -> HttpResponse): Pair<FakeTransport, RetryGetOnceTransport> {
        val fake = FakeTransport()
        fake.on("GET", "/v1/me", *answers)
        fake.on("POST", "/v1/me/consent", *answers)
        return fake to RetryGetOnceTransport(fake) { pauses += it }
    }

    @Test
    fun aGetWhoseConnectionBroke_isRetriedOnce_andSucceeds() {
        val (fake, transport) = retrying(connectionLost(), respond(200, "ok"))

        val response = transport.execute(HttpRequest("GET", "https://api.test/v1/me"))

        assertEquals(200, response.status)
        assertEquals(2, fake.count("GET", "/v1/me"))
    }

    @Test
    fun aGet_isRetriedAtMostOnce() {
        val (fake, transport) = retrying(connectionLost(), connectionLost(), respond(200, "ok"))

        expectFailure(NetworkFailure.ConnectionLost) { transport.execute(HttpRequest("GET", "https://api.test/v1/me")) }
        assertEquals(2, fake.count("GET", "/v1/me"))
    }

    @Test
    fun aPost_isNeverRetried_evenWhenItsConnectionBroke() {
        val (fake, transport) = retrying(connectionLost(), respond(200, "ok"))

        expectFailure(NetworkFailure.ConnectionLost) {
            transport.execute(HttpRequest("POST", "https://api.test/v1/me/consent", body = "{}"))
        }
        assertEquals(1, fake.count("POST", "/v1/me/consent"))
    }

    @Test
    fun aGetWithASlowDnsLookup_waitsAbout2s_andRetriesOnce_butAPostNever() {
        val (fake, transport) = retrying(dnsTimeout(), respond(200, "ok"))

        assertEquals(200, transport.execute(HttpRequest("GET", "https://api.test/v1/me")).status)
        assertEquals(2, fake.count("GET", "/v1/me"))
        assertEquals(listOf(DNS_RETRY_DELAY_MS), pauses)
        assertEquals(2_000L, DNS_RETRY_DELAY_MS)

        val (postFake, postTransport) = retrying(dnsTimeout(), respond(200, "ok"))
        expectFailure(NetworkFailure.DnsFailed) {
            postTransport.execute(HttpRequest("POST", "https://api.test/v1/me/consent", body = "{}"))
        }
        assertEquals(1, postFake.count("POST", "/v1/me/consent"))
        assertEquals("no extra wait for a POST", 1, pauses.size)
    }

    @Test
    fun timeoutsAndNoNetwork_areNotRetried() {
        for (answer in listOf(offline(), { throw NetworkFailureException(NetworkFailure.TimedOut) })) {
            val (fake, transport) = retrying(answer, respond(200, "ok"))
            runCatching { transport.execute(HttpRequest("GET", "https://api.test/v1/me")) }
            assertEquals(1, fake.count("GET", "/v1/me"))
        }
    }

    @Test
    fun recordConsent_isSentExactlyOnce_whenItsConnectionBreaks() = runBlocking {
        val fake = FakeTransport().apply { on("POST", "/v1/me/consent", connectionLost(), respond(200, envelope(profile(consentCurrent = true, acceptedVersion = "1.0"), "CONSENT_RECORDED"))) }
        val api = SentinelApi("https://api.test", RetryGetOnceTransport(fake), Dispatchers.Unconfined)

        val result = api.recordConsent("t", ConsentRequest("392269ae-8923-4a41-9e93-8ede1a7f8ef9", "Maria", AttributionPreference.Anonymous))

        assertEquals(ApiResult.NetworkError(NetworkFailure.ConnectionLost), result)
        assertEquals(1, fake.count("POST", "/v1/me/consent"))
    }

    @Test
    fun theNoticeGet_survivesABrokenKeptAliveConnection() = runBlocking {
        val fake = FakeTransport().apply { on("GET", "/v1/privacy-notice", connectionLost(), respond(200, envelope(NOTICE, "PRIVACY_NOTICE_OK"))) }
        val api = SentinelApi("https://api.test", RetryGetOnceTransport(fake), Dispatchers.Unconfined)

        assertTrue(api.getPrivacyNotice() is ApiResult.Success)
    }

    // ---- What the user is told ----

    @Test
    fun onlyNoNetwork_isWordedAsOffline() {
        assertEquals(AccountProblem.Offline, ApiResult.NetworkError(NetworkFailure.NoNetwork).toAccountError().problem)
        listOf(NetworkFailure.DnsFailed, NetworkFailure.TimedOut, NetworkFailure.ConnectionLost, NetworkFailure.Other).forEach {
            assertEquals(it.name, AccountProblem.Unreachable, ApiResult.NetworkError(it).toAccountError().problem)
        }
    }

    private fun expectFailure(kind: NetworkFailure, block: () -> Unit) {
        try {
            block()
            fail("expected $kind")
        } catch (e: NetworkFailureException) {
            assertEquals(kind, e.failure)
        }
    }
}
