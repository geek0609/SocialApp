package net.nosial.socialapp.model

import uniffi.socialapp_core.CoreException
import uniffi.socialapp_core.Questions
import uniffi.socialapp_core.ConnectionPrefs as CoreConnectionPrefs

internal inline fun <T> mapErrors(block: () -> T): T = try {
    block()
} catch (e: CoreException.Failed) {
    val clean = e.reason.ifBlank { "Operation failed" }
    throw IllegalStateException(clean, e)
}

internal fun uniffi.socialapp_core.MarkupEntry.toFlat(): FlatMarkupEntry = FlatMarkupEntry(
    id = id,
    parentId = parentId,
    tag = tag,
    text = text,
    attrs = attrs.map { MarkupAttr(it.key, it.value) },
)

internal fun List<uniffi.socialapp_core.MarkupEntry>.toMarkupNodes(): List<MarkupNode> =
    buildMarkupTree(map { it.toFlat() })

internal fun uniffi.socialapp_core.ChatAttachment.toModel(): ChatAttachment = ChatAttachment(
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

internal fun uniffi.socialapp_core.Conversation.toModel(): Conversation = Conversation(
    id = id,
    peer = peer,
    title = title,
    isGroup = isGroup,
    state = state,
)

internal fun uniffi.socialapp_core.ChatMessage.toModel(): ChatMessage = ChatMessage(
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

internal fun uniffi.socialapp_core.SpaceSummary.toModel(): SpaceSummary = SpaceSummary(
    address = address,
    title = title,
    description = description,
    count = count,
    isGroup = isGroup,
)

internal fun uniffi.socialapp_core.SpaceDetails.toModel(): SpaceDetails = SpaceDetails(
    address = address,
    title = title,
    description = description,
    owner = owner,
    membersCount = membersCount,
    members = members,
)

internal fun uniffi.socialapp_core.SpaceRoleInfo.toModel(): SpaceRoleInfo = SpaceRoleInfo(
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

internal fun uniffi.socialapp_core.ContactItem.toModel(): ContactItem = ContactItem(
    address = address,
    displayName = displayName,
    notes = notes,
    trust = trust,
    verified = verified,
    blocked = blocked,
)

internal fun uniffi.socialapp_core.MailSummary.toModel(): MailSummary = MailSummary(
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

internal fun uniffi.socialapp_core.FileItem.toModel(): FileItem = FileItem(
    id = id,
    host = host,
    name = name,
    size = size,
    contentType = contentType,
    starred = starred,
    trashed = trashed,
    folderId = folderId,
)

internal fun uniffi.socialapp_core.FolderItem.toModel(): FolderItem = FolderItem(
    id = id,
    name = name,
    parentId = parentId,
    created = created,
    modified = modified,
)

internal fun uniffi.socialapp_core.TransferProgressItem.toModel(): TransferProgressItem = TransferProgressItem(
    id = id,
    name = name,
    upload = upload,
    done = done,
    total = total,
)

internal fun uniffi.socialapp_core.FileGrantItem.toModel(): FileGrantItem = FileGrantItem(
    grantee = grantee,
    created = created,
    expires = expires,
)

internal fun uniffi.socialapp_core.FileReconciliationItem.toModel(): FileReconciliationItem = FileReconciliationItem(
    missingCount = missingCount.toInt(),
    unnamedCount = unnamedCount.toInt(),
    missingIds = missingIds,
    unnamedIds = unnamedIds,
)

internal fun uniffi.socialapp_core.LocalCacheInfo.toModel(): LocalCacheInfo = LocalCacheInfo(
    bytes = bytes.toLong(),
    limitBytes = limitBytes.toLong(),
    files = files.toInt(),
)

internal fun uniffi.socialapp_core.MailDetail.toModel(): MailDetail = MailDetail(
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

internal fun uniffi.socialapp_core.BoardPost.toModel(): BoardPost = BoardPost(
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

internal fun uniffi.socialapp_core.BotSummary.toModel(): BotSummary = BotSummary(
    address = address,
    created = created,
    commands = commands,
)

internal fun uniffi.socialapp_core.BotDetail.toModel(): BotDetail = BotDetail(
    address = address,
    created = created,
    enabledFeatures = enabledFeatures,
    allowedFeatures = allowedFeatures,
    commands = commands.map { BotCommandItem(it.command, it.description) },
    keyFingerprints = keyFingerprints,
    rawKeys = rawKeys,
)

internal fun uniffi.socialapp_core.AccountProfile.toModel(): AccountProfile = AccountProfile(
    address = address,
    domain = domain,
    totalSent = totalSent.toLong(),
    totalReceived = totalReceived.toLong(),
    parts = parts.map { TrafficPart(it.domain, it.transport, it.sent.toLong(), it.received.toLong()) },
)

internal fun uniffi.socialapp_core.PortablePreview.toModel(): PortablePreview = PortablePreview(
    kind = kind,
    verified = verified,
    status = status,
    title = title,
    summary = summary,
    body = body,
)

internal fun ConnectionPrefs.toCore(): CoreConnectionPrefs = CoreConnectionPrefs(
    transport = transport,
    timeoutSecs = timeoutSecs.coerceAtLeast(0).toUInt(),
    proxyRemote = proxyRemote,
    dnsServer = dnsServer,
)

internal fun uniffi.socialapp_core.ServerProbeInfo.toModel(): ServerProbeInfo = ServerProbeInfo(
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

internal fun uniffi.socialapp_core.ServerDetails.toModel(): ServerDetails = ServerDetails(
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

internal fun uniffi.socialapp_core.ServerDoc.toModel(): ServerDoc = ServerDoc(
    kind = kind,
    title = title,
    contentType = contentType,
    content = content,
    updated = updated,
)

internal fun uniffi.socialapp_core.StorageUsage.toModel(): StorageUsage = StorageUsage(
    scope = scope,
    bytes = bytes,
    bytesLimit = bytesLimit,
    items = items,
    itemsLimit = itemsLimit,
)

internal fun uniffi.socialapp_core.AccountDelta.toModel(): AccountDelta = AccountDelta(
    seq = seq.toLong(),
    kind = kind,
    stream = stream,
    cursor = cursor,
    reset = reset,
)

internal fun uniffi.socialapp_core.OutboxItem.toModel(): OutboxItem = OutboxItem(
    id = id,
    domain = domain,
    method = method,
    created = created,
)

internal fun uniffi.socialapp_core.SyncStatus.toModel(): SyncStatus = SyncStatus(
    connected = connected,
    historyUnlocked = historyUnlocked,
    lastSyncedMs = lastSyncedMs,
    pendingOutbox = pendingOutbox.toInt(),
    directGapDays = directGapDays.toInt(),
    retainedMailCount = retainedMailCount.toInt(),
)

internal fun uniffi.socialapp_core.NotificationActionItem.toModel(): NotificationActionItem = NotificationActionItem(
    id = id,
    label = label,
    style = style,
    kind = kind,
    command = command,
)

internal fun uniffi.socialapp_core.NotificationItem.toModel(): NotificationItem = NotificationItem(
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

internal fun uniffi.socialapp_core.NotificationStackItem.toModel(): NotificationStackItem = NotificationStackItem(
    key = key,
    sender = sender,
    threadId = threadId,
    muted = muted,
    unreadCount = unreadCount.toInt(),
    latestTime = latestTime,
    entries = entries.map { it.toModel() },
)

internal fun uniffi.socialapp_core.PendingLinkInspection.toModel(): PendingLinkInspection = PendingLinkInspection(
    code = code,
    domain = domain,
    safetyCode = safetyCode,
    identityFingerprint = identityFingerprint,
)

internal fun uniffi.socialapp_core.RecoveryPreview.toModel(): RecoveryPreview = RecoveryPreview(
    address = address,
    origin = origin,
    currentSeq = currentSeq,
    replacedAt = replacedAt,
    undoable = undoable.map { UndoableChangeItem(it.seq, it.kind, it.address, it.time) },
    activeSessions = activeSessions.map { DeviceInfo(it.fingerprint, it.added, it.current) },
)

internal fun uniffi.socialapp_core.AccountTransitionResult.toModel(): AccountTransitionResult = AccountTransitionResult(
    account = UniffiSocialAccount(account),
    identityKey = identityKey,
    newAddress = newAddress,
    reconciledContacts = reconciledContacts.toInt(),
    reconciledSessions = reconciledSessions.toInt(),
)

internal fun AnswerQuestion.toCore(): Questions = object : Questions {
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
