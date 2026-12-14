package app.pmex.client.storage.secure

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SecureStorageInstrumentedTest {
    @Test
    fun encryptedPayloadRoundTripsAndRejectsTampering() {
        val codec = AndroidEncryptedPayloadCodec()
        val original = "sensitive-local-payload".toByteArray(Charsets.UTF_8)
        val encrypted = codec.encrypt(original)
        assertNotNull(encrypted)
        assertArrayEquals(original, codec.decrypt(encrypted))
        encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 0x01).toByte()
        assertThrows(Exception::class.java) { codec.decrypt(encrypted) }
    }

    @Test
    fun tokenStoreEncryptsReadsAndDeletesSession() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = KeystoreSecureTokenStore(context)
        store.clear()
        store.writeToken("test-session-token")
        assertEquals("test-session-token", store.readToken())
        store.clear()
        assertEquals(null, store.readToken())
    }
}
