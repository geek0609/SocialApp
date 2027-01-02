package net.nosial.socialapp.ui.settings

import net.nosial.socialapp.ui.common.NewPassphraseFields
import net.nosial.socialapp.ui.common.PassphraseField
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.formatBytes
import net.nosial.socialapp.ui.common.matches

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.*
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccountSecuritySettings(
    account: SocialAccount,
    prefs: AccountPrefs,
    onPrefsChange: ((AccountPrefs) -> Unit)?,
    onToast: (String) -> Unit,
) = key(account) {
    val scope = rememberCoroutineScope()
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var serverExpanded by rememberSaveable { mutableStateOf(false) }
    var connectionExpanded by rememberSaveable { mutableStateOf(false) }
    var securityExpanded by rememberSaveable { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }

    var details by remember(revision) { mutableStateOf<ServerDetails?>(null) }
    var usage by remember(revision) { mutableStateOf<List<StorageUsage>>(emptyList()) }
    var loadError by remember(revision) { mutableStateOf<String?>(null) }

    var viewingDoc by remember { mutableStateOf<ServerDoc?>(null) }
    var docError by remember { mutableStateOf<String?>(null) }

    var showSetPassword by remember { mutableStateOf(false) }
    var showChangePassword by remember { mutableStateOf(false) }
    var showRemovePassword by remember { mutableStateOf(false) }
    var showEnableOtp by remember { mutableStateOf(false) }
    var otpSecret by remember { mutableStateOf<String?>(null) }
    var showDisableOtp by remember { mutableStateOf(false) }
    var showScheduleErase by remember { mutableStateOf(false) }
    var dnsInput by remember(prefs.dnsServer) { mutableStateOf(prefs.dnsServer) }

    LaunchedEffect(revision, serverExpanded, securityExpanded) {
        if (!serverExpanded && !securityExpanded) return@LaunchedEffect
        loadError = null
        attempt { account.security.serverDetails() }
            .onSuccess { details = it }
            .onFailure { loadError = it.message ?: "Could not load server information." }
        attempt { account.security.storageUsage() }
            .onSuccess { usage = it }
    }

    // 1. Server information, capabilities, storage usage, documents & host key trust
    Card(colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg), modifier = Modifier.fillMaxWidth()) {
        ListItem(
            modifier = Modifier.clickable { serverExpanded = !serverExpanded },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(Icons.Outlined.Dns, null) },
            headlineContent = { Text("Server & capabilities") },
            supportingContent = { Text("Status, documents, quotas and host trust", color = SocialColors.TextMuted) },
            trailingContent = { Text(if (serverExpanded) "Hide" else "Show") },
        )
        if (serverExpanded) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Server status", fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { revision++ }) {
                        Icon(Icons.Outlined.Refresh, "Refresh server info")
                    }
                }
                val info = details
                when {
                    loadError != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(loadError.orEmpty(), color = SocialColors.Danger, fontSize = 13.sp)
                        OutlinedButton(onClick = { revision++ }) { Text("Retry") }
                    }
                    info == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    else -> {
                        Text(
                            "${info.domain} · Protocol ${info.protocol} · ${info.activeTransport} · " +
                                if (info.connected) "Connected" else "Reconnecting",
                            color = if (info.connected) SocialColors.Verified else SocialColors.TextSecondary,
                            fontSize = 13.sp,
                        )
                        if (info.capabilities.isNotEmpty()) {
                            Text("Capabilities", color = SocialColors.TextMuted, fontSize = 12.sp)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (cap in info.capabilities) {
                                    AssistChip(onClick = {}, label = { Text(cap, fontSize = 12.sp) })
                                }
                            }
                        }
                        if (info.hostKeyChanges.isNotEmpty()) {
                            HorizontalDivider(color = SocialColors.Divider)
                            for (change in info.hostKeyChanges) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = SocialColors.Danger.copy(alpha = 0.14f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            "Host key changed for ${change.domain}",
                                            color = SocialColors.Danger,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                        )
                                        Text(
                                            "Pinned: ${change.pinnedCount}, published: ${change.publishedCount}" +
                                                if (change.expired) " (previous keys expired)" else "",
                                            color = SocialColors.TextSecondary,
                                            fontSize = 12.sp,
                                        )
                                        OutlinedButton(onClick = {
                                            scope.launch {
                                                attempt { account.security.acceptHostKeyChange(change.domain) }
                                                    .onSuccess {
                                                        onToast("Accepted updated host keys for ${change.domain}")
                                                        revision++
                                                    }
                                                    .onFailure { e -> onToast(e.message ?: "Could not accept host keys.") }
                                            }
                                        }) { Text("Accept updated keys") }
                                    }
                                }
                            }
                        }
                        if (usage.isNotEmpty()) {
                            HorizontalDivider(color = SocialColors.Divider)
                            Text("Server quotas", color = SocialColors.TextMuted, fontSize = 12.sp)
                            for (entry in usage) {
                                val limitLabel = if (entry.bytesLimit > 0) " / ${formatBytes(entry.bytesLimit)}" else ""
                                Row(Modifier.fillMaxWidth()) {
                                    Text(entry.scope, modifier = Modifier.weight(1f), fontSize = 13.sp)
                                    Text("${formatBytes(entry.bytes)}$limitLabel", color = SocialColors.TextMuted, fontSize = 13.sp)
                                }
                            }
                        }
                        HorizontalDivider(color = SocialColors.Divider)
                        Text("Server documents", color = SocialColors.TextMuted, fontSize = 12.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for ((label, kind) in listOf(
                                "Terms" to "terms",
                                "Privacy" to "privacy",
                                "Guidelines" to "guidelines",
                            )) {
                                OutlinedButton(onClick = {
                                    scope.launch {
                                        docError = null
                                        attempt { account.security.serverDocument(kind) }
                                            .onSuccess { viewingDoc = it }
                                            .onFailure { e -> docError = e.message ?: "Document unavailable." }
                                    }
                                }) { Text(label) }
                            }
                        }
                        docError?.let { Text(it, color = SocialColors.Danger, fontSize = 12.sp) }
                    }
                }
            }
        }
    }

    // 2. Connection preferences (separate from test DNS overrides)
    if (onPrefsChange != null) {
        Card(colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg), modifier = Modifier.fillMaxWidth()) {
            ListItem(
                modifier = Modifier.clickable { connectionExpanded = !connectionExpanded },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Tune, null) },
                headlineContent = { Text("Connection preferences") },
                supportingContent = {
                    Text(
                        "Transport: ${prefs.transport.uppercase()} · Timeout: ${prefs.timeoutSecs}s",
                        color = SocialColors.TextMuted,
                    )
                },
                trailingContent = { Text(if (connectionExpanded) "Hide" else "Show") },
            )
            if (connectionExpanded) {
                Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Preferred transport (applied on reconnect)", color = SocialColors.TextMuted, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((label, value) in listOf(
                            "Auto" to "auto",
                            "TCP" to "tcp",
                            "WebSocket" to "ws",
                            "HTTP" to "http",
                            "HTTP/3" to "h3",
                        )) {
                            FilterChip(
                                selected = prefs.transport == value,
                                onClick = {
                                    onPrefsChange(prefs.copy(transport = value))
                                    onToast("Transport preference set to $label")
                                },
                                label = { Text(label) },
                            )
                        }
                    }
                    Text("Request timeout", color = SocialColors.TextMuted, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (secs in listOf(15, 30, 60)) {
                            FilterChip(
                                selected = prefs.timeoutSecs == secs,
                                onClick = { onPrefsChange(prefs.copy(timeoutSecs = secs)) },
                                label = { Text("${secs}s") },
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = prefs.proxyRemote,
                                role = Role.Switch,
                                onValueChange = { enabled ->
                                    account.security.setProxyRemote(enabled)
                                    onPrefsChange(prefs.copy(proxyRemote = enabled))
                                    onToast(if (enabled) "Remote connections routed via home server" else "Direct remote connections enabled")
                                },
                            )
                            .padding(vertical = 4.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Proxy remote servers", fontWeight = FontWeight.Medium)
                            Text("Route other domains through your home server when available", color = SocialColors.TextMuted, fontSize = 12.sp)
                        }
                        Switch(checked = prefs.proxyRemote, onCheckedChange = null)
                    }
                    OutlinedTextField(
                        value = dnsInput,
                        onValueChange = { dnsInput = it },
                        label = { Text("Custom DNS server (optional)") },
                        placeholder = { Text("e.g. 1.1.1.1 or 9.9.9.9") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(onClick = {
                        onPrefsChange(prefs.copy(dnsServer = dnsInput.trim()))
                        onToast("Saved DNS preference")
                    }) { Text("Save DNS server") }
                }
            }
        }
    }

    // 3. Account security & lifecycle (password, OTP, session lifetime, account deletion)
    Card(colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg), modifier = Modifier.fillMaxWidth()) {
        ListItem(
            modifier = Modifier.clickable { securityExpanded = !securityExpanded },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(Icons.Outlined.Security, null) },
            headlineContent = { Text("Account security & lifecycle") },
            supportingContent = { Text("Password, authenticator, session lifetime and deletion", color = SocialColors.TextMuted) },
            trailingContent = { Text(if (securityExpanded) "Hide" else "Show") },
        )
        if (securityExpanded) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Account password", fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showSetPassword = true }) { Text("Set password") }
                    OutlinedButton(onClick = { showChangePassword = true }) { Text("Change password") }
                    OutlinedButton(onClick = { showRemovePassword = true }) { Text("Remove password") }
                }
                HorizontalDivider(color = SocialColors.Divider)
                Text("Authenticator (OTP)", fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showEnableOtp = true }) { Text("Enable OTP") }
                    OutlinedButton(onClick = { showDisableOtp = true }) { Text("Disable OTP") }
                }
                HorizontalDivider(color = SocialColors.Divider)
                Text("Session lifetime", fontWeight = FontWeight.Medium)
                val currentLife = details?.sessionLifetimeSecs ?: 0L
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((label, secs) in listOf(
                        "7 days" to 604_800L,
                        "14 days" to 1_209_600L,
                        "30 days" to 2_592_000L,
                        "90 days" to 7_776_000L,
                        "1 year" to 31_536_000L,
                    )) {
                        FilterChip(
                            selected = currentLife == secs,
                            onClick = {
                                scope.launch {
                                    attempt { account.security.setSessionLifetime(secs) }
                                        .onSuccess {
                                            onToast("Session lifetime updated to $label")
                                            revision++
                                        }
                                        .onFailure { e -> onToast(e.message ?: "Could not update session lifetime.") }
                                }
                            },
                            label = { Text(label) },
                        )
                    }
                }
                HorizontalDivider(color = SocialColors.Divider)
                Text("Account deletion", fontWeight = FontWeight.Medium)
                val eraseAt = details?.eraseAt
                if (eraseAt != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SocialColors.Danger.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Account deletion scheduled for ${PlatformEnv.formatMarkupTime(eraseAt)}",
                                color = SocialColors.Danger,
                                fontSize = 13.sp,
                            )
                            Button(onClick = {
                                scope.launch {
                                    attempt { account.security.cancelErase() }
                                        .onSuccess {
                                            onToast("Account deletion cancelled.")
                                            revision++
                                        }
                                        .onFailure { e -> onToast(e.message ?: "Could not cancel deletion.") }
                                }
                            }) { Text("Cancel deletion") }
                        }
                    }
                } else {
                    OutlinedButton(onClick = { showScheduleErase = true }) {
                        Text("Schedule account deletion", color = SocialColors.Danger)
                    }
                }
            }
        }
    }

    // Dialogs
    viewingDoc?.let { doc ->
        AlertDialog(
            onDismissRequest = { viewingDoc = null },
            title = { Text(doc.title.ifBlank { doc.kind }) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text(doc.content.ifBlank { "No content available." }, fontSize = 13.sp)
                }
            },
            dismissButton = { TextButton(onClick = { viewingDoc = null }) { Text("Close") } },
            confirmButton = {
                Button(onClick = {
                    val kind = doc.kind
                    scope.launch {
                        attempt { account.security.acceptServerDocument(kind) }
                            .onSuccess {
                                onToast("Accepted ${doc.title.ifBlank { kind }}")
                                viewingDoc = null
                            }
                            .onFailure { e -> onToast(e.message ?: "Could not accept document.") }
                    }
                }) { Text("Accept") }
            },
        )
    }

    if (showSetPassword) {
        TextPromptDialog(
            title = "Set account password",
            message = "Required when signing in on new devices.",
            label = "New password",
            confirmFieldLabel = "Confirm password",
            obscure = true,
            minLength = 1,
            confirmLabel = "Set password",
            onDismiss = { showSetPassword = false },
            onConfirm = { pass ->
                showSetPassword = false
                scope.launch {
                    attempt { account.security.setPassword(pass) }
                        .onSuccess { onToast("Account password set.") }
                        .onFailure { e -> onToast(e.message ?: "Could not set password.") }
                }
            },
        )
    }

    if (showChangePassword) {
        ChangePasswordDialog(
            onDismiss = { showChangePassword = false },
            onConfirm = { current, next ->
                showChangePassword = false
                scope.launch {
                    attempt { account.security.updatePassword(current, next) }
                        .onSuccess { onToast("Account password updated.") }
                        .onFailure { e -> onToast(e.message ?: "Could not update password.") }
                }
            },
        )
    }

    if (showRemovePassword) {
        TextPromptDialog(
            title = "Remove account password",
            message = "Enter your current password to remove password login.",
            label = "Current password",
            obscure = true,
            minLength = 0,
            confirmLabel = "Remove",
            onDismiss = { showRemovePassword = false },
            onConfirm = { current ->
                showRemovePassword = false
                scope.launch {
                    attempt { account.security.deletePassword(current) }
                        .onSuccess { onToast("Account password removed.") }
                        .onFailure { e -> onToast(e.message ?: "Could not remove password.") }
                }
            },
        )
    }

    if (showEnableOtp) {
        TextPromptDialog(
            title = "Enable authenticator (OTP)",
            message = "Enter your account password if one is set, or leave empty.",
            label = "Account password (if set)",
            obscure = true,
            minLength = 0,
            confirmLabel = "Enable",
            onDismiss = { showEnableOtp = false },
            onConfirm = { pass ->
                showEnableOtp = false
                scope.launch {
                    attempt { account.security.enableOtp(pass) }
                        .onSuccess { secret -> otpSecret = secret }
                        .onFailure { e -> onToast(e.message ?: "Could not enable OTP.") }
                }
            },
        )
    }

    otpSecret?.let { secret ->
        var acknowledged by remember(secret) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text("Save authenticator secret") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Add this secret to your authenticator app now. You won’t see it again.", fontSize = 13.sp, color = SocialColors.TextMuted)
                    Surface(shape = RoundedCornerShape(10.dp), color = SocialColors.SurfaceBg, modifier = Modifier.fillMaxWidth()) {
                        SelectionContainer {
                            Text(secret, fontFamily = FontFamily.Monospace, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = acknowledged,
                                role = Role.Checkbox,
                                onValueChange = { acknowledged = it },
                            ),
                    ) {
                        Checkbox(checked = acknowledged, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Text("I have saved this authenticator secret", fontSize = 13.sp)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(secret))
                    onToast("OTP secret copied")
                }) { Text("Copy") }
            },
            confirmButton = { Button(enabled = acknowledged, onClick = { otpSecret = null }) { Text("Done") } },
        )
    }

    if (showDisableOtp) {
        DualCredentialDialog(
            title = "Disable authenticator (OTP)",
            message = "Enter a current one-time code (and your account password if set).",
            firstLabel = "One-time code",
            firstObscure = false,
            firstRequired = true,
            secondLabel = "Account password (if set)",
            confirmLabel = "Disable OTP",
            onDismiss = { showDisableOtp = false },
            onConfirm = { code, pass ->
                showDisableOtp = false
                scope.launch {
                    attempt { account.security.disableOtp(code, pass) }
                        .onSuccess { onToast("Authenticator disabled.") }
                        .onFailure { e -> onToast(e.message ?: "Could not disable OTP.") }
                }
            },
        )
    }

    if (showScheduleErase) {
        DualCredentialDialog(
            title = "Schedule account deletion?",
            message = "Your account will be scheduled for permanent deletion on the server. You can cancel before the deadline.",
            firstLabel = "Account password (if set)",
            firstObscure = true,
            secondLabel = "One-time code (if enabled)",
            secondObscure = false,
            confirmLabel = "Schedule deletion",
            onDismiss = { showScheduleErase = false },
            onConfirm = { pass, code ->
                showScheduleErase = false
                scope.launch {
                    attempt { account.security.scheduleErase(pass, code) }
                        .onSuccess { at ->
                            onToast("Deletion scheduled for ${PlatformEnv.formatMarkupTime(at)}")
                            revision++
                        }
                        .onFailure { e -> onToast(e.message ?: "Could not schedule account deletion.") }
                }
            },
        )
    }
}

