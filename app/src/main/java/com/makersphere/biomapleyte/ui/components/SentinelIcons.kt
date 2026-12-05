package com.makersphere.biomapleyte.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// Line icons copied from the design (24x24, 2px stroke).
// Each string is SVG "path data": M = move, L/l = line, C/c = curve, A/a = arc, Z = close.
// Use: Icon(SentinelIcons.Map, contentDescription = "Map", tint = Brown)

private fun circle(cx: Float, cy: Float, r: Float): String =
    "M ${cx - r} $cy A $r $r 0 1 0 ${cx + r} $cy A $r $r 0 1 0 ${cx - r} $cy"

private fun lineIcon(name: String, vararg paths: String): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    )
    for (d in paths) {
        builder.addPath(
            pathData = addPathNodes(d),
            fill = null,
            stroke = SolidColor(Color.Black), // the Icon's tint recolors this
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
    return builder.build()
}

object SentinelIcons {
    val Map = lineIcon("map", "M9 4 L3 6 V20 L9 18 L15 20 L21 18 V4 L15 6 L9 4 Z", "M9 4 V18 M15 6 V20")
    val Feed = lineIcon("feed", "M7 4 H17 A3 3 0 0 1 20 7 V17 A3 3 0 0 1 17 20 H7 A3 3 0 0 1 4 17 V7 A3 3 0 0 1 7 4 Z", "M4 10 H20")
    val Camera = lineIcon("camera", "M4 8 H7 L9 5 H15 L17 8 H20 V19 H4 Z", circle(12f, 13f, 3.5f))
    val Guide = lineIcon("guide", "M4 5 C7 4 9 4 12 6 C15 4 17 4 20 5 V19 C17 18 15 18 12 20 C9 18 7 18 4 19 Z", "M12 6 V20")
    val Profile = lineIcon("profile", circle(12f, 8f, 4f), "M4 21 C5 17 8 15 12 15 C16 15 19 17 20 21")
    val Back = lineIcon("back", "M15 5 L8 12 L15 19")
    val Close = lineIcon("close", "M6 6 L18 18 M18 6 L6 18")
    val Search = lineIcon("search", circle(11f, 11f, 7f), "M20 20 L16.5 16.5")
    val Filter = lineIcon("filter", "M4 6 H20 M7 12 H17 M10 18 H14")
    val Locate = lineIcon("locate", circle(12f, 12f, 4f), "M12 2 V5 M12 19 V22 M2 12 H5 M19 12 H22")
    val Bell = lineIcon("bell", "M6 16 V11 A6 6 0 0 1 18 11 V16 L20 18 H4 Z", "M10 21 H14")
    val Trophy = lineIcon("trophy", "M7 4 H17 V9 A5 5 0 0 1 7 9 Z", "M7 6 H4 A3 3 0 0 0 7 10 M17 6 H20 A3 3 0 0 1 17 10 M12 14 V18 M8 21 H16")
    val Shield = lineIcon("shield", "M12 3 L20 6 V12 C20 17 16.5 20 12 21 C7.5 20 4 17 4 12 V6 Z")
    val Sparkle = lineIcon("sparkle", "M12 3 L14.5 9.5 L21 12 L14.5 14.5 L12 21 L9.5 14.5 L3 12 L9.5 9.5 Z")
    val Pin = lineIcon("pin", "M12 21 C12 21 5 14.5 5 10 A7 7 0 0 1 19 10 C19 14.5 12 21 12 21 Z", circle(12f, 10f, 2.5f))
    val Check = lineIcon("check", "M5 12 L10 17 L19 7")
    val Log = lineIcon("log", "M6 3 H16 L19 6 V21 H6 Z", "M9 10 H16 M9 14 H16 M9 18 H13")
    val Cloud = lineIcon("cloud", "M7 18 A5 5 0 0 1 6.5 8 A6 6 0 0 1 18 9 A4 4 0 0 1 17 18", "M12 12 V20 M9 17 L12 20 L15 17")
    val Flip = lineIcon("flip", "M4 12 A8 8 0 0 1 18 6.7 M20 12 A8 8 0 0 1 6 17.3", "M18 3 V7 H14 M6 21 V17 H10")
    val Bookmark = lineIcon("bookmark", "M6 3 H18 V21 L12 17 L6 21 Z")
    val WifiOff = lineIcon("wifi_off", "M2 8 A15 15 0 0 1 22 8 M5 12 A10 10 0 0 1 19 12 M8.5 15.5 A5 5 0 0 1 15.5 15.5", "M3 3 L21 21")
    val Comment = lineIcon("comment", "M4 5 H20 V16 H9 L4 20 Z")
    val Chevron = lineIcon("chevron", "M9 5 L16 12 L9 19")
    val Flash = lineIcon("flash", "M13 2 L5 14 H11 L10 22 L18 10 H12 Z")
    val FlashOff = lineIcon("flash_off", "M13 2 L5 14 H11 L10 22 L18 10 H12 Z", "M3 3 L21 21")
    val FlashAuto = lineIcon("flash_auto", "M10 2 L3 13 H8 L7 21 L14 10 H9 Z", "M15 22 L18.5 13 L22 22 M16.2 19 H20.8")
    val Download = lineIcon("download", "M12 3 V15 M7 10 L12 15 L17 10 M5 20 H19")
    val Lock = lineIcon("lock", "M7 11 H17 A2 2 0 0 1 19 13 V18 A2 2 0 0 1 17 20 H7 A2 2 0 0 1 5 18 V13 A2 2 0 0 1 7 11 Z", "M8 11 V8 A4 4 0 0 1 16 8 V11")
    val Moon = lineIcon("moon", "M20 14 A8 8 0 1 1 10 4 A6 6 0 0 0 20 14 Z")
    val Trash = lineIcon("trash", "M4 7 H20 M9 7 V4 H15 V7", "M6 7 L7 20 H17 L18 7", "M10 11 V16 M14 11 V16")
    val Mountain = lineIcon("mountain", "M3 20 L9 8 L13 15 L16 11 L21 20 Z")
}
