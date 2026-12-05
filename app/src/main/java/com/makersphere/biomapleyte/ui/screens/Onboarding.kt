package com.makersphere.biomapleyte.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.makersphere.biomapleyte.ui.components.Bantay
import com.makersphere.biomapleyte.ui.components.BackHeader
import com.makersphere.biomapleyte.ui.components.ChunkyButton
import com.makersphere.biomapleyte.ui.components.ChunkyStyle
import com.makersphere.biomapleyte.ui.components.SentinelIcons
import com.makersphere.biomapleyte.ui.components.WelcomeBrown
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.CardWhite
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.Line
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Paper
import com.makersphere.biomapleyte.ui.theme.Tint

@Composable
fun WelcomeScreen(onGetStarted: () -> Unit, onHaveAccount: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WelcomeBrown)
            .padding(horizontal = 28.dp, vertical = 24.dp),
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Bantay(200.dp)
        }
        Text("MAKERSPHERE", style = MaterialTheme.typography.labelLarge, color = Color(0xFFE2D6C6))
        Spacer(Modifier.height(8.dp))
        Text("Sentinel", style = MaterialTheme.typography.headlineLarge.copy(fontSize = MaterialTheme.typography.headlineLarge.fontSize * 1.3f), color = Paper)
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

@Composable
fun LoginScreen(onBack: () -> Unit, onLoggedIn: () -> Unit) {
    // "remember { mutableStateOf(...) }" = a value the screen remembers and redraws when it changes
    var signUp by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(Paper)) {
        BackHeader(title = null, onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(if (signUp) "Join Sentinel" else "Welcome back", style = MaterialTheme.typography.headlineLarge)
            Text("Log in to sync your sightings and help verify others.", style = MaterialTheme.typography.bodyLarge, color = Muted)

            // Log in / Sign up switch
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Tint, RoundedCornerShape(14.dp))
                    .padding(4.dp),
            ) {
                listOf(false, true).forEach { option ->
                    val selected = signUp == option
                    Text(
                        text = if (option) "Sign up" else "Log in",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) Ink else Muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .background(if (selected) CardWhite else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable { signUp = option }
                            .padding(vertical = 10.dp),
                    )
                }
            }

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email") },
                placeholder = { Text("you@vsu.edu.ph") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            if (!signUp) {
                Text(
                    "Forgot password?",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Brown,
                    modifier = Modifier.align(Alignment.End),
                )
            }
            ChunkyButton(if (signUp) "Create account" else "Log in", onClick = onLoggedIn, modifier = Modifier.fillMaxWidth())

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HorizontalDivider(Modifier.weight(1f), color = Line)
                Text("or", style = MaterialTheme.typography.bodySmall, color = Muted)
                HorizontalDivider(Modifier.weight(1f), color = Line)
            }
            ChunkyButton("Continue with Google", onClick = onLoggedIn, style = ChunkyStyle.Outline, modifier = Modifier.fillMaxWidth())
            Text(
                "Explore as guest",
                style = MaterialTheme.typography.labelLarge,
                color = Brown,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onLoggedIn)
                    .padding(vertical = 14.dp),
            )
        }
    }
}
