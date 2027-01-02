package net.nosial.socialapp.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.PortablePreview
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.platform.PickedFile
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.MIN_MASTER_PANE_WIDTH_DP
import net.nosial.socialapp.theme.MAX_MASTER_PANE_WIDTH_DP
import net.nosial.socialapp.theme.SocialColors
import kotlin.math.roundToInt

fun initialsOf(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "?"
    val head = if ('@' in trimmed) trimmed.substringBefore('@') else trimmed
    val clean = head.trimStart('#', '!', '+')
    val parts = clean.split(Regex("[\\s._-]+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return trimmed.take(1).uppercase()
    if (parts.size == 1) {
        val p = parts.first()
        return p.take(if (p.length >= 2) 2 else 1).uppercase()
    }
    return "${parts[0][0]}${parts[1][0]}".uppercase()
}

fun colorForKey(key: String): Color {
    val palette = listOf(
        Color(0xFF315A6A),
        Color(0xFF724369),
        Color(0xFF6A5030),
        Color(0xFF305A42),
        Color(0xFF3A3F6B),
        Color(0xFF6B3A2C),
    )
    var hash = 0
    for (ch in key) {
        hash = (hash * 31 + ch.code) and 0x7FFFFFFF
    }
    return palette[hash % palette.size]
}

fun senderColor(author: String): Color {
    val palette = listOf(
        Color(0xFF6DB7E8),
        Color(0xFFB79CF0),
        Color(0xFFDCBC62),
        Color(0xFFEA9477),
        Color(0xFF74CB9C),
    )
    var hash = 0
    for (ch in author) {
        hash = (hash * 31 + ch.code) and 0x7FFFFFFF
    }
    return palette[hash % palette.size]
}

fun formatBytes(bytes: Long): String {
    val clamped = bytes.coerceAtLeast(0L)
    val b = clamped.toDouble()
    if (b < 1024.0) return "$clamped B"
    if (b < 1024.0 * 1024.0) return "${((b / 1024.0) * 10.0).roundToInt() / 10.0} KB"
    if (b < 1024.0 * 1024.0 * 1024.0) {
        return "${((b / (1024.0 * 1024.0)) * 100.0).roundToInt() / 100.0} MB"
    }
    return "${((b / (1024.0 * 1024.0 * 1024.0)) * 100.0).roundToInt() / 100.0} GB"
}

fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0L) return ""
    val totalSecs = durationMs / 1000L
    val mins = totalSecs / 60L
    val secs = totalSecs % 60L
    return if (mins > 0) "${mins}:${secs.toString().padStart(2, '0')}" else "0:${secs.toString().padStart(2, '0')}"
}

@Composable
fun Avatar(
    name: String,
    size: Dp = 44.dp,
    isGroup: Boolean = false,
    isSelf: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAppUiSettings.current.accent
    val bg = if (isSelf) lerp(SocialColors.SurfaceBg, accent, 0.28f) else colorForKey(name)
    val fg = if (isSelf) lerp(accent, Color.White, 0.35f) else Color.White
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        if (isGroup) {
            Icon(
                imageVector = Icons.Outlined.Groups,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(size * 0.52f),
            )
        } else {
            Text(
                text = initialsOf(name),
                color = fg,
                fontSize = (size.value * 0.33f).sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun SearchPill(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .height(48.dp),
        shape = RoundedCornerShape(24.dp),
        color = SocialColors.PillBg,
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                leading()
            } else {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = SocialColors.TextMuted,
                    modifier = Modifier.padding(start = 14.dp, end = 8.dp).size(20.dp),
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = if (trailing == null && value.isEmpty()) 14.dp else 4.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = hint,
                        color = SocialColors.TextMuted,
                        fontSize = 14.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    textStyle = TextStyle(
                        color = SocialColors.TextPrimary,
                        fontSize = 14.5.sp,
                        fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear",
                        tint = SocialColors.TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (trailing != null) {
                Box(modifier = Modifier.padding(end = 6.dp)) {
                    trailing()
                }
            }
        }
    }
}

/** The field for a chat message or a comment: one line high, growing up to five. */
@Composable
internal fun ComposerField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
) {
    val style = MaterialTheme.typography.bodyLarge.copy(color = SocialColors.TextPrimary, fontSize = 15.sp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        readOnly = readOnly,
        maxLines = 5,
        textStyle = style,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier,
        decorationBox = { field ->
            Box(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(SocialColors.BubbleOther)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) Text(hint, style = style, color = SocialColors.TextMuted, maxLines = 1)
                field()
            }
        },
    )
}

@Composable
internal fun SendButton(enabled: Boolean, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(
        enabled = enabled,
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary),
        modifier = modifier,
    ) {
        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = description)
    }
}

/** A vertical line along the start of a reply or quote, as high as what it belongs to. */
internal fun Modifier.startLine(color: Color, width: Dp): Modifier = drawBehind {
    drawRect(color, size = Size(width.toPx(), size.height))
}

