package com.makersphere.biomapleyte.data.account

import com.makersphere.biomapleyte.data.auth.AuthRepository
import com.makersphere.biomapleyte.data.auth.AuthState
import com.makersphere.biomapleyte.data.remote.ApiResult
import com.makersphere.biomapleyte.data.remote.ConsentRequest
import com.makersphere.biomapleyte.data.remote.NetworkFailure
import com.makersphere.biomapleyte.data.remote.OpCodes
import com.makersphere.biomapleyte.data.remote.PrivacyNotice
import com.makersphere.biomapleyte.data.remote.SentinelApi
import com.makersphere.biomapleyte.data.remote.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the app knows about the signed-in user's BioMap Leyte profile. Kept in memory only. */
sealed interface ProfileState {
    /** Not asked yet, or nobody is signed in. */
    data object NotLoaded : ProfileState
    data object Loading : ProfileState
    data class Loaded(val profile: UserProfile) : ProfileState
    data class Failed(val error: AccountError) : ProfileState
}

interface ConsentStatusProvider {
    suspend fun currentConsent(): ApiResult<Boolean>
}

/** Why an account call didn't work, sorted by what the user can do about it. */
enum class AccountProblem {
    /** No network at all (airplane mode, Wi-Fi and data off). The only case worded "No connection". */
    Offline,

    /**
     * The network is up but the server couldn't be reached: slow DNS, a timeout, a broken
     * connection. Try again in a few seconds.
     */
    Unreachable,

    /** The server answered 5xx (database busy, Vercel timeout). Try again later. */
    ServerUnavailable,

    /** 503 SERVICE_UNAVAILABLE on the notice/consent routes: no Privacy Notice is in effect. */
    NoPrivacyNotice,

    /** 503 AUTH_NOT_CONFIGURED: the server can't check sign-ins at all. Retrying won't help. */
    ServerNotConfigured,

    /** 401 after a refresh: the session has ended. Sign in again. */
    SessionEnded,

    /** 400: the server refused the details sent. */
    Rejected,

    /** 409 CONFLICT on consent: a new Privacy Notice took effect meanwhile. */
    NoticeChanged,

    /** Anything else (unknown op code, unreadable answer). */
    Unexpected,
}

/** [serverMessage] is the API's `feedback.message`, shown only for problems this app has no words for. */
data class AccountError(val problem: AccountProblem, val serverMessage: String? = null)

/** Sorts a failed API result by op code first, then by HTTP status. */
fun ApiResult<*>.toAccountError(): AccountError = when (this) {
    is ApiResult.Success -> AccountError(AccountProblem.Unexpected)
    is ApiResult.NetworkError ->
        AccountError(if (failure == NetworkFailure.NoNetwork) AccountProblem.Offline else AccountProblem.Unreachable)
    is ApiResult.Malformed -> AccountError(AccountProblem.Unexpected)
    is ApiResult.Failure -> when {
        httpStatus == 401 -> AccountError(AccountProblem.SessionEnded)
        opCode == OpCodes.AUTH_NOT_CONFIGURED -> AccountError(AccountProblem.ServerNotConfigured)
        opCode == OpCodes.SERVICE_UNAVAILABLE -> AccountError(AccountProblem.NoPrivacyNotice)
        opCode == OpCodes.CONFLICT || httpStatus == 409 -> AccountError(AccountProblem.NoticeChanged)
        opCode == OpCodes.VALIDATION_ERROR || httpStatus == 400 -> AccountError(AccountProblem.Rejected, message)
        opCode == OpCodes.DATABASE_UNAVAILABLE || httpStatus >= 500 -> AccountError(AccountProblem.ServerUnavailable)
        else -> AccountError(AccountProblem.Unexpected, message)
    }
}

