package net.nosial.socialapp.ui.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.theme.LocalSocialPalette

@Composable
internal fun DesktopCommandPalette(
    commands: List<DesktopCommand>,
    onDismiss: () -> Unit,
) {
    val palette = LocalSocialPalette.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(commands, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            commands
        } else {
            commands.filter { it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("desktop_command_palette"),
        title = { Text("Go to or run command") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Type a section, setting, or action…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("desktop_command_input"),
                )
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (filtered.isEmpty()) {
                        item {
                            Text(
                                "No matching commands.",
                                color = palette.textMuted,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { cmd ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.cardBg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        onDismiss()
                                        cmd.run()
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(cmd.title, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                        if (cmd.subtitle.isNotBlank()) {
                                            Text(cmd.subtitle, color = palette.textMuted, fontSize = 11.5.sp)
                                        }
                                    }
                                    if (cmd.shortcut.isNotBlank()) {
                                        Text(cmd.shortcut, color = palette.textMuted, fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
