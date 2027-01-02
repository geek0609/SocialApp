package net.nosial.socialapp.ui.files

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.model.FileItem
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.formatBytes

internal const val MAX_IMAGE_PREVIEW_BYTES = 16L * 1024L * 1024L
internal const val MAX_TEXT_PREVIEW_BYTES = 512L * 1024L

private val IMAGE_PREVIEW_EXTS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
private val TEXT_PREVIEW_EXTS = setOf(
    "txt", "md", "markdown", "json", "xml", "yaml", "yml", "toml",
    "csv", "log", "ini", "conf", "kt", "kts", "rs", "java", "py", "sh", "sql",
)

internal enum class DrivePreviewKind {
    Image,
    Text,
    Unsupported,
}

internal fun classifyDrivePreview(file: FileItem): DrivePreviewKind {
    val mime = file.contentType.lowercase()
    val ext = file.name.substringAfterLast('.', "").lowercase()
    return when {
        mime.startsWith("image/") || ext in IMAGE_PREVIEW_EXTS ->
            if (file.size <= MAX_IMAGE_PREVIEW_BYTES) DrivePreviewKind.Image else DrivePreviewKind.Unsupported
        mime.startsWith("text/") || mime == "application/json" || mime == "application/xml" || ext in TEXT_PREVIEW_EXTS ->
            if (file.size <= MAX_TEXT_PREVIEW_BYTES) DrivePreviewKind.Text else DrivePreviewKind.Unsupported
        else -> DrivePreviewKind.Unsupported
    }
}

internal sealed interface DrivePreviewContent {
    data object Loading : DrivePreviewContent

    data class ImageReady(val bitmap: ImageBitmap) : DrivePreviewContent

    data class TextReady(val text: String, val truncated: Boolean) : DrivePreviewContent

    data class Unavailable(val reason: String) : DrivePreviewContent
}

@Composable
internal fun DrivePreviewDialog(
    file: FileItem,
    content: DrivePreviewContent,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(file.name, maxLines = 2) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "${formatBytes(file.size)} · ${file.contentType.ifBlank { "file" }} · ${file.host}",
                    color = SocialColors.TextMuted,
                    fontSize = 12.sp,
                )
                when (content) {
                    DrivePreviewContent.Loading -> {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text("Loading preview…", color = SocialColors.TextMuted, fontSize = 13.sp)
                    }
                    is DrivePreviewContent.ImageReady -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SocialColors.MediaPlaceholderBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                bitmap = content.bitmap,
                                contentDescription = file.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                            )
                        }
                    }
                    is DrivePreviewContent.TextReady -> {
                        if (content.truncated) {
                            Text(
                                "Showing the first ${formatBytes(MAX_TEXT_PREVIEW_BYTES)} of this file.",
                                color = SocialColors.TextMuted,
                                fontSize = 11.5.sp,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 340.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(SocialColors.CodeBg)
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp),
                        ) {
                            SelectionContainer {
                                Text(
                                    text = content.text,
                                    color = SocialColors.CodeText,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                )
                            }
                        }
                    }
                    is DrivePreviewContent.Unavailable -> {
                        Text(content.reason, color = SocialColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Normal)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onDismiss()
                onDownload()
            }) { Text("Download") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
