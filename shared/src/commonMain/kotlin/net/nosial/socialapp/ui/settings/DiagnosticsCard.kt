package net.nosial.socialapp.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.platform.DiagnosticLog
import net.nosial.socialapp.ui.common.attempt

@Composable
fun DiagnosticsCard(
    onSaveFile: suspend (suggestedName: String, bytes: ByteArray) -> String?,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var eventCount by remember { mutableIntStateOf(DiagnosticLog.count()) }
    var saving by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth().testTag("diagnostics_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.BugReport, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Diagnostics & logs", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
            Text(
                "Bounded, redacted client diagnostics covering sign-in, sync, file transfers, and background notifications. " +
                    "Passphrases, keys, tokens, URLs, and addresses are stripped before recording. ($eventCount recent event(s))",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = !saving,
                    onClick = {
                        saving = true
                        scope.launch {
                            attempt {
                                val bundle = withContext(Dispatchers.Default) { DiagnosticLog.exportBundle() }
                                onSaveFile("socialapp-diagnostics.log", bundle.encodeToByteArray())
                            }.onSuccess { saved ->
                                if (saved != null) onToast("Saved diagnostic log to $saved")
                            }.onFailure { err ->
                                onToast("Could not save diagnostic log: ${err.message}")
                            }
                            eventCount = DiagnosticLog.count()
                            saving = false
                        }
                    },
                ) {
                    Icon(Icons.Outlined.Save, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save diagnostic log")
                }
                TextButton(
                    enabled = !saving && eventCount > 0,
                    onClick = {
                        DiagnosticLog.clear()
                        eventCount = DiagnosticLog.count()
                        onToast("Cleared diagnostic log")
                    },
                ) {
                    Icon(Icons.Outlined.DeleteSweep, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear")
                }
            }
        }
    }
}
