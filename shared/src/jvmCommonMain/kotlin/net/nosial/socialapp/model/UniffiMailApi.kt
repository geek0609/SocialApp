package net.nosial.socialapp.model

import uniffi.socialapp_core.Account

internal class UniffiMailApi(private val raw: Account) : MailApi {
    private fun Letter.nativeLetter() =
        uniffi.socialapp_core.Letter(id, to, cc, bcc, subject, body, requestReceipt, files)

    private fun MailRuleItem.nativeRule() = uniffi.socialapp_core.MailRuleItem(
        id,
        name,
        position,
        enabled,
        matchAll,
        field,
        value,
        folderId,
        labels,
        flags,
        stop,
    )

    override suspend fun mailbox(folder: String): List<MailSummary> = mapErrors {
        raw.mailbox(folder).map { it.toModel() }
    }

    override suspend fun open(id: String): MailDetail = mapErrors {
        raw.openMail(id).toModel()
    }

    override suspend fun answerInvite(id: String, accept: Boolean) = mapErrors {
        raw.answerInvite(id, accept)
    }

    override suspend fun move(id: String, folder: String) = mapErrors {
        raw.moveMail(id, folder)
    }

    override suspend fun setFlag(id: String, flag: String, value: Boolean) = mapErrors {
        raw.setMailFlag(id, flag, value)
    }

    override suspend fun export(id: String, password: String): ByteArray = mapErrors {
        raw.exportMail(id, password)
    }

    override suspend fun send(to: String, subject: String, text: String, replyToId: String) = mapErrors {
        raw.sendMail(to, subject, text, replyToId)
    }

    override suspend fun drafts(): List<Letter> = mapErrors {
        raw.letterDrafts().map {
            Letter(it.id, it.to, it.cc, it.bcc, it.subject, it.body, it.requestReceipt, it.files)
        }
    }

    override suspend fun saveDraft(letter: Letter): String = mapErrors { raw.saveLetter(letter.nativeLetter()) }

    override suspend fun deleteDraft(id: String) = mapErrors { raw.deleteLetter(id) }

    override suspend fun sendLetter(
        letter: Letter,
        replyAllTo: String,
        forwardOf: String,
    ): List<DeliveryOutcome> = mapErrors {
        raw.sendLetter(letter.nativeLetter(), replyAllTo, forwardOf).map {
            DeliveryOutcome(it.recipient, it.status, it.reason)
        }
    }

    override suspend fun deliveryStatus(id: String): List<DeliveryOutcome> = mapErrors {
        raw.mailDeliveryStatus(id).map { DeliveryOutcome(it.recipient, it.status, it.reason) }
    }

    override suspend fun readReceipts(id: String): List<MailReceiptItem> = mapErrors {
        raw.mailReadReceipts(id).map { MailReceiptItem(it.recipient, it.readAt) }
    }

    override suspend fun sendReadReceipt(id: String): Boolean = mapErrors { raw.sendMailReadReceipt(id) }

    override suspend fun thread(id: String): List<MailSummary> = mapErrors {
        raw.mailThread(id).map { it.toModel() }
    }

    override suspend fun setThreadMuted(id: String, muted: Boolean) = mapErrors { raw.setMailThreadMuted(id, muted) }

    override suspend fun isThreadMuted(id: String): Boolean = mapErrors { raw.isMailThreadMuted(id) }

    override suspend fun deletePermanently(ids: List<String>) = mapErrors { raw.deleteMailPermanently(ids) }

    override suspend fun folders(): List<MailFolderItem> = mapErrors {
        raw.mailFolders().map { MailFolderItem(it.id, it.name, it.parentId, it.standard) }
    }

    override suspend fun createFolder(name: String, parentId: String): MailFolderItem = mapErrors {
        raw.createMailFolder(name, parentId).let { MailFolderItem(it.id, it.name, it.parentId, it.standard) }
    }

    override suspend fun renameFolder(id: String, name: String, parentId: String): MailFolderItem = mapErrors {
        raw.renameMailFolder(id, name, parentId).let { MailFolderItem(it.id, it.name, it.parentId, it.standard) }
    }

    override suspend fun deleteFolder(id: String) = mapErrors { raw.deleteMailFolder(id) }

    override suspend fun labels(): List<MailLabelItem> = mapErrors {
        raw.mailLabels().map { MailLabelItem(it.id, it.name, it.color) }
    }

    override suspend fun saveLabel(id: String, name: String, color: String): MailLabelItem = mapErrors {
        raw.saveMailLabel(id, name, color).let { MailLabelItem(it.id, it.name, it.color) }
    }

    override suspend fun deleteLabel(id: String) = mapErrors { raw.deleteMailLabel(id) }

    override suspend fun setLabel(mailId: String, labelId: String, applied: Boolean) = mapErrors {
        raw.setMailLabel(mailId, labelId, applied)
    }

    override suspend fun rules(): List<MailRuleItem> = mapErrors {
        raw.mailRules().map {
            MailRuleItem(
                it.id,
                it.name,
                it.position,
                it.enabled,
                it.matchAll,
                it.field,
                it.value,
                it.folderId,
                it.labels,
                it.flags,
                it.stop,
            )
        }
    }

    override suspend fun saveRule(rule: MailRuleItem): MailRuleItem = mapErrors {
        raw.saveMailRule(rule.nativeRule()).let {
            MailRuleItem(
                it.id,
                it.name,
                it.position,
                it.enabled,
                it.matchAll,
                it.field,
                it.value,
                it.folderId,
                it.labels,
                it.flags,
                it.stop,
            )
        }
    }

    override suspend fun deleteRule(id: String) = mapErrors { raw.deleteMailRule(id) }

    override suspend fun contactRules(): List<MailContactRuleItem> = mapErrors {
        raw.mailContactRules().map { MailContactRuleItem(it.address, it.blockedCategories, it.folderId) }
    }

    override suspend fun setContactRule(address: String, blockedCategories: List<String>, folderId: String) =
        mapErrors { raw.setMailContactRule(address, blockedCategories, folderId) }

    override suspend fun routing(): List<MailRouteItem> = mapErrors {
        raw.mailRouting().map { MailRouteItem(it.category, it.folderId) }
    }

    override suspend fun setRoute(category: String, folderId: String) = mapErrors {
        raw.setMailRoute(category, folderId)
    }

    override suspend fun shareFiles(recipients: String, fileIds: List<String>, note: String): List<DeliveryOutcome> =
        mapErrors {
            raw.shareMailFiles(recipients, fileIds, note).map { DeliveryOutcome(it.recipient, it.status, it.reason) }
        }
}
