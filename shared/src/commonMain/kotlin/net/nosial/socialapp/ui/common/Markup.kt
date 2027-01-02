package net.nosial.socialapp.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.model.MarkupNode
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors

private val BLOCK_TAGS = setOf(
    "p", "h1", "h2", "h3", "blockquote", "pre", "ul", "ol", "hr", "table", "details", "progress", "location", "img",
)

private fun markupAccentColor(name: String?): Color? = when (name?.lowercase()) {
    "red", "crimson" -> SocialColors.Danger
    "orange" -> SocialColors.MarkupOrange
    "yellow", "amber" -> SocialColors.MarkupYellow
    "green" -> SocialColors.Verified
    "teal", "cyan" -> SocialColors.MarkupTeal
    "blue" -> SocialColors.MarkupBlue
    "purple", "violet" -> SocialColors.MarkupPurple
    "pink", "magenta" -> SocialColors.MarkupPink
    "gray", "grey", "muted" -> SocialColors.TextMuted
    else -> null
}

@Composable
fun MarkupView(
    nodes: List<MarkupNode>,
    fallbackText: String = "",
    fontSize: TextUnit = 15.sp,
    onLinkClick: ((String) -> Unit)? = null,
    onButtonClick: ((String) -> Unit)? = null,
    inlineImageLoader: (suspend (String) -> ImageBitmap?)? = null,
    modifier: Modifier = Modifier,
) {
    if (nodes.isEmpty()) {
        if (fallbackText.isNotEmpty()) {
            SelectionContainer(modifier = modifier) {
                Text(
                    text = fallbackText,
                    fontSize = fontSize,
                    lineHeight = (fontSize.value * 1.4f).sp,
                    color = SocialColors.TextPrimary,
                )
            }
        }
        return
    }

    SelectionContainer(modifier = modifier) {
        MarkupBlockList(
            nodes = nodes,
            fontSize = fontSize,
            onLinkClick = onLinkClick,
            onButtonClick = onButtonClick,
            inlineImageLoader = inlineImageLoader,
        )
    }
}

@Composable
private fun MarkupBlockList(
    nodes: List<MarkupNode>,
    fontSize: TextUnit,
    onLinkClick: ((String) -> Unit)?,
    onButtonClick: ((String) -> Unit)?,
    inlineImageLoader: (suspend (String) -> ImageBitmap?)?,
) {
    val groups = remember(nodes) { splitInlineAndBlocks(nodes) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (group in groups) {
            when (group) {
                is NodeGroup.Inline -> {
                    InlineMarkupParagraph(
                        nodes = group.nodes,
                        fontSize = fontSize,
                        onLinkClick = onLinkClick,
                        onButtonClick = onButtonClick,
                    )
                }
                is NodeGroup.Block -> {
                    BlockMarkupElement(
                        node = group.node,
                        fontSize = fontSize,
                        onLinkClick = onLinkClick,
                        onButtonClick = onButtonClick,
                        inlineImageLoader = inlineImageLoader,
                    )
                }
            }
        }
    }
}

private sealed interface NodeGroup {
    data class Inline(val nodes: List<MarkupNode>) : NodeGroup

    data class Block(val node: MarkupNode) : NodeGroup
}

private fun splitInlineAndBlocks(nodes: List<MarkupNode>): List<NodeGroup> {
    val out = ArrayList<NodeGroup>()
    val buf = ArrayList<MarkupNode>()

    fun flush() {
        if (buf.isNotEmpty()) {
            val hasVisible = buf.any { !it.isText || it.text.isNotBlank() }
            if (hasVisible) {
                out.add(NodeGroup.Inline(buf.toList()))
            }
            buf.clear()
        }
    }
    for (n in nodes) {
        if (!n.isText && n.tag in BLOCK_TAGS) {
            flush()
            out.add(NodeGroup.Block(n))
        } else {
            buf.add(n)
        }
    }
    flush()
    return out
}

