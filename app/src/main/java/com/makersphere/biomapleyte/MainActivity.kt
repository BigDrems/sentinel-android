package com.makersphere.biomapleyte

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.makersphere.biomapleyte.config.FeatureFlags
import com.makersphere.biomapleyte.data.account.ProfileState
import com.makersphere.biomapleyte.data.local.StartChoice
import com.makersphere.biomapleyte.navigation.HomeRoute
import com.makersphere.biomapleyte.navigation.Navigator
import com.makersphere.biomapleyte.navigation.Route
import com.makersphere.biomapleyte.navigation.TabRoutes
import com.makersphere.biomapleyte.ui.components.CameraBlack
import com.makersphere.biomapleyte.ui.components.SentinelBottomBar
import com.makersphere.biomapleyte.ui.components.WelcomeBrown
import com.makersphere.biomapleyte.ui.screens.AnalysisScreen
import com.makersphere.biomapleyte.ui.screens.CaptureScreen
import com.makersphere.biomapleyte.ui.screens.ConsentScreen
import com.makersphere.biomapleyte.ui.screens.DetailScreen
import com.makersphere.biomapleyte.ui.screens.DraftEditorScreen
import com.makersphere.biomapleyte.ui.screens.FeedScreen
import com.makersphere.biomapleyte.ui.screens.FieldLogScreen
import com.makersphere.biomapleyte.ui.screens.GuideScreen
import com.makersphere.biomapleyte.ui.screens.LeaderboardScreen
import com.makersphere.biomapleyte.ui.screens.MapScreen
import com.makersphere.biomapleyte.ui.screens.NeedsChangesScreen
import com.makersphere.biomapleyte.ui.screens.PrivacyNoticeScreen
import com.makersphere.biomapleyte.ui.screens.ProfileScreen
import com.makersphere.biomapleyte.ui.screens.SignInScreen
import com.makersphere.biomapleyte.ui.screens.SpeciesScreen
import com.makersphere.biomapleyte.ui.screens.WelcomeScreen
import com.makersphere.biomapleyte.ui.theme.CardWhite
import com.makersphere.biomapleyte.ui.theme.Paper
import com.makersphere.biomapleyte.ui.theme.SentinelTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Read once per launch: one-line files, so reading them here doesn't delay the first frame.
        val startChoice = StartChoice(this)
        val app = application as SentinelApplication
        // Someone who signed in has passed Welcome too. Only the session file's existence is
        // checked here; nothing is decrypted on the main thread.
        val startAtHome = startChoice.localStartChosen || app.sessionStore.hasSession()
        // A new launch (not a rotation): if someone is signed in, check their Consent in the
        // background, so a new Privacy Notice is noticed (A1-2).
        if (savedInstanceState == null) app.accountRepository.refreshInBackground()
        setContent {
            SentinelTheme {
                SentinelApp(startAtHome = startAtHome, onLocalStartChosen = startChoice::chooseLocalStart)
            }
        }
    }
}

/**
 * [startAtHome]: "Get started" was tapped on an earlier launch (StartChoice), so the app opens
 * on My Observations instead of Welcome. [onLocalStartChosen] remembers that tap.
 */
