package net.nosial.socialapp.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.AccountTransitionResult
import net.nosial.socialapp.model.QuestionKind
import net.nosial.socialapp.model.RecoveryPreview
import net.nosial.socialapp.model.ServerQuestion
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.PickedFile
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.NewPassphraseFields
import net.nosial.socialapp.ui.common.PassphraseField
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.matches

@Composable
internal fun RecoverAccountDialog(
    account: SocialAccount,
    directory: String,
    resolveDirectory: (String) -> String,
    onPickFile: suspend (String, (String) -> Unit) -> PickedFile?,
    askQuestion: suspend (ServerQuestion) -> String?,
    onDismiss: () -> Unit,
    onRecovered: (AccountTransitionResult) -> Unit,
) {
    val scope = rememberCoroutineScope()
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
        onDismissRequest = { if (!dialogBusy) onDismiss() },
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
                        onValueChange = {
                            codeInput = it
                            dialogError = null
                        },
                        label = { Text("Recovery code") },
                        modifier = Modifier.fillMaxWidth().testTag("recovery_preview_code_field"),
                    )
                } else {
                    val plan = preview!!
                    RecoveryPreviewDetails(
                        plan = plan,
                        selectedOverrideSeq = selectedOverrideSeq,
                        onSelectOverrideSeq = { selectedOverrideSeq = it },
                        selectedRevoke = selectedRevoke,
                        onToggleRevoke = { fp ->
                            selectedRevoke = if (fp in selectedRevoke) selectedRevoke - fp else selectedRevoke + fp
                        },
                    )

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
                    enabled = !dialogBusy &&
                        keyBytes != null &&
                        sealPassConfirm.matches(sealPass) &&
                        (!moveToNewServer || targetAddress.contains("@")),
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
                                        answer = askQuestion,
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
                                        answer = askQuestion,
                                    )
                                }
                            }.onSuccess(onRecovered)
                                .onFailure { e -> dialogError = e.message ?: "Recovery failed." }
                            dialogBusy = false
                        }
                    },
                ) { Text(if (moveToNewServer) "Recover & move" else "Recover here") }
            }
        },
        dismissButton = {
            TextButton(enabled = !dialogBusy, onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun RecoveryPreviewDetails(
    plan: RecoveryPreview,
    selectedOverrideSeq: Long?,
    onSelectOverrideSeq: (Long?) -> Unit,
    selectedRevoke: Set<String>,
    onToggleRevoke: (String) -> Unit,
) {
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
                    .clickable { onSelectOverrideSeq(if (chosen) plan.replacedAt else change.seq) }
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
                    .clickable { onToggleRevoke(dev.fingerprint) }
                    .padding(vertical = 2.dp),
            ) {
                Checkbox(checked = checked, onCheckedChange = null)
                Spacer(Modifier.width(6.dp))
                Text(dev.fingerprint.take(16) + "…", fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            }
        }
    }
}

@Composable
internal fun MoveAccountDialog(
    account: SocialAccount,
    resolveDirectory: (String) -> String,
    onPickFile: suspend (String, (String) -> Unit) -> PickedFile?,
    askQuestion: suspend (ServerQuestion) -> String?,
    onDismiss: () -> Unit,
    onMoved: (AccountTransitionResult) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var targetAddress by remember { mutableStateOf("") }
    var keyBytes by remember { mutableStateOf<ByteArray?>(null) }
    var keyName by remember { mutableStateOf<String?>(null) }
    val keyPass = remember { TextFieldState() }
    val sealPass = remember { TextFieldState() }
    val sealPassConfirm = remember { TextFieldState() }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var dialogBusy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!dialogBusy) onDismiss() },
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
                    onValueChange = {
                        targetAddress = it
                        dialogError = null
                    },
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
                                answer = askQuestion,
                            )
                        }.onSuccess(onMoved)
                            .onFailure { e -> dialogError = e.message ?: "Account move failed." }
                        dialogBusy = false
                    }
                },
            ) { Text("Move account") }
        },
        dismissButton = {
            TextButton(enabled = !dialogBusy, onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
internal fun MandatoryRecoveryCodeDialog(
    code: String,
    onDone: () -> Unit,
    onToast: (String) -> Unit,
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var acknowledged by remember(code) { mutableStateOf(false) }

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
                            value = acknowledged,
                            role = Role.Checkbox,
                            onValueChange = { acknowledged = it },
                        ),
                ) {
                    Checkbox(checked = acknowledged, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    Text("I have saved the new recovery code", fontSize = 13.5.sp)
                }
            }
        },
        confirmButton = {
            Button(enabled = acknowledged, onClick = onDone) { Text("Done") }
        },
    )
}

@Composable
internal fun MandatoryKeyBackupDialog(
    suggestedName: String,
    bytes: ByteArray,
    transition: AccountTransitionResult?,
    onSaveFile: suspend (suggestedName: String, bytes: ByteArray) -> String?,
    onContinue: () -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var keyBackupSaved by remember(suggestedName) { mutableStateOf(false) }
    var savingKeyBackup by remember(suggestedName) { mutableStateOf(false) }
    var keyBackupError by remember(suggestedName) { mutableStateOf<String?>(null) }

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
                keyBackupError?.let { Text(it, color = SocialColors.Danger, fontSize = 12.5.sp) }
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
            Button(enabled = keyBackupSaved && !savingKeyBackup, onClick = onContinue) { Text("Continue") }
        },
    )
}

@Composable
internal fun TransitionQuestionDialog(question: TransitionQuestion) {
    val asked = question.asked
    val cancelLabel = if (asked.optional) "Skip" else "Cancel"
    if (asked.kind == QuestionKind.Document) {
        AlertDialog(
            onDismissRequest = { question.answer.complete(null) },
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
            dismissButton = { TextButton(onClick = { question.answer.complete(null) }) { Text(cancelLabel) } },
            confirmButton = { Button(onClick = { question.answer.complete("") }) { Text("Accept") } },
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
            onDismiss = { question.answer.complete(null) },
            onConfirm = { question.answer.complete(it) },
        )
    }
}
