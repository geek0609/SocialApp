package net.nosial.socialapp.ui.inbox

import net.nosial.socialapp.ui.admin.ReportAbuseDialog
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.EmptyView
import net.nosial.socialapp.ui.common.MarkupView
import net.nosial.socialapp.ui.common.ResizableSplitPane
import net.nosial.socialapp.ui.common.SearchPill
import net.nosial.socialapp.ui.common.SectionTabRow
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.formatBytes
import net.nosial.socialapp.ui.common.saveFile
import net.nosial.socialapp.ui.notifications.NotificationsPane

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.ReplyAll
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.AllInbox
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.DeliveryOutcome
import net.nosial.socialapp.model.FileItem
import net.nosial.socialapp.model.Letter
import net.nosial.socialapp.model.MailDetail
import net.nosial.socialapp.model.MailFolderItem
import net.nosial.socialapp.model.MailLabelItem
import net.nosial.socialapp.model.MailReceiptItem
import net.nosial.socialapp.model.MailSummary
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.PlatformBackHandler
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors

private val MailFolders: List<Pair<String, ImageVector>> = listOf(
    "Inbox" to Icons.Outlined.Inbox,
    "All" to Icons.Outlined.AllInbox,
    "Flagged" to Icons.Outlined.Flag,
    "Drafts" to Icons.Outlined.Drafts,
    "Invitations" to Icons.Outlined.MarkEmailUnread,
    "Notifications" to Icons.Outlined.Notifications,
    "Shared" to Icons.Outlined.People,
    "Sent" to Icons.AutoMirrored.Outlined.Send,
    "Archive" to Icons.Outlined.Archive,
    "Spam" to Icons.Outlined.Report,
    "Trash" to Icons.Outlined.Delete,
)

private data class UndoMoveState(
    val ids: List<String>,
    val fromFolder: String,
    val toFolder: String,
)

