package net.nosial.socialapp.ui.admin

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.attempt

@Composable
fun ReportAbuseDialog(
    targetLabel: String,
    destinationServer: String,
    evidenceSummary: String,
    onDismiss: () -> Unit,
    onSubmit: suspend (reason: String, note: String) -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf("spam") }
    var note by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        title = { Text("Report abuse") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Target: $targetLabel", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text("Destination server: $destinationServer", color = SocialColors.TextMuted, fontSize = 12.sp)
                Text("Evidence sent: $evidenceSummary", color = SocialColors.TextMuted, fontSize = 12.sp)
                Text(
                    "Reporting sends evidence to server administrators. Blocking a contact is separate and stays private.",
                    color = SocialColors.TextMuted,
                    fontSize = 11.5.sp,
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (r in listOf("spam", "harassment", "illegal", "impersonation", "other")) {
                        FilterChip(selected = reason == r, onClick = { reason = r }, label = { Text(r) })
                    }
                }
                OutlinedTextField(
                    value = note,
                    enabled = !submitting,
                    onValueChange = { note = it },
                    label = { Text("Additional details (optional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = SocialColors.Danger, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            Button(
                enabled = !submitting,
                onClick = {
                    submitting = true
                    error = null
                    scope.launch {
                        attempt { onSubmit(reason, note.trim()) }
                            .onSuccess {
                                onToast("Report submitted to $destinationServer")
                                onDismiss()
                            }
                            .onFailure {
                                error = it.message ?: "Could not submit report."
                                submitting = false
                            }
                    }
                },
            ) { Text("Submit report") }
        },
        dismissButton = { TextButton(enabled = !submitting, onClick = onDismiss) { Text("Cancel") } },
    )
}
