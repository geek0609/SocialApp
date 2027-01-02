package net.nosial.socialapp.ui.settings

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.ServerDoc
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.NewPassphraseFields
import net.nosial.socialapp.ui.common.PassphraseField
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.matches

@Composable
internal fun AccountSecurityDialogs(
    account: SocialAccount,
    viewingDoc: ServerDoc?,
    onDismissDoc: () -> Unit,
    showSetPassword: Boolean,
    onDismissSetPassword: () -> Unit,
    showChangePassword: Boolean,
    onDismissChangePassword: () -> Unit,
    showRemovePassword: Boolean,
    onDismissRemovePassword: () -> Unit,
    showEnableOtp: Boolean,
    onDismissEnableOtp: () -> Unit,
    onOtpSecretCreated: (String) -> Unit,
    otpSecret: String?,
    onDismissOtpSecret: () -> Unit,
    showDisableOtp: Boolean,
    onDismissDisableOtp: () -> Unit,
    showScheduleErase: Boolean,
    onDismissScheduleErase: () -> Unit,
    onRefresh: () -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()

    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    viewingDoc?.let { doc ->
        AlertDialog(
            onDismissRequest = onDismissDoc,
            title = { Text(doc.title.ifBlank { doc.kind }) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text(doc.content.ifBlank { "No content available." }, fontSize = 13.sp)
                }
            },
            dismissButton = { TextButton(onClick = onDismissDoc) { Text("Close") } },
            confirmButton = {
                Button(onClick = {
                    val kind = doc.kind
                    scope.launch {
                        attempt { account.security.acceptServerDocument(kind) }
                            .onSuccess {
                                onToast("Accepted ${doc.title.ifBlank { kind }}")
                                onDismissDoc()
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
            onDismiss = onDismissSetPassword,
            onConfirm = { pass ->
                onDismissSetPassword()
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
            onDismiss = onDismissChangePassword,
            onConfirm = { current, next ->
                onDismissChangePassword()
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
            onDismiss = onDismissRemovePassword,
            onConfirm = { current ->
                onDismissRemovePassword()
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
            onDismiss = onDismissEnableOtp,
            onConfirm = { pass ->
                onDismissEnableOtp()
                scope.launch {
                    attempt { account.security.enableOtp(pass) }
                        .onSuccess(onOtpSecretCreated)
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
                    Text(
                        "Add this secret to your authenticator app now. You won’t see it again.",
                        fontSize = 13.sp,
                        color = SocialColors.TextMuted,
                    )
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
            confirmButton = { Button(enabled = acknowledged, onClick = onDismissOtpSecret) { Text("Done") } },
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
            onDismiss = onDismissDisableOtp,
            onConfirm = { code, pass ->
                onDismissDisableOtp()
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
            onDismiss = onDismissScheduleErase,
            onConfirm = { pass, code ->
                onDismissScheduleErase()
                scope.launch {
                    attempt { account.security.scheduleErase(pass, code) }
                        .onSuccess { at ->
                            onToast("Deletion scheduled for ${PlatformEnv.formatMarkupTime(at)}")
                            onRefresh()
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
