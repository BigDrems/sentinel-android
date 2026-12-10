package com.makersphere.biomapleyte

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.makersphere.biomapleyte.data.auth.KeystoreTokenCipher
import com.makersphere.biomapleyte.data.auth.SessionStore
import com.makersphere.biomapleyte.data.auth.StoredSession
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The real Android Keystore on the phone (Robolectric has none): the session round-trips,
 * is not readable as text in the file, and a changed file reads as "signed out", not a crash.
 * Uses its own key alias and leaves no session behind.
 */
@RunWith(AndroidJUnit4::class)
class KeystoreSessionTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val store = SessionStore(context, KeystoreTokenCipher(alias = "biomap_session_test"))

    @After
    fun cleanUp() = store.clear()

    @Test
    fun roundTrip_andNotPlainText() {
        store.write(StoredSession("test-access-token", "test-refresh-token", 123L))

        val raw = context.getSharedPreferences(SessionStore.FILE, 0).all.values.joinToString()
        assertFalse(raw.contains("test-access-token"))
        assertFalse(raw.contains("test-refresh-token"))
        val read = store.read()
        assertNotNull(read)
        assertEquals("test-access-token", read!!.accessToken)
        assertEquals("test-refresh-token", read.refreshToken)
        assertEquals(123L, read.expiresAtMillis)
    }

    @Test
    fun aChangedFile_readsAsSignedOut_andIsRemoved() {
        store.write(StoredSession("a", "r", 1L))
        val prefs = context.getSharedPreferences(SessionStore.FILE, 0)
        val key = prefs.all.keys.single()
        val blob = java.util.Base64.getDecoder().decode(prefs.getString(key, null))
        blob[blob.size - 1] = (blob[blob.size - 1].toInt() xor 1).toByte() // flip one bit
        prefs.edit().putString(key, java.util.Base64.getEncoder().encodeToString(blob)).commit()

        assertNull(store.read())
        assertFalse(store.hasSession())
    }
}
