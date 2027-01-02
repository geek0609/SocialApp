package net.nosial.socialapp.ui.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.BotSummary
import net.nosial.socialapp.model.CreatedBot
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.EmptyView
import net.nosial.socialapp.ui.common.NewPassphraseFields
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.matches

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BotsPane(
    account: SocialAccount,
    onBack: (() -> Unit)?,
    onSaveFile: suspend (suggestedName: String, bytes: ByteArray) -> String?,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var bots by remember { mutableStateOf<List<BotSummary>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var manageBotAddress by remember { mutableStateOf<String?>(null) }
    var deleteBotTarget by remember { mutableStateOf<BotSummary?>(null) }
    var createdBot by remember { mutableStateOf<CreatedBot?>(null) }

    fun loadBots() {
        scope.launch {
            loading = true
            loadError = null
            attempt { account.bots.list() }
                .onSuccess {
                    bots = it
                    loading = false
                }
                .onFailure { e ->
                    loadError = e.message?.takeIf { it.isNotBlank() } ?: "Could not load bots."
                    loading = false
                }
        }
    }

    LaunchedEffect(account) { loadBots() }

    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                title = { Text("Bots") },
                actions = {
                    IconButton(onClick = ::loadBots) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreate = true },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text("New bot") },
                modifier = Modifier.testTag("new_bot_fab"),
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            loadError?.let { errMsg ->
                Surface(color = SocialColors.Danger.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(errMsg, color = SocialColors.Danger, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = ::loadBots) { Text("Retry") }
                    }
                }
            }
            if (bots.isEmpty()) {
                EmptyView(
                    icon = Icons.Outlined.SmartToy,
                    title = if (loadError != null) "Could not load bots" else "No bots yet",
                    subtitle = loadError ?: "Create a bot on your Socialbox server.",
                    action = if (loadError != null) ({ Button(onClick = ::loadBots) { Text("Retry") } }) else null,
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(bots, key = { it.address }) { b ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Avatar(b.address) },
                            headlineContent = { Text(b.address) },
                            supportingContent = {
                                Text(
                                    "${b.commands} commands · Created ${PlatformEnv.formatTimestamp(b.created)}",
                                    color = SocialColors.TextMuted,
                                )
                            },
                            trailingContent = {
                                IconButton(onClick = { deleteBotTarget = b }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete bot", tint = SocialColors.Danger)
                                }
                            },
                            modifier = Modifier.clickable { manageBotAddress = b.address },
                        )
                    }
                }
            }
        }
    }

    deleteBotTarget?.let { b ->
        AlertDialog(
            onDismissRequest = { deleteBotTarget = null },
            title = { Text("Delete bot?") },
            text = { Text("Permanently delete ${b.address}? Existing bot keys will stop working.") },
            confirmButton = {
                Button(onClick = {
                    deleteBotTarget = null
                    scope.launch {
                        runCatching { account.bots.delete(b.address) }
                            .onSuccess {
                                onToast("Deleted ${b.address}")
                                loadBots()
                            }
                            .onFailure { e -> onToast("Delete failed: ${e.message}") }
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteBotTarget = null }) { Text("Cancel") } },
        )
    }

    manageBotAddress?.let { botAddr ->
        BotManagementDialog(
            account = account,
            botAddress = botAddr,
            onSaveFile = onSaveFile,
            onDismiss = {
                manageBotAddress = null
                loadBots()
            },
            onToast = onToast,
        )
    }

    if (showCreate) {
        CreateBotDialog(
            account = account,
            onDismiss = { showCreate = false },
            onCreated = { created ->
                showCreate = false
                createdBot = created
                loadBots()
            },
        )
    }

    createdBot?.let { created ->
        SaveBotKeyDialog(
            created = created,
            onSaveFile = onSaveFile,
            onToast = onToast,
            onDone = { createdBot = null },
        )
    }
}

@Composable
private fun CreateBotDialog(
    account: SocialAccount,
    onDismiss: () -> Unit,
    onCreated: (CreatedBot) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    val passphrase = remember { TextFieldState() }
    val confirmation = remember { TextFieldState() }
    var creating by remember { mutableStateOf(false) }
    var createError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!creating) onDismiss() },
        title = { Text("New bot") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = user,
                    enabled = !creating,
                    onValueChange = { user = it },
                    label = { Text("Bot username") },
                    placeholder = { Text("backup-bot") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("bot_username_field"),
                )
                OutlinedTextField(
                    value = name,
                    enabled = !creating,
                    onValueChange = { name = it },
                    label = { Text("Display name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                NewPassphraseFields(
                    state = passphrase,
                    confirmation = confirmation,
                    label = "Key passphrase (optional)",
                    enabled = !creating,
                )
                if (createError != null) {
                    Text(createError!!, color = SocialColors.Danger, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !creating && user.trim().isNotEmpty() && confirmation.matches(passphrase),
                onClick = {
                    val u = user.trim()
                    val n = name.trim()
                    val p = passphrase.text.toString()
                    creating = true
                    createError = null
                    scope.launch {
                        runCatching { account.bots.create(u, n, p) }
                            .onSuccess { created ->
                                creating = false
                                onCreated(created)
                            }
                            .onFailure { e ->
                                creating = false
                                createError = e.message ?: "Could not create bot."
                            }
                    }
                },
            ) {
                if (creating) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(enabled = !creating, onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun SaveBotKeyDialog(
    created: CreatedBot,
    onSaveFile: suspend (suggestedName: String, bytes: ByteArray) -> String?,
    onToast: (String) -> Unit,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var savedBotKeyPath by remember(created) { mutableStateOf<String?>(null) }
    var saveBotKeyError by remember(created) { mutableStateOf<String?>(null) }
    var savingBotKey by remember(created) { mutableStateOf(false) }
    val safeName = created.bot.address.replace(Regex("[^a-zA-Z0-9._@-]"), "_")

    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        title = { Text("Save bot key") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(created.bot.address, fontWeight = FontWeight.SemiBold)
                Text(
                    "Save this .sbkey file before closing. The bot key is only shown once and cannot be retrieved again.",
                    color = SocialColors.TextMuted,
                    fontSize = 13.sp,
                )
                savedBotKeyPath?.let { path ->
                    Text("Saved to $path", color = SocialColors.Verified, fontSize = 13.sp)
                }
                saveBotKeyError?.let { err ->
                    Text(err, color = SocialColors.Danger, fontSize = 13.sp)
                }
                OutlinedButton(
                    enabled = !savingBotKey,
                    onClick = {
                        scope.launch {
                            savingBotKey = true
                            saveBotKeyError = null
                            runCatching { onSaveFile("$safeName.sbkey", created.key) }
                                .onSuccess { path ->
                                    savingBotKey = false
                                    if (path != null) {
                                        savedBotKeyPath = path
                                        onToast("Saved bot key to $path")
                                    }
                                }
                                .onFailure { e ->
                                    savingBotKey = false
                                    saveBotKeyError = e.message ?: "Could not save bot key. Choose another location."
                                }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (savingBotKey) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Outlined.Download, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(if (savedBotKeyPath != null) "Save another copy" else "Save .sbkey")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = savedBotKeyPath != null && !savingBotKey,
                onClick = onDone,
                modifier = Modifier.testTag("bot_key_done_button"),
            ) { Text("Done") }
        },
    )
}
