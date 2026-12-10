package com.makersphere.biomapleyte.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.makersphere.biomapleyte.config.AppConfig
import com.makersphere.biomapleyte.data.account.AccountError
import com.makersphere.biomapleyte.data.account.AccountProblem
import com.makersphere.biomapleyte.data.legal.PrivacyNoticeV1
import com.makersphere.biomapleyte.data.remote.AttributionPreference
import com.makersphere.biomapleyte.ui.components.BackHeader
import com.makersphere.biomapleyte.ui.components.ChunkyButton
import com.makersphere.biomapleyte.ui.components.ChunkyCard
import com.makersphere.biomapleyte.ui.components.ChunkyStyle
import com.makersphere.biomapleyte.ui.components.DelayedLoadingIndicator
import com.makersphere.biomapleyte.ui.components.LoadProblem
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.DangerText
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Paper
import com.makersphere.biomapleyte.ui.theme.Tint
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/** Words the Consent screen shows. Plain values, so tests can check them. */
const val CONSENT_TITLE = "Before you contribute"
const val CONSENT_INTRO =
    "To send Observations to BioMap Leyte, please read and accept the Privacy Notice and the license, " +
        "and choose how you are credited. You can still capture Drafts on this phone without this."
const val CONSENT_ACCEPT_NOTICE = "I have read and accept the Privacy Notice"
const val CONSENT_ACCEPT_LICENSE = "I license my photos and notes under CC BY-NC 4.0"
const val CONSENT_READ_NOTICE = "Read the Privacy Notice"
const val CONSENT_READ_LICENSE = "Read the license"
const val CONSENT_DISPLAY_NAME = "Display name"
const val CONSENT_ATTRIBUTION_TITLE = "How should approved Observations credit you?"
const val CONSENT_ATTRIBUTION_NAME = "Show my display name"
const val CONSENT_ATTRIBUTION_ANONYMOUS = "Show \"Anonymous Contributor\""
const val CONSENT_SUBMIT = "Agree and continue"
const val CONSENT_NOT_NOW = "Not now"
const val CONSENT_NOTICE_CHANGED =
    "The Privacy Notice was updated while you were reading. Please read the new version and accept it again."
const val CONSENT_DONE_TITLE = "You're ready to contribute"

/** Shown when the server's Privacy Notice is a version this app doesn't contain; Agree is blocked. */
fun consentNoticeOutdatedText(serverVersion: String) =
    "The Privacy Notice now in effect is version $serverVersion, but this app only contains version " +
        "${PrivacyNoticeV1.VERSION}, so you can't read it here yet. You can't agree until the app is updated. " +
        "Your Drafts stay on this phone."

/** The date part of an ISO time, in Philippine time (the API sends UTC or +08:00). Null if unreadable. */
fun noticeDate(effectiveAt: String): String? = try {
    OffsetDateTime.parse(effectiveAt).atZoneSameInstant(ZoneId.of("Asia/Manila"))
        .format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH))
} catch (_: DateTimeParseException) {
    null
}

/** Title and explanation for each Consent problem. */
fun consentProblemText(error: AccountError): Pair<String, String> = when (error.problem) {
    AccountProblem.Offline -> "No connection" to "This phone isn't connected to the internet. Turn on Wi-Fi or mobile data, then try again."
    AccountProblem.Unreachable ->
        "Couldn't reach BioMap Leyte" to "The server didn't answer in time. Your internet may be slow. Wait a few seconds, then try again."
    AccountProblem.ServerUnavailable -> "BioMap Leyte is busy" to "The server couldn't answer right now. Try again in a moment."
    AccountProblem.NoPrivacyNotice ->
        "Consent can't be recorded right now" to "No Privacy Notice is in effect on the server yet, so there is nothing to accept. Please try again later."
    AccountProblem.ServerNotConfigured ->
        "Sign-in isn't working on the server" to "BioMap Leyte's server can't check sign-ins right now. Please try again later."
    AccountProblem.SessionEnded -> "Your sign-in ended" to "Please sign in again."
    AccountProblem.Rejected ->
        "Please check your details" to "The server didn't accept these details. Check your display name and try again."
    AccountProblem.NoticeChanged -> "The Privacy Notice changed" to CONSENT_NOTICE_CHANGED
    AccountProblem.Unexpected -> "Something went wrong" to (error.serverMessage ?: "Something unexpected came back from BioMap Leyte. Please try again.")
}

