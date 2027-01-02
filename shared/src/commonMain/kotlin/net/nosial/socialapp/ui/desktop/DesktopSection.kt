package net.nosial.socialapp.ui.desktop

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.nosial.socialapp.ui.icons.outlined.AdminPanelSettings
import net.nosial.socialapp.ui.icons.outlined.Backup
import net.nosial.socialapp.ui.icons.outlined.BugReport
import net.nosial.socialapp.ui.icons.outlined.Contacts
import net.nosial.socialapp.ui.icons.outlined.Devices
import net.nosial.socialapp.ui.icons.outlined.Folder
import net.nosial.socialapp.ui.icons.outlined.Forum
import net.nosial.socialapp.ui.icons.outlined.GridView
import net.nosial.socialapp.ui.icons.outlined.Inbox
import net.nosial.socialapp.ui.icons.outlined.Public
import net.nosial.socialapp.ui.icons.outlined.Security
import net.nosial.socialapp.ui.icons.outlined.SmartToy
import net.nosial.socialapp.ui.icons.outlined.Storage
import net.nosial.socialapp.ui.icons.outlined.Tune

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
