package com.makersphere.biomapleyte.data.remote

import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.NOTICE
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.envelope
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.offline
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.profile
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The API envelope and the three A1 calls (acceptance A1-6): exact requests, every answer the
 * API can give, and answers it shouldn't give, without crashing. Robolectric supplies org.json.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SentinelApiTest {

    private val transport = FakeTransport()
    private val api = SentinelApi("https://api.test", transport, Dispatchers.Unconfined)
    private val consent = ConsentRequest("392269ae-8923-4a41-9e93-8ede1a7f8ef9", "Maria", AttributionPreference.Anonymous)

    // ---- Envelope ----

    @Test
    fun envelope_success_readsDataAndOpCode() {
        val result = parseEnvelope(200, envelope(NOTICE, "PRIVACY_NOTICE_OK"), SentinelApi::parsePrivacyNotice)
        assertEquals(ApiResult.Success(PrivacyNotice("392269ae-8923-4a41-9e93-8ede1a7f8ef9", "1.0", "/privacy", "2026-10-31T16:00:00+00:00"), "PRIVACY_NOTICE_OK"), result)
    }

    @Test
    fun envelope_error_keepsStatusOpCodeAndMessage() {
        val result = parseEnvelope(409, envelope(null, "CONFLICT", "Conflict."), SentinelApi::parsePrivacyNotice)
        assertEquals(ApiResult.Failure(409, "CONFLICT", "Conflict."), result)
    }

    @Test
    fun envelope_unknownOpCode_isAFailureNotACrash() {
        val result = parseEnvelope(418, envelope(null, "SOMETHING_NEW"), SentinelApi::parsePrivacyNotice)
        assertEquals(ApiResult.Failure(418, "SOMETHING_NEW", "Server message."), result)
    }

    @Test
    fun envelope_htmlGatewayPage_isAFailureWithoutOpCode() {
        val result = parseEnvelope(504, "<html><body>Gateway Timeout</body></html>", SentinelApi::parsePrivacyNotice)
        assertEquals(ApiResult.Failure(504, null, null), result)
    }

    @Test
    fun envelope_successWithoutFeedbackOrWithWrongShape_isMalformed() {
        assertEquals(ApiResult.Malformed(200), parseEnvelope(200, "not json", SentinelApi::parsePrivacyNotice))
        assertEquals(ApiResult.Malformed(200), parseEnvelope(200, """{"data":null}""", SentinelApi::parsePrivacyNotice))
        assertEquals(ApiResult.Malformed(200), parseEnvelope(200, envelope("""{"uuid":5}""", "X"), SentinelApi::parsePrivacyNotice))
        assertEquals(ApiResult.Malformed(200), parseEnvelope(200, envelope("""{"displayName":"A"}""", "PROFILE_OK"), SentinelApi::parseUserProfile))
    }

    // ---- Requests ----

    @Test
    fun privacyNotice_isPublic_noAuthorizationHeader() = runBlocking {
        transport.on("GET", "/v1/privacy-notice", respond(200, envelope(NOTICE, "PRIVACY_NOTICE_OK")))

        val result = api.getPrivacyNotice()

        assertTrue(result is ApiResult.Success)
        assertFalse(transport.requests.single().headers.containsKey("Authorization"))
    }

    @Test
    fun getMe_sendsTheBearerToken_andReadsTheProfile() = runBlocking {
        transport.on("GET", "/v1/me", respond(200, envelope(profile(consentCurrent = true, acceptedVersion = "1.0"), "PROFILE_OK")))

        val result = api.getMe("access-1") as ApiResult.Success

        assertEquals("Bearer access-1", transport.requests.single().headers["Authorization"])
        assertEquals("Maria", result.data.displayName)
        assertEquals(AttributionPreference.DisplayName, result.data.attributionPreference)
        assertTrue(result.data.consentCurrent)
        assertFalse(result.data.isFirstConsent)
    }

    @Test
    fun recordConsent_sendsExactlyTheFiveApiFields() = runBlocking {
        transport.on("POST", "/v1/me/consent", respond(200, envelope(profile(consentCurrent = true, acceptedVersion = "1.0"), "CONSENT_RECORDED")))

        api.recordConsent("access-1", consent)

        val request = transport.requests.single()
        assertEquals("POST", request.method)
        assertEquals("https://api.test/v1/me/consent", request.url)
        assertEquals("Bearer access-1", request.headers["Authorization"])
        assertEquals("application/json", request.headers["Content-Type"])
        val body = JSONObject(request.body!!)
        assertEquals(setOf("privacyNoticeUuid", "acceptPrivacyNotice", "acceptLicense", "displayName", "attributionPreference"), body.keys().asSequence().toSet())
        assertEquals("392269ae-8923-4a41-9e93-8ede1a7f8ef9", body.getString("privacyNoticeUuid"))
        assertEquals(true, body.getBoolean("acceptPrivacyNotice"))
        assertEquals(true, body.getBoolean("acceptLicense"))
        assertEquals("Maria", body.getString("displayName"))
        assertEquals("anonymous", body.getString("attributionPreference"))
    }

    @Test
    fun everyApiAnswer_isSortedByStatusAndOpCode() = runBlocking {
        val cases = listOf(
            Triple(400, "VALIDATION_ERROR", ApiResult.Failure(400, "VALIDATION_ERROR", "Server message.")),
            Triple(401, "AUTH_REQUIRED", ApiResult.Failure(401, "AUTH_REQUIRED", "Server message.")),
            Triple(409, "CONFLICT", ApiResult.Failure(409, "CONFLICT", "Server message.")),
            Triple(503, "SERVICE_UNAVAILABLE", ApiResult.Failure(503, "SERVICE_UNAVAILABLE", "Server message.")),
            Triple(503, "DATABASE_UNAVAILABLE", ApiResult.Failure(503, "DATABASE_UNAVAILABLE", "Server message.")),
            Triple(503, "AUTH_NOT_CONFIGURED", ApiResult.Failure(503, "AUTH_NOT_CONFIGURED", "Server message.")),
            Triple(500, "INTERNAL_ERROR", ApiResult.Failure(500, "INTERNAL_ERROR", "Server message.")),
        )
        for ((status, opCode, expected) in cases) {
            val fake = FakeTransport().apply { on("POST", "/v1/me/consent", respond(status, envelope(null, opCode))) }
            assertEquals(opCode, expected, SentinelApi("https://api.test", fake, Dispatchers.Unconfined).recordConsent("t", consent))
        }
    }

    @Test
    fun noConnection_isNetworkError() = runBlocking {
        transport.on("GET", "/v1/me", offline())
        assertEquals(ApiResult.NetworkError(NetworkFailure.NoNetwork), api.getMe("t"))
    }

    @Test
    fun unknownAttributionPreference_readsAsNull_notACrash() {
        val user = SentinelApi.parseUserProfile(JSONObject(profile(attribution = "something_else")))
        assertNull(user.attributionPreference)
    }

    @Test
    fun toString_neverShowsNamesOrTokens() {
        val user = SentinelApi.parseUserProfile(JSONObject(profile(name = "Maria Clara")))
        assertFalse(user.toString().contains("Maria"))
        assertFalse(consent.toString().contains("Maria"))
        val request = HttpRequest("GET", "https://api.test/v1/me", mapOf("Authorization" to "Bearer secret-token"))
        assertFalse(request.toString().contains("secret-token"))
    }

    // ---- Privacy Notice link ----

    @Test
    fun noticeUrl_relativeIsJoinedToTheWebApp() {
        assertEquals("https://biomap-leyte.vercel.app/privacy", SentinelApi.resolveNoticeUrl("/privacy", "https://biomap-leyte.vercel.app"))
        assertEquals("https://biomap-leyte.vercel.app/privacy", SentinelApi.resolveNoticeUrl("privacy", "https://biomap-leyte.vercel.app/"))
    }

    @Test
    fun noticeUrl_absoluteHttpsIsKept_othersAreRefused() {
        assertEquals("https://example.org/p", SentinelApi.resolveNoticeUrl("https://example.org/p", ""))
        assertNull(SentinelApi.resolveNoticeUrl("http://example.org/p", "https://web.test"))
        assertNull(SentinelApi.resolveNoticeUrl("javascript:alert(1)", "https://web.test"))
        assertNull(SentinelApi.resolveNoticeUrl("//evil.test/p", "https://web.test"))
        assertNull(SentinelApi.resolveNoticeUrl("/privacy", ""))
    }
}
