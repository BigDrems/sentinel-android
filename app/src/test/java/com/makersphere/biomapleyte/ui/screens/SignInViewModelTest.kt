package com.makersphere.biomapleyte.ui.screens

import com.makersphere.biomapleyte.data.account.TestAccount
import com.makersphere.biomapleyte.data.auth.AuthState
import com.makersphere.biomapleyte.data.auth.GoogleSignIn
import com.makersphere.biomapleyte.data.auth.GoogleSignInOutcome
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Google popup → Supabase → account check, with every way it can end. No Google, no network. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SignInViewModelTest {

    private val h = TestAccount(storedSession = null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val context = RuntimeEnvironment.getApplication()
    private var googleAnswer: GoogleSignInOutcome = GoogleSignInOutcome.Success("google-id-token", "raw-nonce", "Maria Clara")
    private var popups = 0
    private val google = GoogleSignIn { popups++; googleAnswer }
    private val vm by lazy { SignInViewModel(google, h.auth, h.account, scope) }

    @After
    fun tearDown() {
        scope.cancel()
        h.close()
    }

    private fun supabaseAccepts() =
        h.transport.on("POST", "/auth/v1/token?grant_type=id_token", respond(200, tokens("access-1", "refresh-1")))

    @Test
    fun firstSignIn_needsConsent_andKeepsTheGivenNameForIt() {
        supabaseAccepts()
        h.transport.on("GET", "/v1/me", respond(200, envelope(profile(), "PROFILE_OK")))

        vm.signIn(context)

        assertEquals(SignInUiState.Done(needsConsent = true), vm.state.value)
        assertEquals(AuthState.SignedIn, h.auth.state.value)
        assertEquals("Maria Clara", h.account.pendingGivenName)
    }

    @Test
    fun returningUserWithCurrentConsent_goesHome() {
        supabaseAccepts()
        h.transport.on("GET", "/v1/me", respond(200, envelope(profile(consentCurrent = true, acceptedVersion = "1.0"), "PROFILE_OK")))

        vm.signIn(context)

        assertEquals(SignInUiState.Done(needsConsent = false), vm.state.value)
        vm.onDoneHandled()
        assertEquals(SignInUiState.Idle, vm.state.value)
    }

    @Test
    fun closingThePopup_isNotAnError() {
        googleAnswer = GoogleSignInOutcome.Cancelled
        vm.signIn(context)
        assertEquals(SignInUiState.Idle, vm.state.value)
        assertTrue(h.transport.requests.isEmpty())
    }

    @Test
    fun googleProblems_eachHaveTheirOwnMessage() {
        val cases = mapOf(
            GoogleSignInOutcome.NoAccount to SignInProblem.NoGoogleAccount,
            GoogleSignInOutcome.PlayServicesUnavailable to SignInProblem.PlayServicesUnavailable,
            GoogleSignInOutcome.Interrupted to SignInProblem.Interrupted,
            GoogleSignInOutcome.Failed("GetCredentialUnknownException") to SignInProblem.GoogleFailed,
        )
        for ((outcome, problem) in cases) {
            googleAnswer = outcome
            vm.signIn(context)
            assertEquals(problem, (vm.state.value as SignInUiState.Problem).problem)
        }
        assertEquals("GetCredentialUnknownException", (vm.state.value as SignInUiState.Problem).debugDetail)
        assertEquals(AuthState.SignedOut, h.auth.state.value)
    }

    @Test
    fun aCrashInsideGoogle_isShownAsAFailure() {
        val throwing = GoogleSignIn { throw SecurityException("play services") }
        val crashing = SignInViewModel(throwing, h.auth, h.account, scope)
        crashing.signIn(context)
        assertEquals(SignInProblem.GoogleFailed, (crashing.state.value as SignInUiState.Problem).problem)
    }

    @Test
    fun offline_orRefusedBySupabase_staysSignedOut() {
        h.transport.on("POST", "/auth/v1/token?grant_type=id_token", offline(), respond(400, """{"error":"invalid nonce"}"""))
        vm.signIn(context)
        assertEquals(SignInProblem.Offline, (vm.state.value as SignInUiState.Problem).problem)
        vm.signIn(context)
        assertEquals(SignInProblem.SignInRejected, (vm.state.value as SignInUiState.Problem).problem)
        assertEquals(AuthState.SignedOut, h.auth.state.value)
    }

    @Test
    fun accountCheckOffline_keepsTheSession_andTryAgainSkipsThePopup() {
        supabaseAccepts()
        h.transport.on("GET", "/v1/me", offline(), respond(200, envelope(profile(), "PROFILE_OK")))

        vm.signIn(context)
        assertEquals(SignInProblem.AccountCheckOffline, (vm.state.value as SignInUiState.Problem).problem)
        assertEquals(AuthState.SignedIn, h.auth.state.value)

        vm.retry(context)
        assertEquals(SignInUiState.Done(needsConsent = true), vm.state.value)
        assertEquals(1, popups)
    }

    @Test
    fun serverNotConfigured_isItsOwnProblem() {
        supabaseAccepts()
        h.transport.on("GET", "/v1/me", respond(503, envelope(null, "AUTH_NOT_CONFIGURED")))
        vm.signIn(context)
        assertEquals(SignInProblem.ServerNotConfigured, (vm.state.value as SignInUiState.Problem).problem)
    }

    @Test
    fun apiRefusesTheNewSession_signsOutAgain() {
        // e.g. no profile row: the API answers 401 even after a refresh.
        supabaseAccepts()
        h.transport.on("POST", "/auth/v1/token?grant_type=refresh_token", respond(200, tokens("access-2", "refresh-2")))
        h.transport.on("GET", "/v1/me", respond(401, envelope(null, "AUTH_REQUIRED")))

        vm.signIn(context)

        assertEquals(SignInProblem.SessionEnded, (vm.state.value as SignInUiState.Problem).problem)
        assertEquals(AuthState.SignedOut, h.auth.state.value)
        assertFalse(h.store.hasSession())
    }

    @Test
    fun slowDnsAfterSignIn_saysTheServerDidNotAnswer_notOffline_andTryAgainWorks() {
        // The SM-A176B hand check: Supabase answered, then the API host's DNS lookup timed out.
        supabaseAccepts()
        h.transport.on("GET", "/v1/me", dnsTimeout(), respond(200, envelope(profile(), "PROFILE_OK")))

        vm.signIn(context)
        assertEquals(SignInProblem.AccountCheckUnreachable, (vm.state.value as SignInUiState.Problem).problem)
        assertEquals(AuthState.SignedIn, h.auth.state.value)

        vm.retry(context)
        assertEquals(SignInUiState.Done(needsConsent = true), vm.state.value)
    }

    @Test
    fun slowDnsForSupabase_isSignInUnreachable() {
        h.transport.on("POST", "/auth/v1/token?grant_type=id_token", dnsTimeout())
        vm.signIn(context)
        assertEquals(SignInProblem.SignInUnreachable, (vm.state.value as SignInUiState.Problem).problem)
    }
}
