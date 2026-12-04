package com.example.sentinel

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.example.sentinel.navigation.Navigator
import com.example.sentinel.navigation.Route
import com.example.sentinel.navigation.TabRoutes
import com.example.sentinel.ui.components.CameraBlack
import com.example.sentinel.ui.components.SentinelBottomBar
import com.example.sentinel.ui.components.WelcomeBrown
import com.example.sentinel.ui.screens.AnalysisScreen
import com.example.sentinel.ui.screens.CaptureScreen
import com.example.sentinel.ui.screens.DetailScreen
import com.example.sentinel.ui.screens.FeedScreen
import com.example.sentinel.ui.screens.FieldLogScreen
import com.example.sentinel.ui.screens.GuideScreen
import com.example.sentinel.ui.screens.LeaderboardScreen
import com.example.sentinel.ui.screens.LoginScreen
import com.example.sentinel.ui.screens.MapScreen
import com.example.sentinel.ui.screens.ProfileScreen
import com.example.sentinel.ui.screens.SpeciesScreen
import com.example.sentinel.ui.screens.WelcomeScreen
import com.example.sentinel.ui.theme.CardWhite
import com.example.sentinel.ui.theme.Paper
import com.example.sentinel.ui.theme.SentinelTheme
import com.example.sentinel.data.SightingState

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SentinelTheme {
                SentinelApp()
            }
        }
    }
}

@Composable
fun SentinelApp() {
    val nav = remember { Navigator(Route.Welcome) }
    val current = nav.current

    // Android's back gesture/button closes the top page
    BackHandler(enabled = nav.stack.size > 1) { nav.back() }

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
                    onGetStarted = { nav.go(Route.Login) },
                    onHaveAccount = { nav.go(Route.Login) },
                )
                Route.Login -> LoginScreen(
                    onBack = { nav.back() },
                    onLoggedIn = { nav.reset(Route.Map) },
                )
                Route.Map -> MapScreen(onOpenSighting = { id -> nav.go(Route.Detail(id)) })
                Route.Feed -> FeedScreen(
                    onOpenSighting = { id -> nav.go(Route.Detail(id)) },
                    onLeaderboard = { nav.go(Route.Leaderboard) },
                )
                Route.Guide -> GuideScreen(onOpenSpecies = { id -> nav.go(Route.SpeciesPage(id)) })
                Route.Profile -> ProfileScreen(
                    onFieldLog = { nav.go(Route.FieldLog) },
                    onLeaderboard = { nav.go(Route.Leaderboard) },
                    onLogOut = { nav.reset(Route.Welcome) },
                )
                Route.Capture -> CaptureScreen(
                    onClose = { nav.back() },
                    onPhotoTaken = { nav.go(Route.Analysis(lowConfidence = false)) },
                    onSavedOffline = {
                        nav.back()
                        nav.go(Route.FieldLog)
                    },
                )
                is Route.Analysis -> AnalysisScreen(
                    lowConfidence = current.lowConfidence,
                    onBack = { nav.back() },
                    onSubmit = {
                        nav.reset(Route.Map)
                        nav.go(Route.Detail("s1"))
                    },
                    onSaveDraft = {
                        nav.reset(Route.Profile)
                        nav.go(Route.FieldLog)
                    },
                    onAskCommunity = { nav.reset(Route.Feed) },
                    onRetake = { nav.back() },
                )
                is Route.Detail -> DetailScreen(
                    sightingId = current.sightingId,
                    onBack = { nav.back() },
                    onOpenSpecies = { id -> nav.go(Route.SpeciesPage(id)) },
                )
                is Route.SpeciesPage -> SpeciesScreen(
                    speciesId = current.speciesId,
                    onBack = { nav.back() },
                    onSeeOnMap = { nav.reset(Route.Map) },
                    onSawOne = { nav.go(Route.Capture) },
                )
                Route.FieldLog -> FieldLogScreen(
                    onBack = { nav.back() },
                    onOpen = { s ->
                        if (s.state == SightingState.Draft) nav.go(Route.Analysis(s.lowConfidence))
                        else nav.go(Route.Detail(s.id))
                    },
                    onCapture = { nav.go(Route.Capture) },
                )
                Route.Leaderboard -> LeaderboardScreen(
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
