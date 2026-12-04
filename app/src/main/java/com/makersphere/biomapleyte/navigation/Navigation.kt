package com.makersphere.biomapleyte.navigation

import androidx.compose.runtime.mutableStateListOf

// Every page in the app. "data object" = a page with no extra info.
// "data class" = a page that needs to know WHICH sighting/species to show.
sealed interface Route {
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
    data object Leaderboard : Route
}

val TabRoutes: List<Route> = listOf(Route.Map, Route.Feed, Route.Guide, Route.Profile)

/**
 * A simple "back stack": a list of pages, newest last.
 * go()    = open a page on top
 * back()  = close the top page
 * reset() = jump to a tab and forget everything else
 */
class Navigator(start: Route) {
    val stack = mutableStateListOf(start)

    val current: Route
        get() = stack[stack.lastIndex]

    fun go(route: Route) {
        stack.add(route)
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun reset(route: Route) {
        stack.clear()
        stack.add(route)
    }
}
