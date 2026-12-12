package com.makersphere.biomapleyte

import android.app.Application
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.room.Room
import com.makersphere.biomapleyte.config.AppConfig
import com.makersphere.biomapleyte.data.account.AccountRepository
import com.makersphere.biomapleyte.data.account.ProfileState
import com.makersphere.biomapleyte.data.auth.AuthRepository
import com.makersphere.biomapleyte.data.auth.AuthState
import com.makersphere.biomapleyte.data.auth.GoogleIdTokenSource
import com.makersphere.biomapleyte.data.auth.SessionStore
import com.makersphere.biomapleyte.data.auth.SupabaseAuthClient
import com.makersphere.biomapleyte.data.local.DraftRepository
import com.makersphere.biomapleyte.data.local.SentinelDatabase
import com.makersphere.biomapleyte.data.local.canSubmit
import com.makersphere.biomapleyte.data.local.SyncState
import com.makersphere.biomapleyte.data.observations.DraftSyncWorker
import com.makersphere.biomapleyte.data.observations.ObservationRepository
import com.makersphere.biomapleyte.data.remote.RetryGetOnceTransport
import com.makersphere.biomapleyte.data.remote.SentinelApi
import com.makersphere.biomapleyte.data.remote.UrlConnectionStorageUploadTransport
import com.makersphere.biomapleyte.data.remote.UrlConnectionTransport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * Android creates this once, before any screen. It holds the objects the whole app shares.
 * "by lazy" = built the first time someone asks, then reused.
 */
class SentinelApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val syncEnabled = MutableStateFlow(false)

    val draftRepository: DraftRepository by lazy {
        val database = Room.databaseBuilder(this, SentinelDatabase::class.java, "sentinel.db")
            .addMigrations(SentinelDatabase.MIGRATION_1_2)
            .build()
        DraftRepository(database.draftDao(), filesDir)
    }

    // A GET is retried once when its connection broke or its DNS lookup was slow; nothing else is.
    private val transport by lazy { RetryGetOnceTransport(UrlConnectionTransport()) }

    /** The encrypted session file. Only its existence is checked at start; nothing is decrypted then. */
    val sessionStore: SessionStore by lazy { SessionStore(this) }

    /** Google's account popup (Credential Manager). */
    val googleSignIn: GoogleIdTokenSource by lazy { GoogleIdTokenSource(this, AppConfig.googleWebClientId) }

    /** The signed-in session: tokens, refresh, sign-out. */
    val authRepository: AuthRepository by lazy {
        AuthRepository(sessionStore, SupabaseAuthClient(AppConfig.supabaseUrl, AppConfig.supabasePublishableKey, transport))
    }

    private val sentinelApi by lazy { SentinelApi(AppConfig.apiBaseUrl, transport) }

    /** Profile, Privacy Notice and Contributor Consent. */
    val accountRepository: AccountRepository by lazy {
        AccountRepository(
            authRepository,
            sentinelApi,
            appScope,
            clearGoogleState = googleSignIn::clearCredentialState,
        )
    }

    val observationRepository: ObservationRepository by lazy {
        ObservationRepository(
            authRepository,
            accountRepository,
            sentinelApi,
            UrlConnectionStorageUploadTransport(AppConfig.supabaseUrl),
        )
    }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            combine(authRepository.state, accountRepository.profile) { auth, profile ->
                auth == AuthState.SignedIn &&
                    (profile as? ProfileState.Loaded)?.profile?.consentCurrent == true
            }.distinctUntilChanged().collect { enabled ->
                syncEnabled.value = enabled
                if (enabled) {
                    draftRepository.resumeBlockedSyncs()
                    enqueueSyncIfNeeded()
                }
            }
        }
        appScope.launch {
            draftRepository.drafts.collect {
                if (syncEnabled.value) enqueueSyncIfNeeded()
            }
        }
    }

    private suspend fun enqueueSyncIfNeeded() {
        val hasReadyDraft = draftRepository.drafts.first().any { draft ->
            canSubmit(draft) && draft.observation.syncState in setOf(
                SyncState.LOCAL_DRAFT,
                SyncState.PENDING,
                SyncState.SYNCING,
            )
        }
        if (!hasReadyDraft) return
        val request = OneTimeWorkRequestBuilder<DraftSyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(this).enqueueUniqueWork(DRAFT_SYNC_WORK, ExistingWorkPolicy.KEEP, request)
    }

    private companion object {
        const val DRAFT_SYNC_WORK = "sentinel-contributor-draft-sync"
    }
}
