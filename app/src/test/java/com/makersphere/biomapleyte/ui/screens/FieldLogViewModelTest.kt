package com.makersphere.biomapleyte.ui.screens

import androidx.room.Room
import com.makersphere.biomapleyte.data.local.DraftRepository
import com.makersphere.biomapleyte.data.local.FakeDraftDao
import com.makersphere.biomapleyte.data.local.SentinelDatabase
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * My Observations' state holder (risk R-A0-2): it shows the Drafts, follows changes without a
 * refresh, turns database errors into Failed with a working "Try again", and reports a failed
 * delete. Robolectric only because the ViewModel uses Android's LruCache and Log.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FieldLogViewModelTest {

    @get:Rule
    val filesDir = TemporaryFolder()

    // Unconfined: every update runs at once on the thread that caused it, so no waiting is needed.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val dao = FakeDraftDao()
    private val viewModel by lazy { FieldLogViewModel(DraftRepository(dao, filesDir.root), scope) }

    /** Every state the screen would have seen, in order. */
    private val seen = mutableListOf<FieldLogUiState>()

    private fun watch() {
        scope.launch { viewModel.uiState.collect { seen += it } }
    }

    private fun drafts(): List<String> =
        (seen.last() as FieldLogUiState.Loaded).drafts.map { it.observation.uuid }

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun startsLoading_thenShowsAnEmptyList() {
        watch()
        assertEquals(FieldLogUiState.Loading, seen.first())
        assertEquals(FieldLogUiState.Loaded(emptyList()), seen.last())
    }

    @Test
    fun aNewDraft_appearsWithoutARefresh() {
        watch()
        dao.addDraft("a")
        assertEquals(listOf("a"), drafts())
        dao.addDraft("b")
        assertEquals(listOf("a", "b"), drafts())
    }

    @Test
    fun aReadError_becomesFailed_notACrash() {
        dao.failReads = true
        watch()
        assertEquals(FieldLogUiState.Failed, seen.last())
    }

    @Test
    fun tryAgain_afterTheDatabaseRecovers_showsTheDrafts() {
        dao.addDraft("a")
        dao.failReads = true
        watch()
        assertEquals(FieldLogUiState.Failed, seen.last())

        dao.failReads = false
        viewModel.retry()

        // (A brief Loading in between may be merged away by StateFlow; only the result matters.)
        assertEquals(listOf("a"), drafts())
    }

    @Test
    fun delete_removesTheRow_andSaysNothing() {
        dao.addDraft("a")
        watch()
        viewModel.delete("a")
        assertEquals(emptyList<String>(), drafts())
        assertNull(viewModel.message.value)
    }

    @Test
    fun aFailedDelete_keepsTheRow_andSaysSo() {
        dao.addDraft("a")
        dao.failDeletes = true
        watch()

        viewModel.delete("a")

        assertEquals(listOf("a"), drafts())
        assertEquals(FieldLogMessage.DeleteFailed("a"), viewModel.message.value)
        viewModel.onMessageShown()
        assertNull(viewModel.message.value)
    }

    @Test
    fun retryingAFailedDelete_deletesTheSameDraft() {
        dao.addDraft("a")
        dao.addDraft("b")
        dao.failDeletes = true
        watch()
        viewModel.delete("a")
        val failed = viewModel.message.value as FieldLogMessage.DeleteFailed

        dao.failDeletes = false
        viewModel.onMessageShown()
        viewModel.delete(failed.uuid) // what the snackbar's "Retry" does

        assertEquals(listOf("b"), drafts())
    }

    /** The same path with the real Room database: a captured Draft shows up, newest first. */
    @Test
    fun withRealRoom_capturedDraftsAppearNewestFirst() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), SentinelDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repository = DraftRepository(database.draftDao(), filesDir.root)
            val viewModel = FieldLogViewModel(repository, scope)
            val older = repository.createFromPhoto(photo("older"), Instant.parse("2026-12-08T08:00:00Z"), location = null)
            val newer = repository.createFromPhoto(photo("newer"), Instant.parse("2026-12-08T09:00:00Z"), location = null)

            val loaded = withTimeout(5_000) {
                viewModel.uiState.first { it is FieldLogUiState.Loaded && it.drafts.size == 2 }
            } as FieldLogUiState.Loaded

            assertEquals(listOf(newer, older), loaded.drafts.map { it.observation.uuid })
        } finally {
            database.close()
        }
    }

    private fun photo(name: String): File =
        File(filesDir.root, "observations/$name.jpg").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(1_234))
        }
}
