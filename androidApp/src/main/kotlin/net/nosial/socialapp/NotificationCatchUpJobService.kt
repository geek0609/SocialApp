package net.nosial.socialapp

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.NotificationDeduplicator
import net.nosial.socialapp.model.UniffiSocialBackend
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.AndroidPlatformBridge
import net.nosial.socialapp.platform.PlatformNotifications

/**
 * Periodic delayed catch-up service used when no UnifiedPush distributor is installed.
 * Runs bounded sync for unlocked keychain-backed accounts, respects passphrase locks,
 * and never creates duplicate alerts across scheduled runs.
 */
class NotificationCatchUpJobService : JobService() {
    private var runningJob: Job? = null

    @Volatile
    private var stopped = false

    override fun onStartJob(params: JobParameters): Boolean {
        stopped = false
        AndroidPlatformBridge.bindApplicationContext(applicationContext)
        val liveWake = AndroidPlatformBridge.onWakeSignal
        if (liveWake != null && liveWake("")) {
            return false
        }
        val seenStore = applicationContext.getSharedPreferences(SEEN_PREFS, Context.MODE_PRIVATE)
        runningJob = CoroutineScope(Dispatchers.IO).launch {
            try {
                AndroidPlatformBridge.initRuntime(applicationContext)
                val store = AccountStore(applicationContext.filesDir.absolutePath)
                val accounts = store.listAccounts()
                val dedupe = NotificationDeduplicator()
                for (slot in accounts) {
                    if (stopped) break
                    coroutineContext.ensureActive()
                    val prefs = store.prefsFor(slot.slotId)
                    if (!prefs.notificationsEnabled) continue
                    val session = store.sessionFor(slot.slotId)
                    // Never bypass passphrase-locked accounts in background jobs.
                    if (slot.needsPassphrase || !session.exists()) continue
                    val key = try {
                        session.savedKey().takeIf { it.isNotBlank() }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        null
                    } ?: continue
                    val bytes = try {
                        session.read()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        null
                    } ?: continue
                    val account = try {
                        UniffiSocialBackend.resumeSession(
                            bytes = bytes,
                            password = key,
                            directory = slot.directory,
                            prefs = prefs.toConnectionPrefs(),
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        null
                    } ?: continue
                    session.markUnlocked(bytes, key)
                    try {
                        val stacks = try {
                            account.notifications.sync()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            emptyList()
                        }
                        val alerts = try {
                            account.notifications.alerts(sync = true)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            emptyList()
                        }
                        val mutedKeys = stacks.filter { it.muted }.map { it.key }.toSet()
                        val items = buildList {
                            addAll(alerts)
                            stacks.filter { !it.muted }.forEach { addAll(it.entries) }
                        }
                        val seenKey = "seen_${slot.slotId}"
                        val previouslySeen = seenStore.getStringSet(seenKey, emptySet()).orEmpty()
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
                        val activeIds = toShow.map { it.id }.toSet()
                        for (req in toShow) {
                            if (req.id !in previouslySeen) {
                                PlatformNotifications.show(req)
                            }
                        }
                        seenStore.edit().putStringSet(seenKey, activeIds).apply()
                        try {
                            session.syncIfRenewed(account)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                        }
                    } finally {
                        withContext(NonCancellable) {
                            runCatching { account.disconnect() }
                        }
                    }
                }
            } finally {
                if (!stopped) {
                    jobFinished(params, false)
                }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        stopped = true
        runningJob?.cancel()
        runningJob = null
        return true
    }

    companion object {
        private const val JOB_ID = 0x50C1A1
        private const val INTERVAL_MS = 15L * 60L * 1000L
        private const val SEEN_PREFS = "socialapp_catchup_seen"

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
                .setPersisted(true)
                .build()
            scheduler.schedule(job)
        }
    }
}