@Composable
fun EmptyView(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize().padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SocialColors.TextMuted,
                modifier = Modifier.size(38.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                textAlign = TextAlign.Center,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = SocialColors.TextPrimary,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    textAlign = TextAlign.Center,
                    color = SocialColors.TextMuted,
                    fontSize = 13.5.sp,
                )
            }
            if (action != null) {
                Spacer(Modifier.height(16.dp))
                action()
            }
        }
    }
}

/** [runCatching] that lets cancellation through. */
internal inline fun <T> attempt(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e)
}

/** Asks for a file to open, reporting a failure through [onError]. */
internal suspend fun pickFile(title: String, onError: (String) -> Unit): PickedFile? =
    attempt { PlatformEnv.pickFile(title) }
        .onFailure { onError("Could not open the file: ${it.message ?: "unknown error"}") }
        .getOrNull()

/** Asks where to save [bytes], reporting a failure through [onError]. */
internal suspend fun saveFile(name: String, bytes: ByteArray, onError: (String) -> Unit): String? =
    attempt { PlatformEnv.saveFile(name, bytes) }
        .onFailure { onError("Could not save $name: ${it.message ?: "unknown error"}") }
        .getOrNull()

/**
 * Shared two-pane desktop split layout whose divider can be dragged horizontally
 * to resize the master pane consistently across all five tabs. Double-click the
 * divider to reset to the default 360 dp width. When not [wide], only one pane is
 * shown; both layouts share one tree, so a pane keeps its state when the width changes.
 */
