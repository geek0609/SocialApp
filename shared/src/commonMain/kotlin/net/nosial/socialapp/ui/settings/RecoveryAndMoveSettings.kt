package net.nosial.socialapp.ui.settings

import net.nosial.socialapp.ui.common.NewPassphraseFields
import net.nosial.socialapp.ui.common.PassphraseField
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.matches
import net.nosial.socialapp.ui.common.pickFile
import net.nosial.socialapp.ui.common.saveFile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoveUp
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.AccountTransitionResult
import net.nosial.socialapp.model.PendingLinkInspection
import net.nosial.socialapp.model.QuestionKind
import net.nosial.socialapp.model.RecoveryPreview
import net.nosial.socialapp.model.ServerQuestion
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.PickedFile
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialColors

private class TransitionQuestion(val asked: ServerQuestion) {
    val answer = CompletableDeferred<String?>()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecoveryAndMoveSettings(
    account: SocialAccount,
    directory: String,
    resolveDirectory: (String) -> String = { directory },
    onAccountTransitioned: ((AccountTransitionResult) -> Unit)? = null,
    onPickFile: suspend (String, (String) -> Unit) -> PickedFile? = { title, onErr -> pickFile(title, onErr) },
    onSaveFile: suspend (suggestedName: String, bytes: ByteArray) -> String? = PlatformEnv::saveFile,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var expanded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    // Dialog toggles
    var showLinkApproveDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showReplaceRecoveryDialog by remember { mutableStateOf(false) }
    var showRecoveryDialog by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showRotateKeyDialog by remember { mutableStateOf(false) }

    // Post-action mandatory backup states
    var newRecoveryCode by remember { mutableStateOf<String?>(null) }
    var recoveryAcknowledged by remember { mutableStateOf(false) }
    var pendingKeyBackup by remember { mutableStateOf<Pair<String, ByteArray>?>(null) }
    var keyBackupSaved by remember { mutableStateOf(false) }
    var savingKeyBackup by remember { mutableStateOf(false) }
    var keyBackupError by remember { mutableStateOf<String?>(null) }
    var pendingTransition by remember { mutableStateOf<AccountTransitionResult?>(null) }
    var pendingQuestion by remember { mutableStateOf<TransitionQuestion?>(null) }

    suspend fun askTransitionQuestion(asked: ServerQuestion): String? {
        val q = TransitionQuestion(asked)
        pendingQuestion = q
        return try {
            q.answer.await()
        } finally {
            pendingQuestion = null
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Security, null) },
                headlineContent = { Text("Device linking, recovery & moves", fontWeight = FontWeight.SemiBold) },
                supportingContent = {
                    Text(
                        "Link another device, back up keys, replace recovery code, recover or move server",
                        color = SocialColors.TextMuted,
                    )
                },
                trailingContent = { Text(if (expanded) "Hide" else "Open", color = MaterialTheme.colorScheme.primary) },
                modifier = Modifier
                    .clickable { expanded = !expanded }
                    .testTag("recovery_move_toggle"),
            )

