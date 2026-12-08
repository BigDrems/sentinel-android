package com.makersphere.biomapleyte.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.compose.CameraXViewfinder
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.makersphere.biomapleyte.config.FeatureFlags
import com.makersphere.biomapleyte.location.hasAnyLocation
import com.makersphere.biomapleyte.ui.components.BantaySays
import com.makersphere.biomapleyte.ui.components.Bantay
import com.makersphere.biomapleyte.ui.components.BackHeader
import com.makersphere.biomapleyte.ui.components.CameraBlack
import com.makersphere.biomapleyte.ui.components.ChunkyButton
import com.makersphere.biomapleyte.ui.components.ChunkyCard
import com.makersphere.biomapleyte.ui.components.ChunkyStyle
import com.makersphere.biomapleyte.ui.components.PhotoBlock
import com.makersphere.biomapleyte.ui.components.ScrollPage
import com.makersphere.biomapleyte.ui.components.SectionLabel
import com.makersphere.biomapleyte.ui.components.SentinelIcons
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.CardWhite
import com.makersphere.biomapleyte.ui.theme.Gold
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.Line
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Paper
import com.makersphere.biomapleyte.ui.theme.ScientificName
import com.makersphere.biomapleyte.ui.theme.Tint
import kotlin.math.ceil
import kotlinx.coroutines.delay

private val SoftText = Color(0xFFE2D6C6)

// Android needs both in one request, so the user can choose "Precise" or "Approximate".
private val LocationPermissions = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

/**
 * Entry point for capturing a sighting. Asks for the camera permission when it opens,
 * then shows the camera (allowed) or an explanation (not allowed).
 */
@Composable
fun CaptureScreen(onClose: () -> Unit, onPhotoTaken: (draftUuid: String) -> Unit) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(hasCameraPermission(context)) }
    // Saveable: after a rotation we still know the user already said no.
    var denied by rememberSaveable { mutableStateOf(false) }
    // Saveable: ask on its own only once per visit. Asking again after a rotation, while
    // Android's popup may still be open, is answered "no" at once, and the page wrongly
    // showed "Camera is blocked" (found by RecreationTest, LT8 Milestone 4).
    var asked by rememberSaveable { mutableStateOf(false) }

    // Shows Android's permission popup; the block runs with the user's answer.
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        if (!granted) denied = true
    }

    // Ask once, when this screen opens.
    LaunchedEffect(Unit) {
        if (!hasPermission && !asked) {
            asked = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Check again when the user comes back, e.g. from the Settings app.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasPermission = hasCameraPermission(context)
    }

    val access = permissionAccess(hasPermission, denied, context.canAskAgain(Manifest.permission.CAMERA))
    if (access == PermissionAccess.Granted) {
        CameraContent(onClose = onClose, onPhotoTaken = onPhotoTaken)
    } else {
        CameraPermissionNeeded(
            access = access,
            onAllow = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onOpenSettings = { openAppSettings(context) },
            onClose = onClose,
        )
    }
}

private fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** Opens this app's page in Android Settings (package:com.makersphere.biomapleyte). */
private fun openAppSettings(context: Context) {
    val appUri = Uri.fromParts("package", context.packageName, null)
    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri))
}

/** Opens the phone's Location settings, where Location can be switched on. */
private fun openLocationSettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
}

/**
 * Shown instead of the viewfinder while the camera permission is missing. CanAsk offers
 * Android's popup; Blocked offers only Settings, because asking again would do nothing.
 */
