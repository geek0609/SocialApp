package net.nosial.socialapp.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.platform.MIN_PASSPHRASE
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.NewPassphraseFields
import net.nosial.socialapp.ui.common.matches

@Composable
internal fun AccessRegisterContent(
    state: AccessState,
    onCopyText: (String, String) -> Unit,
) {
    val reg = state.pendingReg
    if (reg == null) {
        Text("Create a Socialbox account", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        OutlinedTextField(
            value = state.regAddress,
            enabled = !state.busy,
            onValueChange = {
                state.regAddress = it
                state.probeInfo = null
            },
            label = { Text("Address") },
            placeholder = { Text("name@server") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            enabled = !state.busy && state.regAddress.trim().isNotEmpty(),
            onClick = state::doProbeServer,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Check server") }
        state.probeInfo?.let { info ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SocialColors.SurfaceBg,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "${info.domain} · Protocol ${info.protocol}",
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                    )
                    val regState = when {
                        info.accountExists -> "Address is already taken"
                        info.registrationOpen -> "Registration is open"
                        info.registrationInvitation -> "Invitation code required"
                        else -> "Registration is closed"
                    }
                    Text(regState, color = SocialColors.TextSecondary, fontSize = 12.sp)
                    if (info.capabilities.isNotEmpty()) {
                        Text(
                            "Capabilities: ${info.capabilities.joinToString(", ")}",
                            color = SocialColors.TextMuted,
                            fontSize = 12.sp,
                        )
                    }
                    if (info.firstContact) {
                        Text(
                            "First contact with this server (host keys will be pinned).",
                            color = SocialColors.TextMuted,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
        RememberDeviceRow(
            checked = state.rememberSession,
            enabled = !state.busy,
            onCheckedChange = { state.rememberSession = it },
        )
        if (state.rememberSession && state.regNeedsPassphrase == true) {
            Text(
                "This device has no system keychain, so a passphrase protects your account on it. The app asks for it each time it opens.",
                color = SocialColors.TextMuted,
                fontSize = 13.sp,
            )
            NewPassphraseFields(
                state = state.regPass,
                confirmation = state.regPassAgain,
                label = "Device passphrase ($MIN_PASSPHRASE+ characters)",
                enabled = !state.busy,
                onDone = state::doPrepareRegistration,
            )
        }
        Button(
            enabled = state.regReady(),
            onClick = state::doPrepareRegistration,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (state.busy) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text("Continue")
        }
    } else {
        Text("Save your recovery code & key", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Text(
            "Keep this recovery code and .sbkey file safe. You need them to recover or move your account.",
            color = SocialColors.TextMuted,
            fontSize = 13.sp,
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SocialColors.SurfaceBg,
            modifier = Modifier.fillMaxWidth(),
        ) {
            SelectionContainer {
                Text(
                    text = reg.recovery,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        NewPassphraseFields(
            state = state.keyPass,
            confirmation = state.keyPassAgain,
            label = "Key file passphrase (optional)",
            enabled = !state.busy,
        )
        Text(
            "Without a passphrase, anyone who has the file can use your account.",
            color = SocialColors.TextMuted,
            fontSize = 13.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { onCopyText(reg.recovery, "Recovery code copied") },
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy")
            }
            OutlinedButton(
                enabled = !state.busy && state.keyPassAgain.matches(state.keyPass),
                onClick = { state.saveRegistrationKeyFile(reg) },
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Outlined.Download, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (state.savedKeyCopy) "Saved" else "Save .sbkey")
            }
        }
        if (!state.savedKeyCopy) {
            Text(
                "Save the key file, or confirm that you kept the recovery code. Without either, the account is lost once you sign out.",
                color = SocialColors.TextMuted,
                fontSize = 13.sp,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = state.savedRecovery,
                        enabled = !state.busy,
                        role = Role.Checkbox,
                        onValueChange = { state.savedRecovery = it },
                    )
                    .padding(vertical = 8.dp)
                    .testTag("recovery_saved"),
            ) {
                Checkbox(checked = state.savedRecovery, onCheckedChange = null, enabled = !state.busy)
                Spacer(Modifier.width(10.dp))
                Text("I’ve kept the recovery code", fontSize = 14.sp)
            }
        }
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            TextButton(
                enabled = !state.busy,
                onClick = { state.pendingReg = null },
            ) { Text("Back") }
            Button(
                enabled = !state.busy && (state.savedKeyCopy || state.savedRecovery) && state.keyPassAgain.matches(state.keyPass),
                onClick = state::doCompleteRegistration,
            ) {
                if (state.busy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Complete registration")
            }
        }
    }
}

@Composable
internal fun AccessLinkContent(
    state: AccessState,
    onCopyText: (String, String) -> Unit,
) {
    val active = state.pendingLink
    if (active == null) {
        Text("Link from an existing device", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Text(
            "Enter your server domain to generate a link code and safety code, then approve it from an already signed-in device.",
            color = SocialColors.TextMuted,
            fontSize = 13.sp,
        )
        OutlinedTextField(
            value = state.linkDomain,
            enabled = !state.busy,
            onValueChange = {
                state.linkDomain = it
                state.error = null
            },
            label = { Text("Server domain") },
            placeholder = { Text("nosial.net") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("link_domain_field"),
        )
        RememberDeviceRow(
            checked = state.rememberSession,
            enabled = !state.busy,
            onCheckedChange = { state.rememberSession = it },
        )
        Button(
            enabled = !state.busy && state.linkDomain.trim().isNotEmpty(),
            onClick = state::doStartDeviceLink,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (state.busy) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text("Generate link code")
        }
    } else {
        Text("Approve on your existing device", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Text(
            "Paste the link code into More › Settings › Device linking on your existing device and verify both devices show the same safety code.",
            color = SocialColors.TextMuted,
            fontSize = 13.sp,
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SocialColors.SurfaceBg,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Safety code", color = SocialColors.TextMuted, fontSize = 12.sp)
                SelectionContainer {
                    Text(
                        active.safetyCode,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        modifier = Modifier.testTag("new_device_safety_code"),
                    )
                }
                HorizontalDivider(color = SocialColors.Divider)
                Text("Link code", color = SocialColors.TextMuted, fontSize = 12.sp)
                SelectionContainer {
                    Text(
                        active.code,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        modifier = Modifier.testTag("new_device_link_code"),
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(state.linkStatusText.ifBlank { "Waiting for approval…" }, color = SocialColors.TextMuted, fontSize = 12.5.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { onCopyText(active.code, "Copied link code") },
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy code")
            }
            OutlinedButton(
                onClick = state::cancelPendingLink,
                modifier = Modifier.weight(1f),
            ) {
                Text("Cancel", color = SocialColors.Danger)
            }
        }
    }
}
