package com.makersphere.biomapleyte.ui.components

import com.makersphere.biomapleyte.navigation.splitAroundCamera
import com.makersphere.biomapleyte.navigation.TabRoutes
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.makersphere.biomapleyte.data.SampleData
import com.makersphere.biomapleyte.data.Sighting
import com.makersphere.biomapleyte.data.SightingState
import com.makersphere.biomapleyte.data.Status
import com.makersphere.biomapleyte.navigation.Route
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.BrownDark
import com.makersphere.biomapleyte.ui.theme.BrownSoft
import com.makersphere.biomapleyte.ui.theme.CardWhite
import com.makersphere.biomapleyte.ui.theme.DangerBg
import com.makersphere.biomapleyte.ui.theme.DangerText
import com.makersphere.biomapleyte.ui.theme.Gold
import com.makersphere.biomapleyte.ui.theme.GoldDark
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.Line
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Paper
import com.makersphere.biomapleyte.ui.theme.ScientificName
import com.makersphere.biomapleyte.ui.theme.Slate
import com.makersphere.biomapleyte.ui.theme.Tint

// Extra colors only a few screens use
val CameraBlack = Color(0xFF17110D)
val WelcomeBrown = Color(0xFF2A1C14)
val Cream = Color(0xFFF1E4CC)

// ---------- Small building blocks ----------

@Composable
fun Tag(text: String, background: Color = Tint, color: Color = Brown) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier = Modifier
            .background(background, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
fun StatusTag(status: Status, long: Boolean = false) {
    val text = if (long) status.label else status.code
    if (status == Status.CR || status == Status.EN) Tag(text, DangerBg, DangerText) else Tag(text)
}

@Composable
fun StateTag(state: SightingState) {
    when (state) {
        SightingState.Verified -> Tag("Verified")
        SightingState.NeedsId -> Tag("Needs ID")
        SightingState.Draft -> Tag("Draft")
        SightingState.Waiting -> Tag("Waiting")
    }
}

@Composable
fun Avatar(initials: String, size: Dp = 40.dp, background: Color = BrownSoft) {
    Box(
        modifier = Modifier
            .size(size)
            .background(background, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.34f).sp)
    }
}

/** Colored block standing in for a photo until we have real images. */
@Composable
fun PhotoBlock(color: Color, modifier: Modifier = Modifier, height: Dp = 170.dp) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(18.dp))
            .background(color),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val shade = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, size.height * 0.4f)
                lineTo(0f, size.height * 0.7f)
                close()
            }
            drawPath(shade, Color(0x553A5240))
        }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = Muted)
}

/** Round icon button (back, close, filters...). The circle is 44dp; the touch area is 48dp. */
@Composable
fun CircleIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    background: Color = CardWhite,
    tint: Color = Ink,
    outlined: Boolean = true,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .background(background, CircleShape)
                .then(if (outlined) Modifier.border(2.dp, Line, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
}

/** Header with a back arrow and an optional decorative title. */
@Composable
fun BackHeader(title: String?, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 16.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CircleIconButton(SentinelIcons.Back, "Back", onBack, background = Color.Transparent, outlined = false)
        if (title != null) Text(title, style = MaterialTheme.typography.headlineMedium)
    }
}

/** White bar pinned to the bottom of a screen, for the main buttons. */
@Composable
fun BottomActionBar(content: @Composable RowScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(CardWhite)) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(Line))
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** Standard page: optional header, scrolling middle, optional bottom bar. */
@Composable
fun ScrollPage(
    header: @Composable () -> Unit = {},
    bottomBar: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        header()
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
        if (bottomBar != null) BottomActionBar(bottomBar)
    }
}

/** One sighting as a tappable row (map sheet, field log...). */
@Composable
fun SightingRow(sighting: Sighting, onClick: () -> Unit, showState: Boolean = true) {
    val species = SampleData.speciesById(sighting.speciesId)
    ChunkyCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(sighting.photo))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(sighting.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (species != null) Text(species.scientific, style = ScientificName)
                val meta = listOf(sighting.distance, sighting.place, sighting.time).filter { it.isNotEmpty() }.joinToString(" · ")
                Text(meta, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (showState) StateTag(sighting.state) else if (species != null) StatusTag(species.status)
        }
    }
}

// ---------- Mascot: Bantay the eaglet ----------

