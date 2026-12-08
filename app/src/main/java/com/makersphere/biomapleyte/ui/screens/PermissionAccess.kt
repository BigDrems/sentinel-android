package com.makersphere.biomapleyte.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.core.app.ActivityCompat

/** Whether the app may use a permission, and what the screen can still do if it may not. */
enum class PermissionAccess {
    Granted,

    /** Not allowed yet, but Android will still show its popup if we ask. */
    CanAsk,

    /** The user said no and Android won't ask again ("don't ask again"). Only Settings can change it. */
    Blocked,
}

/**
 * Decides which permission page to show.
 *
 * @param granted the permission is allowed right now.
 * @param deniedAfterAsking we asked during this visit to the screen and the answer was no.
 *   (When the permission is blocked, Android answers no at once, without showing anything.)
 * @param canAskAgain Android's `shouldShowRequestPermissionRationale`. It is false both before
 *   the first request and once the permission is blocked, so it means "blocked" only after a no.
 *
 * Known gap: closing Android's popup without choosing (Back, or tapping outside) also gives
 * no + false, so it shows Blocked once. Opening the screen again asks again, and Android then
 * shows its popup if the permission isn't really blocked.
 */
fun permissionAccess(granted: Boolean, deniedAfterAsking: Boolean, canAskAgain: Boolean): PermissionAccess = when {
    granted -> PermissionAccess.Granted
    deniedAfterAsking && !canAskAgain -> PermissionAccess.Blocked
    else -> PermissionAccess.CanAsk
}

/** True if Android will still show its popup for any of these permissions. */
internal fun Context.canAskAgain(vararg permissions: String): Boolean {
    // Without an Activity we can't tell; assume asking still works rather than claim "blocked".
    val activity = findActivity() ?: return true
    return permissions.any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
}

/** The Activity behind a Compose context, which may be wrapped (for example by a theme). */
internal fun Context.findActivity(): Activity? {
    var context: Context? = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}
