package net.nosial.socialapp.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.resources.Res
import net.nosial.socialapp.resources.ibm_plex_sans
import org.jetbrains.compose.resources.Font

object SocialColors {
    val SurfaceBg = Color(0xFF0A0A0A)
    val BarBg = Color(0xFF121212)
    val CardBg = Color(0xFF1A1A1A)
    val PillBg = Color(0xFF1C1C1C)
    val BubbleOther = Color(0xFF212121)
    val BubbleMeBase = Color(0xFF141014)
    val AttachmentBg = Color(0xFF161616)
    val MediaPlaceholderBg = Color(0xFF141414)
    val VideoStageBg = Color(0xFF101010)
    val ReactionChipBg = Color(0xFF242424)
    val VotePillBg = Color(0xFF1F1F1F)
    val MediaOverlayScrim = Color(0xEE0A0A0A)
    val SurfaceContainerHigh = Color(0xFF222222)
    val SurfaceContainerHighest = Color(0xFF2A2A2A)
    val Divider = Color(0xFF262626)
    val Outline = Color(0xFF3A3A3A)
    val ThreadGuideLine = Color(0xFF383838)
    val TextPrimary = Color(0xFFF2F2F2)
    val TextSecondary = Color(0xFFBDBDBD)
    val TimestampText = Color(0xFFB5B5B5)
    val TextMuted = Color(0xFFA0A0A0)
    val Verified = Color(0xFF4ADE80)
    val Danger = Color(0xFFFF7B7B)

    val CodeBg = Color(0xFF2B2B2B)
    val CodeText = Color(0xFFE6E6E6)
    val SpoilerHidden = Color(0xFF3A3A3A)
    val SpoilerRevealedBg = Color(0xFF2E2E2E)
    val TimeChipBg = Color(0xFF2A2A2A)
    val TimeChipText = Color(0xFFDCDCDC)
    val LocationCardBg = Color(0xFF181818)

    val PinkAccent = Color(0xFFD6409F)
    val RedAccent = Color(0xFFD93D42)
    val BlueAccent = Color(0xFF3B82F6)
    val TealAccent = Color(0xFF14B8A6)
    val AmberAccent = Color(0xFFEAB308)

    val AccentPalette: List<Pair<String, Color>> = listOf(
        "Magenta" to PinkAccent,
        "Crimson" to RedAccent,
        "Blue" to BlueAccent,
        "Teal" to TealAccent,
        "Amber" to AmberAccent,
    )

    val AvatarPalette: List<Color> = listOf(
        Color(0xFF315A6A),
        Color(0xFF724369),
        Color(0xFF6A5030),
        Color(0xFF305A42),
        Color(0xFF3A3F6B),
        Color(0xFF6B3A2C),
    )

    val SenderNamePalette: List<Color> = listOf(
        Color(0xFF6DB7E8),
        Color(0xFFB79CF0),
        Color(0xFFDCBC62),
        Color(0xFFEA9477),
        Color(0xFF74CB9C),
    )

    val MarkupOrange = Color(0xFFFB923C)
    val MarkupYellow = Color(0xFFFACC15)
    val MarkupTeal = Color(0xFF2DD4BF)
    val MarkupBlue = Color(0xFF60A5FA)
    val MarkupPurple = Color(0xFFC084FC)
    val MarkupPink = Color(0xFFF472B6)
}

const val DEFAULT_MASTER_PANE_WIDTH_DP = 360f
const val MIN_MASTER_PANE_WIDTH_DP = 260f
const val MAX_MASTER_PANE_WIDTH_DP = 560f

@Stable
class AppUiSettings(
    initialAccent: Color = SocialColors.PinkAccent,
    initialMasterPaneWidthDp: Float = DEFAULT_MASTER_PANE_WIDTH_DP,
) {
    var accent by mutableStateOf(initialAccent)

    /** Whether a detail view covers the whole narrow layout, which hides the navigation bar. */
    var detailOpen by mutableStateOf(false)
    var masterPaneWidthDp by mutableFloatStateOf(initialMasterPaneWidthDp)

    fun resizeMasterPane(deltaDp: Float, maxAvailableDp: Float) {
        val upper = maxAvailableDp.coerceIn(MIN_MASTER_PANE_WIDTH_DP, MAX_MASTER_PANE_WIDTH_DP)
        masterPaneWidthDp = (masterPaneWidthDp + deltaDp).coerceIn(MIN_MASTER_PANE_WIDTH_DP, upper)
    }

    fun resetMasterPaneWidth() {
        masterPaneWidthDp = DEFAULT_MASTER_PANE_WIDTH_DP
    }
}

