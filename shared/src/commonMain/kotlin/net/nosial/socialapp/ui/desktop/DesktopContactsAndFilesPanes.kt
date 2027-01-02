package net.nosial.socialapp.ui.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.ContactAccess
import net.nosial.socialapp.model.ContactItem
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.LocalSocialPalette
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.EmptyView
import net.nosial.socialapp.ui.common.ResizableSplitPane
import net.nosial.socialapp.ui.common.SearchPill
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.formatBytes
import net.nosial.socialapp.ui.files.FilesDriveDialogs
import net.nosial.socialapp.ui.files.FilesDriveState

/** SocialDesktop-style Files view: Upload sidebar on left, structured table + inline previews on right. */
@Composable
internal fun DesktopFilesPane(
    account: SocialAccount,
    accountDirectory: String,
    widthTier: DesktopWidthTier,
    keepDriveCopies: Boolean,
    onKeepDriveCopiesChange: ((Boolean) -> Unit)?,
    cacheLimitMb: Int,
    onCacheLimitMbChange: ((Int) -> Unit)?,
    onOpenPortable: () -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val palette = LocalSocialPalette.current
    val accent = LocalAppUiSettings.current.accent
    val state = remember(account, accountDirectory) {
        FilesDriveState(
            account = account,
            accountDirectory = accountDirectory,
            scope = scope,
            onPickFilePath = PlatformEnv::pickFilePath,
            onSaveFileFromPath = PlatformEnv::saveFileFromPath,
            onToast = onToast,
            initialCacheLimitMb = cacheLimitMb,
        )
    }

    LaunchedEffect(cacheLimitMb) { state.cacheLimitMb = cacheLimitMb.coerceIn(32, 4096) }
    LaunchedEffect(account) { state.loadDrive() }
    LaunchedEffect(state.activeTransferId) {
        while (state.activeTransferId != null) {
            state.activeTransfers = runCatching { account.drive.activeTransfers() }.getOrDefault(emptyList())
            delay(250)
        }
        state.activeTransfers = emptyList()
    }
    DisposableEffect(account) { onDispose { state.dispose() } }

    Row(modifier = Modifier.fillMaxSize().testTag("desktop_files_pane")) {
        if (widthTier >= DesktopWidthTier.Medium) {
            Column(
                modifier = Modifier
                    .width(214.dp)
                    .fillMaxHeight()
                    .background(palette.barBg)
                    .padding(10.dp)
                    .testTag("desktop_files_sidebar"),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Files", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = palette.textPrimary)
                Button(
                    onClick = state::startStreamingUpload,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().height(38.dp).testTag("desktop_drive_upload"),
                ) {
                    Icon(Icons.Outlined.Upload, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Upload", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                Spacer(Modifier.height(4.dp))
                for ((id, icon) in listOf(
                    "My files" to Icons.Outlined.Folder,
                    "Starred" to Icons.Outlined.StarBorder,
                    "Trash" to Icons.Outlined.Delete,
                )) {
                    val active = state.filter == id
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) accent.copy(alpha = 0.22f) else Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { state.selectFilter(id) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(icon, null, tint = if (active) accent else palette.textSecondary, modifier = Modifier.size(17.dp))
                            Text(id, fontSize = 13.sp, color = if (active) palette.textPrimary else palette.textSecondary)
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                state.primaryFileQuota?.takeIf { it.bytesLimit > 0L }?.let { q ->
                    val ratio = (q.bytes.toFloat() / q.bytesLimit.toFloat()).coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "${formatBytes(q.bytes)} / ${formatBytes(q.bytesLimit)}",
                            color = palette.textMuted,
                            fontSize = 11.5.sp,
                        )
                        LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth())
                    }
                }
                OutlinedButton(onClick = { state.showCreateFolder = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.CreateNewFolder, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New folder", fontSize = 12.sp)
                }
                OutlinedButton(onClick = { state.showStorageDialog = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Storage, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Storage & cache", fontSize = 12.sp)
                }
                TextButton(onClick = onOpenPortable, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Description, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Socialbox file", fontSize = 12.sp)
                }
            }
            VerticalDivider(color = palette.divider)
        }

        Column(modifier = Modifier.weight(1f).fillMaxHeight().background(palette.surfaceBg)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    state.breadcrumbs.lastOrNull()?.name ?: state.filter,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (state.filter == "My files" && state.currentFolderId.isNotBlank()) {
                    TextButton(onClick = state::navigateUp) { Text("Up") }
                }
                if (state.filter == "Trash" && state.visibleFiles.isNotEmpty()) {
                    TextButton(onClick = { state.confirmEmptyTrash = true }) {
                        Text("Empty trash", color = palette.danger)
                    }
                }
            }
            HorizontalDivider(color = palette.divider)
            if (state.loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            val folders = state.childFolders
            val files = state.visibleFiles
            if (folders.isEmpty() && files.isEmpty()) {
                EmptyView(icon = Icons.Outlined.Folder, title = "No files in ${state.filter}")
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    items(folders, key = { "folder_${it.id}" }) { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { state.openFolder(folder.id) }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Folder, null, tint = accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(folder.name, color = palette.textPrimary, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                            Text("Folder", color = palette.textMuted, fontSize = 12.sp)
                        }
                    }
                    items(files, key = { "${it.host}_${it.id}" }) { file ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { state.openPreview(file) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.InsertDriveFile, null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                file.name,
                                color = palette.textPrimary,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(formatBytes(file.size), color = palette.textMuted, fontSize = 12.sp, modifier = Modifier.width(82.dp))
                            IconButton(onClick = { state.toggleStar(file) }, modifier = Modifier.size(30.dp)) {
                                Icon(
                                    if (file.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                    contentDescription = "Star",
                                    tint = if (file.starred) accent else palette.textMuted,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                            IconButton(onClick = { state.startStreamingDownload(file) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Outlined.Download, contentDescription = "Download", tint = palette.textSecondary, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    FilesDriveDialogs(
        state = state,
        keepDriveCopies = keepDriveCopies,
        onKeepDriveCopiesChange = onKeepDriveCopiesChange,
        onCacheLimitMbChange = onCacheLimitMbChange,
        onToast = onToast,
    )
}

/** SocialDesktop-style Contacts view: quick-avatar strip + alphabetical list | right hero profile with 6 action tiles. */
@Composable
internal fun DesktopContactsPane(
    account: SocialAccount,
    widthTier: DesktopWidthTier,
    onStartChat: (String) -> Unit,
    onSendMail: (String) -> Unit,
    onOpenBoards: () -> Unit,
    onOpenFiles: () -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val palette = LocalSocialPalette.current
    val accent = LocalAppUiSettings.current.accent

    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    var contacts by remember { mutableStateOf<List<ContactItem>>(emptyList()) }
    var selected by remember { mutableStateOf<ContactItem?>(null) }
    var access by remember { mutableStateOf<ContactAccess?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            attempt { account.contacts.list() }
                .onSuccess { list ->
                    contacts = list
                    selected = selected?.let { cur -> list.firstOrNull { it.address == cur.address } } ?: list.firstOrNull()
                }
                .onFailure { onToast("Could not load contacts: ${it.message}") }
        }
    }

    LaunchedEffect(account) { reload() }
    LaunchedEffect(selected?.address) {
        val addr = selected?.address ?: return@LaunchedEffect
        access = attempt { account.contacts.access(addr) }.getOrNull()
    }

    val filtered = remember(contacts, search, filter) {
        val q = search.trim().lowercase()
        contacts
            .filter { c ->
                when (filter) {
                    "Trusted" -> c.trust.equals("Trusted", ignoreCase = true) || c.verified
                    "Blocked" -> c.blocked
                    else -> true
                }
            }
            .filter { c -> q.isEmpty() || c.displayName.lowercase().contains(q) || c.address.lowercase().contains(q) }
            .sortedBy { it.displayName.ifBlank { it.address }.lowercase() }
    }

    ResizableSplitPane(
        wide = widthTier.showSideBySideListAndDetail,
        showDetail = selected != null,
        master = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.barBg)
                    .padding(10.dp)
                    .testTag("desktop_contacts_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Contacts", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { showAdd = true }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Outlined.PersonAdd, contentDescription = "Add contact", modifier = Modifier.size(18.dp))
                    }
                }
                SearchPill(value = search, onValueChange = { search = it }, hint = "Search contacts")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (chip in listOf("All", "Trusted", "Blocked")) {
                        FilterChip(selected = filter == chip, onClick = { filter = chip }, label = { Text(chip, fontSize = 12.sp) })
                    }
                }
                if (filtered.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        for (c in filtered.take(8)) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable { selected = c }.width(48.dp),
                            ) {
                                Avatar(name = c.displayName.ifBlank { c.address }, size = 34.dp)
                                Text(
                                    c.displayName.ifBlank { c.address.substringBefore('@') },
                                    fontSize = 10.5.sp,
                                    color = palette.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val grouped = filtered.groupBy { it.displayName.ifBlank { it.address }.firstOrNull()?.uppercaseChar() ?: '#' }
                    for ((letter, group) in grouped) {
                        item(key = "hdr_$letter") {
                            Text(
                                letter.toString(),
                                color = palette.textMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        items(group, key = { it.address }) { c ->
                            val isSel = selected?.address == c.address
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSel) accent.copy(alpha = 0.22f) else Color.Transparent,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { selected = c },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Avatar(name = c.displayName.ifBlank { c.address }, size = 34.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            c.displayName.ifBlank { c.address },
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(c.address, color = palette.textMuted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (c.verified) {
                                        Icon(Icons.Outlined.VerifiedUser, null, tint = palette.verified, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        detail = {
            val contact = selected
            if (contact == null) {
                EmptyView(icon = Icons.Outlined.Person, title = "Select a contact")
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.surfaceBg)
                        .verticalScroll(rememberScrollState())
                        .padding(28.dp)
                        .testTag("desktop_contact_hero"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Avatar(name = contact.displayName.ifBlank { contact.address }, size = 72.dp)
                    Text(contact.displayName.ifBlank { contact.address }, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.clickable {
                            clipboard.setText(AnnotatedString(contact.address))
                            onToast("Copied ${contact.address}")
                        },
                    ) {
                        Text(contact.address, color = palette.textMuted, fontSize = 13.sp)
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy address", tint = palette.textMuted, modifier = Modifier.size(14.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        HeroActionTile(Icons.Outlined.Forum, "Message", accent) { onStartChat(contact.address) }
                        HeroActionTile(Icons.Outlined.Mail, "Mail", accent) { onSendMail(contact.address) }
                        HeroActionTile(Icons.Outlined.RssFeed, "Timeline", accent, onOpenBoards)
                        HeroActionTile(Icons.Outlined.Share, "Share", accent) {
                            clipboard.setText(AnnotatedString(contact.address))
                            onToast("Copied contact address")
                        }
                        HeroActionTile(Icons.Outlined.Folder, "Files", accent, onOpenFiles)
                        HeroActionTile(Icons.Outlined.Person, "Profile", accent) {
                            onToast("${contact.displayName.ifBlank { contact.address }} · ${contact.trust}")
                        }
                    }

                    HorizontalDivider(color = palette.divider)
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Trust status: ${contact.trust}", fontSize = 13.sp, color = palette.textPrimary)
                        access?.let { info ->
                            if (info.fingerprint.isNotBlank()) {
                                SelectionContainer {
                                    Text("Account key fingerprint: ${info.fingerprint}", fontSize = 12.5.sp, color = palette.textSecondary)
                                }
                            }
                            if (info.received.isNotBlank()) {
                                Text("Their trust: ${info.received}", fontSize = 12.5.sp, color = palette.textMuted)
                            }
                        }
                        if (contact.notes.isNotBlank()) {
                            Text("Notes: ${contact.notes}", fontSize = 12.5.sp, color = palette.textSecondary)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            scope.launch {
                                attempt { account.contacts.setTrust(contact.address, !contact.verified) }
                                    .onSuccess {
                                        onToast(if (contact.verified) "Removed trust" else "Marked trusted")
                                        reload()
                                    }
                                    .onFailure { onToast(it.message ?: "Failed") }
                            }
                        }) {
                            Icon(Icons.Outlined.CheckCircle, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (contact.verified) "Stop trusting" else "Trust")
                        }
                        OutlinedButton(onClick = {
                            scope.launch {
                                attempt { account.contacts.setBlocked(contact.address, !contact.blocked) }
                                    .onSuccess {
                                        onToast(if (contact.blocked) "Unblocked" else "Blocked")
                                        reload()
                                    }
                                    .onFailure { onToast(it.message ?: "Failed") }
                            }
                        }) {
                            Icon(Icons.Outlined.Block, null, tint = palette.danger, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (contact.blocked) "Unblock" else "Block", color = palette.danger)
                        }
                    }
                }
            }
        },
    )

    if (showAdd) {
        TextPromptDialog(
            title = "Add contact",
            label = "Socialbox address",
            hint = "alice@nosial.net",
            minLength = 3,
            confirmLabel = "Add",
            onDismiss = { showAdd = false },
            onConfirm = { addr ->
                showAdd = false
                scope.launch {
                    attempt { account.contacts.request(addr.trim()) }
                        .onSuccess {
                            onToast("Sent contact request to $addr")
                            reload()
                        }
                        .onFailure { onToast(it.message ?: "Could not add contact") }
                }
            },
        )
    }
}

@Composable
private fun HeroActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
) {
    val palette = LocalSocialPalette.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Surface(
            shape = CircleShape,
            color = accent.copy(alpha = 0.20f),
            modifier = Modifier.size(44.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(20.dp))
            }
        }
        Text(label, fontSize = 11.5.sp, color = palette.textSecondary)
    }
}
