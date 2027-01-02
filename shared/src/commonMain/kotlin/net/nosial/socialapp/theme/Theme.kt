package net.nosial.socialapp.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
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

enum class AppThemeMode(val id: String, val label: String) {
    Obsidian("obsidian", "Obsidian"),
    Slate("slate", "Slate"),
    Light("light", "Light"),
    ;

    companion object {
        fun fromId(id: String): AppThemeMode =
            entries.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) } ?: Obsidian
    }
}

enum class AppDensityMode(val id: String, val label: String, val factor: Float) {
    Comfortable("comfortable", "Comfortable", 1.0f),
    Compact("compact", "Compact", 0.92f),
    ;

    companion object {
        fun fromId(id: String): AppDensityMode =
            entries.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) } ?: Comfortable
    }
}

@Immutable
data class SocialPalette(
    val isDark: Boolean,
    val surfaceBg: Color,
    val barBg: Color,
    val cardBg: Color,
    val pillBg: Color,
    val hoverBg: Color,
    val divider: Color,
    val outline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val verified: Color,
    val danger: Color,
)

val ObsidianPalette = SocialPalette(
    isDark = true,
    surfaceBg = SocialColors.SurfaceBg,
    barBg = SocialColors.BarBg,
    cardBg = SocialColors.CardBg,
    pillBg = SocialColors.PillBg,
    hoverBg = Color(0xFF1F1F1F),
    divider = SocialColors.Divider,
    outline = SocialColors.Outline,
    textPrimary = SocialColors.TextPrimary,
    textSecondary = SocialColors.TextSecondary,
    textMuted = SocialColors.TextMuted,
    verified = SocialColors.Verified,
    danger = SocialColors.Danger,
)

val SlatePalette = SocialPalette(
    isDark = true,
    surfaceBg = Color(0xFF0E1621),
    barBg = Color(0xFF17212B),
    cardBg = Color(0xFF1D2936),
    pillBg = Color(0xFF212C38),
    hoverBg = Color(0xFF2A3745),
    divider = Color(0xFF253240),
    outline = Color(0xFF384859),
    textPrimary = Color(0xFFF1F4F7),
    textSecondary = Color(0xFFC9D4DF),
    textMuted = Color(0xFFA5B4C2),
    verified = Color(0xFF4ADE80),
    danger = Color(0xFFFF7B7B),
)

val LightPalette = SocialPalette(
    isDark = false,
    surfaceBg = Color(0xFFEEF1F5),
    barBg = Color(0xFFFFFFFF),
    cardBg = Color(0xFFFFFFFF),
    pillBg = Color(0xFFE7EBF0),
    hoverBg = Color(0xFFF1F4F7),
    divider = Color(0xFFD8DEE5),
    outline = Color(0xFFBFC8D2),
    textPrimary = Color(0xFF12161A),
    textSecondary = Color(0xFF33414D),
    textMuted = Color(0xFF54606B),
    verified = Color(0xFF15803D),
    danger = Color(0xFFDC2626),
)

val LocalSocialPalette = compositionLocalOf { ObsidianPalette }

@Stable
class AppUiSettings(
    initialAccent: Color = SocialColors.PinkAccent,
    initialMasterPaneWidthDp: Float = DEFAULT_MASTER_PANE_WIDTH_DP,
    initialThemeMode: AppThemeMode = AppThemeMode.Obsidian,
    initialDensityMode: AppDensityMode = AppDensityMode.Comfortable,
    initialUiScalePercent: Int = 100,
) {
    var accent by mutableStateOf(initialAccent)
    var themeMode by mutableStateOf(initialThemeMode)
    var densityMode by mutableStateOf(initialDensityMode)
    var uiScalePercent by mutableIntStateOf(initialUiScalePercent.coerceIn(80, 150))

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

    fun stepUiScale(deltaPercent: Int): Int {
        uiScalePercent = (uiScalePercent + deltaPercent).coerceIn(80, 150)
        return uiScalePercent
    }

    fun resetUiScale(): Int {
        uiScalePercent = 100
        return uiScalePercent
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
    val palette = when (settings.themeMode) {
        AppThemeMode.Obsidian -> ObsidianPalette
        AppThemeMode.Slate -> SlatePalette
        AppThemeMode.Light -> LightPalette
    }

    val colorScheme = if (palette.isDark) {
        val primary = lerp(accent, Color.White, 0.25f)
        val primaryContainer = lerp(palette.surfaceBg, accent, 0.28f)
        val onPrimaryContainer = lerp(accent, Color.White, 0.45f)
        darkColorScheme(
            primary = primary,
            onPrimary = Color.Black,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = accent,
            onSecondary = Color.White,
            secondaryContainer = palette.pillBg,
            onSecondaryContainer = palette.textPrimary,
            background = palette.surfaceBg,
            onBackground = palette.textPrimary,
            surface = palette.surfaceBg,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.cardBg,
            onSurfaceVariant = palette.textMuted,
            surfaceContainerLowest = palette.surfaceBg,
            surfaceContainerLow = palette.barBg,
            surfaceContainer = palette.cardBg,
            surfaceContainerHigh = palette.hoverBg,
            surfaceContainerHighest = palette.outline,
            outline = palette.outline,
            outlineVariant = palette.divider,
            error = palette.danger,
            onError = Color.Black,
        )
    } else {
        val primaryContainer = lerp(Color.White, accent, 0.16f)
        val onPrimaryContainer = lerp(accent, Color.Black, 0.35f)
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = accent,
            onSecondary = Color.White,
            secondaryContainer = palette.pillBg,
            onSecondaryContainer = palette.textPrimary,
            background = palette.surfaceBg,
            onBackground = palette.textPrimary,
            surface = palette.surfaceBg,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.cardBg,
            onSurfaceVariant = palette.textMuted,
            surfaceContainerLowest = palette.barBg,
            surfaceContainerLow = palette.surfaceBg,
            surfaceContainer = palette.cardBg,
            surfaceContainerHigh = palette.pillBg,
            surfaceContainerHighest = palette.divider,
            outline = palette.outline,
            outlineVariant = palette.divider,
            error = palette.danger,
            onError = Color.White,
        )
    }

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

    val baseDensity = LocalDensity.current
    val combinedScale = (settings.uiScalePercent / 100f) * settings.densityMode.factor
    val scaledDensity = remember(baseDensity, combinedScale) {
        if (combinedScale == 1.0f) {
            baseDensity
        } else {
            Density(
                density = baseDensity.density * combinedScale,
                fontScale = baseDensity.fontScale,
            )
        }
    }

    CompositionLocalProvider(
        LocalAppUiSettings provides settings,
        LocalSocialPalette provides palette,
        LocalDensity provides scaledDensity,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
