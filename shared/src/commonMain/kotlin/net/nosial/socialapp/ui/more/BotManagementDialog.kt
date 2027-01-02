package net.nosial.socialapp.ui.more

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.BotCommandItem
import net.nosial.socialapp.model.BotDetail
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.NewPassphraseFields
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.matches

@Composable
fun BotManagementDialog(
    account: SocialAccount,
    botAddress: String,
    onSaveFile: suspend (suggestedName: String, bytes: ByteArray) -> String?,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var detail by remember { mutableStateOf<BotDetail?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    var cmdName by remember { mutableStateOf("") }
    var cmdDesc by remember { mutableStateOf("") }
    var reqScopes by remember { mutableStateOf("reach") }
    var showIssuePassphrase by remember { mutableStateOf(false) }
    var issuedKeyBytes by remember { mutableStateOf<ByteArray?>(null) }
    var issuedKeySavedPath by remember { mutableStateOf<String?>(null) }
    var issuedKeySaveError by remember { mutableStateOf<String?>(null) }
    var savingIssuedKey by remember { mutableStateOf(false) }

    fun reload() {
        busy = true
        error = null
        scope.launch {
            attempt { account.bots.detail(botAddress) }
                .onSuccess { detail = it }
                .onFailure { error = it.message ?: "Could not load bot." }
            busy = false
        }
    }

    LaunchedEffect(account, botAddress) { reload() }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Manage bot · $botAddress") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 500.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                error?.let {
                    Text(it, color = SocialColors.Danger, fontSize = 13.sp)
                    if (detail == null) {
                        OutlinedButton(enabled = !busy, onClick = { reload() }) { Text("Retry") }
                    }
                }

                detail?.let { bot ->
                    Text("Features", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (feat in bot.allowedFeatures.ifEmpty { listOf("inbox", "direct_chats", "groups", "boards", "files") }) {
                            val enabled = feat in bot.enabledFeatures
                            FilterChip(
                                selected = enabled,
                                enabled = !busy,
                                onClick = {
                                    val next = if (enabled) bot.enabledFeatures - feat else bot.enabledFeatures + feat
                                    scope.launch {
                                        busy = true
                                        attempt { account.bots.setFeatures(botAddress, next) }
                                            .onSuccess {
                                                detail = it
                                                onToast("Updated features")
                                            }
                                            .onFailure { error = it.message }
                                        busy = false
                                    }
                                },
                                label = { Text(feat) },
                            )
                        }
                    }

                    HorizontalDivider(color = SocialColors.Divider)
                    Text("Commands (${bot.commands.size})", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(cmdName, { cmdName = it }, label = { Text("Command") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(cmdDesc, { cmdDesc = it }, label = { Text("Description") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Button(
                        enabled = !busy && cmdName.trim().isNotEmpty(),
                        onClick = {
                            val next = bot.commands.filterNot { it.command == cmdName.trim() } +
                                BotCommandItem(cmdName.trim(), cmdDesc.trim())
                            scope.launch {
                                busy = true
                                attempt { account.bots.setCommands(botAddress, next) }
                                    .onSuccess {
                                        cmdName = ""
                                        cmdDesc = ""
                                        onToast("Saved command")
                                        reload()
                                    }
                                    .onFailure {
                                        error = it.message
                                        busy = false
                                    }
                            }
                        },
                    ) { Text("Add command") }
                    for (c in bot.commands) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
                            headlineContent = { Text("/${c.command}") },
                            supportingContent = { if (c.description.isNotBlank()) Text(c.description, fontSize = 12.sp) },
                            trailingContent = {
                                TextButton(enabled = !busy, onClick = {
                                    val next = bot.commands.filterNot { it.command == c.command }
                                    scope.launch {
                                        busy = true
                                        attempt { account.bots.setCommands(botAddress, next) }
                                            .onSuccess {
                                                onToast("Removed /${c.command}")
                                                reload()
                                            }
                                            .onFailure {
                                                error = it.message
                                                busy = false
                                            }
                                    }
                                }) { Text("Remove", color = SocialColors.Danger) }
                            },
                        )
                    }

                    HorizontalDivider(color = SocialColors.Divider)
                    Text("Requirements", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    OutlinedTextField(
                        value = reqScopes,
                        onValueChange = { reqScopes = it },
                        label = { Text("Required trust scopes (comma-separated)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(enabled = !busy, onClick = {
                        val scopes = reqScopes.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                        scope.launch {
                            busy = true
                            attempt { account.bots.setRequirements(botAddress, emptyList(), scopes) }
                                .onSuccess { onToast("Saved requirements") }
                                .onFailure { error = it.message }
                            busy = false
                        }
                    }) { Text("Save requirements") }

                    HorizontalDivider(color = SocialColors.Divider)
                    Text("Issued keys (${bot.rawKeys.size})", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    OutlinedButton(enabled = !busy, onClick = { showIssuePassphrase = true }) { Text("Issue new .sbkey") }

                    for (idx in bot.rawKeys.indices) {
                        val fp = bot.keyFingerprints.getOrElse(idx) { bot.rawKeys[idx].take(16) }
                        val raw = bot.rawKeys[idx]
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
                            headlineContent = { Text(fp, fontSize = 12.sp) },
                            trailingContent = {
                                TextButton(enabled = !busy, onClick = {
                                    scope.launch {
                                        busy = true
                                        attempt { account.bots.revokeKey(botAddress, raw) }
                                            .onSuccess {
                                                onToast("Revoked key")
                                                reload()
                                            }
                                            .onFailure {
                                                error = it.message
                                                busy = false
                                            }
                                    }
                                }) { Text("Revoke", color = SocialColors.Danger) }
                            },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Close") } },
    )

    if (showIssuePassphrase) {
        val pass = remember { TextFieldState() }
        val confirm = remember { TextFieldState() }
        AlertDialog(
            onDismissRequest = { if (!busy) showIssuePassphrase = false },
            title = { Text("Issue new bot key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Optionally protect the new .sbkey file with a passphrase.", color = SocialColors.TextMuted, fontSize = 13.sp)
                    NewPassphraseFields(state = pass, confirmation = confirm, label = "Key passphrase (optional)", enabled = !busy)
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy && confirm.matches(pass),
                    onClick = {
                        val p = pass.text.toString()
                        showIssuePassphrase = false
                        scope.launch {
                            busy = true
                            error = null
                            attempt { account.bots.issueKey(botAddress, p) }
                                .onSuccess { bytes ->
                                    issuedKeyBytes = bytes
                                    issuedKeySavedPath = null
                                    issuedKeySaveError = null
                                    reload()
                                }
                                .onFailure {
                                    error = it.message
                                    busy = false
                                }
                        }
                    },
                ) { Text("Issue key") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { showIssuePassphrase = false }) { Text("Cancel") } },
        )
    }

    issuedKeyBytes?.let { bytes ->
        val safe = botAddress.replace(Regex("[^a-zA-Z0-9._@-]"), "_")
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text("Save issued bot key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Save this .sbkey file before closing. The private key cannot be downloaded again.", color = SocialColors.TextMuted, fontSize = 13.sp)
                    issuedKeySavedPath?.let { Text("Saved to $it", color = SocialColors.Verified, fontSize = 12.5.sp) }
                    issuedKeySaveError?.let { Text(it, color = SocialColors.Danger, fontSize = 12.5.sp) }
                    OutlinedButton(
                        enabled = !savingIssuedKey,
                        onClick = {
                            scope.launch {
                                savingIssuedKey = true
                                issuedKeySaveError = null
                                attempt { onSaveFile("$safe-new.sbkey", bytes) }
                                    .onSuccess { path ->
                                        if (path != null) {
                                            issuedKeySavedPath = path
                                            onToast("Saved bot key to $path")
                                        }
                                    }
                                    .onFailure { issuedKeySaveError = it.message ?: "Could not save bot key." }
                                savingIssuedKey = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (issuedKeySavedPath != null) "Save another copy" else "Save .sbkey") }
                }
            },
            confirmButton = {
                Button(
                    enabled = issuedKeySavedPath != null && !savingIssuedKey,
                    onClick = {
                        issuedKeyBytes = null
                        issuedKeySavedPath = null
                        issuedKeySaveError = null
                    },
                ) { Text("Done") }
            },
        )
    }
}