/** What a display-name problem says under the field. */
fun displayNameProblemText(problem: DisplayNameProblem): String = when (problem) {
    DisplayNameProblem.Empty -> "Enter a display name."
    DisplayNameProblem.TooLong -> "Use at most ${ConsentRules.DISPLAY_NAME_MAX} characters."
    DisplayNameProblem.ControlCharacters -> "Remove line breaks and other hidden characters."
}

/**
 * Contributor Consent (A1, business-logic SR-2). [openingKey] is new each time the screen is
 * opened and kept across rotation, so each opening has its own ViewModel and saved form.
 */
@Composable
fun ConsentScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
    onSignInAgain: () -> Unit,
    onReadNotice: () -> Unit,
    openingKey: String,
    viewModel: ConsentViewModel = viewModel(key = "consent-$openingKey", factory = ConsentViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var linkProblem by remember { mutableStateOf(false) }
    ConsentContent(
        state = state,
        onBack = onBack,
        onRetryLoad = viewModel::load,
        onDisplayNameChange = viewModel::onDisplayNameChange,
        onAttributionChange = viewModel::onAttributionChange,
        onAcceptNoticeChange = viewModel::onAcceptNoticeChange,
        onAcceptLicenseChange = viewModel::onAcceptLicenseChange,
        onSubmit = viewModel::submit,
        onReadNotice = onReadNotice,
        onOpenLink = { url -> linkProblem = !openInBrowser(context, url) },
        linkProblem = linkProblem,
        onDone = onDone,
        onSignInAgain = onSignInAgain,
    )
}

/** Opens [url] in the phone's browser (no WebView in this app). False if no app can open it. */
private fun openInBrowser(context: Context, url: String): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    true
} catch (_: ActivityNotFoundException) {
    false
}

/** The Consent screen drawn from plain values, so tests can check every state. */
@Composable
fun ConsentContent(
    state: ConsentUiState,
    onBack: () -> Unit,
    onRetryLoad: () -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onAttributionChange: (AttributionPreference) -> Unit,
    onAcceptNoticeChange: (Boolean) -> Unit,
    onAcceptLicenseChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onReadNotice: () -> Unit,
    onOpenLink: (String) -> Unit,
    linkProblem: Boolean,
    onDone: () -> Unit,
    onSignInAgain: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Paper)) {
        BackHeader(CONSENT_TITLE, onBack)
        when (state) {
            ConsentUiState.Loading -> DelayedLoadingIndicator(description = "Loading the Privacy Notice")
            is ConsentUiState.LoadFailed -> {
                val (title, message) = consentProblemText(state.error)
                LoadProblem(title, message, onRetry = onRetryLoad, secondaryLabel = CONSENT_NOT_NOW, onSecondary = onBack)
            }
            ConsentUiState.SessionEnded -> Finished(
                title = "Your sign-in ended",
                message = "Please sign in again to give your consent. Your Drafts are still on this phone.",
                buttonLabel = "Sign in again",
                onClick = onSignInAgain,
            )
            is ConsentUiState.Done -> Finished(
                title = CONSENT_DONE_TITLE,
                message = if (state.alreadyCurrent) {
                    "Your consent is already up to date."
                } else {
                    "Thank you. Your consent is recorded. You can change your display name and credit later."
                },
                buttonLabel = "Continue",
                onClick = onDone,
            )
            is ConsentUiState.Editing -> EditingForm(
                state, onBack, onDisplayNameChange, onAttributionChange, onAcceptNoticeChange,
                onAcceptLicenseChange, onSubmit, onReadNotice, onOpenLink, linkProblem,
            )
        }
    }
}