private data class PendingUndoSend(
    val letter: Letter,
    val replyToId: String,
    val replyAllToId: String,
    val forwardOfId: String,
    val job: Job,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxTab(
    account: SocialAccount,
    wide: Boolean,
    accountAvatar: (@Composable () -> Unit)?,
    pendingComposeTo: String?,
    onConsumedPendingCompose: () -> Unit,
    liveRevision: Int = 0,
    unreadNotifications: Int = 0,
    pendingNotificationId: String? = null,
    onConsumedPendingNotification: () -> Unit = {},
    onOpenChat: (String) -> Unit = {},
    onUnreadNotificationsChange: (Int) -> Unit = {},
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val accent = LocalAppUiSettings.current.accent
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var search by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf("Inbox") }
    var folderLabel by remember { mutableStateOf("Inbox") }
    var chip by remember { mutableStateOf("All") }
    var showNotificationsMode by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<MailSummary>>(emptyList()) }
    var drafts by remember { mutableStateOf<List<Letter>>(emptyList()) }
    var customFolders by remember { mutableStateOf<List<MailFolderItem>>(emptyList()) }
    var mailLabels by remember { mutableStateOf<List<MailLabelItem>>(emptyList()) }
    var visibleLimit by remember { mutableStateOf(40) }

    var selectedDetail by remember { mutableStateOf<MailDetail?>(null) }
    var threadEntries by remember { mutableStateOf<List<MailSummary>>(emptyList()) }
    var threadMuted by remember { mutableStateOf(false) }
    var detailDeliveries by remember { mutableStateOf<List<DeliveryOutcome>>(emptyList()) }
    var detailReceipts by remember { mutableStateOf<List<MailReceiptItem>>(emptyList()) }

    var loading by remember { mutableStateOf(false) }
    var loadingDetail by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var mailboxRequest by remember { mutableIntStateOf(0) }
    var detailRequest by remember { mutableIntStateOf(0) }

    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var undoMove by remember { mutableStateOf<UndoMoveState?>(null) }
    var undoSendEnabled by remember { mutableStateOf(false) }
    var pendingSend by remember { mutableStateOf<PendingUndoSend?>(null) }
    val pendingSendRef = remember { arrayOfNulls<PendingUndoSend>(1) }

    var showFolders by remember { mutableStateOf(false) }
    var showOrganize by remember { mutableStateOf(false) }
    var composeRequest by remember { mutableStateOf<MailComposeRequest?>(null) }
    var sending by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf<String?>(null) }
    var deliveryOutcomes by remember { mutableStateOf<List<DeliveryOutcome>>(emptyList()) }
    var exportDetail by remember { mutableStateOf<MailDetail?>(null) }
    var reportMailDetail by remember { mutableStateOf<MailDetail?>(null) }
    var confirmPermanentDelete by remember { mutableStateOf<List<String>?>(null) }

    PlatformBackHandler(enabled = !wide && !showNotificationsMode && selectedDetail != null) {
        selectedDetail = null
    }

    fun clearDetail() {
        detailRequest++
        selectedDetail = null
        threadEntries = emptyList()
        threadMuted = false
        detailDeliveries = emptyList()
        detailReceipts = emptyList()
    }

    fun switchFolder(newFolder: String, newLabel: String, notifications: Boolean = false) {
        folder = newFolder
        folderLabel = newLabel
        chip = "All"
        visibleLimit = 40
        selectionMode = false
        selectedIds = emptySet()
        undoMove = null
        clearDetail()
        showNotificationsMode = notifications
    }

    LaunchedEffect(pendingNotificationId) {
        if (!pendingNotificationId.isNullOrBlank()) {
            showNotificationsMode = true
        }
    }

    fun refreshMetadata() {
        scope.launch {
            runCatching { account.mail.folders() }.onSuccess { list ->
                customFolders = list.filter { !it.standard }
            }
            runCatching { account.mail.labels() }.onSuccess { mailLabels = it }
        }
    }

    fun loadMailbox(targetFolder: String = folder) {
        val req = ++mailboxRequest
        scope.launch {
            loading = true
            error = null
            if (targetFolder == "Drafts") {
                runCatching { account.mail.drafts() }
                    .onSuccess {
                        if (req != mailboxRequest) return@onSuccess
                        drafts = it
                        entries = emptyList()
                        loading = false
                    }
                    .onFailure {
                        if (req != mailboxRequest) return@onFailure
                        loading = false
                        error = "Could not load drafts."
                    }
            } else {
                runCatching { account.mail.mailbox(targetFolder) }
                    .onSuccess {
                        if (req != mailboxRequest) return@onSuccess
                        entries = it
                        loading = false
                    }
                    .onFailure {
                        if (req != mailboxRequest) return@onFailure
                        loading = false
                        error = "Could not sync mailbox."
                    }
            }
        }
    }

    fun openMailDetail(id: String) {
        val req = ++detailRequest
        threadEntries = emptyList()
        threadMuted = false
        detailDeliveries = emptyList()
        detailReceipts = emptyList()
        scope.launch {
            loadingDetail = true
            runCatching { account.mail.open(id) }
                .onSuccess { detail ->
                    if (req != detailRequest) return@onSuccess
                    selectedDetail = detail
                    loadingDetail = false
                    loadMailbox()
                    runCatching { account.mail.thread(detail.id) }.onSuccess { if (req == detailRequest) threadEntries = it }
                        .onFailure { if (req == detailRequest) threadEntries = emptyList() }
                    runCatching { account.mail.isThreadMuted(detail.id) }.onSuccess { if (req == detailRequest) threadMuted = it }
                        .onFailure { if (req == detailRequest) threadMuted = false }
                    runCatching { account.mail.deliveryStatus(detail.id) }.onSuccess { if (req == detailRequest) detailDeliveries = it }
                        .onFailure { if (req == detailRequest) detailDeliveries = emptyList() }
                    runCatching { account.mail.readReceipts(detail.id) }.onSuccess { if (req == detailRequest) detailReceipts = it }
                        .onFailure { if (req == detailRequest) detailReceipts = emptyList() }
                }
                .onFailure { e ->
                    if (req != detailRequest) return@onFailure
                    loadingDetail = false
                    onToast("Could not open message: ${e.message}")
                }
        }
    }

    fun moveMails(ids: List<String>, target: String, recordUndo: Boolean = true) {
        if (ids.isEmpty()) return
        val fromFolder = folder
        scope.launch {
            runCatching {
                for (id in ids) {
                    account.mail.move(id, target)
                }
            }.onSuccess {
                if (selectedDetail?.id in ids) selectedDetail = null
                selectedIds = emptySet()
                selectionMode = false
                if (recordUndo && fromFolder != target && fromFolder != "All" && fromFolder != "Flagged" && fromFolder != "Drafts" && !fromFolder.startsWith("label:")) {
                    undoMove = UndoMoveState(ids, fromFolder, target)
                } else {
                    undoMove = null
                }
                loadMailbox()
                val targetName = customFolders.find { it.id == target }?.name ?: target
                onToast(
                    when (targetName) {
                        "Archive" -> "Archived"
                        "Trash" -> "Moved to Trash"
                        else -> "Moved to $targetName"
                    },
                )
            }.onFailure { e -> onToast("Move failed: ${e.message}") }
        }
    }

    fun executeSend(
        letter: Letter,
        replyToId: String,
        replyAllToId: String,
        forwardOfId: String,
        forceLetterApi: Boolean = false,
    ) {
        sending = true
        sendError = null
        deliveryOutcomes = emptyList()
        scope.launch {
            val useLetterApi = forceLetterApi ||
                replyAllToId.isNotEmpty() ||
                forwardOfId.isNotEmpty() ||
                letter.cc.isNotBlank() ||
                letter.bcc.isNotBlank() ||
                letter.files.isNotEmpty() ||
                letter.requestReceipt ||
                letter.to.contains(',') ||
                letter.to.contains(';') ||
                letter.to.contains('\n')
            val result = attempt {
                if (!useLetterApi) {
                    account.mail.send(letter.to, letter.subject, letter.body, replyToId)
                    emptyList()
                } else {
                    account.mail.sendLetter(letter, replyAllTo = replyAllToId, forwardOf = forwardOfId)
                }
            }
            result.onSuccess { outcomes ->
                val failed = outcomes.filter { it.status == "Failed" }
                if (failed.isNotEmpty()) {
                    deliveryOutcomes = outcomes
                    sendError = "Delivery failed for ${failed.size} recipient(s). Retry failed recipients below."
                    if (composeRequest == null) {
                        composeRequest = MailComposeRequest(
                            initialLetter = letter,
                            replyToId = replyToId,
                            replyAllToId = replyAllToId,
                            forwardOfId = forwardOfId,
                        )
                    }
                } else {
                    if (letter.id.isNotEmpty()) {
                        runCatching { account.mail.deleteDraft(letter.id) }
                    }
                    composeRequest = null
                    deliveryOutcomes = emptyList()
                    onToast("Message sent")
                    loadMailbox()
                }
            }.onFailure { e ->
                sendError = "Could not send message: ${e.message ?: "unknown error"}"
                if (composeRequest == null) {
                    composeRequest = MailComposeRequest(
                        initialLetter = letter,
                        replyToId = replyToId,
                        replyAllToId = replyAllToId,
                        forwardOfId = forwardOfId,
                    )
                }
            }
            sending = false
        }
    }

    fun flushPendingSendDetached() {
        val ps = pendingSendRef[0] ?: return
        pendingSendRef[0] = null
        pendingSend = null
        ps.job.cancel()
        CoroutineScope(Dispatchers.Default).launch {
            val useLetterApi = ps.replyAllToId.isNotEmpty() ||
                ps.forwardOfId.isNotEmpty() ||
                ps.letter.cc.isNotBlank() ||
                ps.letter.bcc.isNotBlank() ||
                ps.letter.files.isNotEmpty() ||
                ps.letter.requestReceipt ||
                ps.letter.to.contains(',') ||
                ps.letter.to.contains(';') ||
                ps.letter.to.contains('\n')
            runCatching {
                if (!useLetterApi) {
                    account.mail.send(ps.letter.to, ps.letter.subject, ps.letter.body, ps.replyToId)
                } else {
                    account.mail.sendLetter(ps.letter, replyAllTo = ps.replyAllToId, forwardOf = ps.forwardOfId)
                }
                if (ps.letter.id.isNotEmpty()) {
                    runCatching { account.mail.deleteDraft(ps.letter.id) }
                }
            }
        }
    }

    DisposableEffect(account) {
        onDispose { flushPendingSendDetached() }
    }

    fun downloadAttachment(file: FileItem) {
        scope.launch {
            runCatching { account.drive.download(file.host, file.id) }
                .onSuccess { bytes ->
                    val saved = saveFile(file.name, bytes, onToast)
                    if (saved != null) onToast("Saved ${file.name} to $saved")
                }
                .onFailure { e -> onToast("Download failed: ${e.message}") }
        }
    }

    LaunchedEffect(account, liveRevision) {
        refreshMetadata()
        loadMailbox()
    }

    LaunchedEffect(pendingComposeTo) {
        if (!pendingComposeTo.isNullOrBlank()) {
            val target = pendingComposeTo
            onConsumedPendingCompose()
            composeRequest = MailComposeRequest(initialLetter = Letter(to = target))
        }
    }

    val filtered = remember(entries, chip, search) {
        val q = search.trim().lowercase()
        entries.filter { m ->
            when {
                chip == "Unread" && !m.unread -> false
                chip == "Flagged" && !m.flagged -> false
                chip == "Attachments" && m.attachments <= 0 -> false
                q.isEmpty() -> true
                else -> m.subject.lowercase().contains(q) ||
                    m.from.lowercase().contains(q) ||
                    m.snippet.lowercase().contains(q)
            }
        }
    }

    val listPane: @Composable () -> Unit = {
        Scaffold(
            containerColor = SocialColors.SurfaceBg,
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = {
                        deliveryOutcomes = emptyList()
                        sendError = null
                        composeRequest = MailComposeRequest()
                    },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    icon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                    text = { Text("New message") },
                )
            },
        ) { innerPadding ->
            Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                SearchPill(
                    value = search,
                    onValueChange = { search = it },
                    hint = "Search messages",
                    leading = {
                        IconButton(onClick = { showFolders = true }) {
                            Icon(Icons.Outlined.Menu, contentDescription = "Folders", tint = SocialColors.TextMuted)
                        }
                    },
                    trailing = accountAvatar,
                )
                SectionTabRow(
                    tabs = listOf(
                        "Mail",
                        if (unreadNotifications > 0) "Notifications ($unreadNotifications)" else "Notifications",
                    ),
                    selected = if (showNotificationsMode) {
                        if (unreadNotifications > 0) "Notifications ($unreadNotifications)" else "Notifications"
                    } else {
                        "Mail"
                    },
                    onSelect = { sel ->
                        showNotificationsMode = sel.startsWith("Notifications")
                        if (!showNotificationsMode && folder == "Notifications") {
                            folder = "Inbox"
                            folderLabel = "Inbox"
                            loadMailbox("Inbox")
                        }
                    },
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (label in listOf("All", "Unread", "Flagged", "Attachments")) {
                        FilterChip(
                            selected = chip == label,
                            onClick = { chip = label },
                            label = { Text(label) },
                        )
                    }
                    FilterChip(
                        selected = undoSendEnabled,
                        onClick = { undoSendEnabled = !undoSendEnabled },
                        label = { Text(if (undoSendEnabled) "Undo send: 5s" else "Undo send") },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = folderLabel,
                        color = SocialColors.TextMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.weight(1f))
                    if (folder != "Drafts") {
                        IconButton(
                            onClick = {
                                selectionMode = !selectionMode
                                if (!selectionMode) selectedIds = emptySet()
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                if (selectionMode) Icons.Outlined.Close else Icons.Outlined.CheckBox,
                                contentDescription = if (selectionMode) "Cancel select" else "Select messages",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    IconButton(onClick = { showOrganize = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Tune, contentDescription = "Organize mail", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { loadMailbox() }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", modifier = Modifier.size(18.dp))
                    }
                }

                if (selectionMode && selectedIds.isNotEmpty()) {
                    Surface(color = SocialColors.CardBg, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("${selectedIds.size} selected", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { moveMails(selectedIds.toList(), "Archive") }) { Text("Archive") }
                            TextButton(onClick = { moveMails(selectedIds.toList(), "Trash") }) { Text("Trash") }
                            if (folder == "Trash") {
                                TextButton(onClick = { confirmPermanentDelete = selectedIds.toList() }) {
                                    Text("Delete forever", color = SocialColors.Danger)
                                }
                            }
                        }
                    }
                }

                pendingSend?.let { ps ->
                    Surface(color = SocialColors.CardBg, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Sending message…", fontSize = 13.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                ps.job.cancel()
                                pendingSendRef[0] = null
                                pendingSend = null
                                composeRequest = MailComposeRequest(
                                    initialLetter = ps.letter,
                                    replyToId = ps.replyToId,
                                    replyAllToId = ps.replyAllToId,
                                    forwardOfId = ps.forwardOfId,
                                )
                                onToast("Send cancelled")
                            }) { Text("Undo") }
                            TextButton(onClick = {
                                ps.job.cancel()
                                pendingSendRef[0] = null
                                pendingSend = null
                                executeSend(ps.letter, ps.replyToId, ps.replyAllToId, ps.forwardOfId)
                            }) { Text("Send now") }
                        }
                    }
                }

                undoMove?.let { um ->
                    Surface(color = SocialColors.CardBg, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val destName = customFolders.find { it.id == um.toFolder }?.name ?: um.toFolder
                            Text("Moved ${um.ids.size} to $destName", fontSize = 13.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                undoMove = null
                                moveMails(um.ids, um.fromFolder, recordUndo = false)
                            }) { Text("Undo") }
                            IconButton(onClick = { undoMove = null }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Outlined.Close, "Dismiss", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (error != null) {
                    Text(
                        text = error!!,
                        color = SocialColors.Danger,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }

                if (folder == "Drafts") {
                    if (drafts.isEmpty()) {
                        EmptyView(icon = Icons.Outlined.Drafts, title = "No saved drafts")
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(drafts, key = { it.id }) { draft ->
                                ListItem(
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                    leadingContent = { Icon(Icons.Outlined.Drafts, null) },
                                    headlineContent = {
                                        Text(
                                            draft.subject.ifBlank { "(No subject)" },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    supportingContent = {
                                        Text(
                                            listOf(draft.to, draft.cc, draft.bcc).filter { it.isNotBlank() }.joinToString(" · ")
                                                .ifBlank { draft.body.take(60) },
                                            color = SocialColors.TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    trailingContent = {
                                        IconButton(onClick = {
                                            scope.launch {
                                                runCatching { account.mail.deleteDraft(draft.id) }
                                                    .onSuccess { loadMailbox("Drafts"); onToast("Draft deleted") }
                                                    .onFailure { onToast("Delete failed: ${it.message}") }
                                            }
                                        }) {
                                            Icon(Icons.Outlined.Delete, "Delete draft", modifier = Modifier.size(18.dp))
                                        }
                                    },
                                    modifier = Modifier.clickable {
                                        deliveryOutcomes = emptyList()
                                        sendError = null
                                        composeRequest = MailComposeRequest(initialLetter = draft)
                                    },
                                )
                            }
                        }
                    }
                } else if (filtered.isEmpty()) {
                    EmptyView(
                        icon = Icons.Outlined.Inbox,
                        title = "Nothing in $folderLabel",
                    )
                } else {
                    val pageItems = filtered.take(visibleLimit)
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(pageItems, key = { "${folder}_${it.id}" }) { item ->
                            val isSelected = selectedDetail?.id == item.id
                            val isChecked = item.id in selectedIds
                            val bg = when {
                                isChecked || isSelected -> lerp(SocialColors.SurfaceBg, accent, 0.2f)
                                else -> Color.Transparent
                            }
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = bg),
                                leadingContent = {
                                    if (selectionMode) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = {
                                                selectedIds = if (isChecked) selectedIds - item.id else selectedIds + item.id
                                            },
                                        )
                                    } else {
                                        Avatar(item.from)
                                    }
                                },
                                headlineContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = item.from,
                                            fontWeight = if (item.unread) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = PlatformEnv.formatTimestamp(item.time),
                                            fontSize = 12.sp,
                                            color = if (item.unread) MaterialTheme.colorScheme.primary else SocialColors.TextMuted,
                                        )
                                    }
                                },
                                supportingContent = {
                                    Column {
                                        Text(
                                            text = item.subject,
                                            color = SocialColors.TextPrimary,
                                            fontWeight = if (item.unread) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (item.snippet.isNotBlank()) {
                                            Text(
                                                text = item.snippet,
                                                color = SocialColors.TextMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (item.labels.isNotEmpty()) {
                                            val names = item.labels.mapNotNull { id -> mailLabels.find { it.id == id }?.name }
                                            if (names.isNotEmpty()) {
                                                Text(
                                                    text = names.joinToString(" · "),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                },
                                trailingContent = {
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                runCatching {
                                                    account.mail.setFlag(item.id, "flagged", !item.flagged)
                                                    loadMailbox()
                                                }.onFailure { onToast("Could not update flag.") }
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = if (item.flagged) Icons.Filled.Flag else Icons.Outlined.Flag,
                                            contentDescription = if (item.flagged) "Unflag" else "Flag",
                                            tint = if (item.flagged) MaterialTheme.colorScheme.primary else SocialColors.TextMuted,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                },
                                modifier = Modifier.clickable {
                                    if (selectionMode) {
                                        selectedIds = if (isChecked) selectedIds - item.id else selectedIds + item.id
                                    } else {
                                        openMailDetail(item.id)
                                    }
                                },
                            )
                        }
                        if (filtered.size > visibleLimit) {
                            item {
                                Box(modifier = Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                    OutlinedButton(onClick = { visibleLimit += 40 }) {
                                        Text("Load more (${filtered.size - visibleLimit} left)")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val detailPane: @Composable () -> Unit = {
        if (loadingDetail) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            val detail = selectedDetail
            if (detail == null) {
                EmptyView(
                    icon = Icons.Outlined.MarkEmailRead,
                    title = "Select a message",
                    subtitle = "Open mail, invitations or shared notifications from the list.",
                )
            } else {
                val isInvite = detail.kind != "mail"
                var overflowOpen by remember { mutableStateOf(false) }

                Scaffold(
                    containerColor = SocialColors.SurfaceBg,
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                            navigationIcon = {
                                if (!wide) {
                                    IconButton(onClick = { selectedDetail = null }) {
                                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                                    }
                                }
                            },
                            title = {},
                            actions = {
                                IconButton(onClick = { moveMails(listOf(detail.id), "Archive") }) {
                                    Icon(Icons.Outlined.Archive, contentDescription = "Archive")
                                }
                                IconButton(onClick = { moveMails(listOf(detail.id), "Trash") }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Trash")
                                }
                                IconButton(
                                    onClick = {
                                        val nextMuted = !threadMuted
                                        scope.launch {
                                            runCatching { account.mail.setThreadMuted(detail.id, nextMuted) }
                                                .onSuccess {
                                                    threadMuted = nextMuted
                                                    onToast(if (nextMuted) "Thread muted" else "Thread unmuted")
                                                }
                                                .onFailure { onToast("Could not update mute: ${it.message}") }
                                        }
                                    },
                                ) {
                                    Icon(
                                        if (threadMuted) Icons.Outlined.NotificationsOff else Icons.Outlined.Notifications,
                                        contentDescription = if (threadMuted) "Unmute thread" else "Mute thread",
                                    )
                                }
                                Box {
                                    IconButton(onClick = { overflowOpen = true }) {
                                        Icon(Icons.Outlined.MoreVert, contentDescription = "More")
                                    }
                                    DropdownMenu(
                                        expanded = overflowOpen,
                                        onDismissRequest = { overflowOpen = false },
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Export .sbmail") },
                                            onClick = {
                                                overflowOpen = false
                                                exportDetail = detail
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Move to Inbox") },
                                            onClick = {
                                                overflowOpen = false
                                                moveMails(listOf(detail.id), "Inbox")
                                            },
                                        )
                                        for (cf in customFolders) {
                                            DropdownMenuItem(
                                                text = { Text("Move to ${cf.name}") },
                                                onClick = {
                                                    overflowOpen = false
                                                    moveMails(listOf(detail.id), cf.id)
                                                },
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text("Report spam") },
                                            onClick = {
                                                overflowOpen = false
                                                moveMails(listOf(detail.id), "Spam")
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Report abuse", color = SocialColors.Danger) },
                                            onClick = {
                                                overflowOpen = false
                                                reportMailDetail = detail
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete permanently", color = SocialColors.Danger) },
                                            leadingIcon = { Icon(Icons.Outlined.DeleteForever, null, tint = SocialColors.Danger) },
                                            onClick = {
                                                overflowOpen = false
                                                confirmPermanentDelete = listOf(detail.id)
                                            },
                                        )
                                    }
                                }
                            },
                        )
                    },
                ) { innerPadding ->
                    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(18.dp),
                        ) {
                            Text(detail.subject, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Avatar(detail.from, size = 38.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = detail.from,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (detail.verified) {
                                            Spacer(Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Outlined.VerifiedUser,
                                                contentDescription = "Verified",
                                                tint = SocialColors.Verified,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = PlatformEnv.formatTimestamp(detail.time),
                                        color = SocialColors.TextMuted,
                                        fontSize = 12.5.sp,
                                    )
                                }
                            }
                            if (detail.to.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text("To: ${detail.to.joinToString()}", color = SocialColors.TextMuted, fontSize = 12.sp)
                            }
                            if (detail.cc.isNotEmpty()) {
                                Text("Cc: ${detail.cc.joinToString()}", color = SocialColors.TextMuted, fontSize = 12.sp)
                            }
                            if (detail.bcc.isNotEmpty()) {
                                Text("Bcc: ${detail.bcc.joinToString()}", color = SocialColors.TextMuted, fontSize = 12.sp)
                            }

                            if (mailLabels.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    for (lbl in mailLabels) {
                                        val applied = lbl.id in detail.labels
                                        FilterChip(
                                            selected = applied,
                                            onClick = {
                                                scope.launch {
                                                    runCatching { account.mail.setLabel(detail.id, lbl.id, !applied) }
                                                        .onSuccess {
                                                            selectedDetail = detail.copy(
                                                                labels = if (applied) detail.labels - lbl.id else detail.labels + lbl.id,
                                                            )
                                                            loadMailbox()
                                                        }
                                                        .onFailure { onToast("Label update failed: ${it.message}") }
                                                }
                                            },
                                            label = { Text(lbl.name) },
                                        )
                                    }
                                }
                            }

                            if (detail.readReceiptRequested) {
                                Spacer(Modifier.height(10.dp))
                                OutlinedButton(onClick = {
                                    scope.launch {
                                        runCatching { account.mail.sendReadReceipt(detail.id) }
                                            .onSuccess { sent ->
                                                onToast(if (sent) "Read receipt sent" else "Read receipt already sent")
                                            }
                                            .onFailure { onToast("Could not send receipt: ${it.message}") }
                                    }
                                }) {
                                    Text("Send read receipt")
                                }
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = SocialColors.Divider)

                            MarkupView(
                                nodes = detail.bodyNodes,
                                fallbackText = detail.body.ifBlank { "(No text content)" },
                                fontSize = 15.sp,
                                onLinkClick = { link ->
                                    clipboard.setText(AnnotatedString(link))
                                    onToast("Copied link: $link")
                                },
                            )

                            if (detail.attachments.isNotEmpty()) {
                                Spacer(Modifier.height(20.dp))
                                Text(
                                    "Attachments",
                                    color = SocialColors.TextMuted,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.height(8.dp))
                                for (att in detail.attachments) {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg),
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                    ) {
                                        ListItem(
                                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                            leadingContent = { Icon(Icons.Outlined.AttachFile, null) },
                                            headlineContent = { Text(att.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            supportingContent = { Text("${formatBytes(att.size)} · ${att.contentType}", color = SocialColors.TextMuted) },
                                            trailingContent = {
                                                IconButton(onClick = { downloadAttachment(att) }) {
                                                    Icon(Icons.Outlined.Download, contentDescription = "Download")
                                                }
                                            },
                                        )
                                    }
                                }
                            }

                            if (detailDeliveries.isNotEmpty() || detailReceipts.isNotEmpty()) {
                                Spacer(Modifier.height(16.dp))
                                Card(colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg)) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("Delivery & read status", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        for (d in detailDeliveries) {
                                            Text(
                                                "${d.recipient}: ${d.status}" + if (d.reason.isNotBlank()) " (${d.reason})" else "",
                                                color = if (d.status == "Failed") SocialColors.Danger else SocialColors.TextMuted,
                                                fontSize = 12.sp,
                                            )
                                        }
                                        for (r in detailReceipts) {
                                            val readText = if (r.readAt > 0L) "Read ${PlatformEnv.formatTimestamp(r.readAt)}" else "Unread"
                                            Text("${r.recipient}: $readText", color = SocialColors.Verified, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }

                            if (threadEntries.size > 1) {
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    "Thread (${threadEntries.size} messages)",
                                    color = SocialColors.TextMuted,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.height(6.dp))
                                for (tm in threadEntries) {
                                    val active = tm.id == detail.id
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (active) lerp(SocialColors.CardBg, accent, 0.25f) else SocialColors.CardBg,
                                        ),
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp).clickable {
                                            if (!active) openMailDetail(tm.id)
                                        },
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text(tm.from, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                                            Text(
                                                tm.snippet.ifBlank { tm.subject },
                                                color = SocialColors.TextMuted,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }

                            if (isInvite) {
                                Spacer(Modifier.height(22.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                runCatching { account.mail.answerInvite(detail.id, true) }
                                                    .onSuccess {
                                                        onToast("Invitation accepted")
                                                        selectedDetail = null
                                                        loadMailbox()
                                                    }
                                                    .onFailure { e -> onToast("Action failed: ${e.message}") }
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Accept")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                runCatching { account.mail.answerInvite(detail.id, false) }
                                                    .onSuccess {
                                                        onToast("Invitation declined")
                                                        selectedDetail = null
                                                        loadMailbox()
                                                    }
                                                    .onFailure { e -> onToast("Action failed: ${e.message}") }
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Decline")
                                    }
                                }
                            }
                        }

                        Surface(color = SocialColors.BarBg, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val subj = if (detail.subject.startsWith("Re:")) detail.subject else "Re: ${detail.subject}"
                                        deliveryOutcomes = emptyList()
                                        sendError = null
                                        composeRequest = MailComposeRequest(
                                            initialLetter = Letter(to = detail.from, subject = subj),
                                            replyToId = detail.id,
                                        )
                                    },
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.Reply, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reply")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val subj = if (detail.subject.startsWith("Re:")) detail.subject else "Re: ${detail.subject}"
                                        deliveryOutcomes = emptyList()
                                        sendError = null
                                        composeRequest = MailComposeRequest(
                                            initialLetter = Letter(to = detail.from, subject = subj),
                                            replyAllToId = detail.id,
                                        )
                                    },
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.ReplyAll, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reply all")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val subj = if (detail.subject.startsWith("Fwd:")) detail.subject else "Fwd: ${detail.subject}"
                                        deliveryOutcomes = emptyList()
                                        sendError = null
                                        composeRequest = MailComposeRequest(
                                            initialLetter = Letter(
                                                subject = subj,
                                                body = "\n\n--- Forwarded from ${detail.from} ---\n${detail.body}",
                                            ),
                                            forwardOfId = detail.id,
                                            forwardAttachmentCount = detail.attachments.size,
                                        )
                                    },
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.Forward, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Forward")
                                }
                                OutlinedButton(onClick = { exportDetail = detail }) {
                                    Icon(Icons.Outlined.Download, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Export")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNotificationsMode) {
        NotificationsPane(
            account = account,
            wide = wide,
            liveRevision = liveRevision,
            searchQuery = search,
            selectedNotificationId = pendingNotificationId,
            onConsumedNotificationId = onConsumedPendingNotification,
            onOpenChat = onOpenChat,
            onOpenLink = { link ->
                clipboard.setText(AnnotatedString(link))
                onToast("Copied link: $link")
            },
            onUnreadChanged = onUnreadNotificationsChange,
            onToast = onToast,
            headerExtra = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SearchPill(
                        value = search,
                        onValueChange = { search = it },
                        hint = "Search messages",
                        leading = {
                            IconButton(onClick = { showFolders = true }) {
                                Icon(Icons.Outlined.Menu, contentDescription = "Folders", tint = SocialColors.TextMuted)
                            }
                        },
                        trailing = accountAvatar,
                    )
                    SectionTabRow(
                        tabs = listOf(
                            "Mail",
                            if (unreadNotifications > 0) "Notifications ($unreadNotifications)" else "Notifications",
                        ),
                        selected = if (unreadNotifications > 0) "Notifications ($unreadNotifications)" else "Notifications",
                        onSelect = { sel ->
                            if (sel == "Mail") {
                                showNotificationsMode = false
                                if (folder == "Notifications") {
                                    folder = "Inbox"
                                    folderLabel = "Inbox"
                                    loadMailbox("Inbox")
                                }
                            }
                        },
                    )
                }
            },
        )
    } else {
        ResizableSplitPane(
            wide = wide,
            showDetail = selectedDetail != null,
            master = listPane,
            detail = detailPane,
        )
    }

    if (showFolders) {
        ModalBottomSheet(
            onDismissRequest = { showFolders = false },
            containerColor = SocialColors.CardBg,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 20.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Folders",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        showFolders = false
                        showOrganize = true
                    }) { Text("Organize") }
                }
                for ((name, icon) in MailFolders) {
                    val active = name == folder
                    ListItem(
                        colors = ListItemDefaults.colors(
                            containerColor = if (active) lerp(SocialColors.CardBg, accent, 0.22f) else Color.Transparent,
                        ),
                        leadingContent = { Icon(icon, null) },
                        headlineContent = { Text(name) },
                        modifier = Modifier.clickable {
                            showFolders = false
                            if (name == "Notifications") {
                                switchFolder(name, name, notifications = true)
                            } else {
                                switchFolder(name, name, notifications = false)
                                loadMailbox(name)
                            }
                        },
                    )
                }
                if (customFolders.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = SocialColors.Divider)
                    Text(
                        "Custom folders",
                        fontSize = 13.sp,
                        color = SocialColors.TextMuted,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                    )
                    for (cf in customFolders) {
                        val active = cf.id == folder
                        ListItem(
                            colors = ListItemDefaults.colors(
                                containerColor = if (active) lerp(SocialColors.CardBg, accent, 0.22f) else Color.Transparent,
                            ),
                            leadingContent = { Icon(Icons.Outlined.Folder, null) },
                            headlineContent = { Text(cf.name) },
                            modifier = Modifier.clickable {
                                showFolders = false
                                switchFolder(cf.id, cf.name, notifications = false)
                                loadMailbox(cf.id)
                            },
                        )
                    }
                }
                if (mailLabels.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = SocialColors.Divider)
                    Text(
                        "Labels",
                        fontSize = 13.sp,
                        color = SocialColors.TextMuted,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                    )
                    for (lbl in mailLabels) {
                        val key = "label:${lbl.id}"
                        val active = key == folder
                        ListItem(
                            colors = ListItemDefaults.colors(
                                containerColor = if (active) lerp(SocialColors.CardBg, accent, 0.22f) else Color.Transparent,
                            ),
                            leadingContent = { Icon(Icons.Outlined.Label, null) },
                            headlineContent = { Text(lbl.name) },
                            modifier = Modifier.clickable {
                                showFolders = false
                                switchFolder(key, "Label: ${lbl.name}", notifications = false)
                                loadMailbox(key)
                            },
                        )
                    }
                }
            }
        }
    }

    if (showOrganize) {
        MailOrganizeDialog(
            account = account,
            onChanged = { refreshMetadata() },
            onDismiss = { showOrganize = false },
            onToast = onToast,
        )
    }

    composeRequest?.let { req ->
        ComposeLetterDialog(
            account = account,
            request = req,
            sending = sending,
            error = sendError,
            deliveryOutcomes = deliveryOutcomes,
            onDismiss = {
                composeRequest = null
                sendError = null
                deliveryOutcomes = emptyList()
            },
            onSavedDraft = {
                onToast("Draft saved")
                if (folder == "Drafts") loadMailbox("Drafts")
            },
            onQueueSend = { letter, replyToId, replyAllToId, forwardOfId ->
                flushPendingSendDetached()
                if (undoSendEnabled) {
                    composeRequest = null
                    val job = scope.launch {
                        delay(5_000L)
                        pendingSendRef[0] = null
                        pendingSend = null
                        executeSend(letter, replyToId, replyAllToId, forwardOfId)
                    }
                    val next = PendingUndoSend(letter, replyToId, replyAllToId, forwardOfId, job)
                    pendingSendRef[0] = next
                    pendingSend = next
                } else {
                    executeSend(letter, replyToId, replyAllToId, forwardOfId)
                }
            },
            onRetryFailed = { letter, failedRecipients ->
                val retryLetter = letter.copy(
                    to = failedRecipients.joinToString(", "),
                    cc = "",
                    bcc = "",
                )
                executeSend(retryLetter, "", "", req.forwardOfId, forceLetterApi = true)
            },
            onToast = onToast,
        )
    }

    confirmPermanentDelete?.let { ids ->
        AlertDialog(
            onDismissRequest = { confirmPermanentDelete = null },
            title = { Text("Delete permanently?") },
            text = { Text("Remove ${ids.size} message(s) permanently? This cannot be undone.") },
            confirmButton = {
                Button(onClick = {
                    val targetIds = ids
                    confirmPermanentDelete = null
                    scope.launch {
                        runCatching { account.mail.deletePermanently(targetIds) }
                            .onSuccess {
                                if (selectedDetail?.id in targetIds) selectedDetail = null
                                selectedIds = emptySet()
                                selectionMode = false
                                loadMailbox()
                                onToast("Deleted permanently")
                            }
                            .onFailure { onToast("Permanent delete failed: ${it.message}") }
                    }
                }) { Text("Delete forever") }
            },
            dismissButton = {
                TextButton(onClick = { confirmPermanentDelete = null }) { Text("Cancel") }
            },
        )
    }

    reportMailDetail?.let { detail ->
        ReportAbuseDialog(
            targetLabel = "Mail from ${detail.from}",
            destinationServer = detail.from.substringAfter('@', "home server"),
            evidenceSummary = detail.subject.ifBlank { detail.body.take(100) },
            onDismiss = { reportMailDetail = null },
            onSubmit = { reason, note -> account.admin.reportMailMessage(detail.id, reason, note) },
            onToast = onToast,
        )
    }

    exportDetail?.let { detail ->
        TextPromptDialog(
            title = "Export mail",
            label = "Passphrase (optional)",
            confirmFieldLabel = "Confirm passphrase",
            obscure = true,
            confirmLabel = "Export",
            onDismiss = { exportDetail = null },
            onConfirm = { pass ->
                exportDetail = null
                scope.launch {
                    runCatching { account.mail.export(detail.id, pass) }
                        .onSuccess { bytes ->
                            val safe = detail.subject.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                            val saved = saveFile("$safe.sbmail", bytes, onToast)
                            if (saved != null) onToast("Exported mail to $saved")
                        }
                        .onFailure { e -> onToast("Export failed: ${e.message}") }
                }
            },
        )
    }
}
