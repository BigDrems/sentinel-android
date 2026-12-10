package com.makersphere.biomapleyte.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.makersphere.biomapleyte.BuildConfig
import com.makersphere.biomapleyte.SentinelApplication
import com.makersphere.biomapleyte.config.AppConfig
import com.makersphere.biomapleyte.data.auth.AuthState
import com.makersphere.biomapleyte.ui.components.BackHeader
import com.makersphere.biomapleyte.ui.components.Bantay
import com.makersphere.biomapleyte.ui.components.ChunkyButton
import com.makersphere.biomapleyte.ui.components.ChunkyStyle
import com.makersphere.biomapleyte.ui.components.DelayedLoadingIndicator
import com.makersphere.biomapleyte.ui.components.SentinelIcons
import com.makersphere.biomapleyte.ui.components.WelcomeBrown
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Paper
import com.makersphere.biomapleyte.ui.theme.Tint

/** The public product name. "Sentinel" is only the internal code name. */
const val APP_DISPLAY_NAME = "BioMap Leyte"

/**
 * [onGetStarted]: local-only capture, no account (audit O-7). [onSignIn]: opens the sign-in
 * screen. Signing in also creates the account, so the link doesn't say "I already have an account".
 */
@Composable
fun WelcomeScreen(onGetStarted: () -> Unit, onSignIn: () -> Unit) {
    // Scrolls when the page is taller than the screen (a phone turned sideways, large text);
    // otherwise it fills the screen and the mascot takes the spare room. Without the scroll,
    // "Get started" was squeezed to nothing in landscape and the app couldn't be entered.
    BoxWithConstraints(Modifier.fillMaxSize().background(WelcomeBrown)) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 24.dp),
        ) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Bantay(200.dp)
            }
            Text("MAKERSPHERE", style = MaterialTheme.typography.labelLarge, color = Color(0xFFE2D6C6))
            Spacer(Modifier.height(8.dp))
            Text(APP_DISPLAY_NAME, style = MaterialTheme.typography.headlineLarge.copy(fontSize = MaterialTheme.typography.headlineLarge.fontSize * 1.3f), color = Paper)
            Spacer(Modifier.height(10.dp))
            Text(
                "Spot wildlife, snap a photo, and add your field notes. Reviewers check each sighting before it joins the public map that helps protect Philippine species.",
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFE2D6C6),
            )
            Spacer(Modifier.height(20.dp))
            Feature(SentinelIcons.Camera, "Record sightings, even offline")
            Feature(SentinelIcons.Sparkle, "AI-assisted species suggestion, confirmed by Reviewers")
            Feature(SentinelIcons.Shield, "Locations of rare animals stay protected")
            Spacer(Modifier.height(22.dp))
            ChunkyButton("Get started", onClick = onGetStarted, modifier = Modifier.fillMaxWidth())
            Text(
                GOOGLE_SIGN_IN_LABEL,
                style = MaterialTheme.typography.labelLarge,
                color = Paper,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onSignIn)
                    .padding(vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun Feature(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier.padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).background(Brown, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Paper, modifier = Modifier.size(18.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Paper)
    }
}

/** Words the sign-in screen shows. Plain values, so tests can check them. */
const val GOOGLE_SIGN_IN_LABEL = "Sign in with Google"
const val SIGN_IN_UNAVAILABLE_TITLE = "Sign-in is not available yet"
const val SIGN_IN_UNAVAILABLE_TEXT =
    "This copy of BioMap Leyte isn't set up to sign you in, so this button does nothing. " +
        "You can still capture Drafts; they stay on this phone."
const val SIGN_IN_INTRO =
    "Sign in with your Google account to contribute. The first time you sign in, your BioMap Leyte " +
        "account is created. Your Drafts stay on this phone either way."

/** What each sign-in step says while it runs. */
fun signInStepText(step: SignInStep): String = when (step) {
    SignInStep.WaitingForGoogle -> "Waiting for Google…"
    SignInStep.SigningIn -> "Signing in…"
    SignInStep.CheckingAccount -> "Checking your account…"
}

