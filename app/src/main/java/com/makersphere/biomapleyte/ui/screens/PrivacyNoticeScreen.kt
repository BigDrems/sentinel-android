package com.makersphere.biomapleyte.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.makersphere.biomapleyte.ui.components.BackHeader
import com.makersphere.biomapleyte.ui.components.ChunkyCard
import com.makersphere.biomapleyte.ui.components.SentinelIcons
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Paper

/**
 * Placeholder Privacy notice. The real text is versioned on the server (public.privacy_notice)
 * and will be loaded from there; until then this screen only says what it will cover.
 */
@Composable
fun PrivacyNoticeScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Paper)) {
        BackHeader("Privacy notice", onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ChunkyCard(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                    Icon(SentinelIcons.Shield, contentDescription = null, tint = Brown, modifier = Modifier.size(22.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Placeholder text", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "This is not the official notice. The final text will be the server's current " +
                                "Privacy Notice, shown here once the app connects to BioMap Leyte. You will be " +
                                "asked to read and accept it before you can contribute.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Ink,
                        )
                    }
                }
            }

            Text(
                "What the notice will cover",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Topic("What is collected", "Your sign-in account, display name, and the observations you send: photos, notes, date, and location.")
            Topic("Location protection", "For sensitive species, the public map shows only an area of about 5 km. Exact locations are never public.")
            Topic("How long data is kept", "How long each kind of data is kept, and when it is deleted.")
            Topic("Your rights", "How to ask for access to, correction of, or erasure of your personal data under the Data Privacy Act of 2012 (RA 10173).")
            Topic("Contact", "Who to contact about your data.")
        }
    }
}

@Composable
private fun Topic(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = Ink)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = Muted)
    }
}
