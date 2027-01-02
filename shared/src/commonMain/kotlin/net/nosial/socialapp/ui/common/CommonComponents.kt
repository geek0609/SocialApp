package net.nosial.socialapp.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors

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
private fun rememberSyncedTextFieldState(
    value: String,
    onValueChange: (String) -> Unit,
): Pair<TextFieldState, (String) -> Unit> {
    val textState = rememberTextFieldState(initialText = value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    var lastSynced by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (value != lastSynced) {
            lastSynced = value
            if (textState.text.toString() != value) {
                textState.setTextAndPlaceCursorAtEnd(value)
            }
        }
    }
    LaunchedEffect(textState) {
        snapshotFlow { textState.text.toString() }.collect { current ->
            if (current != lastSynced) {
                lastSynced = current
                currentOnValueChange(current)
            }
        }
    }
    return textState to { next ->
        lastSynced = next
        if (next.isEmpty()) textState.clearText() else textState.setTextAndPlaceCursorAtEnd(next)
        currentOnValueChange(next)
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
    val (textState, resetText) = rememberSyncedTextFieldState(value, onValueChange)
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
                if (textState.text.isEmpty()) {
                    Text(
                        text = hint,
                        color = SocialColors.TextMuted,
                        fontSize = 14.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    state = textState,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    textStyle = TextStyle(
                        color = SocialColors.TextPrimary,
                        fontSize = 14.5.sp,
                        fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (textState.text.isNotEmpty()) {
                IconButton(
                    onClick = { resetText("") },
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
    val (textState, _) = rememberSyncedTextFieldState(value, onValueChange)
    BasicTextField(
        state = textState,
        readOnly = readOnly,
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
        textStyle = style,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier,
        decorator = { field ->
            Box(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(SocialColors.BubbleOther)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (textState.text.isEmpty()) Text(hint, style = style, color = SocialColors.TextMuted, maxLines = 1)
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

@OptIn(ExperimentalMaterial3Api::class)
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
