package com.makersphere.biomapleyte.data.legal

import com.makersphere.biomapleyte.ui.screens.noticePlainText
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The in-app Privacy Notice must be the web notice, word for word (A1 hand-check fix 2).
 * When sentinel-web sits next to this repository (as in the team workspace), every sentence the
 * app shows is looked up in privacy.vue / compliance.ts. Without sentinel-web the drift checks
 * are skipped, not failed, and the structural checks still run.
 */
class PrivacyNoticeTextTest {

    private val webRoot: File? = listOf("../../sentinel-web", "../sentinel-web", "sentinel-web")
        .map(::File).firstOrNull { File(it, "app/pages/privacy.vue").isFile }

    private fun allText(): List<String> {
        val texts = mutableListOf(PrivacyNoticeV1.TITLE)
        PrivacyNoticeV1.blocks.forEach { block ->
            when (block) {
                is NoticeBlock.Callout -> texts += listOf(block.title, block.text)
                is NoticeBlock.Heading -> texts += block.text
                is NoticeBlock.Paragraph -> texts += block.text
                is NoticeBlock.Bullets -> texts += block.items
                is NoticeBlock.Table -> Unit // checked against compliance.ts below
            }
        }
        return texts.map(::noticePlainText)
    }

    private fun tableValues(): List<String> = PrivacyNoticeV1.blocks.filterIsInstance<NoticeBlock.Table>().flatMap { it.rows }.flatMap { row ->
        listOf(row.title) + row.columns.flatMap { (_, values) -> values.map(::noticePlainText).map { it.removePrefix("Retention: ") } }
    }

    @Test
    fun versionIs10_andTheHeaderSaysSo() {
        assertEquals("1.0", PrivacyNoticeV1.VERSION)
        assertEquals("Version ${PrivacyNoticeV1.VERSION}", PrivacyNoticeV1.VERSION_LINE)
    }

    @Test
    fun theLeftOutDeveloperNotes_areNotShown() {
        val shown = (allText() + tableValues()).joinToString("\n")
        // Section 2's introduction and the Supabase row's note stay out (A1 record §7.2).
        listOf("derived directly from", "sentinel-web", "sentinel-api", "activate as sentinel-api endpoints launch").forEach {
            assertTrue("must not show \"$it\"", !shown.contains(it))
        }
    }

    @Test
    fun everySentence_isInTheWebPrivacyPage() {
        assumeTrue("sentinel-web not next to this repository", webRoot != null)
        val meta = complianceMeta()
        val page = normalizeVue(File(webRoot, "app/pages/privacy.vue").readText(), meta)
        allText().drop(1).forEach { text -> // drop the title: it comes from the layout
            assertTrue("not on the web page word for word: $text", page.contains(collapse(text)))
        }
    }

    @Test
    fun everyTableValue_isInComplianceTs() {
        assumeTrue("sentinel-web not next to this repository", webRoot != null)
        val literals = stringLiterals(File(webRoot, "app/data/compliance.ts").readText())
        tableValues().filterNot { it in setOf("Active now", "On launch") }.forEach { value ->
            assertTrue("not in compliance.ts word for word: $value", value in literals)
        }
    }

    @Test
    fun headerAndVersion_matchComplianceMeta() {
        assumeTrue("sentinel-web not next to this repository", webRoot != null)
        val meta = complianceMeta()
        assertEquals(meta["policyVersion"], PrivacyNoticeV1.VERSION)
        assertEquals("Effective ${meta["policyEffectiveDate"]}", PrivacyNoticeV1.EFFECTIVE)
        assertEquals("Operated by ${meta["operatorName"]}", PrivacyNoticeV1.OPERATOR)
    }

    // ---- Reading sentinel-web without running it ----

    private fun complianceMeta(): Map<String, String> {
        val ts = File(webRoot, "app/data/compliance.ts").readText()
        val block = ts.substringAfter("export const COMPLIANCE_META").substringBefore("\n}")
        return Regex("""(\w+):\s*'([^']*)'""").findAll(block).associate { it.groupValues[1] to it.groupValues[2] }
    }

    private fun stringLiterals(ts: String): Set<String> =
        Regex("""'((?:[^'\\]|\\.)*)'""").findAll(ts).map { it.groupValues[1].replace("\\'", "'") }.toSet()

    private fun normalizeVue(vue: String, meta: Map<String, String>): String {
        var template = vue.substringAfter("<template>").substringBeforeLast("</template>")
        template = Regex("""\{\{\s*COMPLIANCE_META\.(\w+)\s*}}""").replace(template) { meta[it.groupValues[1]] ?: it.value }
        template = template.replace(Regex("<[^>]+>"), " ")
        template = template
            .replace("&amp;", "&").replace("&deg;", "°").replace("&rsquo;", "’")
            .replace("&ldquo;", "“").replace("&rdquo;", "”").replace("&lt;", "<").replace("&gt;", ">")
        // Tags removed above leave a space before punctuation that followed them ("</a>.").
        return collapse(template).replace(Regex(""" ([.,;:)])"""), "$1").replace("( ", "(")
    }

    private fun collapse(text: String) = text.replace(Regex("""\s+"""), " ").trim()

    @Test
    fun theCalloutExplainsTheStatusLabels() {
        val callout = PrivacyNoticeV1.blocks.filterIsInstance<NoticeBlock.Callout>().single()
        assertTrue(
            noticePlainText(callout.text).endsWith(
                "Items labeled Active now operate in the live web application today; items labeled On launch reflect our " +
                    "verified database schema (v1.0.0.sql) and business logic and will activate as observation submissions " +
                    "and backend endpoints go live.",
            ),
        )
    }
}
