package com.makersphere.biomapleyte.navigation

import com.makersphere.biomapleyte.config.FeatureFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test

/** Checks that switched-off community pages can't be reached by any route through the Navigator. */
class NavigatorTest {

    @Before
    fun communityIsOff() = assumeFalse("only meaningful while community is off", FeatureFlags.COMMUNITY_ENABLED)

    @Test
    fun communityPages_areDisabled() {
        assertFalse(Route.Feed.isEnabled)
        assertFalse(Route.Leaderboard.isEnabled)
    }

    @Test
    fun bottomBarTabs_leaveOutFeed() = assertEquals(listOf(Route.Map, Route.Guide, Route.Profile), TabRoutes)

    @Test
    fun go_ignoresHiddenPages() {
        val nav = Navigator(Route.Profile)
        nav.go(Route.Leaderboard)
        nav.go(Route.Feed)
        assertEquals(listOf<Route>(Route.Profile), nav.stack.toList())
    }

    @Test
    fun reset_toAHiddenPage_keepsTheCurrentStack() {
        val nav = Navigator(Route.Map)
        nav.go(Route.Capture)
        nav.reset(Route.Feed) // what "Ask the community" used to do
        assertEquals(listOf(Route.Map, Route.Capture), nav.stack.toList())
    }

    @Test
    fun back_neverLandsOnAHiddenPage() {
        val nav = Navigator(Route.Map)
        nav.go(Route.Leaderboard)
        nav.go(Route.Capture)
        nav.back()
        assertEquals(Route.Map, nav.current)
    }

    @Test
    fun restoringASavedStack_dropsHiddenPages() {
        val nav = Navigator(listOf(Route.Feed, Route.Detail("s1"), Route.Leaderboard))
        assertEquals(listOf<Route>(Route.Detail("s1")), nav.stack.toList())
    }

    @Test
    fun restoringOnlyHiddenPages_startsAtWelcome() =
        assertEquals(listOf<Route>(Route.Welcome), Navigator(listOf(Route.Feed)).stack.toList())

    @Test
    fun normalPages_stillWork() {
        val nav = Navigator(Route.Profile)
        nav.go(Route.FieldLog)
        nav.go(Route.DraftEditor("abc"))
        nav.back()
        assertEquals(Route.FieldLog, nav.current)
        nav.reset(Route.Map)
        assertEquals(listOf<Route>(Route.Map), nav.stack.toList())
    }
}
