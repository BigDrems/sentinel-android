package com.makersphere.biomapleyte.data.remote

import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The Privacy Notice in effect (`GET /v1/privacy-notice`). [url] may be relative, such as "/privacy". */
data class PrivacyNotice(val uuid: String, val version: String, val url: String, val effectiveAt: String)

data class ExactLocation(val latitude: Double, val longitude: Double) {
    override fun toString() = "ExactLocation(hidden)"
}

data class TaxonSummary(val id: String, val commonName: String, val scientificName: String?)

/** The owner-only API projection; exact coordinates are intentionally hidden from toString(). */
data class ContributorObservation(
    val id: String,
    val status: String,
    val taxon: TaxonSummary?,
    val claimedName: String?,
    val claimedScientificName: String?,
    val wildlifeCategory: String,
    val observedAt: String,
    val exactLocation: ExactLocation,
    val locationAccuracyM: Double?,
    val isSensitive: Boolean,
    val isClaimed: Boolean,
    val fieldNotes: String,
    val habitatNotes: String?,
    val behaviorNotes: String?,
    val reviewReason: String?,
    val photoUrls: List<String>,
    val mediaIds: List<String>,
) {
    override fun toString() = "ContributorObservation(id=$id, status=$status, other fields hidden)"
}

data class UploadTicket(val mediaId: String, val uploadUrl: String, val expiresAt: String) {
    override fun toString() = "UploadTicket(mediaId=$mediaId, expiresAt=$expiresAt)"
}

data class UploadedMedia(
    val mediaId: String,
    val fileType: String,
    val fileSize: Long,
    val storagePath: String,
    val exifStrippedAt: String,
)

data class ObservationWithdrawal(val id: String, val status: String)

data class NewObservation(
    val clientUuid: String,
    val wildlifeCategory: String,
    val observedAt: String,
    val exactLocation: ExactLocation,
    val locationAccuracyM: Float?,
    val isSensitive: Boolean,
    val claimedName: String?,
    val claimedScientificName: String?,
    val fieldNotes: String?,
    val habitatNotes: String?,
    val behaviorNotes: String?,
    val mediaIds: List<String>,
) {
    override fun toString() = "NewObservation(clientUuid=$clientUuid, other fields hidden)"
}

