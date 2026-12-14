package app.pmex.client.storage.secure

interface EncryptedPayloadCodec {
    fun encrypt(plaintext: ByteArray): ByteArray
    fun decrypt(ciphertext: ByteArray): ByteArray
}
