package com.makersphere.biomapleyte.navigation

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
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

    /** Edits one local Draft. Carries only its uuid; the editor loads the rest from the database. */
    data class DraftEditor(val draftUuid: String) : Route
    data object Leaderboard : Route
}

val TabRoutes: List<Route> = listOf(Route.Map, Route.Feed, Route.Guide, Route.Profile)

/**
 * A simple "back stack": a list of pages, newest last.
 * go()    = open a page on top
 * back()  = close the top page
 * reset() = jump to a tab and forget everything else
 */
class Navigator(initial: List<Route>) {
    constructor(start: Route) : this(listOf(start))

    val stack = mutableStateListOf<Route>().apply { addAll(initial) }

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

    companion object {
        /** How rememberSaveable stores the back stack across rotation: as the list of pages. */
        val Saver: Saver<Navigator, Any> = listSaver(
            save = { it.stack.toList() },
            restore = { Navigator(it) },
        )
    }
}
