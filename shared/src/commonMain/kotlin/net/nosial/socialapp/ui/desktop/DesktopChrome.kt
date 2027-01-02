package net.nosial.socialapp.ui.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.model.AccountProfile
import net.nosial.socialapp.model.SyncStatus
import net.nosial.socialapp.platform.SavedAccountSlot
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.LocalSocialPalette
import net.nosial.socialapp.ui.common.Avatar

@Composable
internal fun DesktopAccountRail(
    profile: AccountProfile?,
    savedSlots: List<SavedAccountSlot>,
    activeSlotId: String?,
    onSwitchAccount: ((String) -> Unit)?,
    onAddAccount: (() -> Unit)?,
    onOpenSettings: () -> Unit,
) {
    val palette = LocalSocialPalette.current
    val accent = LocalAppUiSettings.current.accent
    val currentAddr = profile?.address?.takeIf { it.isNotBlank() } ?: "ME"

    Column(
        modifier = Modifier
            .width(56.dp)
            .fillMaxHeight()
            .background(palette.barBg)
            .padding(vertical = 8.dp)
            .testTag("desktop_account_rail"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (savedSlots.isNotEmpty()) {
                for (slot in savedSlots) {
                    val active = slot.slotId == activeSlotId
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .then(
                                if (active) {
                                    Modifier.border(2.dp, accent, CircleShape)
                                } else {
                                    Modifier
                                },
                            )
                            .clickable(enabled = !active && onSwitchAccount != null) {
                                onSwitchAccount?.invoke(slot.slotId)
                            }
                            .testTag("rail_account_${slot.slotId}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Avatar(
                            name = slot.address,
                            size = 34.dp,
                            isSelf = active,
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .border(2.dp, accent, CircleShape)
                        .testTag("rail_account_active"),
                    contentAlignment = Alignment.Center,
                ) {
                    Avatar(name = currentAddr, size = 34.dp, isSelf = true)
                }
            }

            if (onAddAccount != null) {
                IconButton(
                    onClick = onAddAccount,
                    modifier = Modifier.size(36.dp).testTag("desktop_rail_add_account"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add account", tint = palette.textMuted)
                }
            }
        }

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.size(38.dp).testTag("desktop_settings_button"),
        ) {
            Icon(Icons.Outlined.Tune, contentDescription = "Settings", tint = palette.textSecondary)
        }
    }
}

@Composable
internal fun DesktopTopBar(
    section: DesktopSection,
    sections: List<DesktopSection>,
    unreadNotifications: Int,
    profile: AccountProfile?,
    savedSlots: List<SavedAccountSlot>,
    activeSlotId: String?,
    widthTier: DesktopWidthTier,
    onSelectSection: (DesktopSection) -> Unit,
    onOpenCommandPalette: () -> Unit,
    onOpenSettings: (DesktopSettingsPage) -> Unit,
    onSwitchAccount: ((String) -> Unit)?,
    onAddAccount: (() -> Unit)?,
    onLock: (() -> Unit)?,
    onSignOut: () -> Unit,
) {
    val palette = LocalSocialPalette.current
    val accent = LocalAppUiSettings.current.accent
    var menuOpen by remember { mutableStateOf(false) }
    val displayName = profile?.address?.substringBefore('@')?.takeIf { it.isNotBlank() } ?: "Account"
    val address = profile?.address.orEmpty()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .background(palette.barBg)
            .padding(horizontal = 10.dp)
            .testTag("desktop_top_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (item in sections) {
                val active = item == section
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) accent else Color.Transparent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectSection(item) }
                        .testTag("desktop_nav_${item.label.lowercase()}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            item.icon,
                            contentDescription = null,
                            tint = if (active) Color.White else palette.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        if (widthTier >= DesktopWidthTier.Narrow || active) {
                            Text(
                                item.label,
                                color = if (active) Color.White else palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                        if (item == DesktopSection.Inbox && unreadNotifications > 0) {
                            Surface(
                                shape = CircleShape,
                                color = if (active) Color.White.copy(alpha = 0.25f) else accent,
                                modifier = Modifier.testTag("desktop_inbox_badge"),
                            ) {
                                Text(
                                    if (unreadNotifications > 99) "99+" else "$unreadNotifications",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.width(4.dp))

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = palette.pillBg,
            border = BorderStroke(1.dp, palette.divider),
            modifier = Modifier
                .weight(1f)
                .widthIn(min = 120.dp, max = 420.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenCommandPalette)
                .testTag("desktop_command_trigger"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.Search, null, tint = palette.textMuted, modifier = Modifier.size(15.dp))
                Text(
                    if (widthTier >= DesktopWidthTier.Medium) {
                        "Search everything (Ctrl+F) · commands Ctrl+K"
                    } else {
                        "Commands (Ctrl+K)"
                    },
                    color = palette.textMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.width(4.dp))

        Box {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Transparent,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { menuOpen = true }
                    .testTag("desktop_account_menu"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Avatar(name = address.ifBlank { displayName }, size = 24.dp, isSelf = true)
                    if (widthTier >= DesktopWidthTier.Narrow) {
                        Text(
                            displayName,
                            color = palette.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        Icons.Outlined.KeyboardArrowDown,
                        contentDescription = "Account menu",
                        tint = palette.textMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Settings") },
                    leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                    onClick = {
                        menuOpen = false
                        onOpenSettings(DesktopSettingsPage.General)
                    },
                )
                DropdownMenuItem(
                    text = { Text("Connection & data") },
                    leadingIcon = { Icon(Icons.Outlined.Wifi, null) },
                    onClick = {
                        menuOpen = false
                        onOpenSettings(DesktopSettingsPage.Connection)
                    },
                )
                if (!widthTier.showAccountRail && savedSlots.size > 1 && onSwitchAccount != null) {
                    HorizontalDivider(color = palette.divider)
                    for (slot in savedSlots) {
                        DropdownMenuItem(
                            text = { Text(if (slot.slotId == activeSlotId) "${slot.address} (active)" else slot.address) },
                            enabled = slot.slotId != activeSlotId,
                            onClick = {
                                menuOpen = false
                                onSwitchAccount(slot.slotId)
                            },
                        )
                    }
                }
                if (onAddAccount != null) {
                    DropdownMenuItem(
                        text = { Text("Add account") },
                        leadingIcon = { Icon(Icons.Outlined.PersonAdd, null) },
                        onClick = {
                            menuOpen = false
                            onAddAccount()
                        },
                    )
                }
                if (onLock != null) {
                    DropdownMenuItem(
                        text = { Text("Lock (Ctrl+L)") },
                        leadingIcon = { Icon(Icons.Outlined.Lock, null) },
                        onClick = {
                            menuOpen = false
                            onLock()
                        },
                    )
                }
                HorizontalDivider(color = palette.divider)
                DropdownMenuItem(
                    text = { Text("Sign out", color = palette.danger) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Logout, null, tint = palette.danger) },
                    onClick = {
                        menuOpen = false
                        onSignOut()
                    },
                )
            }
        }
    }
}

@Composable
internal fun DesktopStatusBar(
    profile: AccountProfile?,
    syncStatus: SyncStatus?,
    unreadNotifications: Int,
    uiScalePercent: Int,
    onOpenConnection: () -> Unit,
    onOpenNotifications: () -> Unit,
) {
    val palette = LocalSocialPalette.current
    val domain = profile?.address?.substringAfter('@', "")?.takeIf { it.isNotBlank() } ?: "server"
    val connected = syncStatus?.connected ?: true
    val pendingOutbox = syncStatus?.pendingOutbox ?: 0

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .background(palette.barBg)
            .padding(horizontal = 12.dp)
            .testTag("desktop_status_bar"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onOpenConnection)
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .testTag("desktop_status_connection"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (connected) palette.verified else palette.danger),
            )
            Text(
                buildString {
                    append(if (connected) "Connected to $domain" else "Offline · local history")
                    if (pendingOutbox > 0) append(" · $pendingOutbox queued")
                },
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.weight(1f))

        if (uiScalePercent != 100) {
            Text(
                "$uiScalePercent%",
                color = palette.textMuted,
                fontSize = 11.sp,
                modifier = Modifier.padding(end = 10.dp),
            )
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onOpenNotifications)
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .testTag("desktop_notifications_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                Icons.Outlined.Notifications,
                contentDescription = "Notifications",
                tint = if (unreadNotifications > 0) palette.textPrimary else palette.textMuted,
                modifier = Modifier.size(14.dp),
            )
            Text(
                "$unreadNotifications",
                color = if (unreadNotifications > 0) palette.textPrimary else palette.textMuted,
                fontSize = 11.5.sp,
            )
        }
    }
}
