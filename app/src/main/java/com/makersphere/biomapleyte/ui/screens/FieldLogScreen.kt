package com.makersphere.biomapleyte.ui.screens

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.makersphere.biomapleyte.data.local.DraftMedia
import com.makersphere.biomapleyte.data.local.DraftWithMedia
import com.makersphere.biomapleyte.data.local.canSubmit
import com.makersphere.biomapleyte.ui.components.Bantay
import com.makersphere.biomapleyte.ui.components.ChunkyButton
import com.makersphere.biomapleyte.ui.components.ChunkyCard
import com.makersphere.biomapleyte.ui.components.CircleIconButton
import com.makersphere.biomapleyte.ui.components.DelayedLoadingIndicator
import com.makersphere.biomapleyte.ui.components.LoadProblem
import com.makersphere.biomapleyte.ui.components.SentinelIcons
import com.makersphere.biomapleyte.ui.components.Tag
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.CardWhite
import com.makersphere.biomapleyte.ui.theme.DangerText
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Paper
import com.makersphere.biomapleyte.ui.theme.Tint
import java.time.Instant
import kotlinx.coroutines.launch

/**
 * "My Observations": the Drafts saved on this phone, newest first. A bottom-bar tab, so no back arrow.
 * [draftSaved]: the editor just closed itself after a successful Save; say "Draft saved" once,
 * then call [onDraftSavedShown].
 */
@Composable
fun FieldLogScreen(
    onCapture: () -> Unit,
    onOpenDraft: (uuid: String) -> Unit,
    draftSaved: Boolean = false,
    onDraftSavedShown: () -> Unit = {},
    viewModel: FieldLogViewModel = viewModel(factory = FieldLogViewModel.Factory),
) {
    // Listens to the Drafts only while this screen is visible, and redraws when they change.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    FieldLogContent(
        state = state,
        message = message,
        onCapture = onCapture,
        onOpenDraft = onOpenDraft,
        onDelete = viewModel::delete,
        onRetry = viewModel::retry,
        onMessageShown = viewModel::onMessageShown,
        cachedThumbnail = viewModel::cachedThumbnail,
        loadThumbnail = viewModel::thumbnail,
        draftSaved = draftSaved,
        onDraftSavedShown = onDraftSavedShown,
    )
}

/** Text of the snackbar after a failed delete. */
const val DELETE_FAILED_TEXT = "Draft not deleted. Try again."

/**
 * The My Observations page for a given state, without a ViewModel, so tests can draw each
 * state: Loading (a spinner after a moment), empty, the list, or Failed with "Try again".
 */
