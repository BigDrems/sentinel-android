package com.makersphere.biomapleyte.data.remote

import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** The Privacy Notice in effect (`GET /v1/privacy-notice`). [url] may be relative, such as "/privacy". */
data class PrivacyNotice(val uuid: String, val version: String, val url: String, val effectiveAt: String)

/** How approved Observations credit the Contributor. [wire] is the API value. */
enum class AttributionPreference(val wire: String) {
    DisplayName("display_name"),
    Anonymous("anonymous"),
    ;

    companion object {
        /** Null for a value this app doesn't know, instead of crashing. */
        fun fromWire(value: String?): AttributionPreference? = entries.firstOrNull { it.wire == value }
    }
}

/**
 * The signed-in user's profile (`UserProfile` in the API contract). No email: the API never
 * returns one. [toString] hides the name, so a log line can't carry it.
 */
data class UserProfile(
    val displayName: String,
    val role: String,
    val attributionPreference: AttributionPreference?,
    /** The Privacy Notice version the user accepted; null if they never gave Consent. */
    val consentPolicyVersion: String?,
    val consentRecordedAt: String?,
    /** False until Consent is given, and again whenever a new Privacy Notice takes effect. */
    val consentCurrent: Boolean,
) {
    /** True when the user has never given Consent (as opposed to renewing it). */
    val isFirstConsent: Boolean get() = consentPolicyVersion == null

    override fun toString() = "UserProfile(role=$role, consentCurrent=$consentCurrent)"
}

/** The body of `POST /v1/me/consent`. Both acceptances are always true: the screen can't send without them. */
data class ConsentRequest(
    val privacyNoticeUuid: String,
    val displayName: String,
    val attributionPreference: AttributionPreference,
) {
    override fun toString() = "ConsentRequest(notice=$privacyNoticeUuid)"
}

/**
 * The BioMap Leyte API calls the app makes for sign-in and Consent (sentinel-api `app.py`,
 * `sentinel_api/profile.py`). Field names match the API exactly; the API refuses unknown fields.
 *
 * @param baseUrl AppConfig.apiBaseUrl (`biomap.apiBaseUrl`), no trailing slash
 * @param io where the blocking HTTP call runs; Dispatchers.Unconfined in tests
 */
class SentinelApi(
    private val baseUrl: String,
    private val transport: HttpTransport,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Public: no sign-in needed. 503 SERVICE_UNAVAILABLE when no Privacy Notice is in effect. */
    suspend fun getPrivacyNotice(): ApiResult<PrivacyNotice> =
        call(HttpRequest("GET", "$baseUrl/v1/privacy-notice", jsonHeaders(null)), ::parsePrivacyNotice)

    /** The profile and Consent state. Needs a session, never current Consent. */
    suspend fun getMe(accessToken: String): ApiResult<UserProfile> =
        call(HttpRequest("GET", "$baseUrl/v1/me", jsonHeaders(accessToken)), ::parseUserProfile)

    /** Gives or renews Consent. 409 CONFLICT when [request] names a notice that is no longer current. */
    suspend fun recordConsent(accessToken: String, request: ConsentRequest): ApiResult<UserProfile> =
        call(
            HttpRequest("POST", "$baseUrl/v1/me/consent", jsonHeaders(accessToken), consentBody(request)),
            ::parseUserProfile,
        )

    private suspend fun <T> call(request: HttpRequest, parse: (JSONObject) -> T): ApiResult<T> =
        withContext(io) {
            try {
                val response = transport.execute(request)
                parseEnvelope(response.status, response.body, parse)
            } catch (e: IOException) {
                ApiResult.NetworkError(classifyNetworkFailure(e, elapsedMs = 0))
            }
        }

    private fun jsonHeaders(accessToken: String?): Map<String, String> = buildMap {
        put("Accept", "application/json")
        put("Content-Type", "application/json")
        if (accessToken != null) put("Authorization", "Bearer $accessToken")
    }

    companion object {
        private val SCHEME = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")

        /** Exactly the five fields `POST /v1/me/consent` accepts; the server sets both times itself. */
        fun consentBody(request: ConsentRequest): String = JSONObject()
            .put("privacyNoticeUuid", request.privacyNoticeUuid)
            .put("acceptPrivacyNotice", true)
            .put("acceptLicense", true)
            .put("displayName", request.displayName)
            .put("attributionPreference", request.attributionPreference.wire)
            .toString()

        fun parsePrivacyNotice(data: JSONObject) = PrivacyNotice(
            uuid = data.requireString("uuid"),
            version = data.requireString("version"),
            url = data.requireString("url"),
            effectiveAt = data.stringOrNull("effectiveAt").orEmpty(),
        )

        fun parseUserProfile(data: JSONObject): UserProfile {
            if (!data.has("consentCurrent") || data.opt("consentCurrent") !is Boolean) {
                throw JSONException("consentCurrent must be a boolean")
            }
            return UserProfile(
                displayName = data.requireString("displayName"),
                role = data.stringOrNull("role").orEmpty(),
                attributionPreference = AttributionPreference.fromWire(data.stringOrNull("attributionPreference")),
                consentPolicyVersion = data.stringOrNull("consentPolicyVersion"),
                consentRecordedAt = data.stringOrNull("consentRecordedAt"),
                consentCurrent = data.getBoolean("consentCurrent"),
            )
        }

        /**
         * The address to open for the Privacy Notice. The API returns "/privacy" because
         * PUBLIC_WEB_BASE_URL isn't set on it, so a relative URL is joined to [webBaseUrl].
         * Null when there is nothing safe to open (no web base URL, or not https).
         */
        fun resolveNoticeUrl(url: String, webBaseUrl: String): String? {
            val trimmed = url.trim()
            if (trimmed.startsWith("https://")) return trimmed
            // Any other scheme (http:, javascript:, intent:…) or a host-relative "//host" is refused.
            if (trimmed.isEmpty() || trimmed.startsWith("//") || SCHEME.containsMatchIn(trimmed)) return null
            val base = webBaseUrl.trimEnd('/')
            if (!base.startsWith("https://")) return null
            return if (trimmed.startsWith("/")) "$base$trimmed" else "$base/$trimmed"
        }
    }
}
