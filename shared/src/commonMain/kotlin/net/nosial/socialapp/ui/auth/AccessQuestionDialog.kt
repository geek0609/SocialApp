package net.nosial.socialapp.ui.auth

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.model.QuestionKind
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.TextPromptDialog

@Composable
internal fun QuestionDialog(pending: PendingQuestion) {
    val asked = pending.asked
    val refused = asked.refused
    val cancelLabel = if (asked.optional) "Skip" else "Cancel"
    val onDismiss: () -> Unit = { pending.answer.complete(null) }
    val onConfirm: (String) -> Unit = { pending.answer.complete(it) }
    when (asked.kind) {
        QuestionKind.Password -> TextPromptDialog(
            title = asked.label.ifBlank { "Account password" },
            message = "This account has a password. Enter it to sign in.",
            label = "Password",
            obscure = true,
            minLength = 1,
            confirmLabel = "Continue",
            dismissLabel = cancelLabel,
            error = if (refused) "That password is wrong." else null,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )
        QuestionKind.NewPassword -> TextPromptDialog(
            title = asked.label.ifBlank { "Choose an account password" },
            message = if (asked.optional) {
                "You can optionally protect this account with a password on new devices."
            } else {
                "This server requires one. You’ll enter it each time you sign in on a new device."
            },
            label = "Password",
            confirmFieldLabel = "Confirm password",
            obscure = true,
            minLength = 1,
            confirmLabel = "Continue",
            dismissLabel = cancelLabel,
            error = if (refused) "The server refused that password." else null,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )
        QuestionKind.Code -> TextPromptDialog(
            title = asked.label.ifBlank { "One-time code" },
            message = "Enter the code from your authenticator app.",
            label = "Code",
            minLength = 1,
            confirmLabel = "Continue",
            dismissLabel = cancelLabel,
            error = if (refused) "That code is wrong." else null,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )
        QuestionKind.Invitation -> TextPromptDialog(
            title = asked.label.ifBlank { "Invitation code" },
            message = "This server requires an invitation code to register.",
            label = "Invitation code",
            minLength = 1,
            confirmLabel = "Continue",
            dismissLabel = cancelLabel,
            error = if (refused) "That invitation code was refused." else null,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )
        QuestionKind.Document -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(asked.label.ifBlank { "Server document" }) },
            text = {
                Text(
                    "Confirm that you accept the server’s ${asked.label.ifBlank { "document" }} to continue.",
                    color = SocialColors.TextMuted,
                    fontSize = 13.sp,
                )
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(cancelLabel) } },
            confirmButton = { Button(onClick = { onConfirm("") }) { Text("Accept") } },
        )
        QuestionKind.ProfileField -> TextPromptDialog(
            title = asked.label.ifBlank { "Profile information" },
            message = if (asked.optional) "Optional profile detail requested by the server." else "Required by this server to finish registration.",
            label = asked.label.ifBlank { "Value" },
            minLength = 1,
            confirmLabel = "Continue",
            dismissLabel = cancelLabel,
            error = if (refused) "The server refused that value." else null,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )
        QuestionKind.Text -> TextPromptDialog(
            title = asked.label.ifBlank { "Server verification" },
            message = asked.detail.ifBlank { "Enter the verification response requested by the server." },
            label = asked.label.ifBlank { "Response" },
            minLength = 1,
            confirmLabel = "Continue",
            dismissLabel = cancelLabel,
            error = if (refused) "That response was refused." else null,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )
    }
}
