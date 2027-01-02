package net.nosial.socialapp.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.DeviceInfo
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.PickedFile
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.PassphraseField
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.pickFile

private fun DeviceInfo.shortId() = fingerprint.take(12).chunked(4).joinToString(" ")

@Composable
internal fun DeviceSettings(
    account: SocialAccount,
    onPickFile: suspend (String, (String) -> Unit) -> PickedFile? = { title, onError -> pickFile(title, onError) },
) = key(account) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<DeviceInfo?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }
    Card(colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg)) {
        ListItem(
            modifier = Modifier.clickable { expanded = !expanded },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(Icons.Outlined.Devices, null) },
            headlineContent = { Text("Devices") },
            supportingContent = { Text("View and revoke active sessions") },
            trailingContent = { Text(if (expanded) "Hide" else "Show") },
        )
        if (expanded) {
            var sessions by remember(revision) { mutableStateOf<List<DeviceInfo>?>(null) }
            var failure by remember(revision) { mutableStateOf<String?>(null) }
            LaunchedEffect(revision) {
                attempt { account.security.devices() }
                    .onSuccess { sessions = it }
                    .onFailure { failure = it.message ?: "Could not load devices." }
            }
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Active sessions", Modifier.weight(1f))
                    IconButton(onClick = { revision++ }) {
                        Icon(Icons.Outlined.Refresh, "Refresh devices")
                    }
                }
                notice?.let { Text(it, color = SocialColors.TextSecondary) }
                val rows = sessions
                when {
                    failure != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(failure.orEmpty(), color = SocialColors.Danger)
                        OutlinedButton(onClick = { revision++ }) { Text("Retry") }
                    }
                    rows == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    rows.isEmpty() -> Text("No active sessions found.")
                    else -> for (device in rows) {
                        HorizontalDivider(color = SocialColors.Divider)
                        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                if (device.current) Text("This device")
                                Text(device.shortId(), style = MaterialTheme.typography.titleSmall)
                                if (device.added > 0) {
                                    Text(
                                        "Added " + PlatformEnv.formatTimestamp(device.added),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SocialColors.TextSecondary,
                                    )
                                }
                            }
                            if (!device.current) {
                                TextButton(onClick = { selected = device }) {
                                    Text("Revoke", color = SocialColors.Danger)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    selected?.let { device ->
        RevokeDeviceDialog(account, device, onPickFile = onPickFile, onDismiss = { selected = null }) {
            selected = null
            notice = "Session ${device.shortId()} revoked."
            revision++
        }
    }
}

@Composable
private fun RevokeDeviceDialog(
    account: SocialAccount,
    device: DeviceInfo,
    onPickFile: suspend (String, (String) -> Unit) -> PickedFile?,
    onDismiss: () -> Unit,
    onRevoked: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val passphrase = remember { TextFieldState() }
    var identity by remember { mutableStateOf<PickedFile?>(null) }
    var compromised by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    DisposableEffect(identity) {
        val bytes = identity?.bytes
        onDispose { bytes?.fill(0) }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Revoke session?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Session ${device.shortId()} will lose access. This won’t erase data already saved on that device.")
                Row(
                    Modifier.toggleable(compromised, enabled = !busy, role = Role.Checkbox) { compromised = it }
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = compromised, enabled = !busy, onCheckedChange = null)
                    Spacer(Modifier.width(12.dp))
                    Text("The other device was lost or compromised")
                }
                if (compromised) {
                    Text("Other devices will only trust signatures from this session that they already saved.")
                } else {
                    Text("Retiring this session keeps its previous signatures valid.")
                }
                Text("Confirm with your account identity file.")
                OutlinedButton(enabled = !busy, onClick = {
                    scope.launch {
                        busy = true
                        error = null
                        try {
                            onPickFile("Choose account key", { error = it })?.let { identity = it }
                        } finally {
                            busy = false
                        }
                    }
                }) { Text(identity?.name ?: "Choose .sbkey file") }
                PassphraseField(passphrase, "Key file passphrase (if set)", enabled = !busy)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = SocialColors.Danger) }
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            TextButton(enabled = identity != null && !busy, onClick = {
                val file = identity ?: return@TextButton
                busy = true
                error = null
                scope.launch {
                    attempt { account.security.revokeDevice(device.fingerprint, file.bytes, passphrase.text.toString(), compromised) }
                        .onSuccess { onRevoked() }
                        .onFailure {
                            error = it.message ?: "Could not confirm revocation. Refresh the device list before retrying."
                            busy = false
                        }
                }
            }) { Text("Revoke session") }
        },
    )
}
