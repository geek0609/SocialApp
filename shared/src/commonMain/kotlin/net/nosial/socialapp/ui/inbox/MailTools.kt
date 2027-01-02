package net.nosial.socialapp.ui.inbox

import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.formatBytes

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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import net.nosial.socialapp.model.MailContactRuleItem
import net.nosial.socialapp.model.MailFolderItem
import net.nosial.socialapp.model.MailLabelItem
import net.nosial.socialapp.model.MailRouteItem
import net.nosial.socialapp.model.MailRuleItem
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.theme.SocialColors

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
                                OutlinedButton(
                                    enabled = !sending,
                                    onClick = { onRetryFailed(currentLetter(), failedRecipients) },
                                ) {
                                    Text("Retry failed (${failedRecipients.size})")
                                }
                            }
                        }
                    }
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

                // Formatting toolbar (Socialbox rich markup tags)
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

                // Attachments & receipt controls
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
        AlertDialog(
            onDismissRequest = { showFilePicker = false },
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
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = {
                                            attachedRefs = if (checked) attachedRefs - ref else attachedRefs + ref
                                        },
                                    )
                                },
                                headlineContent = { Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = { Text(formatBytes(file.size), color = SocialColors.TextMuted, fontSize = 12.sp) },
                                modifier = Modifier.clickable {
                                    attachedRefs = if (checked) attachedRefs - ref else attachedRefs + ref
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showFilePicker = false }) { Text("Done") }
            },
        )
    }
}

