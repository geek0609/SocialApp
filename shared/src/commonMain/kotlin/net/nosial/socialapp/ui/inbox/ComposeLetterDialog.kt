package net.nosial.socialapp.ui.inbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.DeliveryOutcome
import net.nosial.socialapp.model.FileItem
import net.nosial.socialapp.model.Letter
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.formatBytes

data class MailComposeRequest(
    val initialLetter: Letter = Letter(),
    val replyToId: String = "",
    val replyAllToId: String = "",
    val forwardOfId: String = "",
    val forwardAttachmentCount: Int = 0,
)

@Composable
fun ComposeLetterDialog(
    account: SocialAccount,
    request: MailComposeRequest,
    sending: Boolean,
    error: String?,
    deliveryOutcomes: List<DeliveryOutcome>,
    onDismiss: () -> Unit,
    onSavedDraft: (String) -> Unit,
    onQueueSend: (letter: Letter, replyToId: String, replyAllToId: String, forwardOfId: String) -> Unit,
    onRetryFailed: (letter: Letter, failedRecipients: List<String>) -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var draftId by remember(request) { mutableStateOf(request.initialLetter.id) }
    var to by remember(request) { mutableStateOf(request.initialLetter.to) }
    var cc by remember(request) { mutableStateOf(request.initialLetter.cc) }
    var bcc by remember(request) { mutableStateOf(request.initialLetter.bcc) }
    var showCcBcc by remember(request) { mutableStateOf(request.initialLetter.cc.isNotBlank() || request.initialLetter.bcc.isNotBlank()) }
    var subject by remember(request) { mutableStateOf(request.initialLetter.subject) }
    var body by remember(request) { mutableStateOf(request.initialLetter.body) }
    var requestReceipt by remember(request) { mutableStateOf(request.initialLetter.requestReceipt) }
    var attachedRefs by remember(request) { mutableStateOf(request.initialLetter.files) }
    var showFilePicker by remember { mutableStateOf(false) }
    var driveFiles by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var savingDraft by remember { mutableStateOf(false) }

    LaunchedEffect(account, request) {
        if (request.initialLetter.files.isNotEmpty() && driveFiles.isEmpty()) {
            runCatching { account.drive.files(false) }.onSuccess { driveFiles = it }
        }
    }

    val isSimpleReply = request.replyToId.isNotEmpty()
    val isReplyAll = request.replyAllToId.isNotEmpty()
    val isForward = request.forwardOfId.isNotEmpty()
    val titleText = when {
        isReplyAll -> "Reply all"
        isSimpleReply -> "Reply"
        isForward -> "Forward"
        draftId.isNotEmpty() -> "Edit draft"
        else -> "New message"
    }

    fun currentLetter(): Letter = Letter(
        id = draftId,
        to = to.trim(),
        cc = cc.trim(),
        bcc = bcc.trim(),
        subject = subject.trim(),
        body = body.trim(),
        requestReceipt = requestReceipt,
        files = attachedRefs,
    )

    val failedRecipients = deliveryOutcomes.filter { it.status == "Failed" }.map { it.recipient }

    AlertDialog(
        onDismissRequest = { if (!sending) onDismiss() },
        title = { Text(titleText) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (error != null) {
                    Text(error, color = SocialColors.Danger, fontSize = 13.sp)
                }

                if (deliveryOutcomes.isNotEmpty()) {
                    DeliveryOutcomesCard(
                        deliveryOutcomes = deliveryOutcomes,
                        failedRecipients = failedRecipients,
                        sending = sending,
                        onRetryFailed = { onRetryFailed(currentLetter(), failedRecipients) },
                    )
                }

                if (!isSimpleReply && !isReplyAll) {
                    OutlinedTextField(
                        value = to,
                        enabled = !sending,
                        onValueChange = { to = it },
                        label = { Text("To") },
                        placeholder = { Text("alice@server, bob@server") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showCcBcc = !showCcBcc }) {
                            Text(if (showCcBcc) "Hide Cc / Bcc" else "Add Cc / Bcc")
                        }
                    }
                    if (showCcBcc) {
                        OutlinedTextField(
                            value = cc,
                            enabled = !sending,
                            onValueChange = { cc = it },
                            label = { Text("Cc") },
                            placeholder = { Text("cc@server") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = bcc,
                            enabled = !sending,
                            onValueChange = { bcc = it },
                            label = { Text("Bcc") },
                            placeholder = { Text("bcc@server") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    OutlinedTextField(
                        value = subject,
                        enabled = !sending,
                        onValueChange = { subject = it },
                        label = { Text("Subject") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(selected = false, onClick = { body = "$body<b>bold</b>" }, label = { Text("Bold") })
                    FilterChip(selected = false, onClick = { body = "$body<i>italic</i>" }, label = { Text("Italic") })
                    FilterChip(selected = false, onClick = { body = "$body<code>code</code>" }, label = { Text("Code") })
                    FilterChip(selected = false, onClick = { body = "$body<a href=\"https://\">link</a>" }, label = { Text("Link") })
                }

                OutlinedTextField(
                    value = body,
                    enabled = !sending,
                    onValueChange = { body = it },
                    label = { Text("Message") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!isSimpleReply) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            enabled = !sending,
                            onClick = {
                                scope.launch {
                                    runCatching { account.drive.files(false) }
                                        .onSuccess {
                                            driveFiles = it
                                            showFilePicker = true
                                        }
                                        .onFailure { onToast("Could not load files: ${it.message}") }
                                }
                            },
                        ) {
                            Icon(Icons.Outlined.AttachFile, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Attach")
                        }
                        if (request.forwardAttachmentCount > 0) {
                            Text(
                                "+${request.forwardAttachmentCount} forwarded",
                                color = SocialColors.TextMuted,
                                fontSize = 12.sp,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text("Read receipt", fontSize = 12.sp, color = SocialColors.TextMuted)
                        Switch(
                            checked = requestReceipt,
                            enabled = !sending,
                            onCheckedChange = { requestReceipt = it },
                        )
                    }

                    if (attachedRefs.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (ref in attachedRefs) {
                                val label = driveFiles.find { "${it.host}/${it.id}" == ref }?.name
                                    ?: ref.substringAfterLast('/').take(10)
                                InputChip(
                                    selected = true,
                                    onClick = { attachedRefs = attachedRefs - ref },
                                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    trailingIcon = { Icon(Icons.Outlined.Close, "Remove attachment", modifier = Modifier.size(14.dp)) },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isSimpleReply && !isReplyAll && !isForward) {
                    OutlinedButton(
                        enabled = !sending && !savingDraft,
                        onClick = {
                            savingDraft = true
                            scope.launch {
                                runCatching { account.mail.saveDraft(currentLetter()) }
                                    .onSuccess { savedId ->
                                        draftId = savedId
                                        onSavedDraft(savedId)
                                    }
                                    .onFailure { onToast("Could not save draft: ${it.message}") }
                                savingDraft = false
                            }
                        },
                    ) {
                        Icon(Icons.Outlined.Save, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save draft")
                    }
                }
                val hasRecipients = isSimpleReply || isReplyAll || to.trim().isNotEmpty() || cc.trim().isNotEmpty() || bcc.trim().isNotEmpty()
                Button(
                    enabled = !sending && body.trim().isNotEmpty() && hasRecipients,
                    onClick = { onQueueSend(currentLetter(), request.replyToId, request.replyAllToId, request.forwardOfId) },
                ) {
                    if (sending) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.AutoMirrored.Outlined.Send, null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Send")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !sending, onClick = onDismiss) { Text("Cancel") }
        },
    )

    if (showFilePicker) {
        DriveAttachmentPickerDialog(
            driveFiles = driveFiles,
            attachedRefs = attachedRefs,
            onToggleRef = { ref ->
                attachedRefs = if (ref in attachedRefs) attachedRefs - ref else attachedRefs + ref
            },
            onDismiss = { showFilePicker = false },
        )
    }
}

@Composable
private fun DeliveryOutcomesCard(
    deliveryOutcomes: List<DeliveryOutcome>,
    failedRecipients: List<String>,
    sending: Boolean,
    onRetryFailed: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg)) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Delivery status", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            for (row in deliveryOutcomes) {
                val color = when (row.status) {
                    "Delivered" -> SocialColors.Verified
                    "Failed" -> SocialColors.Danger
                    else -> SocialColors.TextMuted
                }
                Text(
                    "${row.recipient}: ${row.status}" + if (row.reason.isNotBlank()) " — ${row.reason}" else "",
                    color = color,
                    fontSize = 12.sp,
                )
            }
            if (failedRecipients.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                OutlinedButton(enabled = !sending, onClick = onRetryFailed) {
                    Text("Retry failed (${failedRecipients.size})")
                }
            }
        }
    }
}

@Composable
private fun DriveAttachmentPickerDialog(
    driveFiles: List<FileItem>,
    attachedRefs: List<String>,
    onToggleRef: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Attach from Files") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
            ) {
                if (driveFiles.isEmpty()) {
                    Text("No files in Drive yet. Upload files under More → Files.", color = SocialColors.TextMuted)
                } else {
                    for (file in driveFiles) {
                        val ref = "${file.host}/${file.id}"
                        val checked = ref in attachedRefs
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = {
                                Checkbox(checked = checked, onCheckedChange = { onToggleRef(ref) })
                            },
                            headlineContent = { Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(formatBytes(file.size), color = SocialColors.TextMuted, fontSize = 12.sp) },
                            modifier = Modifier.clickable { onToggleRef(ref) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done") }
        },
    )
}
