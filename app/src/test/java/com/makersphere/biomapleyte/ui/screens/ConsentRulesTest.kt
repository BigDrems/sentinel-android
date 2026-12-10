package com.makersphere.biomapleyte.ui.screens

import com.makersphere.biomapleyte.config.AppConfig
import com.makersphere.biomapleyte.data.remote.AttributionPreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The display-name rules match sentinel-api `parse_display_name`, and the submit rule. */
class ConsentRulesTest {

    @Test
    fun emptyOrOnlySpaces_isEmpty() {
        assertEquals(DisplayNameProblem.Empty, ConsentRules.nameProblem(""))
        assertEquals(DisplayNameProblem.Empty, ConsentRules.nameProblem("   "))
    }

    @Test
    fun fortyCharactersFit_fortyOneDoNot() {
        assertNull(ConsentRules.nameProblem("a".repeat(40)))
        assertEquals(DisplayNameProblem.TooLong, ConsentRules.nameProblem("a".repeat(41)))
    }

    @Test
    fun surroundingSpaces_areNotCounted() {
        assertEquals("Ana", ConsentRules.normalize("  Ana "))
        assertNull(ConsentRules.nameProblem("  " + "a".repeat(40) + "  "))
    }

    @Test
    fun emoji_countAsOneCharacterEach_likeTheServer() {
        val forty = "🦅".repeat(40) // 40 eagles: 80 UTF-16 units, 40 code points
        assertEquals(80, forty.length)
        assertEquals(40, ConsentRules.length(forty))
        assertNull(ConsentRules.nameProblem(forty))
        assertEquals(DisplayNameProblem.TooLong, ConsentRules.nameProblem(forty + "🦅"))
    }

    @Test
    fun controlAndSeparatorCharacters_areRefused() {
        assertEquals(DisplayNameProblem.ControlCharacters, ConsentRules.nameProblem("An\u0007a"))
        assertEquals(DisplayNameProblem.ControlCharacters, ConsentRules.nameProblem("An\na"))
        assertEquals(DisplayNameProblem.ControlCharacters, ConsentRules.nameProblem("An a"))
        assertEquals(DisplayNameProblem.ControlCharacters, ConsentRules.nameProblem("An a"))
        assertNull(ConsentRules.nameProblem("María Clara dela Cruz-Ñ"))
    }

    @Test
    fun submit_needsAValidName_aChosenAttribution_andBothBoxes() {
        val complete = ConsentForm("Maria", AttributionPreference.Anonymous, acceptNotice = true, acceptLicense = true)
        assertTrue(ConsentRules.canSubmit(complete))
        assertFalse(ConsentRules.canSubmit(complete.copy(attribution = null)))
        assertFalse(ConsentRules.canSubmit(complete.copy(acceptNotice = false)))
        assertFalse(ConsentRules.canSubmit(complete.copy(acceptLicense = false)))
        assertFalse(ConsentRules.canSubmit(complete.copy(displayName = " ")))
    }

    @Test
    fun signIn_isSwitchedOffWhenAnySettingIsBlank() {
        assertTrue(AppConfig.isSignInAvailable("a", "b"))
        assertFalse(AppConfig.isSignInAvailable("a", ""))
        assertFalse(AppConfig.isSignInAvailable("a", " "))
    }
}
