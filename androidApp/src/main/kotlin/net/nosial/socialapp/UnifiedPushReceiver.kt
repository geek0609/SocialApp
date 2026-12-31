package net.nosial.socialapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.AndroidPlatformBridge
import net.nosial.socialapp.platform.PlatformNotifications
import net.nosial.socialapp.platform.SystemNotificationRequest

/**
 * UnifiedPush connector receiver. Handles endpoint assignment/rotation, unregistration,
 * and wake signals without requiring Google Play Services.
 *
 * A wake carries no message content: when the app is active it triggers stream catch-up;
 * when backgrounded or locked it posts a single deduplicated redacted notification without
 * bypassing account locks.
 */
class UnifiedPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AndroidPlatformBridge.bindApplicationContext(context)
        val action = intent.action ?: return
        val token = intent.getStringExtra("token").orEmpty()
        val store = AccountStore(context.applicationContext.filesDir.absolutePath)
        val slotId = token.ifBlank { store.activeSlotId().orEmpty() }

        when (action) {
            ACTION_NEW_ENDPOINT -> {
                val endpoint = intent.getStringExtra("endpoint")?.trim().orEmpty()
                if (endpoint.isNotEmpty()) {
                    if (slotId.isNotBlank()) {
                        val prefs = store.prefsFor(slotId)
                        store.savePrefs(slotId, prefs.copy(pushEndpoint = endpoint))
                    }
                    AndroidPlatformBridge.onUnifiedPushEndpoint?.invoke(slotId, endpoint)
                    NotificationCatchUpJobService.configure(context.applicationContext, enabled = true, hasPushDistributor = true)
                }
            }
            ACTION_UNREGISTERED -> {
                if (slotId.isNotBlank()) {
                    val prefs = store.prefsFor(slotId)
                    store.savePrefs(slotId, prefs.copy(pushEndpoint = ""))
                    NotificationCatchUpJobService.configure(
                        context.applicationContext,
                        enabled = prefs.notificationsEnabled,
                        hasPushDistributor = false,
                    )
                }
                AndroidPlatformBridge.onUnifiedPushEndpoint?.invoke(slotId, null)
            }
            ACTION_REGISTRATION_FAILED -> {
                val enabled = if (slotId.isNotBlank()) store.prefsFor(slotId).notificationsEnabled else true
                NotificationCatchUpJobService.configure(
                    context.applicationContext,
                    enabled = enabled,
                    hasPushDistributor = false,
                )
            }
            ACTION_MESSAGE -> {
                val liveWake = AndroidPlatformBridge.onWakeSignal
                if (liveWake != null) {
                    liveWake(slotId)
                } else if (slotId.isNotBlank()) {
                    val prefs = store.prefsFor(slotId)
                    if (!prefs.notificationsEnabled) return
                    val slot = store.listAccounts().firstOrNull { it.slotId == slotId }
                    val locked = slot?.needsPassphrase == true
                    val title = if (locked || prefs.redactPreviews) {
                        "SocialApp"
                    } else {
                        slot?.address?.ifBlank { "SocialApp" } ?: "SocialApp"
                    }
                    // Stable per-account wake ID deduplicates repeated wakes into a single alert.
                    PlatformNotifications.show(
                        SystemNotificationRequest(
                            id = "wake:$slotId",
                            channel = "alerts",
                            accountSlotId = slotId,
                            accountAddress = slot?.address.orEmpty(),
                            title = title,
                            body = if (locked) "Unlock to view new activity" else "New Socialbox activity",
                            redacted = true,
                            targetTab = 1,
                        ),
                    )
                }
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
