package net.nosial.socialapp.model

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.socialapp_core.Account
import uniffi.socialapp_core.ConnectionPrefs as CoreConnectionPrefs
import uniffi.socialapp_core.CoreException
import uniffi.socialapp_core.PendingDeviceLink
import uniffi.socialapp_core.Questions
import uniffi.socialapp_core.completeRegistration as coreCompleteRegistration
import uniffi.socialapp_core.inspectKeyFile as coreInspectKeyFile
import uniffi.socialapp_core.inspectPortableFile as coreInspectPortableFile
import uniffi.socialapp_core.openKeptHistory as coreOpenKeptHistory
import uniffi.socialapp_core.openOfflineSession as coreOpenOfflineSession
import uniffi.socialapp_core.peekIdentityAddress as corePeekIdentityAddress
import uniffi.socialapp_core.prepareRegistration as corePrepareRegistration
import uniffi.socialapp_core.probeHttps as coreProbeHttps
import uniffi.socialapp_core.probeServer as coreProbeServer
import uniffi.socialapp_core.resumeSession as coreResumeSession
import uniffi.socialapp_core.sealIdentity as coreSealIdentity
import uniffi.socialapp_core.signIn as coreSignIn
import uniffi.socialapp_core.startDeviceLink as coreStartDeviceLink

actual fun defaultBackend(): SocialBackend = UniffiSocialBackend

private inline fun <T> mapErrors(block: () -> T): T = try {
    block()
} catch (e: CoreException.Failed) {
    val clean = e.reason.ifBlank { "Operation failed" }
    throw IllegalStateException(clean, e)
}

private fun uniffi.socialapp_core.MarkupEntry.toFlat(): FlatMarkupEntry = FlatMarkupEntry(
    id = id,
    parentId = parentId,
    tag = tag,
    text = text,
    attrs = attrs.map { MarkupAttr(it.key, it.value) },
)

private fun List<uniffi.socialapp_core.MarkupEntry>.toMarkupNodes(): List<MarkupNode> =
    buildMarkupTree(map { it.toFlat() })

private fun uniffi.socialapp_core.ChatAttachment.toModel(): ChatAttachment = ChatAttachment(
    kind = kind,
    fileId = fileId,
    previewId = previewId,
    name = name,
    subtitle = subtitle,
    size = size,
    width = width,
    height = height,
    durationMs = durationMs,
    placeholder = placeholder,
)

private fun uniffi.socialapp_core.Conversation.toModel(): Conversation = Conversation(
    id = id,
    peer = peer,
    title = title,
    isGroup = isGroup,
    state = state,
)

private fun uniffi.socialapp_core.ChatMessage.toModel(): ChatMessage = ChatMessage(
    id = id,
    author = author,
    text = text,
    body = body.toMarkupNodes(),
    attachments = attachments.map { it.toModel() },
    forwardAuthor = forwardAuthor,
    forwardChat = forwardChat,
    callSummary = callSummary,
    mine = mine,
    time = time,
    edited = edited,
    pinned = pinned,
    replyTo = replyTo,
    reactions = reactions.map { ReactionCount(it.emoji, it.count) },
)

private fun uniffi.socialapp_core.SpaceSummary.toModel(): SpaceSummary = SpaceSummary(
    address = address,
    title = title,
    description = description,
    count = count,
    isGroup = isGroup,
)

private fun uniffi.socialapp_core.SpaceDetails.toModel(): SpaceDetails = SpaceDetails(
    address = address,
    title = title,
    description = description,
    owner = owner,
    membersCount = membersCount,
    members = members,
)

private fun uniffi.socialapp_core.ContactItem.toModel(): ContactItem = ContactItem(
    address = address,
    displayName = displayName,
    notes = notes,
    trust = trust,
    verified = verified,
    blocked = blocked,
)

private fun uniffi.socialapp_core.MailSummary.toModel(): MailSummary = MailSummary(
    id = id,
    subject = subject,
    from = from,
    snippet = snippet,
    time = time,
    unread = unread,
    flagged = flagged,
    kind = kind,
    attachments = attachments,
    labels = labels,
    threadId = threadId,
)

private fun uniffi.socialapp_core.FileItem.toModel(): FileItem = FileItem(
    id = id,
    host = host,
    name = name,
    size = size,
    contentType = contentType,
    starred = starred,
    trashed = trashed,
    folderId = folderId,
)

private fun uniffi.socialapp_core.FolderItem.toModel(): FolderItem = FolderItem(
    id = id,
    name = name,
    parentId = parentId,
    created = created,
    modified = modified,
)

private fun uniffi.socialapp_core.TransferProgressItem.toModel(): TransferProgressItem = TransferProgressItem(
    id = id,
    name = name,
    upload = upload,
    done = done,
    total = total,
)

private fun uniffi.socialapp_core.FileGrantItem.toModel(): FileGrantItem = FileGrantItem(
    grantee = grantee,
    created = created,
    expires = expires,
)

private fun uniffi.socialapp_core.FileReconciliationItem.toModel(): FileReconciliationItem = FileReconciliationItem(
    missingCount = missingCount.toInt(),
    unnamedCount = unnamedCount.toInt(),
    missingIds = missingIds,
    unnamedIds = unnamedIds,
)

private fun uniffi.socialapp_core.LocalCacheInfo.toModel(): LocalCacheInfo = LocalCacheInfo(
    bytes = bytes.toLong(),
    limitBytes = limitBytes.toLong(),
    files = files.toInt(),
)

private fun uniffi.socialapp_core.MailDetail.toModel(): MailDetail = MailDetail(
    id = id,
    kind = kind,
    subject = subject,
    from = from,
    body = body,
    bodyNodes = bodyNodes.toMarkupNodes(),
    time = time,
    verified = verified,
    attachments = attachments.map { it.toModel() },
    to = to,
    cc = cc,
    bcc = bcc,
    threadId = threadId,
    readReceiptRequested = readReceiptRequested,
    labels = labels,
)

private fun uniffi.socialapp_core.BoardPost.toModel(): BoardPost = BoardPost(
    id = id,
    board = board,
    author = author,
    title = title,
    text = text,
    bodyNodes = bodyNodes.toMarkupNodes(),
    attachments = attachments.map { it.toModel() },
    score = score,
    comments = comments,
    depth = depth,
    parentId = parentId,
    time = time,
    pinned = pinned,
    locked = locked,
)

private fun uniffi.socialapp_core.BotSummary.toModel(): BotSummary = BotSummary(
    address = address,
    created = created,
    commands = commands,
)

private fun uniffi.socialapp_core.AccountProfile.toModel(): AccountProfile = AccountProfile(
    address = address,
    domain = domain,
    totalSent = totalSent.toLong(),
    totalReceived = totalReceived.toLong(),
    parts = parts.map { TrafficPart(it.domain, it.transport, it.sent.toLong(), it.received.toLong()) },
)

private fun uniffi.socialapp_core.PortablePreview.toModel(): PortablePreview = PortablePreview(
    kind = kind,
    verified = verified,
    status = status,
    title = title,
    summary = summary,
    body = body,
)

private fun ConnectionPrefs.toCore(): CoreConnectionPrefs = CoreConnectionPrefs(
    transport = transport,
    timeoutSecs = timeoutSecs.coerceAtLeast(0).toUInt(),
    proxyRemote = proxyRemote,
    dnsServer = dnsServer,
)

