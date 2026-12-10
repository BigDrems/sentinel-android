package com.makersphere.biomapleyte.data.auth

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.NoCredentialException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Google popup outcomes and the nonce, without Google. */
class GoogleSignInTest {

    @Test
    fun eachCredentialException_hasItsOwnOutcome() {
        assertEquals(GoogleSignInOutcome.Cancelled, mapCredentialException(GetCredentialCancellationException()))
        assertEquals(GoogleSignInOutcome.NoAccount, mapCredentialException(NoCredentialException()))
        assertEquals(GoogleSignInOutcome.PlayServicesUnavailable, mapCredentialException(GetCredentialProviderConfigurationException()))
        assertEquals(GoogleSignInOutcome.Interrupted, mapCredentialException(GetCredentialInterruptedException()))
        assertEquals(GoogleSignInOutcome.Failed("GetCredentialUnknownException"), mapCredentialException(GetCredentialUnknownException("[28444] Developer console is not set up correctly.")))
    }

    @Test
    fun failed_keepsTheTypeNotTheMessage() {
        val outcome = mapCredentialException(GetCredentialUnknownException("details with someone@example.com"))
        assertFalse(outcome.toString().contains("example.com"))
    }

    @Test
    fun nonce_googleGetsTheSha256HexOfTheRawValue() {
        // SHA-256("abc"), a published test vector.
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Nonce.fromRaw("abc").hashed)
    }

    @Test
    fun nonce_isNewEachTime_andLongEnough() {
        val a = Nonce.create()
        val b = Nonce.create()
        assertNotEquals(a.raw, b.raw)
        assertTrue("32 random bytes", a.raw.length >= 43)
        assertEquals(64, a.hashed.length)
        assertFalse(a.toString().contains(a.raw))
    }

    @Test
    fun success_toStringHidesTheToken() {
        assertFalse(GoogleSignInOutcome.Success("eyJ.secret", "raw", "Maria").toString().contains("eyJ"))
    }
}
