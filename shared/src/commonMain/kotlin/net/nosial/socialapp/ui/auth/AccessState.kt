package net.nosial.socialapp.ui.auth

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.ConnectionPrefs
import net.nosial.socialapp.model.PendingLinkHandle
import net.nosial.socialapp.model.RegistrationResult
import net.nosial.socialapp.model.ServerProbeInfo
import net.nosial.socialapp.model.ServerQuestion
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.DiagCategory
import net.nosial.socialapp.platform.DiagLevel
import net.nosial.socialapp.platform.DiagnosticLog
import net.nosial.socialapp.platform.KeepResult
import net.nosial.socialapp.platform.MIN_PASSPHRASE
import net.nosial.socialapp.platform.PickedFile
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.SavedAccountSlot
import net.nosial.socialapp.platform.ignoreFailure
import net.nosial.socialapp.platform.keep
import net.nosial.socialapp.ui.common.matches
import net.nosial.socialapp.ui.common.pickFile
import net.nosial.socialapp.ui.settings.withSelectedBackup

internal enum class AccessMode { Unlock, SignIn, Register, LinkDevice }

internal class PendingQuestion(val asked: ServerQuestion) {
    val answer = CompletableDeferred<String?>()
}

@Stable
internal class AccessState(
    val backend: SocialBackend,
    val session: DeviceSession,
    val store: AccountStore?,
    preferredSlotId: String?,
    startInSignIn: Boolean,
    initialError: String?,
    private val scope: CoroutineScope,
    private val onPickFile: suspend (String, (String) -> Unit) -> PickedFile?,
    private val onAuthenticated: (SocialAccount, String?) -> Unit,
    private val onSlotAuthenticated: ((SocialAccount, String?, DeviceSession, String?) -> Unit)?,
    val onToast: (String) -> Unit,
) {
    private val slotSessions = mutableMapOf<String, DeviceSession>()

    var savedSlots by mutableStateOf(store?.listAccounts().orEmpty())
    var selectedSlotId by mutableStateOf(
        if (store == null) {
            null
        } else {
            preferredSlotId?.takeIf { id -> savedSlots.any { it.slotId == id } }
                ?: store.activeSlotId()?.takeIf { id -> savedSlots.any { it.slotId == id } }
                ?: savedSlots.firstOrNull()?.slotId
        },
    )

    val selectedSlot: SavedAccountSlot?
        get() = savedSlots.firstOrNull { it.slotId == selectedSlotId }

    val activeSession: DeviceSession
        get() {
            val sid = selectedSlotId
            return if (store != null && sid != null) {
                slotSessions.getOrPut(sid) { store.sessionFor(sid) }
            } else {
                session
            }
        }

    var singleHasSaved by mutableStateOf(session.exists())
    val hasSavedSession: Boolean
        get() = if (store != null) savedSlots.isNotEmpty() else singleHasSaved

    val unlockNeedsPassphrase: Boolean
        get() = activeSession.needsPassphrase()

    fun shouldAutoUnlock(startInSignIn: Boolean, openSaved: Boolean): Boolean =
        !startInSignIn && openSaved && hasSavedSession && !unlockNeedsPassphrase

    var mode by mutableStateOf(if (!startInSignIn && hasSavedSession) AccessMode.Unlock else AccessMode.SignIn)
    var rememberSession by mutableStateOf(true)
    var busy by mutableStateOf(false)
    var error by mutableStateOf(initialError)

    val unlockPass = TextFieldState()
    var keyBytes by mutableStateOf<ByteArray?>(null)
    var restoringBackup by mutableStateOf(false)
    var restoreError by mutableStateOf<String?>(null)
    var keyName by mutableStateOf<String?>(null)
    val signInPass = TextFieldState()

    var regAddress by mutableStateOf("")
    var linkDomain by mutableStateOf("")
    var pendingLink by mutableStateOf<PendingLinkHandle?>(null)
    var linkStatusText by mutableStateOf("")
    val regPass = TextFieldState()
    val regPassAgain = TextFieldState()
    var regNeedsPassphrase by mutableStateOf<Boolean?>(null)
    val keyPass = TextFieldState()
    val keyPassAgain = TextFieldState()
    var pendingReg by mutableStateOf<RegistrationResult?>(null)
    var savedKeyCopy by mutableStateOf(false)
    var savedRecovery by mutableStateOf(false)

    var question by mutableStateOf<PendingQuestion?>(null)
    var cancelled by mutableStateOf(false)

    var showAdvanced by mutableStateOf(false)
    var dnsMocksPath by mutableStateOf("")
    var customDnsServer by mutableStateOf("")
    var selectedTransport by mutableStateOf("auto")
    var probeInfo by mutableStateOf<ServerProbeInfo?>(null)
    var inspectBytes by mutableStateOf<ByteArray?>(null)

    fun currentConnectionPrefs(slotId: String? = selectedSlotId): ConnectionPrefs {
        val base = if (store != null && slotId != null) store.prefsFor(slotId).toConnectionPrefs() else ConnectionPrefs()
        return base.copy(
            transport = if (selectedTransport != "auto") selectedTransport else base.transport,
            dnsServer = customDnsServer.trim().ifEmpty { base.dnsServer },
        )
    }

    suspend fun ask(asked: ServerQuestion): String? {
        val pending = PendingQuestion(asked)
        question = pending
        try {
            return pending.answer.await().also {
                if (!asked.optional && it == null) cancelled = true
            }
        } finally {
            question = null
        }
    }

    fun finishAuth(account: SocialAccount, slotId: String?, slotSession: DeviceSession, notice: String?) {
        if (onSlotAuthenticated != null) {
            onSlotAuthenticated.invoke(account, slotId, slotSession, notice)
        } else {
            onAuthenticated(account, notice)
        }
    }

    suspend fun saveNewSession(
        account: SocialAccount,
        passphrase: String,
        targetSession: DeviceSession,
        allowOverwriteExisting: Boolean,
    ): String? {
        if (!rememberSession) return "Signed in without saving this session on this device."
        val hint = "Use More › Settings to save it."
        if (!allowOverwriteExisting && targetSession.exists()) {
            return "Another saved session was kept, so this sign-in isn’t saved. $hint"
        }
        val kept = runCatching { targetSession.keep(account, passphrase) }
            .getOrElse { return "Could not save this sign-in on the device. $hint" }
        return when (kept) {
            KeepResult.Saved -> null
            KeepResult.NeedsPassphrase -> "This sign-in isn’t saved, because this device has no system keychain. $hint"
            KeepResult.Changed -> "Another session was saved meanwhile, so this sign-in isn’t saved. $hint"
        }
    }

    fun selectSlot(slotId: String) {
        selectedSlotId = slotId
        unlockPass.clearText()
        error = null
    }

    fun forgetSlot(slot: SavedAccountSlot) {
        val s = store ?: return
        runCatching { s.forgetAccount(slot.slotId, eraseLocalData = false) }
            .onSuccess {
                slotSessions.remove(slot.slotId)
                val remaining = s.listAccounts()
                savedSlots = remaining
                selectedSlotId = remaining.firstOrNull()?.slotId
                unlockPass.clearText()
                error = null
                if (remaining.isEmpty()) mode = AccessMode.SignIn
                onToast("Removed ${slot.address}")
            }
            .onFailure { error = "Could not remove the saved session." }
    }

    fun forgetCurrentSession() {
        runCatching {
            val slot = selectedSlot
            if (store != null && slot != null) {
                store.forgetAccount(slot.slotId, eraseLocalData = false)
                slotSessions.remove(slot.slotId)
            } else {
                activeSession.forget()
            }
        }
            .onSuccess {
                if (store != null) {
                    val remaining = store.listAccounts()
                    savedSlots = remaining
                    selectedSlotId = remaining.firstOrNull()?.slotId
                    if (remaining.isEmpty()) mode = AccessMode.SignIn
                } else {
                    singleHasSaved = false
                    mode = AccessMode.SignIn
                }
                unlockPass.clearText()
                error = null
                onToast("Removed saved session")
            }
            .onFailure { error = "Could not remove the saved session." }
    }

    fun doUnlock() {
        if (busy) return
        scope.launch {
            busy = true
            error = null
            try {
                val slot = selectedSlot
                val targetSession = activeSession
                val targetDir = slot?.directory ?: PlatformEnv.appDataDir()
                val typed = targetSession.needsPassphrase()
                val (bytes, secret) = withContext(Dispatchers.Default) {
                    targetSession.read() to if (typed) unlockPass.text.toString() else targetSession.savedKey()
                }
                val acct = backend.resumeSession(
                    bytes = bytes,
                    password = secret,
                    directory = targetDir,
                    dnsMocks = dnsMocksPath.trim(),
                    prefs = currentConnectionPrefs(slot?.slotId),
                )
                if (store != null && slot != null && slot.legacy) {
                    val (migratedSlot, reopened) = store.migrateLegacy(
                        legacyAccount = acct,
                        secret = secret,
                        inKeychain = !typed,
                        dnsMocks = dnsMocksPath.trim(),
                        backend = backend,
                        prefs = currentConnectionPrefs(slot.slotId),
                    )
                    val migratedSession = store.sessionFor(migratedSlot.slotId)
                    finishAuth(reopened, migratedSlot.slotId, migratedSession, "Account migrated to isolated storage.")
                } else {
                    targetSession.markUnlocked(bytes, secret)
                    withContext(Dispatchers.Default) {
                        ignoreFailure { targetSession.syncIfRenewed(acct) }
                    }
                    if (store != null && slot != null) {
                        store.setActiveSlot(slot.slotId)
                    }
                    DiagnosticLog.record(DiagCategory.Auth, DiagLevel.Info, "unlock", "Session unlocked")
                    finishAuth(acct, slot?.slotId, targetSession, null)
                }
            } catch (e: Throwable) {
                DiagnosticLog.recordFailure(DiagCategory.Auth, "unlock", e)
                error = e.message ?: "Could not open the saved session."
            } finally {
                busy = false
            }
        }
    }

    fun doOpenOffline() {
        if (busy) return
        scope.launch {
            busy = true
            error = null
            try {
                val slot = selectedSlot
                val targetSession = activeSession
                val targetDir = slot?.directory ?: PlatformEnv.appDataDir()
                val typed = targetSession.needsPassphrase()
                val (bytes, secret) = withContext(Dispatchers.Default) {
                    targetSession.read() to if (typed) unlockPass.text.toString() else targetSession.savedKey()
                }
                val acct = backend.openOfflineSession(
                    bytes = bytes,
                    password = secret,
                    directory = targetDir,
                    dnsMocks = dnsMocksPath.trim(),
                    prefs = currentConnectionPrefs(slot?.slotId),
                )
                targetSession.markUnlocked(bytes, secret)
                finishAuth(acct, slot?.slotId, targetSession, "Opened retained local history offline.")
            } catch (e: Throwable) {
                error = e.message ?: "Could not open local history offline."
            } finally {
                busy = false
            }
        }
    }

    suspend fun probeRegKeychainIfNeeded() {
        if (mode == AccessMode.Register && regNeedsPassphrase == null) {
            regNeedsPassphrase = withContext(Dispatchers.Default) {
                if (store != null) {
                    val probe = store.sessionFor(".keychain-probe")
                    try {
                        probe.newKey() == null
                    } finally {
                        ignoreFailure { probe.deleteKey() }
                    }
                } else {
                    !session.exists() && session.newKey() == null
                }
            }
        }
    }

    fun regReady(): Boolean = !busy && regAddress.contains("@") && when {
        !rememberSession -> true
        regNeedsPassphrase == null -> false
        regNeedsPassphrase == false -> true
        else -> regPass.text.length >= MIN_PASSPHRASE && regPassAgain.matches(regPass)
    }

    fun pickIdentityFile() {
        scope.launch {
            val picked = onPickFile("Select .sbkey identity file") { error = it }
            if (picked != null) {
                keyBytes = picked.bytes
                keyName = picked.name
                error = null
            }
        }
    }

    fun pickPortableFile() {
        scope.launch {
            val picked = pickFile("Open Socialbox file (.sbmail, .sbchat, .sbpost)", onToast)
            if (picked != null) inspectBytes = picked.bytes
        }
    }

    fun restoreBackup(password: String) {
        if (busy) return
        busy = true
        restoreError = null
        scope.launch {
            try {
                withSelectedBackup(backend, password) { backup ->
                    val existing = store?.sessionForAddress(backup.address) ?: session
                    check(!existing.exists()) {
                        "A saved session already exists. Unlock it and choose Restore history in Backups."
                    }
                    val directory = store?.directoryFor(backup.address) ?: PlatformEnv.appDataDir()
                    val identity = backup.sealedIdentity()
                    val acct = if (identity != null) {
                        backend.signIn(identity, password, directory, dnsMocksPath.trim(), ::ask, currentConnectionPrefs(null))
                    } else {
                        val bytes = withContext(Dispatchers.Default) { backup.sessionBytes() }
                        backend.resumeSession(bytes, password, directory, dnsMocksPath.trim(), currentConnectionPrefs(null))
                    }
                    try {
                        val count = backup.mergeInto(acct, password)
                        val slot = store?.registerAccount(backup.address)
                        val notice = saveNewSession(acct, password, existing, allowOverwriteExisting = false)
                        restoringBackup = false
                        finishAuth(acct, slot?.slotId, existing, notice ?: "Restored $count new records.")
                    } catch (failure: Throwable) {
                        withContext(NonCancellable) {
                            ignoreFailure { if (identity != null) acct.signOut() else acct.disconnect() }
                        }
                        throw failure
                    }
                }
            } catch (failure: Throwable) {
                restoreError = failure.message ?: "Could not restore the backup."
            } finally {
                busy = false
            }
        }
    }

    fun doSignIn() {
        val bytes = keyBytes
        val password = signInPass.text.toString()
        if (busy || bytes == null) return
        scope.launch {
            busy = true
            error = null
            cancelled = false
            try {
                val info = withContext(Dispatchers.Default) {
                    runCatching { backend.inspectKeyFile(bytes, password) }.getOrNull()
                }
                val peekedAddress = info?.address ?: withContext(Dispatchers.Default) {
                    runCatching { backend.peekIdentityAddress(bytes, password) }.getOrNull()
                }
                val targetDir = if (store != null && !peekedAddress.isNullOrBlank()) {
                    store.directoryFor(peekedAddress)
                } else {
                    PlatformEnv.appDataDir()
                }
                val acct = if (info?.isSession == true) {
                    check(!(store?.sessionForAddress(info.address) ?: session).exists()) {
                        "This account already has a saved session. Unlock it to continue."
                    }
                    backend.resumeSession(bytes, password, targetDir, dnsMocksPath.trim(), currentConnectionPrefs(null))
                } else {
                    backend.signIn(
                        key = bytes,
                        password = password,
                        directory = targetDir,
                        dnsMocks = dnsMocksPath.trim(),
                        answer = ::ask,
                        prefs = currentConnectionPrefs(null),
                    )
                }
                val finalAddress = acct.profile.summary().address.ifBlank { peekedAddress.orEmpty() }
                if (store != null && finalAddress.isNotBlank()) {
                    val slot = store.registerAccount(finalAddress)
                    val slotSession = store.sessionFor(slot.slotId)
                    val notice = saveNewSession(acct, password, slotSession, allowOverwriteExisting = true)
                    finishAuth(acct, slot.slotId, slotSession, notice)
                } else {
                    val notice = saveNewSession(acct, password, session, allowOverwriteExisting = false)
                    finishAuth(acct, null, session, notice)
                }
            } catch (e: Throwable) {
                error = if (cancelled) "Sign-in was cancelled." else e.message ?: "Sign-in failed."
            } finally {
                busy = false
            }
        }
    }

    fun doProbeServer() {
        val target = regAddress.trim()
        if (busy || target.isEmpty()) return
        scope.launch {
            busy = true
            error = null
            try {
                val targetDir = store?.directoryFor(target) ?: PlatformEnv.appDataDir()
                probeInfo = backend.probeServer(
                    address = target,
                    directory = targetDir,
                    dnsMocks = dnsMocksPath.trim(),
                    prefs = currentConnectionPrefs(null),
                )
            } catch (e: Throwable) {
                probeInfo = null
                error = e.message ?: "Could not reach server."
            } finally {
                busy = false
            }
        }
    }

    fun doPrepareRegistration() {
        if (!regReady()) return
        scope.launch {
            busy = true
            error = null
            try {
                val targetDir = store?.directoryFor(regAddress.trim()) ?: PlatformEnv.appDataDir()
                val res = backend.prepareRegistration(
                    address = regAddress.trim(),
                    directory = targetDir,
                    dnsMocks = dnsMocksPath.trim(),
                    prefs = currentConnectionPrefs(null),
                )
                pendingReg = res
                savedKeyCopy = false
                savedRecovery = false
                keyPass.clearText()
                keyPassAgain.clearText()
            } catch (e: Throwable) {
                error = e.message ?: "Could not prepare registration."
            } finally {
                busy = false
            }
        }
    }

    fun saveRegistrationKeyFile(reg: RegistrationResult) {
        scope.launch {
            val safe = regAddress.trim().replace(Regex("[^a-zA-Z0-9._@-]"), "_")
            busy = true
            try {
                val sealed = withContext(Dispatchers.Default) {
                    backend.sealKey(reg.key, keyPass.text.toString())
                }
                val path = PlatformEnv.saveFile("$safe.sbkey", sealed)
                if (path != null) {
                    savedKeyCopy = true
                    error = null
                    onToast("Saved key to $path")
                }
            } catch (_: Exception) {
                error = "Could not save the identity key. Choose another location."
            } finally {
                busy = false
            }
        }
    }

    fun doCompleteRegistration() {
        val reg = pendingReg ?: return
        if (busy) return
        scope.launch {
            busy = true
            error = null
            cancelled = false
            try {
                val addr = regAddress.trim()
                val targetDir = store?.directoryFor(addr) ?: PlatformEnv.appDataDir()
                val acct = backend.completeRegistration(
                    key = reg.key,
                    recovery = reg.recovery,
                    directory = targetDir,
                    dnsMocks = dnsMocksPath.trim(),
                    answer = ::ask,
                    prefs = currentConnectionPrefs(null),
                )
                val finalAddress = acct.profile.summary().address.ifBlank { addr }
                if (store != null && finalAddress.isNotBlank()) {
                    val slot = store.registerAccount(finalAddress)
                    val slotSession = store.sessionFor(slot.slotId)
                    val notice = saveNewSession(acct, regPass.text.toString(), slotSession, allowOverwriteExisting = true)
                    finishAuth(acct, slot.slotId, slotSession, notice)
                } else {
                    val notice = saveNewSession(acct, regPass.text.toString(), session, allowOverwriteExisting = false)
                    finishAuth(acct, null, session, notice)
                }
            } catch (e: Throwable) {
                error = if (cancelled) "Registration was cancelled." else e.message ?: "Registration failed."
            } finally {
                busy = false
            }
        }
    }

    fun doStartDeviceLink() {
        val dom = linkDomain.trim().substringAfter('@')
        if (busy || dom.isEmpty()) return
        scope.launch {
            busy = true
            error = null
            try {
                val targetDir = store?.let { "${it.rootPath()}/linking-staging" } ?: PlatformEnv.appDataDir()
                pendingLink = backend.startDeviceLink(
                    domain = dom,
                    directory = targetDir,
                    dnsMocks = dnsMocksPath.trim(),
                    prefs = currentConnectionPrefs(null),
                )
            } catch (e: Throwable) {
                error = e.message ?: "Could not start device linking."
            } finally {
                busy = false
            }
        }
    }

    fun cancelPendingLink() {
        val active = pendingLink ?: return
        pendingLink = null
        scope.launch { ignoreFailure { active.cancel() } }
    }

    suspend fun pollPendingLink(handle: PendingLinkHandle) {
        val deadlineMs = handle.createdAtMs + 5L * 60L * 1000L
        try {
            while (pendingLink === handle) {
                val remainingMs = deadlineMs - System.currentTimeMillis()
                if (remainingMs <= 0L) {
                    handle.cancel()
                    if (pendingLink === handle) {
                        pendingLink = null
                        error = "Link code expired. Generate a new code to try again."
                    }
                    break
                }
                val secs = (remainingMs / 1000L).coerceAtLeast(1L)
                linkStatusText = "Waiting for approval on existing device… (${secs / 60}m ${secs % 60}s left)"
                val linked = runCatching { handle.pollAndConnect(::ask) }
                linked.onSuccess { acct ->
                    if (acct != null) {
                        pendingLink = null
                        completeLinkedAccount(acct)
                        return
                    }
                }.onFailure { e ->
                    if (pendingLink === handle) {
                        pendingLink = null
                        error = e.message ?: "Device linking failed."
                    }
                    return
                }
                delay(2_000)
            }
        } finally {
            if (pendingLink === handle) {
                pendingLink = null
                withContext(NonCancellable) {
                    ignoreFailure { handle.cancel() }
                }
            }
        }
    }

    private suspend fun completeLinkedAccount(acct: SocialAccount) {
        val finalAddress = runCatching { acct.profile.summary().address }.getOrDefault("")
        if (store != null && finalAddress.isNotBlank()) {
            val slot = store.registerAccount(finalAddress)
            val slotSession = store.sessionFor(slot.slotId)
            val notice = saveNewSession(acct, "", slotSession, allowOverwriteExisting = true)
            val finalAcct = if (slotSession.exists() && !slotSession.needsPassphrase()) {
                runCatching {
                    val (bytes, secret) = withContext(Dispatchers.Default) {
                        slotSession.read() to slotSession.savedKey()
                    }
                    val reopened = backend.resumeSession(
                        bytes = bytes,
                        password = secret,
                        directory = slot.directory,
                        dnsMocks = dnsMocksPath.trim(),
                        prefs = currentConnectionPrefs(slot.slotId),
                    )
                    ignoreFailure { acct.disconnect() }
                    slotSession.markUnlocked(bytes, secret)
                    reopened
                }.getOrElse { acct }
            } else {
                acct
            }
            finishAuth(finalAcct, slot.slotId, slotSession, notice)
        } else {
            val notice = saveNewSession(acct, "", session, allowOverwriteExisting = false)
            finishAuth(acct, null, session, notice)
        }
    }
}
