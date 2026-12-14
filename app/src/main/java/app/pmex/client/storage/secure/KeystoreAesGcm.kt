package app.pmex.client.storage.secure

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-256-GCM backed by a non-exportable Android Keystore key. */
internal class KeystoreAesGcm(private val keyAlias: String, associatedData: ByteArray) {
    private val aad = associatedData.clone()

    fun encrypt(plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        cipher.updateAAD(aad)
        val encrypted = cipher.doFinal(plaintext)
        val iv = cipher.iv
        check(iv.size == GCM_IV_LENGTH) { "Unexpected AES-GCM IV length" }
        return CipherEnvelope.encode(iv, encrypted)
    }

    fun decrypt(envelope: ByteArray): ByteArray {
        val parts = CipherEnvelope.decode(envelope)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getExistingKey(), GCMParameterSpec(GCM_TAG_LENGTH_BITS, parts.iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(parts.ciphertext)
    }

    fun deleteKey() {
        synchronized(KEY_LOCK) {
            val keyStore = loadKeyStore()
            if (keyStore.containsAlias(keyAlias)) keyStore.deleteEntry(keyAlias)
        }
    }

    private fun getExistingKey(): SecretKey {
        return loadKeyStore().getKey(keyAlias, null) as? SecretKey
            ?: throw IllegalStateException("Encryption key is missing; sign in again")
    }

    private fun getOrCreateKey(): SecretKey = synchronized(KEY_LOCK) {
        val keyStore = loadKeyStore()
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return@synchronized existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_SIZE_BITS)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        generator.generateKey()
    }

    private fun loadKeyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_SIZE_BITS = 256
        const val GCM_IV_LENGTH = 12
        const val GCM_TAG_LENGTH_BITS = 128
        val KEY_LOCK = Any()
    }
}
