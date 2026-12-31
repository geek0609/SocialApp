package net.nosial.socialapp

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.AndroidPlatformBridge
import net.nosial.socialapp.platform.PlatformEnv

/** Keeps the open account when Android recreates the activity, and disconnects it when the app is closed. */
class AppHolder : ViewModel() {
    val state = AppState(store = AccountStore(PlatformEnv.appDataDir()))

    override fun onCleared() = state.close()
}

class MainActivity : ComponentActivity() {
    private val holder by viewModels<AppHolder>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always dark, whatever the system theme
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        AndroidPlatformBridge.bind(this)
        setContent {
            SocialAppRoot(session = holder.state.session, state = holder.state)
        }
    }
}