private fun uniffi.socialapp_core.ServerProbeInfo.toModel(): ServerProbeInfo = ServerProbeInfo(
    domain = domain,
    protocol = protocol,
    hostTitle = hostTitle,
    hostDescription = hostDescription,
    transports = transports,
    capabilities = capabilities,
    registrationOpen = registrationOpen,
    registrationInvitation = registrationInvitation,
    accountExists = accountExists,
    firstContact = firstContact,
)

private fun uniffi.socialapp_core.ServerDetails.toModel(): ServerDetails = ServerDetails(
    domain = domain,
    protocol = protocol,
    activeTransport = activeTransport,
    connected = connected,
    transports = transports,
    capabilities = capabilities,
    allowedMethodsCount = allowedMethodsCount.toInt(),
    eraseAt = eraseAt,
    sessionLifetimeSecs = sessionLifetimeSecs,
    hostKeyChanges = hostKeyChanges.map {
        HostKeyChangeInfo(
            domain = it.domain,
            pinnedCount = it.pinnedCount.toInt(),
            publishedCount = it.publishedCount.toInt(),
            expired = it.expired,
        )
    },
)

private fun uniffi.socialapp_core.ServerDoc.toModel(): ServerDoc = ServerDoc(
    kind = kind,
    title = title,
    contentType = contentType,
    content = content,
    updated = updated,
)

private fun uniffi.socialapp_core.StorageUsage.toModel(): StorageUsage = StorageUsage(
    scope = scope,
    bytes = bytes,
    bytesLimit = bytesLimit,
    items = items,
    itemsLimit = itemsLimit,
)

private fun uniffi.socialapp_core.AccountDelta.toModel(): AccountDelta = AccountDelta(
    seq = seq.toLong(),
    kind = kind,
    stream = stream,
    cursor = cursor,
    reset = reset,
)

private fun uniffi.socialapp_core.OutboxItem.toModel(): OutboxItem = OutboxItem(
    id = id,
    domain = domain,
    method = method,
    created = created,
)

private fun uniffi.socialapp_core.SyncStatus.toModel(): SyncStatus = SyncStatus(
    connected = connected,
    historyUnlocked = historyUnlocked,
    lastSyncedMs = lastSyncedMs,
    pendingOutbox = pendingOutbox.toInt(),
    directGapDays = directGapDays.toInt(),
    retainedMailCount = retainedMailCount.toInt(),
)

private fun uniffi.socialapp_core.NotificationActionItem.toModel(): NotificationActionItem = NotificationActionItem(
    id = id,
    label = label,
    style = style,
    kind = kind,
    command = command,
)

private fun uniffi.socialapp_core.NotificationItem.toModel(): NotificationItem = NotificationItem(
    id = id,
    messageId = messageId,
    threadId = threadId,
    sender = sender,
    category = category,
    title = title,
    text = text,
    link = link,
    targetChat = targetChat,
    participants = participants,
    count = count,
    time = time,
    read = read,
    verified = verified,
    isAlert = isAlert,
    unsubscribable = unsubscribable,
    answeredAction = answeredAction,
    actions = actions.map { it.toModel() },
)

private fun uniffi.socialapp_core.NotificationStackItem.toModel(): NotificationStackItem = NotificationStackItem(
    key = key,
    sender = sender,
    threadId = threadId,
    muted = muted,
    unreadCount = unreadCount.toInt(),
    latestTime = latestTime,
    entries = entries.map { it.toModel() },
)

private fun uniffi.socialapp_core.PendingLinkInspection.toModel(): PendingLinkInspection = PendingLinkInspection(
    code = code,
    domain = domain,
    safetyCode = safetyCode,
    identityFingerprint = identityFingerprint,
)

private fun uniffi.socialapp_core.RecoveryPreview.toModel(): RecoveryPreview = RecoveryPreview(
    address = address,
    origin = origin,
    currentSeq = currentSeq,
    replacedAt = replacedAt,
    undoable = undoable.map { UndoableChangeItem(it.seq, it.kind, it.address, it.time) },
    activeSessions = activeSessions.map { DeviceInfo(it.fingerprint, it.added, it.current) },
)

private fun uniffi.socialapp_core.AccountTransitionResult.toModel(): AccountTransitionResult = AccountTransitionResult(
    account = UniffiSocialAccount(account),
    identityKey = identityKey,
    newAddress = newAddress,
    reconciledContacts = reconciledContacts.toInt(),
    reconciledSessions = reconciledSessions.toInt(),
)

private class UniffiPendingLinkHandle(
    private val raw: PendingDeviceLink,
) : PendingLinkHandle {
    override val code: String = raw.code()
    override val safetyCode: String = raw.safetyCode()
    override val createdAtMs: Long = raw.createdAt()

    override suspend fun pollAndConnect(answer: AnswerQuestion): SocialAccount? = mapErrors {
        raw.pollAndConnect(answer.toCore())?.let { UniffiSocialAccount(it) }
    }

    override suspend fun cancel() {
        runCatching { raw.cancel() }
    }
}

private fun AnswerQuestion.toCore(): Questions = object : Questions {
    override suspend fun answer(question: uniffi.socialapp_core.ServerQuestion): String? {
        val kind = when (question.kind) {
            uniffi.socialapp_core.QuestionKind.PASSWORD -> QuestionKind.Password
            uniffi.socialapp_core.QuestionKind.NEW_PASSWORD -> QuestionKind.NewPassword
            uniffi.socialapp_core.QuestionKind.CODE -> QuestionKind.Code
            uniffi.socialapp_core.QuestionKind.INVITATION -> QuestionKind.Invitation
            uniffi.socialapp_core.QuestionKind.DOCUMENT -> QuestionKind.Document
            uniffi.socialapp_core.QuestionKind.PROFILE_FIELD -> QuestionKind.ProfileField
            uniffi.socialapp_core.QuestionKind.TEXT -> QuestionKind.Text
        }
        return this@toCore(
            ServerQuestion(
                kind = kind,
                refused = question.refused,
                optional = question.optional,
                label = question.label,
                detail = question.detail,
            ),
        )
    }
}

object UniffiSocialBackend : SocialBackend {
    override suspend fun probeServer(
        address: String,
        directory: String,
        dnsMocks: String,
        prefs: ConnectionPrefs,
    ): ServerProbeInfo = mapErrors {
        coreProbeServer(address, directory, dnsMocks, prefs.toCore()).toModel()
    }

    override suspend fun signIn(
        key: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String,
        answer: AnswerQuestion,
        prefs: ConnectionPrefs,
    ): SocialAccount = mapErrors {
        UniffiSocialAccount(coreSignIn(key, password, directory, dnsMocks, prefs.toCore(), answer.toCore()))
    }

    override suspend fun prepareRegistration(
        address: String,
        directory: String,
        dnsMocks: String,
        prefs: ConnectionPrefs,
    ): RegistrationResult = mapErrors {
        val reg = corePrepareRegistration(address, directory, dnsMocks, prefs.toCore())
        RegistrationResult(key = reg.key, recovery = reg.recovery)
    }

    override suspend fun completeRegistration(
        key: ByteArray,
        recovery: String,
        directory: String,
        dnsMocks: String,
        answer: AnswerQuestion,
        prefs: ConnectionPrefs,
    ): SocialAccount = mapErrors {
        UniffiSocialAccount(coreCompleteRegistration(key, recovery, directory, dnsMocks, prefs.toCore(), answer.toCore()))
    }

