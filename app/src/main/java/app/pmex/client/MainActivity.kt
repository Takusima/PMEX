package app.pmex.client

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.pmex.client.storage.preferences.PrivacySettingsRepository
import app.pmex.client.ui.PMEXApp
import app.pmex.client.ui.theme.PMEXTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

class MainActivity : ComponentActivity() {
    private val privacySettings by lazy(LazyThreadSafetyMode.NONE) {
        PrivacySettingsRepository(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val session = (application as PMEXApplication).session
        lifecycleScope.launch {
            val minimizeDeviceInfo = runCatching {
                privacySettings.minimizeDeviceInfo.first()
            }.getOrDefault(false)
            session.start(minimizeDeviceInfo)
        }

        setContent {
            val blockScreenshots = privacySettings.blockScreenshots
                .collectAsStateWithLifecycle(initialValue = true)
            val minimizeDeviceInfo = privacySettings.minimizeDeviceInfo
                .collectAsStateWithLifecycle(initialValue = false)

            SideEffect {
                if (blockScreenshots.value) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            PMEXTheme {
                PMEXApp(
                    session = session,
                    blockScreenshots = blockScreenshots.value,
                    onBlockScreenshotsChange = { enabled ->
                        lifecycleScope.launch { privacySettings.setBlockScreenshots(enabled) }
                    },
                    minimizeDeviceInfo = minimizeDeviceInfo.value,
                    onMinimizeDeviceInfoChange = { enabled ->
                        lifecycleScope.launch {
                            privacySettings.setMinimizeDeviceInfo(enabled)
                            session.setPrivacyMode(enabled)
                        }
                    }
                )
            }
        }
    }
}