@Composable
fun MailOrganizeDialog(
    account: SocialAccount,
    onChanged: () -> Unit,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var section by remember { mutableStateOf("Folders") }
    var folders by remember { mutableStateOf<List<MailFolderItem>>(emptyList()) }
    var labels by remember { mutableStateOf<List<MailLabelItem>>(emptyList()) }
    var rules by remember { mutableStateOf<List<MailRuleItem>>(emptyList()) }
    var contactRules by remember { mutableStateOf<List<MailContactRuleItem>>(emptyList()) }
    var routes by remember { mutableStateOf<List<MailRouteItem>>(emptyList()) }

    var newFolderName by remember { mutableStateOf("") }
    var newLabelName by remember { mutableStateOf("") }
    var newLabelColor by remember { mutableStateOf("blue") }
    var newRuleName by remember { mutableStateOf("") }
    var newRuleField by remember { mutableStateOf("subject") }
    var newRuleValue by remember { mutableStateOf("") }
    var newRuleFolderId by remember { mutableStateOf("") }
    var newRulePosition by remember { mutableStateOf("0") }
    var newContactAddr by remember { mutableStateOf("") }
    var newContactFolderId by remember { mutableStateOf("") }
    var blockInvites by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            var firstError: Throwable? = null
            attempt { account.mail.folders() }.onSuccess { folders = it }.onFailure { firstError = firstError ?: it }
            attempt { account.mail.labels() }.onSuccess { labels = it }.onFailure { firstError = firstError ?: it }
            attempt { account.mail.rules() }.onSuccess { rules = it }.onFailure { firstError = firstError ?: it }
            attempt { account.mail.contactRules() }.onSuccess { contactRules = it }.onFailure { firstError = firstError ?: it }
            attempt { account.mail.routing() }.onSuccess { routes = it }.onFailure { firstError = firstError ?: it }
            firstError?.let { onToast("Could not load mail organization: ${it.message}") }
        }
    }

    LaunchedEffect(account) { reload() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Organize mail") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 500.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (tab in listOf("Folders", "Labels", "Rules", "Routing")) {
                        FilterChip(selected = section == tab, onClick = { section = tab }, label = { Text(tab) })
                    }
                }

                when (section) {
                    "Folders" -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newFolderName,
                                onValueChange = { newFolderName = it },
                                label = { Text("New folder") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                enabled = newFolderName.trim().isNotEmpty(),
                                onClick = {
                                    val name = newFolderName.trim()
                                    scope.launch {
                                        runCatching { account.mail.createFolder(name) }
                                            .onSuccess {
                                                newFolderName = ""
                                                reload()
                                                onChanged()
                                                onToast("Created folder $name")
                                            }
                                            .onFailure { onToast("Failed: ${it.message}") }
                                    }
                                },
                            ) { Text("Add") }
                        }
                        for (f in folders.filter { !it.standard }) {
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
                                headlineContent = { Text(f.name) },
                                trailingContent = {
                                    IconButton(onClick = {
                                        scope.launch {
                                            runCatching { account.mail.deleteFolder(f.id) }
                                                .onSuccess { reload(); onChanged(); onToast("Deleted ${f.name}") }
                                                .onFailure { onToast("Delete failed: ${it.message}") }
                                        }
                                    }) {
                                        Icon(Icons.Outlined.Delete, "Delete folder")
                                    }
                                },
                            )
                        }
                    }

                    "Labels" -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newLabelName,
                                onValueChange = { newLabelName = it },
                                label = { Text("Label name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                enabled = newLabelName.trim().isNotEmpty(),
                                onClick = {
                                    val name = newLabelName.trim()
                                    scope.launch {
                                        runCatching { account.mail.saveLabel("", name, newLabelColor) }
                                            .onSuccess {
                                                newLabelName = ""
                                                reload()
                                                onChanged()
                                                onToast("Saved label $name")
                                            }
                                            .onFailure { onToast("Failed: ${it.message}") }
                                    }
                                },
                            ) { Text("Add") }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (c in listOf("blue", "green", "amber", "red", "purple", "teal")) {
                                FilterChip(selected = newLabelColor == c, onClick = { newLabelColor = c }, label = { Text(c) })
                            }
                        }
                        for (l in labels) {
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
                                headlineContent = { Text(l.name) },
                                supportingContent = { if (l.color.isNotBlank()) Text(l.color, color = SocialColors.TextMuted, fontSize = 12.sp) },
                                trailingContent = {
                                    IconButton(onClick = {
                                        scope.launch {
                                            runCatching { account.mail.deleteLabel(l.id) }
                                                .onSuccess { reload(); onChanged(); onToast("Deleted label ${l.name}") }
                                                .onFailure { onToast("Delete failed: ${it.message}") }
                                        }
                                    }) {
                                        Icon(Icons.Outlined.Delete, "Delete label")
                                    }
                                },
                            )
                        }
                    }

                    "Rules" -> {
                        OutlinedTextField(
                            value = newRuleName,
                            onValueChange = { newRuleName = it },
                            label = { Text("Rule name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (f in listOf("subject", "sender", "domain", "category")) {
                                FilterChip(selected = newRuleField == f, onClick = { newRuleField = f }, label = { Text(f) })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = newRuleValue,
                                onValueChange = { newRuleValue = it },
                                label = { Text("Match value") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = newRulePosition,
                                onValueChange = { newRulePosition = it.filter { ch -> ch.isDigit() || ch == '-' } },
                                label = { Text("Order") },
                                singleLine = true,
                                modifier = Modifier.width(80.dp),
                            )
                        }
                        if (folders.isNotEmpty()) {
                            Text("Target folder", fontSize = 12.sp, color = SocialColors.TextMuted)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FilterChip(
                                    selected = newRuleFolderId.isEmpty(),
                                    onClick = { newRuleFolderId = "" },
                                    label = { Text("None") },
                                )
                                for (f in folders) {
                                    FilterChip(
                                        selected = newRuleFolderId == f.id,
                                        onClick = { newRuleFolderId = f.id },
                                        label = { Text(f.name) },
                                    )
                                }
                            }
                        }
                        Button(
                            enabled = newRuleName.trim().isNotEmpty() && newRuleValue.trim().isNotEmpty(),
                            onClick = {
                                val rule = MailRuleItem(
                                    name = newRuleName.trim(),
                                    position = newRulePosition.toIntOrNull() ?: 0,
                                    enabled = true,
                                    matchAll = true,
                                    field = newRuleField,
                                    value = newRuleValue.trim(),
                                    folderId = newRuleFolderId,
                                )
                                scope.launch {
                                    runCatching { account.mail.saveRule(rule) }
                                        .onSuccess {
                                            newRuleName = ""
                                            newRuleValue = ""
                                            reload()
                                            onToast("Saved rule")
                                        }
                                        .onFailure { onToast("Save rule failed: ${it.message}") }
                                }
                            },
                        ) { Text("Add rule") }

                        HorizontalDivider(color = SocialColors.Divider)
                        for (r in rules) {
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
                                headlineContent = { Text("#${r.position} ${r.name}") },
                                supportingContent = { Text("${r.field} = ${r.value}", color = SocialColors.TextMuted, fontSize = 12.sp) },
                                trailingContent = {
                                    IconButton(onClick = {
                                        scope.launch {
                                            runCatching { account.mail.deleteRule(r.id) }
                                                .onSuccess { reload(); onToast("Deleted rule") }
                                                .onFailure { onToast("Delete failed: ${it.message}") }
                                        }
                                    }) {
                                        Icon(Icons.Outlined.Delete, "Delete rule")
                                    }
                                },
                            )
                        }
                    }

                    "Routing" -> {
                        Text("Contact rules", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        OutlinedTextField(
                            value = newContactAddr,
                            onValueChange = { newContactAddr = it },
                            label = { Text("Sender address") },
                            placeholder = { Text("sender@server") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = blockInvites, onCheckedChange = { blockInvites = it })
                            Text("Block invitations from this sender", fontSize = 13.sp)
                        }
                        if (folders.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FilterChip(
                                    selected = newContactFolderId.isEmpty(),
                                    onClick = { newContactFolderId = "" },
                                    label = { Text("Default") },
                                )
                                for (f in folders) {
                                    FilterChip(
                                        selected = newContactFolderId == f.id,
                                        onClick = { newContactFolderId = f.id },
                                        label = { Text(f.name) },
                                    )
                                }
                            }
                        }
                        Button(
                            enabled = newContactAddr.trim().isNotEmpty(),
                            onClick = {
                                val blocked = if (blockInvites) listOf("invitation") else emptyList()
                                scope.launch {
                                    runCatching { account.mail.setContactRule(newContactAddr.trim(), blocked, newContactFolderId) }
                                        .onSuccess {
                                            newContactAddr = ""
                                            blockInvites = false
                                            reload()
                                            onToast("Saved contact rule")
                                        }
                                        .onFailure { onToast("Failed: ${it.message}") }
                                }
                            },
                        ) { Text("Save contact rule") }
                        for (cr in contactRules) {
                            val folderName = folders.find { it.id == cr.folderId }?.name ?: "Default"
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
                                headlineContent = { Text(cr.address) },
                                supportingContent = {
                                    Text(
                                        "Folder: $folderName" +
                                            if (cr.blockedCategories.isNotEmpty()) " · Blocked: ${cr.blockedCategories.joinToString()}" else "",
                                        color = SocialColors.TextMuted,
                                        fontSize = 12.sp,
                                    )
                                },
                                trailingContent = {
                                    IconButton(onClick = {
                                        scope.launch {
                                            runCatching { account.mail.setContactRule(cr.address, emptyList(), "") }
                                                .onSuccess { reload(); onToast("Removed contact rule") }
                                                .onFailure { onToast("Remove failed: ${it.message}") }
                                        }
                                    }) {
                                        Icon(Icons.Outlined.Delete, "Remove contact rule")
                                    }
                                },
                            )
                        }

                        HorizontalDivider(color = SocialColors.Divider)
                        Text("Category routing", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        for (rt in routes) {
                            val currentName = folders.find { it.id == rt.folderId }?.name ?: rt.folderId.take(8)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${rt.category} → $currentName", fontSize = 13.sp)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    for (f in folders) {
                                        FilterChip(
                                            selected = rt.folderId == f.id,
                                            onClick = {
                                                scope.launch {
                                                    runCatching { account.mail.setRoute(rt.category, f.id) }
                                                        .onSuccess { reload(); onToast("Routed ${rt.category} to ${f.name}") }
                                                        .onFailure { onToast("Routing failed: ${it.message}") }
                                                }
                                            },
                                            label = { Text(f.name) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done") }
        },
    )
}
