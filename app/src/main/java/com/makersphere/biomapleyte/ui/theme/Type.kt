package com.makersphere.biomapleyte.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.makersphere.biomapleyte.R

// The four fonts live in app/src/main/res/font/ so they work offline.
// Inter, Montserrat and Libre Baskerville are "variable" fonts: one file holds
// every weight, and FontVariation picks the weight we want (needs minSdk 26).

@OptIn(ExperimentalTextApi::class)
private fun variable(resId: Int, weight: FontWeight, style: FontStyle = FontStyle.Normal) =
    Font(
        resId = resId,
        weight = weight,
        style = style,
        variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
    )

// Information text: descriptions, labels, meta lines
val InterFamily = FontFamily(
    variable(R.font.inter, FontWeight.Normal),
    variable(R.font.inter, FontWeight.Medium),
    variable(R.font.inter, FontWeight.SemiBold),
    variable(R.font.inter, FontWeight.Bold),
)

// Button text: small, uppercase, spaced out
val MontserratFamily = FontFamily(
    variable(R.font.montserrat, FontWeight.SemiBold),
    variable(R.font.montserrat, FontWeight.Bold),
)

// Names: species, people, places (+ italic scientific names)
val BaskervilleFamily = FontFamily(
    variable(R.font.libre_baskerville, FontWeight.Normal),
    variable(R.font.libre_baskerville, FontWeight.Bold),
    variable(R.font.libre_baskerville_italic, FontWeight.Normal, FontStyle.Italic),
)

// Decorative screen titles ("Community", "Species guide"...). One weight only.
val FreckleFamily = FontFamily(Font(R.font.freckle_face, FontWeight.Normal))

val SentinelTypography = Typography(
    // Screen titles
    headlineLarge = TextStyle(fontFamily = FreckleFamily, fontSize = 32.sp, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontFamily = FreckleFamily, fontSize = 26.sp, lineHeight = 32.sp),

    // Names
    titleLarge = TextStyle(fontFamily = BaskervilleFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp),
    titleMedium = TextStyle(fontFamily = BaskervilleFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = BaskervilleFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp),

    // Information
    bodyLarge = TextStyle(fontFamily = InterFamily, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = InterFamily, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = InterFamily, fontSize = 12.sp, lineHeight = 16.sp),

    // Buttons (we uppercase the text in ChunkyButton)
    labelLarge = TextStyle(fontFamily = MontserratFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.1.em),
    // Tags and the bottom bar labels
    labelMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.04.em),
    labelSmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp),
)

// Scientific names, e.g. "Sus cebifrons". Use: Text(name, style = ScientificName)
val ScientificName = TextStyle(
    fontFamily = BaskervilleFamily,
    fontStyle = FontStyle.Italic,
    fontSize = 13.sp,
    color = Muted,
)
