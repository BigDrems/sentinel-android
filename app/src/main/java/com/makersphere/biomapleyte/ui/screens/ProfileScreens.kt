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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.makersphere.biomapleyte.data.SampleData
import com.makersphere.biomapleyte.data.Sighting
import com.makersphere.biomapleyte.data.SightingState
import com.makersphere.biomapleyte.ui.components.Bantay
import com.makersphere.biomapleyte.ui.components.BackHeader
import com.makersphere.biomapleyte.ui.components.ChunkyButton
import com.makersphere.biomapleyte.ui.components.ChunkyCard
import com.makersphere.biomapleyte.ui.components.ChunkyStyle
import com.makersphere.biomapleyte.ui.components.CircleIconButton
import com.makersphere.biomapleyte.ui.components.SentinelIcons
import com.makersphere.biomapleyte.ui.components.SightingRow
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
fun ProfileScreen(onFieldLog: () -> Unit, onLeaderboard: () -> Unit, onLogOut: () -> Unit) {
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
                    MenuRow(SentinelIcons.Trophy, "Weekly league", "#4 · Tarsier", onLeaderboard)
                    HorizontalDivider(color = Tint)
                    MenuRow(SentinelIcons.Log, "My field log", "2 drafts", onFieldLog)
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

// ---------------- Field log ----------------

@Composable
fun FieldLogScreen(onBack: () -> Unit, onOpen: (Sighting) -> Unit, onCapture: () -> Unit) {
    // A changeable copy of the sample list, so "Sync now" can update it
    val log = remember { mutableStateListOf<Sighting>().apply { addAll(SampleData.myLog) } }
    var filter by remember { mutableStateOf("All") }

    val shown = log.filter {
        when (filter) {
            "Drafts" -> it.state == SightingState.Draft
            "Waiting" -> it.state == SightingState.Waiting
            "Published" -> it.state == SightingState.Verified || it.state == SightingState.NeedsId
            else -> true
        }
    }
    val waiting = log.count { it.state == SightingState.Waiting }

    Column(Modifier.fillMaxSize().background(Paper)) {
        BackHeader("My field log", onBack)
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("All", "Drafts", "Waiting", "Published").forEach { f ->
                FilterChipChunky(f, selected = filter == f) { filter = f }
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (waiting > 0 && (filter == "All" || filter == "Waiting")) {
                ChunkyCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(SentinelIcons.Cloud, contentDescription = null, tint = Brown, modifier = Modifier.size(22.dp))
                        Text(
                            "$waiting sighting waiting. It uploads by itself when you're back online.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Ink,
                            modifier = Modifier.weight(1f),
                        )
                        ChunkyButton(
                            "Sync now",
                            onClick = {
                                // replace each Waiting item with a Verified copy
                                for (i in log.indices) {
                                    if (log[i].state == SightingState.Waiting) log[i] = log[i].copy(state = SightingState.Verified)
                                }
                            },
                            height = 36.dp,
                            modifier = Modifier.size(width = 112.dp, height = 40.dp),
                        )
                    }
                }
            }

            if (shown.isEmpty()) {
                EmptyLog(onCapture)
            } else {
                shown.forEach { s -> SightingRow(s, onClick = { onOpen(s) }) }
            }
        }
    }
}

@Composable
private fun EmptyLog(onCapture: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Bantay(140.dp)
        Text("Nothing here yet", style = MaterialTheme.typography.titleMedium)
        Text(
            "Your sightings will show up here. Even a common bird helps map where wildlife lives.",
            style = MaterialTheme.typography.bodyMedium,
            color = Muted,
            textAlign = TextAlign.Center,
        )
        ChunkyButton("Record a sighting", onClick = onCapture, modifier = Modifier.fillMaxWidth())
    }
}
