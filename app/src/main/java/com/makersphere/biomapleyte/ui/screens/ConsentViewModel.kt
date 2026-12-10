package com.makersphere.biomapleyte.ui.screens

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.makersphere.biomapleyte.SentinelApplication
import com.makersphere.biomapleyte.data.account.AccountError
import com.makersphere.biomapleyte.data.account.AccountProblem
import com.makersphere.biomapleyte.data.account.AccountRepository
import com.makersphere.biomapleyte.data.account.toAccountError
import com.makersphere.biomapleyte.data.legal.PrivacyNoticeV1
import com.makersphere.biomapleyte.data.remote.ApiResult
import com.makersphere.biomapleyte.data.remote.AttributionPreference
import com.makersphere.biomapleyte.data.remote.ConsentRequest
import com.makersphere.biomapleyte.data.remote.PrivacyNotice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ConsentUiState {
    data object Loading : ConsentUiState

    /** The notice or the profile couldn't be loaded. "Try again" loads both again. */
    data class LoadFailed(val error: AccountError) : ConsentUiState

    data class Editing(
        val notice: PrivacyNotice,
        /** True on the first Consent; false when renewing after a new Privacy Notice. */
        val firstConsent: Boolean,
        /** The version accepted before, when renewing. */
        val previousVersion: String?,
        val form: ConsentForm,
        val submitting: Boolean = false,
        val error: AccountError? = null,
        /** The notice changed while this screen was open (409): the new version must be read again. */
        val noticeChanged: Boolean = false,
    ) : ConsentUiState {
        /**
         * True when the app's own copy of the Privacy Notice ([PrivacyNoticeV1]) is the version in
         * effect. If not, the user can't read the version they would agree to, so Agree is blocked.
         */
        val bundledNoticeCurrent: Boolean get() = notice.version == PrivacyNoticeV1.VERSION

        val canSubmit: Boolean get() = !submitting && bundledNoticeCurrent && ConsentRules.canSubmit(form)
    }

    /** Consent recorded. [alreadyCurrent]: nothing was needed (it was already up to date). */
    data class Done(val alreadyCurrent: Boolean = false) : ConsentUiState

    /** The session ended while on this screen: sign in again. */
    data object SessionEnded : ConsentUiState
}

/**
 * The Contributor Consent screen (business-logic SR-2, acceptance A1-3). One ViewModel per
 * opening (the screen gives each opening its own key); the form is also kept in [savedState],
 * so a rotation or Android killing the app in the background loses nothing.
 */
