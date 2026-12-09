package com.makersphere.biomapleyte.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.makersphere.biomapleyte.data.local.WildlifeCategory
import com.makersphere.biomapleyte.location.hasAnyLocation
import com.makersphere.biomapleyte.ui.components.BackHeader
import com.makersphere.biomapleyte.ui.components.Bantay
import com.makersphere.biomapleyte.ui.components.BottomActionBar
import com.makersphere.biomapleyte.ui.components.ChunkyButton
import com.makersphere.biomapleyte.ui.components.ChunkyCard
import com.makersphere.biomapleyte.ui.components.ChunkyStyle
import com.makersphere.biomapleyte.ui.components.DelayedLoadingIndicator
import com.makersphere.biomapleyte.ui.components.LoadProblem
import com.makersphere.biomapleyte.ui.components.SentinelIcons
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.CardWhite
import com.makersphere.biomapleyte.ui.theme.DangerText
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.LineStrong
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Paper
import com.makersphere.biomapleyte.ui.theme.Tint
import java.util.UUID

// Android needs both in one request, so the user can choose "Precise" or "Approximate".
private val LocationPermissions = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

private const val NAME_HELP = "Your guess. A Reviewer confirms the species."

/** Shown once when the editor opens right after a capture: the Draft is already stored. */
const val DRAFT_SAVED_ON_PHONE_TEXT = "Draft saved on this phone"

/** Confirms the Save button: in My Observations after the editor closes, or in the editor if it stays open. */
const val DRAFT_SAVED_TEXT = "Draft saved"

/**
 * Edits one local Draft. Saving keeps the same uuid, so it updates the Draft instead of adding one.
 * [justSaved]: opened by the camera right after it saved this Draft; confirms that once.
 * [onSaved]: Save worked and nothing is left unsaved; the caller closes the editor and confirms
 * "Draft saved" where the user lands. A failed save keeps the editor open with its message.
 */
