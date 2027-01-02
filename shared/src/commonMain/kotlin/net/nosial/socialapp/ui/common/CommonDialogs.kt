package net.nosial.socialapp.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.PortablePreview
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.theme.SocialColors

/** With [confirmFieldLabel], what is typed has to be typed twice. */
@Composable
fun TextPromptDialog(
    title: String,
    label: String,
    message: String? = null,
    confirmFieldLabel: String? = null,
    minLength: Int = 0,
    hint: String = "",
    initial: String = "",
    confirmLabel: String = "Save",
    dismissLabel: String = "Cancel",
    obscure: Boolean = false,
    singleLine: Boolean = true,
    busy: Boolean = false,
    error: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val state = remember(initial, obscure) { TextFieldState(initial) }
    val confirmation = remember(initial, obscure) { TextFieldState() }

    fun ready() = !busy && state.text.length >= minLength && (confirmFieldLabel == null || confirmation.matches(state))

    fun submit() {
        if (ready()) onConfirm(state.text.toString())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (message != null) {
                    Text(message, color = SocialColors.TextMuted, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                }
                if (confirmFieldLabel != null) {
                    NewPassphraseFields(state, confirmation, label, confirmFieldLabel, enabled = !busy, onDone = ::submit)
                } else if (obscure) {
                    PassphraseField(state, label, enabled = !busy, onDone = ::submit)
                } else {
                    OutlinedTextField(
                        state = state,
                        label = { Text(label) },
                        enabled = !busy,
                        placeholder = if (hint.isNotEmpty()) ({ Text(hint) }) else null,
                        lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
                        keyboardOptions = KeyboardOptions(imeAction = if (singleLine) ImeAction.Done else ImeAction.Default),
                        onKeyboardAction = { submit() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = SocialColors.Danger, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(enabled = ready(), onClick = ::submit) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(dismissLabel) }
        },
    )
}

@Composable
fun PortablePreviewDialog(
    preview: PortablePreview,
    onDismiss: () -> Unit,
) {
    val badgeColor = if (preview.verified) SocialColors.Verified else SocialColors.Danger
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (preview.verified) Icons.Outlined.VerifiedUser else Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = preview.title.ifBlank { "Socialbox ${preview.kind}" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeColor.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = "${preview.kind.uppercase()} · ${preview.status}",
                        color = badgeColor,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                if (preview.summary.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(preview.summary, color = SocialColors.TextMuted, fontSize = 13.sp)
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = SocialColors.Divider)
                SelectionContainer {
                    Text(
                        text = preview.body.ifBlank { "(Empty content)" },
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun PortableFileInspectorHost(
    pendingBytes: ByteArray?,
    account: SocialAccount?,
    backend: SocialBackend,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<PortablePreview?>(null) }
    var askPassphrase by remember { mutableStateOf(false) }
    var opening by remember { mutableStateOf<Job?>(null) }
    var checking by remember { mutableStateOf(false) }
    var passphraseError by remember { mutableStateOf<String?>(null) }

    suspend fun open(bytes: ByteArray, passphrase: String) =
        if (account != null) {
            account.backups.verifyPortableFile(bytes, passphrase)
        } else {
            withContext(Dispatchers.Default) { backend.inspectPortableFile(bytes, passphrase) }
        }

    LaunchedEffect(pendingBytes) {
        opening?.cancel()
        checking = false
        preview = null
        askPassphrase = false
        passphraseError = null
        if (pendingBytes == null) return@LaunchedEffect
        attempt { open(pendingBytes, "") }
            .onSuccess { preview = it }
            .onFailure { askPassphrase = true }
    }

    if (askPassphrase && pendingBytes != null) {
        TextPromptDialog(
            title = "File passphrase",
            label = "Passphrase (if encrypted)",
            obscure = true,
            confirmLabel = "Open",
            busy = checking,
            error = passphraseError,
            onDismiss = {
                opening?.cancel()
                checking = false
                askPassphrase = false
                onDone()
            },
            onConfirm = { passphrase ->
                passphraseError = null
                checking = true
                opening = scope.launch {
                    attempt { open(pendingBytes, passphrase) }
                        .onSuccess {
                            askPassphrase = false
                            preview = it
                        }
                        .onFailure { e ->
                            passphraseError = "Could not open this file: ${e.message ?: "invalid format"}"
                        }
                    checking = false
                }
            },
        )
    }

    preview?.let { item ->
        PortablePreviewDialog(
            preview = item,
            onDismiss = {
                preview = null
                onDone()
            },
        )
    }
}
