package net.nosial.socialapp.ui.contacts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.ContactItem
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.PlatformBackHandler
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.EmptyView
import net.nosial.socialapp.ui.common.ResizableSplitPane
import net.nosial.socialapp.ui.common.SearchPill
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.attempt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsTab(
    account: SocialAccount,
    wide: Boolean,
    accountAvatar: (@Composable () -> Unit)?,
    onStartChat: (String) -> Unit,
    onSendMail: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val accent = LocalAppUiSettings.current.accent

    var search by remember { mutableStateOf("") }
    var contacts by remember { mutableStateOf<List<ContactItem>>(emptyList()) }
    var selected by remember { mutableStateOf<ContactItem?>(null) }
    var loading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }

    var showAddDialog by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<ContactItem?>(null) }
    var deleteTarget by remember { mutableStateOf<ContactItem?>(null) }

    PlatformBackHandler(enabled = !wide && selected != null) {
        selected = null
    }

    fun loadContacts() {
        scope.launch {
            loading = true
            loadError = null
            attempt { account.contacts.list() }
                .onSuccess { rows ->
                    contacts = rows
                    selected = selected?.let { cur -> rows.firstOrNull { it.address == cur.address } }
                    loading = false
                }
                .onFailure { e ->
                    loadError = e.message?.takeIf { it.isNotBlank() } ?: "Could not load contacts."
                    loading = false
                }
        }
    }

    LaunchedEffect(account) {
        loadContacts()
    }

    var group by remember(account) { mutableStateOf<net.nosial.socialapp.model.ContactList?>(null) }
    val filtered = remember(contacts, search, group) {
        val q = search.trim().lowercase()
        contacts.filter { c ->
            if (group?.members?.contains(c.address) == false) return@filter false
            q.isEmpty() ||
                c.displayName.lowercase().contains(q) ||
                c.address.lowercase().contains(q)
        }.sortedBy { (it.displayName.ifBlank { it.address }).lowercase() }
    }

    val listPane: @Composable () -> Unit = {
        Scaffold(
            containerColor = SocialColors.SurfaceBg,
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(Icons.Outlined.PersonAdd, contentDescription = "Add contact")
                }
            },
        ) { innerPadding ->
            Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                SearchPill(
                    value = search,
                    onValueChange = { search = it },
                    hint = "Search contacts",
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { loadContacts() }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh contacts", modifier = Modifier.size(18.dp))
                            }
                            accountAvatar?.invoke()
                        }
                    },
                )
                ContactTools(account, contacts, group, { group = it }, ::loadContacts)
                if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                loadError?.let { errMsg ->
                    Surface(color = SocialColors.Danger.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(errMsg, color = SocialColors.Danger, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { loadContacts() }) { Text("Retry") }
                        }
                    }
                }
                if (filtered.isEmpty()) {
                    EmptyView(
                        icon = Icons.Outlined.Contacts,
                        title = if (loadError != null) "Could not load contacts" else "No contacts yet",
                        subtitle = loadError ?: "Add people by their Socialbox address to chat or send mail.",
                        action = {
                            if (loadError != null) {
                                Button(onClick = { loadContacts() }) { Text("Retry") }
                            } else {
                                Button(onClick = { showAddDialog = true }) {
                                    Icon(Icons.Outlined.PersonAdd, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add contact")
                                }
                            }
                        },
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(filtered, key = { _, c -> c.address }) { idx, c ->
                            val letter = c.displayName.ifBlank { c.address }.firstOrNull()?.uppercase() ?: "#"
                            val prevLetter = if (idx == 0) {
                                ""
                            } else {
                                val prev = filtered[idx - 1]
                                prev.displayName.ifBlank { prev.address }.firstOrNull()?.uppercase() ?: "#"
                            }
                            if (letter != prevLetter) {
                                Text(
                                    text = letter,
                                    color = SocialColors.TextMuted,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                                )
                            }
                            val isSelected = selected?.address == c.address
                            val bg = if (isSelected) lerp(SocialColors.SurfaceBg, accent, 0.2f) else Color.Transparent
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = bg),
                                leadingContent = { Avatar(c.displayName) },
                                content = { Text(c.displayName) },
                                supportingContent = { Text(c.address, color = SocialColors.TextMuted) },
                                trailingContent = {
                                    when {
                                        c.blocked -> Icon(
                                            Icons.Outlined.Block,
                                            "Blocked",
                                            tint = SocialColors.Danger,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        c.verified -> Icon(
                                            Icons.Outlined.VerifiedUser,
                                            "Trusted",
                                            tint = SocialColors.Verified,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                },
                                modifier = Modifier.clickable { selected = c },
                            )
                        }
                    }
                }
            }
        }
    }

    val detailPane: @Composable () -> Unit = {
        val c = selected
        if (c == null) {
            EmptyView(
                icon = Icons.Outlined.Person,
                title = "Select a contact",
                subtitle = "Inspect trust details or start a chat or message.",
            )
        } else {
            Scaffold(
                containerColor = SocialColors.SurfaceBg,
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                        navigationIcon = {
                            if (!wide) {
                                IconButton(onClick = { selected = null }) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                                }
                            }
                        },
                        title = {},
                        actions = {
                            IconButton(onClick = { editTarget = c }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit")
                            }
                            IconButton(
                                onClick = { deleteTarget = c },
                            ) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Remove", tint = SocialColors.Danger)
                            }
                        },
                    )
                },
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Avatar(c.displayName, size = 88.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(c.displayName, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    SelectionContainer {
                        Text(c.address, color = SocialColors.TextMuted)
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { onStartChat(c.address) }) {
                            Icon(Icons.Outlined.Forum, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Chat")
                        }
                        OutlinedButton(onClick = { onSendMail(c.address) }) {
                            Icon(Icons.Outlined.Mail, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mail")
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = {
                                Icon(
                                    imageVector = if (c.verified) Icons.Outlined.VerifiedUser else Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = if (c.verified) SocialColors.Verified else SocialColors.TextMuted,
                                )
                            },
                            content = {
                                Text(
                                    if (c.verified) {
                                        "Trusted contact"
                                    } else if (c.blocked) {
                                        "Blocked"
                                    } else {
                                        "Known contact"
                                    },
                                )
                            },
                            trailingContent = { ContactActions(account, c, ::loadContacts) },
                        )
                        if (c.notes.isNotBlank()) {
                            HorizontalDivider(color = SocialColors.Divider)
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                leadingContent = { Icon(Icons.AutoMirrored.Outlined.Notes, null) },
                                content = { Text("Notes") },
                                supportingContent = { Text(c.notes, color = SocialColors.TextMuted) },
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                runCatching { account.contacts.setBlocked(c.address, !c.blocked) }
                                    .onSuccess {
                                        loadContacts()
                                        onToast(if (c.blocked) "Unblocked" else "Blocked")
                                    }
                                    .onFailure { e -> onToast("Action failed: ${e.message}") }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val tint = if (c.blocked) SocialColors.Verified else SocialColors.Danger
                        Icon(
                            imageVector = if (c.blocked) Icons.Outlined.CheckCircle else Icons.Outlined.Block,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (c.blocked) "Unblock contact" else "Block contact", color = tint)
                    }
                }
            }
        }
    }

    ResizableSplitPane(
        wide = wide,
        showDetail = selected != null,
        master = listPane,
        detail = detailPane,
    )

    if (showAddDialog) {
        TextPromptDialog(
            title = "Add contact",
            label = "Socialbox address",
            hint = "name@server",
            confirmLabel = "Send request",
            onDismiss = { showAddDialog = false },
            onConfirm = { addr ->
                showAddDialog = false
                if (addr.isNotBlank()) {
                    scope.launch {
                        runCatching { account.contacts.request(addr.trim()) }
                            .onSuccess {
                                onToast("Contact request sent to ${addr.trim()}")
                                loadContacts()
                            }
                            .onFailure { e -> onToast("Could not send request: ${e.message}") }
                    }
                }
            },
        )
    }

    deleteTarget?.let { c ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Remove contact?") },
            text = { Text("Remove ${c.displayName} (${c.address}) from your contacts?") },
            confirmButton = {
                Button(onClick = {
                    deleteTarget = null
                    scope.launch {
                        runCatching { account.contacts.delete(c.address) }
                            .onSuccess {
                                if (selected?.address == c.address) selected = null
                                onToast("Removed ${c.displayName}")
                                loadContacts()
                            }
                            .onFailure { e -> onToast("Delete failed: ${e.message}") }
                    }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } },
        )
    }

    editTarget?.let { contact ->
        EditContactDialog(
            contact = contact,
            onDismiss = { editTarget = null },
            onSave = { name, notes ->
                editTarget = null
                scope.launch {
                    runCatching { account.contacts.update(contact.address, name, notes) }
                        .onSuccess {
                            loadContacts()
                            onToast("Contact updated")
                        }
                        .onFailure { e -> onToast("Could not update contact: ${e.message}") }
                }
            },
        )
    }
}

@Composable
private fun EditContactDialog(
    contact: ContactItem,
    onDismiss: () -> Unit,
    onSave: (displayName: String, notes: String) -> Unit,
) {
    var name by remember(contact) {
        mutableStateOf(if (contact.displayName == contact.address) "" else contact.displayName)
    }
    var notes by remember(contact) { mutableStateOf(contact.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit contact") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name.trim(), notes.trim()) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
