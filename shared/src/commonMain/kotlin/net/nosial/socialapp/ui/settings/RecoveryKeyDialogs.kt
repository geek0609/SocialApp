package net.nosial.socialapp.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.PendingLinkInspection
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.PickedFile
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.NewPassphraseFields
import net.nosial.socialapp.ui.common.PassphraseField
import net.nosial.socialapp.ui.common.matches

@Composable
internal fun ApproveDeviceLinkDialog(
    account: SocialAccount,
    onPickFile: suspend (String, (String) -> Unit) -> PickedFile?,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var codeInput by remember { mutableStateOf("") }
    var inspection by remember { mutableStateOf<PendingLinkInspection?>(null) }
    var keyBytes by remember { mutableStateOf<ByteArray?>(null) }
    var keyName by remember { mutableStateOf<String?>(null) }
    val keyPass = remember { TextFieldState() }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var dialogBusy by remember { mutableStateOf(false) }

    fun closeAndCancel() {
        inspection?.let { account.recovery.cancelLinkInspection(it.code) }
        onDismiss()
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
                        onValueChange = {
                            codeInput = it
                            dialogError = null
                        },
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
                    PassphraseField(state = keyPass, label = "Identity file passphrase (if set)", enabled = !dialogBusy)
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
                                    onDismiss()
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

@Composable
internal fun ExportPinnedIdentityDialog(
    account: SocialAccount,
    onPickFile: suspend (String, (String) -> Unit) -> PickedFile?,
    onSaveFile: suspend (suggestedName: String, bytes: ByteArray) -> String?,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var keyBytes by remember { mutableStateOf<ByteArray?>(null) }
    var keyName by remember { mutableStateOf<String?>(null) }
    val inPass = remember { TextFieldState() }
    val outPass = remember { TextFieldState() }
    val outPassConfirm = remember { TextFieldState() }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var dialogBusy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!dialogBusy) onDismiss() },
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
                                onDismiss()
                                onToast("Saved pinned identity to $saved")
                            }
                        }.onFailure { e -> dialogError = e.message ?: "Export failed." }
                        dialogBusy = false
                    }
                },
            ) { Text("Export .sbkey") }
        },
        dismissButton = {
            TextButton(enabled = !dialogBusy, onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
internal fun ReplaceRecoveryCodeDialog(
    account: SocialAccount,
    onPickFile: suspend (String, (String) -> Unit) -> PickedFile?,
    onDismiss: () -> Unit,
    onGenerated: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var useOldCode by remember { mutableStateOf(false) }
    var oldCode by remember { mutableStateOf("") }
    var keyBytes by remember { mutableStateOf<ByteArray?>(null) }
    var keyName by remember { mutableStateOf<String?>(null) }
    val keyPass = remember { TextFieldState() }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var dialogBusy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!dialogBusy) onDismiss() },
        title = { Text("Replace recovery code") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            useOldCode = false
                            dialogError = null
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text(if (!useOldCode) "• With .sbkey" else "With .sbkey") }
                    OutlinedButton(
                        onClick = {
                            useOldCode = true
                            dialogError = null
                        },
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
                        onValueChange = {
                            oldCode = it
                            dialogError = null
                        },
                        label = { Text("Current recovery code") },
                        modifier = Modifier.fillMaxWidth().testTag("replace_old_recovery_field"),
                    )
                } else {
                    Text(
                        "Replacing with your identity key generates a new recovery code. The old code remains able to " +
                            "undo the change during the safety window.",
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
                        }.onSuccess { fresh -> onGenerated(fresh) }
                            .onFailure { e -> dialogError = e.message ?: "Could not replace recovery code." }
                        dialogBusy = false
                    }
                },
            ) { Text("Generate new code") }
        },
        dismissButton = {
            TextButton(enabled = !dialogBusy, onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
internal fun RotateKeysDialog(
    account: SocialAccount,
    onPickFile: suspend (String, (String) -> Unit) -> PickedFile?,
    onDismiss: () -> Unit,
    onRotatedAccountKey: (suggestedName: String, freshKey: ByteArray) -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var keyBytes by remember { mutableStateOf<ByteArray?>(null) }
    var keyName by remember { mutableStateOf<String?>(null) }
    val keyPass = remember { TextFieldState() }
    val sealPass = remember { TextFieldState() }
    val sealPassConfirm = remember { TextFieldState() }
    val newAcctPass = remember { TextFieldState() }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var dialogBusy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!dialogBusy) onDismiss() },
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
                                    onDismiss()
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
                            val addr = runCatching { account.profile.summary().address }.getOrDefault("account")
                            val safe = addr.replace(Regex("[^a-zA-Z0-9._@-]"), "_")
                            onRotatedAccountKey("$safe-rotated.sbkey", freshKey)
                        }.onFailure { e -> dialogError = e.message ?: "Key rotation failed." }
                        dialogBusy = false
                    }
                },
            ) { Text("Rotate account key") }
        },
        dismissButton = {
            TextButton(enabled = !dialogBusy, onClick = onDismiss) { Text("Close") }
        },
    )
}
