package com.makersphere.biomapleyte.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.makersphere.biomapleyte.config.FeatureFlags
import com.makersphere.biomapleyte.ui.components.ChunkyCard
import com.makersphere.biomapleyte.ui.components.CircleIconButton
import com.makersphere.biomapleyte.ui.components.SentinelIcons
import com.makersphere.biomapleyte.ui.components.WelcomeBrown
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.CardWhite
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.Line
import com.makersphere.biomapleyte.ui.theme.LineStrong
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Paper
import com.makersphere.biomapleyte.ui.theme.Tint

@Composable
fun ProfileScreen(
    onFieldLog: () -> Unit,
    onLeaderboard: () -> Unit,
    onLogOut: () -> Unit,
    viewModel: ProfileViewModel = viewModel(factory = ProfileViewModel.Factory),
) {
    val draftCount by viewModel.draftCount.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // Brown header
        Column(
            Modifier
                .fillMaxWidth()
                .background(WelcomeBrown)
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 56.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                CircleIconButton(SentinelIcons.Close, "Log out", onLogOut, background = Brown, tint = Paper, outlined = false)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier.size(68.dp).background(Paper, CircleShape).border(4.dp, Brown, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text("MU", style = MaterialTheme.typography.titleMedium, color = Brown) }
                Column {
                    Text("Mike U.", style = MaterialTheme.typography.titleLarge, color = Paper)
                    Text("Forest Ranger · Level 3", style = MaterialTheme.typography.bodySmall, color = Color(0xFFE2D6C6))
                }
            }
            Box(Modifier.fillMaxWidth().height(8.dp).background(Brown, RoundedCornerShape(4.dp))) {
                Box(Modifier.fillMaxWidth(0.64f).height(8.dp).background(Paper, RoundedCornerShape(4.dp)))
            }
            Text("16 more verified sightings to reach Eagle Eye", style = MaterialTheme.typography.bodySmall, color = Color(0xFFE2D6C6))
        }

        // Stat tiles overlap the header a little
        Row(
            Modifier.fillMaxWidth().offset(y = (-36).dp).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatTile("24", "Sightings", Modifier.weight(1f))
            StatTile("11", "Species", Modifier.weight(1f))
            StatTile("37", "IDs helped", Modifier.weight(1f))
        }

        Column(Modifier.offset(y = (-20).dp).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Badges", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Badge(SentinelIcons.Camera, "First sighting", unlocked = true)
                Badge(SentinelIcons.Moon, "Night owl", unlocked = true)
                Badge(SentinelIcons.Mountain, "Ridge walker", unlocked = true)
                Badge(SentinelIcons.Lock, "Eagle Eye", unlocked = false)
            }
            ChunkyCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column {
                    if (FeatureFlags.COMMUNITY_ENABLED) {
                        MenuRow(SentinelIcons.Trophy, "Weekly league", "#4 · Tarsier", onLeaderboard)
                        HorizontalDivider(color = Tint)
                    }
                    // Blank for the split second before the database answers.
                    MenuRow(SentinelIcons.Log, "My Observations", draftCount?.let(::draftCountText).orEmpty(), onFieldLog)
                    HorizontalDivider(color = Tint)
                    MenuRow(SentinelIcons.Bookmark, "Saved species", "", {})
                    HorizontalDivider(color = Tint)
                    MenuRow(SentinelIcons.Download, "Offline maps", "Leyte", {})
                }
            }
        }
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier) {
    ChunkyCard(modifier) {
        Column {
            Text(value, style = MaterialTheme.typography.titleLarge)
            Text(label, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}

@Composable
private fun Badge(icon: ImageVector, label: String, unlocked: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .padding(bottom = 3.dp)
                .size(64.dp)
                .background(if (unlocked) Brown else Line, CircleShape)
                .padding(bottom = 3.dp)
                .background(if (unlocked) CardWhite else Tint, CircleShape)
                .border(2.dp, if (unlocked) Brown else LineStrong, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (unlocked) Brown else Muted, modifier = Modifier.size(26.dp))
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (unlocked) Ink else Muted, textAlign = TextAlign.Center)
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, trailing: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Brown, modifier = Modifier.size(20.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (trailing.isNotEmpty()) Text(trailing, style = MaterialTheme.typography.bodySmall, color = Muted)
        Icon(SentinelIcons.Chevron, contentDescription = null, tint = Muted, modifier = Modifier.size(16.dp))
    }
}
