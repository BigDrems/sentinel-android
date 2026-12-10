package com.makersphere.biomapleyte.ui.screens

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.makersphere.biomapleyte.SentinelApplication
import com.makersphere.biomapleyte.data.account.AccountProblem
import com.makersphere.biomapleyte.data.account.AccountRepository
import com.makersphere.biomapleyte.data.account.toAccountError
import com.makersphere.biomapleyte.data.auth.AuthRepository
import com.makersphere.biomapleyte.data.auth.GoogleSignIn
import com.makersphere.biomapleyte.data.auth.GoogleSignInOutcome
import com.makersphere.biomapleyte.data.auth.SignInResult
import com.makersphere.biomapleyte.data.remote.ApiResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The steps of signing in, in order. Each has its own words on screen. */
enum class SignInStep { WaitingForGoogle, SigningIn, CheckingAccount }

/** What went wrong, sorted by what the user can do. [retriesAccountCheckOnly]: "Try again" skips the popup. */
enum class SignInProblem(val retriesAccountCheckOnly: Boolean = false) {
    NoGoogleAccount,
    PlayServicesUnavailable,
    Interrupted,
    GoogleFailed,
    Offline,
    SignInUnreachable,
    SignInRejected,
    SignInFailed,
    AccountCheckOffline(retriesAccountCheckOnly = true),
    AccountCheckUnreachable(retriesAccountCheckOnly = true),
    AccountCheckUnavailable(retriesAccountCheckOnly = true),
    ServerNotConfigured(retriesAccountCheckOnly = true),
    SessionEnded,
    AccountCheckFailed(retriesAccountCheckOnly = true),
}

sealed interface SignInUiState {
    data object Idle : SignInUiState
    data class Working(val step: SignInStep) : SignInUiState

    /** [debugDetail]: the exception type, shown in debug builds only (never a token or message). */
    data class Problem(val problem: SignInProblem, val debugDetail: String? = null) : SignInUiState

    /** Signed in and the account checked. The screen moves on, then calls [SignInViewModel.onDoneHandled]. */
    data class Done(val needsConsent: Boolean) : SignInUiState
}

/**
 * Google popup → Supabase session → `GET /v1/me` (A1). Sign-in is also sign-up: the first
 * sign-in creates the account. One ViewModel per opening of the sign-in screen.
 *
 * The work runs in [viewModelScope], so turning the phone while Google's popup is open doesn't
 * lose the result; the Activity is only passed in for the popup and isn't kept.
 */
class SignInViewModel(
    private val google: GoogleSignIn,
    private val auth: AuthRepository,
    private val account: AccountRepository,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {

    private val _state = MutableStateFlow<SignInUiState>(SignInUiState.Idle)
    val state: StateFlow<SignInUiState> = _state.asStateFlow()

    private var job: Job? = null

    /** "Sign in with Google". [activityContext] must be the Activity: Google's popup is drawn over it. */
    fun signIn(activityContext: Context) {
        if (job?.isActive == true) return // a second tap while signing in does nothing
        job = viewModelScope.launch {
            _state.value = SignInUiState.Working(SignInStep.WaitingForGoogle)
            val outcome = try {
                google.requestIdToken(activityContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Credential Manager can throw outside its own exception types (for example a
                // SecurityException from Play services). Shown as a failure, never a crash.
                GoogleSignInOutcome.Failed(e::class.java.simpleName)
            }
            when (outcome) {
                is GoogleSignInOutcome.Success -> exchange(outcome)
                GoogleSignInOutcome.Cancelled -> _state.value = SignInUiState.Idle
                GoogleSignInOutcome.NoAccount -> fail(SignInProblem.NoGoogleAccount)
                GoogleSignInOutcome.PlayServicesUnavailable -> fail(SignInProblem.PlayServicesUnavailable)
                GoogleSignInOutcome.Interrupted -> fail(SignInProblem.Interrupted)
                is GoogleSignInOutcome.Failed -> fail(SignInProblem.GoogleFailed, outcome.type)
            }
        }
    }

    /** "Try again": repeats only the account check when sign-in itself already worked. */
    fun retry(activityContext: Context) {
        val current = _state.value
        if (current is SignInUiState.Problem && current.problem.retriesAccountCheckOnly) {
            if (job?.isActive == true) return
            job = viewModelScope.launch { checkAccount() }
        } else {
            signIn(activityContext)
        }
    }

    /** The screen has moved on after [SignInUiState.Done]. */
    fun onDoneHandled() {
        if (_state.value is SignInUiState.Done) _state.value = SignInUiState.Idle
    }

    private suspend fun exchange(outcome: GoogleSignInOutcome.Success) {
        _state.value = SignInUiState.Working(SignInStep.SigningIn)
        when (auth.signInWithIdToken(outcome.idToken, outcome.rawNonce)) {
            SignInResult.Success -> {
                account.pendingGivenName = outcome.givenName
                checkAccount()
            }
            SignInResult.NoNetwork -> fail(SignInProblem.Offline)
            SignInResult.Unreachable -> fail(SignInProblem.SignInUnreachable)
            SignInResult.Rejected -> fail(SignInProblem.SignInRejected)
            SignInResult.Malformed, SignInResult.StorageFailed -> fail(SignInProblem.SignInFailed)
        }
    }

    private suspend fun checkAccount() {
        _state.value = SignInUiState.Working(SignInStep.CheckingAccount)
        when (val result = account.refreshProfile()) {
            is ApiResult.Success -> _state.value = SignInUiState.Done(needsConsent = !result.data.consentCurrent)
            else -> fail(
                when (result.toAccountError().problem) {
                    AccountProblem.Offline -> SignInProblem.AccountCheckOffline
                    AccountProblem.Unreachable -> SignInProblem.AccountCheckUnreachable
                    AccountProblem.ServerUnavailable, AccountProblem.NoPrivacyNotice -> SignInProblem.AccountCheckUnavailable
                    AccountProblem.ServerNotConfigured -> SignInProblem.ServerNotConfigured
                    AccountProblem.SessionEnded -> SignInProblem.SessionEnded
                    else -> SignInProblem.AccountCheckFailed
                },
            )
        }
    }

    private fun fail(problem: SignInProblem, debugDetail: String? = null) {
        _state.value = SignInUiState.Problem(problem, debugDetail)
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as SentinelApplication
                SignInViewModel(app.googleSignIn, app.authRepository, app.accountRepository)
            }
        }
    }
}
