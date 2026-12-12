package com.makersphere.biomapleyte.navigation

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import com.makersphere.biomapleyte.config.FeatureFlags
import java.io.Serializable

// Every page in the app. "data object" = a page with no extra info.
// "data class" = a page that needs to know WHICH sighting/species/draft to show.
// Serializable lets Android save the open pages when the phone rotates (see Navigator.Saver).
sealed interface Route : Serializable {
    data object Welcome : Route
    data object Login : Route

    // The 4 tabs in the bottom bar
    data object Map : Route
    data object Feed : Route
    data object Guide : Route
    data object Profile : Route

    data object Capture : Route
    data class Analysis(val lowConfidence: Boolean = false) : Route
    data class Detail(val sightingId: String) : Route
    data class SpeciesPage(val speciesId: String) : Route
    data object FieldLog : Route

    /**
     * Edits one local Draft. Carries only its uuid; the editor loads the rest from the database.
     * [justSaved]: the camera saved it a moment ago, so the editor confirms "Draft saved on this phone".
     */
    data class DraftEditor(val draftUuid: String, val justSaved: Boolean = false) : Route
    data class ObservationEditor(val observationId: String) : Route
    data object Leaderboard : Route

    /** The Privacy Notice text inside the app (data/legal/PrivacyNoticeV1), from Profile or Consent. */
    data object PrivacyNotice : Route

    /**
     * Contributor Consent (A1): accept the current Privacy Notice and CC BY-NC 4.0, set the
     * display name and attribution. Opened after sign-in, from Profile, or once per launch when
     * the server says Consent is missing or outdated.
     */
    data object Consent : Route
}

/** False for pages that are switched off (see FeatureFlags). The Navigator never opens them. */
val Route.isEnabled: Boolean
    get() = when (this) {
        Route.Feed, Route.Leaderboard -> FeatureFlags.COMMUNITY_ENABLED
        Route.Map, Route.Guide, is Route.SpeciesPage, is Route.Detail, is Route.Analysis -> FeatureFlags.EXPLORE_ENABLED
        else -> true
    }

/** Where the app goes after login: the Map when Explore is on, otherwise My Observations. */
val HomeRoute: Route
    get() = if (Route.Map.isEnabled) Route.Map else Route.FieldLog

/** The tabs in the bottom bar, left to right, without switched-off ones. FieldLog = "My Observations". */
val TabRoutes: List<Route> =
    listOf(Route.FieldLog, Route.Map, Route.Feed, Route.Guide, Route.Profile).filter { it.isEnabled }

/**
 * Splits the tabs into the left and right side of the camera button. With an odd number,
 * the left side gets the extra tab; the bar still gives both sides the same total width.
 */
fun <T> splitAroundCamera(tabs: List<T>): Pair<List<T>, List<T>> {
    val leftCount = (tabs.size + 1) / 2
    return tabs.take(leftCount) to tabs.drop(leftCount)
}

/**
 * A simple "back stack": a list of pages, newest last.
 * go()    = open a page on top
 * back()  = close the top page
 * reset() = jump to a tab and forget everything else
 *
 * Switched-off pages (Route.isEnabled == false) are never added, so neither a button nor
 * the back gesture can land on one.
 */
class Navigator(initial: List<Route>) {
    constructor(start: Route) : this(listOf(start))

    val stack = mutableStateListOf<Route>().apply {
        addAll(initial.filter { it.isEnabled })
        if (isEmpty()) add(Route.Welcome) // only if every saved page was switched off
    }

    val current: Route
        get() = stack[stack.lastIndex]

    fun go(route: Route) {
        if (route.isEnabled) stack.add(route)
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    /**
     * Whether Android's back gesture/button is handled here. False on the start tab
     * ([HomeRoute], My Observations) and on Welcome, so Android leaves the app there.
     */
    val handlesSystemBack: Boolean
        get() = stack.size > 1 || isOtherTab(current)

    /**
     * Android's back gesture/button: closes the top page (camera, Draft editor, sign-in…);
     * on another bottom-bar tab (Profile) it returns to the start tab.
     */
    fun systemBack() {
        when {
            stack.size > 1 -> back()
            isOtherTab(current) -> reset(HomeRoute)
        }
    }

    private fun isOtherTab(route: Route) = route in TabRoutes && route != HomeRoute

    /** Swaps the top page for another, so back skips the old one. */
    fun replaceTop(route: Route) {
        if (!route.isEnabled) return
        stack[stack.lastIndex] = route
    }

    /**
     * After a capture: the camera page becomes the new Draft's editor. Back from the editor
     * returns to where the camera was opened from, not to a camera that is already closed.
     */
    fun openNewDraft(draftUuid: String) = replaceTop(Route.DraftEditor(draftUuid, justSaved = true))

    fun reset(route: Route) {
        if (!route.isEnabled) return
        stack.clear()
        stack.add(route)
    }

    companion object {
        /** How rememberSaveable stores the back stack across rotation: as the list of pages. */
        val Saver: Saver<Navigator, Any> = listSaver(
            save = { it.stack.toList() },
            restore = { Navigator(it) },
        )
    }
}
