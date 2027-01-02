package net.nosial.socialapp.ui.inbox

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.DeliveryOutcome
import net.nosial.socialapp.model.FileItem
import net.nosial.socialapp.model.Letter
import net.nosial.socialapp.model.MailDetail
import net.nosial.socialapp.model.MailFolderItem
import net.nosial.socialapp.model.MailLabelItem
import net.nosial.socialapp.model.MailReceiptItem
import net.nosial.socialapp.model.MailSummary
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.ignoreFailure
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.saveFile

data class MailComposeRequest(
    val initialLetter: Letter = Letter(),
    val replyToId: String = "",
    val replyAllToId: String = "",
    val forwardOfId: String = "",
    val forwardAttachmentCount: Int = 0,
)

internal data class UndoMoveState(
    val ids: List<String>,
    val fromFolder: String,
    val toFolder: String,
)

internal class PendingUndoSend(
    val letter: Letter,
    val replyToId: String,
    val replyAllToId: String,
    val forwardOfId: String,
    val job: Job,
    var handled: Boolean = false,
)

@Stable
internal class InboxState(
    val account: SocialAccount,
    private val scope: CoroutineScope,
    private val onToast: (String) -> Unit,
) {
    var search by mutableStateOf("")
    var folder by mutableStateOf("Inbox")
    var folderLabel by mutableStateOf("Inbox")
    var chip by mutableStateOf("All")
    var showNotificationsMode by mutableStateOf(false)
    var entries by mutableStateOf<List<MailSummary>>(emptyList())
    var drafts by mutableStateOf<List<Letter>>(emptyList())
    var customFolders by mutableStateOf<List<MailFolderItem>>(emptyList())
    var mailLabels by mutableStateOf<List<MailLabelItem>>(emptyList())
    var visibleLimit by mutableIntStateOf(40)

    var selectedDetail by mutableStateOf<MailDetail?>(null)
    var threadEntries by mutableStateOf<List<MailSummary>>(emptyList())
    var threadMuted by mutableStateOf(false)
    var detailDeliveries by mutableStateOf<List<DeliveryOutcome>>(emptyList())
    var detailReceipts by mutableStateOf<List<MailReceiptItem>>(emptyList())

    var loading by mutableStateOf(false)
    var loadingDetail by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    private var mailboxRequest = 0
    private var detailRequest = 0

    var selectionMode by mutableStateOf(false)
    var selectedIds by mutableStateOf<Set<String>>(emptySet())
    var undoMove by mutableStateOf<UndoMoveState?>(null)
    var undoSendEnabled by mutableStateOf(false)
    var pendingSend by mutableStateOf<PendingUndoSend?>(null)

    var showFolders by mutableStateOf(false)
    var showOrganize by mutableStateOf(false)
    var composeRequest by mutableStateOf<MailComposeRequest?>(null)
    var sending by mutableStateOf(false)
    var sendError by mutableStateOf<String?>(null)
    var deliveryOutcomes by mutableStateOf<List<DeliveryOutcome>>(emptyList())
    var exportDetail by mutableStateOf<MailDetail?>(null)
    var reportMailDetail by mutableStateOf<MailDetail?>(null)
    var confirmPermanentDelete by mutableStateOf<List<String>?>(null)

    val filteredEntries: List<MailSummary>
        get() {
            val q = search.trim().lowercase()
            return entries.filter { m ->
                when {
                    chip == "Unread" && !m.unread -> false
                    chip == "Flagged" && !m.flagged -> false
                    chip == "Attachments" && m.attachments <= 0 -> false
                    q.isEmpty() -> true
                    else -> m.subject.lowercase().contains(q) ||
                        m.from.lowercase().contains(q) ||
                        m.snippet.lowercase().contains(q)
                }
            }
        }

    fun clearDetail() {
        detailRequest++
        selectedDetail = null
        threadEntries = emptyList()
        threadMuted = false
        detailDeliveries = emptyList()
        detailReceipts = emptyList()
    }

    fun switchFolder(newFolder: String, newLabel: String, notifications: Boolean = false) {
        folder = newFolder
        folderLabel = newLabel
        chip = "All"
        visibleLimit = 40
        selectionMode = false
        selectedIds = emptySet()
        undoMove = null
        clearDetail()
        showNotificationsMode = notifications
    }

    fun selectSection(label: String) {
        showNotificationsMode = label.startsWith("Notifications")
        if (!showNotificationsMode && folder == "Notifications") {
            folder = "Inbox"
            folderLabel = "Inbox"
            loadMailbox("Inbox")
        }
    }

    fun toggleSelectionMode() {
        selectionMode = !selectionMode
        if (!selectionMode) selectedIds = emptySet()
    }

    fun toggleSelectedId(id: String) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    fun openNewCompose(to: String = "") {
        deliveryOutcomes = emptyList()
        sendError = null
        composeRequest = if (to.isBlank()) MailComposeRequest() else MailComposeRequest(initialLetter = Letter(to = to))
    }

    fun openDraft(draft: Letter) {
        deliveryOutcomes = emptyList()
        sendError = null
        composeRequest = MailComposeRequest(initialLetter = draft)
    }

    fun openReply(detail: MailDetail) {
        val subj = if (detail.subject.startsWith("Re:")) detail.subject else "Re: ${detail.subject}"
        deliveryOutcomes = emptyList()
        sendError = null
        composeRequest = MailComposeRequest(
            initialLetter = Letter(to = detail.from, subject = subj),
            replyToId = detail.id,
        )
    }

    fun openReplyAll(detail: MailDetail) {
        val subj = if (detail.subject.startsWith("Re:")) detail.subject else "Re: ${detail.subject}"
        deliveryOutcomes = emptyList()
        sendError = null
        composeRequest = MailComposeRequest(
            initialLetter = Letter(to = detail.from, subject = subj),
            replyAllToId = detail.id,
        )
    }

    fun openForward(detail: MailDetail) {
        val subj = if (detail.subject.startsWith("Fwd:")) detail.subject else "Fwd: ${detail.subject}"
        deliveryOutcomes = emptyList()
        sendError = null
        composeRequest = MailComposeRequest(
            initialLetter = Letter(
                subject = subj,
                body = listOf("", "", "--- Forwarded from ${detail.from} ---", detail.body).joinToString("\n"),
            ),
            forwardOfId = detail.id,
            forwardAttachmentCount = detail.attachments.size,
        )
    }

    fun dismissCompose() {
        composeRequest = null
        sendError = null
        deliveryOutcomes = emptyList()
    }

    fun refreshMetadata() {
        scope.launch {
            runCatching { account.mail.folders() }.onSuccess { list ->
                customFolders = list.filter { !it.standard }
            }
            runCatching { account.mail.labels() }.onSuccess { mailLabels = it }
        }
    }

    fun loadMailbox(targetFolder: String = folder) {
        val req = ++mailboxRequest
        scope.launch {
            loading = true
            error = null
            if (targetFolder == "Drafts") {
                runCatching { account.mail.drafts() }
                    .onSuccess {
                        if (req != mailboxRequest) return@onSuccess
                        drafts = it
                        entries = emptyList()
                        loading = false
                    }
                    .onFailure {
                        if (req != mailboxRequest) return@onFailure
                        loading = false
                        error = "Could not load drafts."
                    }
            } else {
                runCatching { account.mail.mailbox(targetFolder) }
                    .onSuccess {
                        if (req != mailboxRequest) return@onSuccess
                        entries = it
                        loading = false
                    }
                    .onFailure {
                        if (req != mailboxRequest) return@onFailure
                        loading = false
                        error = "Could not sync mailbox."
                    }
            }
        }
    }

    fun openMailDetail(id: String) {
        val req = ++detailRequest
        threadEntries = emptyList()
        threadMuted = false
        detailDeliveries = emptyList()
        detailReceipts = emptyList()
        scope.launch {
            loadingDetail = true
            runCatching { account.mail.open(id) }
                .onSuccess { detail ->
                    if (req != detailRequest) return@onSuccess
                    selectedDetail = detail
                    loadingDetail = false
                    loadMailbox()
                    runCatching { account.mail.thread(detail.id) }
                        .onSuccess { if (req == detailRequest) threadEntries = it }
                        .onFailure { if (req == detailRequest) threadEntries = emptyList() }
                    runCatching { account.mail.isThreadMuted(detail.id) }
                        .onSuccess { if (req == detailRequest) threadMuted = it }
                        .onFailure { if (req == detailRequest) threadMuted = false }
                    runCatching { account.mail.deliveryStatus(detail.id) }
                        .onSuccess { if (req == detailRequest) detailDeliveries = it }
                        .onFailure { if (req == detailRequest) detailDeliveries = emptyList() }
                    runCatching { account.mail.readReceipts(detail.id) }
                        .onSuccess { if (req == detailRequest) detailReceipts = it }
                        .onFailure { if (req == detailRequest) detailReceipts = emptyList() }
                }
                .onFailure { e ->
                    if (req != detailRequest) return@onFailure
                    loadingDetail = false
                    onToast("Could not open message: ${e.message}")
                }
        }
    }

    fun moveMails(ids: List<String>, target: String, recordUndo: Boolean = true) {
        if (ids.isEmpty()) return
        val fromFolder = folder
        scope.launch {
            runCatching {
                for (id in ids) {
                    account.mail.move(id, target)
                }
            }.onSuccess {
                if (selectedDetail?.id in ids) selectedDetail = null
                selectedIds = emptySet()
                selectionMode = false
                val canUndo = recordUndo &&
                    fromFolder != target &&
                    fromFolder != "All" &&
                    fromFolder != "Flagged" &&
                    fromFolder != "Drafts" &&
                    !fromFolder.startsWith("label:")
                undoMove = if (canUndo) UndoMoveState(ids, fromFolder, target) else null
                loadMailbox()
                val targetName = customFolders.find { it.id == target }?.name ?: target
                onToast(
                    when (targetName) {
                        "Archive" -> "Archived"
                        "Trash" -> "Moved to Trash"
                        else -> "Moved to $targetName"
                    },
                )
            }.onFailure { e -> onToast("Move failed: ${e.message}") }
        }
    }

    fun undoLastMove() {
        val um = undoMove ?: return
        undoMove = null
        moveMails(um.ids, um.fromFolder, recordUndo = false)
    }

    private fun needsLetterApi(
        letter: Letter,
        replyAllToId: String,
        forwardOfId: String,
        forceLetterApi: Boolean = false,
    ): Boolean = forceLetterApi ||
        replyAllToId.isNotEmpty() ||
        forwardOfId.isNotEmpty() ||
        letter.cc.isNotBlank() ||
        letter.bcc.isNotBlank() ||
        letter.files.isNotEmpty() ||
        letter.requestReceipt ||
        letter.to.contains(',') ||
        letter.to.contains(';') ||
        letter.to.contains('\n')

    private suspend fun sendRaw(
        letter: Letter,
        replyToId: String,
        replyAllToId: String,
        forwardOfId: String,
        forceLetterApi: Boolean = false,
    ): List<DeliveryOutcome> = if (!needsLetterApi(letter, replyAllToId, forwardOfId, forceLetterApi)) {
        account.mail.send(letter.to, letter.subject, letter.body, replyToId)
        emptyList()
    } else {
        account.mail.sendLetter(letter, replyAllTo = replyAllToId, forwardOf = forwardOfId)
    }

    fun executeSend(
        letter: Letter,
        replyToId: String,
        replyAllToId: String,
        forwardOfId: String,
        forceLetterApi: Boolean = false,
    ) {
        sending = true
        sendError = null
        deliveryOutcomes = emptyList()
        scope.launch {
            val result = attempt { sendRaw(letter, replyToId, replyAllToId, forwardOfId, forceLetterApi) }
            result.onSuccess { outcomes ->
                val failed = outcomes.filter { it.status == "Failed" }
                if (failed.isNotEmpty()) {
                    deliveryOutcomes = outcomes
                    sendError = "Delivery failed for ${failed.size} recipient(s). Retry failed recipients below."
                    if (composeRequest == null) {
                        composeRequest = MailComposeRequest(
                            initialLetter = letter,
                            replyToId = replyToId,
                            replyAllToId = replyAllToId,
                            forwardOfId = forwardOfId,
                        )
                    }
                } else {
                    if (letter.id.isNotEmpty()) {
                        ignoreFailure { account.mail.deleteDraft(letter.id) }
                    }
                    composeRequest = null
                    deliveryOutcomes = emptyList()
                    onToast("Message sent")
                    loadMailbox()
                }
            }.onFailure { e ->
                sendError = "Could not send message: ${e.message ?: "unknown error"}"
                if (composeRequest == null) {
                    composeRequest = MailComposeRequest(
                        initialLetter = letter,
                        replyToId = replyToId,
                        replyAllToId = replyAllToId,
                        forwardOfId = forwardOfId,
                    )
                }
            }
            sending = false
        }
    }

    fun queueSend(
        letter: Letter,
        replyToId: String,
        replyAllToId: String,
        forwardOfId: String,
    ) {
        flushPendingSend()
        if (undoSendEnabled) {
            composeRequest = null
            var holder: PendingUndoSend? = null
            val job = scope.launch {
                try {
                    delay(5_000L)
                    holder?.handled = true
                    if (pendingSend === holder) pendingSend = null
                    executeSend(letter, replyToId, replyAllToId, forwardOfId)
                } finally {
                    val current = holder
                    if (current != null && !current.handled) {
                        current.handled = true
                        if (pendingSend === current) pendingSend = null
                        withContext(NonCancellable) {
                            ignoreFailure {
                                sendRaw(letter, replyToId, replyAllToId, forwardOfId)
                                if (letter.id.isNotEmpty()) {
                                    ignoreFailure { account.mail.deleteDraft(letter.id) }
                                }
                            }
                        }
                    }
                }
            }
            holder = PendingUndoSend(letter, replyToId, replyAllToId, forwardOfId, job)
            pendingSend = holder
        } else {
            executeSend(letter, replyToId, replyAllToId, forwardOfId)
        }
    }

    fun cancelPendingSend() {
        val ps = pendingSend ?: return
        ps.handled = true
        pendingSend = null
        ps.job.cancel()
        composeRequest = MailComposeRequest(
            initialLetter = ps.letter,
            replyToId = ps.replyToId,
            replyAllToId = ps.replyAllToId,
            forwardOfId = ps.forwardOfId,
        )
        onToast("Send cancelled")
    }

    fun sendPendingNow() {
        val ps = pendingSend ?: return
        ps.handled = true
        pendingSend = null
        ps.job.cancel()
        executeSend(ps.letter, ps.replyToId, ps.replyAllToId, ps.forwardOfId)
    }

    fun flushPendingSend() {
        val ps = pendingSend ?: return
        pendingSend = null
        ps.job.cancel()
    }

    fun retryFailed(letter: Letter, failedRecipients: List<String>, forwardOfId: String) {
        val retryLetter = letter.copy(
            to = failedRecipients.joinToString(", "),
            cc = "",
            bcc = "",
        )
        executeSend(retryLetter, "", "", forwardOfId, forceLetterApi = true)
    }

    fun toggleFlag(item: MailSummary) {
        scope.launch {
            runCatching {
                account.mail.setFlag(item.id, "flagged", !item.flagged)
                loadMailbox()
            }.onFailure { onToast("Could not update flag.") }
        }
    }

    fun deleteDraft(draft: Letter) {
        scope.launch {
            runCatching { account.mail.deleteDraft(draft.id) }
                .onSuccess {
                    loadMailbox("Drafts")
                    onToast("Draft deleted")
                }
                .onFailure { onToast("Delete failed: ${it.message}") }
        }
    }

    fun toggleThreadMuted(detail: MailDetail) {
        val nextMuted = !threadMuted
        scope.launch {
            runCatching { account.mail.setThreadMuted(detail.id, nextMuted) }
                .onSuccess {
                    threadMuted = nextMuted
                    onToast(if (nextMuted) "Thread muted" else "Thread unmuted")
                }
                .onFailure { onToast("Could not update mute: ${it.message}") }
        }
    }

    fun toggleLabel(detail: MailDetail, labelId: String) {
        val applied = labelId in detail.labels
        scope.launch {
            runCatching { account.mail.setLabel(detail.id, labelId, !applied) }
                .onSuccess {
                    selectedDetail = detail.copy(
                        labels = if (applied) detail.labels - labelId else detail.labels + labelId,
                    )
                    loadMailbox()
                }
                .onFailure { onToast("Label update failed: ${it.message}") }
        }
    }

    fun sendReadReceipt(detail: MailDetail) {
        scope.launch {
            runCatching { account.mail.sendReadReceipt(detail.id) }
                .onSuccess { sent ->
                    onToast(if (sent) "Read receipt sent" else "Read receipt already sent")
                }
                .onFailure { onToast("Could not send receipt: ${it.message}") }
        }
    }

    fun answerInvite(detail: MailDetail, accept: Boolean) {
        scope.launch {
            runCatching { account.mail.answerInvite(detail.id, accept) }
                .onSuccess {
                    onToast(if (accept) "Invitation accepted" else "Invitation declined")
                    selectedDetail = null
                    loadMailbox()
                }
                .onFailure { e -> onToast("Action failed: ${e.message}") }
        }
    }

    fun deletePermanently(ids: List<String>) {
        confirmPermanentDelete = null
        scope.launch {
            runCatching { account.mail.deletePermanently(ids) }
                .onSuccess {
                    if (selectedDetail?.id in ids) selectedDetail = null
                    selectedIds = emptySet()
                    selectionMode = false
                    loadMailbox()
                    onToast("Deleted permanently")
                }
                .onFailure { onToast("Permanent delete failed: ${it.message}") }
        }
    }

    fun downloadAttachment(file: FileItem) {
        scope.launch {
            runCatching { account.drive.download(file.host, file.id) }
                .onSuccess { bytes ->
                    val saved = saveFile(file.name, bytes, onToast)
                    if (saved != null) onToast("Saved ${file.name} to $saved")
                }
                .onFailure { e -> onToast("Download failed: ${e.message}") }
        }
    }

    fun exportMail(detail: MailDetail, passphrase: String) {
        exportDetail = null
        scope.launch {
            runCatching { account.mail.export(detail.id, passphrase) }
                .onSuccess { bytes ->
                    val safe = detail.subject.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    val saved = saveFile("$safe.sbmail", bytes, onToast)
                    if (saved != null) onToast("Exported mail to $saved")
                }
                .onFailure { e -> onToast("Export failed: ${e.message}") }
        }
    }
}
