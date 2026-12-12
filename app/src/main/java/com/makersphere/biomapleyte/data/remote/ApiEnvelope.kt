package com.makersphere.biomapleyte.data.remote

import org.json.JSONException
import org.json.JSONArray
import org.json.JSONObject

/**
 * What one call to the BioMap Leyte API gave back. Every API answer is an envelope
 * `{"data": …, "feedback": {"opCode": "…", "message": "…"}}` (sentinel-api CLAUDE.md, "API rules").
 * The app branches on the op code, never on the message text.
 */
sealed interface ApiResult<out T> {
    /** 2xx with readable data. */
    data class Success<T>(val data: T, val opCode: String) : ApiResult<T>

    /**
     * The server answered with an error. [opCode]/[message] are null when the answer was not an
     * envelope, for example an HTML gateway page when Vercel times out.
     */
    data class Failure(val httpStatus: Int, val opCode: String?, val message: String?) : ApiResult<Nothing>

    /** No answer at all. [failure] says why; only [NetworkFailure.NoNetwork] means "offline". */
    data class NetworkError(val failure: NetworkFailure) : ApiResult<Nothing>

    /** A 2xx whose body this app can't read (wrong shape). Not retried automatically. */
    data class Malformed(val httpStatus: Int) : ApiResult<Nothing>
}

/**
 * The op codes this app acts on (sentinel_api/operation_codes.py, lockstep set 04 #6).
 * Any other code is shown with the server's message, or a general message, and never crashes.
 */
object OpCodes {
    const val PRIVACY_NOTICE_OK = "PRIVACY_NOTICE_OK"
    const val PROFILE_OK = "PROFILE_OK"
    const val CONSENT_RECORDED = "CONSENT_RECORDED"
    const val AUTH_REQUIRED = "AUTH_REQUIRED"
    const val AUTH_NOT_CONFIGURED = "AUTH_NOT_CONFIGURED"
    const val CONFLICT = "CONFLICT"
    const val SERVICE_UNAVAILABLE = "SERVICE_UNAVAILABLE"
    const val DATABASE_UNAVAILABLE = "DATABASE_UNAVAILABLE"
    const val VALIDATION_ERROR = "VALIDATION_ERROR"
    const val CONSENT_REQUIRED = "CONSENT_REQUIRED"
    const val MEDIA_NOT_READY = "MEDIA_NOT_READY"
}

/**
 * Reads an API answer. Never throws: anything unexpected becomes [ApiResult.Malformed] or a
 * [ApiResult.Failure] without an op code (acceptance A1-6).
 *
 * @param parseData reads the `data` object of a 2xx answer; may throw [JSONException] for a wrong shape.
 */
fun <T> parseEnvelope(status: Int, body: String, parseData: (JSONObject) -> T): ApiResult<T> {
    val json = try {
        JSONObject(body)
    } catch (_: JSONException) {
        null
    }
    val feedback = json?.optJSONObject("feedback")
    val opCode = feedback?.stringOrNull("opCode")
    val message = feedback?.stringOrNull("message")
    if (status !in 200..299) return ApiResult.Failure(status, opCode, message)

    val data = json?.optJSONObject("data") ?: return ApiResult.Malformed(status)
    return try {
        ApiResult.Success(parseData(data), opCode.orEmpty())
    } catch (_: JSONException) {
        ApiResult.Malformed(status)
    }
}

/** Reads an API envelope whose `data` value is an array. */
fun <T> parseArrayEnvelope(status: Int, body: String, parseData: (JSONArray) -> T): ApiResult<T> {
    val json = try {
        JSONObject(body)
    } catch (_: JSONException) {
        null
    }
    val feedback = json?.optJSONObject("feedback")
    val opCode = feedback?.stringOrNull("opCode")
    val message = feedback?.stringOrNull("message")
    if (status !in 200..299) return ApiResult.Failure(status, opCode, message)

    val data = json?.optJSONArray("data") ?: return ApiResult.Malformed(status)
    return try {
        ApiResult.Success(parseData(data), opCode.orEmpty())
    } catch (_: JSONException) {
        ApiResult.Malformed(status)
    }
}

/** The string at [key], or null when it is missing, JSON null, or not a string. */
fun JSONObject.stringOrNull(key: String): String? =
    if (has(key) && !isNull(key)) opt(key) as? String else null

/** The string at [key]; throws [JSONException] when it is missing or not a string. */
fun JSONObject.requireString(key: String): String =
    stringOrNull(key) ?: throw JSONException("$key must be a string")
