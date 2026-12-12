package com.makersphere.biomapleyte.data.observations

import com.makersphere.biomapleyte.data.account.ConsentStatusProvider
import com.makersphere.biomapleyte.data.auth.ApiAuthorizer
import com.makersphere.biomapleyte.data.local.DraftMedia
import com.makersphere.biomapleyte.data.local.DraftWithMedia
import com.makersphere.biomapleyte.data.remote.ApiResult
import com.makersphere.biomapleyte.data.remote.ContributorObservation
import com.makersphere.biomapleyte.data.remote.ExactLocation
import com.makersphere.biomapleyte.data.remote.NewObservation
import com.makersphere.biomapleyte.data.remote.NetworkFailure
import com.makersphere.biomapleyte.data.remote.ObservationUpdate
import com.makersphere.biomapleyte.data.remote.ObservationWithdrawal
import com.makersphere.biomapleyte.data.remote.OpCodes
import com.makersphere.biomapleyte.data.remote.SentinelApi
import com.makersphere.biomapleyte.data.remote.StorageUploadResult
import com.makersphere.biomapleyte.data.remote.StorageUploadTransport
import com.makersphere.biomapleyte.data.remote.UploadedMedia
import java.io.File
import java.time.Instant
import java.util.Locale

sealed interface DraftSyncResult {
    data class Synced(val observation: ContributorObservation) : DraftSyncResult
    data object AuthenticationRequired : DraftSyncResult
    data object ConsentRequired : DraftSyncResult
    data class Retryable(val message: String) : DraftSyncResult
    data class Rejected(val message: String) : DraftSyncResult
}

data class LocalPhoto(val file: File, val fileType: String) {
    override fun toString() = "LocalPhoto(fileType=$fileType, contents hidden)"
}

sealed interface PhotoUploadResult {
    data class Uploaded(val mediaIds: List<String>) : PhotoUploadResult
    data object AuthenticationRequired : PhotoUploadResult
    data object ConsentRequired : PhotoUploadResult
    data class Retryable(val message: String) : PhotoUploadResult
    data class Rejected(val message: String) : PhotoUploadResult
}