@Composable
fun DraftEditorScreen(
    draftUuid: String,
    onClose: () -> Unit,
    justSaved: Boolean = false,
    onSaved: () -> Unit = onClose,
    viewModel: EditDraftViewModel = viewModel(key = "draft-editor", factory = EditDraftViewModel.Factory),
) {
    // A new id each time the editor opens; the same id after a rotation (rememberSaveable).
    // The ViewModel uses it to tell "opened again" (load fresh) from "rotated" (keep the typing).
    val session = rememberSaveable { UUID.randomUUID().toString() }
    LaunchedEffect(draftUuid, session) { viewModel.open(draftUuid, session, justSaved) }

    val openSession by viewModel.openSession.collectAsStateWithLifecycle()
    val loadedState by viewModel.uiState.collectAsStateWithLifecycle()
    val photo by viewModel.photo.collectAsStateWithLifecycle()
    val state = if (openSession == session) loadedState else EditorUiState.Loading

    val editing = state as? EditorUiState.Editing
    val hasChanges = editing?.hasChanges == true
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    val leave: () -> Unit = { if (hasChanges) askDiscard = true else onClose() }

    // Android's back gesture: ask first if there are unsaved changes. Without changes this
    // is switched off, and the app's normal back handling closes the editor.
    BackHandler(enabled = hasChanges) { askDiscard = true }

    val snackbar = remember { SnackbarHostState() }
    val message = editing?.message
    val saved by rememberUpdatedState(onSaved)
    LaunchedEffect(message) {
        if (message == null) return@LaunchedEffect
        if (message == EditorMessage.SavedClose) {
            viewModel.onMessageShown()
            saved()
            return@LaunchedEffect
        }
        snackbar.showSnackbar(
            when (message) {
                EditorMessage.SavedOnPhone -> DRAFT_SAVED_ON_PHONE_TEXT
                EditorMessage.Saved -> DRAFT_SAVED_TEXT
                EditorMessage.SavedClose -> DRAFT_SAVED_TEXT // handled above
                EditorMessage.SaveFailed -> "Couldn't save the draft. Try again."
                EditorMessage.LocationUpdated -> "Location updated. Save to keep it."
            },
        )
        viewModel.onMessageShown()
    }

    Box(Modifier.fillMaxSize().background(Paper)) {
        Column(Modifier.fillMaxSize()) {
            BackHeader("Edit draft", onBack = leave)
            when (state) {
                EditorUiState.Loading -> DelayedLoadingIndicator("Loading draft", Modifier.weight(1f))
                EditorUiState.NotFound -> DraftGone(onClose, Modifier.weight(1f))
                EditorUiState.LoadFailed -> LoadProblem(
                    title = "Couldn't open this draft",
                    message = "It is still saved on this phone. Try again, or go back to My Observations.",
                    onRetry = viewModel::retryLoad,
                    secondaryLabel = "Back to My Observations",
                    onSecondary = onClose,
                    modifier = Modifier.weight(1f),
                )
                is EditorUiState.Editing -> {
                    EditorForm(state, photo, viewModel, Modifier.weight(1f))
                    BottomActionBar {
                        Column(Modifier.weight(1f).align(Alignment.CenterVertically)) {
                            Text("Status", style = MaterialTheme.typography.labelMedium, color = Muted)
                            // Polite live region: screen readers announce it when it changes.
                            Text(
                                state.status,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Ink,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                        ChunkyButton(
                            if (state.isSaving) "Saving…" else "Save",
                            onClick = viewModel::save,
                            enabled = state.canSave,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        // Snackbars are announced by screen readers too.
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp)) { data ->
            Snackbar(data, containerColor = Brown, contentColor = Paper)
        }
    }

    if (askDiscard) {
        AlertDialog(
            onDismissRequest = { askDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("Your edits to this draft haven't been saved.") },
            confirmButton = {
                TextButton(onClick = { askDiscard = false; onClose() }) {
                    Text("Discard", color = DangerText, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { askDiscard = false }) { Text("Keep editing", color = Ink) }
            },
            containerColor = CardWhite,
            titleContentColor = Ink,
            textContentColor = Muted,
        )
    }
}

@Composable
private fun EditorForm(state: EditorUiState.Editing, photo: ImageBitmap?, viewModel: EditDraftViewModel, modifier: Modifier) {
    val form = state.form
    val errors = state.errors
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        PhotoPreview(photo, hasPhoto = state.media.isNotEmpty())

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Observed", style = MaterialTheme.typography.labelMedium, color = Muted)
            Text(observedAtText(LocalContext.current, state.saved.observedAt), style = MaterialTheme.typography.bodyLarge)
        }

        Section("Wildlife category", "Needed to submit. Pick the closest group.") {
            CategoryChips(form.category, viewModel::setCategory)
        }

        Section("Your identification", "Optional.") {
            FormTextField(form.commonName, viewModel::setCommonName, "Common name", errors.commonName, NAME_HELP, MAX_NAME_CHARS)
            FormTextField(
                form.scientificName,
                viewModel::setScientificName,
                "Scientific name",
                errors.scientificName,
                NAME_HELP,
                MAX_NAME_CHARS,
                capitalization = KeyboardCapitalization.None,
            )
        }

        Section("Notes", "Optional. What you saw, where, and what it was doing.") {
            FormTextField(form.description, viewModel::setDescription, "Description", errors.description, null, MAX_NOTE_CHARS, multiLine = true)
            FormTextField(form.habitatNotes, viewModel::setHabitatNotes, "Habitat notes", errors.habitatNotes, null, MAX_NOTE_CHARS, multiLine = true)
            FormTextField(form.behaviorNotes, viewModel::setBehaviorNotes, "Behavior notes", errors.behaviorNotes, null, MAX_NOTE_CHARS, multiLine = true)
        }

        SensitiveSwitch(form.isSensitive, viewModel::setSensitive)

        LocationSection(state, viewModel)
    }
}

@Composable
private fun Section(title: String, hint: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(hint, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        content()
    }
}

@Composable
private fun PhotoPreview(photo: ImageBitmap?, hasPhoto: Boolean) {
    Box(
        Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(18.dp)).background(Tint),
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null) {
            Image(photo, contentDescription = "Photo of this sighting", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(SentinelIcons.Camera, contentDescription = null, tint = Muted, modifier = Modifier.size(32.dp))
                // While loading this stays empty; a missing photo says so.
                if (!hasPhoto) Text("No photo", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
    }
}

@Composable
private fun CategoryChips(selected: WildlifeCategory?, onSelect: (WildlifeCategory) -> Unit) {
    // selectableGroup: screen readers treat the chips as one set of choices.
    FlowRow(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WildlifeCategory.entries.forEach { category ->
            val isSelected = category == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(category) },
                label = { Text(category.name, style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = if (isSelected) {
                    { Icon(SentinelIcons.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else {
                    null
                },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = CardWhite,
                    labelColor = Ink,
                    selectedContainerColor = Brown,
                    selectedLabelColor = Paper,
                    selectedLeadingIconColor = Paper,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = LineStrong,
                    selectedBorderColor = Brown,
                    borderWidth = 1.5.dp,
                ),
                // FilterChip is 32dp tall but its touch area is grown to 48dp by Material.
            )
        }
    }
}

@Composable
private fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    errorText: String?,
    helpText: String?,
    maxChars: Int,
    multiLine: Boolean = false,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
) {
    val count = charCount(value)
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) }, // also the name screen readers use for the field
        isError = errorText != null,
        supportingText = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(errorText ?: helpText.orEmpty(), modifier = Modifier.weight(1f))
                Text(
                    "$count / $maxChars",
                    modifier = Modifier.semantics { contentDescription = "$count of $maxChars characters" },
                )
            }
        },
        singleLine = !multiLine,
        minLines = if (multiLine) 3 else 1,
        keyboardOptions = KeyboardOptions(capitalization = capitalization, imeAction = if (multiLine) ImeAction.Default else ImeAction.Next),
        colors = fieldColors(),
        // error(): screen readers read the message (not just "invalid") when the field is focused.
        modifier = Modifier.fillMaxWidth().semantics { if (errorText != null) error(errorText) },
    )
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Brown,
    unfocusedBorderColor = LineStrong,
    focusedLabelColor = Brown,
    cursorColor = Brown,
    focusedContainerColor = CardWhite,
    unfocusedContainerColor = CardWhite,
    errorContainerColor = CardWhite,
    errorBorderColor = DangerText,
    errorLabelColor = DangerText,
    errorSupportingTextColor = DangerText,
    focusedSupportingTextColor = Muted,
    unfocusedSupportingTextColor = Muted,
)

@Composable
private fun SensitiveSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    // The whole row is the switch: a big touch target, read as one "switch" with its label.
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Sensitive species", style = MaterialTheme.typography.titleMedium)
            Text(
                "The public map will show only an area of about 5 km, not the exact spot.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null, // the row handles taps
            colors = SwitchDefaults.colors(checkedTrackColor = Brown, checkedThumbColor = CardWhite),
        )
    }
}

