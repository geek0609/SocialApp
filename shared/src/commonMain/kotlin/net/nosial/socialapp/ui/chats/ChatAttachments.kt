package net.nosial.socialapp.ui.chats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.ChatAttachment
import net.nosial.socialapp.model.Conversation
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.MediaCache
import net.nosial.socialapp.ui.common.formatBytes
import net.nosial.socialapp.ui.common.formatDuration

@Composable
internal fun ChatAttachmentView(
    chatId: String,
    attachment: ChatAttachment,
    imageCache: MediaCache<ImageBitmap>,
    loadImage: suspend (String, String) -> ImageBitmap?,
    onOpenImage: () -> Unit,
    onPlayVideo: () -> Unit,
    playing: Boolean,
    onPlayAudio: () -> Unit,
    onDownload: () -> Unit,
    onStartDirect: (String) -> Unit,
    onCopyLink: (String) -> Unit,
) {
    when (attachment.kind) {
        "image" -> ImageAttachmentTile(chatId, attachment, imageCache, loadImage, onOpenImage)
        "video" -> VideoAttachmentTile(chatId, attachment, imageCache, loadImage, onPlayVideo, onDownload)
        "audio", "voice" -> AudioAttachmentTile(attachment, playing, onPlayAudio, onDownload)
        "contact" -> ContactAttachmentTile(attachment, onStartDirect)
        "link" -> LinkAttachmentTile(attachment, onCopyLink)
        else -> FileAttachmentTile(attachment, onDownload)
    }
}

