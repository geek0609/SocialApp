package net.nosial.socialapp.ui.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.AccountProfile
import net.nosial.socialapp.model.AccountTransitionResult
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.KeepResult
import net.nosial.socialapp.platform.MIN_PASSPHRASE
import net.nosial.socialapp.platform.TrafficLedger
import net.nosial.socialapp.platform.keep
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.formatBytes
import net.nosial.socialapp.ui.notifications.NotificationSettingsCard
import net.nosial.socialapp.ui.settings.AccountSecuritySettings
import net.nosial.socialapp.ui.settings.DeviceSettings
import net.nosial.socialapp.ui.settings.DiagnosticsCard
import net.nosial.socialapp.ui.settings.ProfileSettings
import net.nosial.socialapp.ui.settings.RecoveryAndMoveSettings

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SettingsPane(
    account: SocialAccount,
    session: DeviceSession,
    store: AccountStore?,
    profile: AccountProfile?,
    activeSlotId: String?,
    trafficLedger: TrafficLedger?,
    accountPrefs: AccountPrefs,
    onPrefsChange: ((AccountPrefs) -> Unit)?,
    idleTimeoutMinutes: Int,
    onIdleTimeoutChange: ((Int) -> Unit)?,
    onLock: (() -> Unit)?,
    onForgetDevice: (() -> Unit)?,
    onRefreshProfile: () -> Unit,
    onAccountTransitioned: ((AccountTransitionResult) -> Unit)?,
    onSignOut: () -> Unit,
    onBack: (() -> Unit)?,
    onSaveFile: suspend (suggestedName: String, bytes: ByteArray) -> String?,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var showSaveSessionPrompt by remember { mutableStateOf(false) }
    var confirmKeychain by remember { mutableStateOf(false) }
    var confirmForgetDevice by remember { mutableStateOf(false) }
    var saved by remember(session) { mutableStateOf(session.isOpen()) }
    var asksPassphrase by remember(session) { mutableStateOf(session.needsPassphrase()) }

    fun saveSession(passphrase: String = "", useKeychain: Boolean = true) {
        scope.launch {
            runCatching { session.keep(account, passphrase, useKeychain) }
                .onSuccess { kept ->
                    when (kept) {
                        KeepResult.Saved -> onToast("Session saved on this device.")
                        KeepResult.NeedsPassphrase ->
                            if (saved) onToast("This device has no system keychain.") else showSaveSessionPrompt = true
                        KeepResult.Changed -> onToast("The saved session changed meanwhile. Try again.")
                    }
                }
                .onFailure { e -> onToast("Could not save session: ${e.message}") }
            saved = session.isOpen()
            asksPassphrase = session.needsPassphrase()
        }
    }

    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                title = { Text("Settings & connection") },
                actions = {
                    IconButton(onClick = onRefreshProfile) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh stats")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ConnectionUsageCard(profile = profile, trafficLedger = trafficLedger)

            ProfileSettings(account, onRefreshProfile)
            DeviceSettings(account)

            RecoveryAndMoveSettings(
                account = account,
                directory = session.directoryPath(),
                resolveDirectory = { addr -> store?.directoryFor(addr) ?: session.directoryPath() },
                onAccountTransitioned = onAccountTransitioned,
                onSaveFile = onSaveFile,
                onToast = onToast,
            )

            NotificationSettingsCard(
                account = account,
                slotId = activeSlotId,
                prefs = accountPrefs,
                onPrefsChange = onPrefsChange,
                onToast = onToast,
            )

            AccountSecuritySettings(
                account = account,
                prefs = accountPrefs,
                onPrefsChange = onPrefsChange,
                onToast = onToast,
            )

            DiagnosticsCard(
                onSaveFile = onSaveFile,
                onToast = onToast,
            )

            SessionAndDeviceCard(
                account = account,
                session = session,
                saved = saved,
                asksPassphrase = asksPassphrase,
                idleTimeoutMinutes = idleTimeoutMinutes,
                onIdleTimeoutChange = onIdleTimeoutChange,
                onLock = onLock,
                onForgetDevice = onForgetDevice,
                onSignOut = onSignOut,
                onSaveSession = { saveSession() },
                onRequestPassphrase = { showSaveSessionPrompt = true },
                onRequestKeychain = { confirmKeychain = true },
                onRequestForgetDevice = { confirmForgetDevice = true },
                onClearedSession = { saved = false },
                onToast = onToast,
            )
        }
    }

    if (showSaveSessionPrompt) {
        TextPromptDialog(
            title = "Save encrypted session",
            message = "The app asks for this passphrase each time it opens. It can’t be recovered; without it, sign in with your .sbkey file.",
            label = "Device passphrase ($MIN_PASSPHRASE+ characters)",
            confirmFieldLabel = "Confirm passphrase",
            minLength = MIN_PASSPHRASE,
            obscure = true,
            confirmLabel = "Save session",
            onDismiss = { showSaveSessionPrompt = false },
            onConfirm = { pass ->
                showSaveSessionPrompt = false
                saveSession(pass, useKeychain = false)
            },
        )
    }

    if (confirmKeychain) {
        AlertDialog(
            onDismissRequest = { confirmKeychain = false },
            title = { Text("Stop asking for a passphrase?") },
            text = {
                Text("The system keychain will keep the session’s key instead. Anyone using this device while it’s unlocked can open your account.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmKeychain = false
                        saveSession()
                    },
                ) { Text("Stop asking") }
            },
            dismissButton = { TextButton(onClick = { confirmKeychain = false }) { Text("Cancel") } },
        )
    }

    if (confirmForgetDevice && onForgetDevice != null) {
        AlertDialog(
            onDismissRequest = { confirmForgetDevice = false },
            title = { Text("Forget this device?") },
            text = {
                Text("This removes the saved session, device key and local data for this account on this device. Other saved accounts are kept.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmForgetDevice = false
                        onForgetDevice()
                    },
                ) { Text("Forget") }
            },
            dismissButton = { TextButton(onClick = { confirmForgetDevice = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectionUsageCard(
    profile: AccountProfile?,
    trafficLedger: TrafficLedger?,
) {
    var trafficPeriod by remember { mutableStateOf("Session") }
    val totalSent = profile?.totalSent ?: 0L
    val totalRecv = profile?.totalReceived ?: 0L
    val shownSent = when (trafficPeriod) {
        "Today" -> trafficLedger?.todaySent ?: totalSent
        "All time" -> trafficLedger?.allTimeSent ?: totalSent
        else -> totalSent
    }
    val shownRecv = when (trafficPeriod) {
        "Today" -> trafficLedger?.todayReceived ?: totalRecv
        "All time" -> trafficLedger?.allTimeReceived ?: totalRecv
        else -> totalRecv
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Connection & data usage", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "${profile?.address?.ifBlank { "Current account" } ?: "Current account"} · $trafficPeriod",
                color = SocialColors.TextMuted,
                fontSize = 13.sp,
            )
            if (trafficLedger != null) {
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (period in listOf("Session", "Today", "All time")) {
                        FilterChip(
                            selected = trafficPeriod == period,
                            onClick = { trafficPeriod = period },
                            label = { Text(period) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatBox("Sent", formatBytes(shownSent), Icons.Outlined.ArrowUpward, Modifier.weight(1f))
                StatBox("Received", formatBytes(shownRecv), Icons.Outlined.ArrowDownward, Modifier.weight(1f))
            }
            if (trafficPeriod == "All time" && trafficLedger != null && trafficLedger.byServer.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = SocialColors.Divider)
                Text("All-time per-server breakdown", color = SocialColors.TextMuted, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                for ((domain, totals) in trafficLedger.byServer) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(domain, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("↑${formatBytes(totals.first)}  ↓${formatBytes(totals.second)}", color = SocialColors.TextMuted, fontSize = 13.sp)
                    }
                }
            } else if (profile != null && profile.parts.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = SocialColors.Divider)
                Text("Per-server breakdown", color = SocialColors.TextMuted, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                for (part in profile.parts) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${part.domain} (${part.transport})",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "↑${formatBytes(part.sent)}  ↓${formatBytes(part.received)}",
                            color = SocialColors.TextMuted,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionAndDeviceCard(
    account: SocialAccount,
    session: DeviceSession,
    saved: Boolean,
    asksPassphrase: Boolean,
    idleTimeoutMinutes: Int,
    onIdleTimeoutChange: ((Int) -> Unit)?,
    onLock: (() -> Unit)?,
    onForgetDevice: (() -> Unit)?,
    onSignOut: () -> Unit,
    onSaveSession: () -> Unit,
    onRequestPassphrase: () -> Unit,
    onRequestKeychain: () -> Unit,
    onRequestForgetDevice: () -> Unit,
    onClearedSession: () -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    Card(
        colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg),
        modifier = Modifier.fillMaxWidth(),
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(Icons.Outlined.Public, null) },
            content = { Text("Make account discoverable") },
            supportingContent = {
                Text("Allow other users to find your address without a reach pass", color = SocialColors.TextMuted)
            },
            trailingContent = {
                Row {
                    TextButton(
                        onClick = {
                            scope.launch {
                                runCatching { account.profile.setDiscoverable(true) }
                                    .onSuccess { onToast("Account is now discoverable") }
                                    .onFailure { e -> onToast("Failed: ${e.message}") }
                            }
                        },
                    ) { Text("On") }
                    TextButton(
                        onClick = {
                            scope.launch {
                                runCatching { account.profile.setDiscoverable(false) }
                                    .onSuccess { onToast("Account is now hidden") }
                                    .onFailure { e -> onToast("Failed: ${e.message}") }
                            }
                        },
                    ) { Text("Off") }
                }
            },
        )
        HorizontalDivider(color = SocialColors.Divider)
        if (saved) {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Lock, null) },
                content = { Text("Ask for a passphrase when the app opens") },
                supportingContent = {
                    Text(
                        if (asksPassphrase) "On" else "Off. Anyone using this device while it’s unlocked can open your account.",
                        color = SocialColors.TextMuted,
                    )
                },
                trailingContent = { Switch(checked = asksPassphrase, onCheckedChange = null) },
                modifier = Modifier.toggleable(
                    value = asksPassphrase,
                    role = Role.Switch,
                    onValueChange = { ask -> if (ask) onRequestPassphrase() else onRequestKeychain() },
                ),
            )
        } else {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Save, null) },
                content = { Text("Save session on this device") },
                supportingContent = {
                    Text("Open the app without choosing your .sbkey file again", color = SocialColors.TextMuted)
                },
                modifier = Modifier.clickable(onClick = onSaveSession),
            )
        }
        if (onIdleTimeoutChange != null) {
            HorizontalDivider(color = SocialColors.Divider)
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Auto-lock after inactivity", fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Locks this account without signing out on the server",
                    color = SocialColors.TextMuted,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((label, mins) in listOf("Off" to 0, "5m" to 5, "15m" to 15, "30m" to 30, "60m" to 60)) {
                        FilterChip(
                            selected = idleTimeoutMinutes == mins,
                            onClick = { onIdleTimeoutChange(mins) },
                            label = { Text(label) },
                        )
                    }
                }
            }
        }
        if (onLock != null) {
            HorizontalDivider(color = SocialColors.Divider)
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Lock, null) },
                content = { Text("Lock account") },
                supportingContent = {
                    Text("Keep session active on server and require unlock", color = SocialColors.TextMuted)
                },
                modifier = Modifier.clickable(onClick = onLock),
            )
        }
        HorizontalDivider(color = SocialColors.Divider)
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(Icons.Outlined.DeleteSweep, null) },
            content = { Text("Clear saved session") },
            modifier = Modifier.clickable {
                runCatching { session.forget() }
                    .onSuccess {
                        onClearedSession()
                        onToast("Removed saved device session.")
                    }
                    .onFailure { onToast("Could not remove the saved session.") }
            },
        )
        if (onForgetDevice != null) {
            HorizontalDivider(color = SocialColors.Divider)
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.DeleteSweep, null, tint = SocialColors.Danger) },
                content = { Text("Forget this device", color = SocialColors.Danger) },
                supportingContent = {
                    Text("Remove saved session, device key and local data for this account", color = SocialColors.TextMuted)
                },
                modifier = Modifier.clickable(onClick = onRequestForgetDevice),
            )
        }
        HorizontalDivider(color = SocialColors.Divider)
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(Icons.AutoMirrored.Outlined.Logout, null, tint = SocialColors.Danger) },
            content = { Text("Sign out", color = SocialColors.Danger) },
            modifier = Modifier.clickable(onClick = onSignOut),
        )
    }
}

@Composable
private fun StatBox(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SocialColors.BarBg,
        border = BorderStroke(1.dp, SocialColors.Divider),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Column {
                Text(label, color = SocialColors.TextMuted, fontSize = 12.sp)
                Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
