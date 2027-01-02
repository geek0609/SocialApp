package net.nosial.socialapp.ui.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.NotificationPermissionState
import net.nosial.socialapp.platform.PlatformNotifications
import net.nosial.socialapp.theme.SocialColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationSettingsCard(
    account: SocialAccount,
    slotId: String?,
    prefs: AccountPrefs,
    onPrefsChange: ((AccountPrefs) -> Unit)?,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var permissionState by remember { mutableStateOf(PlatformNotifications.permissionState()) }
    var distributors by remember { mutableStateOf(PlatformNotifications.availablePushDistributors()) }
    var endpointDraft by remember(prefs.pushEndpoint) { mutableStateOf(prefs.pushEndpoint) }
    var busy by remember { mutableStateOf(false) }
    val traySupported = remember { PlatformNotifications.isTraySupported() }

    Card(
        colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Notifications & background delivery",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        permissionState = PlatformNotifications.permissionState()
                        distributors = PlatformNotifications.availablePushDistributors()
                    },
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh notification status")
                }
            }

            if (permissionState == NotificationPermissionState.Denied) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.ErrorOutline, null, tint = SocialColors.Danger) },
                    headlineContent = { Text("System notification permission denied") },
                    supportingContent = {
                        Text("In-app inbox and notifications still work. Grant permission for OS alerts.", color = SocialColors.TextMuted)
                    },
                    trailingContent = {
                        Button(
                            onClick = {
                                scope.launch {
                                    permissionState = PlatformNotifications.requestPermission()
                                    if (permissionState == NotificationPermissionState.Granted) {
                                        onToast("Notification permission granted")
                                    }
                                }
                            },
                        ) { Text("Allow") }
                    },
                )
                HorizontalDivider(color = SocialColors.Divider)
            }

            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Notifications, null) },
                headlineContent = { Text("Show system notifications") },
                supportingContent = {
                    Text("Raise OS banners for unmuted alerts and notifications", color = SocialColors.TextMuted)
                },
                trailingContent = { Switch(checked = prefs.notificationsEnabled, onCheckedChange = null) },
                modifier = Modifier.toggleable(
                    value = prefs.notificationsEnabled,
                    role = Role.Switch,
                    onValueChange = { enabled ->
                        val updated = prefs.copy(notificationsEnabled = enabled)
                        onPrefsChange?.invoke(updated)
                        PlatformNotifications.configureBackgroundSync(
                            enabled = enabled,
                            hasPushDistributor = updated.pushEndpoint.isNotBlank(),
                        )
                    },
                ),
            )

            HorizontalDivider(color = SocialColors.Divider)

            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Security, null) },
                headlineContent = { Text("Redact notification previews") },
                supportingContent = {
                    Text("Hide message text on OS banners; locked accounts are always redacted", color = SocialColors.TextMuted)
                },
                trailingContent = { Switch(checked = prefs.redactPreviews, onCheckedChange = null) },
                modifier = Modifier.toggleable(
                    value = prefs.redactPreviews,
                    role = Role.Switch,
                    onValueChange = { redact ->
                        onPrefsChange?.invoke(prefs.copy(redactPreviews = redact))
                    },
                ),
            )

            if (traySupported) {
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Sync, null) },
                    headlineContent = { Text("Stay running in system tray on close") },
                    supportingContent = {
                        Text(
                            if (prefs.stayRunningInTray) {
                                "Closing the window keeps SocialApp in the tray; use Quit in the tray menu to exit"
                            } else {
                                "Closing the window disconnects and quits immediately"
                            },
                            color = SocialColors.TextMuted,
                        )
                    },
                    trailingContent = { Switch(checked = prefs.stayRunningInTray, onCheckedChange = null) },
                    modifier = Modifier.toggleable(
                        value = prefs.stayRunningInTray,
                        role = Role.Switch,
                        onValueChange = { stay ->
                            onPrefsChange?.invoke(prefs.copy(stayRunningInTray = stay))
                        },
                    ),
                )
            }

            HorizontalDivider(color = SocialColors.Divider)
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("UnifiedPush wake endpoint", fontWeight = FontWeight.Medium)
                Text(
                    if (prefs.pushEndpoint.isNotBlank()) {
                        "Active endpoint wakes this session for stream catch-up."
                    } else if (distributors.isNotEmpty()) {
                        "Distributor available (${distributors.joinToString(", ")}). Register or paste an endpoint below."
                    } else {
                        "No UnifiedPush distributor detected. Delayed scheduled catch-up and refresh on resume are active."
                    },
                    color = SocialColors.TextMuted,
                    fontSize = 12.5.sp,
                )
                if (distributors.isNotEmpty() && !slotId.isNullOrBlank()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (dist in distributors) {
                            OutlinedButton(
                                enabled = !busy,
                                onClick = {
                                    val started = PlatformNotifications.registerPushDistributor(dist, slotId)
                                    onToast(
                                        if (started) {
                                            "Requested push endpoint from $dist"
                                        } else {
                                            "Could not contact distributor $dist"
                                        },
                                    )
                                },
                            ) { Text("Use $dist") }
                        }
                    }
                }
                OutlinedTextField(
                    value = endpointDraft,
                    onValueChange = { endpointDraft = it },
                    label = { Text("Push endpoint URL") },
                    placeholder = { Text("https://push.example/UP?token=...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("push_endpoint_field"),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !busy && endpointDraft.trim().isNotEmpty(),
                        onClick = {
                            val url = endpointDraft.trim()
                            scope.launch {
                                busy = true
                                runCatching { account.notifications.setPushEndpoint(url) }
                                    .onSuccess {
                                        onPrefsChange?.invoke(prefs.copy(pushEndpoint = url))
                                        PlatformNotifications.configureBackgroundSync(
                                            enabled = prefs.notificationsEnabled,
                                            hasPushDistributor = true,
                                        )
                                        onToast("Registered push endpoint")
                                    }
                                    .onFailure { e -> onToast("Push registration failed: ${e.message}") }
                                busy = false
                            }
                        },
                    ) {
                        Text(if (prefs.pushEndpoint.isBlank()) "Register endpoint" else "Update / rotate")
                    }
                    if (prefs.pushEndpoint.isNotBlank()) {
                        OutlinedButton(
                            enabled = !busy,
                            onClick = {
                                scope.launch {
                                    busy = true
                                    runCatching { account.notifications.setPushEndpoint(null) }
                                        .onSuccess {
                                            if (!slotId.isNullOrBlank()) {
                                                PlatformNotifications.unregisterPush(slotId)
                                            }
                                            endpointDraft = ""
                                            onPrefsChange?.invoke(prefs.copy(pushEndpoint = ""))
                                            PlatformNotifications.configureBackgroundSync(
                                                enabled = prefs.notificationsEnabled,
                                                hasPushDistributor = false,
                                            )
                                            onToast("Unregistered push endpoint")
                                        }
                                        .onFailure { e -> onToast("Could not unregister push: ${e.message}") }
                                    busy = false
                                }
                            },
                        ) { Text("Unregister") }
                    }
                }
            }
        }
    }
}
