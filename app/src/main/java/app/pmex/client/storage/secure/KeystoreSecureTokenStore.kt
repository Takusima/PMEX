package app.pmex.client.storage.secure

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Stores only AES-GCM ciphertext in a private app preferences file. */
class KeystoreSecureTokenStore(context: Context) : SecureTokenStore {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE)
    private val cipher = KeystoreAesGcm(
        keyAlias = KEY_ALIAS,
        associatedData = "PMEX|session-token|v1".toByteArray(Charsets.UTF_8)
    )

    override suspend fun readToken(): String? = withContext(Dispatchers.IO) {
        val encoded = preferences.getString(TOKEN_KEY, null) ?: return@withContext null
        try {
            val plaintext = cipher.decrypt(Base64.decode(encoded, Base64.NO_WRAP))
            try { plaintext.toString(Charsets.UTF_8) } finally { plaintext.fill(0) }
        } catch (error: Exception) {
            throw IllegalStateException("The saved session cannot be decrypted. Sign in again", error)
        }
    }

    override suspend fun writeToken(token: String) = withContext(Dispatchers.IO) {
        require(token.isNotBlank()) { "Token must not be blank" }
        val plaintext = token.toByteArray(Charsets.UTF_8)
        try {
            val encoded = Base64.encodeToString(cipher.encrypt(plaintext), Base64.NO_WRAP)
            check(preferences.edit().putString(TOKEN_KEY, encoded).commit()) {
                "Unable to persist the encrypted session"
            }
        } finally {
            plaintext.fill(0)
        }
    }

    override suspend fun clear() = withContext(Dispatchers.IO) {
        check(preferences.edit().remove(TOKEN_KEY).commit()) { "Unable to remove the saved session" }
        cipher.deleteKey()
    }

    private companion object {
        const val PREFERENCES_FILE = "pmex.secure_store.v1"
        const val TOKEN_KEY = "session_token"
        const val KEY_ALIAS = "pmex.session-token.aesgcm.v1"
    }
}
