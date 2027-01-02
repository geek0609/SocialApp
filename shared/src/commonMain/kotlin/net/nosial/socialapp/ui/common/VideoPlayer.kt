package net.nosial.socialapp.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.nosial.socialapp.model.ChatAttachment
import net.nosial.socialapp.theme.SocialColors

@Composable
internal expect fun VideoPlayer(bytes: ByteArray, onError: (String) -> Unit)

@Composable
internal fun VideoPlayerDialog(
    attachment: ChatAttachment,
    load: suspend () -> ByteArray?,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    var data by remember(attachment.fileId) { mutableStateOf<ByteArray?>(null) }
    var error by remember(attachment.fileId) { mutableStateOf<String?>(null) }

    LaunchedEffect(attachment.fileId) {
        data = attempt { load() }.getOrNull()
        if (data == null) error = "Could not download video."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(attachment.name.ifBlank { "Video" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val video = data
                when {
                    error != null -> Text(error.orEmpty(), color = SocialColors.Danger)
                    video == null -> LinearProgressIndicator()
                    else -> VideoPlayer(video) { error = it }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = { TextButton(onClick = onSave) { Text("Save video") } },
    )
}
