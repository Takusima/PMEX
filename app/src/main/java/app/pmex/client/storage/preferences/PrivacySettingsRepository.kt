package app.pmex.client.storage.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.pmexPrivacyDataStore: DataStore<Preferences> by preferencesDataStore(name = "pmex_privacy_preferences")

/** Stores non-secret UI/privacy preferences only. Session data never belongs in DataStore. */
class PrivacySettingsRepository(context: Context) {
    private val dataStore = context.applicationContext.pmexPrivacyDataStore
    val blockScreenshots: Flow<Boolean> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw error
        }
        .map { preferences -> preferences[BLOCK_SCREENSHOTS] ?: true }

    val minimizeDeviceInfo: Flow<Boolean> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw error
        }
        .map { preferences -> preferences[MINIMIZE_DEVICE_INFO] ?: false }

    suspend fun setBlockScreenshots(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[BLOCK_SCREENSHOTS] = enabled }
    }

    suspend fun setMinimizeDeviceInfo(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[MINIMIZE_DEVICE_INFO] = enabled }
    }

    private companion object {
        val BLOCK_SCREENSHOTS = booleanPreferencesKey("block_screenshots")
        val MINIMIZE_DEVICE_INFO = booleanPreferencesKey("minimize_device_info")
    }
}