    override fun sealKey(key: ByteArray, password: String): ByteArray = mapErrors { coreSealIdentity(key, password) }

    override fun peekIdentityAddress(key: ByteArray, password: String): String =
        mapErrors { corePeekIdentityAddress(key, password) }

    override fun inspectKeyFile(bytes: ByteArray, password: String): KeyFileInspection = mapErrors {
        coreInspectKeyFile(bytes, password).let {
            KeyFileInspection(it.kind, it.address, it.locked, it.isSession, it.fingerprint)
        }
    }

    override fun openBackupFile(path: String, stagingDir: String, password: String): CheckedBackup = mapErrors {
        val backup = uniffi.socialapp_core.openBackupFile(path, stagingDir, password)
        object : CheckedBackup {
            override val address = backup.address()
            override fun sealedIdentity() = mapErrors { backup.sealedIdentity() }
            override fun sessionBytes() = mapErrors { backup.sessionBytes() }
            override suspend fun mergeInto(account: SocialAccount, password: String): Long = withContext(Dispatchers.IO) {
                require(account is UniffiSocialAccount)
                mapErrors { backup.merge(account.raw, password).toLong() }
            }
            override fun close() = backup.close()
        }
    }

    override suspend fun resumeSession(
        bytes: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String,
        prefs: ConnectionPrefs,
    ): SocialAccount = mapErrors {
        UniffiSocialAccount(coreResumeSession(bytes, password, directory, dnsMocks, prefs.toCore()))
    }

    override suspend fun openOfflineSession(
        bytes: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String,
        prefs: ConnectionPrefs,
    ): SocialAccount = mapErrors {
        UniffiSocialAccount(coreOpenOfflineSession(bytes, password, directory, dnsMocks, prefs.toCore()))
    }

    override suspend fun openKeptHistory(
        key: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String,
        prefs: ConnectionPrefs,
    ): SocialAccount = mapErrors {
        UniffiSocialAccount(coreOpenKeptHistory(key, password, directory, dnsMocks, prefs.toCore()))
    }

    override suspend fun startDeviceLink(
        domain: String,
        directory: String,
        dnsMocks: String,
        prefs: ConnectionPrefs,
    ): PendingLinkHandle = mapErrors {
        UniffiPendingLinkHandle(coreStartDeviceLink(domain, directory, dnsMocks, prefs.toCore()))
    }

    override suspend fun probeHttps(
        address: String,
        directory: String,
        dnsMocks: String,
    ): Boolean = mapErrors {
        coreProbeHttps(address, directory, dnsMocks)
    }

    override fun inspectPortableFile(bytes: ByteArray, password: String): PortablePreview = mapErrors {
        coreInspectPortableFile(bytes, password).toModel()
    }
}

private class UniffiSocialAccount(val raw: Account) : SocialAccount {
    override suspend fun waitUpdates(afterSeq: Long, timeoutMs: Int): List<AccountDelta> = mapErrors {
        raw.waitUpdates(afterSeq.coerceAtLeast(0L).toULong(), timeoutMs.coerceIn(50, 30_000).toUInt())
            .map { it.toModel() }
    }

    override suspend fun syncStatus(): SyncStatus = mapErrors { raw.syncStatus().toModel() }
    override fun pendingOutbox(): List<OutboxItem> = mapErrors { raw.pendingOutbox().map { it.toModel() } }
    override suspend fun retryOutbox(): Int = mapErrors { raw.retryOutbox().toInt() }
    override suspend fun reconcileHistory(): Int = mapErrors { raw.reconcileHistory().toInt() }

    override suspend fun serverDetails(): ServerDetails = mapErrors { raw.serverDetails().toModel() }
    override suspend fun serverDocument(kind: String): ServerDoc = mapErrors { raw.serverDocument(kind).toModel() }
    override suspend fun acceptServerDocument(kind: String): Boolean = mapErrors { raw.acceptServerDocument(kind) }
    override suspend fun setPassword(password: String): Boolean = mapErrors { raw.setPassword(password) }
    override suspend fun updatePassword(current: String, newPassword: String): Boolean =
        mapErrors { raw.updatePassword(current, newPassword) }
    override suspend fun deletePassword(current: String): Boolean = mapErrors { raw.deletePassword(current) }
    override suspend fun enableOtp(password: String): String = mapErrors { raw.enableOtp(password) }
    override suspend fun disableOtp(code: String, password: String): Boolean = mapErrors { raw.disableOtp(code, password) }
    override suspend fun sessionLifetime(): Long = mapErrors { raw.sessionLifetime() }
    override suspend fun setSessionLifetime(seconds: Long) = mapErrors { raw.setSessionLifetime(seconds) }
    override suspend fun eraseStatus(): Long? = mapErrors { raw.eraseStatus() }
    override suspend fun scheduleErase(password: String, code: String): Long = mapErrors { raw.scheduleErase(password, code) }
    override suspend fun cancelErase(): Boolean = mapErrors { raw.cancelErase() }
    override suspend fun storageUsage(): List<StorageUsage> = mapErrors { raw.storageUsage().map { it.toModel() } }
    override suspend fun acceptHostKeyChange(domain: String) = mapErrors { raw.acceptHostKeyChange(domain) }
    override fun setProxyRemote(enabled: Boolean) = mapErrors { raw.setProxyRemote(enabled) }

    override suspend fun devices() = mapErrors {
        raw.devices().map { DeviceInfo(it.fingerprint, it.added, it.current) }
    }

    override suspend fun revokeDevice(fingerprint: String, key: ByteArray, password: String, compromised: Boolean) =
        mapErrors { raw.revokeDevice(fingerprint, key, password, compromised) }

    override fun saveSession(password: String): ByteArray = mapErrors { raw.saveSession(password) }
    override fun sessionId(): String = mapErrors { raw.sessionId() }
    override fun connectionGeneration(): Long = mapErrors { raw.connectionGeneration() }
    override fun profile(): AccountProfile = mapErrors { raw.profile().toModel() }
    override suspend fun verifyPortableFile(bytes: ByteArray, password: String): PortablePreview = mapErrors {
        raw.verifyPortableFile(bytes, password).toModel()
    }

    override suspend fun refreshChats(): List<Conversation> = mapErrors {
        raw.refreshChats().map { it.toModel() }
    }

    override suspend fun startChat(address: String): Conversation = mapErrors {
        raw.startChat(address).toModel()
    }

    // M11 Portable & history backups
    override suspend fun listHistoryArchives() = mapErrors {
        raw.listHistoryArchives().map { HistoryArchiveItem(it.name, it.fileName, it.bytes.toLong(), it.parts.toInt()) }
    }
    override suspend fun exportHistoryArchive(name: String, targetDir: String, password: String, replace: Boolean) = mapErrors {
        raw.exportHistoryArchive(name, targetDir, password, replace)
    }
    override suspend fun importHistoryArchive(name: String, sourceDir: String, password: String) = mapErrors {
        raw.importHistoryArchive(name, sourceDir, password).toInt()
    }
    override suspend fun exportFullBackup(targetDir: String, password: String) = mapErrors {
        raw.exportFullBackup(targetDir, password).let {
            BackupManifestSummary(it.directory, it.sessionExported, it.archives, it.totalBytes.toLong(), it.note)
        }
    }
    override suspend fun writeBackupFile(path: String, password: String) = withContext(Dispatchers.IO) {
        mapErrors {
            raw.writeBackupFile(path, password).let {
                BackupManifestSummary(it.directory, it.sessionExported, it.archives, it.totalBytes.toLong(), it.note)
            }
        }
    }
    override suspend fun writeDesktopBackup(path: String, key: ByteArray, keyPassword: String, password: String) = mapErrors {
        raw.writeDesktopBackup(path, key, keyPassword, password).let {
            BackupManifestSummary(it.directory, it.sessionExported, it.archives, it.totalBytes.toLong(), it.note)
        }
    }
    override suspend fun importMailFile(bytes: ByteArray, password: String) = mapErrors {
        raw.importMailFile(bytes, password).toModel()
    }

