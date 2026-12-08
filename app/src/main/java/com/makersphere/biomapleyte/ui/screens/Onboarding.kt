package com.makersphere.biomapleyte.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.makersphere.biomapleyte.ui.components.Bantay
import com.makersphere.biomapleyte.ui.components.BackHeader
import com.makersphere.biomapleyte.ui.components.ChunkyButton
import com.makersphere.biomapleyte.ui.components.ChunkyStyle
import com.makersphere.biomapleyte.ui.components.SentinelIcons
import com.makersphere.biomapleyte.ui.components.WelcomeBrown
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Paper
import com.makersphere.biomapleyte.ui.theme.Tint

/** The public product name. "Sentinel" is only the internal code name. */
const val APP_DISPLAY_NAME = "BioMap Leyte"

@Composable
fun WelcomeScreen(onGetStarted: () -> Unit, onHaveAccount: () -> Unit) {
    // Scrolls when the page is taller than the screen (a phone turned sideways, large text);
    // otherwise it fills the screen and the mascot takes the spare room. Without the scroll,
    // "Get started" was squeezed to nothing in landscape and the app couldn't be entered.
    BoxWithConstraints(Modifier.fillMaxSize().background(WelcomeBrown)) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 24.dp),
        ) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Bantay(200.dp)
            }
            Text("MAKERSPHERE", style = MaterialTheme.typography.labelLarge, color = Color(0xFFE2D6C6))
            Spacer(Modifier.height(8.dp))
            Text(APP_DISPLAY_NAME, style = MaterialTheme.typography.headlineLarge.copy(fontSize = MaterialTheme.typography.headlineLarge.fontSize * 1.3f), color = Paper)
            Spacer(Modifier.height(10.dp))
            Text(
                "Spot wildlife, snap a photo, and add your field notes. Reviewers check each sighting before it joins the public map that helps protect Philippine species.",
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFE2D6C6),
            )
            Spacer(Modifier.height(20.dp))
            Feature(SentinelIcons.Camera, "Record sightings, even offline")
            Feature(SentinelIcons.Sparkle, "AI-assisted species suggestion, confirmed by Reviewers")
            Feature(SentinelIcons.Shield, "Locations of rare animals stay protected")
            Spacer(Modifier.height(22.dp))
            ChunkyButton("Get started", onClick = onGetStarted, modifier = Modifier.fillMaxWidth())
            Text(
                "I already have an account",
                style = MaterialTheme.typography.labelLarge,
                color = Paper,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onHaveAccount)
                    .padding(vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun Feature(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier.padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).background(Brown, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Paper, modifier = Modifier.size(18.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Paper)
    }
}

/** Words the sign-in screen shows. Plain values, so tests can check them. */
const val GOOGLE_SIGN_IN_LABEL = "Sign in with Google"
const val SIGN_IN_UNAVAILABLE_TITLE = "Sign-in is not available yet"
const val SIGN_IN_UNAVAILABLE_TEXT =
    "BioMap Leyte's server cannot sign you in yet, so this button does nothing for now. " +
        "You can still capture Drafts; they stay on this phone until sign-in and syncing arrive."

/**
 * Sign-in. Public accounts will be Google-only (business-logic v1.1), so there is no
 * email/password form and no guest option. The API has no sign-in routes yet, so the
 * button is disabled: the app must never act as if someone signed in when nobody did.
 */
@Composable
fun LoginScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Paper)) {
        BackHeader(title = null, onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("Sign in", style = MaterialTheme.typography.headlineLarge)
            Row(
                Modifier.fillMaxWidth().background(Tint, RoundedCornerShape(14.dp)).padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(SentinelIcons.Shield, contentDescription = null, tint = Brown, modifier = Modifier.size(22.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(SIGN_IN_UNAVAILABLE_TITLE, style = MaterialTheme.typography.titleSmall, color = Ink)
                    Text(SIGN_IN_UNAVAILABLE_TEXT, style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
            }
            ChunkyButton(
                GOOGLE_SIGN_IN_LABEL,
                onClick = {},
                style = ChunkyStyle.Outline,
                enabled = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
