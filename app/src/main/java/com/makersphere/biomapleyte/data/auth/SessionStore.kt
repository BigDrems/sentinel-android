package com.makersphere.biomapleyte.data.auth

import android.annotation.SuppressLint
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

/**
 * The signed-in session kept on this phone: the two tokens and when the access token expires
 * (by this phone's clock, see [AuthRepository]). No email, no name, no Google ID token.
 * [toString] never shows the tokens (acceptance A1-4: never logged).
 */
class StoredSession(val accessToken: String, val refreshToken: String, val expiresAtMillis: Long) {
    override fun toString() = "StoredSession(expiresAtMillis=$expiresAtMillis)"
}

/** Encrypts and decrypts the stored session. Tests use a fake: Robolectric has no Android Keystore. */
interface TokenCipher {
    fun encrypt(plain: ByteArray): ByteArray

    /** Throws if [blob] was not made by this cipher on this phone, or was changed. */
    fun decrypt(blob: ByteArray): ByteArray
}

/**
 * AES-256-GCM with a key that lives in the Android Keystore and can't be copied off the phone.
 * The 12-byte IV is stored in front of the ciphertext. Plain platform code: security-crypto's
 * EncryptedSharedPreferences is deprecated, and this needs no extra library.
 */
class KeystoreTokenCipher(private val alias: String = "biomap_session_v1") : TokenCipher {

    override fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return cipher.iv + cipher.doFinal(plain)
    }

    override fun decrypt(blob: ByteArray): ByteArray {
        require(blob.size > IV_BYTES) { "too short" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, blob, 0, IV_BYTES))
        return cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES)
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}

/**
 * Keeps the encrypted session in `shared_prefs/auth_session.xml`. That file is excluded from
 * cloud backup and device transfer (backup_rules.xml, data_extraction_rules.xml; lockstep 04 #11),
 * and even a copied file is useless elsewhere: the key never leaves this phone's Keystore.
 *
 * Reading can fail (the key was wiped, the file was restored from somewhere else, a Keystore
 * glitch). Then the session is dropped and the user simply signs in again: never a crash.
 */
class SessionStore(context: Context, private val cipher: TokenCipher = KeystoreTokenCipher()) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Whether a session is stored, without decrypting it (cheap enough for app start). */
    fun hasSession(): Boolean = prefs.contains(KEY)

    /** The stored session, or null (also when it can't be read; it is then removed). Call off the main thread. */
    fun read(): StoredSession? {
        val encoded = prefs.getString(KEY, null) ?: return null
        return try {
            val json = JSONObject(String(cipher.decrypt(Base64.getDecoder().decode(encoded)), Charsets.UTF_8))
            StoredSession(json.getString("a"), json.getString("r"), json.getLong("e"))
        } catch (_: Exception) {
            // GeneralSecurityException, IllegalArgumentException, JSONException…: unreadable, start over.
            clear()
            null
        }
    }

    /**
     * Saves [session]; returns false if it couldn't be encrypted or written. Call off the main thread.
     * commit(), not apply(): sign-in may only report success once the session is really on disk,
     * and a cleared session must be gone before "signed out" is shown.
     */
    @SuppressLint("ApplySharedPref", "UseKtx")
    fun write(session: StoredSession): Boolean = try {
        val json = JSONObject().put("a", session.accessToken).put("r", session.refreshToken).put("e", session.expiresAtMillis)
        val encoded = Base64.getEncoder().encodeToString(cipher.encrypt(json.toString().toByteArray(Charsets.UTF_8)))
        prefs.edit().putString(KEY, encoded).commit()
    } catch (_: Exception) {
        // GeneralSecurityException, or a ProviderException/IllegalStateException from a Keystore
        // glitch: the session just isn't kept, and the caller treats sign-in as failed.
        false
    }

    @SuppressLint("ApplySharedPref", "UseKtx") // see write(): the removal must be on disk before returning
    fun clear() {
        prefs.edit().remove(KEY).commit()
    }

    companion object {
        /** The file name (`shared_prefs/auth_session.xml`) the backup rules exclude. */
        const val FILE = "auth_session"
        private const val KEY = "session"
    }
}
