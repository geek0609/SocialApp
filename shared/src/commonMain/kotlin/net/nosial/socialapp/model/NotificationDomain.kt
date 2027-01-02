package net.nosial.socialapp.model

data class NotificationActionItem(
    val id: String,
    val label: String,
    val style: String,
    val kind: String,
    val command: String = "",
)

data class NotificationItem(
    val id: String,
    val messageId: String,
    val threadId: String,
    val sender: String,
    val category: String,
    val title: String,
    val text: String,
    val link: String = "",
    val targetChat: String = "",
    val participants: List<String> = emptyList(),
    val count: Long = 1L,
    val time: Long = 0L,
    val read: Boolean = false,
    val verified: Boolean = true,
    val isAlert: Boolean = false,
    val unsubscribable: Boolean = true,
    val answeredAction: String = "",
    val actions: List<NotificationActionItem> = emptyList(),
)

data class NotificationStackItem(
    val key: String,
    val sender: String,
    val threadId: String,
    val muted: Boolean,
    val unreadCount: Int,
    val latestTime: Long,
    val entries: List<NotificationItem>,
)

interface NotificationApi {
    suspend fun sync(): List<NotificationStackItem> = emptyList()

    suspend fun stacks(): List<NotificationStackItem> = emptyList()

    suspend fun unreadCount(): Int = 0

    suspend fun setRead(ids: List<String>, read: Boolean) {}

    suspend fun delete(ids: List<String>) {}

    suspend fun setMuted(id: String, muted: Boolean) {}

    suspend fun alerts(sync: Boolean = false): List<NotificationItem> = emptyList()

    suspend fun dismissAlerts(ids: List<String>) {}

    suspend fun markChatRead(chatId: String) {}

    suspend fun setChatMuted(chatId: String, muted: Boolean) {}

    suspend fun isChatMuted(chatId: String): Boolean = false

    suspend fun act(id: String, actionId: String) {}

    suspend fun setPushEndpoint(endpoint: String?): Boolean = true
}

internal object DefaultNotificationApi : NotificationApi
