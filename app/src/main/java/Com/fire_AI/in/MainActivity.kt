package Com.fire_AI.`in`

import android.app.UiModeManager
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import Com.fire_AI.`in`.ui.ChatViewModel
import Com.fire_AI.`in`.ui.FireAiApp
import Com.fire_AI.`in`.ui.SettingsViewModel
import Com.fire_AI.`in`.ui.theme.FireAiTheme

/**
 * Clean BYOK entry point: no Firebase, no Google Sign-In, no remote auth.
 * Users configure their own API key directly in Settings (encrypted via Android Keystore).
 */
class MainActivity : ComponentActivity() {
    private val chatViewModel: ChatViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uiMode = getSystemService(UI_MODE_SERVICE) as UiModeManager
        val isTvDevice = uiMode.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        setContent {
            FireAiTheme(isTv = isTvDevice) {
                FireAiApp(chatViewModel, settingsViewModel, isTvDevice)
            }
        }
    }
}