    // M12 P2P calls signaling
    override suspend fun p2pIceServers() = mapErrors {
        raw.p2pIceServers().map { IceServerItem(it.urls, it.username, it.credential, it.expires) }
    }
    override suspend fun p2pRing(chatId: String, media: List<String>) = mapErrors { raw.p2pRing(chatId, media) }
    override suspend fun p2pAccept(chatId: String, callId: String, media: List<String>) = mapErrors {
        raw.p2pAccept(chatId, callId, media)
    }
    override suspend fun p2pSignalDirect(chatId: String, callId: String, kind: String, sdpOrCandidate: String) = mapErrors {
        raw.p2pSignalDirect(chatId, callId, kind, sdpOrCandidate)
    }
    override suspend fun p2pJoinGroupCall(spaceAddress: String, callId: String, media: List<String>) = mapErrors {
        raw.p2pJoinGroupCall(spaceAddress, callId, media)
    }
    override suspend fun p2pSignalGroup(spaceAddress: String, callId: String, kind: String) = mapErrors {
        raw.p2pSignalGroup(spaceAddress, callId, kind)
    }
    override suspend fun p2pGetCall(spaceAddress: String, callId: String) = mapErrors {
        raw.p2pGetCall(spaceAddress, callId)?.let { c ->
            ActiveCallInfo(c.scope, c.callId, c.started, c.participants.map { CallParticipantItem(it.address, it.muted) })
        }
    }
    override suspend fun p2pRecordCall(chatId: String, callId: String, outcome: String, durationSecs: Long, media: List<String>) = mapErrors {
        raw.p2pRecordCall(chatId, callId, outcome, durationSecs, media)
    }
    override fun p2pMediaCapability(): String = raw.p2pMediaCapability()

    // M13 Bots management
    private fun uniffi.socialapp_core.BotDetail.toModel() = BotDetail(
        address = address,
        created = created,
        enabledFeatures = enabledFeatures,
        allowedFeatures = allowedFeatures,
        commands = commands.map { BotCommandItem(it.command, it.description) },
        keyFingerprints = keyFingerprints,
        rawKeys = rawKeys,
    )
    override suspend fun botDetail(address: String) = mapErrors { raw.botDetail(address).toModel() }
    override suspend fun botSetCommands(address: String, commands: List<BotCommandItem>) = mapErrors {
        raw.botSetCommands(address, commands.map { uniffi.socialapp_core.BotCommandItem(it.command, it.description) })
    }
    override suspend fun botSetFeatures(address: String, features: List<String>) = mapErrors {
        raw.botSetFeatures(address, features).toModel()
    }
    override suspend fun botSetRequirements(address: String, permissions: List<String>, scopes: List<String>) = mapErrors {
        raw.botSetRequirements(address, permissions, scopes)
    }
    override suspend fun botIssueKey(address: String, password: String) = mapErrors { raw.botIssueKey(address, password) }
    override suspend fun botRevokeKey(address: String, rawKey: String) = mapErrors { raw.botRevokeKey(address, rawKey) }
    override suspend fun botPutPicture(bytes: ByteArray) = mapErrors { raw.botPutPicture(bytes) }
    override suspend fun botPressButton(botAddress: String, action: String, messageId: String, chatId: String, space: String) = mapErrors {
        raw.botPressButton(botAddress, action, messageId, chatId, space)
    }

    // M14 Reports & server administration
    override suspend fun reportChatMessage(chatId: String, messageId: String, reason: String, note: String) = mapErrors {
        raw.reportChatMessage(chatId, messageId, reason, note)
    }
    override suspend fun reportMailMessage(mailId: String, reason: String, note: String) = mapErrors {
        raw.reportMailMessage(mailId, reason, note)
    }
    override suspend fun reportBoardItem(boardAddress: String, itemId: String, reason: String, note: String) = mapErrors {
        raw.reportBoardItem(boardAddress, itemId, reason, note)
    }
    override suspend fun reportLink(link: String, reason: String, note: String) = mapErrors { raw.reportLink(link, reason, note) }
    override suspend fun reportHost(domain: String, reason: String, note: String) = mapErrors { raw.reportHost(domain, reason, note) }
    override suspend fun adminIsAvailable() = mapErrors { raw.adminIsAvailable() }
    override suspend fun adminServerSummary() = mapErrors {
        raw.adminServerSummary().let {
            AdminServerSummary(it.domain, it.version, it.started, it.databaseLatencyMs, it.activeAccounts, it.capabilities, it.administrators)
        }
    }
    override suspend fun adminListAccounts(query: String, page: Int) = mapErrors {
        raw.adminListAccounts(query, page).map { AdminAccountRow(it.address, it.accountId, it.status, it.flags) }
    }
    override suspend fun adminSetAccountStatus(address: String, active: Boolean, reason: String) = mapErrors {
        raw.adminSetAccountStatus(address, active, reason)
    }
    override suspend fun adminSetVerified(address: String, verified: Boolean, reason: String) = mapErrors {
        raw.adminSetVerified(address, verified, reason)
    }
    override suspend fun adminCloseSessions(address: String, reason: String) = mapErrors { raw.adminCloseSessions(address, reason) }
    override suspend fun adminResetFactors(address: String, password: Boolean, otp: Boolean, reason: String) = mapErrors {
        raw.adminResetFactors(address, password, otp, reason)
    }
    override suspend fun adminDeleteAccount(address: String, reason: String) = mapErrors { raw.adminDeleteAccount(address, reason) }
    override suspend fun adminModerateProfile(address: String, field: String, deletePicture: Boolean, reason: String) = mapErrors {
        raw.adminModerateProfile(address, field, deletePicture, reason)
    }
    override suspend fun adminTransferBot(botAddress: String, newOwner: String, reason: String) = mapErrors {
        raw.adminTransferBot(botAddress, newOwner, reason)
    }
    override suspend fun adminListSpaces(kind: String, privateSpaces: Boolean, query: String, page: Int) = mapErrors {
        raw.adminListSpaces(kind, privateSpaces, query, page).map { AdminSpaceRow(it.address, it.privateSpace, it.owner, it.listed) }
    }
    override suspend fun adminWithholdSpace(space: String, reason: String) = mapErrors { raw.adminWithholdSpace(space, reason) }
    override suspend fun adminListReports(page: Int) = mapErrors {
        raw.adminListReports(page).map { AdminReportRow(it.subject, it.reporters, it.reasons) }
    }
    override suspend fun adminGetReportEntries(subject: String) = mapErrors {
        raw.adminGetReportEntries(subject).map { AdminReportDetailRow(it.reporter, it.reason, it.note) }
    }
    override suspend fun adminDeleteReports(subject: String, reason: String) = mapErrors { raw.adminDeleteReports(subject, reason) }
    override suspend fun adminListLog(page: Int) = mapErrors {
        raw.adminListLog(page).map { AdminLogRow(it.actor, it.method, it.target, it.detail) }
    }
    override suspend fun adminListBlocks(page: Int) = mapErrors {
        raw.adminListBlocks(page).map { AdminBlockRow(it.subject, it.note, it.actor, it.created) }
    }
    override suspend fun adminBlock(subject: String, note: String, reason: String) = mapErrors { raw.adminBlock(subject, note, reason) }
    override suspend fun adminUnblock(subject: String, reason: String) = mapErrors { raw.adminUnblock(subject, reason) }
    override suspend fun adminListAdministrators() = mapErrors {
        raw.adminListAdministrators().map { AdminRoleRow(it.address, it.permissions, it.configured) }
    }
    override suspend fun adminPromote(address: String, permissions: List<String>, reason: String) = mapErrors {
        raw.adminPromote(address, permissions, reason)
    }
    override suspend fun adminDemote(address: String, reason: String) = mapErrors { raw.adminDemote(address, reason) }
    override suspend fun adminSetRegistration(open: Boolean?, invitations: String?) = mapErrors {
        raw.adminSetRegistration(open, invitations)
    }
    override suspend fun adminListInvitations(page: Int) = mapErrors {
        raw.adminListInvitations(page).map { AdminInvitationRow(it.id, it.code, it.creator) }
    }
    override suspend fun adminDeleteInvitation(id: String) = mapErrors { raw.adminDeleteInvitation(id) }
    override suspend fun adminHostKeys(domain: String) = mapErrors {
        raw.adminHostKeys(domain).let { AdminHostKeysInfo(it.domain, it.known, it.published) }
    }
    override suspend fun adminAcceptHostKeys(domain: String) = mapErrors { raw.adminAcceptHostKeys(domain) }
    override suspend fun adminAnnounce(title: String, text: String) = mapErrors { raw.adminAnnounce(title, text) }

