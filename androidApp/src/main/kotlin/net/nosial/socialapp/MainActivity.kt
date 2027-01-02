package net.nosial.socialapp

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.AndroidPlatformBridge
import net.nosial.socialapp.platform.NotificationTapTarget
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.ignoreFailure

/** Keeps the open account when Android recreates the activity, and disconnects it when the app is closed. */
class AppHolder : ViewModel() {
    val state = AppState(store = AccountStore(PlatformEnv.appDataDir()))
    private var fileJob: Job? = null

    fun openFile(read: suspend () -> PendingExternalFile) {
        fileJob?.cancel()
        fileJob = viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) { read() }
                state.pendingExternalFile = file
            } catch (e: Exception) {
                ensureActive()
                state.notice = "Could not open this file. Choose a Socialbox file up to 16 MB."
            }
        }
    }

    fun registerPushEndpoint(account: SocialAccount, endpoint: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            ignoreFailure { account.notifications.setPushEndpoint(endpoint) }
        }
    }

    override fun onCleared() = state.close()
}

class MainActivity : ComponentActivity() {
    private val holder by viewModels<AppHolder>()

    @Volatile
    private var resumed = false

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
                holder.registerPushEndpoint(active, endpoint)
            }
        }
        AndroidPlatformBridge.onWakeSignal = { slotId ->
            val matches = resumed &&
                holder.state.account != null &&
                (slotId.isBlank() || holder.state.activeSlotId == slotId)
            if (matches) {
                runOnUiThread { holder.state.notifyResumed() }
            }
            matches
        }
        handleNotificationIntent(intent)
        if (savedInstanceState == null) handleIncomingFileIntent(intent)
        setContent {
            SocialAppRoot(session = holder.state.session, state = holder.state)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
        handleIncomingFileIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        holder.state.notifyResumed()
    }

    override fun onPause() {
        resumed = false
        super.onPause()
    }

    override fun onDestroy() {
        resumed = false
        AndroidPlatformBridge.unbind(this)
        super.onDestroy()
    }

    private fun handleIncomingFileIntent(intent: Intent?) {
        if (intent == null) return
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            else -> null
        }
        if (uri?.scheme != "content") return
        val resolver = applicationContext.contentResolver
        holder.openFile {
            val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: uri.lastPathSegment.orEmpty()
            require(name.substringAfterLast('.', "").lowercase() in setOf("sbkey", "sbmail", "sbchat", "sbpost"))
            val bytes = requireNotNull(resolver.openInputStream(uri)).use { stream ->
                val buf = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                while (true) {
                    kotlin.coroutines.coroutineContext.ensureActive()
                    val n = stream.read(chunk)
                    if (n < 0) break
                    require(buf.size() + n <= 16 * 1024 * 1024)
                    buf.write(chunk, 0, n)
                }
                require(buf.size() > 0)
                buf.toByteArray()
            }
            PendingExternalFile(name, bytes)
        }
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val slot = intent.getStringExtra(AndroidPlatformBridge.EXTRA_ACCOUNT_SLOT).orEmpty()
        val tab = intent.getIntExtra(AndroidPlatformBridge.EXTRA_TAB, -1)
        val chatId = intent.getStringExtra(AndroidPlatformBridge.EXTRA_CHAT_ID).orEmpty()
        val notifId = intent.getStringExtra(AndroidPlatformBridge.EXTRA_NOTIFICATION_ID).orEmpty()
        val hasRouteTarget = listOf(slot, chatId, notifId).any { it.isNotBlank() } || tab >= 0
        if (hasRouteTarget) {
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