@Composable
private fun InlineMarkupParagraph(
    nodes: List<MarkupNode>,
    fontSize: TextUnit,
    fontWeight: FontWeight = FontWeight.Normal,
    color: Color = SocialColors.TextPrimary,
    onLinkClick: ((String) -> Unit)?,
    onButtonClick: ((String) -> Unit)? = null,
) {
    var revealSpoilers by remember(nodes) { mutableStateOf(false) }
    val hasSpoiler = remember(nodes) { containsTag(nodes, "spoiler") }
    val primary = MaterialTheme.colorScheme.primary

    val annotated = remember(nodes, revealSpoilers, primary, color, fontWeight, onLinkClick, onButtonClick) {
        buildAnnotatedString {
            appendInlineNodes(
                nodes = nodes,
                primary = primary,
                revealSpoilers = revealSpoilers,
                inHiddenSpoiler = false,
                onLinkClick = onLinkClick,
                onButtonClick = onButtonClick,
            )
        }
    }

    if (annotated.text.isEmpty()) return

    val mod = if (hasSpoiler && !revealSpoilers) {
        Modifier.clickable { revealSpoilers = true }
    } else {
        Modifier
    }

    Text(
        text = annotated,
        fontSize = fontSize,
        fontWeight = fontWeight,
        lineHeight = (fontSize.value * 1.4f).sp,
        color = color,
        modifier = mod,
    )
}

private fun containsTag(nodes: List<MarkupNode>, tag: String): Boolean {
    for (n in nodes) {
        if (n.tag == tag || containsTag(n.children, tag)) return true
    }
    return false
}

private val HIDDEN_SPOILER_COLOR = SocialColors.SpoilerHidden

internal fun buildInlineMarkupString(
    nodes: List<MarkupNode>,
    primary: Color,
    revealSpoilers: Boolean,
    onLinkClick: ((String) -> Unit)? = null,
    onButtonClick: ((String) -> Unit)? = null,
): AnnotatedString = buildAnnotatedString {
    appendInlineNodes(
        nodes = nodes,
        primary = primary,
        revealSpoilers = revealSpoilers,
        inHiddenSpoiler = false,
        onLinkClick = onLinkClick,
        onButtonClick = onButtonClick,
    )
}

private fun AnnotatedString.Builder.appendInlineNodes(
    nodes: List<MarkupNode>,
    primary: Color,
    revealSpoilers: Boolean,
    inHiddenSpoiler: Boolean,
    onLinkClick: ((String) -> Unit)?,
    onButtonClick: ((String) -> Unit)?,
) {
    for (node in nodes) {
        appendInlineNode(node, primary, revealSpoilers, inHiddenSpoiler, onLinkClick, onButtonClick)
    }
}

