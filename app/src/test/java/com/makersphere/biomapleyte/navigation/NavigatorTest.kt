package com.makersphere.biomapleyte.navigation

import com.makersphere.biomapleyte.config.FeatureFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test

/** Checks that switched-off pages can't be reached by any route through the Navigator. */
class NavigatorTest {

    @Before
    fun communityAndExploreAreOff() {
        assumeFalse("only meaningful while community is off", FeatureFlags.COMMUNITY_ENABLED)
        assumeFalse("only meaningful while explore is off", FeatureFlags.EXPLORE_ENABLED)
    }

    @Test
    fun hiddenPages_areDisabled() {
        listOf(Route.Feed, Route.Leaderboard, Route.Map, Route.Guide, Route.Detail("s1"), Route.SpeciesPage("eagle"))
            .forEach { assertFalse("$it", it.isEnabled) }
    }

    @Test
    fun bottomBarTabs_areMyObservationsAndProfile() =
        assertEquals(listOf(Route.FieldLog, Route.Profile), TabRoutes)

    @Test
    fun afterLogin_theAppLandsOnMyObservations() = assertEquals(Route.FieldLog, HomeRoute)

    @Test
    fun go_ignoresHiddenPages() {
        val nav = Navigator(Route.Profile)
        listOf(Route.Leaderboard, Route.Feed, Route.Map, Route.Guide, Route.Detail("s1"), Route.SpeciesPage("eagle"))
            .forEach(nav::go)
        assertEquals(listOf<Route>(Route.Profile), nav.stack.toList())
    }

    @Test
    fun reset_toAHiddenPage_keepsTheCurrentStack() {
        val nav = Navigator(Route.FieldLog)
        nav.go(Route.Capture)
        nav.reset(Route.Feed) // what "Ask the community" used to do
        nav.reset(Route.Map) // what "Submit sighting" used to do
        assertEquals(listOf(Route.FieldLog, Route.Capture), nav.stack.toList())
    }

    @Test
    fun back_neverLandsOnAHiddenPage() {
        val nav = Navigator(Route.FieldLog)
        nav.go(Route.Leaderboard)
        nav.go(Route.Detail("s1"))
        nav.go(Route.Capture)
        nav.back()
        assertEquals(Route.FieldLog, nav.current)
    }

    @Test
    fun restoringASavedStack_dropsHiddenPages() {
        val nav = Navigator(listOf(Route.Map, Route.Feed, Route.FieldLog, Route.Detail("s1"), Route.DraftEditor("abc")))
        assertEquals(listOf(Route.FieldLog, Route.DraftEditor("abc")), nav.stack.toList())
    }

    @Test
    fun restoringOnlyHiddenPages_startsAtWelcome() =
        assertEquals(listOf<Route>(Route.Welcome), Navigator(listOf(Route.Feed, Route.Map)).stack.toList())

    @Test
    fun normalPages_stillWork() {
        val nav = Navigator(Route.Profile)
        nav.reset(Route.FieldLog)
        nav.go(Route.DraftEditor("abc"))
        nav.back()
        assertEquals(listOf<Route>(Route.FieldLog), nav.stack.toList())
    }

    // ---- Splitting the tabs around the camera (pure, works for any count) ----

    @Test
    fun split_evenCount_isHalfAndHalf() {
        assertEquals(listOf("A") to listOf("B"), splitAroundCamera(listOf("A", "B")))
        assertEquals(listOf("A", "B") to listOf("C", "D"), splitAroundCamera(listOf("A", "B", "C", "D")))
    }

    @Test
    fun split_oddCount_putsTheExtraTabOnTheLeft() {
        assertEquals(listOf("A", "B") to listOf("C"), splitAroundCamera(listOf("A", "B", "C")))
        assertEquals(listOf("A") to emptyList<String>(), splitAroundCamera(listOf("A")))
    }

    @Test
    fun split_noTabs_isEmpty() =
        assertEquals(emptyList<String>() to emptyList<String>(), splitAroundCamera(emptyList<String>()))

    @Test
    fun aDraftOpenedAfterCapture_isMarkedJustSaved_butNotOneOpenedFromTheList() {
        val nav = Navigator(Route.FieldLog)
        nav.go(Route.DraftEditor("from-list"))
        assertEquals(Route.DraftEditor("from-list", justSaved = false), nav.current)

        nav.back()
        nav.go(Route.Capture)
        nav.openNewDraft("captured")
        assertEquals(Route.DraftEditor("captured", justSaved = true), nav.current)
    }

    // Android's back gesture/button (LT8 step 16, fix 1)

    @Test
    fun systemBack_onProfile_returnsToMyObservations() {
        val nav = Navigator(Route.FieldLog)
        nav.reset(Route.Profile) // the bottom-bar tab

        assertTrue(nav.handlesSystemBack)
        nav.systemBack()

        assertEquals(listOf<Route>(Route.FieldLog), nav.stack.toList())
    }

    @Test
    fun systemBack_onMyObservations_isLeftToAndroid_whichLeavesTheApp() {
        val nav = Navigator(Route.FieldLog)
        assertFalse(nav.handlesSystemBack)

        nav.systemBack()
        assertEquals(listOf<Route>(Route.FieldLog), nav.stack.toList())
    }

    @Test
    fun systemBack_onWelcome_isLeftToAndroid() = assertFalse(Navigator(Route.Welcome).handlesSystemBack)

    @Test
    fun systemBack_stillClosesTheCameraTheEditorAndSignIn() {
        val nav = Navigator(Route.FieldLog)
        nav.go(Route.Capture)
        nav.systemBack()
        assertEquals(Route.FieldLog, nav.current)

        nav.go(Route.DraftEditor("a"))
        nav.systemBack()
        assertEquals(Route.FieldLog, nav.current)

        val fromWelcome = Navigator(Route.Welcome)
        fromWelcome.go(Route.Login)
        fromWelcome.systemBack()
        assertEquals(Route.Welcome, fromWelcome.current)
    }

    @Test
    fun systemBack_fromAPageOpenedOnProfile_returnsToProfileFirst() {
        val nav = Navigator(Route.Profile)
        nav.go(Route.PrivacyNotice)

        nav.systemBack()
        assertEquals(Route.Profile, nav.current)
        nav.systemBack()
        assertEquals(Route.FieldLog, nav.current)
    }

    @Test
    fun consent_isAlwaysReachable_andBackReturnsWhereItWasOpened() {
        assertTrue(Route.Consent.isEnabled)

        // After sign-in: home, then Consent on top.
        val afterSignIn = Navigator(listOf(Route.Welcome, Route.Login))
        afterSignIn.reset(HomeRoute)
        afterSignIn.go(Route.Consent)
        afterSignIn.systemBack()
        assertEquals(listOf<Route>(Route.FieldLog), afterSignIn.stack.toList())

        // From Profile ("Consent needed").
        val fromProfile = Navigator(Route.Profile)
        fromProfile.go(Route.Consent)
        fromProfile.systemBack()
        assertEquals(Route.Profile, fromProfile.current)
    }

    @Test
    fun signIn_isReachableFromProfile_afterGetStarted() {
        val nav = Navigator(Route.FieldLog) // a later launch after "Get started"
        nav.reset(Route.Profile)
        nav.go(Route.Login)
        assertEquals(Route.Login, nav.current)
        nav.systemBack()
        assertEquals(Route.Profile, nav.current)
    }
}