class ConsentViewModel(
    private val account: AccountRepository,
    private val savedState: SavedStateHandle = SavedStateHandle(),
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {

    private val _state = MutableStateFlow<ConsentUiState>(ConsentUiState.Loading)
    val state: StateFlow<ConsentUiState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        load()
    }

    /** Loads the current Privacy Notice and the profile. Also "Try again". */
    fun load() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            _state.value = ConsentUiState.Loading
            val notice = account.loadNotice()
            if (notice !is ApiResult.Success) return@launch fail(notice)
            val profile = account.currentProfile()
            if (profile !is ApiResult.Success) return@launch fail(profile)
            val user = profile.data
            if (user.consentCurrent) {
                _state.value = ConsentUiState.Done(alreadyCurrent = true)
                return@launch
            }
            val form = savedState.readForm() ?: if (user.isFirstConsent) {
                // First Consent: Google's given name (this sign-in only), else the server's name.
                // No attribution preselected: the user must choose.
                ConsentForm(displayName = account.pendingGivenName?.trim()?.takeIf { it.isNotEmpty() } ?: user.displayName)
            } else {
                // Renewal: start from what the user chose before.
                ConsentForm(displayName = user.displayName, attribution = user.attributionPreference)
            }
            savedState.writeForm(form)
            _state.value = ConsentUiState.Editing(
                notice = notice.data,
                firstConsent = user.isFirstConsent,
                previousVersion = user.consentPolicyVersion,
                form = form,
            )
        }
    }

    fun onDisplayNameChange(value: String) = editForm { it.copy(displayName = value) }
    fun onAttributionChange(value: AttributionPreference) = editForm { it.copy(attribution = value) }
    fun onAcceptNoticeChange(value: Boolean) = editForm { it.copy(acceptNotice = value) }
    fun onAcceptLicenseChange(value: Boolean) = editForm { it.copy(acceptLicense = value) }

    /** "Agree and continue": sends `POST /v1/me/consent`. Ignored unless the form is complete. */
    fun submit() {
        val editing = _state.value as? ConsentUiState.Editing ?: return
        if (!editing.canSubmit) return
        val attribution = editing.form.attribution ?: return
        if (job?.isActive == true) return
        _state.value = editing.copy(submitting = true, error = null)
        job = viewModelScope.launch {
            val request = ConsentRequest(editing.notice.uuid, ConsentRules.normalize(editing.form.displayName), attribution)
            val result = account.recordConsent(request)
            if (result is ApiResult.Success) {
                savedState.clearForm()
                _state.value = ConsentUiState.Done()
                return@launch
            }
            val error = result.toAccountError()
            when (error.problem) {
                AccountProblem.NoticeChanged -> reloadChangedNotice(editing)
                AccountProblem.SessionEnded -> _state.value = ConsentUiState.SessionEnded
                else -> _state.value = editing.copy(submitting = false, error = error)
            }
        }
    }

    /**
     * 409: a new Privacy Notice took effect while this screen was open. Show the new version and
     * untick "I accept the Privacy Notice": accepting the old one doesn't count for the new one.
     * The name, attribution and license box are kept.
     */
    private suspend fun reloadChangedNotice(editing: ConsentUiState.Editing) {
        when (val notice = account.loadNotice()) {
            is ApiResult.Success -> {
                val form = editing.form.copy(acceptNotice = false)
                savedState.writeForm(form)
                _state.value = editing.copy(
                    notice = notice.data,
                    form = form,
                    submitting = false,
                    error = null,
                    noticeChanged = true,
                )
            }
            else -> fail(notice)
        }
    }

    private fun editForm(change: (ConsentForm) -> ConsentForm) {
        val editing = _state.value as? ConsentUiState.Editing ?: return
        if (editing.submitting) return
        val form = change(editing.form)
        savedState.writeForm(form)
        _state.value = editing.copy(form = form, error = null)
    }

    private fun fail(result: ApiResult<*>) {
        val error = result.toAccountError()
        _state.value = if (error.problem == AccountProblem.SessionEnded) ConsentUiState.SessionEnded else ConsentUiState.LoadFailed(error)
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as SentinelApplication
                ConsentViewModel(app.accountRepository, createSavedStateHandle())
            }
        }
    }
}

// The unsaved form in Android's saved state, one plain value per key.
private const val FORM = "consent.form"

private fun SavedStateHandle.writeForm(form: ConsentForm) {
    set(FORM, true)
    set("$FORM.displayName", form.displayName)
    set("$FORM.attribution", form.attribution?.wire)
    set("$FORM.acceptNotice", form.acceptNotice)
    set("$FORM.acceptLicense", form.acceptLicense)
}

private fun SavedStateHandle.readForm(): ConsentForm? {
    if (get<Boolean>(FORM) != true) return null
    return ConsentForm(
        displayName = get<String>("$FORM.displayName").orEmpty(),
        attribution = AttributionPreference.fromWire(get<String>("$FORM.attribution")),
        acceptNotice = get<Boolean>("$FORM.acceptNotice") ?: false,
        acceptLicense = get<Boolean>("$FORM.acceptLicense") ?: false,
    )
}

private fun SavedStateHandle.clearForm() {
    keys().filter { it == FORM || it.startsWith("$FORM.") }.forEach { remove<Any>(it) }
}
