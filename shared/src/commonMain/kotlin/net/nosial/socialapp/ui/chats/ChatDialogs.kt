package net.nosial.socialapp.ui.chats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Shortcut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.ChatMessage
import net.nosial.socialapp.model.Conversation
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.admin.ReportAbuseDialog
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.CreateSpaceOptionsDialog
import net.nosial.socialapp.ui.common.SpaceManagementDialog
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.VideoPlayerDialog
import net.nosial.socialapp.ui.common.VoiceMessageDialog
import net.nosial.socialapp.ui.common.formatBytes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatDialogsHost(
    state: ChatsState,
    onCopyText: (String, String) -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()

    state.closing?.let { chat ->
        AlertDialog(
            onDismissRequest = { state.closing = null },
            title = { Text("Close direct chat?") },
            text = { Text("End this conversation with ${chat.title}?") },
            dismissButton = { TextButton(onClick = { state.closing = null }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = { state.confirmCloseDirect(chat) }) { Text("Close chat") }
            },
        )
    }

    if (state.showNewChatSheet) {
        NewChatBottomSheet(state)
    }

    if (state.showDirectPrompt) {
        TextPromptDialog(
            title = "Direct chat",
            label = "Address",
            hint = "name@server",
            confirmLabel = "Start chat",
            onDismiss = { state.showDirectPrompt = false },
            onConfirm = { addr ->
                state.showDirectPrompt = false
                if (addr.isNotBlank()) state.startDirectWith(addr)
            },
        )
    }

    if (state.showCreateGroupDialog) {
        CreateSpaceOptionsDialog(
            title = "New group",
            handleLabel = "Group handle",
            handleHint = "weekend-rides",
            nameHint = "Weekend rides",
            onDismiss = { state.showCreateGroupDialog = false },
            onCreate = state::createGroup,
        )
    }

    state.manageGroupAddress?.let { addr ->
        SpaceManagementDialog(
            account = state.account,
            address = addr,
            isGroup = true,
            onDeleted = {
                state.selectChat(null)
                scope.launch { state.refreshAll() }
            },
            onDismiss = { state.manageGroupAddress = null },
            onToast = onToast,
        )
    }

    state.callChat?.let { target ->
        CallSignalingDialog(
            account = state.account,
            chat = target,
            onDismiss = { state.callChat = null },
            onToast = onToast,
        )
    }

    state.reportMsgTarget?.let { (chat, msg) ->
        ReportAbuseDialog(
            targetLabel = "Message by ${msg.author}",
            destinationServer = msg.author.substringAfter('@', "author's server"),
            evidenceSummary = msg.previewSummary().take(120),
            onDismiss = { state.reportMsgTarget = null },
            onSubmit = { reason, note -> state.account.admin.reportChatMessage(chat.id, msg.id, reason, note) },
            onToast = onToast,
        )
    }

    state.sheetMessage?.let { msg ->
        MessageActionsBottomSheet(state, msg, onCopyText)
    }

    state.exportTarget?.let { chat ->
        TextPromptDialog(
            title = "Export chat",
            message = if (chat.isGroup) {
                "Saves the group’s messages and attachments to a file."
            } else {
                "Saves the messages this device has, with their attachments, to a file."
            },
            label = "Passphrase (optional)",
            confirmFieldLabel = "Confirm passphrase",
            obscure = true,
            confirmLabel = "Export",
            onDismiss = { state.exportTarget = null },
            onConfirm = { pass -> state.exportChat(chat, pass) },
        )
    }

    state.exportGaps?.let { gaps ->
        AlertDialog(
            onDismissRequest = { state.exportGaps = null },
            title = { Text("The export is incomplete") },
            text = { Text(gaps) },
            confirmButton = { Button(onClick = { state.exportGaps = null }) { Text("Close") } },
        )
    }

    state.infoChat?.let { chat ->
        ChatInfoDialog(state, chat)
    }

    if (state.voiceDialog) {
        state.selected?.let { chat ->
            VoiceMessageDialog(
                recipient = chat.title,
                onDismiss = { state.voiceDialog = false },
                onSend = { wave ->
                    state.account.chats.sendVoice(chat.id, wave, state.replyingTo?.id.orEmpty())
                    state.replyingTo = null
                    scope.launch { state.loadMessagesFor(chat) }
                },
            )
        }
    }

    state.video?.let { attachment ->
        state.selected?.let { chat ->
            VideoPlayerDialog(
                attachment = attachment,
                load = { state.loadChatFileBytes(chat.id, attachment.fileId) },
                onSave = { state.saveAttachment(chat, attachment) },
                onDismiss = { state.video = null },
            )
        }
    }

    state.viewerImage?.let { (chat, att) ->
        ImageViewerDialog(
            chat = chat,
            attachment = att,
            imageCache = state.imageCache,
            loadBytes = state::loadChatFileBytes,
            onSave = { state.saveAttachment(chat, att) },
            onDismiss = { state.viewerImage = null },
        )
    }

    state.forwardTargetMsg?.let { msg ->
        val fromChat = state.selected
        AlertDialog(
            onDismissRequest = { state.forwardTargetMsg = null },
            title = { Text("Forward message") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    for (dest in state.conversations) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Avatar(dest.title, isGroup = dest.isGroup, size = 34.dp) },
                            headlineContent = { Text(dest.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.clickable {
                                if (fromChat != null) {
                                    state.forwardMessage(fromChat, msg, dest)
                                } else {
                                    state.forwardTargetMsg = null
                                }
                            },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { state.forwardTargetMsg = null }) { Text("Cancel") } },
        )
    }

    state.sharedFilesDialog?.let { files ->
        val chat = state.selected
        AlertDialog(
            onDismissRequest = { state.sharedFilesDialog = null },
            title = { Text("Shared files & media (${files.size})") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (files.isEmpty()) {
                        Text("No files or media shared in this conversation yet.", color = SocialColors.TextMuted)
                    } else {
                        for (att in files) {
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
                                headlineContent = {
                                    Text(att.name.ifBlank { att.kind }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                },
                                supportingContent = {
                                    Text("${att.kind} · ${formatBytes(att.size)}", color = SocialColors.TextMuted, fontSize = 12.sp)
                                },
                                trailingContent = {
                                    IconButton(onClick = {
                                        if (chat != null) {
                                            if (att.kind == "image") {
                                                state.viewerImage = chat to att
                                            } else {
                                                state.saveAttachment(chat, att)
                                            }
                                        }
                                    }) {
                                        Icon(Icons.Outlined.Download, "Open or save")
                                    }
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { state.sharedFilesDialog = null }) { Text("Close") } },
        )
    }

    state.peerHistoryDialog?.let { hist ->
        AlertDialog(
            onDismissRequest = { state.peerHistoryDialog = null },
            title = { Text("Direct chat history (${hist.size})") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    for (conv in hist) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text(conv.title) },
                            supportingContent = { Text(conv.state, color = SocialColors.TextMuted, fontSize = 12.sp) },
                            modifier = Modifier.clickable {
                                state.peerHistoryDialog = null
                                state.selectChat(conv)
                            },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { state.peerHistoryDialog = null }) { Text("Close") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewChatBottomSheet(state: ChatsState) {
    ModalBottomSheet(
        onDismissRequest = { state.showNewChatSheet = false },
        containerColor = SocialColors.CardBg,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
            Text(
                "New chat",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            )
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Person, null) },
                headlineContent = { Text("Direct chat") },
                supportingContent = { Text("Start a conversation by Socialbox address", color = SocialColors.TextMuted) },
                modifier = Modifier.clickable {
                    state.showNewChatSheet = false
                    state.showDirectPrompt = true
                },
            )
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.GroupAdd, null) },
                headlineContent = { Text("Create group") },
                supportingContent = { Text("Create a new group on your server", color = SocialColors.TextMuted) },
                modifier = Modifier.clickable {
                    state.showNewChatSheet = false
                    state.showCreateGroupDialog = true
                },
            )
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Explore, null) },
                headlineContent = { Text("Find a group") },
                supportingContent = { Text("Browse public groups in a server directory", color = SocialColors.TextMuted) },
                modifier = Modifier.clickable {
                    state.showNewChatSheet = false
                    state.selectChat(null)
                    state.filter = "Discover"
                    state.searchGroups()
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessageActionsBottomSheet(
    state: ChatsState,
    msg: ChatMessage,
    onCopyText: (String, String) -> Unit,
) {
    val chat = state.selected
    ModalBottomSheet(
        onDismissRequest = { state.sheetMessage = null },
        containerColor = SocialColors.CardBg,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                for (emoji in QuickEmojis) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                state.sheetMessage = null
                                if (chat != null) state.react(chat, msg.id, emoji)
                            }
                            .padding(10.dp),
                    ) {
                        Text(emoji, fontSize = 24.sp)
                    }
                }
            }
            HorizontalDivider(color = SocialColors.Divider)
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.AutoMirrored.Outlined.Reply, null) },
                headlineContent = { Text("Reply") },
                modifier = Modifier.clickable {
                    state.sheetMessage = null
                    state.replyingTo = msg
                    state.editingMessage = null
                },
            )
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Shortcut, null) },
                headlineContent = { Text("Forward") },
                modifier = Modifier.clickable {
                    state.sheetMessage = null
                    state.forwardTargetMsg = msg
                },
            )
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.ContentCopy, null) },
                headlineContent = { Text("Copy text") },
                modifier = Modifier.clickable {
                    state.sheetMessage = null
                    onCopyText(msg.previewSummary(), "Copied to clipboard")
                },
            )
            if (chat != null && chat.isGroup) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.PushPin, null) },
                    headlineContent = { Text(if (msg.pinned) "Unpin message" else "Pin message") },
                    modifier = Modifier.clickable {
                        state.sheetMessage = null
                        val action = if (msg.pinned) "unpin" else "pin"
                        state.moderateMessage(chat, msg, action, if (msg.pinned) "Unpinned" else "Pinned")
                    },
                )
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Delete, null, tint = SocialColors.Danger) },
                    headlineContent = { Text("Remove message (moderator)", color = SocialColors.Danger) },
                    modifier = Modifier.clickable {
                        state.sheetMessage = null
                        state.moderateMessage(chat, msg, "remove", "Message removed")
                    },
                )
            }
            if (chat != null && !msg.mine) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.ErrorOutline, null, tint = SocialColors.Danger) },
                    headlineContent = { Text("Report message", color = SocialColors.Danger) },
                    modifier = Modifier.clickable {
                        state.sheetMessage = null
                        state.reportMsgTarget = chat to msg
                    },
                )
            }
            if (msg.mine) {
                if (msg.text.isNotBlank()) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Outlined.Edit, null) },
                        headlineContent = { Text("Edit") },
                        modifier = Modifier.clickable {
                            state.sheetMessage = null
                            state.editingMessage = msg
                            state.replyingTo = null
                            state.composer = msg.text
                        },
                    )
                }
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Delete, null, tint = SocialColors.Danger) },
                    headlineContent = { Text("Delete", color = SocialColors.Danger) },
                    modifier = Modifier.clickable {
                        state.sheetMessage = null
                        if (chat != null) state.deleteMessage(chat, msg)
                    },
                )
            }
        }
    }
}

