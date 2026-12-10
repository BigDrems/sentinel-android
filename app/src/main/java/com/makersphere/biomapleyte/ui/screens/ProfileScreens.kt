package com.makersphere.biomapleyte.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.makersphere.biomapleyte.ui.components.ChunkyButton
import com.makersphere.biomapleyte.ui.components.ChunkyCard
import com.makersphere.biomapleyte.ui.components.SentinelIcons
import com.makersphere.biomapleyte.ui.components.WelcomeBrown
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Paper
import com.makersphere.biomapleyte.ui.theme.Tint

/** Words the Profile shows. Plain values, so tests can check them. */
const val PROFILE_NOT_SIGNED_IN = "Not signed in"
const val PROFILE_NOT_SIGNED_IN_DETAIL = "Sign-in is not available yet. Your Drafts stay on this phone."
const val PROFILE_SIGN_IN_DETAIL = "Sign in to contribute. Your Drafts stay on this phone."
const val PROFILE_SESSION_ENDED_DETAIL = "Your sign-in ended. Sign in again to contribute. Your Drafts stay on this phone."
const val PROFILE_SIGNED_IN = "Signed in"
const val PROFILE_SIGNED_IN_DETAIL = "Signed in with Google"
const val PROFILE_SIGN_OUT = "Sign out"
const val PROFILE_SIGN_OUT_CONFIRM_TEXT = "You can sign in again at any time. Your Drafts stay on this phone."
const val PROFILE_CONSENT_NEEDED = "Consent needed"
const val PROFILE_CONSENT_CURRENT = "Consent up to date"
const val PROFILE_CONSENT_CHECKING = "Checking your account…"
const val PROFILE_CONSENT_UNKNOWN = "Couldn't check your account"

/** How the Profile shows the account. Built from real data only (ProfileViewModel). */
sealed interface ProfileAccount {
    /** [sessionEnded]: the session ended on its own, so say "sign in again". */
    data class NotSignedIn(val signInAvailable: Boolean, val sessionEnded: Boolean = false) : ProfileAccount

    /** [displayName] is null until the server answers. */
    data class SignedIn(val displayName: String?, val consent: ConsentStatus, val signingOut: Boolean = false) : ProfileAccount {
        override fun toString() = "SignedIn(consent=$consent, signingOut=$signingOut)"
    }
}

/** Contributor Consent as the Profile shows it. */
enum class ConsentStatus { Current, Needed, Checking, Unknown }

@Composable
fun ProfileScreen(
    onFieldLog: () -> Unit,
    onPrivacyNotice: () -> Unit,
    onSignIn: () -> Unit,
    onReviewConsent: () -> Unit,
    viewModel: ProfileViewModel = viewModel(factory = ProfileViewModel.Factory),
) {
    val draftCount by viewModel.draftCount.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onShown() }
    ProfileContent(
        draftCount = draftCount,
        onFieldLog = onFieldLog,
        onPrivacyNotice = onPrivacyNotice,
        account = account,
        onSignIn = onSignIn,
        onReviewConsent = onReviewConsent,
        onRetryAccount = viewModel::retry,
        onSignOut = viewModel::signOut,
    )
}

/**
 * Shows only real data: the Draft count from this phone and the account from the server.
 * No levels, badges, points or league: they were invented numbers, and rankings conflict with
 * "no per-user trails" (business-logic v1.1). No email: the app never receives it from the API.
 *
 * @param draftCount Drafts saved on this phone; null until the database first answers.
 */
@Composable
fun ProfileContent(
    draftCount: Int?,
    onFieldLog: () -> Unit,
    onPrivacyNotice: () -> Unit,
    account: ProfileAccount = ProfileAccount.NotSignedIn(signInAvailable = false),
    onSignIn: () -> Unit = {},
    onReviewConsent: () -> Unit = {},
    onRetryAccount: () -> Unit = {},
    onSignOut: () -> Unit = {},
) {
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    val (title, detail) = when (account) {
        is ProfileAccount.NotSignedIn -> PROFILE_NOT_SIGNED_IN to when {
            !account.signInAvailable -> PROFILE_NOT_SIGNED_IN_DETAIL
            account.sessionEnded -> PROFILE_SESSION_ENDED_DETAIL
            else -> PROFILE_SIGN_IN_DETAIL
        }
        is ProfileAccount.SignedIn -> (account.displayName ?: PROFILE_SIGNED_IN) to PROFILE_SIGNED_IN_DETAIL
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // Brown header
        Row(
            Modifier
                .fillMaxWidth()
                .background(WelcomeBrown)
                .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(68.dp).background(Paper, CircleShape).border(4.dp, Brown, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(SentinelIcons.Profile, contentDescription = null, tint = Brown, modifier = Modifier.size(30.dp)) }
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge, color = Paper)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = Color(0xFFE2D6C6))
            }
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (account is ProfileAccount.NotSignedIn && account.signInAvailable) {
                ChunkyButton(GOOGLE_SIGN_IN_LABEL, onClick = onSignIn, modifier = Modifier.fillMaxWidth())
            }
            ChunkyCard(Modifier.fillMaxWidth()) {
                Column {
                    // Blank for the split second before the database answers.
                    MenuRow(SentinelIcons.Log, "My Observations", draftCount?.let(::draftCountText).orEmpty(), onFieldLog)
                    HorizontalDivider(color = Tint)
                    MenuRow(SentinelIcons.Shield, "Privacy notice", "", onPrivacyNotice)
                }
            }
            if (account is ProfileAccount.SignedIn) {
                ChunkyCard(Modifier.fillMaxWidth()) {
                    Column {
                        when (account.consent) {
                            ConsentStatus.Needed -> MenuRow(SentinelIcons.Check, PROFILE_CONSENT_NEEDED, "Review", onReviewConsent)
                            ConsentStatus.Current -> InfoRow(SentinelIcons.Check, PROFILE_CONSENT_CURRENT)
                            ConsentStatus.Checking -> InfoRow(SentinelIcons.Check, PROFILE_CONSENT_CHECKING)
                            ConsentStatus.Unknown -> MenuRow(SentinelIcons.WifiOff, PROFILE_CONSENT_UNKNOWN, "Try again", onRetryAccount)
                        }
                        HorizontalDivider(color = Tint)
                        MenuRow(
                            SentinelIcons.Lock,
                            PROFILE_SIGN_OUT,
                            if (account.signingOut) "Signing out…" else "",
                            onClick = { if (!account.signingOut) confirmSignOut = true },
                        )
                    }
                }
            }
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sign out?") },
            text = { Text(PROFILE_SIGN_OUT_CONFIRM_TEXT) },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    onSignOut()
                }) { Text(PROFILE_SIGN_OUT, color = Brown) }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel", color = Brown) } },
        )
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Brown, modifier = Modifier.size(20.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, trailing: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Brown, modifier = Modifier.size(20.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (trailing.isNotEmpty()) Text(trailing, style = MaterialTheme.typography.bodySmall, color = Muted)
        Icon(SentinelIcons.Chevron, contentDescription = null, tint = Muted, modifier = Modifier.size(16.dp))
    }
}