    private fun uniffi.socialapp_core.SpaceRoleInfo.toModel() = SpaceRoleInfo(
        address = address,
        isGroup = isGroup,
        isPrivate = isPrivate,
        myRole = myRole,
        canPost = canPost,
        canModerate = canModerate,
        canBan = canBan,
        canPin = canPin,
        canSettings = canSettings,
        canMembers = canMembers,
        canPromote = canPromote,
        joinMode = joinMode,
        postingMode = postingMode,
        topic = topic,
        rules = rules,
        cleanupMs = cleanupMs,
        members = members.map { SpaceMemberItem(it.address, it.role, it.banned, it.muted) },
        joinRequests = joinRequests.map { SpaceJoinRequestItem(it.address, it.note, it.created) },
    )
    override suspend fun createGroupWithOptions(domain: String, slug: String, title: String, description: String, privateSpace: Boolean) =
        mapErrors { raw.createGroupWithOptions(domain, slug, title, description, privateSpace).toModel() }
    override suspend fun deleteGroup(address: String) = mapErrors { raw.deleteGroup(address) }
    override suspend fun groupRoleInfo(address: String) = mapErrors { raw.groupRoleInfo(address).toModel() }
    override suspend fun inviteToGroup(address: String, peer: String, role: String) = mapErrors { raw.inviteToGroup(address, peer, role) }
    override suspend fun requestJoinGroup(address: String, note: String) = mapErrors { raw.requestJoinGroup(address, note) }
    override suspend fun answerGroupJoinRequest(address: String, peer: String, approve: Boolean) = mapErrors {
        raw.answerGroupJoinRequest(address, peer, approve)
    }
    override suspend fun setGroupMemberRole(address: String, peer: String, role: String) = mapErrors {
        raw.setGroupMemberRole(address, peer, role)
    }
    override suspend fun moderateGroupMember(address: String, peer: String, action: String) = mapErrors {
        raw.moderateGroupMember(address, peer, action)
    }
    override suspend fun moderateGroupMessage(address: String, messageId: String, action: String) = mapErrors {
        raw.moderateGroupMessage(address, messageId, action)
    }
    override suspend fun setGroupProperty(address: String, name: String, value: String) = mapErrors {
        raw.setGroupProperty(address, name, value)
    }
    override suspend fun setGroupPicture(address: String, bytes: ByteArray?) = mapErrors {
        raw.setGroupPicture(address, bytes)
    }
    override suspend fun createBoardWithOptions(domain: String, slug: String, title: String, description: String, privateSpace: Boolean) =
        mapErrors { raw.createBoardWithOptions(domain, slug, title, description, privateSpace).toModel() }
    override suspend fun deleteBoard(address: String) = mapErrors { raw.deleteBoard(address) }
    override suspend fun boardRoleInfo(address: String) = mapErrors { raw.boardRoleInfo(address).toModel() }
    override suspend fun inviteToBoard(address: String, peer: String, role: String) = mapErrors { raw.inviteToBoard(address, peer, role) }
    override suspend fun requestJoinBoard(address: String, member: String, note: String) = mapErrors {
        raw.requestJoinBoard(address, member, note)
    }
    override suspend fun setBoardMemberRole(address: String, peer: String, role: String) = mapErrors {
        raw.setBoardMemberRole(address, peer, role)
    }
    override suspend fun moderateBoardMember(address: String, peer: String, action: String) = mapErrors {
        raw.moderateBoardMember(address, peer, action)
    }
    override suspend fun moderateBoardItem(address: String, itemId: String, action: String) = mapErrors {
        raw.moderateBoardItem(address, itemId, action)
    }
    override suspend fun editBoardItem(address: String, itemId: String, title: String, text: String) = mapErrors {
        raw.editBoardItem(address, itemId, title, text)
    }
    override suspend fun deleteBoardItem(address: String, itemId: String) = mapErrors { raw.deleteBoardItem(address, itemId) }
    override suspend fun setBoardProperty(address: String, name: String, value: String) = mapErrors {
        raw.setBoardProperty(address, name, value)
    }
    override suspend fun setBoardPicture(address: String, bytes: ByteArray?) = mapErrors {
        raw.setBoardPicture(address, bytes)
    }

