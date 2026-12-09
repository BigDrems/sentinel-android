package com.makersphere.biomapleyte

import android.content.Context
import com.makersphere.biomapleyte.data.local.StartChoice
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Removes every Draft and its photo through the app's own repository, so each test starts
 * from "No drafts yet". Deleting `sentinel.db` is not enough once an earlier test in the
 * same process has opened it: Room keeps using the open file (found 2026-12-08, Milestone 4).
 */
fun clearDrafts(context: Context) = runBlocking {
    val repository = (context.applicationContext as SentinelApplication).draftRepository
    repository.drafts.first().forEach { repository.delete(it.observation.uuid) }
}

/**
 * Forgets that "Get started" was tapped, so the next launch shows Welcome again, as on a fresh
 * install. Without it, the second test in a run would start on My Observations (StartChoice).
 */
fun clearStartChoice(context: Context) {
    context.getSharedPreferences(StartChoice.FILE, Context.MODE_PRIVATE).edit().clear().commit()
}
