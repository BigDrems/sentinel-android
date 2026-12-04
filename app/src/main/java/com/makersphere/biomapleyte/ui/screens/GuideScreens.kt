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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.makersphere.biomapleyte.data.SampleData
import com.makersphere.biomapleyte.data.Species
import com.makersphere.biomapleyte.ui.components.BottomActionBar
import com.makersphere.biomapleyte.ui.components.BulletLine
import com.makersphere.biomapleyte.ui.components.ChunkyButton
import com.makersphere.biomapleyte.ui.components.ChunkyCard
import com.makersphere.biomapleyte.ui.components.ChunkyStyle
import com.makersphere.biomapleyte.ui.components.CircleIconButton
import com.makersphere.biomapleyte.ui.components.InfoBox
import com.makersphere.biomapleyte.ui.components.PhotoBlock
import com.makersphere.biomapleyte.ui.components.ScrollPage
import com.makersphere.biomapleyte.ui.components.SentinelIcons
import com.makersphere.biomapleyte.ui.components.StatusTag
import com.makersphere.biomapleyte.ui.components.Tag
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.BrownDark
import com.makersphere.biomapleyte.ui.theme.CardWhite
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.Line
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Paper
import com.makersphere.biomapleyte.ui.theme.ScientificName

@Composable
fun GuideScreen(onOpenSpecies: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<String?>(null) }   // null = all groups
    var threatenedOnly by remember { mutableStateOf(false) }

    val shown = SampleData.species.filter { sp ->
        (group == null || sp.group == group) &&
            (!threatenedOnly || sp.status.threatened) &&
            (query.isBlank() || sp.name.contains(query, ignoreCase = true) || sp.scientific.contains(query, ignoreCase = true))
    }

    ScrollPage(header = {
        Text("Species guide", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 16.dp, top = 12.dp))
    }) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Common or scientific name") },
            leadingIcon = { Icon(SentinelIcons.Search, contentDescription = null, tint = Muted, modifier = Modifier.size(20.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        val groups = listOf(
            "Birds" to SentinelIcons.Sparkle,
            "Mammals" to SentinelIcons.Profile,
            "Reptiles" to SentinelIcons.Mountain,
            "Amphibians" to SentinelIcons.Moon,
        )
        groups.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (name, icon) ->
                    GroupTile(
                        name = name,
                        icon = icon,
                        selected = group == name,
                        modifier = Modifier.weight(1f),
                        onClick = { group = if (group == name) null else name },
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Seen near you", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Checkbox(
                checked = threatenedOnly,
                onCheckedChange = { threatenedOnly = it },
                colors = CheckboxDefaults.colors(checkedColor = Brown),
            )
            Text("Threatened only", style = MaterialTheme.typography.bodySmall, color = Ink)
        }

        if (shown.isEmpty()) {
            Text("No species match. Try another name.", style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
        shown.forEach { sp -> SpeciesRow(sp) { onOpenSpecies(sp.id) } }
    }
}

@Composable
private fun GroupTile(name: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .padding(bottom = 3.dp)
            .background(if (selected) BrownDark else Line, shape)
            .padding(bottom = 3.dp)
            .background(if (selected) Brown else CardWhite, shape)
            .border(2.dp, if (selected) Brown else Line, shape)
            .clickable(onClick = onClick)
            .padding(12.dp)
            .height(52.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) Color(0xFFE2D6C6) else Brown, modifier = Modifier.size(22.dp))
        Text(name, style = MaterialTheme.typography.titleSmall, color = if (selected) Color.White else Ink)
    }
}

@Composable
private fun SpeciesRow(sp: Species, onClick: () -> Unit) {
    ChunkyCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(sp.photo))
            Column(Modifier.weight(1f)) {
                Text(sp.name, style = MaterialTheme.typography.titleSmall)
                Text(sp.scientific, style = ScientificName)
            }
            StatusTag(sp.status)
        }
    }
}

// ---------------- Species page ----------------

@Composable
fun SpeciesScreen(speciesId: String, onBack: () -> Unit, onSeeOnMap: () -> Unit, onSawOne: () -> Unit) {
    val sp = SampleData.speciesById(speciesId) ?: SampleData.species[0]
    var saved by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Paper)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box {
                PhotoBlock(sp.photo, height = 250.dp)
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    CircleIconButton(SentinelIcons.Back, "Back to guide", onBack)
                    CircleIconButton(
                        SentinelIcons.Bookmark,
                        if (saved) "Saved" else "Save to my list",
                        { saved = !saved },
                        background = if (saved) Brown else CardWhite,
                        tint = if (saved) Color.White else Ink,
                    )
                }
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusTag(sp.status, long = true)
                        if (sp.extraTag != null) Tag(sp.extraTag)
                    }
                    Text(sp.name, style = MaterialTheme.typography.titleLarge)
                    Text(sp.scientific, style = ScientificName)
                }
                ChunkyCard(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("How to recognise it", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        sp.traits.forEach { BulletLine(it) }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Where it lives", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    Text(sp.habitat, style = MaterialTheme.typography.bodyMedium, color = Ink)
                }
                if (sp.status.threatened) {
                    InfoBox(SentinelIcons.Shield, "Never approach a nest or den. Sightings of this species are always shown on the map with a blurred location.")
                }
            }
        }
        BottomActionBar {
            ChunkyButton("See on map", onClick = onSeeOnMap, style = ChunkyStyle.Outline, modifier = Modifier.weight(1f))
            ChunkyButton("I saw one", onClick = onSawOne, modifier = Modifier.weight(1f))
        }
    }
}
