package net.nosial.socialapp.model

import uniffi.socialapp_core.Account

internal class UniffiNotificationApi(private val raw: Account) : NotificationApi {
    override suspend fun sync(): List<NotificationStackItem> = mapErrors {
        raw.syncNotifications().map { it.toModel() }
    }

    override suspend fun stacks(): List<NotificationStackItem> = mapErrors {
        raw.listNotificationStacks().map { it.toModel() }
    }

    override suspend fun unreadCount(): Int = mapErrors {
        raw.unreadNotifications().toInt()
    }

    override suspend fun setRead(ids: List<String>, read: Boolean) = mapErrors {
        raw.setNotificationsRead(ids, read)
    }

    override suspend fun delete(ids: List<String>) = mapErrors {
        raw.deleteNotifications(ids)
    }

    override suspend fun setMuted(id: String, muted: Boolean) = mapErrors {
        raw.setNotificationMuted(id, muted)
    }

    override suspend fun alerts(sync: Boolean): List<NotificationItem> = mapErrors {
        raw.listAlerts(sync).map { it.toModel() }
    }

    override suspend fun dismissAlerts(ids: List<String>) = mapErrors {
        raw.dismissAlerts(ids)
    }

    override suspend fun markChatRead(chatId: String) = mapErrors {
        raw.markChatRead(chatId)
    }

    override suspend fun setChatMuted(chatId: String, muted: Boolean) = mapErrors {
        raw.setChatMuted(chatId, muted)
    }

    override suspend fun isChatMuted(chatId: String): Boolean = mapErrors {
        raw.isChatMuted(chatId)
    }

    override suspend fun act(id: String, actionId: String) = mapErrors {
        raw.actOnNotification(id, actionId)
    }

    override suspend fun setPushEndpoint(endpoint: String?): Boolean = mapErrors {
        raw.setPushEndpoint(endpoint)
    }
}
