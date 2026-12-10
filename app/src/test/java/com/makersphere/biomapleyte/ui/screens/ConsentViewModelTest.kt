package com.makersphere.biomapleyte.ui.screens

import androidx.lifecycle.SavedStateHandle
import com.makersphere.biomapleyte.data.account.AccountProblem
import com.makersphere.biomapleyte.data.account.ProfileState
import com.makersphere.biomapleyte.data.account.TestAccount
import com.makersphere.biomapleyte.data.auth.AuthState
import com.makersphere.biomapleyte.data.remote.AttributionPreference
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.NOTICE
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.NOTICE_V2
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.dnsTimeout
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.envelope
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.offline
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.profile
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.respond
import com.makersphere.biomapleyte.data.remote.FakeTransport.Companion.tokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Consent screen's behavior (A1-3, owner decisions): pre-fill, no preselection, every answer. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ConsentViewModelTest {

    private val h = TestAccount(TestAccount.freshSession())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @After
    fun tearDown() {
        scope.cancel()
        h.close()
    }

    private fun serve(profileJson: String, notice: String = NOTICE) {
        h.transport.on("GET", "/v1/privacy-notice", respond(200, envelope(notice, "PRIVACY_NOTICE_OK")))
        h.transport.on("GET", "/v1/me", respond(200, envelope(profileJson, "PROFILE_OK")))
    }

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()) =
        ConsentViewModel(h.account, saved, scope)

    private val ConsentViewModel.editing get() = state.value as ConsentUiState.Editing

    private fun ConsentViewModel.fillIn() {
        onAttributionChange(AttributionPreference.DisplayName)
        onAcceptNoticeChange(true)
        onAcceptLicenseChange(true)
    }

    @Test
    fun firstConsent_prefillsTheGoogleGivenName_andPreselectsNoAttribution() {
        serve(profile(name = "Maria")) // the server's default: first word of the full name
        h.account.pendingGivenName = "Maria Clara"

        val vm = viewModel()

        assertTrue(vm.editing.firstConsent)
        assertEquals("Maria Clara", vm.editing.form.displayName)
        assertNull(vm.editing.form.attribution)
        assertFalse(vm.editing.form.acceptNotice)
        assertFalse(vm.editing.form.acceptLicense)
        assertTrue(vm.editing.bundledNoticeCurrent)
        assertFalse(vm.editing.canSubmit)
    }

    @Test
    fun firstConsent_withoutAGivenName_usesTheServerName() {
        serve(profile(name = "Maria"))
        assertEquals("Maria", viewModel().editing.form.displayName)
    }

    @Test
    fun reConsent_startsFromTheServerChoices() {
        serve(profile(name = "Ana", acceptedVersion = "0.9", attribution = "anonymous"))
        h.account.pendingGivenName = "Ignored"

        val vm = viewModel()

        assertFalse(vm.editing.firstConsent)
        assertEquals("0.9", vm.editing.previousVersion)
        assertEquals("Ana", vm.editing.form.displayName)
        assertEquals(AttributionPreference.Anonymous, vm.editing.form.attribution)
        assertFalse("boxes are never pre-ticked", vm.editing.form.acceptNotice || vm.editing.form.acceptLicense)
    }

    @Test
    fun agreeIsEnabledOnlyWhenEverythingIsChosen() {
        serve(profile())
        val vm = viewModel()
        vm.onAcceptNoticeChange(true)
        vm.onAcceptLicenseChange(true)
        assertFalse("attribution not chosen yet", vm.editing.canSubmit)

        vm.onAttributionChange(AttributionPreference.Anonymous)
        assertTrue(vm.editing.canSubmit)

        vm.onDisplayNameChange("a".repeat(41))
        assertFalse(vm.editing.canSubmit)
    }

    @Test
    fun submit_sendsTheTrimmedNameAndChoice_andRecordsConsent() {
        serve(profile())
        h.transport.on("POST", "/v1/me/consent", respond(200, envelope(profile(name = "Maria Clara", consentCurrent = true, acceptedVersion = "1.0"), "CONSENT_RECORDED")))
        val vm = viewModel()
        vm.onDisplayNameChange("  Maria Clara  ")
        vm.fillIn()

        vm.submit()

        assertEquals(ConsentUiState.Done(), vm.state.value)
        val body = JSONObject(h.transport.requests.last().body!!)
        assertEquals("Maria Clara", body.getString("displayName"))
        assertEquals("display_name", body.getString("attributionPreference"))
        assertEquals("392269ae-8923-4a41-9e93-8ede1a7f8ef9", body.getString("privacyNoticeUuid"))
        assertEquals(false, h.account.needsConsent)
    }

    @Test
    fun conflict_showsTheNewNotice_untickesItsBox_keepsTheRest() {
        h.transport.on("GET", "/v1/privacy-notice", respond(200, envelope(NOTICE, "PRIVACY_NOTICE_OK")), respond(200, envelope(NOTICE_V2, "PRIVACY_NOTICE_OK")))
        h.transport.on("GET", "/v1/me", respond(200, envelope(profile(), "PROFILE_OK")))
        h.transport.on("POST", "/v1/me/consent", respond(409, envelope(null, "CONFLICT")))
        val vm = viewModel()
        vm.onDisplayNameChange("Maria Clara")
        vm.fillIn()

        vm.submit()

        val editing = vm.editing
        assertTrue(editing.noticeChanged)
        assertEquals("1.1", editing.notice.version)
        assertFalse(editing.form.acceptNotice)
        assertTrue(editing.form.acceptLicense)
        assertEquals("Maria Clara", editing.form.displayName)
        assertEquals(AttributionPreference.DisplayName, editing.form.attribution)
    }

    @Test
    fun noNoticeInEffect_isItsOwnProblem_onLoadAndOnSubmit() {
        h.transport.on("GET", "/v1/privacy-notice", respond(503, envelope(null, "SERVICE_UNAVAILABLE")), respond(200, envelope(NOTICE, "PRIVACY_NOTICE_OK")))
        h.transport.on("GET", "/v1/me", respond(200, envelope(profile(), "PROFILE_OK")))
        val vm = viewModel()
        assertEquals(AccountProblem.NoPrivacyNotice, (vm.state.value as ConsentUiState.LoadFailed).error.problem)

        val again = viewModel()
        h.transport.on("POST", "/v1/me/consent", respond(503, envelope(null, "SERVICE_UNAVAILABLE")))
        again.fillIn()
        again.submit()
        assertEquals(AccountProblem.NoPrivacyNotice, again.editing.error?.problem)
        assertFalse(again.editing.submitting)
    }

    @Test
    fun offlineOrBusy_canBeRetried() {
        h.transport.on("GET", "/v1/privacy-notice", offline(), respond(200, envelope(NOTICE, "PRIVACY_NOTICE_OK")))
        h.transport.on("GET", "/v1/me", respond(503, envelope(null, "DATABASE_UNAVAILABLE")), respond(200, envelope(profile(), "PROFILE_OK")))
        val vm = viewModel()
        assertEquals(AccountProblem.Offline, (vm.state.value as ConsentUiState.LoadFailed).error.problem)

        vm.load() // "Try again": the notice loads now, the profile answer is "busy"
        assertEquals(AccountProblem.ServerUnavailable, (vm.state.value as ConsentUiState.LoadFailed).error.problem)

        vm.load()
        assertTrue(vm.state.value is ConsentUiState.Editing)
    }

    @Test
    fun serverNotConfigured_andValidation_areShownWithoutRetryLoops() {
        serve(profile())
        h.transport.on("POST", "/v1/me/consent", respond(503, envelope(null, "AUTH_NOT_CONFIGURED")), respond(400, envelope(null, "VALIDATION_ERROR", "One or more request fields are invalid.")))
        val vm = viewModel()
        vm.fillIn()

        vm.submit()
        assertEquals(AccountProblem.ServerNotConfigured, vm.editing.error?.problem)
        vm.submit()
        assertEquals(AccountProblem.Rejected, vm.editing.error?.problem)
        assertEquals(2, h.transport.count("POST", "/v1/me/consent"))
    }

    @Test
    fun sessionEndedWhileOnTheScreen_asksToSignInAgain() {
        serve(profile())
        h.transport.on("POST", "/v1/me/consent", respond(401, envelope(null, "AUTH_REQUIRED")))
        h.transport.on("POST", "/auth/v1/token?grant_type=refresh_token", respond(400, "{}"))
        val vm = viewModel()
        vm.fillIn()

        vm.submit()

        assertEquals(ConsentUiState.SessionEnded, vm.state.value)
        assertEquals(AuthState.SignedOut, h.auth.state.value)
        assertEquals(ProfileState.NotLoaded, h.account.profile.value)
    }

    @Test
    fun theFormSurvivesAndroidDestroyingTheScreen() {
        serve(profile())
        val saved = SavedStateHandle()
        val vm = viewModel(saved)
        vm.onDisplayNameChange("Typed name")
        vm.onAttributionChange(AttributionPreference.Anonymous)
        vm.onAcceptLicenseChange(true)

        val next = viewModel(SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) }))

        assertEquals(ConsentForm("Typed name", AttributionPreference.Anonymous, acceptNotice = false, acceptLicense = true), next.editing.form)
    }

    @Test
    fun alreadyCurrent_hasNothingToDo() {
        serve(profile(consentCurrent = true, acceptedVersion = "1.0"))
        assertEquals(ConsentUiState.Done(alreadyCurrent = true), viewModel().state.value)
    }

    @Test
    fun aRefreshedTokenIsUsedForConsent() {
        serve(profile())
        h.transport.on("POST", "/auth/v1/token?grant_type=refresh_token", respond(200, tokens("access-2", "refresh-2")))
        h.transport.on("POST", "/v1/me/consent", respond(401, envelope(null, "AUTH_REQUIRED")), respond(200, envelope(profile(consentCurrent = true, acceptedVersion = "1.0"), "CONSENT_RECORDED")))
        val vm = viewModel()
        vm.fillIn()

        vm.submit()

        assertEquals(ConsentUiState.Done(), vm.state.value)
        assertEquals("Bearer access-2", h.transport.requests.last().headers["Authorization"])
    }

    @Test
    fun aNoticeVersionTheAppDoesNotContain_blocksAgree() {
        serve(profile(), notice = NOTICE_V2) // server says 1.1; the app only contains 1.0
        val vm = viewModel()
        vm.fillIn()

        assertFalse(vm.editing.bundledNoticeCurrent)
        assertFalse(vm.editing.canSubmit)
        vm.submit()
        assertEquals(0, h.transport.count("POST", "/v1/me/consent"))
    }

    @Test
    fun aSlowDnsLookup_isUnreachable_notOffline() {
        h.transport.on("GET", "/v1/privacy-notice", dnsTimeout())
        val vm = viewModel()
        assertEquals(AccountProblem.Unreachable, (vm.state.value as ConsentUiState.LoadFailed).error.problem)
    }
}
