package net.nosial.socialapp.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoveUp
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import net.nosial.socialapp.model.AccountTransitionResult
import net.nosial.socialapp.model.ServerQuestion
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.PickedFile
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.pickFile

private class TransitionQuestion(val asked: ServerQuestion) {
    val answer = CompletableDeferred<String?>()
}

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
    var expanded by remember { mutableStateOf(false) }

    var showLinkApproveDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showReplaceRecoveryDialog by remember { mutableStateOf(false) }
    var showRecoveryDialog by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showRotateKeyDialog by remember { mutableStateOf(false) }

    var newRecoveryCode by remember { mutableStateOf<String?>(null) }
    var pendingKeyBackup by remember { mutableStateOf<Pair<String, ByteArray>?>(null) }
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
                    modifier = Modifier.clickable { showLinkApproveDialog = true },
                )
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Save, null) },
                    headlineContent = { Text("Export pinned identity (.sbkey)") },
                    supportingContent = { Text("Embed current server keys and log head into an updated backup", color = SocialColors.TextMuted) },
                    modifier = Modifier.clickable { showExportDialog = true },
                )
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Key, null) },
                    headlineContent = { Text("Replace recovery code") },
                    supportingContent = { Text("Generate a new 13-group recovery code using your key or old code", color = SocialColors.TextMuted) },
                    modifier = Modifier.clickable { showReplaceRecoveryDialog = true },
                )
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Restore, null) },
                    headlineContent = { Text("Recover account") },
                    supportingContent = {
                        Text(
                            "Preview recovery consequences, undo changes, revoke sessions, or recover to a new server",
                            color = SocialColors.TextMuted,
                        )
                    },
                    modifier = Modifier.clickable { showRecoveryDialog = true },
                )
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.MoveUp, null) },
                    headlineContent = { Text("Move account to another server") },
                    supportingContent = {
                        Text(
                            "Transfer account log, contacts, sessions and synced state to a new address",
                            color = SocialColors.TextMuted,
                        )
                    },
                    modifier = Modifier.clickable { showMoveDialog = true },
                )
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Refresh, null) },
                    headlineContent = { Text("Rotate keys") },
                    supportingContent = {
                        Text("Rotate the account identity key or start a fresh root secret generation", color = SocialColors.TextMuted)
                    },
                    modifier = Modifier.clickable { showRotateKeyDialog = true },
                )
            }
        }
    }

    if (showLinkApproveDialog) {
        ApproveDeviceLinkDialog(
            account = account,
            onPickFile = onPickFile,
            onDismiss = { showLinkApproveDialog = false },
            onToast = onToast,
        )
    }

    if (showExportDialog) {
        ExportPinnedIdentityDialog(
            account = account,
            onPickFile = onPickFile,
            onSaveFile = onSaveFile,
            onDismiss = { showExportDialog = false },
            onToast = onToast,
        )
    }

    if (showReplaceRecoveryDialog) {
        ReplaceRecoveryCodeDialog(
            account = account,
            onPickFile = onPickFile,
            onDismiss = { showReplaceRecoveryDialog = false },
            onGenerated = { fresh ->
                showReplaceRecoveryDialog = false
                newRecoveryCode = fresh
            },
        )
    }

    if (showRecoveryDialog) {
        RecoverAccountDialog(
            account = account,
            directory = directory,
            resolveDirectory = resolveDirectory,
            onPickFile = onPickFile,
            askQuestion = ::askTransitionQuestion,
            onDismiss = { showRecoveryDialog = false },
            onRecovered = { result ->
                showRecoveryDialog = false
                pendingTransition = result
                val safe = result.newAddress.replace(Regex("[^a-zA-Z0-9._@-]"), "_")
                pendingKeyBackup = "$safe-recovered.sbkey" to result.identityKey
            },
        )
    }

    if (showMoveDialog) {
        MoveAccountDialog(
            account = account,
            resolveDirectory = resolveDirectory,
            onPickFile = onPickFile,
            askQuestion = ::askTransitionQuestion,
            onDismiss = { showMoveDialog = false },
            onMoved = { result ->
                showMoveDialog = false
                pendingTransition = result
                val safe = result.newAddress.replace(Regex("[^a-zA-Z0-9._@-]"), "_")
                pendingKeyBackup = "$safe-moved.sbkey" to result.identityKey
            },
        )
    }

    if (showRotateKeyDialog) {
        RotateKeysDialog(
            account = account,
            onPickFile = onPickFile,
            onDismiss = { showRotateKeyDialog = false },
            onRotatedAccountKey = { suggestedName, freshKey ->
                showRotateKeyDialog = false
                pendingTransition = null
                pendingKeyBackup = suggestedName to freshKey
            },
            onToast = onToast,
        )
    }

    newRecoveryCode?.let { code ->
        MandatoryRecoveryCodeDialog(
            code = code,
            onDone = {
                newRecoveryCode = null
                onToast("Recovery code replaced")
            },
            onToast = onToast,
        )
    }

    pendingKeyBackup?.let { (suggestedName, bytes) ->
        MandatoryKeyBackupDialog(
            suggestedName = suggestedName,
            bytes = bytes,
            transition = pendingTransition,
            onSaveFile = onSaveFile,
            onContinue = {
                val tr = pendingTransition
                pendingKeyBackup = null
                pendingTransition = null
                if (tr != null) onAccountTransitioned?.invoke(tr)
            },
            onToast = onToast,
        )
    }

    pendingQuestion?.let { q ->
        TransitionQuestionDialog(asked = q.asked, onAnswer = { q.answer.complete(it) })
    }
}
