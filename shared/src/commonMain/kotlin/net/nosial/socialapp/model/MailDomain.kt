package net.nosial.socialapp.model

data class MailSummary(
    val id: String,
    val subject: String,
    val from: String,
    val snippet: String,
    val time: Long,
    val unread: Boolean,
    val flagged: Boolean,
    val kind: String,
    val attachments: Long,
    val labels: List<String> = emptyList(),
    val threadId: String = "",
)

data class MailDetail(
    val id: String,
    val kind: String,
    val subject: String,
    val from: String,
    val body: String,
    val bodyNodes: List<MarkupNode> = emptyList(),
    val time: Long,
    val verified: Boolean,
    val attachments: List<FileItem> = emptyList(),
    val to: List<String> = emptyList(),
    val cc: List<String> = emptyList(),
    val bcc: List<String> = emptyList(),
    val threadId: String = "",
    val readReceiptRequested: Boolean = false,
    val labels: List<String> = emptyList(),
)

data class PortablePreview(
    val kind: String,
    val verified: Boolean,
    val status: String,
    val title: String,
    val summary: String,
    val body: String,
)

data class Letter(
    val id: String = "",
    val to: String = "",
    val cc: String = "",
    val bcc: String = "",
    val subject: String = "",
    val body: String = "",
    val requestReceipt: Boolean = false,
    val files: List<String> = emptyList(),
)

data class DeliveryOutcome(
    val recipient: String,
    val status: String,
    val reason: String,
)

data class MailReceiptItem(
    val recipient: String,
    val readAt: Long,
)

data class MailFolderItem(
    val id: String,
    val name: String,
    val parentId: String = "",
    val standard: Boolean = false,
)

data class MailLabelItem(
    val id: String,
    val name: String,
    val color: String = "",
)

data class MailRuleItem(
    val id: String = "",
    val name: String,
    val position: Int = 0,
    val enabled: Boolean = true,
    val matchAll: Boolean = true,
    val field: String = "subject",
    val value: String,
    val folderId: String = "",
    val labels: List<String> = emptyList(),
    val flags: List<String> = emptyList(),
    val stop: Boolean = false,
)

data class MailContactRuleItem(
    val address: String,
    val blockedCategories: List<String> = emptyList(),
    val folderId: String = "",
)

data class MailRouteItem(
    val category: String,
    val folderId: String,
)

interface MailApi {
    suspend fun mailbox(folder: String): List<MailSummary> = emptyList()

    suspend fun open(id: String): MailDetail = error("Mail unavailable")

    suspend fun answerInvite(id: String, accept: Boolean) {}

    suspend fun move(id: String, folder: String) {}

    suspend fun setFlag(id: String, flag: String, value: Boolean) {}

    suspend fun export(id: String, password: String): ByteArray = ByteArray(0)

    suspend fun send(to: String, subject: String, text: String, replyToId: String = "") {}

    suspend fun drafts(): List<Letter> = emptyList()

    suspend fun saveDraft(letter: Letter): String = error("Drafts unavailable")

    suspend fun deleteDraft(id: String): Unit = error("Drafts unavailable")

    suspend fun sendLetter(letter: Letter, replyAllTo: String = "", forwardOf: String = ""): List<DeliveryOutcome> {
        require(
            replyAllTo.isEmpty() && forwardOf.isEmpty() && letter.cc.isBlank() &&
                letter.bcc.isBlank() && letter.files.isEmpty() && !letter.requestReceipt,
        )
        send(letter.to, letter.subject, letter.body)
        return emptyList()
    }

    suspend fun deliveryStatus(id: String): List<DeliveryOutcome> = emptyList()

    suspend fun readReceipts(id: String): List<MailReceiptItem> = emptyList()

    suspend fun sendReadReceipt(id: String): Boolean = false

    suspend fun thread(id: String): List<MailSummary> = emptyList()

    suspend fun setThreadMuted(id: String, muted: Boolean): Unit = error("Thread mute unavailable")

    suspend fun isThreadMuted(id: String): Boolean = false

    suspend fun deletePermanently(ids: List<String>): Unit = error("Permanent delete unavailable")

    suspend fun folders(): List<MailFolderItem> = emptyList()

    suspend fun createFolder(name: String, parentId: String = ""): MailFolderItem =
        error("Mail folders unavailable")

    suspend fun renameFolder(id: String, name: String, parentId: String = ""): MailFolderItem =
        error("Mail folders unavailable")

    suspend fun deleteFolder(id: String): Unit = error("Mail folders unavailable")

    suspend fun labels(): List<MailLabelItem> = emptyList()

    suspend fun saveLabel(id: String, name: String, color: String): MailLabelItem =
        error("Mail labels unavailable")

    suspend fun deleteLabel(id: String): Unit = error("Mail labels unavailable")

    suspend fun setLabel(mailId: String, labelId: String, applied: Boolean): Unit =
        error("Mail labels unavailable")

    suspend fun rules(): List<MailRuleItem> = emptyList()

    suspend fun saveRule(rule: MailRuleItem): MailRuleItem = error("Mail rules unavailable")

    suspend fun deleteRule(id: String): Unit = error("Mail rules unavailable")

    suspend fun contactRules(): List<MailContactRuleItem> = emptyList()

    suspend fun setContactRule(address: String, blockedCategories: List<String>, folderId: String): Unit =
        error("Contact rules unavailable")

    suspend fun routing(): List<MailRouteItem> = emptyList()

    suspend fun setRoute(category: String, folderId: String): Unit = error("Mail routing unavailable")

    suspend fun shareFiles(recipients: String, fileIds: List<String>, note: String = ""): List<DeliveryOutcome> =
        error("Sharing unavailable")
}

internal object DefaultMailApi : MailApi
