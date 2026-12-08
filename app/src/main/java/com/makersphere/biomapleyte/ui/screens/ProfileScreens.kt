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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.makersphere.biomapleyte.ui.components.ChunkyCard
import com.makersphere.biomapleyte.ui.components.SentinelIcons
import com.makersphere.biomapleyte.ui.components.WelcomeBrown
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Paper
import com.makersphere.biomapleyte.ui.theme.Tint

/** Words the Profile shows while nobody can sign in. Plain values, so tests can check them. */
const val PROFILE_NOT_SIGNED_IN = "Not signed in"
const val PROFILE_NOT_SIGNED_IN_DETAIL = "Sign-in is not available yet. Your Drafts stay on this phone."

@Composable
fun ProfileScreen(
    onFieldLog: () -> Unit,
    onPrivacyNotice: () -> Unit,
    viewModel: ProfileViewModel = viewModel(factory = ProfileViewModel.Factory),
) {
    val draftCount by viewModel.draftCount.collectAsStateWithLifecycle()
    ProfileContent(draftCount = draftCount, onFieldLog = onFieldLog, onPrivacyNotice = onPrivacyNotice)
}

/**
 * Shows only real data from this phone. No levels, badges, points or league: they were
 * invented numbers, and rankings conflict with "no per-user trails" (business-logic v1.1).
 * No name and no log-out either: nobody can be signed in until the server supports it.
 *
 * @param draftCount Drafts saved on this phone; null until the database first answers.
 */
@Composable
fun ProfileContent(draftCount: Int?, onFieldLog: () -> Unit, onPrivacyNotice: () -> Unit) {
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
                Text(PROFILE_NOT_SIGNED_IN, style = MaterialTheme.typography.titleLarge, color = Paper)
                Text(PROFILE_NOT_SIGNED_IN_DETAIL, style = MaterialTheme.typography.bodySmall, color = Color(0xFFE2D6C6))
            }
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ChunkyCard(Modifier.fillMaxWidth()) {
                Column {
                    // Blank for the split second before the database answers.
                    MenuRow(SentinelIcons.Log, "My Observations", draftCount?.let(::draftCountText).orEmpty(), onFieldLog)
                    HorizontalDivider(color = Tint)
                    MenuRow(SentinelIcons.Shield, "Privacy notice", "", onPrivacyNotice)
                }
            }
        }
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