@Composable
fun ResizableSplitPane(
    wide: Boolean,
    showDetail: Boolean,
    master: @Composable () -> Unit,
    detail: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiSettings = LocalAppUiSettings.current
    val density = LocalDensity.current

    DisposableEffect(wide, showDetail) {
        uiSettings.detailOpen = !wide && showDetail
        onDispose { uiSettings.detailOpen = false }
    }

    var maxMaster by remember { mutableFloatStateOf(MAX_MASTER_PANE_WIDTH_DP) }
    Row(
        modifier = modifier.fillMaxSize().onSizeChanged { size ->
            val width = with(density) { size.width.toDp().value }
            maxMaster = (width - 320f).coerceIn(MIN_MASTER_PANE_WIDTH_DP, MAX_MASTER_PANE_WIDTH_DP)
        },
    ) {
        if (wide || !showDetail) {
            val width = uiSettings.masterPaneWidthDp.coerceIn(MIN_MASTER_PANE_WIDTH_DP, maxMaster)
            Box(
                modifier = (if (wide) Modifier.width(width.dp) else Modifier.weight(1f))
                    .fillMaxHeight()
                    .testTag("split_pane_master"),
            ) {
                master()
            }
        }

        if (wide) {
            val interactionSource = remember { MutableInteractionSource() }
            val isHovered by interactionSource.collectIsHoveredAsState()
            var isDragging by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .fillMaxHeight()
                    .testTag("split_pane_handle")
                    .hoverable(interactionSource)
                    .pointerHoverIcon(PlatformEnv.horizontalResizePointer())
                    .pointerInput(maxMaster) {
                        detectHorizontalDragGestures(
                            onDragStart = { isDragging = true },
                            onDragEnd = { isDragging = false },
                            onDragCancel = { isDragging = false },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val deltaDp = with(density) { dragAmount.toDp().value }
                                uiSettings.resizeMasterPane(deltaDp, maxMaster)
                            },
                        )
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = { uiSettings.resetMasterPaneWidth() },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                val active = isHovered || isDragging
                Box(
                    modifier = Modifier
                        .width(if (active) 2.dp else 1.dp)
                        .fillMaxHeight()
                        .background(
                            if (active) uiSettings.accent.copy(alpha = 0.85f)
                            else SocialColors.Divider,
                        ),
                )
                if (active) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(36.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(uiSettings.accent),
                    )
                }
            }
        }

        if (wide || showDetail) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                detail()
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun PassphraseField(
    state: TextFieldState,
    label: String,
    enabled: Boolean = true,
    imeAction: ImeAction = ImeAction.Done,
    onDone: (() -> Unit)? = null,
) {
    var shown by remember { mutableStateOf(false) }
    OutlinedSecureTextField(
        state = state,
        label = { Text(label) },
        enabled = enabled,
        textObfuscationMode = if (shown) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
        trailingIcon = {
            IconButton(onClick = { shown = !shown }) {
                Icon(
                    if (shown) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = if (shown) "Hide" else "Show",
                )
            }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            autoCorrectEnabled = false,
            imeAction = imeAction,
        ),
        onKeyboardAction = { defaultAction ->
            if (onDone != null) onDone() else defaultAction()
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** A new passphrase and its confirmation. Check [matches] before using it. */
@Composable
internal fun NewPassphraseFields(
    state: TextFieldState,
    confirmation: TextFieldState,
    label: String,
    confirmLabel: String = "Confirm passphrase",
    enabled: Boolean = true,
    onDone: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PassphraseField(state, label, enabled, imeAction = ImeAction.Next)
        PassphraseField(confirmation, confirmLabel, enabled, onDone = onDone)
        if (confirmation.text.isNotEmpty() && !confirmation.matches(state)) {
            Text("The two don’t match.", color = SocialColors.Danger, fontSize = 13.sp)
        }
    }
}

internal fun TextFieldState.matches(other: TextFieldState): Boolean = text.toString() == other.text.toString()

/** With [confirmFieldLabel], what is typed has to be typed twice. */
@Composable
fun TextPromptDialog(
    title: String,
    label: String,
    message: String? = null,
    confirmFieldLabel: String? = null,
    minLength: Int = 0,
    hint: String = "",
    initial: String = "",
    confirmLabel: String = "Save",
    dismissLabel: String = "Cancel",
    obscure: Boolean = false,
    singleLine: Boolean = true,
    busy: Boolean = false,
    error: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val state = remember(initial, obscure) { TextFieldState(initial) }
    val confirmation = remember(initial, obscure) { TextFieldState() }
    fun ready() = !busy && state.text.length >= minLength && (confirmFieldLabel == null || confirmation.matches(state))
    fun submit() {
        if (ready()) onConfirm(state.text.toString())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (message != null) {
                    Text(message, color = SocialColors.TextMuted, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                }
                if (confirmFieldLabel != null) {
                    NewPassphraseFields(state, confirmation, label, confirmFieldLabel, enabled = !busy, onDone = ::submit)
                } else if (obscure) {
                    PassphraseField(state, label, enabled = !busy, onDone = ::submit)
                } else {
                    OutlinedTextField(
                        state = state,
                        label = { Text(label) },
                        enabled = !busy,
                        placeholder = if (hint.isNotEmpty()) ({ Text(hint) }) else null,
                        lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
                        keyboardOptions = KeyboardOptions(imeAction = if (singleLine) ImeAction.Done else ImeAction.Default),
                        onKeyboardAction = { submit() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = SocialColors.Danger, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(enabled = ready(), onClick = ::submit) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(dismissLabel)
            }
        },
    )
}

@Composable
fun PortablePreviewDialog(
    preview: PortablePreview,
    onDismiss: () -> Unit,
) {
    val badgeColor = if (preview.verified) SocialColors.Verified else SocialColors.Danger
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (preview.verified) Icons.Outlined.VerifiedUser else Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = preview.title.ifBlank { "Socialbox ${preview.kind}" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeColor.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = "${preview.kind.uppercase()} · ${preview.status}",
                        color = badgeColor,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                if (preview.summary.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(preview.summary, color = SocialColors.TextMuted, fontSize = 13.sp)
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = SocialColors.Divider)
                SelectionContainer {
                    Text(
                        text = preview.body.ifBlank { "(Empty content)" },
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
fun PortableFileInspectorHost(
    pendingBytes: ByteArray?,
    account: SocialAccount?,
    backend: SocialBackend,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<PortablePreview?>(null) }
    var askPassphrase by remember { mutableStateOf(false) }
    var opening by remember { mutableStateOf<Job?>(null) }
    var checking by remember { mutableStateOf(false) }
    var passphraseError by remember { mutableStateOf<String?>(null) }

    suspend fun open(bytes: ByteArray, passphrase: String) =
        if (account != null) account.backups.verifyPortableFile(bytes, passphrase)
        else withContext(Dispatchers.Default) { backend.inspectPortableFile(bytes, passphrase) }

    LaunchedEffect(pendingBytes) {
        opening?.cancel()
        checking = false
        preview = null
        askPassphrase = false
        passphraseError = null
        if (pendingBytes == null) return@LaunchedEffect
        attempt { open(pendingBytes, "") }
            .onSuccess { preview = it }
            .onFailure { askPassphrase = true }
    }

    if (askPassphrase && pendingBytes != null) {
        TextPromptDialog(
            title = "File passphrase",
            label = "Passphrase (if encrypted)",
            obscure = true,
            confirmLabel = "Open",
            busy = checking,
            error = passphraseError,
            onDismiss = {
                opening?.cancel()
                checking = false
                askPassphrase = false
                onDone()
            },
            onConfirm = { passphrase ->
                passphraseError = null
                checking = true
                opening = scope.launch {
                    attempt { open(pendingBytes, passphrase) }
                        .onSuccess {
                            askPassphrase = false
                            preview = it
                        }
                        .onFailure { e ->
                            passphraseError = "Could not open this file: ${e.message ?: "invalid format"}"
                        }
                    checking = false
                }
            },
        )
    }

    preview?.let { item ->
        PortablePreviewDialog(
            preview = item,
            onDismiss = {
                preview = null
                onDone()
            },
        )
    }
}

@Composable
fun SectionTabRow(
    tabs: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAppUiSettings.current.accent
    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().height(42.dp)) {
            for (tab in tabs) {
                val active = tab == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(tab) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tab,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (active) MaterialTheme.colorScheme.primary else SocialColors.TextMuted,
                    )
                    if (active) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(accent),
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = SocialColors.Divider)
    }
}