@Composable
private fun LocationSection(state: EditorUiState.Editing, viewModel: EditDraftViewModel) {
    val context = LocalContext.current
    val form = state.form
    val entry = form.coordinateEntry

    // Shows Android's permission popup; then finds the location if any kind was allowed.
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) viewModel.useCurrentLocation() else viewModel.onLocationPermissionDenied()
    }
    val useCurrentLocation = {
        if (hasAnyLocation(context)) viewModel.useCurrentLocation() else permissionLauncher.launch(LocationPermissions)
    }

    Section("Location", "Needed to submit.") {
        ChunkyCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(SentinelIcons.Pin, contentDescription = null, tint = Brown, modifier = Modifier.size(20.dp))
                    // Accuracy only. The coordinates themselves are never shown here.
                    val summary = when {
                        state.isLocating -> "Finding your location…"
                        entry != null -> "Entering coordinates"
                        else -> form.location.let { locationText(it?.latitude, it?.longitude, it?.accuracyM) }
                    }
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }

                state.locationProblem?.let { problem ->
                    Text(
                        when (problem) {
                            LocationProblem.NoPermission ->
                                "Location permission is off. To use it, open Settings, tap Permissions, and turn on Location."
                            LocationProblem.NotFound ->
                                "Couldn't find your location. Check that Location is on, move to open sky, and try again."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = DangerText,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    if (problem == LocationProblem.NoPermission) {
                        ChunkyButton("Open Settings", onClick = { openAppSettings(context) }, style = ChunkyStyle.Outline, height = 44.dp, modifier = Modifier.fillMaxWidth())
                    }
                }

                if (entry != null) {
                    CoordinateBox(entry.latitude, viewModel::setLatitudeText, "Latitude", "Between -90 and 90, like 11.24", state.errors.latitude, ImeAction.Next)
                    CoordinateBox(entry.longitude, viewModel::setLongitudeText, "Longitude", "Between -180 and 180, like 125.00", state.errors.longitude, ImeAction.Done)
                    ChunkyButton("Cancel", onClick = viewModel::cancelCoordinateEntry, style = ChunkyStyle.Outline, height = 44.dp, modifier = Modifier.fillMaxWidth())
                } else {
                    ChunkyButton(
                        if (state.isLocating) "Finding location…" else "Use my current location",
                        onClick = useCurrentLocation,
                        enabled = !state.isLocating,
                        style = ChunkyStyle.Secondary,
                        height = 44.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ChunkyButton(
                        "Enter coordinates",
                        onClick = viewModel::startCoordinateEntry,
                        enabled = !state.isLocating,
                        style = ChunkyStyle.Outline,
                        height = 44.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (form.location != null) {
                        ChunkyButton(
                            "Remove location",
                            onClick = viewModel::removeLocation,
                            enabled = !state.isLocating,
                            style = ChunkyStyle.Outline,
                            height = 44.dp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoordinateBox(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    helpText: String,
    errorText: String?,
    imeAction: ImeAction,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = errorText != null,
        supportingText = { Text(errorText ?: helpText) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = imeAction),
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth().semantics { if (errorText != null) error(errorText) },
    )
}

/** Shown when the Draft is no longer in the database. */
@Composable
private fun DraftGone(onClose: () -> Unit, modifier: Modifier) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Bantay(120.dp)
        Text(
            "This draft is gone",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(
            "It may have been deleted. Nothing else on this phone was changed.",
            style = MaterialTheme.typography.bodyMedium,
            color = Muted,
            textAlign = TextAlign.Center,
        )
        ChunkyButton("Back to My Observations", onClick = onClose, modifier = Modifier.fillMaxWidth())
    }
}

/** Opens this app's page in Android Settings, where the user can turn on Location. */
private fun openAppSettings(context: Context) {
    val appUri = Uri.fromParts("package", context.packageName, null)
    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri))
}
