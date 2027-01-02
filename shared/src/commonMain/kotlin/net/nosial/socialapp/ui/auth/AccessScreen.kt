package net.nosial.socialapp.ui.auth

import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.NewPassphraseFields
import net.nosial.socialapp.ui.common.PassphraseField
import net.nosial.socialapp.ui.common.PortableFileInspectorHost
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.matches
import net.nosial.socialapp.ui.common.pickFile
import net.nosial.socialapp.ui.common.saveFile
import net.nosial.socialapp.ui.settings.withSelectedBackup

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.ConnectionPrefs
import net.nosial.socialapp.model.PendingLinkHandle
import net.nosial.socialapp.model.QuestionKind
import net.nosial.socialapp.model.RegistrationResult
import net.nosial.socialapp.model.ServerProbeInfo
import net.nosial.socialapp.model.ServerQuestion
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.KeepResult
import net.nosial.socialapp.platform.MIN_PASSPHRASE
import net.nosial.socialapp.platform.PickedFile
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.SavedAccountSlot
import net.nosial.socialapp.platform.keep
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors

private enum class AccessMode { Unlock, SignIn, Register, LinkDevice }

private class PendingQuestion(val asked: ServerQuestion) {
    val answer = CompletableDeferred<String?>()
}

@Composable
private fun QuestionDialog(pending: PendingQuestion) {
    val asked = pending.asked
    val refused = asked.refused
    val cancelLabel = if (asked.optional) "Skip" else "Cancel"
    val onDismiss: () -> Unit = { pending.answer.complete(null) }
    val onConfirm: (String) -> Unit = { pending.answer.complete(it) }
    when (asked.kind) {
        QuestionKind.Password -> TextPromptDialog(
            title = asked.label.ifBlank { "Account password" },
            message = "This account has a password. Enter it to sign in.",
            label = "Password",
            obscure = true,
            minLength = 1,
            confirmLabel = "Continue",
            dismissLabel = cancelLabel,
            error = if (refused) "That password is wrong." else null,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )
        QuestionKind.NewPassword -> TextPromptDialog(
            title = asked.label.ifBlank { "Choose an account password" },
            message = if (asked.optional) {
                "You can optionally protect this account with a password on new devices."
            } else {
                "This server requires one. You’ll enter it each time you sign in on a new device."
            },
            label = "Password",
            confirmFieldLabel = "Confirm password",
            obscure = true,
            minLength = 1,
            confirmLabel = "Continue",
            dismissLabel = cancelLabel,
            error = if (refused) "The server refused that password." else null,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )
        QuestionKind.Code -> TextPromptDialog(
            title = asked.label.ifBlank { "One-time code" },
            message = "Enter the code from your authenticator app.",
            label = "Code",
            minLength = 1,
            confirmLabel = "Continue",
            dismissLabel = cancelLabel,
            error = if (refused) "That code is wrong." else null,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )
        QuestionKind.Invitation -> TextPromptDialog(
            title = asked.label.ifBlank { "Invitation code" },
            message = "This server requires an invitation code to register.",
            label = "Invitation code",
            minLength = 1,
            confirmLabel = "Continue",
            dismissLabel = cancelLabel,
            error = if (refused) "That invitation code was refused." else null,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )
        QuestionKind.Document -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(asked.label.ifBlank { "Server document" }) },
            text = {
                Text(
                    "Confirm that you accept the server’s ${asked.label.ifBlank { "document" }} to continue.",
                    color = SocialColors.TextMuted,
                    fontSize = 13.sp,
                )
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(cancelLabel) } },
            confirmButton = { Button(onClick = { onConfirm("") }) { Text("Accept") } },
        )
        QuestionKind.ProfileField -> TextPromptDialog(
            title = asked.label.ifBlank { "Profile information" },
            message = if (asked.optional) "Optional profile detail requested by the server." else "Required by this server to finish registration.",
            label = asked.label.ifBlank { "Value" },
            minLength = 1,
            confirmLabel = "Continue",
            dismissLabel = cancelLabel,
            error = if (refused) "The server refused that value." else null,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )
        QuestionKind.Text -> TextPromptDialog(
            title = asked.label.ifBlank { "Server verification" },
            message = asked.detail.ifBlank { "Enter the verification response requested by the server." },
            label = asked.label.ifBlank { "Response" },
            minLength = 1,
            confirmLabel = "Continue",
            dismissLabel = cancelLabel,
            error = if (refused) "That response was refused." else null,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )
    }
}

