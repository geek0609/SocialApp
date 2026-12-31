package org.socialbox.socialapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.socialbox.socialapp.model.RegistrationResult
import org.socialbox.socialapp.model.SocialAccount
import org.socialbox.socialapp.model.SocialBackend
import org.socialbox.socialapp.platform.PlatformEnv
import org.socialbox.socialapp.theme.LocalAppUiSettings
import org.socialbox.socialapp.theme.SocialColors

private enum class AccessMode { Unlock, SignIn, Register }

@Composable
fun AccessScreen(
    backend: SocialBackend,
    checkSavedSession: Boolean = true,
    onAuthenticated: (SocialAccount) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val accent = LocalAppUiSettings.current.accent

    var hasSavedSession by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(AccessMode.SignIn) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    var unlockPass by remember { mutableStateOf("") }
    var keyBytes by remember { mutableStateOf<ByteArray?>(null) }
    var keyName by remember { mutableStateOf<String?>(null) }
    var signInPass by remember { mutableStateOf("") }

    var regAddress by remember { mutableStateOf("") }
    var regPass by remember { mutableStateOf("") }
    var pendingReg by remember { mutableStateOf<RegistrationResult?>(null) }
    var savedKeyCopy by remember { mutableStateOf(false) }

    var showAdvanced by remember { mutableStateOf(false) }
    var dnsMocksPath by remember { mutableStateOf("") }
    var inspectBytes by remember { mutableStateOf<ByteArray?>(null) }

    LaunchedEffect(checkSavedSession) {
        if (checkSavedSession && PlatformEnv.hasSavedSession()) {
            hasSavedSession = true
            mode = AccessMode.Unlock
        }
    }

    fun showToast(msg: String) {
        scope.launch { snackbar.showSnackbar(msg) }
    }

    fun doUnlock() {
        if (busy) return
        scope.launch {
            busy = true
            error = null
            try {
                val bytes = PlatformEnv.readSavedSession()
                    ?: error("Saved session missing.")
                val acct = backend.resumeSession(
                    bytes = bytes,
                    password = unlockPass,
                    directory = PlatformEnv.appDataDir(),
                    dnsMocks = dnsMocksPath.trim(),
                )
                onAuthenticated(acct)
            } catch (e: Throwable) {
                error = e.message ?: "Could not unlock saved session."
            } finally {
                busy = false
            }
        }
    }

    fun doSignIn() {
        val bytes = keyBytes
        if (busy || bytes == null) return
        scope.launch {
            busy = true
            error = null
            try {
                val acct = backend.signIn(
                    key = bytes,
                    password = signInPass,
                    directory = PlatformEnv.appDataDir(),
                    dnsMocks = dnsMocksPath.trim(),
                )
                if (signInPass.length >= 12) {
                    runCatching {
                        val sealed = acct.saveSession(signInPass)
                        PlatformEnv.writeSavedSession(sealed)
                    }
                }
                onAuthenticated(acct)
            } catch (e: Throwable) {
                error = e.message ?: "Sign-in failed."
            } finally {
                busy = false
            }
        }
    }

    fun doPrepareRegistration() {
        if (busy) return
        scope.launch {
            busy = true
            error = null
            try {
                val res = backend.prepareRegistration(
                    address = regAddress.trim(),
                    password = regPass,
                    directory = PlatformEnv.appDataDir(),
                    dnsMocks = dnsMocksPath.trim(),
                )
                pendingReg = res
                savedKeyCopy = false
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
            try {
                val acct = backend.completeRegistration(
                    key = reg.key,
                    password = regPass,
                    recovery = reg.recovery,
                    directory = PlatformEnv.appDataDir(),
                    dnsMocks = dnsMocksPath.trim(),
                )
                runCatching {
                    val sealed = acct.saveSession(regPass)
                    PlatformEnv.writeSavedSession(sealed)
                }
                onAuthenticated(acct)
            } catch (e: Throwable) {
                error = e.message ?: "Registration failed."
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
                    if (hasSavedSession) add(AccessMode.Unlock to "Unlock")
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
                                Text("Saved device session", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                Text(
                                    "Enter your device passphrase to reconnect without re-importing your identity key.",
                                    color = SocialColors.TextMuted,
                                    fontSize = 13.sp,
                                )
                                OutlinedTextField(
                                    value = unlockPass,
                                    onValueChange = { unlockPass = it },
                                    label = { Text("Device passphrase") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { doUnlock() }),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TextButton(
                                        enabled = !busy,
                                        onClick = {
                                            PlatformEnv.deleteSavedSession()
                                            hasSavedSession = false
                                            mode = AccessMode.SignIn
                                            showToast("Removed saved session")
                                        },
                                    ) {
                                        Text("Forget session", color = SocialColors.Danger)
                                    }
                                    Button(
                                        enabled = !busy && unlockPass.isNotEmpty(),
                                        onClick = { doUnlock() },
                                    ) {
                                        if (busy) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            Spacer(Modifier.width(8.dp))
                                        } else {
                                            Icon(Icons.Outlined.LockOpen, null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                        }
                                        Text("Unlock")
                                    }
                                }
                            }

                            AccessMode.SignIn -> {
                                Text("Sign in with identity file", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                OutlinedButton(
                                    enabled = !busy,
                                    onClick = {
                                        scope.launch {
                                            val picked = PlatformEnv.pickFile("Select .sbkey identity file")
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
                                OutlinedTextField(
                                    value = signInPass,
                                    onValueChange = { signInPass = it },
                                    label = { Text("Passphrase") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { doSignIn() }),
                                    modifier = Modifier.fillMaxWidth(),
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
                                        onValueChange = { regAddress = it },
                                        label = { Text("Address") },
                                        placeholder = { Text("name@server") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    OutlinedTextField(
                                        value = regPass,
                                        onValueChange = { regPass = it },
                                        label = { Text("Passphrase (12+ characters)") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(onDone = { doPrepareRegistration() }),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Button(
                                        enabled = !busy && regAddress.contains("@") && regPass.length >= 12,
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
                                            onClick = {
                                                scope.launch {
                                                    val safe = regAddress.trim().replace(Regex("[^a-zA-Z0-9._@-]"), "_")
                                                    val path = PlatformEnv.saveFile("$safe.sbkey", reg.key)
                                                    if (path != null) {
                                                        savedKeyCopy = true
                                                        showToast("Saved key to $path")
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
                                            enabled = !busy,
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
                                val picked = PlatformEnv.pickFile("Open Socialbox file (.sbmail, .sbchat, .sbpost)")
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

    PortableFileInspectorHost(
        pendingBytes = inspectBytes,
        account = null,
        backend = backend,
        onDone = { inspectBytes = null },
        onError = { showToast(it) },
    )
}