/** Title and explanation for each sign-in problem. Written for the user; never a raw error. */
fun signInProblemText(problem: SignInProblem): Pair<String, String> = when (problem) {
    SignInProblem.NoGoogleAccount ->
        "No Google account on this phone" to "Add a Google account in Settings → Accounts, then try again."
    SignInProblem.PlayServicesUnavailable ->
        "Google Play services needed" to "Sign-in uses Google Play services. Turn it on or update it in the Play Store, then try again."
    SignInProblem.Interrupted ->
        "Sign-in was interrupted" to "Please try again."
    SignInProblem.GoogleFailed ->
        "Couldn't sign in with Google" to "Google didn't complete the sign-in. Please try again."
    SignInProblem.Offline ->
        "No connection" to "This phone isn't connected to the internet. Turn on Wi-Fi or mobile data, then try again."
    SignInProblem.SignInUnreachable ->
        "Couldn't reach the sign-in service" to "The sign-in service didn't answer in time. Your internet may be slow. Wait a few seconds, then try again."
    SignInProblem.SignInRejected ->
        "Sign-in was refused" to "BioMap Leyte's sign-in service didn't accept this Google sign-in. Please try again."
    SignInProblem.SignInFailed ->
        "Couldn't finish signing in" to "Something went wrong while saving your sign-in on this phone. Please try again."
    SignInProblem.AccountCheckOffline ->
        "You're signed in, but offline" to "This phone isn't connected to the internet. Turn on Wi-Fi or mobile data, then try again to check your account."
    SignInProblem.AccountCheckUnreachable ->
        "You're signed in, but BioMap Leyte didn't answer" to "The server didn't answer in time. Your internet may be slow. Wait a few seconds, then try again."
    SignInProblem.AccountCheckUnavailable ->
        "BioMap Leyte is busy" to "You're signed in, but the server couldn't check your account right now. Try again in a moment."
    SignInProblem.ServerNotConfigured ->
        "Sign-in isn't working on the server" to "BioMap Leyte's server can't check sign-ins right now. Please try again later."
    SignInProblem.SessionEnded ->
        "Couldn't open your account" to "BioMap Leyte didn't accept this sign-in. Please sign in again."
    SignInProblem.AccountCheckFailed ->
        "Couldn't check your account" to "Something unexpected came back from BioMap Leyte. Please try again."
}

/**
 * Signs in with Google and moves on (A1). [onSignedIn] gets whether Consent is still needed.
 * [onAlreadySignedIn]: this screen was opened while someone is already signed in.
 */
@Composable
fun SignInScreen(
    onBack: () -> Unit,
    onSignedIn: (needsConsent: Boolean) -> Unit,
    onAlreadySignedIn: () -> Unit,
    openingKey: String,
    viewModel: SignInViewModel = viewModel(key = "sign-in-$openingKey", factory = SignInViewModel.Factory),
) {
    val app = LocalContext.current.applicationContext as SentinelApplication
    val signedIn by app.authRepository.state.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(state) {
        val done = state as? SignInUiState.Done ?: return@LaunchedEffect
        onSignedIn(done.needsConsent)
        viewModel.onDoneHandled()
    }
    // Opened while signed in (and not in the middle of signing in): nothing to do here.
    LaunchedEffect(signedIn, state) {
        if (signedIn == AuthState.SignedIn && state == SignInUiState.Idle) onAlreadySignedIn()
    }

    LoginScreen(
        onBack = onBack,
        signInAvailable = AppConfig.signInAvailable,
        state = state,
        onSignIn = { viewModel.signIn(context) },
        onRetry = { viewModel.retry(context) },
        showDebugDetail = BuildConfig.DEBUG,
    )
}

/**
 * Sign-in, drawn from plain values so tests can check every state. Public accounts are
 * Google-only (business-logic v1.1): no email/password form, no sign-up form, no guest option.
 * When this build isn't set up for sign-in ([signInAvailable] false), the button is disabled
 * and says so: the app never acts as if someone signed in when nobody did.
 */
@Composable
fun LoginScreen(
    onBack: () -> Unit,
    signInAvailable: Boolean = false,
    state: SignInUiState = SignInUiState.Idle,
    onSignIn: () -> Unit = {},
    onRetry: () -> Unit = {},
    showDebugDetail: Boolean = false,
) {
    Column(Modifier.fillMaxSize().background(Paper)) {
        BackHeader(title = null, onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("Sign in", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
            if (!signInAvailable) {
                Notice(SIGN_IN_UNAVAILABLE_TITLE, SIGN_IN_UNAVAILABLE_TEXT)
                ChunkyButton(GOOGLE_SIGN_IN_LABEL, onClick = {}, style = ChunkyStyle.Outline, enabled = false, modifier = Modifier.fillMaxWidth())
                return@Column
            }

            Text(SIGN_IN_INTRO, style = MaterialTheme.typography.bodyLarge, color = Ink)
            when (state) {
                is SignInUiState.Working -> {
                    Text(
                        signInStepText(state.step),
                        style = MaterialTheme.typography.titleSmall,
                        color = Ink,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    DelayedLoadingIndicator(description = signInStepText(state.step))
                }
                is SignInUiState.Problem -> {
                    val (title, message) = signInProblemText(state.problem)
                    Notice(title, message, live = true)
                    if (showDebugDetail && state.debugDetail != null) {
                        Text("Debug: ${state.debugDetail}", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    ChunkyButton("Try again", onClick = onRetry, modifier = Modifier.fillMaxWidth())
                }
                SignInUiState.Idle, is SignInUiState.Done -> Unit
            }
            ChunkyButton(
                GOOGLE_SIGN_IN_LABEL,
                onClick = onSignIn,
                style = if (state is SignInUiState.Problem) ChunkyStyle.Outline else ChunkyStyle.Primary,
                enabled = state !is SignInUiState.Working,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Notice(title: String, text: String, live: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().background(Tint, RoundedCornerShape(14.dp)).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(SentinelIcons.Shield, contentDescription = null, tint = Brown, modifier = Modifier.size(22.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = Ink,
                modifier = if (live) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
            )
            Text(text, style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
    }
}
