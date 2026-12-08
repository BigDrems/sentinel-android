package com.makersphere.biomapleyte.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.BrownDark
import com.makersphere.biomapleyte.ui.theme.CardWhite
import com.makersphere.biomapleyte.ui.theme.Gold
import com.makersphere.biomapleyte.ui.theme.GoldDark
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.Line
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Tint
import com.makersphere.biomapleyte.ui.theme.SentinelTheme

enum class ChunkyStyle { Primary, Secondary, Outline }

/**
 * Duolingo-style 3D button. A darker "edge" sits under the button face;
 * when you press, the face slides down to cover the edge.
 *
 * Primary   = gold, the ONE main action on a screen
 * Secondary = brown
 * Outline   = white with a light outline (Save draft, Suggest other ID...)
 */
@Composable
fun ChunkyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ChunkyStyle = ChunkyStyle.Primary,
    height: Dp = 52.dp,
    enabled: Boolean = true,
) {
    val face: Color
    val edge: Color
    val textColor: Color
    when {
        // Disabled: grey whatever the style. Screen readers also hear "disabled".
        !enabled -> { face = Tint; edge = Line; textColor = Muted }
        style == ChunkyStyle.Primary -> { face = Gold; edge = GoldDark; textColor = Ink }
        style == ChunkyStyle.Secondary -> { face = Brown; edge = BrownDark; textColor = Color.White }
        else -> { face = CardWhite; edge = Line; textColor = Ink }
    }

    val depth = 4.dp
    val shape = RoundedCornerShape(16.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val faceOffset by animateDpAsState(if (pressed) depth else 0.dp, label = "press")

    Box(
        modifier = modifier
            .height(height + depth)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        // The edge: same size as the face, pushed down by `depth`
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .offset(y = depth)
                .background(edge, shape),
        )
        // The face
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                // Lambda form: the press animation then moves the face without recomposing.
                .offset { IntOffset(0, faceOffset.roundToPx()) }
                .background(face, shape)
                .then(if (style == ChunkyStyle.Outline) Modifier.border(BorderStroke(2.dp, Line), shape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = textColor,
            )
        }
    }
}

/** White card with a thick outline and a hard bottom edge. */
@Composable
fun ChunkyCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .padding(bottom = 3.dp) // room for the edge
            .drawBehind {
                // the 3dp edge: a copy of the card shape, nudged down
                drawRoundRect(
                    color = Line,
                    topLeft = Offset(0f, 3.dp.toPx()),
                    size = size,
                    cornerRadius = CornerRadius(16.dp.toPx()),
                )
            }
            .background(CardWhite, shape)
            .border(2.dp, Line, shape)
            .padding(12.dp),
    ) { content() }
}

// Open this file in Android Studio and click "Split" (top right) to see these.
@Preview(showBackground = true, backgroundColor = 0xFFF7F4EE)
@Composable
private fun ChunkyPreview() {
    SentinelTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ChunkyButton("Submit sighting", onClick = {}, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ChunkyButton("Save draft", onClick = {}, style = ChunkyStyle.Outline, modifier = Modifier.weight(1f))
                ChunkyButton("Retake", onClick = {}, style = ChunkyStyle.Secondary, modifier = Modifier.weight(1f))
            }
            ChunkyCard(Modifier.fillMaxWidth()) {
                Text("Visayan Warty Pig", style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}