@Composable
fun AccessScreen(
    backend: SocialBackend,
    session: DeviceSession,
    initialError: String?,
    openSaved: Boolean = true,
    store: AccountStore? = null,
    preferredSlotId: String? = null,
    startInSignIn: Boolean = false,
    onPickFile: suspend (String, (String) -> Unit) -> PickedFile? = { title, onError -> pickFile(title, onError) },
    onAuthenticated: (SocialAccount, String?) -> Unit,
    onSlotAuthenticated: ((SocialAccount, String?, DeviceSession, String?) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val accent = LocalAppUiSettings.current.accent

    var savedSlots by remember(store) { mutableStateOf(store?.listAccounts().orEmpty()) }
    var selectedSlotId by remember(store, preferredSlotId) {
        mutableStateOf(
            if (store == null) {
                null
            } else {
                preferredSlotId?.takeIf { id -> savedSlots.any { it.slotId == id } }
                    ?: store.activeSlotId()?.takeIf { id -> savedSlots.any { it.slotId == id } }
                    ?: savedSlots.firstOrNull()?.slotId
            },
        )
    }
    val selectedSlot: SavedAccountSlot? = savedSlots.firstOrNull { it.slotId == selectedSlotId }
    val activeSession: DeviceSession = remember(store, selectedSlotId, session) {
        if (store != null && selectedSlotId != null) store.sessionFor(selectedSlotId!!) else session
    }

    var singleHasSaved by remember(session) { mutableStateOf(session.exists()) }
    val hasSavedSession = if (store != null) savedSlots.isNotEmpty() else singleHasSaved
    val unlockNeedsPassphrase = remember(activeSession, savedSlots) { activeSession.needsPassphrase() }
    var mode by remember {
        mutableStateOf(if (!startInSignIn && hasSavedSession) AccessMode.Unlock else AccessMode.SignIn)
    }
    var rememberSession by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember(initialError) { mutableStateOf(initialError) }

    val unlockPass = remember { TextFieldState() }
    var keyBytes by remember { mutableStateOf<ByteArray?>(null) }
    var restoringBackup by remember { mutableStateOf(false) }
    var restoreError by remember { mutableStateOf<String?>(null) }
    var keyName by remember { mutableStateOf<String?>(null) }
    val signInPass = remember { TextFieldState() }

    var regAddress by remember { mutableStateOf("") }
    var linkDomain by remember { mutableStateOf("") }
    var pendingLink by remember { mutableStateOf<PendingLinkHandle?>(null) }
    var linkStatusText by remember { mutableStateOf("") }
    val regPass = remember { TextFieldState() }
    val regPassAgain = remember { TextFieldState() }
    var regNeedsPassphrase by remember(session) { mutableStateOf<Boolean?>(null) }
    val keyPass = remember { TextFieldState() }
    val keyPassAgain = remember { TextFieldState() }
    var pendingReg by remember { mutableStateOf<RegistrationResult?>(null) }
    var savedKeyCopy by remember { mutableStateOf(false) }
    var savedRecovery by remember { mutableStateOf(false) }

    var question by remember { mutableStateOf<PendingQuestion?>(null) }
    var cancelled by remember { mutableStateOf(false) }

    var showAdvanced by remember { mutableStateOf(false) }
    var dnsMocksPath by remember { mutableStateOf("") }
    var customDnsServer by remember { mutableStateOf("") }
    var selectedTransport by remember { mutableStateOf("auto") }
    var probeInfo by remember { mutableStateOf<ServerProbeInfo?>(null) }
    var inspectBytes by remember { mutableStateOf<ByteArray?>(null) }

    fun currentConnectionPrefs(slotId: String? = selectedSlotId): ConnectionPrefs {
        val base = if (store != null && slotId != null) store.prefsFor(slotId).toConnectionPrefs() else ConnectionPrefs()
        return base.copy(
            transport = if (selectedTransport != "auto") selectedTransport else base.transport,
            dnsServer = customDnsServer.trim().ifEmpty { base.dnsServer },
        )
    }

    fun showToast(msg: String) {
        scope.launch { snackbar.showSnackbar(msg) }
    }

    /** Asks the user what the server wants to know while signing in. */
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

    DisposableEffect(Unit) {
        onDispose {
            question?.answer?.complete(null)
            pendingLink?.let { handle ->
                CoroutineScope(Dispatchers.Default).launch { runCatching { handle.cancel() } }
            }
        }
    }

    fun finishAuth(account: SocialAccount, slotId: String?, slotSession: DeviceSession, notice: String?) {
        if (onSlotAuthenticated != null) {
            onSlotAuthenticated(account, slotId, slotSession, notice)
        } else {
            onAuthenticated(account, notice)
        }
    }

    /** Saves the session on this device, or returns why it isn't saved. */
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
                        runCatching { targetSession.syncIfRenewed(acct) }
                    }
                    if (store != null && slot != null) {
                        store.setActiveSlot(slot.slotId)
                    }
                    finishAuth(acct, slot?.slotId, targetSession, null)
                }
            } catch (e: Throwable) {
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

    LaunchedEffect(startInSignIn, preferredSlotId, hasSavedSession) {
        when {
            startInSignIn -> mode = AccessMode.SignIn
            !hasSavedSession && mode == AccessMode.Unlock -> mode = AccessMode.SignIn
            preferredSlotId != null && hasSavedSession -> mode = AccessMode.Unlock
        }
    }

    LaunchedEffect(activeSession, selectedSlotId, startInSignIn) {
        if (!startInSignIn && openSaved && hasSavedSession && !unlockNeedsPassphrase) doUnlock()
    }

    LaunchedEffect(mode, rememberSession) {
        if (mode == AccessMode.Register && regNeedsPassphrase == null) {
            regNeedsPassphrase = withContext(Dispatchers.Default) {
                if (store != null) {
                    val probe = store.sessionFor(".keychain-probe")
                    try {
                        probe.newKey() == null
                    } finally {
                        runCatching { probe.deleteKey() }
                    }
                } else {
                    !session.exists() && session.newKey() == null
                }
            }
        }
    }

    fun regReady() = !busy && regAddress.contains("@") && when {
        !rememberSession -> true
        regNeedsPassphrase == null -> false
        regNeedsPassphrase == false -> true
        else -> regPass.text.length >= MIN_PASSPHRASE && regPassAgain.matches(regPass)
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
                            runCatching { if (identity != null) acct.signOut() else acct.disconnect() }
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

    if (restoringBackup) {
        TextPromptDialog(
            title = "Restore backup",
            message = "Choose a .sbbackup to resume an active session or a SocialDesktop .sbxa to sign in with its account key.",
            label = "Backup passphrase",
            minLength = 1,
            confirmLabel = "Choose backup",
            obscure = true,
            busy = busy,
            error = restoreError,
            onDismiss = { restoringBackup = false },
            onConfirm = ::restoreBackup,
        )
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
                } else backend.signIn(
                    key = bytes,
                    password = password,
                    directory = targetDir,
                    dnsMocks = dnsMocksPath.trim(),
                    answer = ::ask,
                    prefs = currentConnectionPrefs(null),
                )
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

    LaunchedEffect(pendingLink) {
        val handle = pendingLink ?: return@LaunchedEffect
        val deadlineMs = handle.createdAtMs + 5L * 60L * 1000L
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
                                runCatching { acct.disconnect() }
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
                    return@LaunchedEffect
                }
            }.onFailure { e ->
                if (pendingLink === handle) {
                    pendingLink = null
                    error = e.message ?: "Device linking failed."
                }
                return@LaunchedEffect
            }
            delay(2_000)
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

    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = accent.copy(alpha = 0.22f),
                    modifier = Modifier.size(64.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Forum,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("SocialApp", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Connect to your Socialbox server",
                    color = SocialColors.TextMuted,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(22.dp))

                val modes = buildList {
                    if (hasSavedSession) add(AccessMode.Unlock to if (unlockNeedsPassphrase) "Unlock" else "Saved")
                    add(AccessMode.SignIn to "Sign in")
                    add(AccessMode.LinkDevice to "Link")
                    add(AccessMode.Register to "Create account")
                }
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { idx, (m, label) ->
                        SegmentedButton(
                            selected = mode == m,
                            onClick = {
                                if (!busy) {
                                    mode = m
                                    error = null
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
                            icon = {},
                        ) {
                            Text(label, maxLines = 1)
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                Card(
                    colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        when (mode) {
                            AccessMode.Unlock -> {
                                Text(
                                    if (savedSlots.size > 1) "Saved accounts" else "Saved session",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp,
                                )
                                if (store != null && savedSlots.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        for (slot in savedSlots) {
                                            val isSelected = slot.slotId == selectedSlotId
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (isSelected) SocialColors.SurfaceBg else Color.Transparent,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                ListItem(
                                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                                    leadingContent = { Avatar(slot.address, size = 32.dp, isSelf = isSelected) },
                                                    headlineContent = { Text(slot.address, fontWeight = FontWeight.Medium) },
                                                    supportingContent = {
                                                        Text(
                                                            when {
                                                                slot.legacy -> "Will migrate to isolated storage on unlock"
                                                                slot.needsPassphrase -> "Passphrase required"
                                                                else -> "Protected by device keychain"
                                                            },
                                                            color = SocialColors.TextMuted,
                                                            fontSize = 12.sp,
                                                        )
                                                    },
                                                    trailingContent = {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            if (isSelected) {
                                                                Icon(Icons.Outlined.Check, null, tint = SocialColors.Verified)
                                                            }
                                                            IconButton(
                                                                enabled = !busy,
                                                                onClick = {
                                                                    runCatching { store.forgetAccount(slot.slotId, eraseLocalData = false) }
                                                                        .onSuccess {
                                                                            val remaining = store.listAccounts()
                                                                            savedSlots = remaining
                                                                            selectedSlotId = remaining.firstOrNull()?.slotId
                                                                            unlockPass.clearText()
                                                                            error = null
                                                                            if (remaining.isEmpty()) mode = AccessMode.SignIn
                                                                            showToast("Removed ${slot.address}")
                                                                        }
                                                                        .onFailure { error = "Could not remove the saved session." }
                                                                },
                                                            ) {
                                                                Icon(Icons.Outlined.DeleteOutline, "Forget ${slot.address}", tint = SocialColors.Danger)
                                                            }
                                                        }
                                                    },
                                                    modifier = Modifier.clickable(enabled = !busy) {
                                                        selectedSlotId = slot.slotId
                                                        unlockPass.clearText()
                                                        error = null
                                                    },
                                                )
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = SocialColors.Divider)
                                }
                                Text(
                                    when {
                                        unlockNeedsPassphrase -> "Enter your device passphrase to open your account."
                                        busy -> "Opening your account…"
                                        else -> "Your account is saved on this device."
                                    },
                                    color = SocialColors.TextMuted,
                                    fontSize = 13.sp,
                                )
                                if (unlockNeedsPassphrase) {
                                    PassphraseField(
                                        state = unlockPass,
                                        label = "Device passphrase",
                                        enabled = !busy,
                                        onDone = ::doUnlock,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TextButton(
                                        enabled = !busy,
                                        onClick = {
                                            runCatching {
                                                val slot = selectedSlot
                                                if (store != null && slot != null) {
                                                    store.forgetAccount(slot.slotId, eraseLocalData = false)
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
                                                    showToast("Removed saved session")
                                                }
                                                .onFailure { error = "Could not remove the saved session." }
                                        },
                                    ) {
                                        Text("Forget session", color = SocialColors.Danger)
                                    }
                                    Button(
                                        enabled = !busy && (!unlockNeedsPassphrase || unlockPass.text.isNotEmpty()),
                                        onClick = { doUnlock() },
                                        modifier = Modifier.testTag("unlock_submit_button"),
                                    ) {
                                        if (busy) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            Spacer(Modifier.width(8.dp))
                                        } else {
                                            Icon(Icons.Outlined.LockOpen, null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                        }
                                        Text(if (unlockNeedsPassphrase) "Unlock" else "Open")
                                    }
                                }
                                if (!error.isNullOrBlank()) {
                                    OutlinedButton(
                                        enabled = !busy && (!unlockNeedsPassphrase || unlockPass.text.isNotEmpty()),
                                        onClick = { doOpenOffline() },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("Open offline history")
                                    }
                                }
                            }

                            AccessMode.SignIn -> {
                                Text("Sign in with identity file", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                OutlinedButton(
                                    enabled = !busy,
                                    onClick = {
                                        scope.launch {
                                            val picked = onPickFile("Select .sbkey identity file") { error = it }
                                            if (picked != null) {
                                                keyBytes = picked.bytes
                                                keyName = picked.name
                                                error = null
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Outlined.FolderOpen, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(keyName ?: "Choose .sbkey file")
                                }
                                PassphraseField(
                                    state = signInPass,
                                    label = "File passphrase (if it has one)",
                                    enabled = !busy,
                                    onDone = ::doSignIn,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .toggleable(
                                            value = rememberSession,
                                            enabled = !busy,
                                            role = Role.Checkbox,
                                            onValueChange = { rememberSession = it },
                                        )
                                        .padding(vertical = 4.dp),
                                ) {
                                    Checkbox(checked = rememberSession, onCheckedChange = null, enabled = !busy)
                                    Spacer(Modifier.width(10.dp))
                                    Text("Remember this account on this device", fontSize = 14.sp)
                                }
                                Button(
                                    enabled = !busy && keyBytes != null,
                                    onClick = { doSignIn() },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (busy) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text("Sign in")
                                }
                                TextButton(
                                    enabled = !busy,
                                    onClick = { restoreError = null; restoringBackup = true },
                                ) { Text("Restore backup") }
                            }

                            AccessMode.Register -> {
                                val reg = pendingReg
                                if (reg == null) {
                                    Text("Create a Socialbox account", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                    OutlinedTextField(
                                        value = regAddress,
                                        enabled = !busy,
                                        onValueChange = {
                                            regAddress = it
                                            probeInfo = null
                                        },
                                        label = { Text("Address") },
                                        placeholder = { Text("name@server") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    OutlinedButton(
                                        enabled = !busy && regAddress.trim().isNotEmpty(),
                                        onClick = { doProbeServer() },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) { Text("Check server") }
                                    probeInfo?.let { info ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = SocialColors.SurfaceBg,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    "${info.domain} · Protocol ${info.protocol}",
                                                    fontWeight = FontWeight.Medium,
                                                    fontSize = 13.sp,
                                                )
                                                val regState = when {
                                                    info.accountExists -> "Address is already taken"
                                                    info.registrationOpen -> "Registration is open"
                                                    info.registrationInvitation -> "Invitation code required"
                                                    else -> "Registration is closed"
                                                }
                                                Text(regState, color = SocialColors.TextSecondary, fontSize = 12.sp)
                                                if (info.capabilities.isNotEmpty()) {
                                                    Text(
                                                        "Capabilities: ${info.capabilities.joinToString(", ")}",
                                                        color = SocialColors.TextMuted,
                                                        fontSize = 12.sp,
                                                    )
                                                }
                                                if (info.firstContact) {
                                                    Text("First contact with this server (host keys will be pinned).", color = SocialColors.TextMuted, fontSize = 12.sp)
                                                }
                                            }
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .toggleable(
                                                value = rememberSession,
                                                enabled = !busy,
                                                role = Role.Checkbox,
                                                onValueChange = { rememberSession = it },
                                            )
                                            .padding(vertical = 4.dp),
                                    ) {
                                        Checkbox(checked = rememberSession, onCheckedChange = null, enabled = !busy)
                                        Spacer(Modifier.width(10.dp))
                                        Text("Remember this account on this device", fontSize = 14.sp)
                                    }
                                    if (rememberSession && regNeedsPassphrase == true) {
                                        Text(
                                            "This device has no system keychain, so a passphrase protects your account on it. The app asks for it each time it opens.",
                                            color = SocialColors.TextMuted,
                                            fontSize = 13.sp,
                                        )
                                        NewPassphraseFields(
                                            state = regPass,
                                            confirmation = regPassAgain,
                                            label = "Device passphrase ($MIN_PASSPHRASE+ characters)",
                                            enabled = !busy,
                                            onDone = ::doPrepareRegistration,
                                        )
                                    }
                                    Button(
                                        enabled = regReady(),
                                        onClick = { doPrepareRegistration() },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        if (busy) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        Text("Continue")
                                    }
                                } else {
                                    Text("Save your recovery code & key", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                    Text(
                                        "Keep this recovery code and .sbkey file safe. You need them to recover or move your account.",
                                        color = SocialColors.TextMuted,
                                        fontSize = 13.sp,
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = SocialColors.SurfaceBg,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        SelectionContainer {
                                            Text(
                                                text = reg.recovery,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 13.sp,
                                                modifier = Modifier.padding(12.dp),
                                            )
                                        }
                                    }
                                    NewPassphraseFields(
                                        state = keyPass,
                                        confirmation = keyPassAgain,
                                        label = "Key file passphrase (optional)",
                                        enabled = !busy,
                                    )
                                    Text(
                                        "Without a passphrase, anyone who has the file can use your account.",
                                        color = SocialColors.TextMuted,
                                        fontSize = 13.sp,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(reg.recovery))
                                                showToast("Recovery code copied")
                                            },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Copy")
                                        }
                                        OutlinedButton(
                                            enabled = !busy && keyPassAgain.matches(keyPass),
                                            onClick = {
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
                                                            showToast("Saved key to $path")
                                                        }
                                                    } catch (_: Exception) {
                                                        error = "Could not save the identity key. Choose another location."
                                                    } finally {
                                                        busy = false
                                                    }
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(Icons.Outlined.Download, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (savedKeyCopy) "Saved" else "Save .sbkey")
                                        }
                                    }
                                    if (!savedKeyCopy) {
                                        Text(
                                            "Save the key file, or confirm that you kept the recovery code. Without either, the account is lost once you sign out.",
                                            color = SocialColors.TextMuted,
                                            fontSize = 13.sp,
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .toggleable(
                                                    value = savedRecovery,
                                                    enabled = !busy,
                                                    role = Role.Checkbox,
                                                    onValueChange = { savedRecovery = it },
                                                )
                                                .padding(vertical = 8.dp)
                                                .testTag("recovery_saved"),
                                        ) {
                                            Checkbox(checked = savedRecovery, onCheckedChange = null, enabled = !busy)
                                            Spacer(Modifier.width(10.dp))
                                            Text("I’ve kept the recovery code", fontSize = 14.sp)
                                        }
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        TextButton(
                                            enabled = !busy,
                                            onClick = { pendingReg = null },
                                        ) {
                                            Text("Back")
                                        }
                                        Button(
                                            enabled = !busy && (savedKeyCopy || savedRecovery) && keyPassAgain.matches(keyPass),
                                            onClick = { doCompleteRegistration() },
                                        ) {
                                            if (busy) {
                                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                                Spacer(Modifier.width(8.dp))
                                            }
                                            Text("Complete registration")
                                        }
                                    }
                                }
                            }

                            AccessMode.LinkDevice -> {
                                val active = pendingLink
                                if (active == null) {
                                    Text("Link from an existing device", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                    Text(
                                        "Enter your server domain to generate a link code and safety code, then approve it from an already signed-in device.",
                                        color = SocialColors.TextMuted,
                                        fontSize = 13.sp,
                                    )
                                    OutlinedTextField(
                                        value = linkDomain,
                                        enabled = !busy,
                                        onValueChange = { linkDomain = it; error = null },
                                        label = { Text("Server domain") },
                                        placeholder = { Text("nosial.net") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("link_domain_field"),
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .toggleable(
                                                value = rememberSession,
                                                enabled = !busy,
                                                role = Role.Checkbox,
                                                onValueChange = { rememberSession = it },
                                            )
                                            .padding(vertical = 4.dp),
                                    ) {
                                        Checkbox(checked = rememberSession, onCheckedChange = null, enabled = !busy)
                                        Spacer(Modifier.width(10.dp))
                                        Text("Remember this account on this device", fontSize = 14.sp)
                                    }
                                    Button(
                                        enabled = !busy && linkDomain.trim().isNotEmpty(),
                                        onClick = { doStartDeviceLink() },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        if (busy) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        Text("Generate link code")
                                    }
                                } else {
                                    Text("Approve on your existing device", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                    Text(
                                        "Paste the link code into More › Settings › Device linking on your existing device and verify both devices show the same safety code.",
                                        color = SocialColors.TextMuted,
                                        fontSize = 13.sp,
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = SocialColors.SurfaceBg,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("Safety code", color = SocialColors.TextMuted, fontSize = 12.sp)
                                            SelectionContainer {
                                                Text(
                                                    active.safetyCode,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 17.sp,
                                                    modifier = Modifier.testTag("new_device_safety_code"),
                                                )
                                            }
                                            HorizontalDivider(color = SocialColors.Divider)
                                            Text("Link code", color = SocialColors.TextMuted, fontSize = 12.sp)
                                            SelectionContainer {
                                                Text(
                                                    active.code,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 12.sp,
                                                    modifier = Modifier.testTag("new_device_link_code"),
                                                )
                                            }
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Text(linkStatusText.ifBlank { "Waiting for approval…" }, color = SocialColors.TextMuted, fontSize = 12.5.sp)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(active.code))
                                                showToast("Copied link code")
                                            },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Copy code")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    pendingLink = null
                                                    active.cancel()
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("Cancel", color = SocialColors.Danger)
                                        }
                                    }
                                }
                            }
                        }

                        if (!error.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SocialColors.Danger.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = error!!,
                                    color = SocialColors.Danger,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                val picked = pickFile("Open Socialbox file (.sbmail, .sbchat, .sbpost)", ::showToast)
                                if (picked != null) inspectBytes = picked.bytes
                            }
                        },
                    ) {
                        Icon(Icons.Outlined.Description, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Inspect Socialbox file")
                    }
                    TextButton(onClick = { showAdvanced = !showAdvanced }) {
                        Icon(Icons.Outlined.Dns, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (showAdvanced) "Hide DNS" else "DNS overrides")
                    }
                }

                if (showAdvanced) {
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = customDnsServer,
                            onValueChange = { customDnsServer = it },
                            label = { Text("Custom DNS server (optional)") },
                            placeholder = { Text("1.1.1.1") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = dnsMocksPath,
                            onValueChange = { dnsMocksPath = it },
                            label = { Text("Test DNS overrides file (optional)") },
                            placeholder = { Text("/path/to/dns-mocks.txt") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    question?.let { pending ->
        key(pending) { QuestionDialog(pending) }
    }

    PortableFileInspectorHost(
        pendingBytes = inspectBytes,
        account = null,
        backend = backend,
        onDone = { inspectBytes = null },
    )
}
