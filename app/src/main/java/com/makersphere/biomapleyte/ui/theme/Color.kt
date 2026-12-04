package com.makersphere.biomapleyte.ui.theme

import androidx.compose.ui.graphics.Color

// Sentinel palette, based on the Philippine Eagle.
// 60-30-10 rule: neutrals (60) - brown (30) - gold, main actions only (10).

// 60% - neutrals
val Paper = Color(0xFFF7F4EE)       // screen background
val CardWhite = Color(0xFFFFFFFF)   // cards, sheets, bottom bar
val Line = Color(0xFFE8E1D6)        // outlines and chunky card edges
val LineStrong = Color(0xFFCFC4B4)  // input borders
val Tint = Color(0xFFEDE6DA)        // neutral tags and info boxes
val Ink = Color(0xFF1E1712)         // main text
val Muted = Color(0xFF5E5248)       // secondary text

// 30% - eagle brown (structure)
val Brown = Color(0xFF4A3123)
val BrownDark = Color(0xFF2A1C14)   // chunky edge under brown buttons
val BrownSoft = Color(0xFF6E4E33)   // avatars, mascot body

// 10% - golden crest (ONLY the main action on a screen)
val Gold = Color(0xFFD69A35)
val GoldDark = Color(0xFFA8721C)    // chunky edge under gold buttons

// Semantic colors (used sparingly)
val Slate = Color(0xFF3F6E95)       // "you are here" dot
val DangerBg = Color(0xFFFBE3DE)    // CR / EN conservation tags
val DangerText = Color(0xFF9B2C1C)
