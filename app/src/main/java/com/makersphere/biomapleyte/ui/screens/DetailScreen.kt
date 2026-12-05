package com.makersphere.biomapleyte.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.makersphere.biomapleyte.data.SampleData
import com.makersphere.biomapleyte.config.FeatureFlags
import com.makersphere.biomapleyte.data.SightingState
import com.makersphere.biomapleyte.ui.components.Avatar
import com.makersphere.biomapleyte.ui.components.BottomActionBar
import com.makersphere.biomapleyte.ui.components.ChunkyButton
import com.makersphere.biomapleyte.ui.components.ChunkyCard
import com.makersphere.biomapleyte.ui.components.ChunkyStyle
import com.makersphere.biomapleyte.ui.components.CircleIconButton
import com.makersphere.biomapleyte.ui.components.PhotoBlock
import com.makersphere.biomapleyte.ui.components.SentinelIcons
import com.makersphere.biomapleyte.ui.components.StateTag
import com.makersphere.biomapleyte.ui.components.StatusTag
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Paper
import com.makersphere.biomapleyte.ui.theme.ScientificName

@Composable
fun DetailScreen(sightingId: String, onBack: () -> Unit, onOpenSpecies: (String) -> Unit) {
    val s = SampleData.sightingById(sightingId)
    val species = SampleData.speciesById(s.speciesId)
    var agreed by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Paper)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box {
                PhotoBlock(s.photo, height = 280.dp)
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    CircleIconButton(SentinelIcons.Back, "Back to map", onBack)
                    CircleIconButton(SentinelIcons.Download, "Share sighting", {})
                }
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (species != null) StatusTag(species.status, long = true)
                        StateTag(s.state)
                    }
                    Text(
                        s.title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = if (species != null) Modifier.clickable { onOpenSpecies(species.id) } else Modifier,
                    )
                    if (species != null) Text(species.scientific, style = ScientificName)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat("Count", s.count.toString(), Modifier.weight(1f))
                    Stat("Behavior", s.behavior, Modifier.weight(1f))
                    Stat("Seen", s.time.substringAfter(", "), Modifier.weight(1f))
                }

                ChunkyCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(52.dp).background(Color0, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                            Icon(SentinelIcons.Pin, contentDescription = null, tint = Brown, modifier = Modifier.size(24.dp))
                        }
                        Column {
                            Text("Near ${s.place}", style = MaterialTheme.typography.titleSmall)
                            val threatened = species?.status?.threatened == true
                            Text(
                                if (threatened) "Location blurred to ~1 km to protect this species" else "Location shared to ~100 m",
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(s.initials, background = Brown)
                    Column {
                        Text("Recorded by ${s.observer}", style = MaterialTheme.typography.titleSmall)
                        if (FeatureFlags.COMMUNITY_ENABLED) {
                            val confirms = s.confirmations + if (agreed) 1 else 0
                            Text(
                                if (s.state == SightingState.NeedsId && confirms == 0) "Waiting for the community to help identify"
                                else "ID confirmed by $confirms community members",
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                            )
                        }
                    }
                }

                if (s.note.isNotBlank()) {
                    ChunkyCard(Modifier.fillMaxWidth()) {
                        Text(s.note, style = MaterialTheme.typography.bodyMedium, color = Ink)
                    }
                }
            }
        }
        // Identifying other people's sightings is Reviewer work on Web (see FeatureFlags).
        if (FeatureFlags.COMMUNITY_ENABLED) BottomActionBar {
            ChunkyButton("Suggest other ID", onClick = {}, style = ChunkyStyle.Outline, modifier = Modifier.weight(1f))
            ChunkyButton(
                if (agreed) "You agreed" else "Agree with ID",
                onClick = { agreed = true },
                style = if (agreed) ChunkyStyle.Secondary else ChunkyStyle.Primary,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private val Color0 = androidx.compose.ui.graphics.Color(0xFFE4E3D2)

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    ChunkyCard(modifier) {
        Column {
            Text(label, style = MaterialTheme.typography.bodySmall, color = Muted)
            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}
