package org.socialbox.socialapp.theme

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
import org.jetbrains.compose.resources.Font
import org.socialbox.socialapp.resources.Res
import org.socialbox.socialapp.resources.ibm_plex_sans

object SocialColors {
    val SurfaceBg = Color(0xFF0A0A0A)
    val BarBg = Color(0xFF121212)
    val CardBg = Color(0xFF1A1A1A)
    val PillBg = Color(0xFF1C1C1C)
    val BubbleOther = Color(0xFF212121)
    val Divider = Color(0xFF262626)
    val TextPrimary = Color(0xFFF2F2F2)
    val TextSecondary = Color(0xFFBDBDBD)
    val TextMuted = Color(0xFFA0A0A0)
    val Verified = Color(0xFF4ADE80)
    val Danger = Color(0xFFFF7B7B)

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
        secondaryContainer = Color(0xFF242424),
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
        surfaceContainerHigh = Color(0xFF222222),
        surfaceContainerHighest = Color(0xFF2A2A2A),
        outline = Color(0xFF3A3A3A),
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
        titleLarge = base.titleLarge.copy(fontFamily = fontFamily),
        titleMedium = base.titleMedium.copy(fontFamily = fontFamily),
        titleSmall = base.titleSmall.copy(fontFamily = fontFamily),
        bodyLarge = base.bodyLarge.copy(fontFamily = fontFamily),
        bodyMedium = base.bodyMedium.copy(fontFamily = fontFamily),
        bodySmall = base.bodySmall.copy(fontFamily = fontFamily),
        labelLarge = base.labelLarge.copy(fontFamily = fontFamily),
        labelMedium = base.labelMedium.copy(fontFamily = fontFamily),
        labelSmall = base.labelSmall.copy(fontFamily = fontFamily),
    )

    CompositionLocalProvider(LocalAppUiSettings provides settings) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
