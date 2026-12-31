package net.nosial.socialapp.ui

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
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.QuestionKind
import net.nosial.socialapp.model.RegistrationResult
import net.nosial.socialapp.model.ServerQuestion
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.KeepResult
import net.nosial.socialapp.platform.MIN_PASSPHRASE
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.keep
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors

private enum class AccessMode { Unlock, SignIn, Register }

private class PendingQuestion(val asked: ServerQuestion) {
    val answer = CompletableDeferred<String?>()
}

@Composable
private fun QuestionDialog(pending: PendingQuestion) {
    val refused = pending.asked.refused
    val onDismiss: () -> Unit = { pending.answer.complete(null) }
    val onConfirm: (String) -> Unit = { pending.answer.complete(it) }
    when (pending.asked.kind) {
        QuestionKind.Password -> TextPromptDialog(
            title = "Account password",
            message = "This account has a password. Enter it to sign in.",
            label = "Password",
            obscure = true,
            minLength = 1,
            confirmLabel = "Continue",
            error = if (refused) "That password is wrong." else null,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )
        QuestionKind.NewPassword -> TextPromptDialog(
            title = "Choose an account password",
            message = "This server requires one. You’ll enter it each time you sign in on a new device.",
            label = "Password",
            confirmFieldLabel = "Confirm password",
            obscure = true,
            minLength = 1,
            confirmLabel = "Continue",
            error = if (refused) "The server refused that password." else null,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )
        QuestionKind.Code -> TextPromptDialog(
            title = "One-time code",
            message = "Enter the code from your authenticator app.",
            label = "Code",
            minLength = 1,
            confirmLabel = "Continue",
            error = if (refused) "That code is wrong." else null,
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
    onAuthenticated: (SocialAccount, String?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val accent = LocalAppUiSettings.current.accent

    var hasSavedSession by remember(session) { mutableStateOf(session.exists()) }
    val unlockNeedsPassphrase = remember(session) { session.needsPassphrase() }
    var mode by remember { mutableStateOf(if (hasSavedSession) AccessMode.Unlock else AccessMode.SignIn) }
    var busy by remember { mutableStateOf(false) }
    var error by remember(initialError) { mutableStateOf(initialError) }

    val unlockPass = remember { TextFieldState() }
    var keyBytes by remember { mutableStateOf<ByteArray?>(null) }
    var keyName by remember { mutableStateOf<String?>(null) }
    val signInPass = remember { TextFieldState() }

    var regAddress by remember { mutableStateOf("") }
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
    var inspectBytes by remember { mutableStateOf<ByteArray?>(null) }

    fun showToast(msg: String) {
        scope.launch { snackbar.showSnackbar(msg) }
    }

    /** Asks the user what the server wants to know while signing in. */
    suspend fun ask(asked: ServerQuestion): String? {
        val pending = PendingQuestion(asked)
        question = pending
        try {
            return pending.answer.await().also { cancelled = it == null }
        } finally {
            question = null
        }
    }

    DisposableEffect(Unit) {
        onDispose { question?.answer?.complete(null) }
    }

    /** Saves the session on this device, or returns why it isn't saved. */
    suspend fun saveNewSession(account: SocialAccount, passphrase: String): String? {
        val hint = "Use More › Settings to save it."
        if (session.exists()) return "Another saved session was kept, so this sign-in isn’t saved. $hint"
        val kept = runCatching { session.keep(account, passphrase) }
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
                val typed = session.needsPassphrase()
                val (bytes, secret) = withContext(Dispatchers.Default) {
                    session.read() to if (typed) unlockPass.text.toString() else session.savedKey()
                }
                val acct = backend.resumeSession(
                    bytes = bytes,
                    password = secret,
                    directory = PlatformEnv.appDataDir(),
                    dnsMocks = dnsMocksPath.trim(),
                )
                session.markUnlocked(bytes, secret)
                withContext(Dispatchers.Default) {
                    runCatching { session.syncIfRenewed(acct) }
                }
                onAuthenticated(acct, null)
            } catch (e: Throwable) {
                error = e.message ?: "Could not open the saved session."
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(session) {
        if (openSaved && hasSavedSession && !unlockNeedsPassphrase) doUnlock()
    }

    LaunchedEffect(mode) {
        if (mode == AccessMode.Register && regNeedsPassphrase == null) {
            regNeedsPassphrase = withContext(Dispatchers.Default) { !session.exists() && session.newKey() == null }
        }
    }

    fun regReady() = !busy && regAddress.contains("@") && when (regNeedsPassphrase) {
        null -> false
        false -> true
        true -> regPass.text.length >= MIN_PASSPHRASE && regPassAgain.matches(regPass)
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
                val acct = backend.signIn(
                    key = bytes,
                    password = password,
                    directory = PlatformEnv.appDataDir(),
                    dnsMocks = dnsMocksPath.trim(),
                    answer = ::ask,
                )
                onAuthenticated(acct, saveNewSession(acct, password))
            } catch (e: Throwable) {
                error = if (cancelled) "Sign-in was cancelled." else e.message ?: "Sign-in failed."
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
                val res = backend.prepareRegistration(
                    address = regAddress.trim(),
                    directory = PlatformEnv.appDataDir(),
                    dnsMocks = dnsMocksPath.trim(),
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
                val acct = backend.completeRegistration(
                    key = reg.key,
                    recovery = reg.recovery,
                    directory = PlatformEnv.appDataDir(),
                    dnsMocks = dnsMocksPath.trim(),
                    answer = ::ask,
                )
                onAuthenticated(acct, saveNewSession(acct, regPass.text.toString()))
            } catch (e: Throwable) {
                error = if (cancelled) "Registration was cancelled." else e.message ?: "Registration failed."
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
                                Text("Saved session", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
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
                                            runCatching { session.forget() }
                                                .onSuccess {
                                                    hasSavedSession = false
                                                    unlockPass.clearText()
                                                    error = null
                                                    mode = AccessMode.SignIn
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
                            }

                            AccessMode.SignIn -> {
                                Text("Sign in with identity file", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                OutlinedButton(
                                    enabled = !busy,
                                    onClick = {
                                        scope.launch {
                                            val picked = pickFile("Select .sbkey identity file") { error = it }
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
                            }

                            AccessMode.Register -> {
                                val reg = pendingReg
                                if (reg == null) {
                                    Text("Create a Socialbox account", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                    OutlinedTextField(
                                        value = regAddress,
                                        enabled = !busy,
                                        onValueChange = { regAddress = it },
                                        label = { Text("Address") },
                                        placeholder = { Text("name@server") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    if (regNeedsPassphrase == true) {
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
                    OutlinedTextField(
                        value = dnsMocksPath,
                        onValueChange = { dnsMocksPath = it },
                        label = { Text("DNS overrides file path (optional)") },
                        placeholder = { Text("/path/to/dns-mocks.txt") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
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