val LocalAppUiSettings = compositionLocalOf { AppUiSettings() }

@Composable
fun SocialAppTheme(
    settings: AppUiSettings = remember { AppUiSettings() },
    useCustomFont: Boolean = true,
    content: @Composable () -> Unit,
) {
    val accent = settings.accent
    val primary = lerp(accent, Color.White, 0.25f)
    val primaryContainer = lerp(SocialColors.SurfaceBg, accent, 0.28f)
    val onPrimaryContainer = lerp(accent, Color.White, 0.45f)

    val colorScheme = darkColorScheme(
        primary = primary,
        onPrimary = Color.Black,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = accent,
        onSecondary = Color.White,
        secondaryContainer = SocialColors.ReactionChipBg,
        onSecondaryContainer = SocialColors.TextPrimary,
        background = SocialColors.SurfaceBg,
        onBackground = SocialColors.TextPrimary,
        surface = SocialColors.SurfaceBg,
        onSurface = SocialColors.TextPrimary,
        surfaceVariant = SocialColors.CardBg,
        onSurfaceVariant = SocialColors.TextMuted,
        surfaceContainerLowest = SocialColors.SurfaceBg,
        surfaceContainerLow = SocialColors.BarBg,
        surfaceContainer = SocialColors.CardBg,
        surfaceContainerHigh = SocialColors.SurfaceContainerHigh,
        surfaceContainerHighest = SocialColors.SurfaceContainerHighest,
        outline = SocialColors.Outline,
        outlineVariant = SocialColors.Divider,
        error = SocialColors.Danger,
        onError = Color.Black,
    )

    val fontFamily = if (useCustomFont) {
        FontFamily(
            Font(Res.font.ibm_plex_sans, FontWeight.Normal),
            Font(Res.font.ibm_plex_sans, FontWeight.Medium),
            Font(Res.font.ibm_plex_sans, FontWeight.SemiBold),
            Font(Res.font.ibm_plex_sans, FontWeight.Bold),
        )
    } else {
        FontFamily.SansSerif
    }

    val base = Typography()
    val typography = Typography(
        displayLarge = base.displayLarge.copy(fontFamily = fontFamily),
        displayMedium = base.displayMedium.copy(fontFamily = fontFamily),
        displaySmall = base.displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = base.headlineLarge.copy(fontFamily = fontFamily),
        headlineMedium = base.headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall = base.headlineSmall.copy(fontFamily = fontFamily),
        titleLarge = base.titleLarge.copy(
            fontFamily = fontFamily,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 1.35.em,
        ),
        titleMedium = base.titleMedium.copy(fontFamily = fontFamily, letterSpacing = 0.sp, lineHeight = 1.4.em),
        titleSmall = base.titleSmall.copy(fontFamily = fontFamily, letterSpacing = 0.sp, lineHeight = 1.4.em),
        bodyLarge = base.bodyLarge.copy(fontFamily = fontFamily, letterSpacing = 0.sp, lineHeight = 1.4.em),
        bodyMedium = base.bodyMedium.copy(fontFamily = fontFamily, letterSpacing = 0.sp, lineHeight = 1.4.em),
        bodySmall = base.bodySmall.copy(fontFamily = fontFamily, letterSpacing = 0.sp, lineHeight = 1.4.em),
        labelLarge = base.labelLarge.copy(fontFamily = fontFamily, letterSpacing = 0.sp),
        labelMedium = base.labelMedium.copy(fontFamily = fontFamily, letterSpacing = 0.sp),
        labelSmall = base.labelSmall.copy(fontFamily = fontFamily, letterSpacing = 0.sp),
    )

    CompositionLocalProvider(LocalAppUiSettings provides settings) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