    private fun Letter.nativeLetter() = uniffi.socialapp_core.Letter(id, to, cc, bcc, subject, body, requestReceipt, files)
    private fun MailRuleItem.nativeRule() = uniffi.socialapp_core.MailRuleItem(
        id, name, position, enabled, matchAll, field, value, folderId, labels, flags, stop,
    )
    override suspend fun letterDrafts() = mapErrors {
        raw.letterDrafts().map { Letter(it.id, it.to, it.cc, it.bcc, it.subject, it.body, it.requestReceipt, it.files) }
    }
    override suspend fun saveLetter(letter: Letter) = mapErrors { raw.saveLetter(letter.nativeLetter()) }
    override suspend fun deleteLetter(id: String) = mapErrors { raw.deleteLetter(id) }
    override suspend fun sendLetter(letter: Letter, replyAllTo: String, forwardOf: String) = mapErrors {
        raw.sendLetter(letter.nativeLetter(), replyAllTo, forwardOf).map { DeliveryOutcome(it.recipient, it.status, it.reason) }
    }
    override suspend fun mailDeliveryStatus(id: String) = mapErrors {
        raw.mailDeliveryStatus(id).map { DeliveryOutcome(it.recipient, it.status, it.reason) }
    }
    override suspend fun mailReadReceipts(id: String) = mapErrors {
        raw.mailReadReceipts(id).map { MailReceiptItem(it.recipient, it.readAt) }
    }
    override suspend fun sendMailReadReceipt(id: String) = mapErrors { raw.sendMailReadReceipt(id) }
    override suspend fun mailThread(id: String) = mapErrors { raw.mailThread(id).map { it.toModel() } }
    override suspend fun setMailThreadMuted(id: String, muted: Boolean) = mapErrors { raw.setMailThreadMuted(id, muted) }
    override suspend fun isMailThreadMuted(id: String) = mapErrors { raw.isMailThreadMuted(id) }
    override suspend fun deleteMailPermanently(ids: List<String>) = mapErrors { raw.deleteMailPermanently(ids) }
    override suspend fun mailFolders() = mapErrors {
        raw.mailFolders().map { MailFolderItem(it.id, it.name, it.parentId, it.standard) }
    }
    override suspend fun createMailFolder(name: String, parentId: String) = mapErrors {
        raw.createMailFolder(name, parentId).let { MailFolderItem(it.id, it.name, it.parentId, it.standard) }
    }
    override suspend fun renameMailFolder(id: String, name: String, parentId: String) = mapErrors {
        raw.renameMailFolder(id, name, parentId).let { MailFolderItem(it.id, it.name, it.parentId, it.standard) }
    }
    override suspend fun deleteMailFolder(id: String) = mapErrors { raw.deleteMailFolder(id) }
    override suspend fun mailLabels() = mapErrors {
        raw.mailLabels().map { MailLabelItem(it.id, it.name, it.color) }
    }
    override suspend fun saveMailLabel(id: String, name: String, color: String) = mapErrors {
        raw.saveMailLabel(id, name, color).let { MailLabelItem(it.id, it.name, it.color) }
    }
    override suspend fun deleteMailLabel(id: String) = mapErrors { raw.deleteMailLabel(id) }
    override suspend fun setMailLabel(mailId: String, labelId: String, applied: Boolean) = mapErrors {
        raw.setMailLabel(mailId, labelId, applied)
    }
    override suspend fun mailRules() = mapErrors {
        raw.mailRules().map {
            MailRuleItem(it.id, it.name, it.position, it.enabled, it.matchAll, it.field, it.value, it.folderId, it.labels, it.flags, it.stop)
        }
    }
    override suspend fun saveMailRule(rule: MailRuleItem) = mapErrors {
        raw.saveMailRule(rule.nativeRule()).let {
            MailRuleItem(it.id, it.name, it.position, it.enabled, it.matchAll, it.field, it.value, it.folderId, it.labels, it.flags, it.stop)
        }
    }
    override suspend fun deleteMailRule(id: String) = mapErrors { raw.deleteMailRule(id) }
    override suspend fun mailContactRules() = mapErrors {
        raw.mailContactRules().map { MailContactRuleItem(it.address, it.blockedCategories, it.folderId) }
    }
    override suspend fun setMailContactRule(address: String, blockedCategories: List<String>, folderId: String) = mapErrors {
        raw.setMailContactRule(address, blockedCategories, folderId)
    }
    override suspend fun mailRouting() = mapErrors {
        raw.mailRouting().map { MailRouteItem(it.category, it.folderId) }
    }
    override suspend fun setMailRoute(category: String, folderId: String) = mapErrors {
        raw.setMailRoute(category, folderId)
    }
    override suspend fun shareMailFiles(recipients: String, fileIds: List<String>, note: String) = mapErrors {
        raw.shareMailFiles(recipients, fileIds, note).map { DeliveryOutcome(it.recipient, it.status, it.reason) }
    }
    override suspend fun pinnedChats() = mapErrors { raw.pinnedChats() }
    override suspend fun pinConversation(id: String, pinned: Boolean) = mapErrors { raw.pinConversation(id, pinned) }
    override suspend fun chatDraft(id: String) = mapErrors {
        raw.chatDraft(id)?.let { ConversationDraft(it.text, it.reply) }
    }
    override suspend fun saveChatDraft(id: String, text: String, reply: String) = mapErrors {
        raw.saveChatDraft(id, text, reply)
    }
    override suspend fun closeDirectChat(id: String) = mapErrors { raw.closeDirectChat(id) }
    override suspend fun sendReadReceipt(id: String, message: String) = mapErrors { raw.sendReadReceipt(id, message) }
    override suspend fun sendTyping(id: String) = mapErrors { raw.sendTyping(id) }
    override suspend fun chatTypists(id: String) = mapErrors { raw.chatTypists(id) }
    override suspend fun forwardChatMessage(fromChat: String, messageId: String, toChat: String) = mapErrors {
        raw.forwardChatMessage(fromChat, messageId, toChat)
    }
    override suspend fun directChatsWithPeer(peer: String) = mapErrors {
        raw.directChatsWithPeer(peer).map { it.toModel() }
    }
    override suspend fun directHistoryPage(id: String, beforeIndex: Long, limit: Int) = mapErrors {
        raw.directHistoryPage(id, beforeIndex, limit.toUInt()).let { page ->
            HistoryPage(page.messages.map { it.toModel() }, page.before)
        }
    }
    override suspend fun sharedChatFiles(id: String) = mapErrors {
        raw.sharedChatFiles(id).map { it.toModel() }
    }
    override suspend fun groupHistory(id: String, before: Long) = mapErrors {
        raw.groupHistory(id, before).let { page -> HistoryPage(page.messages.map { it.toModel() }, page.before) }
    }
    override suspend fun contactRequests() = mapErrors {
        raw.contactRequests().map { ContactRequestItem(it.id, it.from, it.note, it.time) }
    }
    override suspend fun answerContactRequest(id: String, accept: Boolean) = mapErrors {
        raw.answerContactRequest(id, accept)
    }
    override suspend fun acceptContactKeyChange(address: String) = mapErrors {
        raw.acceptContactKeyChange(address)
    }
    override suspend fun relationshipsProblem() = mapErrors { raw.relationshipsProblem() }

    override suspend fun messages(id: String): List<ChatMessage> = mapErrors {
        raw.messages(id).map { it.toModel() }
    }

    override suspend fun downloadChatFile(chatId: String, fileId: String): ByteArray = mapErrors {
        raw.downloadChatFile(chatId, fileId)
    }

    override suspend fun sendText(id: String, text: String, replyTo: String) = mapErrors {
        raw.sendText(id, text, replyTo)
    }

    override suspend fun sendVoiceMessage(id: String, wave: ByteArray, replyTo: String) = mapErrors {
        raw.sendVoiceMessage(id, wave, replyTo)
    }

