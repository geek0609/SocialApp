package net.nosial.socialapp.ui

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
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.AllInbox
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.FileItem
import net.nosial.socialapp.model.MailDetail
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
    "Invitations" to Icons.Outlined.MarkEmailUnread,
    "Notifications" to Icons.Outlined.Notifications,
    "Shared" to Icons.Outlined.People,
    "Sent" to Icons.AutoMirrored.Outlined.Send,
    "Archive" to Icons.Outlined.Archive,
    "Spam" to Icons.Outlined.Report,
    "Trash" to Icons.Outlined.Delete,
)

private data class ComposeState(
    val initialTo: String = "",
    val initialSubject: String = "",
    val replyToId: String = "",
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
    var chip by remember { mutableStateOf("All") }
    var showNotificationsMode by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<MailSummary>>(emptyList()) }
    var selectedDetail by remember { mutableStateOf<MailDetail?>(null) }
    var loading by remember { mutableStateOf(false) }
    var loadingDetail by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    var showFolders by remember { mutableStateOf(false) }
    var composeState by remember { mutableStateOf<ComposeState?>(null) }
    var sending by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf<String?>(null) }
    var exportDetail by remember { mutableStateOf<MailDetail?>(null) }

    PlatformBackHandler(enabled = !wide && selectedDetail != null) {
        selectedDetail = null
    }

    LaunchedEffect(pendingNotificationId) {
        if (!pendingNotificationId.isNullOrBlank()) {
            showNotificationsMode = true
        }
    }

    fun loadMailbox(targetFolder: String = folder) {
        scope.launch {
            loading = true
            error = null
            runCatching { account.mailbox(targetFolder) }
                .onSuccess {
                    entries = it
                    loading = false
                }
                .onFailure {
                    loading = false
                    error = "Could not sync mailbox."
                }
        }
    }

    fun moveMail(id: String, target: String) {
        scope.launch {
            runCatching { account.moveMail(id, target) }
                .onSuccess {
                    if (selectedDetail?.id == id) selectedDetail = null
                    loadMailbox()
                    onToast(
                        when (target) {
                            "Archive" -> "Archived"
                            "Trash" -> "Moved to Trash"
                            else -> "Moved to $target"
                        },
                    )
                }
                .onFailure { e -> onToast("Move failed: ${e.message}") }
        }
    }

    fun downloadAttachment(file: FileItem) {
        scope.launch {
            runCatching { account.downloadFile(file.host, file.id) }
                .onSuccess { bytes ->
                    val saved = saveFile(file.name, bytes, onToast)
                    if (saved != null) onToast("Saved ${file.name} to $saved")
                }
                .onFailure { e -> onToast("Download failed: ${e.message}") }
        }
    }

    LaunchedEffect(account, liveRevision) {
        loadMailbox()
    }

    LaunchedEffect(pendingComposeTo) {
        if (!pendingComposeTo.isNullOrBlank()) {
            val target = pendingComposeTo
            onConsumedPendingCompose()
            composeState = ComposeState(initialTo = target)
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
                    onClick = { composeState = ComposeState() },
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
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = folder,
                        color = SocialColors.TextMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { loadMailbox() }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", modifier = Modifier.size(18.dp))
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
                if (filtered.isEmpty()) {
                    EmptyView(
                        icon = Icons.Outlined.Inbox,
                        title = "Nothing in $folder",
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(filtered, key = { "${folder}_${it.id}" }) { item ->
                            val isSelected = selectedDetail?.id == item.id
                            val bg = if (isSelected) lerp(SocialColors.SurfaceBg, accent, 0.2f) else Color.Transparent
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = bg),
                                leadingContent = { Avatar(item.from) },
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
                                    }
                                },
                                trailingContent = {
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                runCatching {
                                                    account.setMailFlag(item.id, "flagged", !item.flagged)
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
                                    scope.launch {
                                        loadingDetail = true
                                        runCatching { account.openMail(item.id) }
                                            .onSuccess {
                                                selectedDetail = it
                                                loadingDetail = false
                                                loadMailbox()
                                            }
                                            .onFailure { e ->
                                                loadingDetail = false
                                                onToast("Could not open message: ${e.message}")
                                            }
                                    }
                                },
                            )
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
                                IconButton(onClick = { moveMail(detail.id, "Archive") }) {
                                    Icon(Icons.Outlined.Archive, contentDescription = "Archive")
                                }
                                IconButton(onClick = { moveMail(detail.id, "Trash") }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Trash")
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
                                                moveMail(detail.id, "Inbox")
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Report spam") },
                                            onClick = {
                                                overflowOpen = false
                                                moveMail(detail.id, "Spam")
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
                            Spacer(Modifier.height(14.dp))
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
                            HorizontalDivider(modifier = Modifier.padding(vertical = 18.dp), color = SocialColors.Divider)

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

                            if (isInvite) {
                                Spacer(Modifier.height(22.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                runCatching { account.answerInvite(detail.id, true) }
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
                                                runCatching { account.answerInvite(detail.id, false) }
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
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val subj = if (detail.subject.startsWith("Re:")) detail.subject else "Re: ${detail.subject}"
                                        composeState = ComposeState(
                                            initialTo = detail.from,
                                            initialSubject = subj,
                                            replyToId = detail.id,
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.Reply, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Reply")
                                }
                                OutlinedButton(
                                    onClick = { exportDetail = detail },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Outlined.Download, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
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
                Text(
                    "Folders",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                )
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
                            folder = name
                            chip = "All"
                            selectedDetail = null
                            if (name == "Notifications") {
                                showNotificationsMode = true
                            } else {
                                showNotificationsMode = false
                                loadMailbox(name)
                            }
                        },
                    )
                }
            }
        }
    }

    composeState?.let { state ->
        ComposeMailDialog(
            state = state,
            sending = sending,
            error = sendError,
            onDismiss = {
                composeState = null
                sendError = null
            },
            onSend = { to, subject, body ->
                sending = true
                sendError = null
                scope.launch {
                    attempt { account.sendMail(to, subject, body, state.replyToId) }
                        .onSuccess {
                            composeState = null
                            onToast("Message sent")
                            loadMailbox()
                        }
                        .onFailure { e -> sendError = "Could not send message: ${e.message ?: "unknown error"}" }
                    sending = false
                }
            },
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
                    runCatching { account.exportMail(detail.id, pass) }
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

@Composable
private fun ComposeMailDialog(
    state: ComposeState,
    sending: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSend: (to: String, subject: String, body: String) -> Unit,
) {
    var to by remember(state) { mutableStateOf(state.initialTo) }
    var subject by remember(state) { mutableStateOf(state.initialSubject) }
    var body by remember(state) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!sending) onDismiss() },
        title = { Text(if (state.replyToId.isEmpty()) "New message" else "Reply") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.replyToId.isEmpty()) {
                    OutlinedTextField(
                        value = to,
                        enabled = !sending,
                        onValueChange = { to = it },
                        label = { Text("To") },
                        placeholder = { Text("name@server") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = subject,
                        enabled = !sending,
                        onValueChange = { subject = it },
                        label = { Text("Subject") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = body,
                    enabled = !sending,
                    onValueChange = { body = it },
                    label = { Text("Message") },
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(error, color = SocialColors.Danger, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !sending && body.trim().isNotEmpty() && (state.replyToId.isNotEmpty() || to.trim().isNotEmpty()),
                onClick = { onSend(to.trim(), subject.trim(), body.trim()) },
            ) {
                if (sending) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.AutoMirrored.Outlined.Send, null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text("Send")
            }
        },
        dismissButton = {
            TextButton(enabled = !sending, onClick = onDismiss) { Text("Cancel") }
        },
    )
}