@Composable
private fun EditingForm(
    state: ConsentUiState.Editing,
    onBack: () -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onAttributionChange: (AttributionPreference) -> Unit,
    onAcceptNoticeChange: (Boolean) -> Unit,
    onAcceptLicenseChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onReadNotice: () -> Unit,
    onOpenLink: (String) -> Unit,
    linkProblem: Boolean,
) {
    val form = state.form
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(CONSENT_INTRO, style = MaterialTheme.typography.bodyLarge, color = Ink)
        if (!state.firstConsent && !state.noticeChanged) {
            InfoText(
                "The Privacy Notice has changed since you last accepted it" +
                    (state.previousVersion?.let { " (version $it)" } ?: "") + ". Please review the new version.",
            )
        }
        if (state.noticeChanged) InfoText(CONSENT_NOTICE_CHANGED, live = true)

        // Privacy Notice
        ChunkyCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Privacy Notice", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                val date = noticeDate(state.notice.effectiveAt)
                Text(
                    "Version ${state.notice.version}" + (date?.let { " · effective $it" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted,
                )
                // Opens the notice inside the app (the web app isn't deployed yet; A1 record).
                LinkText(CONSENT_READ_NOTICE, onReadNotice)
                if (!state.bundledNoticeCurrent) {
                    Text(
                        consentNoticeOutdatedText(state.notice.version),
                        style = MaterialTheme.typography.bodyMedium,
                        color = DangerText,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                CheckRow(CONSENT_ACCEPT_NOTICE + " (version ${state.notice.version}).", form.acceptNotice, !state.submitting, onAcceptNoticeChange)
            }
        }

        // License
        ChunkyCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("License", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                Text(
                    "Approved Observations are shared under Creative Commons Attribution-NonCommercial 4.0 " +
                        "(CC BY-NC 4.0): others may reuse them with credit, but not commercially.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted,
                )
                LinkText(CONSENT_READ_LICENSE) { onOpenLink(AppConfig.LICENSE_URL) }
                CheckRow(CONSENT_ACCEPT_LICENSE + ".", form.acceptLicense, !state.submitting, onAcceptLicenseChange)
            }
        }
        if (linkProblem) Text("No app on this phone can open web links.", style = MaterialTheme.typography.bodySmall, color = DangerText)

        // Display name
        val nameProblem = ConsentRules.nameProblem(form.displayName)
        OutlinedTextField(
            value = form.displayName,
            onValueChange = onDisplayNameChange,
            label = { Text(CONSENT_DISPLAY_NAME) },
            singleLine = true,
            enabled = !state.submitting,
            isError = nameProblem != null,
            supportingText = {
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        nameProblem?.let(::displayNameProblemText) ?: "Shown on your approved Observations if you choose to be credited.",
                        modifier = Modifier.weight(1f),
                    )
                    Text("${ConsentRules.length(form.displayName)}/${ConsentRules.DISPLAY_NAME_MAX}")
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        // Attribution: nothing preselected on the first Consent.
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(CONSENT_ATTRIBUTION_TITLE, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            RadioRow(CONSENT_ATTRIBUTION_NAME, form.attribution == AttributionPreference.DisplayName, !state.submitting) {
                onAttributionChange(AttributionPreference.DisplayName)
            }
            RadioRow(CONSENT_ATTRIBUTION_ANONYMOUS, form.attribution == AttributionPreference.Anonymous, !state.submitting) {
                onAttributionChange(AttributionPreference.Anonymous)
            }
        }

        state.error?.let { error ->
            val (title, message) = consentProblemText(error)
            Text(
                "$title. $message",
                style = MaterialTheme.typography.bodyMedium,
                color = DangerText,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        ChunkyButton(
            if (state.submitting) "Saving…" else CONSENT_SUBMIT,
            onClick = onSubmit,
            enabled = state.canSubmit,
            modifier = Modifier.fillMaxWidth(),
        )
        ChunkyButton(CONSENT_NOT_NOW, onClick = onBack, style = ChunkyStyle.Outline, enabled = !state.submitting, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Finished(title: String, message: String, buttonLabel: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        Text(message, style = MaterialTheme.typography.bodyLarge, color = Ink)
        ChunkyButton(buttonLabel, onClick = onClick, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun InfoText(text: String, live: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = Ink,
        modifier = Modifier
            .fillMaxWidth()
            .background(Tint, RoundedCornerShape(12.dp))
            .padding(12.dp)
            .then(if (live) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
    )
}

@Composable
private fun LinkText(text: String, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline),
        color = Brown,
        modifier = Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp),
    )
}

@Composable
private fun CheckRow(text: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled, colors = CheckboxDefaults.colors(checkedColor = Brown))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun RadioRow(text: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled, colors = RadioButtonDefaults.colors(selectedColor = Brown))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.padding(start = 8.dp))
    }
}