data class ObservationUpdate(
    val wildlifeCategory: String,
    val exactLocation: ExactLocation,
    val locationAccuracyM: Double?,
    val isSensitive: Boolean,
    val fieldNotes: String?,
    val habitatNotes: String?,
    val behaviorNotes: String?,
    val taxonId: String?,
    val claimedName: String?,
    val claimedScientificName: String?,
    val mediaIds: List<String>? = null,
) {
    override fun toString() = "ObservationUpdate(hidden)"
}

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

    suspend fun createUpload(accessToken: String, fileType: String, fileSize: Long): ApiResult<UploadTicket> =
        call(
            HttpRequest(
                "POST",
                "$baseUrl/v1/uploads",
                jsonHeaders(accessToken),
                JSONObject().put("fileType", fileType).put("fileSize", fileSize).toString(),
            ),
            ::parseUploadTicket,
        )

    suspend fun completeUpload(accessToken: String, mediaId: String): ApiResult<UploadedMedia> =
        call(
            HttpRequest("POST", "$baseUrl/v1/uploads/$mediaId/complete", jsonHeaders(accessToken)),
            ::parseUploadedMedia,
        )

    suspend fun submitObservation(accessToken: String, observation: NewObservation): ApiResult<ContributorObservation> =
        call(
            HttpRequest("POST", "$baseUrl/v1/observations", jsonHeaders(accessToken), newObservationBody(observation)),
            ::parseContributorObservation,
        )

    suspend fun listMyObservations(
        accessToken: String,
        limit: Int = 100,
        offset: Int = 0,
    ): ApiResult<List<ContributorObservation>> =
        callArray(
            HttpRequest("GET", "$baseUrl/v1/me/observations?limit=$limit&offset=$offset", jsonHeaders(accessToken)),
            ::parseContributorObservations,
        )

    suspend fun getMyObservation(accessToken: String, observationId: String): ApiResult<ContributorObservation> =
        call(
            HttpRequest("GET", "$baseUrl/v1/me/observations/$observationId", jsonHeaders(accessToken)),
            ::parseContributorObservation,
        )

    suspend fun updateMyObservation(
        accessToken: String,
        observationId: String,
        update: ObservationUpdate,
    ): ApiResult<ContributorObservation> =
        call(
            HttpRequest(
                "PATCH",
                "$baseUrl/v1/me/observations/$observationId",
                jsonHeaders(accessToken),
                observationUpdateBody(update),
            ),
            ::parseContributorObservation,
        )

    suspend fun withdrawMyObservation(accessToken: String, observationId: String): ApiResult<ObservationWithdrawal> =
        call(
            HttpRequest("POST", "$baseUrl/v1/observations/$observationId/withdraw", jsonHeaders(accessToken)),
            ::parseObservationWithdrawal,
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

    private suspend fun <T> callArray(request: HttpRequest, parse: (JSONArray) -> T): ApiResult<T> =
        withContext(io) {
            try {
                val response = transport.execute(request)
                parseArrayEnvelope(response.status, response.body, parse)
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

        fun newObservationBody(observation: NewObservation): String = JSONObject()
            .put("clientUuid", observation.clientUuid)
            .put("wildlifeCategory", observation.wildlifeCategory)
            .put("observedAt", observation.observedAt)
            .put("exactLocation", locationBody(observation.exactLocation))
            .put("locationAccuracyM", observation.locationAccuracyM ?: JSONObject.NULL)
            .put("isSensitive", observation.isSensitive)
            .put("claimedName", observation.claimedName ?: JSONObject.NULL)
            .put("claimedScientificName", observation.claimedScientificName ?: JSONObject.NULL)
            .put("fieldNotes", observation.fieldNotes ?: JSONObject.NULL)
            .put("habitatNotes", observation.habitatNotes ?: JSONObject.NULL)
            .put("behaviorNotes", observation.behaviorNotes ?: JSONObject.NULL)
            .put("mediaIds", JSONArray(observation.mediaIds))
            .toString()

        fun observationUpdateBody(update: ObservationUpdate): String {
            val body = JSONObject()
                .put("wildlifeCategory", update.wildlifeCategory)
                .put("exactLocation", locationBody(update.exactLocation))
                .put("locationAccuracyM", update.locationAccuracyM ?: JSONObject.NULL)
                .put("isSensitive", update.isSensitive)
                .put("fieldNotes", update.fieldNotes ?: JSONObject.NULL)
                .put("habitatNotes", update.habitatNotes ?: JSONObject.NULL)
                .put("behaviorNotes", update.behaviorNotes ?: JSONObject.NULL)
                .put("taxonId", update.taxonId ?: JSONObject.NULL)
                .put("claimedName", update.claimedName ?: JSONObject.NULL)
                .put("claimedScientificName", update.claimedScientificName ?: JSONObject.NULL)
            update.mediaIds?.let { body.put("mediaIds", JSONArray(it)) }
            return body.toString()
        }

        fun parseUploadTicket(data: JSONObject) = UploadTicket(
            mediaId = data.requireString("mediaId"),
            uploadUrl = data.requireString("uploadUrl"),
            expiresAt = data.requireString("expiresAt"),
        )

        fun parseUploadedMedia(data: JSONObject) = UploadedMedia(
            mediaId = data.requireString("mediaId"),
            fileType = data.requireString("fileType"),
            fileSize = (data.opt("fileSize") as? Number)?.toLong()
                ?: throw JSONException("fileSize must be a number"),
            storagePath = data.requireString("storagePath"),
            exifStrippedAt = data.requireString("exifStrippedAt"),
        )

        fun parseContributorObservations(data: JSONArray): List<ContributorObservation> =
            (0 until data.length()).map { index ->
                val item = data.optJSONObject(index) ?: throw JSONException("observation must be an object")
                parseContributorObservation(item)
            }

        fun parseContributorObservation(data: JSONObject): ContributorObservation {
            val location = data.optJSONObject("exactLocation") ?: throw JSONException("exactLocation must be an object")
            val taxonJson = if (data.has("taxon") && !data.isNull("taxon")) {
                data.optJSONObject("taxon") ?: throw JSONException("taxon must be an object or null")
            } else null
            val mediaIdsJson = data.optJSONArray("mediaIds") ?: throw JSONException("mediaIds must be an array")
            val photoUrlsJson = data.optJSONArray("photoUrls") ?: throw JSONException("photoUrls must be an array")
            return ContributorObservation(
                id = data.requireString("id"),
                status = data.requireString("status"),
                taxon = taxonJson?.let {
                    TaxonSummary(it.requireString("id"), it.requireString("commonName"), it.stringOrNull("scientificName"))
                },
                claimedName = data.stringOrNull("claimedName"),
                claimedScientificName = data.stringOrNull("claimedScientificName"),
                wildlifeCategory = data.requireString("wildlifeCategory"),
                observedAt = data.requireString("observedAt"),
                exactLocation = ExactLocation(location.getDouble("latitude"), location.getDouble("longitude")),
                locationAccuracyM = data.nullableDouble("locationAccuracyM"),
                isSensitive = data.getBoolean("isSensitive"),
                isClaimed = data.getBoolean("isClaimed"),
                fieldNotes = data.optString("fieldNotes"),
                habitatNotes = data.stringOrNull("habitatNotes"),
                behaviorNotes = data.stringOrNull("behaviorNotes"),
                reviewReason = data.stringOrNull("reviewReason"),
                photoUrls = photoUrlsJson.stringList(),
                mediaIds = mediaIdsJson.stringList(),
            )
        }

        fun parseObservationWithdrawal(data: JSONObject) = ObservationWithdrawal(
            id = data.requireString("id"),
            status = data.requireString("status"),
        )

        private fun locationBody(location: ExactLocation) = JSONObject()
            .put("latitude", location.latitude)
            .put("longitude", location.longitude)

        private fun JSONObject.nullableDouble(key: String): Double? {
            if (!has(key) || isNull(key)) return null
            return (opt(key) as? Number)?.toDouble() ?: throw JSONException("$key must be a number or null")
        }

        private fun JSONArray.stringList(): List<String> = (0 until length()).map { index ->
            optString(index).takeIf { it.isNotEmpty() } ?: throw JSONException("array values must be non-empty strings")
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
