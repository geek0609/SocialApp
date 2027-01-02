package net.nosial.socialapp.ui.desktop

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Top-level workspace sections matching SocialDesktop's top bar. */
enum class DesktopSection(
    val label: String,
    val icon: ImageVector,
    val shortcutIndex: Int,
) {
    Inbox("Inbox", Icons.Outlined.Inbox, 1),
    Chats("Chats", Icons.Outlined.Forum, 2),
    Boards("Boards", Icons.Outlined.GridView, 3),
    Contacts("Contacts", Icons.Outlined.Contacts, 4),
    Files("Files", Icons.Outlined.Folder, 5),
    Bots("Bots", Icons.Outlined.SmartToy, 6),
    Admin("Admin", Icons.Outlined.AdminPanelSettings, 7),
    ;

    companion object {
        fun visibleFor(adminAvailable: Boolean): List<DesktopSection> =
            if (adminAvailable) entries.toList() else entries.filterNot { it == Admin }
    }
}

/** Responsive width classes mirroring SocialDesktop's layout tiers. */
enum class DesktopWidthTier {
    Compact,
    Narrow,
    Medium,
    Wide,
    ;

    val showAccountRail: Boolean
        get() = this >= Narrow

    val showSideBySideListAndDetail: Boolean
        get() = this >= Medium

    val showThirdInfoColumn: Boolean
        get() = this == Wide

    companion object {
        fun of(width: Dp): DesktopWidthTier = when {
            width < 760.dp -> Compact
            width < 900.dp -> Narrow
            width < 1200.dp -> Medium
            else -> Wide
        }
    }
}

enum class DesktopSettingsPage(
    val group: String,
    val label: String,
    val icon: ImageVector,
) {
    Profile("Account", "Profile", Icons.Outlined.Person),
    Security("Account", "Privacy and security", Icons.Outlined.Lock),
    Devices("Account", "Devices", Icons.Outlined.Devices),
    Recovery("Account", "Recovery & move", Icons.Outlined.Security),
    Backups("Account", "Backups & archives", Icons.Outlined.Backup),
    General("This device", "General", Icons.Outlined.Tune),
    Notifications("This device", "Notifications and calls", Icons.Outlined.Notifications),
    Storage("This device", "Storage", Icons.Outlined.Storage),
    Connection("This device", "Connection", Icons.Outlined.Public),
    Diagnostics("This device", "Diagnostics & logs", Icons.Outlined.BugReport),
}

internal data class DesktopCommand(
    val id: String,
    val title: String,
    val subtitle: String,
    val shortcut: String = "",
    val run: () -> Unit,
)