@Composable
fun Bantay(size: Dp, modifier: Modifier = Modifier, bobbing: Boolean = true, tilt: Float = 0f) {
    val transition = rememberInfiniteTransition(label = "bob")
    val bob by transition.animateFloat(
        initialValue = 0f,
        targetValue = -6f,
        animationSpec = infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bobY",
    )
    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                translationY = if (bobbing) bob * density else 0f
                rotationZ = tilt
            },
    ) {
        val s = this.size.minDimension / 120f
        fun p(x: Float, y: Float) = Offset(x * s, y * s)

        val crest = Path().apply {
            moveTo(44 * s, 30 * s); lineTo(38 * s, 8 * s); lineTo(52 * s, 24 * s); lineTo(56 * s, 4 * s)
            lineTo(62 * s, 24 * s); lineTo(72 * s, 6 * s); lineTo(70 * s, 28 * s); lineTo(84 * s, 14 * s)
            lineTo(78 * s, 34 * s); close()
        }
        drawPath(crest, Color(0xFF8A6E52))
        rotate(20f, pivot = p(22f, 80f)) { drawOval(Brown, topLeft = p(10f, 60f), size = Size(24 * s, 40 * s)) }
        rotate(-20f, pivot = p(98f, 80f)) { drawOval(Brown, topLeft = p(86f, 60f), size = Size(24 * s, 40 * s)) }
        drawCircle(BrownSoft, radius = 40 * s, center = p(60f, 72f))
        drawOval(Cream, topLeft = p(38f, 84f), size = Size(44 * s, 28 * s))
        drawOval(Paper, topLeft = p(29f, 35f), size = Size(62 * s, 50 * s))
        for (x in listOf(47f, 73f)) {
            drawCircle(Color.White, radius = 11 * s, center = p(x, 57f))
            drawCircle(BrownDark, radius = 11 * s, center = p(x, 57f), style = Stroke(width = 2 * s))
        }
        for (x in listOf(49f, 71f)) {
            drawCircle(Slate, radius = 6.5f * s, center = p(x, 58f))
            drawCircle(CameraBlack, radius = 3.2f * s, center = p(x, 58f))
            drawCircle(Color.White, radius = 1.8f * s, center = p(x + 2f, 55.5f))
        }
        val beak = Path().apply {
            moveTo(52 * s, 68 * s)
            cubicTo(57.3f * s, 64.7f * s, 62.7f * s, 64.7f * s, 68 * s, 68 * s)
            cubicTo(67.3f * s, 76 * s, 64.3f * s, 81.3f * s, 59 * s, 84 * s)
            cubicTo(61 * s, 78 * s, 58.7f * s, 72.7f * s, 52 * s, 68 * s)
            close()
        }
        drawPath(beak, Gold)
        drawPath(beak, GoldDark, style = Stroke(width = 2 * s, join = StrokeJoin.Round))
        for (fx in listOf(50f, 70f)) {
            for (dx in listOf(-4f, 0f, 4f)) {
                drawLine(Gold, p(fx, 112f), p(fx + dx, 118f), strokeWidth = 3 * s, cap = StrokeCap.Round)
            }
        }
    }
}

/** Bantay + a speech bubble. */
@Composable
fun BantaySays(text: String, mascotSize: Dp = 60.dp, tilt: Float = 0f) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Bantay(mascotSize, tilt = tilt)
        ChunkyCard(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Ink)
        }
    }
}

// ---------- Bottom tab bar ----------

@Composable
fun SentinelBottomBar(current: Route, onTab: (Route) -> Unit, onCapture: () -> Unit) {
    // Left and right of the camera. Both halves get the same width (weight 1 each) and the
    // camera slot has a fixed width, so the camera stays exactly centered however many tabs
    // each side has. Tabs share their half equally.
    val (left, right) = splitAroundCamera(TabRoutes)
    Column(Modifier.fillMaxWidth().background(CardWhite)) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(Line))
        Row(
            modifier = Modifier.fillMaxWidth().height(68.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                left.forEach { TabItem(it, current == it) { onTab(it) } }
            }
            Box(Modifier.width(CameraSlotWidth), contentAlignment = Alignment.Center) {
                CaptureButton(onCapture)
            }
            Row(Modifier.weight(1f).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                right.forEach { TabItem(it, current == it) { onTab(it) } }
            }
        }
    }
}

private val CameraSlotWidth = 88.dp

/** The icon and label each tab shows. */
private fun tabLook(route: Route): Pair<ImageVector, String> = when (route) {
    Route.FieldLog -> SentinelIcons.Log to "My Observations"
    Route.Map -> SentinelIcons.Map to "Map"
    Route.Feed -> SentinelIcons.Feed to "Feed"
    Route.Guide -> SentinelIcons.Guide to "Guide"
    Route.Profile -> SentinelIcons.Profile to "Profile"
    else -> error("$route is not a tab")
}

@Composable
private fun RowScope.TabItem(route: Route, selected: Boolean, onClick: () -> Unit) {
    val (icon, label) = tabLook(route)
    val color = if (selected) Brown else Muted
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier
                .background(if (selected) Tint else Color.Transparent, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The big gold camera button in the middle of the tab bar (chunky, presses down). */
@Composable
fun CaptureButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val faceOffset by animateDpAsState(if (pressed) 5.dp else 0.dp, label = "capturePress")
    Box(
        modifier = Modifier
            .size(width = 58.dp, height = 63.dp)
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = "Record a sighting", onClick = onClick),
    ) {
        Box(Modifier.size(58.dp).offset(y = 5.dp).background(GoldDark, CircleShape))
        Box(
            modifier = Modifier
                .size(58.dp)
                .offset { IntOffset(0, faceOffset.roundToPx()) } // moves without recomposing
                .background(Gold, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(SentinelIcons.Camera, contentDescription = "Record a sighting", tint = Ink, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
fun BulletLine(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 7.dp).size(8.dp).background(Brown, CircleShape))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Ink)
    }
}

@Composable
fun InfoBox(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    ChunkyCard(modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Brown, modifier = Modifier.size(22.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, color = Ink)
        }
    }
}

@Composable
fun HSpace(width: Dp) = Spacer(Modifier.width(width))
