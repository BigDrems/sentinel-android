package com.makersphere.biomapleyte.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.makersphere.biomapleyte.data.legal.NoticeBlock
import com.makersphere.biomapleyte.data.legal.NoticeRow
import com.makersphere.biomapleyte.data.legal.PrivacyNoticeV1
import com.makersphere.biomapleyte.ui.components.BackHeader
import com.makersphere.biomapleyte.ui.components.ChunkyCard
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.Paper
import com.makersphere.biomapleyte.ui.theme.Tint

/**
 * The Privacy Notice, version [PrivacyNoticeV1.VERSION], shown inside the app because the web app
 * is not deployed yet. The words come from sentinel-web, copied unchanged (see PrivacyNoticeV1);
 * this screen only lays them out. Web tables are shown as one card per row, for a phone screen.
 */
@Composable
fun PrivacyNoticeScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Paper)) {
        BackHeader(PrivacyNoticeV1.TITLE, onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(PrivacyNoticeV1.TITLE, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                Text(PrivacyNoticeV1.EFFECTIVE, style = MaterialTheme.typography.bodySmall, color = Muted)
                Text(PrivacyNoticeV1.VERSION_LINE, style = MaterialTheme.typography.bodySmall, color = Muted)
                Text(PrivacyNoticeV1.OPERATOR, style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            PrivacyNoticeV1.blocks.forEach { block -> NoticeBlockView(block) }
        }
    }
}

@Composable
private fun NoticeBlockView(block: NoticeBlock) {
    when (block) {
        is NoticeBlock.Callout -> Column(
            Modifier.fillMaxWidth().background(Tint, RoundedCornerShape(12.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(block.title, style = MaterialTheme.typography.titleSmall, color = Ink)
            Text(noticeText(block.text), style = MaterialTheme.typography.bodyMedium, color = Ink)
        }
        is NoticeBlock.Heading -> Text(
            block.text,
            style = MaterialTheme.typography.titleMedium,
            color = Ink,
            modifier = Modifier.padding(top = 8.dp).semantics { heading() },
        )
        is NoticeBlock.Paragraph -> Text(noticeText(block.text), style = MaterialTheme.typography.bodyMedium, color = Ink)
        is NoticeBlock.Bullets -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            block.items.forEach { item ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("•", style = MaterialTheme.typography.bodyMedium, color = Brown)
                    Text(noticeText(item), style = MaterialTheme.typography.bodyMedium, color = Ink)
                }
            }
        }
        is NoticeBlock.Table -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            block.rows.forEach { row -> NoticeRowCard(block.titleLabel, row) }
        }
    }
}

@Composable
private fun NoticeRowCard(titleLabel: String, row: NoticeRow) {
    ChunkyCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(titleLabel, style = MaterialTheme.typography.labelSmall, color = Muted)
            Text(
                row.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = if (row.titleIsCode) FontFamily.Monospace else null,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = Ink,
            )
            Text("Status: ${row.status}", style = MaterialTheme.typography.labelMedium, color = Brown)
            row.columns.forEach { (label, values) ->
                Text(label, style = MaterialTheme.typography.labelSmall, color = Muted)
                values.forEach { Text(noticeText(it), style = MaterialTheme.typography.bodyMedium, color = Ink) }
            }
        }
    }
}

/**
 * Turns the notice markup into styled text: **bold** and `code` (monospace), nothing else.
 * Every other character is shown exactly as written.
 */
fun noticeText(markup: String): AnnotatedString = buildAnnotatedString {
    var bold = false
    var code = false
    // Split at every marker; each piece between markers is one run with the current style.
    Regex("""\*\*|`""").split(markup).zip(listOf("") + Regex("""\*\*|`""").findAll(markup).map { it.value }.toList())
        .forEach { (run, markerBefore) ->
            when (markerBefore) {
                "**" -> bold = !bold
                "`" -> code = !code
            }
            if (run.isNotEmpty()) {
                withStyle(SpanStyle(fontWeight = if (bold) FontWeight.Bold else null, fontFamily = if (code) FontFamily.Monospace else null)) {
                    append(run)
                }
            }
        }
}

/** The notice markup as plain text (what a screen reader reads, and what tests compare). */
fun noticePlainText(markup: String): String = markup.replace("**", "").replace("`", "")
