package net.nosial.socialapp.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap

actual class AccountStore actual constructor(
    rootDirectory: String,
    private val keychainFactory: (String) -> DeviceKeychain,
) {
    private val root = File(rootDirectory)
    private val accountsDir = File(root, "accounts")
    private val indexFile = File(root, "accounts.index")
    private val lockFile = File(root, "accounts.lock")
    private val sessions = ConcurrentHashMap<String, DeviceSession>()
    private val lastRecordedTraffic = ConcurrentHashMap<String, Pair<Long, Long>>()
    private val lastRecordedParts = ConcurrentHashMap<String, MutableMap<String, Pair<Long, Long>>>()

    actual fun rootPath(): String = root.absolutePath

    actual fun slotIdFor(address: String): String {
        val normalized = address.trim().lowercase()
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.encodeToByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    actual fun directoryFor(address: String): String =
        slotDir(slotIdFor(address)).apply { mkdirs() }.absolutePath

    actual fun sessionFor(slotId: String): DeviceSession = sessions.computeIfAbsent(slotId) { id ->
        val dir = if (id == LEGACY_SLOT) root else slotDir(id)
        DeviceSession(dir.absolutePath, keychainFactory(dir.absolutePath))
    }

    actual fun sessionForAddress(address: String): DeviceSession = sessionFor(slotIdFor(address))

    actual fun listAccounts(): List<SavedAccountSlot> = exclusively {
        val props = readProperties(indexFile)
        val result = mutableListOf<SavedAccountSlot>()
        val ids = props.stringPropertyNames()
            .mapNotNull { key ->
                if (key.startsWith(SLOT_PREFIX) && key.endsWith(ADDR_SUFFIX)) {
                    key.removePrefix(SLOT_PREFIX).removeSuffix(ADDR_SUFFIX)
                } else {
                    null
                }
            }
            .sorted()

        for (id in ids) {
            val address = props.getProperty("$SLOT_PREFIX$id$ADDR_SUFFIX").orEmpty().trim()
            if (address.isEmpty()) continue
            val session = sessionFor(id)
            if (session.exists()) {
                result += SavedAccountSlot(
                    slotId = id,
                    address = address,
                    directory = slotDir(id).absolutePath,
                    needsPassphrase = session.needsPassphrase(),
                    legacy = false,
                )
            }
        }

        val legacyMigrated = props.getProperty(LEGACY_MIGRATED) == "true"
        val legacySession = sessionFor(LEGACY_SLOT)
        if (!legacyMigrated && legacySession.exists()) {
            result.add(
                0,
                SavedAccountSlot(
                    slotId = LEGACY_SLOT,
                    address = "Saved account",
                    directory = root.absolutePath,
                    needsPassphrase = legacySession.needsPassphrase(),
                    legacy = true,
                ),
            )
        }
        result
    }

    actual fun activeSlotId(): String? = exclusively {
        val props = readProperties(indexFile)
        val active = props.getProperty(ACTIVE_KEY)?.takeIf { it.isNotBlank() }
        val legacyMigrated = props.getProperty(LEGACY_MIGRATED) == "true"
        when {
            active != null && (active == LEGACY_SLOT || sessionFor(active).exists()) -> active
            !legacyMigrated && sessionFor(LEGACY_SLOT).exists() -> LEGACY_SLOT
            else -> listAccountsUnlocked(props).firstOrNull()?.slotId
        }
    }

    actual fun setActiveSlot(slotId: String?) {
        exclusively {
            val props = readProperties(indexFile)
            if (slotId.isNullOrBlank()) {
                props.remove(ACTIVE_KEY)
            } else {
                props.setProperty(ACTIVE_KEY, slotId)
            }
            writePropertiesAtomically(indexFile, props, root, "accounts-part")
        }
    }

    actual fun registerAccount(address: String): SavedAccountSlot = exclusively {
        val clean = address.trim()
        val id = slotIdFor(clean)
        val dir = slotDir(id).apply { mkdirs() }
        val props = readProperties(indexFile)
        props.setProperty("$SLOT_PREFIX$id$ADDR_SUFFIX", clean)
        props.setProperty(ACTIVE_KEY, id)
        writePropertiesAtomically(indexFile, props, root, "accounts-part")
        val session = sessionFor(id)
        SavedAccountSlot(
            slotId = id,
            address = clean,
            directory = dir.absolutePath,
            needsPassphrase = session.needsPassphrase(),
            legacy = false,
        )
    }

    actual fun prefsFor(slotId: String): AccountPrefs = exclusively {
        val dir = if (slotId == LEGACY_SLOT) root else slotDir(slotId)
        val props = readProperties(File(dir, PREFS_FILE))
        AccountPrefs(
            accentName = props.getProperty(PREF_ACCENT)?.takeIf { it.isNotBlank() } ?: "Magenta",
            idleTimeoutMinutes = props.getProperty(PREF_IDLE_MIN)?.toIntOrNull()?.coerceAtLeast(0) ?: 0,
            transport = props.getProperty(PREF_TRANSPORT)?.takeIf { it.isNotBlank() } ?: "auto",
            timeoutSecs = props.getProperty(PREF_TIMEOUT)?.toIntOrNull()?.coerceIn(5, 120) ?: 30,
            proxyRemote = props.getProperty(PREF_PROXY_REMOTE) == "true",
            dnsServer = props.getProperty(PREF_DNS_SERVER).orEmpty().trim(),
            notificationsEnabled = props.getProperty(PREF_NOTIF_ENABLED)?.let { it == "true" } ?: true,
            redactPreviews = props.getProperty(PREF_NOTIF_REDACT)?.let { it == "true" } ?: true,
            pushEndpoint = props.getProperty(PREF_PUSH_ENDPOINT).orEmpty().trim(),
            stayRunningInTray = props.getProperty(PREF_STAY_IN_TRAY) == "true",
            keepDriveCopies = props.getProperty(PREF_KEEP_DRIVE_COPIES) == "true",
            cacheLimitMb = props.getProperty(PREF_CACHE_LIMIT_MB)?.toIntOrNull()?.coerceIn(32, 4096) ?: 256,
            themeMode = props.getProperty(PREF_THEME_MODE)?.takeIf { it.isNotBlank() } ?: "obsidian",
            densityMode = props.getProperty(PREF_DENSITY_MODE)?.takeIf { it.isNotBlank() } ?: "comfortable",
            uiScalePercent = props.getProperty(PREF_UI_SCALE_PCT)?.toIntOrNull()?.coerceIn(80, 150) ?: 100,
        )
    }

    actual fun savePrefs(slotId: String, prefs: AccountPrefs) {
        exclusively {
            val dir = (if (slotId == LEGACY_SLOT) root else slotDir(slotId)).apply { mkdirs() }
            val props = Properties().apply {
                setProperty(PREF_ACCENT, prefs.accentName)
                setProperty(PREF_IDLE_MIN, prefs.idleTimeoutMinutes.coerceAtLeast(0).toString())
                setProperty(PREF_TRANSPORT, prefs.transport.ifBlank { "auto" })
                setProperty(PREF_TIMEOUT, prefs.timeoutSecs.coerceIn(5, 120).toString())
                setProperty(PREF_PROXY_REMOTE, prefs.proxyRemote.toString())
                setProperty(PREF_DNS_SERVER, prefs.dnsServer.trim())
                setProperty(PREF_NOTIF_ENABLED, prefs.notificationsEnabled.toString())
                setProperty(PREF_NOTIF_REDACT, prefs.redactPreviews.toString())
                setProperty(PREF_PUSH_ENDPOINT, prefs.pushEndpoint.trim())
                setProperty(PREF_STAY_IN_TRAY, prefs.stayRunningInTray.toString())
                setProperty(PREF_KEEP_DRIVE_COPIES, prefs.keepDriveCopies.toString())
                setProperty(PREF_CACHE_LIMIT_MB, prefs.cacheLimitMb.coerceIn(32, 4096).toString())
                setProperty(PREF_THEME_MODE, prefs.themeMode.ifBlank { "obsidian" })
                setProperty(PREF_DENSITY_MODE, prefs.densityMode.ifBlank { "comfortable" })
                setProperty(PREF_UI_SCALE_PCT, prefs.uiScalePercent.coerceIn(80, 150).toString())
            }
            writePropertiesAtomically(File(dir, PREFS_FILE), props, dir, "prefs-part")
        }
    }

    actual fun recordTraffic(
        slotId: String,
        profile: net.nosial.socialapp.model.AccountProfile,
    ): TrafficLedger = exclusively {
        val dir = (if (slotId == LEGACY_SLOT) root else slotDir(slotId)).apply { mkdirs() }
        val file = File(dir, TRAFFIC_FILE)
        val props = readProperties(file)
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val prevDay = props.getProperty("day").orEmpty()
        var todaySent = if (prevDay == todayKey) props.getProperty("today.sent")?.toLongOrNull() ?: 0L else 0L
        var todayRecv = if (prevDay == todayKey) props.getProperty("today.recv")?.toLongOrNull() ?: 0L else 0L
        var totalSent = props.getProperty("all.sent")?.toLongOrNull() ?: 0L
        var totalRecv = props.getProperty("all.recv")?.toLongOrNull() ?: 0L

        val prev = lastRecordedTraffic[slotId]
        val deltaSent = if (prev != null && profile.totalSent >= prev.first) profile.totalSent - prev.first else profile.totalSent
        val deltaRecv = if (prev != null && profile.totalReceived >= prev.second) profile.totalReceived - prev.second else profile.totalReceived
        lastRecordedTraffic[slotId] = profile.totalSent to profile.totalReceived

        todaySent += deltaSent.coerceAtLeast(0L)
        todayRecv += deltaRecv.coerceAtLeast(0L)
        totalSent += deltaSent.coerceAtLeast(0L)
        totalRecv += deltaRecv.coerceAtLeast(0L)

        val prevParts = lastRecordedParts.getOrPut(slotId) { mutableMapOf() }
        for (part in profile.parts) {
            val partKey = "${part.domain}|${part.transport}"
            val prevPart = prevParts[partKey]
            val dS = if (prevPart != null && part.sent >= prevPart.first) part.sent - prevPart.first else part.sent
            val dR = if (prevPart != null && part.received >= prevPart.second) part.received - prevPart.second else part.received
            prevParts[partKey] = part.sent to part.received
            val curS = props.getProperty("srv.${part.domain}.sent")?.toLongOrNull() ?: 0L
            val curR = props.getProperty("srv.${part.domain}.recv")?.toLongOrNull() ?: 0L
            props.setProperty("srv.${part.domain}.sent", (curS + dS.coerceAtLeast(0L)).toString())
            props.setProperty("srv.${part.domain}.recv", (curR + dR.coerceAtLeast(0L)).toString())
        }

        props.setProperty("day", todayKey)
        props.setProperty("today.sent", todaySent.toString())
        props.setProperty("today.recv", todayRecv.toString())
        props.setProperty("all.sent", totalSent.toString())
        props.setProperty("all.recv", totalRecv.toString())
        writePropertiesAtomically(file, props, dir, "traffic-part")
        parseLedger(props, todayKey)
    }

    actual fun trafficLedger(slotId: String): TrafficLedger = exclusively {
        val dir = if (slotId == LEGACY_SLOT) root else slotDir(slotId)
        val props = readProperties(File(dir, TRAFFIC_FILE))
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        parseLedger(props, todayKey)
    }

    private fun parseLedger(props: Properties, todayKey: String): TrafficLedger {
        val sameDay = props.getProperty("day") == todayKey
        val byServer = linkedMapOf<String, Pair<Long, Long>>()
        for (key in props.stringPropertyNames().sorted()) {
            if (key.startsWith("srv.") && key.endsWith(".sent")) {
                val domain = key.removePrefix("srv.").removeSuffix(".sent")
                val s = props.getProperty(key)?.toLongOrNull() ?: 0L
                val r = props.getProperty("srv.$domain.recv")?.toLongOrNull() ?: 0L
                byServer[domain] = s to r
            }
        }
        return TrafficLedger(
            todaySent = if (sameDay) props.getProperty("today.sent")?.toLongOrNull() ?: 0L else 0L,
            todayReceived = if (sameDay) props.getProperty("today.recv")?.toLongOrNull() ?: 0L else 0L,
            allTimeSent = props.getProperty("all.sent")?.toLongOrNull() ?: 0L,
            allTimeReceived = props.getProperty("all.recv")?.toLongOrNull() ?: 0L,
            byServer = byServer,
        )
    }

    actual suspend fun migrateLegacy(
        legacyAccount: SocialAccount,
        secret: String,
        inKeychain: Boolean,
        dnsMocks: String,
        backend: SocialBackend,
        prefs: net.nosial.socialapp.model.ConnectionPrefs,
    ): Pair<SavedAccountSlot, SocialAccount> {
        val address = legacyAccount.profile.summary().address.trim().ifEmpty { "account" }
        val targetId = slotIdFor(address)
        val targetDir = slotDir(targetId).apply { mkdirs() }
        val targetSession = sessionFor(targetId)
        val legacySession = sessionFor(LEGACY_SLOT)

        val (targetSecret, targetInKeychain) = withContext(Dispatchers.Default) {
            if (inKeychain) {
                val freshKey = targetSession.newKey()
                if (freshKey != null) freshKey to true else secret to false
            } else {
                secret to false
            }
        }

        val sessionId = legacyAccount.sessionId()
        val generation = legacyAccount.connectionGeneration()
        val exported = withContext(Dispatchers.Default) { legacyAccount.saveSession(targetSecret) }

        // Release locks on the legacy root directory before copying history and verifying reopen.
        ignoreFailure { legacyAccount.disconnect() }

        withContext(Dispatchers.Default) {
            copyLegacyData(root, targetDir)
            targetSession.save(
                bytes = exported,
                password = targetSecret,
                sessionId = sessionId,
                generation = generation,
                inKeychain = targetInKeychain,
            )
        }

        val reopened = try {
            backend.resumeSession(
                bytes = withContext(Dispatchers.Default) { targetSession.read() },
                password = targetSecret,
                directory = targetDir.absolutePath,
                dnsMocks = dnsMocks,
                prefs = prefs,
            )
        } catch (e: Throwable) {
            // Preserve the recoverable legacy original untouched if verification fails.
            withContext(Dispatchers.Default) {
                ignoreFailure { targetSession.forget() }
                ignoreFailure { targetSession.deleteKey() }
            }
            throw e
        }

        withContext(Dispatchers.Default) {
            targetSession.markUnlocked(targetSession.read(), targetSecret)
            ignoreFailure { targetSession.syncIfRenewed(reopened) }
            exclusively {
                val props = readProperties(indexFile)
                props.setProperty("$SLOT_PREFIX$targetId$ADDR_SUFFIX", address)
                props.setProperty(ACTIVE_KEY, targetId)
                props.setProperty(LEGACY_MIGRATED, "true")
                writePropertiesAtomically(indexFile, props, root, "accounts-part")
            }
            // Only remove the legacy root session after verified reopen and index commit.
            ignoreFailure { legacySession.forget() }
            ignoreFailure { legacySession.deleteKey() }
        }

        val slot = SavedAccountSlot(
            slotId = targetId,
            address = address,
            directory = targetDir.absolutePath,
            needsPassphrase = targetSession.needsPassphrase(),
            legacy = false,
        )
        return slot to reopened
    }

    actual fun forgetAccount(slotId: String, eraseLocalData: Boolean) {
        exclusively {
            val session = sessionFor(slotId)
            ignoreFailure { session.forget() }
            ignoreFailure { session.deleteKey() }
            sessions.remove(slotId)
            lastRecordedTraffic.remove(slotId)
            lastRecordedParts.remove(slotId)

            val props = readProperties(indexFile)
            if (slotId == LEGACY_SLOT) {
                props.setProperty(LEGACY_MIGRATED, "true")
            } else {
                props.remove("$SLOT_PREFIX$slotId$ADDR_SUFFIX")
            }
            if (props.getProperty(ACTIVE_KEY) == slotId) {
                val next = listAccountsUnlocked(props).firstOrNull { it.slotId != slotId }?.slotId
                if (next != null) props.setProperty(ACTIVE_KEY, next) else props.remove(ACTIVE_KEY)
            }
            writePropertiesAtomically(indexFile, props, root, "accounts-part")

            if (eraseLocalData && slotId != LEGACY_SLOT) {
                slotDir(slotId).deleteRecursively()
            }
        }
    }

    private fun slotDir(slotId: String): File = File(accountsDir, slotId)

    private fun listAccountsUnlocked(props: Properties): List<SavedAccountSlot> {
        val result = mutableListOf<SavedAccountSlot>()
        val ids = props.stringPropertyNames()
            .mapNotNull { key ->
                if (key.startsWith(SLOT_PREFIX) && key.endsWith(ADDR_SUFFIX)) {
                    key.removePrefix(SLOT_PREFIX).removeSuffix(ADDR_SUFFIX)
                } else {
                    null
                }
            }
            .sorted()
        for (id in ids) {
            val address = props.getProperty("$SLOT_PREFIX$id$ADDR_SUFFIX").orEmpty().trim()
            if (address.isEmpty()) continue
            val session = sessionFor(id)
            if (session.exists()) {
                result += SavedAccountSlot(
                    slotId = id,
                    address = address,
                    directory = slotDir(id).absolutePath,
                    needsPassphrase = session.needsPassphrase(),
                    legacy = false,
                )
            }
        }
        return result
    }

    private fun copyLegacyData(fromRoot: File, toSlot: File) {
        val children = fromRoot.listFiles() ?: return
        for (child in children) {
            if (shouldSkipLegacyEntry(child.name)) continue
            val dest = File(toSlot, child.name)
            copyRecursivelyIfAbsent(child, dest)
        }
    }

    private fun shouldSkipLegacyEntry(name: String): Boolean =
        name == "accounts" ||
            name == "accounts.index" ||
            name == "accounts.lock" ||
            name == "transfers" ||
            name == "session.sbkey" ||
            name == "session.device.sbkey" ||
            name == "session.lock" ||
            name == "device.key" ||
            name == PREFS_FILE ||
            name.endsWith(".lock") ||
            name.startsWith("session-part") ||
            name.startsWith("accounts-part") ||
            name.startsWith("prefs-part")

    private fun copyRecursivelyIfAbsent(src: File, dst: File) {
        if (src.isDirectory) {
            dst.mkdirs()
            src.listFiles()?.forEach { child ->
                if (!child.name.endsWith(".lock")) {
                    copyRecursivelyIfAbsent(child, File(dst, child.name))
                }
            }
        } else if (src.isFile && !dst.exists()) {
            dst.parentFile?.mkdirs()
            FileInputStream(src).use { input ->
                FileOutputStream(dst).use { output ->
                    input.copyTo(output)
                    output.fd.sync()
                }
            }
        }
    }

    private fun readProperties(file: File): Properties = Properties().apply {
        if (file.isFile) {
            ignoreFailure { FileInputStream(file).use { load(it) } }
        }
    }

    private fun writePropertiesAtomically(target: File, props: Properties, dir: File, prefix: String) {
        dir.mkdirs()
        dir.listFiles { f -> f.name.startsWith(prefix) }?.forEach { it.delete() }
        val bytes = ByteArrayOutputStream().also { props.store(it, null) }.toByteArray()
        val part = File.createTempFile(prefix, null, dir)
        try {
            FileOutputStream(part).use { out ->
                out.write(bytes)
                out.fd.sync()
            }
            replaceFile(part, target)
        } finally {
            part.delete()
        }
    }

    private fun <T> exclusively(block: () -> T): T {
        val key = root.absoluteFile.normalize().path.let {
            if (File.separatorChar == '\\') it.lowercase(Locale.ROOT) else it
        }
        return synchronized(monitors.getOrPut(key) { Any() }) {
            root.mkdirs()
            RandomAccessFile(lockFile, "rw").use { held ->
                held.channel.lock().use { block() }
            }
        }
    }

    companion object {
        const val LEGACY_SLOT = "legacy"
        private const val ACTIVE_KEY = "active"
        private const val LEGACY_MIGRATED = "legacy.migrated"
        private const val SLOT_PREFIX = "slot."
        private const val ADDR_SUFFIX = ".address"
        private const val PREFS_FILE = "prefs.properties"
        private const val TRAFFIC_FILE = "traffic.properties"
        private const val PREF_ACCENT = "accent"
        private const val PREF_IDLE_MIN = "idle_timeout_minutes"
        private const val PREF_TRANSPORT = "transport"
        private const val PREF_TIMEOUT = "timeout_secs"
        private const val PREF_PROXY_REMOTE = "proxy_remote"
        private const val PREF_DNS_SERVER = "dns_server"
        private const val PREF_NOTIF_ENABLED = "notif_enabled"
        private const val PREF_NOTIF_REDACT = "notif_redact"
        private const val PREF_PUSH_ENDPOINT = "push_endpoint"
        private const val PREF_STAY_IN_TRAY = "stay_in_tray"
        private const val PREF_KEEP_DRIVE_COPIES = "keep_drive_copies"
        private const val PREF_CACHE_LIMIT_MB = "cache_limit_mb"
        private const val PREF_THEME_MODE = "theme_mode"
        private const val PREF_DENSITY_MODE = "density_mode"
        private const val PREF_UI_SCALE_PCT = "ui_scale_percent"
        private val monitors = ConcurrentHashMap<String, Any>()
    }
}