private fun AnnotatedString.Builder.appendInlineNode(
    node: MarkupNode,
    primary: Color,
    revealSpoilers: Boolean,
    inHiddenSpoiler: Boolean,
    onLinkClick: ((String) -> Unit)?,
    onButtonClick: ((String) -> Unit)?,
) {
    if (node.isText) {
        append(node.text)
        return
    }
    val explicitColor = if (inHiddenSpoiler) HIDDEN_SPOILER_COLOR else markupAccentColor(node.attr("color"))
    when (node.tag) {
        "br" -> append("\n")
        "b", "i", "u", "s", "span" -> appendFormattedInline(
            node,
            explicitColor,
            primary,
            revealSpoilers,
            inHiddenSpoiler,
            onLinkClick,
            onButtonClick,
        )
        "code" -> withStyle(
            SpanStyle(
                fontFamily = FontFamily.Monospace,
                background = if (inHiddenSpoiler) HIDDEN_SPOILER_COLOR else SocialColors.CodeBg,
                color = if (inHiddenSpoiler) HIDDEN_SPOILER_COLOR else (explicitColor ?: SocialColors.CodeText),
            ),
        ) {
            append(" ")
            appendInlineNodes(node.children, primary, revealSpoilers, inHiddenSpoiler, onLinkClick, onButtonClick)
            append(" ")
        }
        "command" -> withStyle(
            SpanStyle(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                color = if (inHiddenSpoiler) HIDDEN_SPOILER_COLOR else primary,
                background = if (inHiddenSpoiler) HIDDEN_SPOILER_COLOR else primary.copy(alpha = 0.14f),
            ),
        ) {
            appendInlineNodes(node.children, primary, revealSpoilers, inHiddenSpoiler, onLinkClick, onButtonClick)
        }
        "spoiler" -> {
            val hide = !revealSpoilers || inHiddenSpoiler
            val style = if (!hide) {
                SpanStyle(background = SocialColors.SpoilerRevealedBg)
            } else {
                SpanStyle(color = HIDDEN_SPOILER_COLOR, background = HIDDEN_SPOILER_COLOR)
            }
            withStyle(style) {
                appendInlineNodes(node.children, primary, revealSpoilers, hide, onLinkClick, onButtonClick)
            }
        }
        "a" -> appendInlineLink(node, primary, revealSpoilers, inHiddenSpoiler, onLinkClick, onButtonClick)
        "time" -> appendInlineTime(node, inHiddenSpoiler)
        "button" -> appendInlineButton(node, explicitColor, primary, revealSpoilers, inHiddenSpoiler, onLinkClick, onButtonClick)
        "img" -> {
            val alt = node.attr("alt").orEmpty().trim()
            append(if (alt.isNotEmpty()) "[Image: $alt]" else "[Image]")
        }
        else -> appendInlineNodes(node.children, primary, revealSpoilers, inHiddenSpoiler, onLinkClick, onButtonClick)
    }
}

private fun AnnotatedString.Builder.appendFormattedInline(
    node: MarkupNode,
    explicitColor: Color?,
    primary: Color,
    revealSpoilers: Boolean,
    inHiddenSpoiler: Boolean,
    onLinkClick: ((String) -> Unit)?,
    onButtonClick: ((String) -> Unit)?,
) {
    val style = when (node.tag) {
        "b" -> SpanStyle(fontWeight = FontWeight.Bold, color = explicitColor ?: Color.Unspecified)
        "i" -> SpanStyle(fontStyle = FontStyle.Italic, color = explicitColor ?: Color.Unspecified)
        "u" -> SpanStyle(textDecoration = TextDecoration.Underline, color = explicitColor ?: Color.Unspecified)
        "s" -> SpanStyle(textDecoration = TextDecoration.LineThrough, color = explicitColor ?: Color.Unspecified)
        "span" -> explicitColor?.let { SpanStyle(color = it) }
        else -> null
    }
    if (style != null) {
        withStyle(style) {
            appendInlineNodes(node.children, primary, revealSpoilers, inHiddenSpoiler, onLinkClick, onButtonClick)
        }
    } else {
        appendInlineNodes(node.children, primary, revealSpoilers, inHiddenSpoiler, onLinkClick, onButtonClick)
    }
}

private fun AnnotatedString.Builder.appendInlineLink(
    node: MarkupNode,
    primary: Color,
    revealSpoilers: Boolean,
    inHiddenSpoiler: Boolean,
    onLinkClick: ((String) -> Unit)?,
    onButtonClick: ((String) -> Unit)?,
) {
    val href = node.attr("href")
    if (!href.isNullOrBlank() && !inHiddenSpoiler) {
        val linkStyle = TextLinkStyles(
            style = SpanStyle(
                color = primary,
                textDecoration = TextDecoration.Underline,
            ),
        )
        withLink(
            LinkAnnotation.Clickable(
                tag = href,
                styles = linkStyle,
                linkInteractionListener = { onLinkClick?.invoke(href) },
            ),
        ) {
            appendInlineNodes(node.children, primary, revealSpoilers, false, onLinkClick, onButtonClick)
        }
    } else {
        appendInlineNodes(node.children, primary, revealSpoilers, inHiddenSpoiler, onLinkClick, onButtonClick)
    }
}

