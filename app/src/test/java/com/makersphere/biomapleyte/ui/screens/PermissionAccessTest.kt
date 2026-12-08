package com.makersphere.biomapleyte.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Which permission page to show. The hard case is "don't ask again": Android then says no at
 * once without a popup, so offering "Allow" would be a button that does nothing.
 */
class PermissionAccessTest {

    @Test
    fun granted_isGranted_whateverElseIsTrue() {
        assertEquals(PermissionAccess.Granted, permissionAccess(granted = true, deniedAfterAsking = false, canAskAgain = false))
        assertEquals(PermissionAccess.Granted, permissionAccess(granted = true, deniedAfterAsking = true, canAskAgain = false))
    }

    @Test
    fun beforeTheFirstRequest_canAsk() =
        // Android's hint is false before anything was asked; that must not read as blocked.
        assertEquals(PermissionAccess.CanAsk, permissionAccess(granted = false, deniedAfterAsking = false, canAskAgain = false))

    @Test
    fun deniedOnce_canAskAgain() =
        assertEquals(PermissionAccess.CanAsk, permissionAccess(granted = false, deniedAfterAsking = true, canAskAgain = true))

    @Test
    fun deniedAndAndroidWontAskAgain_isBlocked() =
        assertEquals(PermissionAccess.Blocked, permissionAccess(granted = false, deniedAfterAsking = true, canAskAgain = false))

    @Test
    fun blockedThenAllowedInSettings_isGranted() =
        // Back from Settings: the screen re-checks the permission on resume.
        assertEquals(PermissionAccess.Granted, permissionAccess(granted = true, deniedAfterAsking = true, canAskAgain = false))
}
