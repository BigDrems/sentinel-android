package com.makersphere.biomapleyte.data.account

import com.makersphere.biomapleyte.data.auth.AuthRepository
import com.makersphere.biomapleyte.data.auth.SessionStore
import com.makersphere.biomapleyte.data.auth.StoredSession
import com.makersphere.biomapleyte.data.auth.SupabaseAuthClient
import com.makersphere.biomapleyte.data.auth.TokenCipher
import com.makersphere.biomapleyte.data.remote.FakeTransport
import com.makersphere.biomapleyte.data.remote.SentinelApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.robolectric.RuntimeEnvironment

/** Reversible stand-in for the Android Keystore, which Robolectric doesn't have. */
class FakeTokenCipher : TokenCipher {
    var failDecrypt = false
    override fun encrypt(plain: ByteArray): ByteArray = byteArrayOf(42) + plain.map { (it.toInt() xor 0x5A).toByte() }
    override fun decrypt(blob: ByteArray): ByteArray {
        if (failDecrypt || blob.firstOrNull() != 42.toByte()) throw javax.crypto.AEADBadTagException("tampered")
        return blob.drop(1).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    }
}

/**
 * The real session and account classes over a [FakeTransport] and a fake cipher, running on
 * the test's thread (Unconfined). [now] is a settable clock in milliseconds.
 */
class TestAccount(
    storedSession: StoredSession? = null,
    val transport: FakeTransport = FakeTransport(),
    io: CoroutineDispatcher = Dispatchers.Unconfined,
) {
    var now = 1_000_000L
    val cipher = FakeTokenCipher()
    val store = SessionStore(RuntimeEnvironment.getApplication(), cipher).apply {
        clear()
        storedSession?.let(::write)
    }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    val auth = AuthRepository(store, SupabaseAuthClient("https://sb.test", "sb_publishable_test", transport, io), io) { now }
    var googleCleared = 0
    val account = AccountRepository(auth, SentinelApi("https://api.test", transport, io), scope) { googleCleared++ }

    fun close() = scope.cancel()

    companion object {
        /** A stored session whose access token is still good for an hour at the default clock. */
        fun freshSession() = StoredSession("access-1", "refresh-1", expiresAtMillis = 1_000_000L + 3_600_000L)
    }
}
