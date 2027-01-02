package net.nosial.socialapp.ui.auth

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.PassphraseField

@Composable
internal fun AccessUnlockContent(state: AccessState) {
    Text(
        if (state.savedSlots.size > 1) "Saved accounts" else "Saved session",
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
    )
    if (state.store != null && state.savedSlots.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (slot in state.savedSlots) {
                val isSelected = slot.slotId == state.selectedSlotId
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) SocialColors.SurfaceBg else Color.Transparent,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Avatar(slot.address, size = 32.dp, isSelf = isSelected) },
                        headlineContent = { Text(slot.address, fontWeight = FontWeight.Medium) },
                        supportingContent = {
                            Text(
                                when {
                                    slot.legacy -> "Will migrate to isolated storage on unlock"
                                    slot.needsPassphrase -> "Passphrase required"
                                    else -> "Protected by device keychain"
                                },
                                color = SocialColors.TextMuted,
                                fontSize = 12.sp,
                            )
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isSelected) {
                                    Icon(Icons.Outlined.Check, null, tint = SocialColors.Verified)
                                }
                                IconButton(
                                    enabled = !state.busy,
                                    onClick = { state.forgetSlot(slot) },
                                ) {
                                    Icon(Icons.Outlined.DeleteOutline, "Forget ${slot.address}", tint = SocialColors.Danger)
                                }
                            }
                        },
                        modifier = Modifier.clickable(enabled = !state.busy) { state.selectSlot(slot.slotId) },
                    )
                }
            }
        }
        HorizontalDivider(color = SocialColors.Divider)
    }
    Text(
        when {
            state.unlockNeedsPassphrase -> "Enter your device passphrase to open your account."
            state.busy -> "Opening your account…"
            else -> "Your account is saved on this device."
        },
        color = SocialColors.TextMuted,
        fontSize = 13.sp,
    )
    if (state.unlockNeedsPassphrase) {
        PassphraseField(
            state = state.unlockPass,
            label = "Device passphrase",
            enabled = !state.busy,
            onDone = state::doUnlock,
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            enabled = !state.busy,
            onClick = state::forgetCurrentSession,
        ) {
            Text("Forget session", color = SocialColors.Danger)
        }
        Button(
            enabled = !state.busy && (!state.unlockNeedsPassphrase || state.unlockPass.text.isNotEmpty()),
            onClick = state::doUnlock,
            modifier = Modifier.testTag("unlock_submit_button"),
        ) {
            if (state.busy) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            } else {
                Icon(Icons.Outlined.LockOpen, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(if (state.unlockNeedsPassphrase) "Unlock" else "Open")
        }
    }
    if (!state.error.isNullOrBlank()) {
        OutlinedButton(
            enabled = !state.busy && (!state.unlockNeedsPassphrase || state.unlockPass.text.isNotEmpty()),
            onClick = state::doOpenOffline,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Open offline history")
        }
    }
}

@Composable
internal fun AccessSignInContent(state: AccessState) {
    Text("Sign in with identity file", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    OutlinedButton(
        enabled = !state.busy,
        onClick = state::pickIdentityFile,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(Icons.Outlined.FolderOpen, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(state.keyName ?: "Choose .sbkey file")
    }
    PassphraseField(
        state = state.signInPass,
        label = "File passphrase (if it has one)",
        enabled = !state.busy,
        onDone = state::doSignIn,
    )
    RememberDeviceRow(
        checked = state.rememberSession,
        enabled = !state.busy,
        onCheckedChange = { state.rememberSession = it },
    )
    Button(
        enabled = !state.busy && state.keyBytes != null,
        onClick = state::doSignIn,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (state.busy) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text("Sign in")
    }
    TextButton(
        enabled = !state.busy,
        onClick = {
            state.restoreError = null
            state.restoringBackup = true
        },
    ) { Text("Restore backup") }
}

@Composable
internal fun RememberDeviceRow(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 4.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Spacer(Modifier.width(10.dp))
        Text("Remember this account on this device", fontSize = 14.sp)
    }
}