/**
 * The signed-in user's profile, Privacy Notice and Contributor Consent (A1), on top of
 * [AuthRepository] (tokens) and [SentinelApi] (HTTP). Screens use this, never the API directly.
 *
 * [needsConsent] is the gate later milestones (A3 sync) must check before any Contributor write.
 *
 * @param clearGoogleState forgets the Google account choice on sign-out (Credential Manager).
 * @param scope lives as long as the app; runs background profile checks.
 */
class AccountRepository(
    private val auth: AuthRepository,
    private val api: SentinelApi,
    private val scope: CoroutineScope,
    private val clearGoogleState: suspend () -> Unit = {},
) : ConsentStatusProvider {
    private val _profile = MutableStateFlow<ProfileState>(ProfileState.NotLoaded)
    val profile: StateFlow<ProfileState> = _profile.asStateFlow()

    /**
     * The Google given name from this sign-in, to pre-fill the display name on the first Consent.
     * Memory only: Supabase doesn't store `given_name`, and the server's default is only the
     * first word of the full name (A1 record, drift D-A1-1). Gone after a restart; the server's
     * name is used then.
     */
    @Volatile
    var pendingGivenName: String? = null

    init {
        // Whenever the session ends (sign-out, or the server ending it), forget the profile.
        scope.launch {
            auth.state.collect { state ->
                if (state == AuthState.SignedOut) {
                    _profile.value = ProfileState.NotLoaded
                    pendingGivenName = null
                }
            }
        }
    }

    /** True only when the server said Consent is missing or outdated; null while unknown. */
    val needsConsent: Boolean?
        get() = (profile.value as? ProfileState.Loaded)?.profile?.consentCurrent?.not()

    /** Asks the server for the profile (`GET /v1/me`). Keeps a known profile if only the network failed. */
    suspend fun refreshProfile(): ApiResult<UserProfile> {
        if (auth.state.value == AuthState.SignedOut) return AuthRepository.SIGNED_OUT
        if (_profile.value !is ProfileState.Loaded) _profile.value = ProfileState.Loading
        val result = auth.authorized { token -> api.getMe(token) }
        _profile.value = when {
            result is ApiResult.Success -> ProfileState.Loaded(result.data)
            auth.state.value == AuthState.SignedOut -> ProfileState.NotLoaded // the session ended
            _profile.value is ProfileState.Loaded -> _profile.value // offline: keep what is known
            else -> ProfileState.Failed(result.toAccountError())
        }
        return result
    }

    /** The profile already known, or asks the server for it. */
    suspend fun currentProfile(): ApiResult<UserProfile> {
        (profile.value as? ProfileState.Loaded)?.let { return ApiResult.Success(it.profile, OpCodes.PROFILE_OK) }
        return refreshProfile()
    }

    override suspend fun currentConsent(): ApiResult<Boolean> = when (val result = currentProfile()) {
        is ApiResult.Success -> ApiResult.Success(result.data.consentCurrent, result.opCode)
        is ApiResult.Failure -> result
        is ApiResult.NetworkError -> result
        is ApiResult.Malformed -> result
    }

    /** At app start: if someone is signed in, check their Consent in the background. */
    fun refreshInBackground() {
        if (auth.state.value == AuthState.SignedIn) scope.launch { refreshProfile() }
    }

    /** The Privacy Notice in effect. Public: works without a session. */
    suspend fun loadNotice(): ApiResult<PrivacyNotice> = api.getPrivacyNotice()

    /** Records Consent; on success the returned profile (consentCurrent = true) replaces the known one. */
    suspend fun recordConsent(request: ConsentRequest): ApiResult<UserProfile> {
        val result = auth.authorized { token -> api.recordConsent(token, request) }
        if (result is ApiResult.Success) {
            _profile.value = ProfileState.Loaded(result.data)
            pendingGivenName = null
        }
        return result
    }

    /** "Sign out": ends the session, forgets the profile and the Google account choice. Drafts stay. */
    suspend fun signOut() {
        auth.signOut()
        _profile.value = ProfileState.NotLoaded
        pendingGivenName = null
        clearGoogleState()
    }
}