@Composable
internal fun CameraPermissionNeeded(
    access: PermissionAccess,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
) {
    val blocked = access == PermissionAccess.Blocked
    Column(Modifier.fillMaxSize().background(CameraBlack).padding(16.dp)) {
        DarkCircle(SentinelIcons.Close, "Close camera", onClose)

        // Scrolls so nothing is cut off on small screens or with large text
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Bantay(120.dp)
            Text(
                if (blocked) "Camera is blocked" else "Camera access needed",
                style = MaterialTheme.typography.headlineMedium,
                color = Paper,
                textAlign = TextAlign.Center,
                // Announced when it changes from "needed" to "blocked" after the user says no.
                modifier = Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
            )
            Text(
                "BioMap Leyte needs the camera to photograph wildlife. Photos stay on this phone.",
                style = MaterialTheme.typography.bodyLarge,
                color = SoftText,
                textAlign = TextAlign.Center,
            )
            if (blocked) {
                Text(
                    "Android won't ask again. Open Settings, tap Permissions, then Camera, and choose Allow.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SoftText,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        if (blocked) {
            ChunkyButton("Open Settings", onClick = onOpenSettings, modifier = Modifier.fillMaxWidth())
        } else {
            ChunkyButton("Allow camera", onClick = onAllow, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            ChunkyButton("Open Settings", onClick = onOpenSettings, style = ChunkyStyle.Outline, modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * The live camera. CaptureViewModel does the camera and location work; this only draws its
 * state and asks for the location permission (photos still work if the answer is no).
 */
@Composable
private fun CameraContent(
    onClose: () -> Unit,
    onPhotoTaken: (draftUuid: String) -> Unit,
    viewModel: CaptureViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Opens the camera now; leaving this screen cancels the effect, which closes it.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) { viewModel.runCamera(lifecycleOwner) }

    // Location permission: ask once when the camera opens. Precise or approximate are both fine.
    val context = LocalContext.current
    var locationAllowed by remember { mutableStateOf(hasAnyLocation(context)) }
    var locationDenied by rememberSaveable { mutableStateOf(false) }
    var locationAsked by rememberSaveable { mutableStateOf(false) } // see `asked` in CaptureScreen
    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { answers ->
        locationAllowed = answers.values.any { granted -> granted }
        if (!locationAllowed) locationDenied = true
    }
    val locationAccess = permissionAccess(locationAllowed, locationDenied, context.canAskAgain(*LocationPermissions))

    // Leaving the camera (not rotating) deletes a photo whose Draft couldn't be saved.
    DisposableEffect(viewModel) {
        val activity = context.findActivity()
        onDispose { if (activity?.isChangingConfigurations != true) viewModel.onCameraLeft() }
    }
    LaunchedEffect(Unit) {
        if (!locationAllowed && !locationAsked) {
            locationAsked = true
            locationLauncher.launch(LocationPermissions)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { locationAllowed = hasAnyLocation(context) }

    // Finds the location while this screen is visible. Stops when it closes or the app is
    // hidden, and starts fresh when the user returns or changes the permission.
    LaunchedEffect(lifecycleOwner, locationAllowed) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.runLocation() }
    }

    // After a photo's Draft is saved: show the thumbnail for a moment, then open its editor.
    val goToNextPage by rememberUpdatedState(onPhotoTaken)
    LaunchedEffect(state.savedDraftUuid) {
        val draftUuid = state.savedDraftUuid ?: return@LaunchedEffect
        delay(500)
        viewModel.onPhotoHandled()
        goToNextPage(draftUuid)
    }
    val busy = state.isSaving || state.savedDraftUuid != null
    val controlsLocked = busy || state.unsavedPhoto != null

    Column(Modifier.fillMaxSize().background(CameraBlack)) {
        // Viewfinder
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            state.surfaceRequest?.let { request ->
                CameraXViewfinder(surfaceRequest = request, modifier = Modifier.fillMaxSize())
            }

            // Top controls
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DarkCircle(SentinelIcons.Close, "Close camera", onClose)
                LocationChip(state.location)
                DarkCircle(
                    icon = when (state.flashMode) {
                        FlashMode.Off -> SentinelIcons.FlashOff
                        FlashMode.On -> SentinelIcons.Flash
                        FlashMode.Auto -> SentinelIcons.FlashAuto
                    },
                    description = when (state.flashMode) {
                        FlashMode.Off -> "Flash off"
                        FlashMode.On -> "Flash on"
                        FlashMode.Auto -> "Flash auto"
                    },
                    onClick = viewModel::cycleFlash,
                    enabled = state.hasFlash && !controlsLocked,
                    actionLabel = "Change flash",
                )
            }

            val error = state.error
            if (error != null) {
                CaptureProblemCard(
                    error,
                    onRetry = viewModel::retry,
                    onDiscardPhoto = viewModel::discardUnsavedPhoto,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            } else {
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LocationHelp(
                        status = state.location,
                        access = locationAccess,
                        onAllow = { locationLauncher.launch(LocationPermissions) },
                        onOpenAppSettings = { openAppSettings(context) },
                        onOpenLocationSettings = { openLocationSettings(context) },
                        onTryAgain = viewModel::retryLocation,
                    )
                    Text(
                        "Keep a safe distance. Don't bait, chase or use flash on nocturnal animals.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFEFE7DC),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x8C000000), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                    )
                }
            }
        }

        // Bottom controls
        Row(
            Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 20.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Last photo
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF4C5E50)).border(2.dp, Color.White, RoundedCornerShape(12.dp))) {
                state.thumbnail?.let { photo ->
                    Image(
                        bitmap = photo,
                        contentDescription = "Last photo taken",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().padding(2.dp).clip(RoundedCornerShape(10.dp)),
                    )
                }
            }
            ShutterButton(enabled = state.canTakePhoto, busy = busy, onClick = viewModel::takePhoto)
            DarkCircle(
                icon = SentinelIcons.Flip,
                description = "Switch camera",
                onClick = viewModel::switchCamera,
                enabled = state.canSwitchCamera && !controlsLocked,
            )
        }
    }
}

/** Shows the real location status. Dark = we have a fix, light = we don't. */
@Composable
private fun LocationChip(status: LocationStatus) {
    val text = when (status) {
        LocationStatus.Searching -> "Searching for GPS…"
        is LocationStatus.Found -> {
            val meters = status.fix.accuracyMeters
            if (meters != null) "GPS locked · ±${ceil(meters).toInt()} m" else "GPS locked"
        }
        LocationStatus.TurnedOff -> "Location off"
        LocationStatus.NotFound, LocationStatus.NoPermission -> "No location"
    }
    val found = status is LocationStatus.Found
    Row(
        modifier = Modifier
            .background(if (found) Color(0x73000000) else Color(0xFFEFE7DC), RoundedCornerShape(17.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(SentinelIcons.Pin, contentDescription = null, tint = if (found) Paper else Ink, modifier = Modifier.size(16.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (found) Color.White else Ink,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }, // screen readers announce changes
        )
    }
}

/**
 * Why there is no location, and the one or two things that fix it. Nothing while searching
 * or once a fix is found. Photos can always be taken; this never blocks the shutter.
 */
@Composable
internal fun LocationHelp(
    status: LocationStatus,
    access: PermissionAccess,
    onAllow: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onTryAgain: () -> Unit,
) {
    when (status) {
        LocationStatus.NoPermission -> if (access == PermissionAccess.Blocked) {
            LocationHelpBox(
                title = "Location is blocked",
                message = "Android won't ask again. To record where you saw the animal, open Settings, tap Permissions, then Location, and choose Allow. You can still take photos without it.",
            ) {
                ChunkyButton("Open Settings", onClick = onOpenAppSettings, style = ChunkyStyle.Secondary, height = 44.dp, modifier = Modifier.weight(1f))
            }
        } else {
            LocationHelpBox(
                title = "No location",
                message = "BioMap Leyte uses your location to record where you saw the animal. You can still take photos without it.",
            ) {
                ChunkyButton("Allow", onClick = onAllow, style = ChunkyStyle.Secondary, height = 44.dp, modifier = Modifier.weight(1f))
                ChunkyButton("Open Settings", onClick = onOpenAppSettings, style = ChunkyStyle.Outline, height = 44.dp, modifier = Modifier.weight(1.5f))
            }
        }
        LocationStatus.TurnedOff -> LocationHelpBox(
            title = "Location is off",
            message = "Turn on Location for your phone, then try again. You can still take the photo now.",
        ) {
            ChunkyButton("Turn on", onClick = onOpenLocationSettings, style = ChunkyStyle.Secondary, height = 44.dp, modifier = Modifier.weight(1f))
            ChunkyButton("Try again", onClick = onTryAgain, style = ChunkyStyle.Outline, height = 44.dp, modifier = Modifier.weight(1f))
        }
        LocationStatus.NotFound -> LocationHelpBox(
            title = "No location fix yet",
            message = "Move to open sky, then try again. You can still take the photo now.",
        ) {
            ChunkyButton("Try again", onClick = onTryAgain, style = ChunkyStyle.Outline, height = 44.dp, modifier = Modifier.weight(1f))
        }
        LocationStatus.Searching, is LocationStatus.Found -> Unit
    }
}

/** Explains why there is no location and what to do about it. */
@Composable
private fun LocationHelpBox(title: String, message: String, buttons: @Composable RowScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xD917110D), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Bantay(40.dp, bobbing = false)
            // Announced when the status changes, for example from "No location" to "Location is off".
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = Paper,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Text(message, style = MaterialTheme.typography.bodySmall, color = SoftText)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), content = buttons)
    }
}