private fun AnnotatedString.Builder.appendInlineTime(node: MarkupNode, inHiddenSpoiler: Boolean) {
    val millis = node.attr("value")?.toLongOrNull() ?: 0L
    val formatted = PlatformEnv.formatMarkupTime(millis, node.attr("style"))
    withStyle(
        SpanStyle(
            background = if (inHiddenSpoiler) HIDDEN_SPOILER_COLOR else SocialColors.TimeChipBg,
            color = if (inHiddenSpoiler) HIDDEN_SPOILER_COLOR else SocialColors.TimeChipText,
            fontWeight = FontWeight.Medium,
        ),
    ) {
        append(" $formatted ")
    }
}

private fun AnnotatedString.Builder.appendInlineButton(
    node: MarkupNode,
    explicitColor: Color?,
    primary: Color,
    revealSpoilers: Boolean,
    inHiddenSpoiler: Boolean,
    onLinkClick: ((String) -> Unit)?,
    onButtonClick: ((String) -> Unit)?,
) {
    val c = if (inHiddenSpoiler) HIDDEN_SPOILER_COLOR else (explicitColor ?: primary)
    val bg = if (inHiddenSpoiler) HIDDEN_SPOILER_COLOR else c.copy(alpha = 0.14f)
    val action = node.attr("action")
        ?: node.attr("name")
        ?: extractPlainText(node.children).trim()
    val buttonSpan = SpanStyle(
        color = c,
        fontWeight = FontWeight.Medium,
        background = bg,
    )
    if (!inHiddenSpoiler && onButtonClick != null && action.isNotBlank()) {
        withLink(
            LinkAnnotation.Clickable(
                tag = "button:$action",
                styles = TextLinkStyles(style = buttonSpan),
                linkInteractionListener = { onButtonClick(action) },
            ),
        ) {
            append(" [")
            appendInlineNodes(node.children, primary, revealSpoilers, false, onLinkClick, onButtonClick)
            append("] ")
        }
    } else {
        withStyle(buttonSpan) {
            append(" [")
            appendInlineNodes(node.children, primary, revealSpoilers, inHiddenSpoiler, onLinkClick, onButtonClick)
            append("] ")
        }
    }
}