@Composable
fun SentinelApp(startAtHome: Boolean = false, onLocalStartChosen: () -> Unit = {}) {
    // Saveable: rotating the phone keeps the open pages instead of going back to the first one.
    val nav = rememberSaveable(saver = Navigator.Saver) { Navigator(if (startAtHome) HomeRoute else Route.Welcome) }
    val current = nav.current

    // Android's back gesture/button: closes the top page; from Profile, back to My Observations.
    // Not handled on My Observations or Welcome, so Android leaves the app there.
    BackHandler(enabled = nav.handlesSystemBack) { nav.systemBack() }

    // Set when the Draft editor closes itself after Save, so My Observations says "Draft saved".
    // Saveable: a rotation in between doesn't lose it.
    var draftSavedNotice by rememberSaveable { mutableStateOf(false) }

    // Each opening of sign-in and Consent gets its own ViewModel (and saved form); a rotation
    // keeps the same one. Saveable, so a rotation doesn't count as a new opening.
    var signInOpening by rememberSaveable { mutableIntStateOf(0) }
    var consentOpening by rememberSaveable { mutableIntStateOf(0) }
    fun openSignIn() {
        signInOpening++
        nav.go(Route.Login)
    }
    fun openConsent() {
        consentOpening++
        nav.go(Route.Consent)
    }

    // When the server says Consent is missing or outdated (first sign-in, or a new Privacy
    // Notice), open Consent once per launch. Never over the camera, the editor or sign-in.
    val app = LocalContext.current.applicationContext as SentinelApplication
    val profile by app.accountRepository.profile.collectAsStateWithLifecycle()
    var consentPrompted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(current) { if (current == Route.Consent) consentPrompted = true }
    LaunchedEffect(profile, current) {
        val loaded = profile as? ProfileState.Loaded ?: return@LaunchedEffect
        val busy = current == Route.Welcome || current == Route.Login || current == Route.Consent ||
            current == Route.Capture || current is Route.DraftEditor
        if (!loaded.profile.consentCurrent && !consentPrompted && !busy) {
            consentPrompted = true
            openConsent()
        }
    }

    // Color behind the status bar (top) and gesture bar (bottom)
    val topColor = when (current) {
        Route.Welcome, Route.Profile -> WelcomeBrown
        Route.Capture -> CameraBlack
        else -> Paper
    }
    val bottomColor = when (current) {
        Route.Welcome -> WelcomeBrown
        Route.Capture -> CameraBlack
        else -> CardWhite
    }

    Column(Modifier.fillMaxSize().background(bottomColor)) {
        Box(Modifier.fillMaxWidth().background(topColor).statusBarsPadding())

        Box(Modifier.weight(1f).fillMaxWidth().background(Paper).imePadding()) {
            // "when" picks which screen to draw for the current page
            when (current) {
                Route.Welcome -> WelcomeScreen(
                    // No account needed to capture Drafts on this phone. This is not a
                    // signed-in state: Profile says "Not signed in" and nothing syncs.
                    onGetStarted = {
                        onLocalStartChosen() // later launches skip Welcome
                        nav.reset(HomeRoute)
                    },
                    onSignIn = ::openSignIn,
                )
                // Sign in with Google (A1). Disabled when this build isn't set up for sign-in.
                Route.Login -> SignInScreen(
                    onBack = { nav.back() },
                    onSignedIn = { needsConsent ->
                        nav.reset(HomeRoute)
                        if (needsConsent) openConsent()
                    },
                    onAlreadySignedIn = { if (nav.current == Route.Login) nav.reset(HomeRoute) },
                    openingKey = signInOpening.toString(),
                )
                // Back or "Not now" keeps the user signed in; local capture still works without Consent.
                Route.Consent -> ConsentScreen(
                    onBack = { nav.back() },
                    onDone = { nav.reset(HomeRoute) },
                    onSignInAgain = {
                        nav.reset(HomeRoute)
                        openSignIn()
                    },
                    // The in-app Privacy Notice (the web app isn't deployed yet). Back returns to
                    // this same Consent opening, so the form is still filled in.
                    onReadNotice = { nav.go(Route.PrivacyNotice) },
                    openingKey = consentOpening.toString(),
                )
                // Map, Guide, Detail and Species are unreachable while Explore is off.
                Route.Map -> if (FeatureFlags.EXPLORE_ENABLED) MapScreen(onOpenSighting = { id -> nav.go(Route.Detail(id)) })
                // Unreachable while community is off: the Navigator never opens it.
                Route.Feed -> if (FeatureFlags.COMMUNITY_ENABLED) FeedScreen(
                    onOpenSighting = { id -> nav.go(Route.Detail(id)) },
                    onLeaderboard = { nav.go(Route.Leaderboard) },
                )
                Route.Guide -> if (FeatureFlags.EXPLORE_ENABLED) GuideScreen(onOpenSpecies = { id -> nav.go(Route.SpeciesPage(id)) })
                Route.Profile -> ProfileScreen(
                    onFieldLog = { nav.reset(Route.FieldLog) }, // switches to the My Observations tab
                    onPrivacyNotice = { nav.go(Route.PrivacyNotice) },
                    onSignIn = ::openSignIn,
                    onReviewConsent = ::openConsent,
                )
                Route.Capture -> CaptureScreen(
                    onClose = { nav.back() },
                    // The photo is already a saved Draft: open its editor in place of the camera.
                    onPhotoTaken = { draftUuid -> nav.openNewDraft(draftUuid) },
                )
                // Prototype with fake AI guesses: unreachable while Explore is off.
                is Route.Analysis -> if (FeatureFlags.EXPLORE_ENABLED) AnalysisScreen(
                    lowConfidence = current.lowConfidence,
                    onBack = { nav.back() },
                    onSubmit = {
                        if (FeatureFlags.EXPLORE_ENABLED) {
                            nav.reset(Route.Map)
                            nav.go(Route.Detail("s1"))
                        } else {
                            nav.reset(Route.FieldLog) // no syncing yet: the capture is already a Draft there
                        }
                    },
                    onSaveDraft = { nav.reset(Route.FieldLog) },
                    onAskCommunity = { nav.reset(Route.Feed) }, // hidden, and ignored, while community is off
                    onRetake = { nav.back() },
                )
                is Route.Detail -> if (FeatureFlags.EXPLORE_ENABLED) DetailScreen(
                    sightingId = current.sightingId,
                    onBack = { nav.back() },
                    onOpenSpecies = { id -> nav.go(Route.SpeciesPage(id)) },
                )
                is Route.SpeciesPage -> if (FeatureFlags.EXPLORE_ENABLED) SpeciesScreen(
                    speciesId = current.speciesId,
                    onBack = { nav.back() },
                    onSeeOnMap = { nav.reset(Route.Map) },
                    onSawOne = { nav.go(Route.Capture) },
                )
                Route.FieldLog -> FieldLogScreen(
                    onCapture = { nav.go(Route.Capture) },
                    onOpenDraft = { uuid -> nav.go(Route.DraftEditor(uuid)) },
                    onOpenObservation = { uuid -> nav.go(Route.ObservationEditor(uuid)) },
                    draftSaved = draftSavedNotice,
                    onDraftSavedShown = { draftSavedNotice = false },
                )
                is Route.DraftEditor -> DraftEditorScreen(
                    draftUuid = current.draftUuid,
                    onClose = { nav.back() },
                    justSaved = current.justSaved,
                    // Save worked: back to My Observations (always the page under the editor), which confirms it.
                    onSaved = {
                        draftSavedNotice = true
                        nav.back()
                    },
                )
                is Route.ObservationEditor -> NeedsChangesScreen(
                    observationId = current.observationId,
                    onBack = { nav.back() },
                    onSaved = { nav.back() },
                )
                Route.PrivacyNotice -> PrivacyNoticeScreen(onBack = { nav.back() })
                // Unreachable while community is off: the Navigator never opens it.
                Route.Leaderboard -> if (FeatureFlags.COMMUNITY_ENABLED) LeaderboardScreen(
                    onBack = { nav.back() },
                    onGoSpot = { nav.go(Route.Capture) },
                )
            }
        }

        if (current in TabRoutes) {
            SentinelBottomBar(
                current = current,
                onTab = { tab -> nav.reset(tab) },
                onCapture = { nav.go(Route.Capture) },
            )
        }

        Box(Modifier.fillMaxWidth().navigationBarsPadding())
    }
}