            if (expanded) {
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Link, null) },
                    headlineContent = { Text("Link a new device") },
                    supportingContent = { Text("Verify safety code and approve a device link request", color = SocialColors.TextMuted) },
                    modifier = Modifier.clickable(enabled = !busy) { showLinkApproveDialog = true },
                )
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Save, null) },
                    headlineContent = { Text("Export pinned identity (.sbkey)") },
                    supportingContent = { Text("Embed current server keys and log head into an updated backup", color = SocialColors.TextMuted) },
                    modifier = Modifier.clickable(enabled = !busy) { showExportDialog = true },
                )
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Key, null) },
                    headlineContent = { Text("Replace recovery code") },
                    supportingContent = { Text("Generate a new 13-group recovery code using your key or old code", color = SocialColors.TextMuted) },
                    modifier = Modifier.clickable(enabled = !busy) { showReplaceRecoveryDialog = true },
                )
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Restore, null) },
                    headlineContent = { Text("Recover account") },
                    supportingContent = { Text("Preview recovery consequences, undo changes, revoke sessions, or recover to a new server", color = SocialColors.TextMuted) },
                    modifier = Modifier.clickable(enabled = !busy) { showRecoveryDialog = true },
                )
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.MoveUp, null) },
                    headlineContent = { Text("Move account to another server") },
                    supportingContent = { Text("Transfer account log, contacts, sessions and synced state to a new address", color = SocialColors.TextMuted) },
                    modifier = Modifier.clickable(enabled = !busy) { showMoveDialog = true },
                )
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Refresh, null) },
                    headlineContent = { Text("Rotate keys") },
                    supportingContent = { Text("Rotate the account identity key or start a fresh root secret generation", color = SocialColors.TextMuted) },
                    modifier = Modifier.clickable(enabled = !busy) { showRotateKeyDialog = true },
                )
            }
        }
    }

    // 1. Existing device approves a new device's link code after comparing safety code
    if (showLinkApproveDialog) {
        var codeInput by remember { mutableStateOf("") }
        var inspection by remember { mutableStateOf<PendingLinkInspection?>(null) }
        var keyBytes by remember { mutableStateOf<ByteArray?>(null) }
        var keyName by remember { mutableStateOf<String?>(null) }
        val keyPass = remember { TextFieldState() }
        var dialogError by remember { mutableStateOf<String?>(null) }
        var dialogBusy by remember { mutableStateOf(false) }

        fun closeAndCancel() {
            inspection?.let { account.recovery.cancelLinkInspection(it.code) }
            showLinkApproveDialog = false
        }

        AlertDialog(
            onDismissRequest = { if (!dialogBusy) closeAndCancel() },
            title = { Text("Link a new device") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (inspection == null) {
                        Text(
                            "Paste the link code shown on the new device to inspect its safety code.",
                            color = SocialColors.TextMuted,
                            fontSize = 13.sp,
                        )
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { codeInput = it; dialogError = null },
                            label = { Text("Link code") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("approve_link_code_field"),
                        )
                    } else {
                        val info = inspection!!
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SocialColors.SurfaceBg,
                            border = BorderStroke(1.dp, SocialColors.Divider),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Compare safety code with the new device:", color = SocialColors.TextMuted, fontSize = 12.sp)
                                SelectionContainer {
                                    Text(
                                        info.safetyCode,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        modifier = Modifier.testTag("approve_link_safety_code"),
                                    )
                                }
                                Text("Server: ${info.domain}", color = SocialColors.TextMuted, fontSize = 12.sp)
                                Text(
                                    "Key fingerprint: ${info.identityFingerprint.take(16)}…",
                                    color = SocialColors.TextMuted,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                )
                            }
                        }
                        OutlinedButton(
                            enabled = !dialogBusy,
                            onClick = {
                                scope.launch {
                                    val picked = onPickFile("Choose your .sbkey identity file") { dialogError = it }
                                    if (picked != null) {
                                        keyBytes = picked.bytes
                                        keyName = picked.name
                                        dialogError = null
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Outlined.FolderOpen, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(keyName ?: "Choose .sbkey identity file")
                        }
                        PassphraseField(
                            state = keyPass,
                            label = "Identity file passphrase (if set)",
                            enabled = !dialogBusy,
                        )
                    }
                    if (!dialogError.isNullOrBlank()) {
                        Text(dialogError!!, color = SocialColors.Danger, fontSize = 12.5.sp)
                    }
                }
            },
            confirmButton = {
                if (inspection == null) {
                    Button(
                        enabled = !dialogBusy && codeInput.trim().isNotEmpty(),
                        onClick = {
                            scope.launch {
                                dialogBusy = true
                                dialogError = null
                                runCatching { account.recovery.inspectLinkCode(codeInput.trim()) }
                                    .onSuccess { inspection = it }
                                    .onFailure { e -> dialogError = e.message ?: "Invalid or expired link code." }
                                dialogBusy = false
                            }
                        },
                    ) { Text("Inspect code") }
                } else {
                    Button(
                        enabled = !dialogBusy && keyBytes != null,
                        onClick = {
                            val info = inspection ?: return@Button
                            val bytes = keyBytes ?: return@Button
                            scope.launch {
                                dialogBusy = true
                                dialogError = null
                                runCatching { account.recovery.approveLinkCode(info.code, bytes, keyPass.text.toString()) }
                                    .onSuccess {
                                        showLinkApproveDialog = false
                                        onToast("Approved new device")
                                    }
                                    .onFailure { e -> dialogError = e.message ?: "Could not approve device." }
                                dialogBusy = false
                            }
                        },
                    ) { Text("Approve device") }
                }
            },
            dismissButton = {
                TextButton(enabled = !dialogBusy, onClick = ::closeAndCancel) {
                    Text(if (inspection == null) "Cancel" else "Reject")
                }
            },
        )
    }

    // 2. Export pinned identity (.sbkey)
    if (showExportDialog) {
        var keyBytes by remember { mutableStateOf<ByteArray?>(null) }
        var keyName by remember { mutableStateOf<String?>(null) }
        val inPass = remember { TextFieldState() }
        val outPass = remember { TextFieldState() }
        val outPassConfirm = remember { TextFieldState() }
        var dialogError by remember { mutableStateOf<String?>(null) }
        var dialogBusy by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!dialogBusy) showExportDialog = false },
            title = { Text("Export pinned identity") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Creates an updated .sbkey carrying this server’s pinned keys and latest account log head.",
                        color = SocialColors.TextMuted,
                        fontSize = 13.sp,
                    )
                    OutlinedButton(
                        enabled = !dialogBusy,
                        onClick = {
                            scope.launch {
                                val picked = onPickFile("Choose current .sbkey file") { dialogError = it }
                                if (picked != null) {
                                    keyBytes = picked.bytes
                                    keyName = picked.name
                                    dialogError = null
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(keyName ?: "Choose current .sbkey") }
                    PassphraseField(state = inPass, label = "Current key passphrase (if set)", enabled = !dialogBusy)
                    NewPassphraseFields(state = outPass, confirmation = outPassConfirm, label = "Export passphrase (optional)", enabled = !dialogBusy)
                    if (!dialogError.isNullOrBlank()) Text(dialogError!!, color = SocialColors.Danger, fontSize = 12.5.sp)
                }
            },
            confirmButton = {
                Button(
                    enabled = !dialogBusy && keyBytes != null && outPassConfirm.matches(outPass),
                    onClick = {
                        val bytes = keyBytes ?: return@Button
                        scope.launch {
                            dialogBusy = true
                            dialogError = null
                            runCatching {
                                account.recovery.exportIdentityFile(bytes, inPass.text.toString(), outPass.text.toString())
                            }.onSuccess { exported ->
                                val addr = runCatching { account.profile.summary().address }.getOrDefault("account")
                                val safe = addr.replace(Regex("[^a-zA-Z0-9._@-]"), "_")
                                val saved = onSaveFile("$safe-pinned.sbkey", exported)
                                if (saved != null) {
                                    showExportDialog = false
                                    onToast("Saved pinned identity to $saved")
                                }
                            }.onFailure { e -> dialogError = e.message ?: "Export failed." }
                            dialogBusy = false
                        }
                    },
                ) { Text("Export .sbkey") }
            },
            dismissButton = {
                TextButton(enabled = !dialogBusy, onClick = { showExportDialog = false }) { Text("Cancel") }
            },
        )
    }

    // 3. Replace recovery code (via account key OR old recovery code)
    if (showReplaceRecoveryDialog) {
        var useOldCode by remember { mutableStateOf(false) }
        var oldCode by remember { mutableStateOf("") }
        var keyBytes by remember { mutableStateOf<ByteArray?>(null) }
        var keyName by remember { mutableStateOf<String?>(null) }
        val keyPass = remember { TextFieldState() }
        var dialogError by remember { mutableStateOf<String?>(null) }
        var dialogBusy by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!dialogBusy) showReplaceRecoveryDialog = false },
            title = { Text("Replace recovery code") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { useOldCode = false; dialogError = null },
                            modifier = Modifier.weight(1f),
                        ) { Text(if (!useOldCode) "• With .sbkey" else "With .sbkey") }
                        OutlinedButton(
                            onClick = { useOldCode = true; dialogError = null },
                            modifier = Modifier.weight(1f),
                        ) { Text(if (useOldCode) "• With old code" else "With old code") }
                    }
                    if (useOldCode) {
                        Text(
                            "Replacing with the old recovery code takes effect immediately with nothing left to undo.",
                            color = SocialColors.TextMuted,
                            fontSize = 12.5.sp,
                        )
                        OutlinedTextField(
                            value = oldCode,
                            onValueChange = { oldCode = it; dialogError = null },
                            label = { Text("Current recovery code") },
                            modifier = Modifier.fillMaxWidth().testTag("replace_old_recovery_field"),
                        )
                    } else {
                        Text(
                            "Replacing with your identity key generates a new recovery code. The old code remains able to undo the change during the safety window.",
                            color = SocialColors.TextMuted,
                            fontSize = 12.5.sp,
                        )
                        OutlinedButton(
                            enabled = !dialogBusy,
                            onClick = {
                                scope.launch {
                                    val picked = onPickFile("Choose .sbkey identity file") { dialogError = it }
                                    if (picked != null) {
                                        keyBytes = picked.bytes
                                        keyName = picked.name
                                        dialogError = null
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(keyName ?: "Choose .sbkey") }
                        PassphraseField(state = keyPass, label = "Key passphrase (if set)", enabled = !dialogBusy)
                    }
                    if (!dialogError.isNullOrBlank()) Text(dialogError!!, color = SocialColors.Danger, fontSize = 12.5.sp)
                }
            },
            confirmButton = {
                Button(
                    enabled = !dialogBusy && if (useOldCode) oldCode.trim().isNotEmpty() else keyBytes != null,
                    onClick = {
                        scope.launch {
                            dialogBusy = true
                            dialogError = null
                            runCatching {
                                if (useOldCode) {
                                    account.recovery.replaceRecoveryCodeWithOld(oldCode.trim())
                                } else {
                                    account.recovery.replaceRecoveryCodeWithKey(keyBytes!!, keyPass.text.toString())
                                }
                            }.onSuccess { fresh ->
                                showReplaceRecoveryDialog = false
                                recoveryAcknowledged = false
                                newRecoveryCode = fresh
                            }.onFailure { e -> dialogError = e.message ?: "Could not replace recovery code." }
                            dialogBusy = false
                        }
                    },
                ) { Text("Generate new code") }
            },
            dismissButton = {
                TextButton(enabled = !dialogBusy, onClick = { showReplaceRecoveryDialog = false }) { Text("Cancel") }
            },
        )
    }

    // 4. Recovery preview + same-server / cross-server recovery
    if (showRecoveryDialog) {
        var codeInput by remember { mutableStateOf("") }
        var preview by remember { mutableStateOf<RecoveryPreview?>(null) }
        var selectedOverrideSeq by remember { mutableStateOf<Long?>(null) }
        var selectedRevoke by remember { mutableStateOf<Set<String>>(emptySet()) }
        var moveToNewServer by remember { mutableStateOf(false) }
        var targetAddress by remember { mutableStateOf("") }
        var keyBytes by remember { mutableStateOf<ByteArray?>(null) }
        var keyName by remember { mutableStateOf<String?>(null) }
        val keyPass = remember { TextFieldState() }
        val sealPass = remember { TextFieldState() }
        val sealPassConfirm = remember { TextFieldState() }
        var dialogError by remember { mutableStateOf<String?>(null) }
        var dialogBusy by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!dialogBusy) showRecoveryDialog = false },
            title = { Text("Recover account") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (preview == null) {
                        Text(
                            "Enter your 13-group recovery code to preview what recovery will do before making any changes.",
                            color = SocialColors.TextMuted,
                            fontSize = 13.sp,
                        )
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { codeInput = it; dialogError = null },
                            label = { Text("Recovery code") },
                            modifier = Modifier.fillMaxWidth().testTag("recovery_preview_code_field"),
                        )
                    } else {
                        val plan = preview!!
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SocialColors.SurfaceBg,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Recovery preview (no changes made yet)", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                                Text("Account: ${plan.address}", fontSize = 12.5.sp)
                                Text("Origin: ${plan.origin} · Log seq ${plan.currentSeq}", color = SocialColors.TextMuted, fontSize = 12.sp)
                                if (plan.replacedAt != null) {
                                    Text(
                                        "This recovery code was replaced at seq ${plan.replacedAt}; recovery will undo from seq ${plan.replacedAt}.",
                                        color = SocialColors.Danger,
                                        fontSize = 12.sp,
                                    )
                                }
                                Text(
                                    "Recovery generates a brand-new account identity key (.sbkey) that you must save before continuing.",
                                    color = SocialColors.TextMuted,
                                    fontSize = 12.sp,
                                )
                            }
                        }

                        if (plan.undoable.isNotEmpty()) {
                            Text("Undoable log changes:", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                            for (change in plan.undoable) {
                                val chosen = selectedOverrideSeq == change.seq
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedOverrideSeq = if (chosen) plan.replacedAt else change.seq
                                        }
                                        .padding(vertical = 2.dp),
                                ) {
                                    RadioButton(selected = chosen, onClick = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Seq ${change.seq}: ${change.kind} (${change.address})", fontSize = 12.5.sp)
                                }
                            }
                        }

                        if (plan.activeSessions.isNotEmpty()) {
                            Text("Revoke compromised sessions:", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                            for (dev in plan.activeSessions) {
                                if (dev.current) continue
                                val checked = dev.fingerprint in selectedRevoke
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedRevoke = if (checked) selectedRevoke - dev.fingerprint else selectedRevoke + dev.fingerprint
                                        }
                                        .padding(vertical = 2.dp),
                                ) {
                                    Checkbox(checked = checked, onCheckedChange = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(dev.fingerprint.take(16) + "…", fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { moveToNewServer = false },
                                modifier = Modifier.weight(1f),
                            ) { Text(if (!moveToNewServer) "• Same server" else "Same server") }
                            OutlinedButton(
                                onClick = { moveToNewServer = true },
                                modifier = Modifier.weight(1f),
                            ) { Text(if (moveToNewServer) "• New server" else "New server") }
                        }

                        if (moveToNewServer) {
                            OutlinedTextField(
                                value = targetAddress,
                                onValueChange = { targetAddress = it },
                                label = { Text("New address (user@newserver)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("recovery_new_address_field"),
                            )
                        }

                        OutlinedButton(
                            enabled = !dialogBusy,
                            onClick = {
                                scope.launch {
                                    val picked = onPickFile("Choose existing .sbkey") { dialogError = it }
                                    if (picked != null) {
                                        keyBytes = picked.bytes
                                        keyName = picked.name
                                        dialogError = null
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(keyName ?: "Choose existing .sbkey") }
                        PassphraseField(state = keyPass, label = "Existing key passphrase (if set)", enabled = !dialogBusy)
                        NewPassphraseFields(
                            state = sealPass,
                            confirmation = sealPassConfirm,
                            label = "Passphrase for new .sbkey backup (optional)",
                            enabled = !dialogBusy,
                        )
                    }
                    if (!dialogError.isNullOrBlank()) Text(dialogError!!, color = SocialColors.Danger, fontSize = 12.5.sp)
                }
            },
            confirmButton = {
                if (preview == null) {
                    Button(
                        enabled = !dialogBusy && codeInput.trim().isNotEmpty(),
                        onClick = {
                            scope.launch {
                                dialogBusy = true
                                dialogError = null
                                runCatching { account.recovery.preview(codeInput.trim()) }
                                    .onSuccess { plan ->
                                        preview = plan
                                        selectedOverrideSeq = plan.replacedAt
                                    }
                                    .onFailure { e -> dialogError = e.message ?: "Recovery preview failed." }
                                dialogBusy = false
                            }
                        },
                    ) { Text("Preview recovery") }
                } else {
                    Button(
                        enabled = !dialogBusy && keyBytes != null && sealPassConfirm.matches(sealPass) && (!moveToNewServer || targetAddress.contains("@")),
                        onClick = {
                            val bytes = keyBytes ?: return@Button
                            scope.launch {
                                dialogBusy = true
                                dialogError = null
                                runCatching {
                                    if (moveToNewServer) {
                                        val destAddr = targetAddress.trim()
                                        account.recovery.recoverToNewServer(
                                            code = codeInput.trim(),
                                            key = bytes,
                                            password = keyPass.text.toString(),
                                            sealPassword = sealPass.text.toString(),
                                            newAddress = destAddr,
                                            overrideFrom = selectedOverrideSeq,
                                            revokeFingerprints = selectedRevoke.toList(),
                                            directory = resolveDirectory(destAddr),
                                            answer = ::askTransitionQuestion,
                                        )
                                    } else {
                                        account.recovery.recoverSameServer(
                                            code = codeInput.trim(),
                                            key = bytes,
                                            password = keyPass.text.toString(),
                                            sealPassword = sealPass.text.toString(),
                                            overrideFrom = selectedOverrideSeq,
                                            revokeFingerprints = selectedRevoke.toList(),
                                            directory = directory,
                                            answer = ::askTransitionQuestion,
                                        )
                                    }
                                }.onSuccess { result ->
                                    showRecoveryDialog = false
                                    keyBackupSaved = false
                                    keyBackupError = null
                                    pendingTransition = result
                                    val safe = result.newAddress.replace(Regex("[^a-zA-Z0-9._@-]"), "_")
                                    pendingKeyBackup = "$safe-recovered.sbkey" to result.identityKey
                                }.onFailure { e -> dialogError = e.message ?: "Recovery failed." }
                                dialogBusy = false
                            }
                        },
                    ) { Text(if (moveToNewServer) "Recover & move" else "Recover here") }
                }
            },
            dismissButton = {
                TextButton(enabled = !dialogBusy, onClick = { showRecoveryDialog = false }) { Text("Cancel") }
            },
        )
    }

    // 5. Move account to another server
    if (showMoveDialog) {
        var targetAddress by remember { mutableStateOf("") }
        var keyBytes by remember { mutableStateOf<ByteArray?>(null) }
        var keyName by remember { mutableStateOf<String?>(null) }
        val keyPass = remember { TextFieldState() }
        val sealPass = remember { TextFieldState() }
        val sealPassConfirm = remember { TextFieldState() }
        var dialogError by remember { mutableStateOf<String?>(null) }
        var dialogBusy by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!dialogBusy) showMoveDialog = false },
            title = { Text("Move account to another server") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        "Consequences: your verified account log, active sessions, synced contacts and settings move to the new server. Contacts receive a signed move notice, and you must save an updated .sbkey backup for the new address.",
                        color = SocialColors.TextMuted,
                        fontSize = 12.5.sp,
                    )
                    OutlinedTextField(
                        value = targetAddress,
                        onValueChange = { targetAddress = it; dialogError = null },
                        label = { Text("New address (user@newserver)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("move_new_address_field"),
                    )
                    OutlinedButton(
                        enabled = !dialogBusy,
                        onClick = {
                            scope.launch {
                                val picked = onPickFile("Choose your .sbkey identity file") { dialogError = it }
                                if (picked != null) {
                                    keyBytes = picked.bytes
                                    keyName = picked.name
                                    dialogError = null
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(keyName ?: "Choose .sbkey identity file") }
                    PassphraseField(state = keyPass, label = "Key passphrase (if set)", enabled = !dialogBusy)
                    NewPassphraseFields(
                        state = sealPass,
                        confirmation = sealPassConfirm,
                        label = "Passphrase for moved .sbkey backup (optional)",
                        enabled = !dialogBusy,
                    )
                    if (!dialogError.isNullOrBlank()) Text(dialogError!!, color = SocialColors.Danger, fontSize = 12.5.sp)
                }
            },
            confirmButton = {
                Button(
                    enabled = !dialogBusy && keyBytes != null && targetAddress.contains("@") && sealPassConfirm.matches(sealPass),
                    onClick = {
                        val bytes = keyBytes ?: return@Button
                        val destAddr = targetAddress.trim()
                        scope.launch {
                            dialogBusy = true
                            dialogError = null
                            runCatching {
                                account.recovery.moveAccount(
                                    key = bytes,
                                    password = keyPass.text.toString(),
                                    sealPassword = sealPass.text.toString(),
                                    newAddress = destAddr,
                                    directory = resolveDirectory(destAddr),
                                    answer = ::askTransitionQuestion,
                                )
                            }.onSuccess { result ->
                                showMoveDialog = false
                                keyBackupSaved = false
                                keyBackupError = null
                                pendingTransition = result
                                val safe = result.newAddress.replace(Regex("[^a-zA-Z0-9._@-]"), "_")
                                pendingKeyBackup = "$safe-moved.sbkey" to result.identityKey
                            }.onFailure { e -> dialogError = e.message ?: "Account move failed." }
                            dialogBusy = false
                        }
                    },
                ) { Text("Move account") }
            },
            dismissButton = {
                TextButton(enabled = !dialogBusy, onClick = { showMoveDialog = false }) { Text("Cancel") }
            },
        )
    }

    // 6. Rotate account key or root secret
    if (showRotateKeyDialog) {
        var keyBytes by remember { mutableStateOf<ByteArray?>(null) }
        var keyName by remember { mutableStateOf<String?>(null) }
        val keyPass = remember { TextFieldState() }
        val sealPass = remember { TextFieldState() }
        val sealPassConfirm = remember { TextFieldState() }
        val newAcctPass = remember { TextFieldState() }
        var dialogError by remember { mutableStateOf<String?>(null) }
        var dialogBusy by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!dialogBusy) showRotateKeyDialog = false },
            title = { Text("Rotate keys") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Root secret generation", fontWeight = FontWeight.Medium, fontSize = 13.5.sp)
                    OutlinedButton(
                        enabled = !dialogBusy,
                        onClick = {
                            scope.launch {
                                dialogBusy = true
                                dialogError = null
                                runCatching { account.recovery.rotateRootSecret() }
                                    .onSuccess { seq ->
                                        showRotateKeyDialog = false
                                        onToast("Rotated root secret (log seq $seq)")
                                    }
                                    .onFailure { e -> dialogError = e.message ?: "Root secret rotation failed." }
                                dialogBusy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Rotate root secret now") }
                    HorizontalDivider(color = SocialColors.Divider)
                    Text("Account identity key", fontWeight = FontWeight.Medium, fontSize = 13.5.sp)
                    Text(
                        "Replaces your account identity key with a fresh key pair. You must save the new .sbkey backup before closing.",
                        color = SocialColors.TextMuted,
                        fontSize = 12.5.sp,
                    )
                    OutlinedButton(
                        enabled = !dialogBusy,
                        onClick = {
                            scope.launch {
                                val picked = onPickFile("Choose current .sbkey") { dialogError = it }
                                if (picked != null) {
                                    keyBytes = picked.bytes
                                    keyName = picked.name
                                    dialogError = null
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(keyName ?: "Choose current .sbkey") }
                    PassphraseField(state = keyPass, label = "Current key passphrase (if set)", enabled = !dialogBusy)
                    NewPassphraseFields(
                        state = sealPass,
                        confirmation = sealPassConfirm,
                        label = "Passphrase for new .sbkey (optional)",
                        enabled = !dialogBusy,
                    )
                    PassphraseField(state = newAcctPass, label = "Current account password (if set)", enabled = !dialogBusy)
                    if (!dialogError.isNullOrBlank()) Text(dialogError!!, color = SocialColors.Danger, fontSize = 12.5.sp)
                }
            },
            confirmButton = {
                Button(
                    enabled = !dialogBusy && keyBytes != null && sealPassConfirm.matches(sealPass),
                    onClick = {
                        val bytes = keyBytes ?: return@Button
                        scope.launch {
                            dialogBusy = true
                            dialogError = null
                            runCatching {
                                account.recovery.rotateAccountKey(
                                    key = bytes,
                                    password = keyPass.text.toString(),
                                    sealPassword = sealPass.text.toString(),
                                    newAccountPassword = newAcctPass.text.toString(),
                                )
                            }.onSuccess { freshKey ->
                                showRotateKeyDialog = false
                                keyBackupSaved = false
                                keyBackupError = null
                                pendingTransition = null
                                val addr = runCatching { account.profile.summary().address }.getOrDefault("account")
                                val safe = addr.replace(Regex("[^a-zA-Z0-9._@-]"), "_")
                                pendingKeyBackup = "$safe-rotated.sbkey" to freshKey
                            }.onFailure { e -> dialogError = e.message ?: "Key rotation failed." }
                            dialogBusy = false
                        }
                    },
                ) { Text("Rotate account key") }
            },
            dismissButton = {
                TextButton(enabled = !dialogBusy, onClick = { showRotateKeyDialog = false }) { Text("Close") }
            },
        )
    }

    // Mandatory new recovery code confirmation dialog
    newRecoveryCode?.let { code ->
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text("Save your new recovery code") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Write down this recovery code and keep it safe before closing.",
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
                                text = code,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(code))
                            onToast("Copied recovery code")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy recovery code")
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = recoveryAcknowledged,
                                role = Role.Checkbox,
                                onValueChange = { recoveryAcknowledged = it },
                            ),
                    ) {
                        Checkbox(checked = recoveryAcknowledged, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Text("I have saved the new recovery code", fontSize = 13.5.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = recoveryAcknowledged,
                    onClick = {
                        newRecoveryCode = null
                        onToast("Recovery code replaced")
                    },
                ) { Text("Done") }
            },
        )
    }

    // Mandatory backup save dialog for rotated/recovered/moved identity keys
    pendingKeyBackup?.let { (suggestedName, bytes) ->
        val transition = pendingTransition
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text("Save your new identity key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (transition != null) {
                            "Account updated to ${transition.newAddress} (${transition.reconciledContacts} contacts, ${transition.reconciledSessions} active session(s) reconciled). Save your new .sbkey backup before continuing."
                        } else {
                            "Your account identity key was rotated. Save the new .sbkey backup before closing."
                        },
                        color = SocialColors.TextMuted,
                        fontSize = 13.sp,
                    )
                    keyBackupError?.let {
                        Text(it, color = SocialColors.Danger, fontSize = 12.5.sp)
                    }
                    Button(
                        enabled = !savingKeyBackup,
                        onClick = {
                            scope.launch {
                                savingKeyBackup = true
                                keyBackupError = null
                                attempt { onSaveFile(suggestedName, bytes) }
                                    .onSuccess { saved ->
                                        if (saved != null) {
                                            keyBackupSaved = true
                                            onToast("Saved $suggestedName")
                                        }
                                    }
                                    .onFailure { e ->
                                        keyBackupError = e.message ?: "Could not save key file. Choose another location."
                                    }
                                savingKeyBackup = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (savingKeyBackup) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        } else {
                            Icon(Icons.Outlined.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (keyBackupSaved) "Saved $suggestedName" else "Save $suggestedName")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = keyBackupSaved && !savingKeyBackup,
                    onClick = {
                        val tr = pendingTransition
                        pendingKeyBackup = null
                        pendingTransition = null
                        keyBackupError = null
                        if (tr != null) {
                            onAccountTransitioned?.invoke(tr)
                        }
                    },
                ) { Text("Continue") }
            },
        )
    }

    pendingQuestion?.let { q ->
        val asked = q.asked
        val cancelLabel = if (asked.optional) "Skip" else "Cancel"
        if (asked.kind == QuestionKind.Document) {
            AlertDialog(
                onDismissRequest = { q.answer.complete(null) },
                title = { Text(asked.label.ifBlank { "Server document" }) },
                text = {
                    Text(
                        asked.detail.ifBlank {
                            "Confirm that you accept the destination server’s ${asked.label.ifBlank { "document" }} to continue."
                        },
                        color = SocialColors.TextMuted,
                        fontSize = 13.sp,
                    )
                },
                dismissButton = { TextButton(onClick = { q.answer.complete(null) }) { Text(cancelLabel) } },
                confirmButton = { Button(onClick = { q.answer.complete("") }) { Text("Accept") } },
            )
        } else {
            TextPromptDialog(
                title = asked.label.ifBlank { "Server verification" },
                message = asked.detail.ifBlank { "The destination server requires this to finish." },
                label = asked.label.ifBlank { "Answer" },
                confirmFieldLabel = if (asked.kind == QuestionKind.NewPassword) "Confirm password" else null,
                obscure = asked.kind == QuestionKind.Password || asked.kind == QuestionKind.NewPassword,
                minLength = 1,
                confirmLabel = "Continue",
                dismissLabel = cancelLabel,
                error = if (asked.refused) "The server refused that answer. Try again." else null,
                onDismiss = { q.answer.complete(null) },
                onConfirm = { q.answer.complete(it) },
            )
        }
    }
}
