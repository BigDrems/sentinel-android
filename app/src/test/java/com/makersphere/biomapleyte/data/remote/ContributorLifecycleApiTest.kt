package com.makersphere.biomapleyte.data.remote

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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ContributorLifecycleApiTest {
    private val id = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"
    private val mediaId = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"
    private val observation = """{
        "id":"$id","status":"pending","taxon":null,"claimedName":"Bird",
        "claimedScientificName":null,"wildlifeCategory":"bird","observedOn":"2026-12-04",
        "observedAt":"2026-12-04T08:00:00Z","exactLocation":{"latitude":10.5,"longitude":124.5},
        "locationAccuracyM":8,"isSensitive":false,"isClaimed":false,"fieldNotes":"Near river",
        "description":"Near river","habitatNotes":null,"behaviorNotes":null,"reviewReason":null,
        "aiAnalysis":null,"thumbnailUrl":null,"photoUrls":[],"mediaIds":["$mediaId"],
        "submittedAt":null,"statusChangedAt":null
    }"""

    @Test
    fun uploadContractIssuesThenCompletesTheServerMintedMediaId() = runBlocking {
        val transport = FakeTransport().apply {
            on(
                "POST",
                "/v1/uploads",
                FakeTransport.respond(
                    201,
                    FakeTransport.envelope(
                        """{"mediaId":"$mediaId","uploadUrl":"https://storage.test/signed?token=hidden","storagePath":"observations/$mediaId","expiresAt":"2026-12-05T00:00:00Z"}""",
                        "UPLOAD_URL_ISSUED",
                    ),
                ),
            )
            on(
                "POST",
                "/v1/uploads/$mediaId/complete",
                FakeTransport.respond(
                    200,
                    FakeTransport.envelope(
                        """{"mediaId":"$mediaId","storagePath":"observations/$mediaId","fileType":"image/jpeg","fileSize":1200,"exifStrippedAt":"2026-12-04T08:01:00Z"}""",
                        "UPLOAD_COMPLETED",
                    ),
                ),
            )
        }
        val api = SentinelApi("https://api.test", transport, Dispatchers.Unconfined)

        val ticket = api.createUpload("token", "image/jpeg", 1500).let { (it as ApiResult.Success).data }
        val completed = api.completeUpload("token", ticket.mediaId).let { (it as ApiResult.Success).data }

        assertEquals(mediaId, ticket.mediaId)
        assertEquals("image/jpeg", completed.fileType)
        assertEquals(1200L, completed.fileSize)
        assertEquals("Bearer token", transport.requests[0].headers["Authorization"])
        val requestBody = JSONObject(transport.requests[0].body!!)
        assertEquals("image/jpeg", requestBody.getString("fileType"))
        assertEquals(1500L, requestBody.getLong("fileSize"))
        assertEquals("/v1/uploads/$mediaId/complete", transport.requests[1].url.substringAfter("api.test"))
    }

    @Test
    fun submissionUsesStableClientUuidAndAcceptedWireFieldNames() = runBlocking {
        val transport = FakeTransport().apply {
            on("POST", "/v1/observations", FakeTransport.respond(201, FakeTransport.envelope(observation, "OBSERVATION_SUBMITTED")))
        }
        val api = SentinelApi("https://api.test", transport, Dispatchers.Unconfined)
        val body = NewObservation(
            clientUuid = id,
            wildlifeCategory = "bird",
            observedAt = "2026-12-04T08:00:00Z",
            exactLocation = ExactLocation(10.5, 124.5),
            locationAccuracyM = 8f,
            isSensitive = false,
            claimedName = "Bird",
            claimedScientificName = null,
            fieldNotes = "Near river",
            habitatNotes = null,
            behaviorNotes = null,
            mediaIds = listOf(mediaId),
        )

        val result = api.submitObservation("token", body) as ApiResult.Success
        val json = JSONObject(transport.requests.single().body!!)

        assertEquals(id, result.data.id)
        assertEquals(id, json.getString("clientUuid"))
        assertEquals(listOf(mediaId), json.getJSONArray("mediaIds").let { listOf(it.getString(0)) })
        assertTrue(json.has("observedAt"))
        assertFalse(json.has("observedOn"))
        assertEquals(10.5, json.getJSONObject("exactLocation").getDouble("latitude"), 0.0)
    }

    @Test
    fun ownListAndDetailUseOwnerScopedRoutesAndParseArrayEnvelope() = runBlocking {
        val transport = FakeTransport().apply {
            on("GET", "/v1/me/observations?limit=100&offset=0", FakeTransport.respond(200, FakeTransport.envelope("[$observation]", "OBSERVATIONS_LISTED")))
            on("GET", "/v1/me/observations/$id", FakeTransport.respond(200, FakeTransport.envelope(observation, "OBSERVATION_OK")))
        }
        val api = SentinelApi("https://api.test", transport, Dispatchers.Unconfined)

        val listed = api.listMyObservations("token") as ApiResult.Success
        val detail = api.getMyObservation("token", id) as ApiResult.Success

        assertEquals(id, listed.data.single().id)
        assertEquals(10.5, detail.data.exactLocation.latitude, 0.0)
        assertTrue(transport.requests.all { it.headers["Authorization"] == "Bearer token" })
    }

    @Test
    fun needsChangesEditAndPreClaimWithdrawalUseTheirDistinctContracts() = runBlocking {
        val transport = FakeTransport().apply {
            on("PATCH", "/v1/me/observations/$id", FakeTransport.respond(200, FakeTransport.envelope(observation, "OBSERVATION_UPDATED")))
            on("POST", "/v1/observations/$id/withdraw", FakeTransport.respond(200, FakeTransport.envelope("""{"id":"$id","status":"withdrawn"}""", "OBSERVATION_WITHDRAWN")))
        }
        val api = SentinelApi("https://api.test", transport, Dispatchers.Unconfined)
        val update = ObservationUpdate(
            wildlifeCategory = "bird",
            exactLocation = ExactLocation(10.5, 124.5),
            locationAccuracyM = 8.0,
            isSensitive = false,
            fieldNotes = "Corrected notes",
            habitatNotes = null,
            behaviorNotes = null,
            taxonId = null,
            claimedName = "Bird",
            claimedScientificName = null,
        )

        api.updateMyObservation("token", id, update)
        val withdrawal = api.withdrawMyObservation("token", id) as ApiResult.Success
        val patch = transport.requests.first()

        assertEquals("PATCH", patch.method)
        assertEquals("/v1/me/observations/$id", patch.url.substringAfter("api.test"))
        assertFalse(JSONObject(patch.body!!).has("mediaIds"))
        assertEquals("withdrawn", withdrawal.data.status)
        assertEquals("/v1/observations/$id/withdraw", transport.requests.last().url.substringAfter("api.test"))
    }
}
