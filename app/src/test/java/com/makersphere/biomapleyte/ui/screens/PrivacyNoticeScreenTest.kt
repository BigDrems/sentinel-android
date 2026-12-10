package com.makersphere.biomapleyte.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.makersphere.biomapleyte.data.legal.PrivacyNoticeV1
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The in-app Privacy Notice (A1 fix 2): real text with its version, no placeholder left. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class PrivacyNoticeScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun showsVersionEffectiveDateAndEverySection() {
        compose.setContent { PrivacyNoticeScreen(onBack = {}) }

        compose.onNodeWithText("Version 1.0").assertIsDisplayed()
        compose.onNodeWithText(PrivacyNoticeV1.EFFECTIVE).assertIsDisplayed()
        listOf(
            "1. Who We Are & Data Protection Contact",
            "2. What the Server Records",
            "3. Browser Storage Keys",
            "4. Privacy & Location Protection by Design",
            "5. Automated Retention & Purge Schedule",
            "6. Third-Party Processors",
            "7. Your Rights Under RA 10173",
        ).forEach { compose.onNodeWithText(it).performScrollTo().assertIsDisplayed() }
        // The Data Protection Contact, in sections 1 and 7.
        assertEquals(2, compose.onAllNodes(hasText("privacy@makersphere.ph", substring = true)).fetchSemanticsNodes().size)
        compose.onNode(hasText("Placeholder", substring = true)).assertDoesNotExist()
    }

    @Test
    fun backWorks() {
        var back = 0
        compose.setContent { PrivacyNoticeScreen(onBack = { back++ }) }
        compose.onNode(hasContentDescription("Back")).performClick()
        assertEquals(1, back)
    }

    @Test
    fun markup_isStyledButNotShown() {
        assertEquals("This applies to BioMap Leyte (x).", noticeText("This applies to **BioMap Leyte** (`x`).").text)
        assertEquals("a 24 hours b", noticePlainText("a **24 hours** b"))
    }
}
