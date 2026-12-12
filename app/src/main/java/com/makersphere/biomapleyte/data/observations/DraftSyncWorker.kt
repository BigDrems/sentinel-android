package com.makersphere.biomapleyte.data.observations

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.makersphere.biomapleyte.SentinelApplication
import com.makersphere.biomapleyte.data.local.SyncState
import com.makersphere.biomapleyte.data.remote.ApiResult
import kotlinx.coroutines.CancellationException

class DraftSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val app = applicationContext as SentinelApplication
        val drafts = app.draftRepository
        val candidates = drafts.syncCandidates()
        if (candidates.isEmpty()) return Result.success()

        when (val profile = app.accountRepository.currentProfile()) {
            is ApiResult.Success -> if (!profile.data.consentCurrent) {
                candidates.forEach { drafts.setSyncState(it.observation.uuid, SyncState.CONSENT_REQUIRED, CONSENT_MESSAGE) }
                return Result.success()
            }
            else -> when (profile) {
                is ApiResult.Failure -> if (profile.httpStatus == 401) {
                    candidates.forEach { drafts.setSyncState(it.observation.uuid, SyncState.AUTH_REQUIRED, AUTH_MESSAGE) }
                    return Result.success()
                } else if (profile.httpStatus >= 500) return Result.retry()
                is ApiResult.NetworkError, is ApiResult.Malformed -> return Result.retry()
                is ApiResult.Success -> Unit
            }
        }

        return try {
            for (candidate in candidates) {
                val uuid = candidate.observation.uuid
                if (!com.makersphere.biomapleyte.data.local.canSubmit(candidate)) {
                    drafts.setSyncState(uuid, SyncState.LOCAL_DRAFT, null)
                    continue
                }
                drafts.setSyncState(uuid, SyncState.SYNCING, null)
                when (val result = app.observationRepository.syncDraft(candidate, drafts::fileOf)) {
                    is DraftSyncResult.Synced -> drafts.markSynced(uuid, result.observation.status)
                    DraftSyncResult.AuthenticationRequired -> {
                        drafts.setSyncState(uuid, SyncState.AUTH_REQUIRED, AUTH_MESSAGE)
                        return Result.success()
                    }
                    DraftSyncResult.ConsentRequired -> {
                        drafts.setSyncState(uuid, SyncState.CONSENT_REQUIRED, CONSENT_MESSAGE)
                        app.accountRepository.refreshProfile()
                        return Result.success()
                    }
                    is DraftSyncResult.Retryable -> {
                        drafts.setSyncState(uuid, SyncState.PENDING, result.message, incrementAttempt = true)
                        return Result.retry()
                    }
                    is DraftSyncResult.Rejected -> {
                        drafts.setSyncState(uuid, SyncState.FAILED, result.message)
                    }
                }
            }
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e(TAG, "Draft synchronization failed; the work will be retried (${error::class.java.simpleName}).")
            candidates.forEach { drafts.setSyncState(it.observation.uuid, SyncState.PENDING, RETRY_MESSAGE, incrementAttempt = true) }
            Result.retry()
        }
    }

    private companion object {
        const val TAG = "DraftSyncWorker"
        const val AUTH_MESSAGE = "Sign in again to sync this draft."
        const val CONSENT_MESSAGE = "Current Contributor Consent is required to sync."
        const val RETRY_MESSAGE = "Sync was interrupted and will be retried."
    }
}