@Composable
private fun ChatInfoDialog(state: ChatsState, chat: Conversation) {
    val details = state.infoGroupDetails
    AlertDialog(
        onDismissRequest = { state.infoChat = null },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(details?.title ?: chat.title, size = 36.dp, isGroup = chat.isGroup)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = details?.title ?: chat.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(chat.peer, color = SocialColors.TextMuted)
                if (!chat.isGroup) {
                    Text("State: ${chat.state}", color = SocialColors.TextMuted, fontSize = 13.sp)
                    Text("Chat ID: ${chat.id}", color = SocialColors.TextMuted, fontSize = 12.sp)
                } else if (details != null) {
                    if (details.description.isNotBlank()) Text(details.description)
                    Text(
                        "Owner: ${details.owner.ifBlank { "Unknown" }}",
                        fontSize = 13.5.sp,
                    )
                    Text(
                        "Members (${details.membersCount})",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                    )
                    for (member in details.members) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(member, size = 26.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(member, fontSize = 13.5.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { state.infoChat = null }) { Text("Close") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { state.toggleMuteFor(chat) }) {
                    Text(if (state.selectedChatMuted) "Unmute" else "Mute")
                }
                TextButton(onClick = {
                    state.infoChat = null
                    state.exportTarget = chat
                }) {
                    Text("Export")
                }
                if (chat.isGroup) {
                    TextButton(onClick = { state.leaveGroup(chat) }) {
                        Text("Leave group", color = SocialColors.Danger)
                    }
                }
            }
        },
    )
}

@Composable
fun CreateSpaceDialog(
    title: String,
    handleLabel: String,
    handleHint: String,
    nameHint: String,
    onDismiss: () -> Unit,
    onCreate: (handle: String, displayTitle: String, description: String) -> Unit,
) {
    var slug by remember { mutableStateOf("") }
    var displayTitle by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = slug,
                    onValueChange = { slug = it },
                    label = { Text(handleLabel) },
                    placeholder = { Text(handleHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = displayTitle,
                    onValueChange = { displayTitle = it },
                    label = { Text("Title") },
                    placeholder = { Text(nameHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = slug.trim().isNotEmpty(),
                onClick = {
                    val handle = slug.trim()
                    onCreate(handle, displayTitle.trim().ifEmpty { handle }, desc.trim())
                },
            ) {
                Text("Create")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
