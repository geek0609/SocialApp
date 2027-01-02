package net.nosial.socialapp.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.ProfileValue
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.pickFile

@Composable
internal fun ProfileSettings(account: SocialAccount, refresh: () -> Unit) = key(account) {
    var open by remember { mutableStateOf(false) }
    var links by remember { mutableStateOf(false) }
    Card {
        ListItem(
            modifier = Modifier.clickable { open = true },
            headlineContent = { Text("Edit profile") },
            supportingContent = { Text("Photo, personal details and visibility") },
        )
        ListItem(
            modifier = Modifier.clickable { links = true },
            headlineContent = { Text("Look up a Socialbox link") },
        )
    }
    if (open) ProfileEditor(account, refresh) { open = false }
    if (links) LinkLookup(account) { links = false }
}

@Composable
private fun LinkLookup(account: SocialAccount, close: () -> Unit) {
    var input by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Look up a Socialbox link") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Look up a person, group, board, message, post or file. The origin server can see the lookup.")
                OutlinedTextField(input, {
                    input = it
                    result = ""
                }, label = { Text("Socialbox link") }, enabled = !busy)
                if (busy) LinearProgressIndicator()
                if (result.isNotBlank()) SelectionContainer { Text(result) }
            }
        },
        confirmButton = {
            Button(enabled = !busy && input.isNotBlank(), onClick = {
                busy = true
                scope.launch {
                    result = attempt { account.profile.resolveSocialLink(input) }.getOrElse { it.message ?: "Lookup failed" }
                    busy = false
                }
            }) { Text("Look up") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Close") } },
    )
}

private fun ProfileValue.label() = field.replace(Regex("([a-z])([A-Z])"), "$1 $2")

@Composable
private fun ProfileEditor(account: SocialAccount, refresh: () -> Unit, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf(emptyList<ProfileValue>()) }
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    var editing by remember { mutableStateOf<ProfileValue?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var removePhoto by remember { mutableStateOf(false) }

    suspend fun readImage() {
        val bytes = account.profile.image()
        image = bytes?.let { withContext(Dispatchers.Default) { PlatformEnv.decodeImage(it, 320) } }
    }

    fun execute(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                attempt { block() }.onFailure { error = it.message ?: "Could not update profile." }
            } finally {
                busy = false
            }
        }
    }

    fun load() = execute {
        rows = account.profile.values()
        readImage()
    }
    LaunchedEffect(Unit) { load() }

    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text(editing?.label() ?: "Edit profile") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                val row = editing
                if (row == null) {
                    if (error != null) TextButton(onClick = ::load) { Text("Retry") }
                    image?.let { Image(it, "Profile picture", Modifier.size(86.dp).align(Alignment.CenterHorizontally)) }
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton(enabled = !busy, onClick = {
                            execute {
                                val file = pickFile("Choose profile picture") { error = it } ?: return@execute
                                account.profile.setImage(file.bytes)
                                removePhoto = false
                                refresh()
                                readImage()
                            }
                        }) { Text("Choose photo") }
                        if (image != null) {
                            TextButton(enabled = !busy, onClick = {
                                if (!removePhoto) {
                                    removePhoto = true
                                } else {
                                    execute {
                                        account.profile.setImage(null)
                                        removePhoto = false
                                        image = null
                                        refresh()
                                    }
                                }
                            }) { Text(if (removePhoto) "Confirm removal" else "Remove photo") }
                        }
                    }
                    for (item in rows) {
                        HorizontalDivider()
                        Column(
                            Modifier.fillMaxWidth().clickable(enabled = !busy) {
                                editing = item
                                error = null
                            }.padding(vertical = 8.dp),
                        ) {
                            Text(item.label(), style = MaterialTheme.typography.titleSmall)
                            Text(if (item.present) item.value else "Add", maxLines = 2)
                            if (item.present) Text(item.visibility.ifEmpty { "Server default" }, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                } else {
                    var value by remember(row) { mutableStateOf(row.value) }
                    val originalAudience = row.visibility.ifEmpty { "Private" }
                    var audience by remember(row) { mutableStateOf(originalAudience) }
                    var deleting by remember(row) { mutableStateOf(false) }
                    val changingAudience = row.present && audience != originalAudience
                    OutlinedTextField(value, { value = it }, enabled = !busy && !changingAudience, label = { Text(row.label()) })
                    Text("Who can see this?")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (option in listOf("Private", "Contacts", "Public")) {
                            FilterChip(
                                selected = option == audience, enabled = !busy && (!row.present || value == row.value),
                                onClick = { audience = option }, label = { Text(option) },
                            )
                        }
                    }
                    if (changingAudience) Text("Save visibility first, then edit the value.")

                    fun update(delete: Boolean) = execute {
                        if (delete) account.profile.deleteValue(row.field) else account.profile.saveValue(row, value, audience)
                        editing = null
                        refresh()
                        rows = account.profile.values()
                    }
                    Button(enabled = !busy && value.isNotBlank() && (value != row.value || changingAudience), onClick = { update(false) }) {
                        Text(if (changingAudience) "Save visibility" else "Save")
                    }
                    if (row.present) {
                        TextButton(enabled = !busy, onClick = {
                            if (deleting) update(true) else deleting = true
                        }) { Text(if (deleting) "Confirm removal" else "Remove field") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                if (editing == null) {
                    close()
                } else {
                    editing = null
                    error = null
                }
            }) { Text(if (editing == null) "Close" else "Back") }
        },
    )
}
