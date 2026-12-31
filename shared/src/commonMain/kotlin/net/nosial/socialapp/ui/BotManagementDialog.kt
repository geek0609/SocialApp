package net.nosial.socialapp.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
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
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.BotCommandItem
import net.nosial.socialapp.model.BotDetail
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.theme.SocialColors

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

    fun reload() {
        busy = true
        error = null
        scope.launch {
            attempt { account.botDetail(botAddress) }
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
                error?.let { Text(it, color = SocialColors.Danger, fontSize = 13.sp) }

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
                                        attempt { account.botSetFeatures(botAddress, next) }
                                            .onSuccess { detail = it; onToast("Updated features") }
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
                                attempt { account.botSetCommands(botAddress, next) }
                                    .onSuccess {
                                        cmdName = ""
                                        cmdDesc = ""
                                        onToast("Saved command")
                                        reload()
                                    }
                                    .onFailure { error = it.message; busy = false }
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
                                        attempt { account.botSetCommands(botAddress, next) }
                                            .onSuccess { onToast("Removed /${c.command}"); reload() }
                                            .onFailure { error = it.message; busy = false }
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
                            attempt { account.botSetRequirements(botAddress, emptyList(), scopes) }
                                .onSuccess { onToast("Saved requirements") }
                                .onFailure { error = it.message }
                            busy = false
                        }
                    }) { Text("Save requirements") }

                    HorizontalDivider(color = SocialColors.Divider)
                    Text("Issued keys (${bot.rawKeys.size})", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    OutlinedButton(enabled = !busy, onClick = {
                        scope.launch {
                            busy = true
                            attempt { account.botIssueKey(botAddress, "") }
                                .onSuccess { bytes ->
                                    val safe = botAddress.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                                    val saved = onSaveFile("$safe-new.sbkey", bytes)
                                    if (saved != null) onToast("Saved new bot key to $saved")
                                    reload()
                                }
                                .onFailure { error = it.message; busy = false }
                        }
                    }) { Text("Issue new .sbkey") }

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
                                        attempt { account.botRevokeKey(botAddress, raw) }
                                            .onSuccess { onToast("Revoked key"); reload() }
                                            .onFailure { error = it.message; busy = false }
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
}