/** Gold = the main action. Shows a spinner while the photo is being saved. */
@Composable
private fun ShutterButton(enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(80.dp)
            .alpha(if (enabled || busy) 1f else 0.4f)
            .border(4.dp, Color.White, CircleShape)
            .padding(9.dp)
            .clip(CircleShape)
            .background(Gold)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Take photo", onClick = onClick)
            .semantics { contentDescription = if (busy) "Saving photo" else "Take photo" },
        contentAlignment = Alignment.Center,
    ) {
        if (busy) CircularProgressIndicator(color = Ink, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
    }
}

/** A camera problem in words, with "Try again"; a photo without a Draft can also be discarded. */
@Composable
internal fun CaptureProblemCard(
    error: CaptureError,
    onRetry: () -> Unit,
    onDiscardPhoto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title: String
    val message: String
    when (error) {
        CaptureError.CameraUnavailable -> {
            title = "Camera didn't open"
            message = "Close other apps that may be using the camera, then try again."
        }
        CaptureError.PhotoNotSaved -> {
            title = "Photo not saved"
            message = "Check that your phone has free storage space, then try again."
        }
        CaptureError.DraftNotSaved -> {
            title = "Photo taken, but the draft wasn't saved"
            message = "Free up some storage space, then try again. The same photo is used, so you don't need to retake it."
        }
    }
    Column(
        modifier = modifier
            .padding(16.dp)
            .fillMaxWidth()
            .background(Color(0xD917110D), RoundedCornerShape(16.dp))
            .padding(14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }, // screen readers announce it
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = Paper)
        Text(message, style = MaterialTheme.typography.bodyMedium, color = SoftText)
        ChunkyButton("Try again", onClick = onRetry, style = ChunkyStyle.Outline, height = 44.dp, modifier = Modifier.fillMaxWidth())
        if (error == CaptureError.DraftNotSaved) {
            ChunkyButton("Discard photo", onClick = onDiscardPhoto, style = ChunkyStyle.Secondary, height = 44.dp, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun DarkCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    actionLabel: String = description,
) {
    // The circle is 44dp; the touch area around it is 48dp, the minimum for a finger.
    Box(
        modifier = Modifier
            .size(48.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = actionLabel, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(44.dp).background(Color(0x73000000), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

// ---------------- AI analysis (normal + low confidence) ----------------

private data class Guess(val name: String, val scientific: String, val percent: Int)

@Composable
fun AnalysisScreen(
    lowConfidence: Boolean,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
    onSaveDraft: () -> Unit,
    onAskCommunity: () -> Unit,
    onRetake: () -> Unit,
) {
    val guesses = if (lowConfidence) {
        listOf(Guess("Tree frog family", "Rhacophoridae", 34), Guess("Narrow-mouthed frog family", "Microhylidae", 21))
    } else {
        listOf(Guess("Philippine Warty Pig", "Sus philippensis", 87), Guess("Domestic pig (feral)", "Sus scrofa", 9))
    }
    // index of the chosen answer; the last option is "Not sure / Needs ID" (community only)
    val community = FeatureFlags.COMMUNITY_ENABLED
    var choice by remember { mutableIntStateOf(if (lowConfidence && community) guesses.size else 0) }
    var count by remember { mutableStateOf("2") }
    var notes by remember { mutableStateOf("") }
    var hideLocation by remember { mutableStateOf(true) }

    ScrollPage(
        header = { BackHeader("New sighting", onBack) },
        bottomBar = {
            ChunkyButton("Save draft", onClick = onSaveDraft, style = ChunkyStyle.Outline, modifier = Modifier.width(140.dp))
            if (community && (lowConfidence || choice == guesses.size)) {
                ChunkyButton("Ask the community", onClick = onAskCommunity, modifier = Modifier.weight(1f))
            } else {
                ChunkyButton("Submit sighting", onClick = onSubmit, modifier = Modifier.weight(1f))
            }
        },
    ) {
        PhotoBlock(if (lowConfidence) Color(0xFF5C6B3E) else Color(0xFF6B5642), height = 160.dp)

        if (lowConfidence) {
            ChunkyCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Bantay(52.dp, tilt = -12f)
                        Text("Hmm… I can't tell from this photo", style = MaterialTheme.typography.titleSmall)
                    }
                    Text("The animal is small and a bit blurry. A closer or second photo usually helps.", style = MaterialTheme.typography.bodySmall, color = Ink)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChunkyButton("Retake", onClick = onRetake, style = ChunkyStyle.Secondary, height = 40.dp, modifier = Modifier.weight(1f))
                        ChunkyButton("Add photo", onClick = {}, style = ChunkyStyle.Outline, height = 40.dp, modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            BantaySays("Nice find! I'm pretty sure that's a Philippine Warty Pig.")
        }

        SectionLabel(if (lowConfidence) "Best guesses" else "AI suggestion")
        guesses.forEachIndexed { i, g ->
            GuessOption(g, selected = choice == i) { choice = i }
        }
        if (community) {
            ChoiceCard(selected = choice == guesses.size, onClick = { choice = guesses.size }) {
                Column {
                    Text("Not sure — post as \"Needs ID\"", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text("Experts in the community will help name it", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
        }

        if (!lowConfidence) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = count, onValueChange = { count = it.filter(Char::isDigit) },
                    label = { Text("How many?") }, singleLine = true,
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = "Foraging", onValueChange = {}, readOnly = true,
                    label = { Text("Behavior") }, singleLine = true,
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f),
                )
            }
            OutlinedTextField(
                value = notes, onValueChange = { notes = it },
                label = { Text("Field notes") }, placeholder = { Text("Habitat, sounds, anything unusual…") },
                minLines = 2, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
            )
            ChunkyCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(SentinelIcons.Shield, contentDescription = null, tint = Brown, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Hide exact location", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("On by default for threatened species", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    Switch(
                        checked = hideLocation,
                        onCheckedChange = { hideLocation = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = Brown, checkedThumbColor = CardWhite),
                    )
                }
            }
        }
    }
}

@Composable
private fun GuessOption(g: Guess, selected: Boolean, onClick: () -> Unit) {
    ChoiceCard(selected = selected, onClick = onClick) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(g.name, style = MaterialTheme.typography.titleSmall)
                Text("${g.percent}%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = if (g.percent >= 50) Brown else Muted)
            }
            Text(g.scientific, style = ScientificName)
            Box(Modifier.fillMaxWidth().height(6.dp).background(Tint, RoundedCornerShape(3.dp))) {
                Box(
                    Modifier
                        .fillMaxWidth(g.percent / 100f)
                        .height(6.dp)
                        .background(if (g.percent >= 50) Brown else Color(0xFFA89A8C), RoundedCornerShape(3.dp)),
                )
            }
        }
    }
}

/** A selectable card with a radio button. The selected one gets a brown outline. */
@Composable
private fun ChoiceCard(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 3.dp)
            .background(if (selected) Brown else Line, shape)
            .padding(bottom = 3.dp)
            .background(CardWhite, shape)
            .border(2.dp, if (selected) Brown else Line, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = selected, onClick = onClick, colors = RadioButtonDefaults.colors(selectedColor = Brown))
        Box(Modifier.weight(1f)) { content() }
    }
}
