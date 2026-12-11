package com.makersphere.biomapleyte.data.observations

import com.makersphere.biomapleyte.data.account.ConsentStatusProvider
import com.makersphere.biomapleyte.data.auth.ApiAuthorizer
import com.makersphere.biomapleyte.data.local.DraftMedia
import com.makersphere.biomapleyte.data.local.DraftObservation
import com.makersphere.biomapleyte.data.local.DraftWithMedia
import com.makersphere.biomapleyte.data.local.WildlifeCategory
import com.makersphere.biomapleyte.data.remote.ApiResult
import com.makersphere.biomapleyte.data.remote.FakeTransport
import com.makersphere.biomapleyte.data.remote.SentinelApi
import com.makersphere.biomapleyte.data.remote.StorageUploadResult
import com.makersphere.biomapleyte.data.remote.StorageUploadTransport
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ObservationRepositorySyncTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val observationId = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"
    private val serverMediaId = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"
    private val time = Instant.parse("2026-12-04T08:00:00Z")
    private val observationResponse = """{
        "id":"$observationId","status":"pending","taxon":null,"claimedName":null,
        "claimedScientificName":null,"wildlifeCategory":"bird","observedOn":"2026-12-04",
        "observedAt":"2026-12-04T08:00:00Z","exactLocation":{"latitude":10.5,"longitude":124.5},
        "locationAccuracyM":null,"isSensitive":false,"isClaimed":false,"fieldNotes":"",
        "description":null,"habitatNotes":null,"behaviorNotes":null,"reviewReason":null,
        "aiAnalysis":null,"thumbnailUrl":null,"photoUrls":[],"mediaIds":["$serverMediaId"],
        "submittedAt":null,"statusChangedAt":null
    }"""

    @Test
    fun submitUploadsThenCompletesMediaBeforePostingStableClientUuid() = runBlocking {
        val transport = FakeTransport().apply {
            on("GET", "/v1/me/observations/$observationId", FakeTransport.respond(404, FakeTransport.envelope(null, "NOT_FOUND")))
            on(
                "POST",
                "/v1/uploads",
                FakeTransport.respond(
                    201,
                    FakeTransport.envelope(
                        """{"mediaId":"$serverMediaId","uploadUrl":"https://storage.test/upload?token=redacted","storagePath":"observations/$serverMediaId","expiresAt":"2026-12-05T00:00:00Z"}""",
                        "UPLOAD_URL_ISSUED",
                    ),
                ),
            )
            on(
                "POST",
                "/v1/uploads/$serverMediaId/complete",
                FakeTransport.respond(
                    200,
                    FakeTransport.envelope(
                        """{"mediaId":"$serverMediaId","storagePath":"observations/$serverMediaId","fileType":"image/jpeg","fileSize":900,"exifStrippedAt":"2026-12-04T08:01:00Z"}""",
                        "UPLOAD_COMPLETED",
                    ),
                ),
            )
            on("POST", "/v1/observations", FakeTransport.respond(201, FakeTransport.envelope(observationResponse, "OBSERVATION_SUBMITTED")))
        }
        val storage = FakeStorage()
        val repository = repository(transport, storage)
        val draft = draftWithPhoto()

        val result = repository.syncDraft(draft) { File(temporary.root, it.localPath) }

        assertTrue(result is DraftSyncResult.Synced)
        assertEquals(1, storage.uploads.size)
        assertEquals(
            listOf(
                "GET /v1/me/observations/$observationId",
                "POST /v1/uploads",
                "POST /v1/uploads/$serverMediaId/complete",
                "POST /v1/observations",
            ),
            transport.requests.map { "${it.method} ${it.url.substringAfter("api.test")}" },
        )
        val submitted = JSONObject(transport.requests.last().body!!)
        assertEquals(observationId, submitted.getString("clientUuid"))
        assertEquals(serverMediaId, submitted.getJSONArray("mediaIds").getString(0))
        assertEquals("Bearer access-token", transport.requests.last().headers["Authorization"])
    }

    @Test
    fun idempotentReplayIsConfirmedBeforeAnyNewUpload() = runBlocking {
        val transport = FakeTransport().apply {
            on("GET", "/v1/me/observations/$observationId", FakeTransport.respond(200, FakeTransport.envelope(observationResponse, "OBSERVATION_OK")))
        }
        val storage = FakeStorage()

        val result = repository(transport, storage).syncDraft(draftWithPhoto()) { File("unused") }

        assertTrue(result is DraftSyncResult.Synced)
        assertTrue(storage.uploads.isEmpty())
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun missingConsentStopsBeforeNetworkOrStorageWrites() = runBlocking {
        val transport = FakeTransport()
        val storage = FakeStorage()

        val result = repository(transport, storage, consentCurrent = false)
            .syncDraft(draftWithPhoto()) { File("unused") }

        assertEquals(DraftSyncResult.ConsentRequired, result)
        assertTrue(transport.requests.isEmpty())
        assertTrue(storage.uploads.isEmpty())
    }

    @Test
    fun incompleteUploadNeverSubmitsObservationAndIsRetryable() = runBlocking {
        val transport = FakeTransport().apply {
            on("GET", "/v1/me/observations/$observationId", FakeTransport.respond(404, FakeTransport.envelope(null, "NOT_FOUND")))
            on(
                "POST",
                "/v1/uploads",
                FakeTransport.respond(
                    201,
                    FakeTransport.envelope(
                        """{"mediaId":"$serverMediaId","uploadUrl":"https://storage.test/upload?token=redacted","storagePath":"observations/$serverMediaId","expiresAt":"2026-12-05T00:00:00Z"}""",
                        "UPLOAD_URL_ISSUED",
                    ),
                ),
            )
            on(
                "POST",
                "/v1/uploads/$serverMediaId/complete",
                FakeTransport.respond(409, FakeTransport.envelope(null, "MEDIA_NOT_READY")),
            )
        }

        val result = repository(transport, FakeStorage()).syncDraft(draftWithPhoto()) { File(temporary.root, it.localPath) }

        assertTrue(result is DraftSyncResult.Retryable)
        assertFalse(transport.requests.any { it.method == "POST" && it.url.endsWith("/v1/observations") })
    }

    @Test
    fun networkFailureDoesNotLookLikeSuccessfulSync() = runBlocking {
        val transport = FakeTransport().apply {
            on("GET", "/v1/me/observations/$observationId", FakeTransport.offline())
        }

        val result = repository(transport, FakeStorage()).syncDraft(draftWithPhoto()) { File("unused") }

        assertTrue(result is DraftSyncResult.Retryable)
        assertEquals(1, transport.requests.size)
    }

    private fun repository(
        transport: FakeTransport,
        storage: FakeStorage,
        consentCurrent: Boolean = true,
    ) = ObservationRepository(
        auth = FakeAuthorizer(),
        account = FakeConsent(consentCurrent),
        api = SentinelApi("https://api.test", transport, Dispatchers.Unconfined),
        storage = storage,
        now = { time },
    )

    private fun draftWithPhoto(): DraftWithMedia {
        val photo = File(temporary.root, "photo.jpg").apply { writeBytes(ByteArray(900)) }
        val observation = DraftObservation(
            uuid = observationId,
            wildlifeCategory = WildlifeCategory.Bird,
            observedAt = time,
            latitude = 10.5,
            longitude = 124.5,
            createdAt = time,
            updatedAt = time,
        )
        val media = DraftMedia("local-photo", observationId, "photo.jpg", fileSize = photo.length(), createdAt = time)
        return DraftWithMedia(observation, listOf(media))
    }

    private class FakeAuthorizer : ApiAuthorizer {
        override fun hasSession() = true
        override suspend fun <T> authorized(call: suspend (accessToken: String) -> ApiResult<T>): ApiResult<T> =
            call("access-token")
    }

    private class FakeConsent(private val current: Boolean) : ConsentStatusProvider {
        override suspend fun currentConsent(): ApiResult<Boolean> =
            ApiResult.Success(current, "PROFILE_OK")
    }

    private class FakeStorage : StorageUploadTransport {
        val uploads = mutableListOf<String>()
        override suspend fun put(uploadUrl: String, file: File, fileType: String): StorageUploadResult {
            uploads += fileType
            return StorageUploadResult.Uploaded
        }
    }
}