@Composable
private fun ChangePasswordDialog(
    onDismiss: () -> Unit,
    onConfirm: (current: String, next: String) -> Unit,
) {
    val current = remember { TextFieldState() }
    val next = remember { TextFieldState() }
    val confirm = remember { TextFieldState() }
    val ready = current.text.isNotEmpty() && next.text.isNotEmpty() && confirm.matches(next)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change account password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PassphraseField(current, "Current password")
                NewPassphraseFields(next, confirm, "New password", "Confirm new password")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(enabled = ready, onClick = { onConfirm(current.text.toString(), next.text.toString()) }) {
                Text("Update")
            }
        },
    )
}

@Composable
private fun DualCredentialDialog(
    title: String,
    message: String,
    firstLabel: String,
    firstObscure: Boolean = true,
    firstRequired: Boolean = false,
    secondLabel: String,
    secondObscure: Boolean = true,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    val first = remember { TextFieldState() }
    val second = remember { TextFieldState() }
    var firstText by remember { mutableStateOf("") }
    var secondText by remember { mutableStateOf("") }
    val firstReady = !firstRequired || if (firstObscure) first.text.isNotEmpty() else firstText.trim().isNotEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(message, color = SocialColors.TextMuted, fontSize = 13.sp)
                if (firstObscure) {
                    PassphraseField(first, firstLabel)
                } else {
                    OutlinedTextField(
                        value = firstText,
                        onValueChange = { firstText = it },
                        label = { Text(firstLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (secondObscure) {
                    PassphraseField(second, secondLabel)
                } else {
                    OutlinedTextField(
                        value = secondText,
                        onValueChange = { secondText = it },
                        label = { Text(secondLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(
                enabled = firstReady,
                onClick = {
                    onConfirm(
                        if (firstObscure) first.text.toString() else firstText.trim(),
                        if (secondObscure) second.text.toString() else secondText.trim(),
                    )
                },
            ) { Text(confirmLabel) }
        },
    )
}
