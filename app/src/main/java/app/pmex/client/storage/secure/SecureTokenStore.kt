package app.pmex.client.storage.secure

interface SecureTokenStore {
    suspend fun readToken(): String?
    suspend fun writeToken(token: String)
    suspend fun clear()
}
