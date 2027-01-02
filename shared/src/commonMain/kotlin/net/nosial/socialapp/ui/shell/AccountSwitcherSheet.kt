package net.nosial.socialapp.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.model.AccountProfile
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.Avatar

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AccountSwitcherSheet(
    profile: AccountProfile?,
    store: AccountStore?,
    activeSlotId: String?,
    onAccentChange: ((String, Color) -> Unit)?,
    onSwitchAccount: ((String) -> Unit)?,
    onAddAccount: (() -> Unit)?,
    onLock: ((String?) -> Unit)?,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    val uiSettings = LocalAppUiSettings.current
    val addr = profile?.address?.takeIf { it.isNotBlank() } ?: "Signed in"
    val dom = profile?.domain.orEmpty()
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SocialColors.CardBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Avatar(addr, isSelf = true) },
                content = { Text(addr, fontWeight = FontWeight.SemiBold) },
                supportingContent = { Text(dom.ifBlank { "Connected" }, color = SocialColors.TextMuted) },
                trailingContent = { Icon(Icons.Outlined.Check, null, tint = SocialColors.Verified) },
            )
            HorizontalDivider(color = SocialColors.Divider)
            Text(
                text = "Account accent",
                color = SocialColors.TextMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                for ((label, color) in SocialColors.AccentPalette) {
                    FilterChip(
                        selected = uiSettings.accent == color,
                        onClick = {
                            if (onAccentChange != null) onAccentChange(label, color) else uiSettings.accent = color
                            onDismiss()
                        },
                        label = { Text(label) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(color),
                            )
                        },
                    )
                }
            }
            if (store != null && onSwitchAccount != null) {
                val others = store.listAccounts().filter { it.slotId != activeSlotId }
                if (others.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = SocialColors.Divider)
                    Text(
                        text = "Switch account",
                        color = SocialColors.TextMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    for (other in others) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Avatar(other.address, size = 32.dp) },
                            content = { Text(other.address) },
                            supportingContent = {
                                Text(
                                    if (other.needsPassphrase) "Passphrase required" else "Ready to switch",
                                    color = SocialColors.TextMuted,
                                    fontSize = 12.sp,
                                )
                            },
                            modifier = Modifier.clickable {
                                onDismiss()
                                onSwitchAccount(other.slotId)
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = SocialColors.Divider)
            if (onAddAccount != null) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.PersonAdd, null) },
                    content = { Text("Add account") },
                    modifier = Modifier.clickable {
                        onDismiss()
                        onAddAccount()
                    },
                )
            }
            if (onLock != null) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Lock, null) },
                    content = { Text("Lock account") },
                    modifier = Modifier.clickable {
                        onDismiss()
                        onLock(null)
                    },
                )
            }
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Settings, null) },
                content = { Text("Settings & data usage") },
                modifier = Modifier.clickable {
                    onDismiss()
                    onOpenSettings()
                },
            )
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.AutoMirrored.Outlined.Logout, null, tint = SocialColors.Danger) },
                content = { Text("Sign out", color = SocialColors.Danger) },
                modifier = Modifier.clickable {
                    onDismiss()
                    onSignOut()
                },
            )
        }
    }
}
