package com.makersphere.biomapleyte

import android.app.Application
import androidx.room.Room
import com.makersphere.biomapleyte.config.AppConfig
import com.makersphere.biomapleyte.data.account.AccountRepository
import com.makersphere.biomapleyte.data.auth.AuthRepository
import com.makersphere.biomapleyte.data.auth.GoogleIdTokenSource
import com.makersphere.biomapleyte.data.auth.SessionStore
import com.makersphere.biomapleyte.data.auth.SupabaseAuthClient
import com.makersphere.biomapleyte.data.local.DraftRepository
import com.makersphere.biomapleyte.data.local.SentinelDatabase
import com.makersphere.biomapleyte.data.remote.RetryGetOnceTransport
import com.makersphere.biomapleyte.data.remote.SentinelApi
import com.makersphere.biomapleyte.data.remote.UrlConnectionTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Android creates this once, before any screen. It holds the objects the whole app shares.
 * "by lazy" = built the first time someone asks, then reused.
 */
class SentinelApplication : Application() {
    val draftRepository: DraftRepository by lazy {
        val database = Room.databaseBuilder(this, SentinelDatabase::class.java, "sentinel.db").build()
        DraftRepository(database.draftDao(), filesDir)
    }

    /** Work that belongs to the app, not to one screen (the background Consent check at start). */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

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

    /** Profile, Privacy Notice and Contributor Consent. */
    val accountRepository: AccountRepository by lazy {
        AccountRepository(
            authRepository,
            SentinelApi(AppConfig.apiBaseUrl, transport),
            appScope,
            clearGoogleState = googleSignIn::clearCredentialState,
        )
    }
}
