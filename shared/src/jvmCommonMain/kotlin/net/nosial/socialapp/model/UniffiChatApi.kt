package net.nosial.socialapp.model

import uniffi.socialapp_core.Account

internal class UniffiChatApi(private val raw: Account) : ChatApi {
    override suspend fun refresh(): List<Conversation> = mapErrors {
        raw.refreshChats().map { it.toModel() }
    }

    override suspend fun start(address: String): Conversation = mapErrors {
        raw.startChat(address).toModel()
    }

    override suspend fun messages(id: String): List<ChatMessage> = mapErrors {
        raw.messages(id).map { it.toModel() }
    }

    override suspend fun downloadFile(chatId: String, fileId: String): ByteArray = mapErrors {
        raw.downloadChatFile(chatId, fileId)
    }

    override suspend fun sendText(id: String, text: String, replyTo: String) = mapErrors {
        raw.sendText(id, text, replyTo)
    }

    override suspend fun sendVoice(id: String, wave: ByteArray, replyTo: String) = mapErrors {
        raw.sendVoiceMessage(id, wave, replyTo)
    }

    override suspend fun sendFile(
        id: String,
        name: String,
        contentType: String,
        data: ByteArray,
        caption: String,
        replyTo: String,
    ) = mapErrors {
        raw.sendChatFile(id, name, contentType, data, caption, replyTo)
    }

    override suspend fun editMessage(id: String, messageId: String, text: String) = mapErrors {
        raw.editMessage(id, messageId, text)
    }

    override suspend fun deleteMessage(id: String, messageId: String) = mapErrors {
        raw.deleteMessage(id, messageId)
    }

    override suspend fun reactMessage(id: String, messageId: String, emoji: String) = mapErrors {
        raw.reactMessage(id, messageId, emoji)
    }

    override suspend fun export(id: String, password: String): ChatExport = mapErrors {
        raw.exportChat(id, password).let {
            ChatExport(
                data = it.data,
                messages = it.messages.toInt(),
                from = it.from,
                to = it.to,
                olderMissing = it.olderMissing,
                missingFiles = it.missingFiles.toInt(),
                unproven = it.unproven.toInt(),
            )
        }
    }

    override suspend fun groupDirectory(domain: String, query: String, page: Long): List<SpaceSummary> = mapErrors {
        raw.groupDirectory(domain, query, page).map { it.toModel() }
    }

    override suspend fun joinGroup(address: String): Conversation = mapErrors {
        raw.joinGroup(address).toModel()
    }

    override suspend fun leaveGroup(address: String) = mapErrors { raw.leaveGroup(address) }

    override suspend fun createGroup(name: String, title: String, description: String): Conversation = mapErrors {
        raw.createGroup(name, title, description).toModel()
    }

    override suspend fun groupDetails(address: String): SpaceDetails = mapErrors {
        raw.groupDetails(address).toModel()
    }

    override suspend fun pinned(): List<String> = mapErrors { raw.pinnedChats() }

    override suspend fun pin(id: String, pinned: Boolean) = mapErrors { raw.pinConversation(id, pinned) }

    override suspend fun draft(id: String): ConversationDraft? = mapErrors {
        raw.chatDraft(id)?.let { ConversationDraft(it.text, it.reply) }
    }

    override suspend fun saveDraft(id: String, text: String, reply: String) = mapErrors {
        raw.saveChatDraft(id, text, reply)
    }

    override suspend fun closeDirect(id: String) = mapErrors { raw.closeDirectChat(id) }

    override suspend fun sendReadReceipt(id: String, message: String) = mapErrors { raw.sendReadReceipt(id, message) }

    override suspend fun sendTyping(id: String) = mapErrors { raw.sendTyping(id) }

    override suspend fun typists(id: String): List<String> = mapErrors { raw.chatTypists(id) }

    override suspend fun forwardMessage(fromChat: String, messageId: String, toChat: String) = mapErrors {
        raw.forwardChatMessage(fromChat, messageId, toChat)
    }

    override suspend fun directChatsWithPeer(peer: String): List<Conversation> = mapErrors {
        raw.directChatsWithPeer(peer).map { it.toModel() }
    }

    override suspend fun directHistoryPage(id: String, beforeIndex: Long, limit: Int): HistoryPage = mapErrors {
        raw.directHistoryPage(id, beforeIndex, limit.toUInt()).let { page ->
            HistoryPage(page.messages.map { it.toModel() }, page.before)
        }
    }

    override suspend fun sharedFiles(id: String): List<ChatAttachment> = mapErrors {
        raw.sharedChatFiles(id).map { it.toModel() }
    }

    override suspend fun groupHistory(id: String, before: Long): HistoryPage = mapErrors {
        raw.groupHistory(id, before).let { page -> HistoryPage(page.messages.map { it.toModel() }, page.before) }
    }
}
