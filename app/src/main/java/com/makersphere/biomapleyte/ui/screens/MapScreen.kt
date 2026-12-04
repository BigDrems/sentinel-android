package com.makersphere.biomapleyte.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.makersphere.biomapleyte.data.SampleData
import com.makersphere.biomapleyte.ui.components.SentinelIcons
import com.makersphere.biomapleyte.ui.components.SightingRow
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.BrownDark
import com.makersphere.biomapleyte.ui.theme.CardWhite
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.Line
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Paper
import com.makersphere.biomapleyte.ui.theme.Slate

private val MapLand = Color(0xFFE4E3D2)
private val MapWater = Color(0xFFA9C2D3)
private val MapForest = Color(0xFFD3D8C0)
private val MapContour = Color(0xFFC6CDB0)

// Pins on the fake map: x/y are fractions of the map size (0..1)
private data class MapPin(val x: Float, val y: Float, val sightingId: String?, val big: Boolean = false)

private val pins = listOf(
    MapPin(0.62f, 0.22f, "s1", big = true),
    MapPin(0.24f, 0.30f, "s2"),
    MapPin(0.40f, 0.47f, null),
    MapPin(0.78f, 0.37f, null),
)

@Composable
fun MapScreen(onOpenSighting: (String) -> Unit) {
    var filter by remember { mutableStateOf("All") }
    var query by remember { mutableStateOf("") }

    BoxWithConstraints(Modifier.fillMaxSize().background(MapLand)) {
        val w = maxWidth
        val h = maxHeight

        // 1) The drawn map. A real map (Google Maps / MapLibre) comes later.
        Canvas(Modifier.fillMaxSize()) {
            val river = Path().apply {
                moveTo(-20f, size.height * 0.36f)
                cubicTo(size.width * 0.2f, size.height * 0.31f, size.width * 0.36f, size.height * 0.43f, size.width * 0.59f, size.height * 0.39f)
                cubicTo(size.width * 0.8f, size.height * 0.35f, size.width * 0.92f, size.height * 0.30f, size.width + 20f, size.height * 0.34f)
            }
            drawPath(river, MapWater, style = Stroke(width = 18.dp.toPx()))
            val forest = Path().apply {
                moveTo(0f, size.height * 0.62f)
                cubicTo(size.width * 0.3f, size.height * 0.57f, size.width * 0.5f, size.height * 0.66f, size.width, size.height * 0.59f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(forest, MapForest)
            val c = Offset(size.width * 0.77f, size.height * 0.2f)
            for (r in listOf(1f, 0.66f, 0.33f)) {
                drawOval(
                    color = MapContour,
                    topLeft = Offset(c.x - 90.dp.toPx() * r, c.y - 60.dp.toPx() * r),
                    size = Size(180.dp.toPx() * r, 120.dp.toPx() * r),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            drawLine(Paper, Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.45f), strokeWidth = 6.dp.toPx())
            drawLine(Paper, Offset(size.width * 0.46f, 0f), Offset(size.width * 0.54f, size.height), strokeWidth = 4.dp.toPx())
        }

        // 2) Pins
        pins.forEach { pin ->
            val pinSize: Dp = if (pin.big) 44.dp else 36.dp
            Box(
                modifier = Modifier
                    .offset(x = w * pin.x - pinSize / 2, y = h * pin.y - pinSize)
                    .size(pinSize)
                    .rotate(-45f)
                    .background(BrownDark, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomEnd = 22.dp, bottomStart = 4.dp))
                    .border(3.dp, CardWhite, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomEnd = 22.dp, bottomStart = 4.dp))
                    .clickable(enabled = pin.sightingId != null) { pin.sightingId?.let(onOpenSighting) },
                contentAlignment = Alignment.Center,
            ) {
                if (pin.big) Text("3", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.rotate(45f))
            }
        }
        // "You are here"
        Box(
            Modifier
                .offset(x = w * 0.5f - 11.dp, y = h * 0.4f)
                .size(22.dp)
                .background(Slate.copy(alpha = 0.2f), CircleShape)
                .padding(3.dp)
                .background(CardWhite, CircleShape)
                .padding(3.dp)
                .background(Slate, CircleShape),
        )

        // 3) Search + filter chips on top
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .background(CardWhite, RoundedCornerShape(24.dp))
                        .border(2.dp, Line, RoundedCornerShape(24.dp))
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(SentinelIcons.Search, contentDescription = null, tint = Muted, modifier = Modifier.size(20.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("Search species or place", style = MaterialTheme.typography.bodyMedium, color = Muted)
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Ink),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Box(
                    Modifier
                        .size(48.dp)
                        .background(CardWhite, CircleShape)
                        .border(2.dp, Line, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(SentinelIcons.Filter, contentDescription = "Filters", tint = Ink, modifier = Modifier.size(20.dp))
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Birds", "Mammals", "Reptiles", "Amphibians").forEach { chip ->
                    FilterChipChunky(chip, selected = filter == chip) { filter = chip }
                }
            }
        }

        // 4) Bottom sheet with nearby sightings
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Paper, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).height(4.dp).background(Line, RoundedCornerShape(2.dp)))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Text("Nearby sightings", style = MaterialTheme.typography.titleMedium)
                Text("within 5 km", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            val shown = SampleData.nearby.filter { s ->
                val sp = SampleData.speciesById(s.speciesId)
                (filter == "All" || sp?.group == filter) &&
                    (query.isBlank() || s.title.contains(query, ignoreCase = true) || s.place.contains(query, ignoreCase = true))
            }
            if (shown.isEmpty()) {
                Text(
                    "No sightings here yet. Be the first!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            shown.forEach { s -> SightingRow(s, onClick = { onOpenSighting(s.id) }, showState = false) }
        }
    }
}

/** Small pill-shaped filter chip with a chunky edge. */
@Composable
fun FilterChipChunky(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .padding(bottom = 3.dp)
            .background(if (selected) BrownDark else Line, shape)
            .padding(bottom = 3.dp)
            .background(if (selected) Brown else CardWhite, shape)
            .border(2.dp, if (selected) Brown else Line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Color.White else Ink,
        )
    }
}