/** Authenticated Contributor lifecycle calls plus the signed-URL Storage upload path. */
class ObservationRepository(
    private val auth: ApiAuthorizer,
    private val account: ConsentStatusProvider,
    private val api: SentinelApi,
    private val storage: StorageUploadTransport,
    private val now: () -> Instant = Instant::now,
) {
    fun hasSession(): Boolean = auth.hasSession()

    suspend fun listMyObservations(limit: Int = PAGE_SIZE, offset: Int = 0): ApiResult<List<ContributorObservation>> =
        auth.authorized { token -> api.listMyObservations(token, limit, offset) }

    suspend fun getMyObservation(observationId: String): ApiResult<ContributorObservation> =
        auth.authorized { token -> api.getMyObservation(token, observationId) }

    suspend fun updateMyObservation(
        observationId: String,
        update: ObservationUpdate,
    ): ApiResult<ContributorObservation> {
        when (val consent = account.currentConsent()) {
            is ApiResult.Success -> if (!consent.data) {
                return ApiResult.Failure(403, OpCodes.CONSENT_REQUIRED, null)
            }
            else -> return consent.castFailure()
        }
        return auth.authorized { token -> api.updateMyObservation(token, observationId, update) }
    }

    suspend fun uploadReplacementPhotos(photos: List<LocalPhoto>): PhotoUploadResult {
        when (val consent = account.currentConsent()) {
            is ApiResult.Success -> if (!consent.data) return PhotoUploadResult.ConsentRequired
            else -> return consent.toPhotoFailure()
        }
        if (photos.size !in 1..MAX_OBSERVATION_MEDIA) {
            return PhotoUploadResult.Rejected("Choose between 1 and 5 photos.")
        }
        val mediaIds = mutableListOf<String>()
        for (photo in photos) {
            val size = photo.file.takeIf(File::isFile)?.length() ?: 0L
            if (size !in 1..MAX_PHOTO_BYTES || photo.fileType !in SUPPORTED_TYPES) {
                return PhotoUploadResult.Rejected("A selected photo is invalid or larger than 10 MB.")
            }
            when (val upload = uploadFile(photo.file, photo.fileType, size)) {
                is UploadResult.Ready -> mediaIds += upload.media.mediaId
                is UploadResult.Failed -> return upload.result.toPhotoFailure()
            }
        }
        return PhotoUploadResult.Uploaded(mediaIds)
    }

    /** Withdrawal is session-protected but intentionally remains available without current Consent. */
    suspend fun withdrawMyObservation(observationId: String): ApiResult<ObservationWithdrawal> =
        auth.authorized { token -> api.withdrawMyObservation(token, observationId) }

    suspend fun syncDraft(
        draft: DraftWithMedia,
        files: (DraftMedia) -> File,
    ): DraftSyncResult {
        when (val consent = account.currentConsent()) {
            is ApiResult.Success -> if (!consent.data) return DraftSyncResult.ConsentRequired
            is ApiResult.Failure -> return consent.toSyncFailure()
            is ApiResult.NetworkError -> return consent.toSyncFailure()
            is ApiResult.Malformed -> return DraftSyncResult.Retryable("The profile response could not be read.")
        }

        when (val existing = auth.authorized { token -> api.getMyObservation(token, draft.observation.uuid) }) {
            is ApiResult.Success -> return DraftSyncResult.Synced(existing.data)
            is ApiResult.Failure -> when {
                existing.httpStatus == 404 -> Unit
                else -> return existing.toSyncFailure()
            }
            is ApiResult.NetworkError -> return existing.toSyncFailure()
            is ApiResult.Malformed -> return DraftSyncResult.Retryable("The server response could not be read.")
        }

        if (draft.media.size !in 1..MAX_OBSERVATION_MEDIA) {
            return DraftSyncResult.Rejected("A submission must include between 1 and 5 photos.")
        }
        val mediaIds = mutableListOf<String>()
        for (media in draft.media) {
            val file = files(media)
            val actualSize = file.takeIf(File::isFile)?.length() ?: 0L
            if (actualSize !in 1..MAX_PHOTO_BYTES || media.fileType !in SUPPORTED_TYPES) {
                return DraftSyncResult.Rejected("A saved photo is missing, unsupported, or larger than 10 MB.")
            }
            when (val uploaded = uploadFile(file, media.fileType, actualSize)) {
                is UploadResult.Ready -> mediaIds += uploaded.media.mediaId
                is UploadResult.Failed -> return uploaded.result
            }
        }

        val observation = draft.observation
        val category = observation.wildlifeCategory
            ?: return DraftSyncResult.Rejected("Choose a wildlife category before syncing.")
        val latitude = observation.latitude
            ?: return DraftSyncResult.Rejected("Add a location before syncing.")
        val longitude = observation.longitude
            ?: return DraftSyncResult.Rejected("Add a location before syncing.")
        val payload = NewObservation(
            clientUuid = observation.uuid,
            wildlifeCategory = category.name.lowercase(Locale.US),
            observedAt = observation.observedAt.toString(),
            exactLocation = ExactLocation(latitude, longitude),
            locationAccuracyM = observation.locationAccuracyM,
            isSensitive = observation.isSensitive,
            claimedName = observation.claimedCommonName,
            claimedScientificName = observation.claimedScientificName,
            fieldNotes = observation.description,
            habitatNotes = observation.habitatNotes,
            behaviorNotes = observation.behaviorNotes,
            mediaIds = mediaIds,
        )
        return when (val submitted = auth.authorized { token -> api.submitObservation(token, payload) }) {
            is ApiResult.Success -> DraftSyncResult.Synced(submitted.data)
            is ApiResult.Failure -> submitted.toSyncFailure()
            is ApiResult.NetworkError -> submitted.toSyncFailure()
            is ApiResult.Malformed -> DraftSyncResult.Retryable("The server response could not be read.")
        }
    }

    private suspend fun uploadFile(file: File, fileType: String, fileSize: Long): UploadResult {
        val ticketResult = auth.authorized { token -> api.createUpload(token, fileType, fileSize) }
        val ticket = when (ticketResult) {
            is ApiResult.Success -> ticketResult.data
            is ApiResult.Failure -> return UploadResult.Failed(ticketResult.toSyncFailure())
            is ApiResult.NetworkError -> return UploadResult.Failed(ticketResult.toSyncFailure())
            is ApiResult.Malformed -> return UploadResult.Failed(
                DraftSyncResult.Retryable("The upload ticket response could not be read."),
            )
        }
        val expiresAt = try {
            Instant.parse(ticket.expiresAt)
        } catch (_: Exception) {
            return UploadResult.Failed(DraftSyncResult.Retryable("The upload ticket had an invalid expiry."))
        }
        if (!expiresAt.isAfter(now())) {
            return UploadResult.Failed(DraftSyncResult.Retryable("The upload ticket has expired."))
        }

        when (val put = storage.put(ticket.uploadUrl, file, fileType)) {
            StorageUploadResult.Uploaded -> Unit
            is StorageUploadResult.NetworkError -> return UploadResult.Failed(
                DraftSyncResult.Retryable("The photo upload was interrupted."),
            )
            is StorageUploadResult.Rejected -> return UploadResult.Failed(
                if (put.status == 408 || put.status == 429 || put.status >= 500) {
                    DraftSyncResult.Retryable("The photo upload could not be completed yet.")
                } else {
                    DraftSyncResult.Rejected("Storage rejected a photo upload (HTTP ${put.status}).")
                },
            )
            StorageUploadResult.InvalidFile -> return UploadResult.Failed(
                DraftSyncResult.Rejected("A saved photo is invalid or larger than 10 MB."),
            )
            StorageUploadResult.InvalidUrl -> return UploadResult.Failed(
                DraftSyncResult.Rejected("The server returned an invalid Storage upload address."),
            )
        }

        return when (val complete = auth.authorized { token -> api.completeUpload(token, ticket.mediaId) }) {
            is ApiResult.Success -> if (
                complete.data.mediaId == ticket.mediaId &&
                complete.data.fileType == fileType &&
                complete.data.fileSize in 1..MAX_PHOTO_BYTES &&
                complete.data.exifStrippedAt.isNotBlank()
            ) {
                UploadResult.Ready(complete.data)
            } else {
                UploadResult.Failed(DraftSyncResult.Rejected("The processed photo did not match its upload."))
            }
            is ApiResult.Failure -> UploadResult.Failed(
                if (complete.httpStatus == 409 && complete.opCode == OpCodes.MEDIA_NOT_READY) {
                    DraftSyncResult.Retryable("The uploaded photo is not ready yet.")
                } else {
                    complete.toSyncFailure()
                },
            )
            is ApiResult.NetworkError -> UploadResult.Failed(complete.toSyncFailure())
            is ApiResult.Malformed -> UploadResult.Failed(
                DraftSyncResult.Retryable("The photo processing response could not be read."),
            )
        }
    }

    private fun ApiResult.Failure.toSyncFailure(): DraftSyncResult = when {
        httpStatus == 401 -> DraftSyncResult.AuthenticationRequired
        httpStatus == 403 && opCode == OpCodes.CONSENT_REQUIRED -> DraftSyncResult.ConsentRequired
        httpStatus >= 500 || httpStatus == 408 || httpStatus == 429 ->
            DraftSyncResult.Retryable("The service is temporarily unavailable.")
        else -> DraftSyncResult.Rejected("The server rejected this submission (HTTP $httpStatus).")
    }

    private fun ApiResult.NetworkError.toSyncFailure(): DraftSyncResult =
        DraftSyncResult.Retryable(if (failure == NetworkFailure.NoNetwork) "Waiting for a network connection." else "The service could not be reached.")

    private fun ApiResult<*>.toPhotoFailure(): PhotoUploadResult = when (this) {
        is ApiResult.Failure -> when {
            httpStatus == 401 -> PhotoUploadResult.AuthenticationRequired
            httpStatus == 403 && opCode == OpCodes.CONSENT_REQUIRED -> PhotoUploadResult.ConsentRequired
            httpStatus >= 500 || httpStatus == 408 || httpStatus == 429 ->
                PhotoUploadResult.Retryable("The service is temporarily unavailable.")
            else -> PhotoUploadResult.Rejected("The server rejected the selected photos.")
        }
        is ApiResult.NetworkError -> PhotoUploadResult.Retryable("The service could not be reached.")
        is ApiResult.Malformed -> PhotoUploadResult.Retryable("The server response could not be read.")
        is ApiResult.Success -> error("A successful API response is not a photo-upload failure.")
    }

    private fun DraftSyncResult.toPhotoFailure(): PhotoUploadResult = when (this) {
        DraftSyncResult.AuthenticationRequired -> PhotoUploadResult.AuthenticationRequired
        DraftSyncResult.ConsentRequired -> PhotoUploadResult.ConsentRequired
        is DraftSyncResult.Retryable -> PhotoUploadResult.Retryable(message)
        is DraftSyncResult.Rejected -> PhotoUploadResult.Rejected(message)
        is DraftSyncResult.Synced -> error("A synced Draft is not a photo-upload failure.")
    }

    private fun ApiResult<*>.castFailure(): ApiResult<Nothing> = when (this) {
        is ApiResult.Failure -> this
        is ApiResult.NetworkError -> this
        is ApiResult.Malformed -> this
        is ApiResult.Success -> error("A successful profile cannot be cast to a failure.")
    }

    private sealed interface UploadResult {
        data class Ready(val media: UploadedMedia) : UploadResult
        data class Failed(val result: DraftSyncResult) : UploadResult
    }

    companion object {
        const val PAGE_SIZE = 100
        const val MAX_OBSERVATION_MEDIA = 5
        const val MAX_PHOTO_BYTES = 10L * 1024 * 1024
        val SUPPORTED_TYPES = setOf("image/jpeg", "image/png", "image/webp")
    }
}
