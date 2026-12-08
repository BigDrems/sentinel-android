package com.makersphere.biomapleyte.ui.screens

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Draws the Welcome and Sign-in screens on the computer (Robolectric) and checks what they show. */
@RunWith(RobolectricTestRunner::class)
// A tall phone-sized screen, so the whole page fits without scrolling.
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class OnboardingScreensTest {

    @get:Rule
    val compose = createComposeRule()

    // ---- Welcome ----

    @Test
    fun welcome_showsPublicNameNotCodeName() {
        compose.setContent { WelcomeScreen(onGetStarted = {}, onHaveAccount = {}) }

        compose.onNodeWithText("BioMap Leyte").assertIsDisplayed()
        compose.onNodeWithText("Sentinel").assertDoesNotExist()
    }

    @Test
    fun welcome_buttonsCallTheirOwnCallbacks() {
        var started = 0
        var haveAccount = 0
        compose.setContent { WelcomeScreen(onGetStarted = { started++ }, onHaveAccount = { haveAccount++ }) }

        compose.onNodeWithText("Get started", ignoreCase = true).performClick()
        compose.onNodeWithText("I already have an account").performClick()

        assertEquals(1, started)
        assertEquals(1, haveAccount)
    }

    // ---- Sign in ----

    @Test
    fun login_hasOnlyADisabledGoogleButton() {
        compose.setContent { LoginScreen(onBack = {}) }

        // ChunkyButton draws its label in capitals.
        compose.onNodeWithText(GOOGLE_SIGN_IN_LABEL, ignoreCase = true).assertIsDisplayed().assertIsNotEnabled()
    }

    @Test
    fun login_saysSignInIsNotAvailableYet() {
        compose.setContent { LoginScreen(onBack = {}) }

        compose.onNodeWithText(SIGN_IN_UNAVAILABLE_TITLE).assertIsDisplayed()
        compose.onNodeWithText(SIGN_IN_UNAVAILABLE_TEXT).assertIsDisplayed()
    }

    @Test
    fun login_hasNoEmailPasswordSignUpOrGuestOptions() {
        compose.setContent { LoginScreen(onBack = {}) }

        listOf(
            "Email", "Password", "Sign up", "Log in", "Create account",
            "Forgot password?", "Continue with Google", "Explore as guest",
        ).forEach { compose.onNodeWithText(it, ignoreCase = true).assertDoesNotExist() }
    }

    @Test
    fun login_backStillWorks() {
        var back = 0
        compose.setContent { LoginScreen(onBack = { back++ }) }

        compose.onNode(hasContentDescription("Back")).assertHasClickAction().performClick()

        assertEquals(1, back)
    }
}
