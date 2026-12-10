package com.makersphere.biomapleyte.data.auth

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * A one-time value that ties a Google ID token to this sign-in attempt, so a token copied from
 * somewhere else can't be replayed. Google gets [hashed] (SHA-256, hex) and puts it in the token;
 * Supabase gets [raw], hashes it the same way and checks they match ("Skip nonce checks" is off).
 */
class Nonce private constructor(val raw: String, val hashed: String) {
    override fun toString() = "Nonce(hidden)"

    companion object {
        private val random = SecureRandom()

        fun create(): Nonce {
            val bytes = ByteArray(32).also(random::nextBytes)
            return fromRaw(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes))
        }

        fun fromRaw(raw: String): Nonce = Nonce(raw, sha256Hex(raw))

        fun sha256Hex(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}

/** What Google's account popup gave back. */
sealed interface GoogleSignInOutcome {
    /**
     * [givenName] is the Google given name, kept in memory only to pre-fill the display name on
     * the first Consent (Supabase doesn't store it; see the A1 record, drift note).
     */
    class Success(val idToken: String, val rawNonce: String, val givenName: String?) : GoogleSignInOutcome {
        override fun toString() = "GoogleSignInOutcome.Success(hidden)"
    }

    /** The user closed the popup. Not an error. */
    data object Cancelled : GoogleSignInOutcome

    /** No Google account to choose from. */
    data object NoAccount : GoogleSignInOutcome

    /** Google Play services missing, disabled or too old. */
    data object PlayServicesUnavailable : GoogleSignInOutcome

    /** Something interrupted the popup; trying again usually works. */
    data object Interrupted : GoogleSignInOutcome

    /**
     * Anything else. [type] is the exception's type name, never its message; shown in debug builds
     * only. A wrong SHA-1 / Android OAuth client shows up here (Google's "[28444] developer error").
     */
    data class Failed(val type: String) : GoogleSignInOutcome
}

/** Asks Google for an ID token. A function type, so tests can answer without Google. */
fun interface GoogleSignIn {
    /** [activityContext] must be an Activity: the popup is drawn over it. Not stored anywhere. */
    suspend fun requestIdToken(activityContext: Context): GoogleSignInOutcome
}

/**
 * Google's own "Sign in with Google" popup through Credential Manager. Used for the button
 * (the user asked to sign in), so it always shows the account chooser and offers to add an
 * account when the phone has none. It never signs anyone in silently.
 */
class GoogleIdTokenSource(
    private val appContext: Context,
    private val webClientId: String,
) : GoogleSignIn {

    override suspend fun requestIdToken(activityContext: Context): GoogleSignInOutcome {
        val nonce = Nonce.create()
        val option = GetSignInWithGoogleOption.Builder(webClientId).setNonce(nonce.hashed).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        return try {
            val response = CredentialManager.create(activityContext).getCredential(activityContext, request)
            toOutcome(response.credential, nonce)
        } catch (e: GetCredentialException) {
            mapCredentialException(e)
        }
    }

    /**
     * Forgets which Google account was used, so the next sign-in shows the chooser again.
     * Best effort: sign-out on this phone has already happened.
     */
    suspend fun clearCredentialState() {
        try {
            CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
        } catch (_: ClearCredentialException) {
            // Nothing more to do: the app's own session is already gone.
        }
    }

    private fun toOutcome(credential: Credential, nonce: Nonce): GoogleSignInOutcome {
        if (credential !is CustomCredential || credential.type !in GOOGLE_TYPES) {
            return GoogleSignInOutcome.Failed("UnexpectedCredentialType")
        }
        return try {
            val google = GoogleIdTokenCredential.createFrom(credential.data)
            GoogleSignInOutcome.Success(google.idToken, nonce.raw, google.givenName)
        } catch (_: GoogleIdTokenParsingException) {
            GoogleSignInOutcome.Failed("GoogleIdTokenParsingException")
        }
    }

    private companion object {
        // GetSignInWithGoogleOption may answer with either type.
        val GOOGLE_TYPES = setOf(
            GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL,
            GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL,
        )
    }
}

/** Sorts Credential Manager's exceptions into what the sign-in screen says. */
fun mapCredentialException(e: GetCredentialException): GoogleSignInOutcome = when (e) {
    is GetCredentialCancellationException -> GoogleSignInOutcome.Cancelled
    is NoCredentialException -> GoogleSignInOutcome.NoAccount
    is GetCredentialProviderConfigurationException -> GoogleSignInOutcome.PlayServicesUnavailable
    is GetCredentialInterruptedException -> GoogleSignInOutcome.Interrupted
    else -> GoogleSignInOutcome.Failed(e::class.java.simpleName)
}
