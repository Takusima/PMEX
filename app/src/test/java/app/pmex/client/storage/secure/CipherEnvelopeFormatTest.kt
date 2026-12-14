package app.pmex.client.storage.secure

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CipherEnvelopeFormatTest {
    @Test
    fun envelopeRoundTrips() {
        val iv = ByteArray(12) { it.toByte() }
        val ciphertext = ByteArray(32) { (it + 10).toByte() }
        val decoded = CipherEnvelope.decode(CipherEnvelope.encode(iv, ciphertext))
        assertArrayEquals(iv, decoded.iv)
        assertArrayEquals(ciphertext, decoded.ciphertext)
    }

    @Test
    fun rejectsTruncatedEnvelope() {
        assertThrows(IllegalArgumentException::class.java) {
            CipherEnvelope.decode(byteArrayOf(1, 12))
        }
    }

    @Test
    fun rejectsUnsupportedVersion() {
        val encoded = CipherEnvelope.encode(ByteArray(12), ByteArray(16))
        encoded[0] = 2
        assertThrows(IllegalArgumentException::class.java) {
            CipherEnvelope.decode(encoded)
        }
    }
}