    override suspend fun sendChatFile(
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

    override suspend fun exportChat(id: String, password: String): ChatExport = mapErrors {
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

    override suspend fun profileValues() = mapErrors {
        raw.profileValues().map { ProfileValue(it.field, it.value, it.visibility, it.present) }
    }
    override suspend fun saveProfileValue(original: ProfileValue, value: String, audience: String) = mapErrors {
        val field = with(original) { uniffi.socialapp_core.ProfileValue(this.field, this.value, visibility, present) }
        raw.saveProfileValue(field, value, audience)
    }
    override suspend fun deleteProfileValue(name: String) = mapErrors { raw.deleteProfileValue(name) }
    override suspend fun profileImage() = mapErrors { raw.profileImage() }
    override suspend fun setProfileImage(bytes: ByteArray?) = mapErrors { raw.setProfileImage(bytes) }
    override suspend fun resolveSocialLink(text: String) = mapErrors { raw.resolveSocialLink(text) }

    override suspend fun contactLists() = mapErrors {
        raw.contactLists().map { ContactList(it.id, it.name, it.members) }
    }
    override suspend fun saveContactList(list: ContactList) = mapErrors {
        raw.saveContactList(uniffi.socialapp_core.ContactList(list.id, list.name, list.members))
    }
    override suspend fun deleteContactList(id: String) = mapErrors { raw.deleteContactList(id) }
    override suspend fun contactInvites() = mapErrors {
        raw.contactInvites().map { ContactInvite(it.id, it.link) }
    }
    override suspend fun createContactInvite() = mapErrors { raw.createContactInvite() }
    override suspend fun revokeContactInvite(id: String) = mapErrors { raw.revokeContactInvite(id) }
    override fun contactInviteAddress(link: String) = mapErrors { raw.contactInviteAddress(link) }
    override suspend fun openContactInvite(link: String) = mapErrors { raw.openContactInvite(link) }
    override suspend fun exportContactCard(address: String, password: String) =
        mapErrors { raw.exportContactCard(address, password) }
    override suspend fun importContactCard(bytes: ByteArray, password: String) =
        mapErrors { raw.importContactCard(bytes, password) }
    override suspend fun contactAccess(address: String) = mapErrors {
        raw.contactAccess(address).let {
            ContactAccess(
                fingerprint = it.fingerprint,
                previousAddresses = it.previousAddresses,
                issued = it.issued,
                received = it.received,
                gone = it.gone,
                newFingerprint = it.newFingerprint,
                currentAddress = it.currentAddress,
                keyChanged = it.keyChanged,
                replaced = it.replaced,
                deleted = it.deleted,
                compromisedSessions = it.compromisedSessions.toInt(),
                conflict = it.conflict,
            )
        }
    }
    override suspend fun revokeContactGrant(address: String) = mapErrors { raw.revokeContactGrant(address) }

    override suspend fun contacts(): List<ContactItem> = mapErrors {
        raw.contacts().map { it.toModel() }
    }

    override suspend fun requestContact(address: String) = mapErrors { raw.requestContact(address) }

    override suspend fun updateContact(address: String, displayName: String, notes: String) = mapErrors {
        raw.updateContact(address, displayName, notes)
    }

    override suspend fun setContactTrust(address: String, trusted: Boolean) = mapErrors {
        raw.setContactTrust(address, trusted)
    }

    override suspend fun setContactBlocked(address: String, blocked: Boolean) = mapErrors {
        raw.setContactBlocked(address, blocked)
    }

    override suspend fun deleteContact(address: String) = mapErrors { raw.deleteContact(address) }

    override suspend fun mailbox(folder: String): List<MailSummary> = mapErrors {
        raw.mailbox(folder).map { it.toModel() }
    }

    override suspend fun openMail(id: String): MailDetail = mapErrors {
        raw.openMail(id).toModel()
    }

    override suspend fun answerInvite(id: String, accept: Boolean) = mapErrors {
        raw.answerInvite(id, accept)
    }

    override suspend fun moveMail(id: String, folder: String) = mapErrors {
        raw.moveMail(id, folder)
    }

    override suspend fun setMailFlag(id: String, flag: String, value: Boolean) = mapErrors {
        raw.setMailFlag(id, flag, value)
    }

    override suspend fun exportMail(id: String, password: String): ByteArray = mapErrors {
        raw.exportMail(id, password)
    }

    override suspend fun sendMail(to: String, subject: String, text: String, replyToId: String) = mapErrors {
        raw.sendMail(to, subject, text, replyToId)
    }

    override suspend fun files(includeTrash: Boolean): List<FileItem> = mapErrors {
        raw.files(includeTrash).map { it.toModel() }
    }

    override suspend fun uploadFile(name: String, data: ByteArray) = mapErrors {
        raw.uploadFile(name, data)
    }

    override suspend fun downloadFile(host: String, id: String): ByteArray = mapErrors {
        raw.downloadFile(host, id)
    }

    override suspend fun setFileStarred(host: String, id: String, starred: Boolean) = mapErrors {
        raw.setFileStarred(host, id, starred)
    }

    override suspend fun setFileTrashed(host: String, id: String, trashed: Boolean) = mapErrors {
        raw.setFileTrashed(host, id, trashed)
    }

    override suspend fun uploadFilePath(
        path: String,
        name: String,
        contentType: String,
        folderId: String,
        transferId: String,
    ): FileItem = mapErrors {
        raw.uploadFilePath(path, name, contentType, folderId, transferId).toModel()
    }

    override suspend fun resumeFileUpload(
        host: String,
        id: String,
        path: String,
        transferId: String,
    ): FileItem = mapErrors {
        raw.resumeFileUpload(host, id, path, transferId).toModel()
    }

    override suspend fun downloadFileToPath(
        host: String,
        id: String,
        targetPath: String,
        transferId: String,
    ) = mapErrors {
        raw.downloadFileToPath(host, id, targetPath, transferId)
    }

    override fun activeTransfers(): List<TransferProgressItem> = mapErrors {
        raw.activeTransfers().map { it.toModel() }
    }

    override fun cancelTransfer(transferId: String): Boolean = mapErrors {
        raw.cancelTransfer(transferId)
    }

    override suspend fun listFolders(): List<FolderItem> = mapErrors {
        raw.listFolders().map { it.toModel() }
    }

    override suspend fun createFolder(name: String, parentId: String): FolderItem = mapErrors {
        raw.createFolder(name, parentId).toModel()
    }

    override suspend fun updateFolder(id: String, name: String, parentId: String): FolderItem = mapErrors {
        raw.updateFolder(id, name, parentId).toModel()
    }

    override suspend fun deleteFolder(id: String) = mapErrors {
        raw.deleteFolder(id)
    }

    override suspend fun moveFile(host: String, id: String, newName: String, folderId: String): FileItem = mapErrors {
        raw.moveFile(host, id, newName, folderId).toModel()
    }

    override suspend fun removeFileEntry(host: String, id: String, deleteHostedData: Boolean) = mapErrors {
        raw.removeFileEntry(host, id, deleteHostedData)
    }

    override suspend fun emptyTrash(): Int = mapErrors {
        raw.emptyTrash().toInt()
    }

    override suspend fun listFileGrants(id: String): List<FileGrantItem> = mapErrors {
        raw.listFileGrants(id).map { it.toModel() }
    }

    override suspend fun grantFileAccess(id: String, grantees: List<String>): Boolean = mapErrors {
        raw.grantFileAccess(id, grantees)
    }

    override suspend fun revokeFileAccess(id: String, grantees: List<String>): Boolean = mapErrors {
        raw.revokeFileAccess(id, grantees)
    }

    override suspend fun requestFileCopy(host: String, id: String) = mapErrors {
        raw.requestFileCopy(host, id)
    }

    override suspend fun rehostFile(host: String, id: String, sourcePath: String) = mapErrors {
        raw.rehostFile(host, id, sourcePath)
    }

    override fun enableLocalKeeper(directory: String) = mapErrors {
        raw.enableLocalKeeper(directory)
    }

    override fun disableLocalKeeper() = mapErrors {
        raw.disableLocalKeeper()
    }

    override fun isLocalKeeper(): Boolean = mapErrors {
        raw.isLocalKeeper()
    }

    override suspend fun updateLocalCopies(): Int = mapErrors {
        raw.updateLocalCopies().toInt()
    }

    override suspend fun reconcileFiles(): FileReconciliationItem = mapErrors {
        raw.reconcileFiles().toModel()
    }

    override suspend fun cleanupUnnamedFiles(ids: List<String>): Int = mapErrors {
        raw.cleanupUnnamedFiles(ids).toInt()
    }

    override fun localCacheInfo(cacheDir: String, limitBytes: Long): LocalCacheInfo = mapErrors {
        raw.localCacheInfo(cacheDir, limitBytes.coerceAtLeast(0L).toULong()).toModel()
    }

    override fun clearLocalCache(cacheDir: String) = mapErrors {
        raw.clearLocalCache(cacheDir)
    }

    override suspend fun boards(): List<SpaceSummary> = mapErrors {
        raw.boards().map { it.toModel() }
    }

    override suspend fun boardDirectory(domain: String, query: String, page: Long): List<SpaceSummary> = mapErrors {
        raw.boardDirectory(domain, query, page).map { it.toModel() }
    }

    override suspend fun followBoard(address: String, subscribe: Boolean) = mapErrors {
        raw.followBoard(address, subscribe)
    }

    override suspend fun createBoard(name: String, title: String, description: String): SpaceSummary = mapErrors {
        raw.createBoard(name, title, description).toModel()
    }

    override suspend fun boardTimeline(limit: Int): List<BoardPost> = mapErrors {
        raw.boardTimeline(limit.toUInt()).map { it.toModel() }
    }

    override suspend fun boardPosts(address: String, sort: String, page: Long): List<BoardPost> = mapErrors {
        raw.boardPosts(address, sort, page).map { it.toModel() }
    }

    override suspend fun postComments(address: String, postId: String): List<BoardPost> = mapErrors {
        raw.postComments(address, postId).map { it.toModel() }
    }

    override suspend fun writePost(address: String, parentId: String, title: String, text: String) = mapErrors {
        raw.writePost(address, parentId, title, text)
    }

    override suspend fun voteItem(address: String, itemId: String, value: Int): BoardPost = mapErrors {
        raw.voteItem(address, itemId, value).toModel()
    }

    override suspend fun exportPost(address: String, postId: String, password: String): ByteArray = mapErrors {
        raw.exportPost(address, postId, password)
    }

    override suspend fun bots(): List<BotSummary> = mapErrors {
        raw.bots().map { it.toModel() }
    }

    override suspend fun createBot(username: String, displayName: String, password: String): CreatedBot = mapErrors {
        val created = raw.createBot(username, displayName, password)
        CreatedBot(bot = created.bot.toModel(), key = created.key)
    }

    override suspend fun deleteBot(address: String) = mapErrors { raw.deleteBot(address) }

    override suspend fun setDiscoverable(discoverable: Boolean) = mapErrors {
        raw.setDiscoverable(discoverable)
    }

    override suspend fun syncNotifications(): List<NotificationStackItem> = mapErrors {
        raw.syncNotifications().map { it.toModel() }
    }

    override suspend fun listNotificationStacks(): List<NotificationStackItem> = mapErrors {
        raw.listNotificationStacks().map { it.toModel() }
    }

    override suspend fun unreadNotifications(): Int = mapErrors {
        raw.unreadNotifications().toInt()
    }

    override suspend fun setNotificationsRead(ids: List<String>, read: Boolean) = mapErrors {
        raw.setNotificationsRead(ids, read)
    }

    override suspend fun deleteNotifications(ids: List<String>) = mapErrors {
        raw.deleteNotifications(ids)
    }

    override suspend fun setNotificationMuted(id: String, muted: Boolean) = mapErrors {
        raw.setNotificationMuted(id, muted)
    }

    override suspend fun listAlerts(sync: Boolean): List<NotificationItem> = mapErrors {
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

    override suspend fun actOnNotification(id: String, actionId: String) = mapErrors {
        raw.actOnNotification(id, actionId)
    }

    override suspend fun setPushEndpoint(endpoint: String?): Boolean = mapErrors {
        raw.setPushEndpoint(endpoint)
    }

    override suspend fun inspectLinkCode(code: String): PendingLinkInspection = mapErrors {
        raw.inspectLinkCode(code).toModel()
    }

    override suspend fun approveLinkCode(code: String, key: ByteArray, password: String) = mapErrors {
        raw.approveLinkCode(code, key, password)
    }

    override fun cancelLinkInspection(code: String) {
        raw.cancelLinkInspection(code)
    }

    override suspend fun exportIdentityFile(key: ByteArray, password: String, exportPassword: String): ByteArray =
        mapErrors { raw.exportIdentityFile(key, password, exportPassword) }

    override suspend fun replaceRecoveryCodeWithKey(key: ByteArray, password: String): String =
        mapErrors { raw.replaceRecoveryCodeWithKey(key, password) }

    override suspend fun replaceRecoveryCodeWithOld(oldCode: String): String =
        mapErrors { raw.replaceRecoveryCodeWithOld(oldCode) }

    override suspend fun previewRecovery(code: String): RecoveryPreview = mapErrors {
        raw.previewRecovery(code).toModel()
    }

    override suspend fun recoverSameServer(
        code: String,
        key: ByteArray,
        password: String,
        sealPassword: String,
        overrideFrom: Long?,
        revokeFingerprints: List<String>,
        directory: String,
        answer: AnswerQuestion,
    ): AccountTransitionResult = mapErrors {
        raw.recoverSameServer(
            code,
            key,
            password,
            sealPassword,
            overrideFrom,
            revokeFingerprints,
            directory,
            answer.toCore(),
        ).toModel()
    }

    override suspend fun recoverToNewServer(
        code: String,
        key: ByteArray,
        password: String,
        sealPassword: String,
        newAddress: String,
        overrideFrom: Long?,
        revokeFingerprints: List<String>,
        directory: String,
        answer: AnswerQuestion,
    ): AccountTransitionResult = mapErrors {
        raw.recoverToNewServer(
            code,
            key,
            password,
            sealPassword,
            newAddress,
            overrideFrom,
            revokeFingerprints,
            directory,
            answer.toCore(),
        ).toModel()
    }

    override suspend fun moveAccount(
        key: ByteArray,
        password: String,
        sealPassword: String,
        newAddress: String,
        directory: String,
        answer: AnswerQuestion,
    ): AccountTransitionResult = mapErrors {
        raw.moveAccount(key, password, sealPassword, newAddress, directory, answer.toCore()).toModel()
    }

    override suspend fun rotateAccountKey(
        key: ByteArray,
        password: String,
        sealPassword: String,
        newAccountPassword: String,
    ): ByteArray = mapErrors {
        raw.rotateAccountKey(key, password, sealPassword, newAccountPassword)
    }

    override suspend fun rotateRootSecret(): Long = mapErrors {
        raw.rotateRootSecret()
    }

    override suspend fun disconnect() = mapErrors { raw.disconnect() }

    override suspend fun signOut() = mapErrors { raw.signOut() }
}
