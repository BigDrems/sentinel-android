package com.makersphere.biomapleyte.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.makersphere.biomapleyte.data.account.AccountError
import com.makersphere.biomapleyte.data.account.AccountProblem
import com.makersphere.biomapleyte.data.remote.AttributionPreference
import com.makersphere.biomapleyte.data.remote.PrivacyNotice
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Draws the Consent screen (A1-3) on the computer and checks what it shows and sends. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class ConsentContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val notice = PrivacyNotice("392269ae-8923-4a41-9e93-8ede1a7f8ef9", "1.0", "/privacy", "2026-10-31T16:00:00+00:00")
    private val opened = mutableListOf<String>()
    private var attribution: AttributionPreference? = null

    private fun show(state: ConsentUiState) = compose.setContent {
        ConsentContent(
            state = state,
            onBack = {},
            onRetryLoad = {},
            onDisplayNameChange = {},
            onAttributionChange = { attribution = it },
            onAcceptNoticeChange = {},
            onAcceptLicenseChange = {},
            onSubmit = {},
            onReadNotice = { opened += "in-app notice" },
            onOpenLink = { opened += it },
            linkProblem = false,
            onDone = {},
            onSignInAgain = {},
        )
    }

    private fun editing(form: ConsentForm = ConsentForm("Maria Clara"), firstConsent: Boolean = true) = ConsentUiState.Editing(
        notice = notice,
        firstConsent = firstConsent,
        previousVersion = if (firstConsent) null else "0.9",
        form = form,
    )

    @Test
    fun showsTheNoticeVersion_dateInManila_noticeOpensInTheApp_licenseInTheBrowser() {
        show(editing())

        compose.onNode(hasText("Version 1.0 · effective 1 November 2026")).assertIsDisplayed()
        compose.onNodeWithText(CONSENT_READ_NOTICE).performClick()
        compose.onNodeWithText(CONSENT_READ_LICENSE).performScrollTo().performClick()
        assertEquals(listOf("in-app notice", "https://creativecommons.org/licenses/by-nc/4.0/"), opened)
    }

    @Test
    fun firstConsent_nothingIsTickedOrChosen_andAgreeIsDisabled() {
        show(editing())

        compose.onNode(hasText(CONSENT_ACCEPT_NOTICE, substring = true)).assertIsOff()
        compose.onNode(hasText(CONSENT_ACCEPT_LICENSE, substring = true)).assertIsOff()
        compose.onNodeWithText(CONSENT_ATTRIBUTION_NAME).performScrollTo().assertIsNotSelected()
        compose.onNodeWithText(CONSENT_ATTRIBUTION_ANONYMOUS).performScrollTo().assertIsNotSelected()
        compose.onNodeWithText(CONSENT_SUBMIT, ignoreCase = true).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Maria Clara").assertIsDisplayed()
    }

    @Test
    fun choosingAnonymous_reportsIt() {
        show(editing())
        compose.onNodeWithText(CONSENT_ATTRIBUTION_ANONYMOUS).performScrollTo().performClick()
        assertEquals(AttributionPreference.Anonymous, attribution)
    }

    @Test
    fun tooLongName_saysSo_withTheCount() {
        show(editing(ConsentForm("a".repeat(41))))
        compose.onNodeWithText("Use at most 40 characters.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("41/40").assertIsDisplayed()
    }

    @Test
    fun renewal_explainsTheNoticeChanged() {
        show(editing(firstConsent = false))
        compose.onNode(hasText("you last accepted it (version 0.9)", substring = true)).assertIsDisplayed()
    }

    @Test
    fun noticeChangedWhileOpen_isAnnounced() {
        show(editing().copy(noticeChanged = true))
        compose.onNodeWithText(CONSENT_NOTICE_CHANGED).assertIsDisplayed()
    }

    @Test
    fun noNoticeInEffect_hasItsOwnWords_andTryAgain() {
        show(ConsentUiState.LoadFailed(AccountError(AccountProblem.NoPrivacyNotice)))
        compose.onNodeWithText("Consent can't be recorded right now").assertIsDisplayed()
        compose.onNodeWithText("Try again", ignoreCase = true).assertIsDisplayed()
    }

    @Test
    fun done_saysReady() {
        show(ConsentUiState.Done())
        compose.onNodeWithText(CONSENT_DONE_TITLE).assertIsDisplayed()
    }

    @Test
    fun noticeDate_isShownInPhilippineTime() {
        assertEquals("1 November 2026", noticeDate("2026-10-31T16:00:00+00:00"))
        assertEquals("1 November 2026", noticeDate("2026-11-01T00:00:00+08:00"))
        assertEquals(null, noticeDate("not a date"))
    }

    @Test
    fun anOutdatedInAppNotice_saysSo_andAgreeStaysDisabled() {
        val newer = notice.copy(version = "1.1")
        show(editing(ConsentForm("Maria", AttributionPreference.Anonymous, acceptNotice = true, acceptLicense = true)).copy(notice = newer))

        compose.onNodeWithText(consentNoticeOutdatedText("1.1")).assertIsDisplayed()
        compose.onNodeWithText(CONSENT_SUBMIT, ignoreCase = true).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun theSameCompleteForm_withTheCurrentNotice_canAgree() {
        show(editing(ConsentForm("Maria", AttributionPreference.Anonymous, acceptNotice = true, acceptLicense = true)))
        compose.onNodeWithText(CONSENT_SUBMIT, ignoreCase = true).performScrollTo().assertIsEnabled()
    }
}
