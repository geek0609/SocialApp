package net.nosial.socialapp

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.AndroidPlatformBridge
import net.nosial.socialapp.platform.NotificationTapTarget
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
        AndroidPlatformBridge.syncSchedulerHook = { enabled, hasDistributor ->
            NotificationCatchUpJobService.configure(applicationContext, enabled, hasDistributor)
        }
        AndroidPlatformBridge.onUnifiedPushEndpoint = { slotId, endpoint ->
            val store = holder.state.store
            if (store != null && slotId.isNotBlank()) {
                val cur = store.prefsFor(slotId)
                store.savePrefs(slotId, cur.copy(pushEndpoint = endpoint.orEmpty()))
            }
            val active = holder.state.account
            if (active != null && (slotId.isBlank() || holder.state.activeSlotId == slotId)) {
                CoroutineScope(Dispatchers.IO).launch {
                    runCatching { active.setPushEndpoint(endpoint) }
                }
            }
        }
        AndroidPlatformBridge.onWakeSignal = { _ ->
            holder.state.notifyResumed()
        }
        handleNotificationIntent(intent)
        setContent {
            SocialAppRoot(session = holder.state.session, state = holder.state)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        holder.state.notifyResumed()
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val slot = intent.getStringExtra(AndroidPlatformBridge.EXTRA_ACCOUNT_SLOT).orEmpty()
        val tab = intent.getIntExtra(AndroidPlatformBridge.EXTRA_TAB, -1)
        val chatId = intent.getStringExtra(AndroidPlatformBridge.EXTRA_CHAT_ID).orEmpty()
        val notifId = intent.getStringExtra(AndroidPlatformBridge.EXTRA_NOTIFICATION_ID).orEmpty()
        if (slot.isNotBlank() || tab >= 0 || chatId.isNotBlank() || notifId.isNotBlank()) {
            holder.state.routeFromNotification(
                NotificationTapTarget(
                    accountSlotId = slot,
                    tab = if (tab >= 0) tab else 1,
                    chatId = chatId,
                    notificationId = notifId,
                ),
            )
            intent.removeExtra(AndroidPlatformBridge.EXTRA_ACCOUNT_SLOT)
            intent.removeExtra(AndroidPlatformBridge.EXTRA_TAB)
            intent.removeExtra(AndroidPlatformBridge.EXTRA_CHAT_ID)
            intent.removeExtra(AndroidPlatformBridge.EXTRA_NOTIFICATION_ID)
        }
    }
}
