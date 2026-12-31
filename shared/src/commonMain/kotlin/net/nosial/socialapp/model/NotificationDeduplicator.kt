package net.nosial.socialapp.model

import net.nosial.socialapp.platform.SystemNotificationRequest

/**
 * Deduplicates alerts and notification stacks across reconnects and duplicate push wakes,
 * suppresses alerts for the currently visible chat or muted threads, and redacts previews
 * when requested or when the account is locked.
 */
class NotificationDeduplicator(
    private val maxSeen: Int = 512,
) {
    private val seenIds = LinkedHashSet<String>()

    /**
     * Filters [items] to only those that should raise a new OS notification.
     * Returns `(toShow, toDismissSilently)` where `toDismissSilently` are alerts targeting
     * the currently visible chat.
     */
    fun planDeliveries(
        items: List<NotificationItem>,
        mutedKeys: Set<String> = emptySet(),
        visibleChatId: String? = null,
        accountSlotId: String,
        accountAddress: String,
        notificationsEnabled: Boolean,
        redactPreviews: Boolean,
        accountLocked: Boolean = false,
    ): Pair<List<SystemNotificationRequest>, List<String>> {
        val toShow = ArrayList<SystemNotificationRequest>()
        val toDismiss = ArrayList<String>()

        for (item in items) {
            val dedupeKey = item.id.ifBlank { item.messageId }
            if (dedupeKey.isBlank()) continue
            if (item.read) {
                remember(dedupeKey)
                continue
            }
            if (!visibleChatId.isNullOrBlank() && item.targetChat.isNotBlank() && item.targetChat == visibleChatId) {
                remember(dedupeKey)
                if (item.isAlert) toDismiss += dedupeKey
                continue
            }
            val threadKey = "${item.sender}/${item.threadId.ifBlank { "null" }}"
            if (threadKey in mutedKeys || item.targetChat in mutedKeys) {
                remember(dedupeKey)
                continue
            }
            if (!remember(dedupeKey)) {
                continue
            }
            if (!notificationsEnabled) continue

            val shouldRedact = redactPreviews || accountLocked
            val channel = when {
                item.isAlert || item.targetChat.isNotBlank() -> "messages"
                item.category.startsWith("mail.") -> "mail"
                else -> "alerts"
            }
            val title = if (shouldRedact) {
                if (accountAddress.isNotBlank()) "SocialApp · $accountAddress" else "SocialApp"
            } else {
                item.title.ifBlank { item.sender.ifBlank { "Notification" } }
            }
            val body = if (shouldRedact) {
                when {
                    item.isAlert || item.targetChat.isNotBlank() -> "New message"
                    else -> "New notification"
                }
            } else {
                item.text.ifBlank { item.category.ifBlank { "New activity" } }
            }
            val targetTab = if (item.targetChat.isNotBlank()) 0 else 1

            toShow += SystemNotificationRequest(
                id = dedupeKey,
                channel = channel,
                accountSlotId = accountSlotId,
                accountAddress = accountAddress,
                title = title,
                body = body,
                redacted = shouldRedact,
                targetTab = targetTab,
                targetChatId = item.targetChat,
                targetNotificationId = dedupeKey,
            )
        }
        return toShow to toDismiss
    }

    fun markSeen(id: String) {
        if (id.isNotBlank()) remember(id)
    }

    fun clear() {
        seenIds.clear()
    }

    private fun remember(id: String): Boolean {
        if (!seenIds.add(id)) return false
        while (seenIds.size > maxSeen) {
            val first = seenIds.firstOrNull() ?: break
            seenIds.remove(first)
        }
        return true
    }
}