@Composable
internal fun FieldLogContent(
    state: FieldLogUiState,
    message: FieldLogMessage?,
    onCapture: () -> Unit,
    onOpenDraft: (uuid: String) -> Unit,
    onDelete: (uuid: String) -> Unit,
    onRetry: () -> Unit,
    onMessageShown: () -> Unit,
    cachedThumbnail: (DraftMedia) -> ImageBitmap?,
    loadThumbnail: suspend (DraftMedia) -> ImageBitmap?,
    draftSaved: Boolean = false,
    onDraftSavedShown: () -> Unit = {},
) {
    // The uuid of the Draft waiting for "Delete?" to be answered. Saveable = survives rotation.
    var pendingDelete by rememberSaveable { mutableStateOf<String?>(null) }

    // A failed delete: say so, and offer to try the same Draft again. Screen readers read snackbars.
    val snackbar = remember { SnackbarHostState() }
    val retryDelete by rememberUpdatedState(onDelete)
    val messageShown by rememberUpdatedState(onMessageShown)
    LaunchedEffect(message) {
        val failed = message as? FieldLogMessage.DeleteFailed ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(DELETE_FAILED_TEXT, actionLabel = "Retry")
        messageShown()
        if (result == SnackbarResult.ActionPerformed) retryDelete(failed.uuid)
    }

    // "Draft saved" after the editor closed itself. Marked as shown first, so it is said once even
    // if the user opens a Draft before it fades; the snackbar runs in its own coroutine, which
    // that change doesn't cancel.
    val scope = rememberCoroutineScope()
    val savedShown by rememberUpdatedState(onDraftSavedShown)
    LaunchedEffect(draftSaved) {
        if (!draftSaved) return@LaunchedEffect
        savedShown()
        scope.launch { snackbar.showSnackbar(DRAFT_SAVED_TEXT) }
    }

    Box(Modifier.fillMaxSize().background(Paper)) {
        Column(Modifier.fillMaxSize()) {
            Text(
                "My Observations",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp).semantics { heading() },
            )
            when (state) {
                FieldLogUiState.Loading -> DelayedLoadingIndicator("Loading your drafts")
                FieldLogUiState.Failed -> LoadProblem(
                    title = "Couldn't load your drafts",
                    message = "Your drafts and photos are still on this phone. Try again, or restart the app.",
                    onRetry = onRetry,
                )
                is FieldLogUiState.Loaded ->
                    if (state.drafts.isEmpty()) {
                        EmptyDrafts(onCapture)
                    } else {
                        LazyColumn(
                            Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // The key tells Compose which row is which Draft, so a delete
                            // removes the right row instead of redrawing them all.
                            items(state.drafts, key = { it.observation.uuid }) { draft ->
                                DraftRow(
                                    draft = draft,
                                    cachedThumbnail = cachedThumbnail,
                                    loadThumbnail = loadThumbnail,
                                    onOpen = { onOpenDraft(draft.observation.uuid) },
                                    onDelete = { pendingDelete = draft.observation.uuid },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                    }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp)) { data ->
            Snackbar(data, containerColor = Brown, contentColor = Paper, actionColor = Paper)
        }
    }

    pendingDelete?.let { uuid ->
        DeleteDraftDialog(
            onConfirm = {
                onDelete(uuid)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun DraftRow(
    draft: DraftWithMedia,
    cachedThumbnail: (DraftMedia) -> ImageBitmap?,
    loadThumbnail: suspend (DraftMedia) -> ImageBitmap?,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val observation = draft.observation
    val category = categoryText(observation)
    val observed = observedAtText(LocalContext.current, observation.observedAt)

    // Tapping the card opens the Draft editor. Screen readers say "Double-tap to edit draft".
    ChunkyCard(modifier.fillMaxWidth().clickable(onClickLabel = "Edit draft", onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DraftThumbnail(draft.media.firstOrNull(), cachedThumbnail, loadThumbnail)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    category,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (observation.wildlifeCategory == null) Muted else Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(observed, style = MaterialTheme.typography.bodySmall, color = Muted)
                Text(locationText(observation), style = MaterialTheme.typography.bodySmall, color = Muted)
                Box(Modifier.padding(top = 4.dp)) { StatusLabel(draft) }
            }
            CircleIconButton(
                SentinelIcons.Trash,
                description = "Delete draft: $category, $observed",
                onClick = onDelete,
                background = CardWhite,
                tint = Brown,
            )
        }
    }
}

/** The phone's own date and time style (language, 12/24-hour), in its time zone. */
internal fun observedAtText(context: Context, observedAt: Instant): String = DateUtils.formatDateTime(
    context,
    observedAt.toEpochMilli(),
    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME,
)

/** The words carry the meaning; the color only helps. */
@Composable
private fun StatusLabel(draft: DraftWithMedia) {
    val text = statusText(draft)
    if (canSubmit(draft)) Tag(text, background = Brown, color = Paper) else Tag(text)
}

@Composable
private fun DraftThumbnail(
    media: DraftMedia?,
    cachedThumbnail: (DraftMedia) -> ImageBitmap?,
    loadThumbnail: suspend (DraftMedia) -> ImageBitmap?,
) {
    // Starts with the in-memory copy if there is one, then loads in the background.
    val image by produceState(initialValue = media?.let(cachedThumbnail), media?.uuid) {
        value = media?.let { loadThumbnail(it) }
    }
    Box(
        Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(Tint),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = image
        if (loaded != null) {
            // The row's text already describes the Draft, so the picture is skipped by screen readers.
            Image(loaded, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(SentinelIcons.Camera, contentDescription = null, tint = Muted, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun EmptyDrafts(onCapture: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 24.dp, horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Bantay(140.dp)
        Text("No drafts yet", style = MaterialTheme.typography.titleMedium)
        Text(
            "Photos you take are saved here, even without signal.",
            style = MaterialTheme.typography.bodyMedium,
            color = Muted,
            textAlign = TextAlign.Center,
        )
        ChunkyButton("Record a sighting", onClick = onCapture, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun DeleteDraftDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, // back button or tapping outside = Cancel
        title = { Text("Delete this draft?") },
        text = { Text("Its photo will be removed from this phone. This can't be undone.") },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Delete", color = DangerText, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = Ink) }
        },
        containerColor = CardWhite,
        titleContentColor = Ink,
        textContentColor = Muted,
    )
}
