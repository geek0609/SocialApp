package net.nosial.socialapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.AndroidPlatformBridge
import net.nosial.socialapp.platform.PlatformNotifications
import net.nosial.socialapp.platform.SystemNotificationRequest

/**
 * UnifiedPush connector receiver. Handles endpoint assignment/rotation, unregistration,
 * and wake signals without requiring Google Play Services.
 *
 * Broadcasts are authenticated by the random per-account connector token issued at registration
 * and processed asynchronously off the main thread.
 */
class UnifiedPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        AndroidPlatformBridge.bindApplicationContext(appContext)
        val action = intent.action ?: return
        val token = intent.getStringExtra("token").orEmpty().trim()
        val endpoint = intent.getStringExtra("endpoint")?.trim().orEmpty()
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val slotId = AndroidPlatformBridge.resolveUnifiedPushSlot(appContext, token) ?: return@launch
                val store = AccountStore(appContext.filesDir.absolutePath)

                when (action) {
                    ACTION_NEW_ENDPOINT -> {
                        if (endpoint.isNotEmpty()) {
                            val prefs = store.prefsFor(slotId)
                            store.savePrefs(slotId, prefs.copy(pushEndpoint = endpoint))
                            AndroidPlatformBridge.onUnifiedPushEndpoint?.invoke(slotId, endpoint)
                            NotificationCatchUpJobService.configure(
                                appContext,
                                enabled = prefs.notificationsEnabled,
                                hasPushDistributor = true,
                            )
                        }
                    }
                    ACTION_UNREGISTERED -> {
                        AndroidPlatformBridge.clearUnifiedPushToken(appContext, slotId)
                        val prefs = store.prefsFor(slotId)
                        store.savePrefs(slotId, prefs.copy(pushEndpoint = ""))
                        NotificationCatchUpJobService.configure(
                            appContext,
                            enabled = prefs.notificationsEnabled,
                            hasPushDistributor = false,
                        )
                        AndroidPlatformBridge.onUnifiedPushEndpoint?.invoke(slotId, null)
                    }
                    ACTION_REGISTRATION_FAILED -> {
                        val prefs = store.prefsFor(slotId)
                        NotificationCatchUpJobService.configure(
                            appContext,
                            enabled = prefs.notificationsEnabled,
                            hasPushDistributor = prefs.pushEndpoint.isNotBlank(),
                        )
                    }
                    ACTION_MESSAGE -> {
                        val liveWake = AndroidPlatformBridge.onWakeSignal
                        if (liveWake != null && liveWake(slotId)) {
                            return@launch
                        }
                        val prefs = store.prefsFor(slotId)
                        if (!prefs.notificationsEnabled) return@launch
                        val slot = store.listAccounts().firstOrNull { it.slotId == slotId } ?: return@launch
                        val locked = slot.needsPassphrase
                        val title = if (locked || prefs.redactPreviews) {
                            "SocialApp"
                        } else {
                            slot.address.ifBlank { "SocialApp" }
                        }
                        // Stable per-account wake ID deduplicates repeated wakes into a single alert.
                        PlatformNotifications.show(
                            SystemNotificationRequest(
                                id = "wake:$slotId",
                                channel = "alerts",
                                accountSlotId = slotId,
                                accountAddress = slot.address,
                                title = title,
                                body = if (locked) "Unlock to view new activity" else "New Socialbox activity",
                                redacted = true,
                                targetTab = 1,
                            ),
                        )
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val ACTION_MESSAGE = "org.unifiedpush.android.connector.MESSAGE"
        private const val ACTION_NEW_ENDPOINT = "org.unifiedpush.android.connector.NEW_ENDPOINT"
        private const val ACTION_REGISTRATION_FAILED = "org.unifiedpush.android.connector.REGISTRATION_FAILED"
        private const val ACTION_UNREGISTERED = "org.unifiedpush.android.connector.UNREGISTERED"
    }
}
