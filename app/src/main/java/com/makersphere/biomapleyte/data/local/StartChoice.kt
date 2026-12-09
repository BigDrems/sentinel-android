package com.makersphere.biomapleyte.data.local

import android.content.Context

/**
 * Remembers, on this phone only, that the user tapped "Get started" (local-only mode), so later
 * launches open My Observations instead of Welcome, even after the app was closed or killed.
 *
 * Holds that one yes/no and nothing else: no account data. It is cleared with the app's data
 * (Welcome shows again after a fresh install or "Clear data"), and it is excluded from backup
 * and device transfer (`data_extraction_rules.xml`, `backup_rules.xml`).
 */
class StartChoice(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** True once "Get started" has been tapped on this install. */
    val localStartChosen: Boolean
        get() = prefs.getBoolean(KEY_LOCAL_START, false)

    /** Called when "Get started" is tapped. Written in the background; the tap doesn't wait for it. */
    fun chooseLocalStart() {
        prefs.edit().putBoolean(KEY_LOCAL_START, true).apply()
    }

    companion object {
        /** The file name (`shared_prefs/start_choice.xml`) the backup rules exclude. */
        const val FILE = "start_choice"
        private const val KEY_LOCAL_START = "local_start_chosen"
    }
}
