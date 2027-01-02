package net.nosial.socialapp.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.ServerDetails
import net.nosial.socialapp.model.ServerDoc
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.StorageUsage
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.formatBytes

@Composable
internal fun AccountSecuritySettings(
    account: SocialAccount,
    prefs: AccountPrefs,
    onPrefsChange: ((AccountPrefs) -> Unit)?,
    onToast: (String) -> Unit,
) = key(account) {
    val scope = rememberCoroutineScope()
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

    LaunchedEffect(revision, serverExpanded, securityExpanded) {
        if (!serverExpanded && !securityExpanded) return@LaunchedEffect
        loadError = null
        attempt { account.security.serverDetails() }
            .onSuccess { details = it }
            .onFailure { loadError = it.message ?: "Could not load server information." }
        attempt { account.security.storageUsage() }
            .onSuccess { usage = it }
    }

    ServerCapabilitiesCard(
        expanded = serverExpanded,
        onToggle = { serverExpanded = !serverExpanded },
        details = details,
        usage = usage,
        loadError = loadError,
        docError = docError,
        onRefresh = { revision++ },
        onAcceptHostKeyChange = { domain ->
            scope.launch {
                attempt { account.security.acceptHostKeyChange(domain) }
                    .onSuccess {
                        onToast("Accepted updated host keys for $domain")
                        revision++
                    }
                    .onFailure { e -> onToast(e.message ?: "Could not accept host keys.") }
            }
        },
        onOpenDocument = { kind ->
            scope.launch {
                docError = null
                attempt { account.security.serverDocument(kind) }
                    .onSuccess { viewingDoc = it }
                    .onFailure { e -> docError = e.message ?: "Document unavailable." }
            }
        },
    )

    if (onPrefsChange != null) {
        ConnectionPreferencesCard(
            expanded = connectionExpanded,
            onToggle = { connectionExpanded = !connectionExpanded },
            account = account,
            prefs = prefs,
            onPrefsChange = onPrefsChange,
            onToast = onToast,
        )
    }

    SecurityLifecycleCard(
        expanded = securityExpanded,
        onToggle = { securityExpanded = !securityExpanded },
        details = details,
        onSetPassword = { showSetPassword = true },
        onChangePassword = { showChangePassword = true },
        onRemovePassword = { showRemovePassword = true },
        onEnableOtp = { showEnableOtp = true },
        onDisableOtp = { showDisableOtp = true },
        onSelectSessionLifetime = { label, secs ->
            scope.launch {
                attempt { account.security.setSessionLifetime(secs) }
                    .onSuccess {
                        onToast("Session lifetime updated to $label")
                        revision++
                    }
                    .onFailure { e -> onToast(e.message ?: "Could not update session lifetime.") }
            }
        },
        onCancelErase = {
            scope.launch {
                attempt { account.security.cancelErase() }
                    .onSuccess {
                        onToast("Account deletion cancelled.")
                        revision++
                    }
                    .onFailure { e -> onToast(e.message ?: "Could not cancel deletion.") }
            }
        },
        onScheduleErase = { showScheduleErase = true },
    )

    AccountSecurityDialogs(
        account = account,
        viewingDoc = viewingDoc,
        onDismissDoc = { viewingDoc = null },
        showSetPassword = showSetPassword,
        onDismissSetPassword = { showSetPassword = false },
        showChangePassword = showChangePassword,
        onDismissChangePassword = { showChangePassword = false },
        showRemovePassword = showRemovePassword,
        onDismissRemovePassword = { showRemovePassword = false },
        showEnableOtp = showEnableOtp,
        onDismissEnableOtp = { showEnableOtp = false },
        onOtpSecretCreated = { otpSecret = it },
        otpSecret = otpSecret,
        onDismissOtpSecret = { otpSecret = null },
        showDisableOtp = showDisableOtp,
        onDismissDisableOtp = { showDisableOtp = false },
        showScheduleErase = showScheduleErase,
        onDismissScheduleErase = { showScheduleErase = false },
        onRefresh = { revision++ },
        onToast = onToast,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerCapabilitiesCard(
    expanded: Boolean,
    onToggle: () -> Unit,
    details: ServerDetails?,
    usage: List<StorageUsage>,
    loadError: String?,
    docError: String?,
    onRefresh: () -> Unit,
    onAcceptHostKeyChange: (String) -> Unit,
    onOpenDocument: (String) -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg), modifier = Modifier.fillMaxWidth()) {
        ListItem(
            modifier = Modifier.clickable(onClick = onToggle),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(Icons.Outlined.Dns, null) },
            headlineContent = { Text("Server & capabilities") },
            supportingContent = { Text("Status, documents, quotas and host trust", color = SocialColors.TextMuted) },
            trailingContent = { Text(if (expanded) "Hide" else "Show") },
        )
        if (expanded) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Server status", fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    IconButton(onClick = onRefresh) { Icon(Icons.Outlined.Refresh, "Refresh server info") }
                }
                when {
                    loadError != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(loadError, color = SocialColors.Danger, fontSize = 13.sp)
                        OutlinedButton(onClick = onRefresh) { Text("Retry") }
                    }
                    details == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    else -> {
                        Text(
                            "${details.domain} · Protocol ${details.protocol} · ${details.activeTransport} · " +
                                if (details.connected) "Connected" else "Reconnecting",
                            color = if (details.connected) SocialColors.Verified else SocialColors.TextSecondary,
                            fontSize = 13.sp,
                        )
                        if (details.capabilities.isNotEmpty()) {
                            Text("Capabilities", color = SocialColors.TextMuted, fontSize = 12.sp)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (cap in details.capabilities) {
                                    AssistChip(onClick = {}, label = { Text(cap, fontSize = 12.sp) })
                                }
                            }
                        }
                        if (details.hostKeyChanges.isNotEmpty()) {
                            HorizontalDivider(color = SocialColors.Divider)
                            for (change in details.hostKeyChanges) {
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
                                        OutlinedButton(onClick = { onAcceptHostKeyChange(change.domain) }) {
                                            Text("Accept updated keys")
                                        }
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
                            for ((label, kind) in listOf("Terms" to "terms", "Privacy" to "privacy", "Guidelines" to "guidelines")) {
                                OutlinedButton(onClick = { onOpenDocument(kind) }) { Text(label) }
                            }
                        }
                        docError?.let { Text(it, color = SocialColors.Danger, fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectionPreferencesCard(
    expanded: Boolean,
    onToggle: () -> Unit,
    account: SocialAccount,
    prefs: AccountPrefs,
    onPrefsChange: (AccountPrefs) -> Unit,
    onToast: (String) -> Unit,
) {
    var dnsInput by remember(prefs.dnsServer) { mutableStateOf(prefs.dnsServer) }
    Card(colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg), modifier = Modifier.fillMaxWidth()) {
        ListItem(
            modifier = Modifier.clickable(onClick = onToggle),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(Icons.Outlined.Tune, null) },
            headlineContent = { Text("Connection preferences") },
            supportingContent = {
                Text(
                    "Transport: ${prefs.transport.uppercase()} · Timeout: ${prefs.timeoutSecs}s",
                    color = SocialColors.TextMuted,
                )
            },
            trailingContent = { Text(if (expanded) "Hide" else "Show") },
        )
        if (expanded) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Preferred transport (applied on reconnect)", color = SocialColors.TextMuted, fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((label, value) in listOf("Auto" to "auto", "TCP" to "tcp", "WebSocket" to "ws", "HTTP" to "http", "HTTP/3" to "h3")) {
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
                                onToast(
                                    if (enabled) {
                                        "Remote connections routed via home server"
                                    } else {
                                        "Direct remote connections enabled"
                                    },
                                )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SecurityLifecycleCard(
    expanded: Boolean,
    onToggle: () -> Unit,
    details: ServerDetails?,
    onSetPassword: () -> Unit,
    onChangePassword: () -> Unit,
    onRemovePassword: () -> Unit,
    onEnableOtp: () -> Unit,
    onDisableOtp: () -> Unit,
    onSelectSessionLifetime: (String, Long) -> Unit,
    onCancelErase: () -> Unit,
    onScheduleErase: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg), modifier = Modifier.fillMaxWidth()) {
        ListItem(
            modifier = Modifier.clickable(onClick = onToggle),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(Icons.Outlined.Security, null) },
            headlineContent = { Text("Account security & lifecycle") },
            supportingContent = { Text("Password, authenticator, session lifetime and deletion", color = SocialColors.TextMuted) },
            trailingContent = { Text(if (expanded) "Hide" else "Show") },
        )
        if (expanded) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Account password", fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onSetPassword) { Text("Set password") }
                    OutlinedButton(onClick = onChangePassword) { Text("Change password") }
                    OutlinedButton(onClick = onRemovePassword) { Text("Remove password") }
                }
                HorizontalDivider(color = SocialColors.Divider)
                Text("Authenticator (OTP)", fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onEnableOtp) { Text("Enable OTP") }
                    OutlinedButton(onClick = onDisableOtp) { Text("Disable OTP") }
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
                            onClick = { onSelectSessionLifetime(label, secs) },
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
                            Button(onClick = onCancelErase) { Text("Cancel deletion") }
                        }
                    }
                } else {
                    OutlinedButton(onClick = onScheduleErase) {
                        Text("Schedule account deletion", color = SocialColors.Danger)
                    }
                }
            }
        }
    }
}
