package com.makersphere.biomapleyte.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.makersphere.biomapleyte.SentinelApplication
import com.makersphere.biomapleyte.config.AppConfig
import com.makersphere.biomapleyte.data.account.AccountRepository
import com.makersphere.biomapleyte.data.account.ProfileState
import com.makersphere.biomapleyte.data.auth.AuthRepository
import com.makersphere.biomapleyte.data.auth.AuthState
import com.makersphere.biomapleyte.data.local.DraftRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Gives the Profile screen its real data: the Draft count and the account. */
class ProfileViewModel(
    repository: DraftRepository,
    private val auth: AuthRepository,
    private val accountRepository: AccountRepository,
    private val signInAvailable: Boolean = AppConfig.signInAvailable,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {

    /** The number of Drafts on this phone; null until the database first answers. */
    val draftCount: StateFlow<Int?> = repository.draftCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    private val signingOut = MutableStateFlow(false)

    /** Who is signed in, as the Profile shows it. */
    val account: StateFlow<ProfileAccount> = combine(
        auth.state,
        auth.sessionEnded,
        accountRepository.profile,
        signingOut,
    ) { authState, ended, profile, leaving ->
        toProfileAccount(authState, ended, profile, leaving, signInAvailable)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, toProfileAccount(auth.state.value, auth.sessionEnded.value, accountRepository.profile.value, false, signInAvailable))

    /** Called when the Profile is shown: loads the account once if it isn't known yet. */
    fun onShown() {
        if (auth.state.value != AuthState.SignedIn) return
        val profile = accountRepository.profile.value
        if (profile is ProfileState.NotLoaded || profile is ProfileState.Failed) retry()
    }

    /** "Try again" on the account row. */
    fun retry() {
        viewModelScope.launch { accountRepository.refreshProfile() }
    }

    /** "Sign out", after the user confirmed. Drafts are kept. */
    fun signOut() {
        if (signingOut.value) return
        signingOut.value = true
        viewModelScope.launch {
            try {
                accountRepository.signOut()
            } finally {
                signingOut.value = false
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as SentinelApplication
                ProfileViewModel(app.draftRepository, app.authRepository, app.accountRepository)
            }
        }

        fun toProfileAccount(
            authState: AuthState,
            sessionEnded: Boolean,
            profile: ProfileState,
            signingOut: Boolean,
            signInAvailable: Boolean,
        ): ProfileAccount = when (authState) {
            AuthState.SignedOut -> ProfileAccount.NotSignedIn(signInAvailable, sessionEnded)
            AuthState.SignedIn -> when (profile) {
                is ProfileState.Loaded -> ProfileAccount.SignedIn(
                    displayName = profile.profile.displayName,
                    consent = if (profile.profile.consentCurrent) ConsentStatus.Current else ConsentStatus.Needed,
                    signingOut = signingOut,
                )
                ProfileState.Loading, ProfileState.NotLoaded -> ProfileAccount.SignedIn(null, ConsentStatus.Checking, signingOut)
                is ProfileState.Failed -> ProfileAccount.SignedIn(null, ConsentStatus.Unknown, signingOut)
            }
        }
    }
}
