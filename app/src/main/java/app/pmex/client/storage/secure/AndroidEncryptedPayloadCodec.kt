package app.pmex.client.storage.secure

/** AES-GCM codec for sensitive local fields, with a key distinct from the session token. */
class AndroidEncryptedPayloadCodec : EncryptedPayloadCodec {
    private val cipher = KeystoreAesGcm(
        keyAlias = "pmex.payload.aesgcm.v1",
        associatedData = "PMEX|encrypted-payload|v1".toByteArray(Charsets.UTF_8)
    )
    override fun encrypt(plaintext: ByteArray): ByteArray = cipher.encrypt(plaintext)
    override fun decrypt(ciphertext: ByteArray): ByteArray = cipher.decrypt(ciphertext)
}
