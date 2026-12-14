package app.pmex.client.storage.secure

import java.nio.ByteBuffer

/** Versioned binary envelope for AES-GCM IV and authenticated ciphertext. */
internal object CipherEnvelope {
    private const val FORMAT_VERSION = 1
    private const val IV_LENGTH = 12
    private const val TAG_LENGTH_BYTES = 16
    private const val MIN_ENVELOPE_SIZE = 2 + IV_LENGTH + TAG_LENGTH_BYTES
    data class Parts(val iv: ByteArray, val ciphertext: ByteArray)

    fun encode(iv: ByteArray, ciphertext: ByteArray): ByteArray {
        require(iv.size == IV_LENGTH) { "Invalid AES-GCM IV length" }
        require(ciphertext.size >= TAG_LENGTH_BYTES) { "Missing AES-GCM authentication tag" }
        return ByteBuffer.allocate(2 + iv.size + ciphertext.size)
            .put(FORMAT_VERSION.toByte()).put(iv.size.toByte()).put(iv).put(ciphertext).array()
    }

    fun decode(encoded: ByteArray): Parts {
        require(encoded.size >= MIN_ENVELOPE_SIZE) { "Encrypted payload is too short" }
        val buffer = ByteBuffer.wrap(encoded)
        val version = buffer.get().toInt() and 0xff
        require(version == FORMAT_VERSION) { "Unsupported encrypted payload version" }
        val ivLength = buffer.get().toInt() and 0xff
        require(ivLength == IV_LENGTH) { "Invalid AES-GCM IV length" }
        require(buffer.remaining() >= ivLength + TAG_LENGTH_BYTES) { "Encrypted payload is truncated" }
        val iv = ByteArray(ivLength)
        buffer.get(iv)
        val ciphertext = ByteArray(buffer.remaining())
        buffer.get(ciphertext)
        return Parts(iv, ciphertext)
    }
}
