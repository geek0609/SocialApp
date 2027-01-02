package net.nosial.socialapp.ui.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Shortcut
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.model.ChatAttachment
import net.nosial.socialapp.model.ChatMessage
import net.nosial.socialapp.model.Conversation
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.MarkupView
import net.nosial.socialapp.ui.common.MediaCache
import net.nosial.socialapp.ui.common.senderColor
import net.nosial.socialapp.ui.common.startLine

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MessageBubbleRow(
    chat: Conversation,
    msg: ChatMessage,
    firstInGroup: Boolean,
    quoted: ChatMessage?,
    bubbleMe: Color,
    accent: Color,
    imageCache: MediaCache<ImageBitmap>,
    loadChatImage: suspend (String, String) -> ImageBitmap?,
    onOpenSheet: () -> Unit,
    onJumpToReply: (String) -> Unit = {},
    onReact: (String) -> Unit,
    onOpenImage: (ChatAttachment) -> Unit,
    onPlayVideo: (ChatAttachment) -> Unit,
    playingId: String?,
    onPlayAudio: (String) -> Unit,
    onSaveAttachment: (ChatAttachment) -> Unit,
    onStartDirect: (String) -> Unit,
    onCopyLink: (String) -> Unit,
    onPressButton: (String) -> Unit,
) {
    val alignment = if (msg.mine) Alignment.End else Alignment.Start
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (msg.mine) 44.dp else 0.dp, end = if (msg.mine) 0.dp else 44.dp),
        horizontalAlignment = alignment,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 540.dp),
            horizontalAlignment = alignment,
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (msg.mine) bubbleMe else SocialColors.BubbleOther,
                modifier = Modifier
                    .padding(top = if (firstInGroup) 8.dp else 2.dp, bottom = 2.dp)
                    .combinedClickable(
                        onClick = onOpenSheet,
                        onLongClick = onOpenSheet,
                    ),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (chat.isGroup && !msg.mine && firstInGroup) {
                        Text(
                            text = msg.author,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = senderColor(msg.author),
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }

                    if (msg.forwardAuthor.isNotBlank() || msg.forwardChat.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Shortcut,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Forwarded from ${msg.forwardAuthor.ifBlank { msg.forwardChat }}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    if (quoted != null) {
                        Row(
                            modifier = Modifier
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .clickable { onJumpToReply(quoted.id) }
                                .startLine(accent, 3.dp),
                        ) {
                            Column(modifier = Modifier.padding(start = 11.dp, end = 10.dp, top = 4.dp, bottom = 5.dp)) {
                                Text(
                                    text = quoted.author,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = quoted.previewSummary(),
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (msg.callSummary.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.07f),
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Call,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(msg.callSummary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    if (msg.attachments.isNotEmpty()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(
                                bottom = if (msg.body.isNotEmpty() || msg.text.isNotBlank()) 6.dp else 2.dp,
                            ),
                        ) {
                            for (att in msg.attachments) {
                                ChatAttachmentView(
                                    chatId = chat.id,
                                    attachment = att,
                                    imageCache = imageCache,
                                    loadImage = loadChatImage,
                                    onOpenImage = { onOpenImage(att) },
                                    onPlayVideo = { onPlayVideo(att) },
                                    playing = playingId == att.fileId,
                                    onPlayAudio = { onPlayAudio(att.fileId) },
                                    onDownload = { onSaveAttachment(att) },
                                    onStartDirect = onStartDirect,
                                    onCopyLink = onCopyLink,
                                )
                            }
                        }
                    }

                    if (msg.body.isNotEmpty() || msg.text.isNotBlank()) {
                        MarkupView(
                            nodes = msg.body,
                            fallbackText = msg.text,
                            fontSize = 15.sp,
                            onLinkClick = onCopyLink,
                            onButtonClick = onPressButton,
                            inlineImageLoader = { src ->
                                val fileUuid = src.substringAfterLast('/')
                                msg.attachments.firstOrNull { it.fileId.substringBefore('.') == fileUuid }
                                    ?.let { loadChatImage(chat.id, it.previewId.ifBlank { it.fileId }) }
                            },
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        if (msg.pinned) {
                            Icon(
                                imageVector = Icons.Outlined.PushPin,
                                contentDescription = "Pinned",
                                tint = SocialColors.TextMuted,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                        if (msg.edited) {
                            Text("edited", fontSize = 11.sp, color = SocialColors.TextMuted)
                        }
                        Text(
                            text = PlatformEnv.formatTimestamp(msg.time),
                            fontSize = 11.sp,
                            color = SocialColors.TimestampText,
                        )
                    }
                }
            }

            if (msg.reactions.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(bottom = 4.dp),
                ) {
                    for (r in msg.reactions) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SocialColors.ReactionChipBg,
                            modifier = Modifier.clickable { onReact(r.emoji) },
                        ) {
                            Text(
                                text = "${r.emoji} ${r.count}",
                                fontSize = 12.5.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
