package com.makersphere.biomapleyte.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.makersphere.biomapleyte.data.local.WildlifeCategory
import com.makersphere.biomapleyte.ui.components.BackHeader
import com.makersphere.biomapleyte.ui.components.BottomActionBar
import com.makersphere.biomapleyte.ui.components.ChunkyButton
import com.makersphere.biomapleyte.ui.components.DelayedLoadingIndicator
import com.makersphere.biomapleyte.ui.components.LoadProblem
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.Muted

@Composable
fun NeedsChangesScreen(
    observationId: String,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: NeedsChangesViewModel = viewModel(key = "needs-changes-editor", factory = NeedsChangesViewModel.Factory),
) {
    LaunchedEffect(observationId) { viewModel.open(observationId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state) {
        if ((state as? NeedsChangesUiState.Editing)?.message == "Changes submitted.") onSaved()
    }

    Column(Modifier.fillMaxSize()) {
        BackHeader("Edit requested changes", onBack = onBack)
        when (val current = state) {
            NeedsChangesUiState.Loading -> DelayedLoadingIndicator("Loading observation", Modifier.weight(1f))
            NeedsChangesUiState.NotFound -> LoadProblem(
                title = "Observation not found",
                message = "It may have been withdrawn or removed.",
                onRetry = onBack,
                secondaryLabel = "Back",
                onSecondary = onBack,
                modifier = Modifier.weight(1f),
            )
            NeedsChangesUiState.NotEditable -> LoadProblem(
                title = "No changes requested",
                message = "Only observations in Needs Changes can be edited.",
                onRetry = onBack,
                secondaryLabel = "Back",
                onSecondary = onBack,
                modifier = Modifier.weight(1f),
            )
            is NeedsChangesUiState.Failed -> LoadProblem(
                title = "Couldn't load this observation",
                message = current.message,
                onRetry = viewModel::retry,
                secondaryLabel = "Back",
                onSecondary = onBack,
                modifier = Modifier.weight(1f),
            )
            is NeedsChangesUiState.Editing -> {
                NeedsChangesForm(current, viewModel, Modifier.weight(1f))
                BottomActionBar {
                    Column(Modifier.weight(1f).align(Alignment.CenterVertically)) {
                        Text("Status", style = MaterialTheme.typography.labelMedium, color = Muted)
                        Text("Needs Changes", style = MaterialTheme.typography.bodyMedium, color = Ink)
                    }
                    ChunkyButton(
                        if (current.isSaving) "Submitting…" else "Submit changes",
                        onClick = viewModel::save,
                        enabled = !current.isSaving && !current.isLoadingPhotos,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun NeedsChangesForm(
    state: NeedsChangesUiState.Editing,
    viewModel: NeedsChangesViewModel,
    modifier: Modifier = Modifier,
) {
    val form = state.form
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5),
        viewModel::selectReplacementPhotos,
    )
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        state.observation.reviewReason?.let {
            Text("Reviewer request: $it", style = MaterialTheme.typography.bodyMedium, color = Brown)
        }

        Text("Wildlife category", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WildlifeCategory.entries.forEach { category ->
                FilterChip(
                    selected = category == form.category,
                    onClick = { viewModel.setCategory(category) },
                    label = { Text(category.name) },
                )
            }
        }

        if (state.observation.taxon == null) {
            OutlinedTextField(
                value = form.claimedName,
                onValueChange = viewModel::setClaimedName,
                label = { Text("Common name") },
                supportingText = { Text("${charCount(form.claimedName)} / $MAX_NAME_CHARS") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.claimedScientificName,
                onValueChange = viewModel::setClaimedScientificName,
                label = { Text("Scientific name") },
                supportingText = { Text("${charCount(form.claimedScientificName)} / $MAX_NAME_CHARS") },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Text(
                "Taxon: ${state.observation.taxon.commonName}. The reviewed Taxon will be kept.",
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
            )
        }

        OutlinedTextField(
            value = form.fieldNotes,
            onValueChange = viewModel::setFieldNotes,
            label = { Text("Observation notes") },
            supportingText = { Text("${charCount(form.fieldNotes)} / $MAX_NOTE_CHARS") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = form.habitatNotes,
            onValueChange = viewModel::setHabitatNotes,
            label = { Text("Habitat notes") },
            supportingText = { Text("${charCount(form.habitatNotes)} / $MAX_NOTE_CHARS") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = form.behaviorNotes,
            onValueChange = viewModel::setBehaviorNotes,
            label = { Text("Behavior notes") },
            supportingText = { Text("${charCount(form.behaviorNotes)} / $MAX_NOTE_CHARS") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )

        Text("Exact location", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        OutlinedTextField(
            value = form.latitude,
            onValueChange = viewModel::setLatitude,
            label = { Text("Latitude") },
            supportingText = { Text("Between -90 and 90") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = form.longitude,
            onValueChange = viewModel::setLongitude,
            label = { Text("Longitude") },
            supportingText = { Text("Between -180 and 180") },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth().toggleable(
                value = form.isSensitive,
                role = Role.Switch,
                onValueChange = viewModel::setSensitive,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Sensitive species", modifier = Modifier.weight(1f))
            Switch(checked = form.isSensitive, onCheckedChange = null)
        }

        Text(
            "${state.observation.mediaIds.size} current photo(s). Selecting replacements replaces the set after the server confirms the update.",
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
        )
        ChunkyButton(
            if (state.isLoadingPhotos) "Preparing photos…" else "Choose replacement photos",
            onClick = {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            enabled = !state.isLoadingPhotos && !state.isSaving,
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.selectedPhotos > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${state.selectedPhotos} replacement photo(s) selected", modifier = Modifier.weight(1f))
                TextButton(onClick = viewModel::clearReplacementPhotos) { Text("Clear") }
            }
        }
        state.message?.let { Text(it, color = Brown, style = MaterialTheme.typography.bodySmall) }
    }
}