@Composable
private fun ImageAttachmentTile(
    chatId: String,
    attachment: ChatAttachment,
    imageCache: MediaCache<ImageBitmap>,
    loadImage: suspend (String, String) -> ImageBitmap?,
    onOpenImage: () -> Unit,
) {
    val targetId = attachment.previewId.ifBlank { attachment.fileId }
    val cacheKey = "$chatId:$targetId"
    var loaded by remember(cacheKey) { mutableStateOf(imageCache[cacheKey]) }
    val placeholder = remember(attachment.fileId, attachment.placeholder.size) {
        if (attachment.placeholder.isNotEmpty()) PlatformEnv.decodeImage(attachment.placeholder, BUBBLE_IMAGE_SIDE) else null
    }
    var loading by remember(cacheKey) { mutableStateOf(loaded == null) }

    LaunchedEffect(cacheKey) {
        loaded = loadImage(chatId, targetId)
        loading = false
    }

    val ratio = if (attachment.width > 0 && attachment.height > 0) {
        (attachment.width.toFloat() / attachment.height.toFloat()).coerceIn(0.6f, 2.2f)
    } else {
        1.4f
    }
    val displayBitmap = loaded ?: placeholder

    Box(
        modifier = Modifier
            .widthIn(min = 160.dp, max = 340.dp)
            .heightIn(max = 280.dp)
            .aspectRatio(ratio, matchHeightConstraintsFirst = false)
            .clip(RoundedCornerShape(10.dp))
            .background(SocialColors.MediaPlaceholderBg)
            .clickable(onClick = onOpenImage),
        contentAlignment = Alignment.Center,
    ) {
        if (displayBitmap != null) {
            Image(
                bitmap = displayBitmap,
                contentDescription = attachment.name.ifBlank { "Image" },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (loading) {
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(8.dp).size(20.dp),
                    strokeWidth = 2.dp,
                )
            }
        } else if (displayBitmap == null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(12.dp),
            ) {
                Icon(Icons.AutoMirrored.Outlined.InsertDriveFile, null, tint = SocialColors.TextMuted)
                Text(
                    text = attachment.name.ifBlank { "Image" },
                    fontSize = 12.sp,
                    color = SocialColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun VideoAttachmentTile(
    chatId: String,
    attachment: ChatAttachment,
    imageCache: MediaCache<ImageBitmap>,
    loadImage: suspend (String, String) -> ImageBitmap?,
    onPlayVideo: () -> Unit,
    onDownload: () -> Unit,
) {
    val previewId = attachment.previewId
    val cacheKey = "$chatId:$previewId"
    val placeholder = remember(attachment.fileId, attachment.placeholder.size) {
        if (attachment.placeholder.isNotEmpty()) PlatformEnv.decodeImage(attachment.placeholder, BUBBLE_IMAGE_SIDE) else null
    }
    var preview by remember(cacheKey) { mutableStateOf(imageCache[cacheKey]) }
    LaunchedEffect(cacheKey) {
        if (previewId.isNotBlank()) preview = loadImage(chatId, previewId)
    }
    val shown = preview ?: placeholder
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = SocialColors.AttachmentBg,
        border = BorderStroke(1.dp, SocialColors.Divider),
        modifier = Modifier.widthIn(min = 220.dp, max = 340.dp),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .background(SocialColors.VideoStageBg)
                    .clickable(onClick = onPlayVideo),
                contentAlignment = Alignment.Center,
            ) {
                if (shown != null) {
                    Image(
                        bitmap = shown,
                        contentDescription = attachment.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.65f)) {
                    Icon(
                        imageVector = Icons.Outlined.PlayArrow,
                        contentDescription = "Play video",
                        tint = Color.White,
                        modifier = Modifier.padding(10.dp).size(28.dp),
                    )
                }
                val dur = formatDuration(attachment.durationMs)
                if (dur.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                    ) {
                        Text(
                            dur,
                            fontSize = 11.sp,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        attachment.name.ifBlank { "Video" },
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(formatBytes(attachment.size), fontSize = 11.5.sp, color = SocialColors.TextMuted)
                }
                IconButton(onClick = onDownload, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Outlined.Download, contentDescription = "Save video", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun AudioAttachmentTile(
    attachment: ChatAttachment,
    playing: Boolean,
    onPlayAudio: () -> Unit,
    onDownload: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = SocialColors.AttachmentBg,
        border = BorderStroke(1.dp, SocialColors.Divider),
        modifier = Modifier.widthIn(min = 220.dp, max = 340.dp).clickable(onClick = onPlayAudio),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (playing) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                        contentDescription = if (playing) "Stop audio" else "Play audio",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (attachment.kind == "voice") "Voice message" else attachment.name.ifBlank { "Audio" },
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val dur = formatDuration(attachment.durationMs)
                val meta = listOfNotNull(
                    dur.takeIf { it.isNotEmpty() },
                    attachment.size.takeIf { it > 0 }?.let(::formatBytes),
                ).joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(meta, fontSize = 11.5.sp, color = SocialColors.TextMuted)
                }
            }
            IconButton(onClick = onDownload, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.Download, contentDescription = "Save audio", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ContactAttachmentTile(
    attachment: ChatAttachment,
    onStartDirect: (String) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = SocialColors.AttachmentBg,
        border = BorderStroke(1.dp, SocialColors.Divider),
        modifier = Modifier.widthIn(min = 210.dp, max = 340.dp),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(attachment.name, size = 34.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    attachment.name,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    attachment.subtitle,
                    fontSize = 12.sp,
                    color = SocialColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = { onStartDirect(attachment.subtitle) }) {
                Text("Chat")
            }
        }
    }
}

@Composable
private fun LinkAttachmentTile(
    attachment: ChatAttachment,
    onCopyLink: (String) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = SocialColors.AttachmentBg,
        border = BorderStroke(1.dp, SocialColors.Divider),
        modifier = Modifier
            .widthIn(min = 210.dp, max = 340.dp)
            .clickable { onCopyLink(attachment.subtitle) },
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Link, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    attachment.name,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    attachment.subtitle,
                    fontSize = 12.sp,
                    color = SocialColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FileAttachmentTile(
    attachment: ChatAttachment,
    onDownload: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = SocialColors.AttachmentBg,
        border = BorderStroke(1.dp, SocialColors.Divider),
        modifier = Modifier.widthIn(min = 220.dp, max = 340.dp).clickable(onClick = onDownload),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Outlined.InsertDriveFile, null, tint = SocialColors.TextMuted, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    attachment.name.ifBlank { "File" },
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatBytes(attachment.size)} · ${attachment.subtitle.ifBlank { "file" }}",
                    fontSize = 11.5.sp,
                    color = SocialColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDownload, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.Download, contentDescription = "Save file", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
internal fun ImageViewerDialog(
    chat: Conversation,
    attachment: ChatAttachment,
    imageCache: MediaCache<ImageBitmap>,
    loadBytes: suspend (String, String) -> ByteArray?,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val fullKey = "${chat.id}:${attachment.fileId}"
    val prevKey = "${chat.id}:${attachment.previewId}"
    var full by remember(fullKey) { mutableStateOf<ImageBitmap?>(null) }
    var loading by remember(fullKey) { mutableStateOf(true) }
    var tries by remember(fullKey) { mutableIntStateOf(0) }
    val bitmap = full ?: imageCache[fullKey] ?: imageCache[prevKey]

    LaunchedEffect(fullKey, tries) {
        loading = true
        full = loadBytes(chat.id, attachment.fileId)?.let {
            withContext(Dispatchers.Default) { PlatformEnv.decodeImage(it) }
        }
        loading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = SocialColors.MediaOverlayScrim,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(attachment.name.ifBlank { "Image" }, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        if (attachment.size > 0) {
                            Text(
                                text = buildString {
                                    append(formatBytes(attachment.size))
                                    if (attachment.width > 0 && attachment.height > 0) {
                                        append(" · ${attachment.width}×${attachment.height}")
                                    }
                                },
                                color = SocialColors.TextMuted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    IconButton(onClick = onSave) {
                        Icon(Icons.Outlined.Download, contentDescription = "Save")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close")
                    }
                }
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = attachment.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(12.dp),
                        )
                    }
                    if (loading) {
                        CircularProgressIndicator()
                    } else if (full == null) {
                        Surface(shape = RoundedCornerShape(12.dp), color = Color.Black.copy(alpha = 0.7f)) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(16.dp),
                            ) {
                                Text("Could not load the full image")
                                TextButton(onClick = { tries += 1 }) { Text("Retry") }
                            }
                        }
                    }
                }
            }
        }
    }
}
