package net.nosial.socialapp

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.NotificationDeduplicator
import net.nosial.socialapp.model.UniffiSocialBackend
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.AndroidPlatformBridge
import net.nosial.socialapp.platform.PlatformNotifications

/**
 * Periodic delayed catch-up service used when no UnifiedPush distributor is installed.
 * Runs bounded sync for unlocked keychain-backed accounts, respects passphrase locks,
 * and never creates duplicate alerts.
 */
class NotificationCatchUpJobService : JobService() {
    private var runningJob: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        AndroidPlatformBridge.bindApplicationContext(applicationContext)
        val liveWake = AndroidPlatformBridge.onWakeSignal
        if (liveWake != null) {
            liveWake("")
            return false
        }
        runningJob = CoroutineScope(Dispatchers.IO).launch {
            try {
                AndroidPlatformBridge.initRuntime(applicationContext)
                val store = AccountStore(applicationContext.filesDir.absolutePath)
                val accounts = store.listAccounts()
                val dedupe = NotificationDeduplicator()
                for (slot in accounts) {
                    val prefs = store.prefsFor(slot.slotId)
                    if (!prefs.notificationsEnabled) continue
                    val session = store.sessionFor(slot.slotId)
                    // Never bypass passphrase-locked accounts in background jobs.
                    if (slot.needsPassphrase || !session.exists()) continue
                    val key = runCatching { session.savedKey() }.getOrNull()?.takeIf { it.isNotBlank() } ?: continue
                    val bytes = runCatching { session.read() }.getOrNull() ?: continue
                    val account = runCatching {
                        UniffiSocialBackend.resumeSession(
                            bytes = bytes,
                            password = key,
                            directory = slot.directory,
                            prefs = prefs.toConnectionPrefs(),
                        )
                    }.getOrNull() ?: continue
                    try {
                        val stacks = runCatching { account.syncNotifications() }.getOrDefault(emptyList())
                        val alerts = runCatching { account.listAlerts(sync = true) }.getOrDefault(emptyList())
                        val mutedKeys = stacks.filter { it.muted }.map { it.key }.toSet()
                        val items = buildList {
                            addAll(alerts)
                            stacks.filter { !it.muted }.forEach { addAll(it.entries) }
                        }
                        val (toShow, _) = dedupe.planDeliveries(
                            items = items,
                            mutedKeys = mutedKeys,
                            visibleChatId = null,
                            accountSlotId = slot.slotId,
                            accountAddress = slot.address,
                            notificationsEnabled = prefs.notificationsEnabled,
                            redactPreviews = prefs.redactPreviews,
                            accountLocked = false,
                        )
                        for (req in toShow) {
                            PlatformNotifications.show(req)
                        }
                        runCatching { session.syncIfRenewed(account) }
                    } finally {
                        runCatching { account.disconnect() }
                    }
                }
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        runningJob?.cancel()
        runningJob = null
        return true
    }

    companion object {
        private const val JOB_ID = 0x50C1A1
        private const val INTERVAL_MS = 15L * 60L * 1000L

        fun configure(context: Context, enabled: Boolean, hasPushDistributor: Boolean) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            if (!enabled || hasPushDistributor) {
                scheduler.cancel(JOB_ID)
                return
            }
            val component = ComponentName(context, NotificationCatchUpJobService::class.java)
            val job = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(INTERVAL_MS)
                .build()
            scheduler.schedule(job)
        }
    }
}
