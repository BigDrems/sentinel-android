package com.makersphere.biomapleyte.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.Muted
import kotlinx.coroutines.delay

/**
 * How long a load may take before a spinner appears. The local database usually answers
 * well within this, and a spinner that flashes for a split second looks like a glitch.
 */
const val LOADING_INDICATOR_DELAY_MS = 300L

/**
 * A spinner that appears only if loading takes longer than [LOADING_INDICATOR_DELAY_MS].
 * [description] is what screen readers say, for example "Loading your drafts".
 */
@Composable
fun DelayedLoadingIndicator(description: String, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LOADING_INDICATOR_DELAY_MS)
        visible = true
    }
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.TopCenter) {
        if (visible) {
            CircularProgressIndicator(
                color = Brown,
                modifier = Modifier.size(40.dp).semantics { contentDescription = description },
            )
        }
    }
}

/**
 * Something couldn't be loaded from this phone. Says so in words (announced by screen
 * readers), and offers "Try again" plus an optional second way out.
 */
@Composable
fun LoadProblem(
    title: String,
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Bantay(120.dp, bobbing = false)
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        Text(message, style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center)
        ChunkyButton("Try again", onClick = onRetry, modifier = Modifier.fillMaxWidth())
        if (secondaryLabel != null) {
            ChunkyButton(secondaryLabel, onClick = onSecondary, style = ChunkyStyle.Outline, modifier = Modifier.fillMaxWidth())
        }
    }
}