@Composable
private fun BlockMarkupElement(
    node: MarkupNode,
    fontSize: TextUnit,
    onLinkClick: ((String) -> Unit)?,
    onButtonClick: ((String) -> Unit)?,
    inlineImageLoader: (suspend (String) -> ImageBitmap?)?,
) {
    val accent = LocalAppUiSettings.current.accent
    when (node.tag) {
        "p" -> MarkupBlockList(node.children, fontSize, onLinkClick, onButtonClick, inlineImageLoader)
        "h1" -> InlineMarkupParagraph(
            nodes = node.children,
            fontSize = (fontSize.value + 5f).sp,
            fontWeight = FontWeight.Bold,
            color = markupAccentColor(node.attr("color")) ?: SocialColors.TextPrimary,
            onLinkClick = onLinkClick,
            onButtonClick = onButtonClick,
        )
        "h2" -> InlineMarkupParagraph(
            nodes = node.children,
            fontSize = (fontSize.value + 3f).sp,
            fontWeight = FontWeight.SemiBold,
            color = markupAccentColor(node.attr("color")) ?: SocialColors.TextPrimary,
            onLinkClick = onLinkClick,
            onButtonClick = onButtonClick,
        )
        "h3" -> InlineMarkupParagraph(
            nodes = node.children,
            fontSize = (fontSize.value + 1.5f).sp,
            fontWeight = FontWeight.SemiBold,
            color = markupAccentColor(node.attr("color")) ?: SocialColors.TextPrimary,
            onLinkClick = onLinkClick,
            onButtonClick = onButtonClick,
        )
        "blockquote" -> {
            val barColor = markupAccentColor(node.attr("color")) ?: accent
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.05f)),
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(barColor),
                )
                Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    MarkupBlockList(node.children, fontSize, onLinkClick, onButtonClick, inlineImageLoader)
                }
            }
        }
        "pre" -> {
            val lang = node.attr("lang")
            val raw = extractPlainText(node.children)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SocialColors.MediaPlaceholderBg,
                border = BorderStroke(1.dp, SocialColors.Divider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    if (!lang.isNullOrBlank()) {
                        Text(
                            text = lang,
                            color = SocialColors.TextMuted,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        Text(
                            text = raw,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = SocialColors.CodeText,
                        )
                    }
                }
            }
        }
        "ul", "ol" -> {
            val ordered = node.tag == "ol"
            val start = node.attr("start")?.toIntOrNull() ?: 1
            val items = node.children.filter { it.tag == "li" }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                items.forEachIndexed { idx, li ->
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            text = if (ordered) "${start + idx}." else "•",
                            color = SocialColors.TextMuted,
                            fontSize = fontSize,
                            modifier = Modifier.width(if (ordered) 24.dp else 14.dp),
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            MarkupBlockList(li.children, fontSize, onLinkClick, onButtonClick, inlineImageLoader)
                        }
                    }
                }
            }
        }
        "hr" -> {
            val hrColor = markupAccentColor(node.attr("color")) ?: SocialColors.Divider
            HorizontalDivider(
                thickness = if (node.attr("style") == "bold") 2.dp else 1.dp,
                color = hrColor,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        "table" -> MarkupTable(node, fontSize, onLinkClick, onButtonClick, inlineImageLoader)
        "details" -> {
            var expanded by remember(node) { mutableStateOf(node.attr("open") != null) }
            val summary = node.children.firstOrNull { it.tag == "summary" }
            val body = node.children.filter { it.tag != "summary" }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.White.copy(alpha = 0.04f),
                border = BorderStroke(1.dp, SocialColors.Divider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expanded = !expanded }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = SocialColors.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (summary != null) {
                                InlineMarkupParagraph(
                                    nodes = summary.children,
                                    fontSize = fontSize,
                                    fontWeight = FontWeight.Medium,
                                    onLinkClick = onLinkClick,
                                    onButtonClick = onButtonClick,
                                )
                            } else {
                                Text("Details", fontSize = fontSize, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    if (expanded && body.isNotEmpty()) {
                        HorizontalDivider(color = SocialColors.Divider)
                        Box(modifier = Modifier.padding(10.dp)) {
                            MarkupBlockList(body, fontSize, onLinkClick, onButtonClick, inlineImageLoader)
                        }
                    }
                }
            }
        }
        "progress" -> {
            val value = node.attr("value")?.toFloatOrNull() ?: 0f
            val max = (node.attr("max")?.toFloatOrNull() ?: 100f).coerceAtLeast(1f)
            val ratio = (value / max).coerceIn(0f, 1f)
            val barColor = markupAccentColor(node.attr("color")) ?: accent
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                LinearProgressIndicator(
                    progress = { ratio },
                    color = barColor,
                    trackColor = SocialColors.CodeBg,
                    modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                )
                Text(
                    text = "${value.toLong()}/${max.toLong()}",
                    color = SocialColors.TextMuted,
                    fontSize = 12.sp,
                )
            }
        }
        "location" -> {
            val label = node.attr("label")
            val lat = node.attr("lat").orEmpty()
            val lon = node.attr("lon").orEmpty()
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SocialColors.LocationCardBg,
                border = BorderStroke(1.dp, SocialColors.Divider),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = markupAccentColor(node.attr("color")) ?: accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(
                            text = label?.takeIf { it.isNotBlank() } ?: "$lat, $lon",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        if (!label.isNullOrBlank()) {
                            Text("$lat, $lon", color = SocialColors.TextMuted, fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }
        "img" -> {
            val src = node.attr("src").orEmpty()
            val alt = node.attr("alt").orEmpty()
            var bitmap by remember(src) { mutableStateOf<ImageBitmap?>(null) }
            LaunchedEffect(src, inlineImageLoader) {
                if (src.isNotBlank() && inlineImageLoader != null) {
                    bitmap = inlineImageLoader(src)
                }
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = alt.ifBlank { "Image" },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .heightIn(max = 260.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
            } else {
                Text(
                    text = if (alt.isNotBlank()) "[Image: $alt]" else "[Image]",
                    color = SocialColors.TextMuted,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun MarkupTable(
    table: MarkupNode,
    fontSize: TextUnit,
    onLinkClick: ((String) -> Unit)?,
    onButtonClick: ((String) -> Unit)?,
    inlineImageLoader: (suspend (String) -> ImageBitmap?)?,
) {
    val rows = remember(table) { collectTableRows(table) }
    if (rows.isEmpty()) return
    val style = table.attr("style")
    val showBorder = style != "invisible"
    val borderColor = markupAccentColor(table.attr("color")) ?: SocialColors.Outline
    val maxCols = rows.maxOfOrNull { it.size } ?: 0
    if (maxCols == 0) return

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
    ) {
        Column(
            modifier = if (showBorder) {
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .border(1.dp, borderColor, RoundedCornerShape(6.dp))
            } else {
                Modifier
            },
        ) {
            rows.forEachIndexed { rowIdx, cells ->
                if (rowIdx > 0 && showBorder) {
                    HorizontalDivider(color = borderColor.copy(alpha = 0.6f))
                }
                val isHeaderRow = cells.all { it.tag == "th" }
                Row(
                    modifier = Modifier
                        .height(IntrinsicSize.Min)
                        .background(
                            if (isHeaderRow) {
                                Color.White.copy(alpha = 0.08f)
                            } else if (rowIdx % 2 == 1) {
                                Color.White.copy(alpha = 0.02f)
                            } else {
                                Color.Transparent
                            },
                        ),
                ) {
                    for (col in 0 until maxCols) {
                        if (col > 0 && showBorder && style != "simple") {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(borderColor.copy(alpha = 0.45f)),
                            )
                        }
                        val cell = cells.getOrNull(col)
                        Box(
                            modifier = Modifier
                                .widthIn(min = 36.dp, max = 200.dp)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (cell != null && cell.children.isNotEmpty()) {
                                if (cell.tag == "th") {
                                    InlineMarkupParagraph(
                                        nodes = cell.children,
                                        fontSize = (fontSize.value - 1f).sp,
                                        fontWeight = FontWeight.SemiBold,
                                        onLinkClick = onLinkClick,
                                        onButtonClick = onButtonClick,
                                    )
                                } else {
                                    MarkupBlockList(
                                        nodes = cell.children,
                                        fontSize = (fontSize.value - 1f).sp,
                                        onLinkClick = onLinkClick,
                                        onButtonClick = onButtonClick,
                                        inlineImageLoader = inlineImageLoader,
                                    )
                                }
                            } else {
                                Text(" ", fontSize = (fontSize.value - 1f).sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun collectTableRows(table: MarkupNode): List<List<MarkupNode>> {
    val rows = ArrayList<List<MarkupNode>>()

    fun walk(children: List<MarkupNode>) {
        for (child in children) {
            when (child.tag) {
                "thead", "tbody" -> walk(child.children)
                "tr" -> {
                    val cells = child.children.filter { it.tag == "th" || it.tag == "td" }
                    if (cells.isNotEmpty()) rows.add(cells)
                }
            }
        }
    }
    walk(table.children)
    return rows
}

private fun extractPlainText(nodes: List<MarkupNode>): String {
    val sb = StringBuilder()

    fun walk(list: List<MarkupNode>) {
        for (n in list) {
            if (n.isText) {
                sb.append(n.text)
            } else if (n.tag == "br") {
                sb.append('\n')
            } else {
                walk(n.children)
            }
        }
    }
    walk(nodes)
    return sb.toString()
}
