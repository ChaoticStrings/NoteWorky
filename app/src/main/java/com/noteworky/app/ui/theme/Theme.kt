@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.noteworky.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.noteworky.app.R
import com.noteworky.app.settings.Palette
import com.noteworky.app.settings.ThemeMode
import com.noteworky.core.Tag

/**
 * Every colour the screens use, by role. Screens ask NW.Teal and get the right value for
 * light, dark or Monet; nothing below the theme hard-codes a colour. Text roles pass 4.5:1
 * on their grounds in the NoteWorky palettes; Monet is Android's and follows its own rules.
 */
@Immutable
data class NWColors(
    val ground: Color, val card: Color, val ink: Color, val inkSoft: Color, val line: Color, val faint: Color,
    val teal: Color, val onTeal: Color, val tealSoft: Color, val tealInk: Color,
    val amber: Color, val amberSoft: Color, val indigo: Color, val indigoSoft: Color,
    val rose: Color, val roseSoft: Color, val outline: Color, val isDark: Boolean,
)

val LightColors = NWColors(
    ground = Color(0xFFF4F5F2), card = Color(0xFFFFFFFF), ink = Color(0xFF1B1D1A), inkSoft = Color(0xFF50564F),
    line = Color(0xFFE3E6E0), faint = Color(0xFFF1F3EF),
    teal = Color(0xFF0B6B5D), onTeal = Color(0xFFFFFFFF), tealSoft = Color(0xFFE3F0EC), tealInk = Color(0xFF0B5F53),
    amber = Color(0xFF9A4410), amberSoft = Color(0xFFFFF1E5), indigo = Color(0xFF34428A), indigoSoft = Color(0xFFE6E9F6),
    rose = Color(0xFFB3261E), roseSoft = Color(0xFFFBE4E1), outline = Color(0xFF8A9188), isDark = false,
)

/** Not pure black: OLED smear on scroll and harsh contrast with white text. A deep green-grey instead. */
val DarkColors = NWColors(
    ground = Color(0xFF0F1412), card = Color(0xFF181E1B), ink = Color(0xFFE3E7E2), inkSoft = Color(0xFFA9B2AB),
    line = Color(0xFF2C3430), faint = Color(0xFF1F2623),
    teal = Color(0xFF5FD0B8), onTeal = Color(0xFF00382F), tealSoft = Color(0xFF17372F), tealInk = Color(0xFF8FE3CF),
    amber = Color(0xFFFFB68A), amberSoft = Color(0xFF3B2618), indigo = Color(0xFFBAC3FF), indigoSoft = Color(0xFF262C4B),
    rose = Color(0xFFFFB4AB), roseSoft = Color(0xFF4A1D19), outline = Color(0xFF7D877F), isDark = true,
)

private fun fromScheme(c: ColorScheme, dark: Boolean) = NWColors(
    ground = c.surface, card = if (dark) c.surfaceContainer else c.surfaceContainerLowest, ink = c.onSurface, inkSoft = c.onSurfaceVariant,
    line = c.outlineVariant, faint = c.surfaceContainerHigh,
    teal = c.primary, onTeal = c.onPrimary, tealSoft = c.primaryContainer, tealInk = c.onPrimaryContainer,
    amber = c.tertiary, amberSoft = c.tertiaryContainer, indigo = c.secondary, indigoSoft = c.secondaryContainer,
    rose = c.error, roseSoft = c.errorContainer, outline = c.outline, isDark = dark,
)

val LocalNW = staticCompositionLocalOf { LightColors }

object NW {
    val Ground: Color @Composable @ReadOnlyComposable get() = LocalNW.current.ground
    val Card: Color @Composable @ReadOnlyComposable get() = LocalNW.current.card
    val Ink: Color @Composable @ReadOnlyComposable get() = LocalNW.current.ink
    val InkSoft: Color @Composable @ReadOnlyComposable get() = LocalNW.current.inkSoft
    val Line: Color @Composable @ReadOnlyComposable get() = LocalNW.current.line
    val Faint: Color @Composable @ReadOnlyComposable get() = LocalNW.current.faint
    val Teal: Color @Composable @ReadOnlyComposable get() = LocalNW.current.teal
    val OnTeal: Color @Composable @ReadOnlyComposable get() = LocalNW.current.onTeal
    val TealSoft: Color @Composable @ReadOnlyComposable get() = LocalNW.current.tealSoft
    val TealInk: Color @Composable @ReadOnlyComposable get() = LocalNW.current.tealInk
    val Amber: Color @Composable @ReadOnlyComposable get() = LocalNW.current.amber
    val AmberSoft: Color @Composable @ReadOnlyComposable get() = LocalNW.current.amberSoft
    val Indigo: Color @Composable @ReadOnlyComposable get() = LocalNW.current.indigo
    val IndigoSoft: Color @Composable @ReadOnlyComposable get() = LocalNW.current.indigoSoft
    val Rose: Color @Composable @ReadOnlyComposable get() = LocalNW.current.rose
    val RoseSoft: Color @Composable @ReadOnlyComposable get() = LocalNW.current.roseSoft
    val Outline: Color @Composable @ReadOnlyComposable get() = LocalNW.current.outline
    val isDark: Boolean @Composable @ReadOnlyComposable get() = LocalNW.current.isDark

    // The full-screen alarm is always dark, whatever the theme.
    val Night = Color(0xFF0E2723)
    val Mint = Color(0xFF7FE0C8)

    @Composable @ReadOnlyComposable
    fun tagInk(t: Tag) = when (t) { Tag.SHOPPING -> TealInk; Tag.TASK -> Amber; Tag.APPOINTMENT -> Indigo }

    @Composable @ReadOnlyComposable
    fun tagSoft(t: Tag) = when (t) { Tag.SHOPPING -> TealSoft; Tag.TASK -> AmberSoft; Tag.APPOINTMENT -> IndigoSoft }
}

private fun variable(res: Int, w: Int) =
    Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

val SpaceGrotesk = FontFamily(variable(R.font.space_grotesk, 500), variable(R.font.space_grotesk, 600), variable(R.font.space_grotesk, 700))
val Inter = FontFamily(variable(R.font.inter, 400), variable(R.font.inter, 500), variable(R.font.inter, 600))

private val base = Typography()
// Inter is already open; Material's default 0.25-0.5sp tracking makes it look loose.
private fun TextStyle.inter() = copy(fontFamily = Inter, letterSpacing = 0.sp)
private fun TextStyle.grotesk() = copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)

val NWTypography = Typography(
    displaySmall = base.displaySmall.grotesk(),
    headlineLarge = base.headlineLarge.grotesk().copy(fontSize = 30.sp, lineHeight = 36.sp),
    headlineMedium = base.headlineMedium.grotesk().copy(fontSize = 26.sp, lineHeight = 32.sp),
    headlineSmall = base.headlineSmall.grotesk().copy(fontSize = 22.sp),
    titleLarge = base.titleLarge.grotesk().copy(fontSize = 20.sp),
    titleMedium = base.titleMedium.grotesk().copy(fontSize = 16.sp),
    titleSmall = base.titleSmall.inter().copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.inter(),
    bodyMedium = base.bodyMedium.inter(),
    bodySmall = base.bodySmall.inter(),
    labelLarge = base.labelLarge.inter().copy(fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.inter().copy(fontWeight = FontWeight.Medium),
    labelSmall = base.labelSmall.inter().copy(fontWeight = FontWeight.Medium),
)

private fun NWColors.toScheme(): ColorScheme {
    val b = if (isDark) darkColorScheme() else lightColorScheme()
    return b.copy(
        primary = teal, onPrimary = onTeal, primaryContainer = tealSoft, onPrimaryContainer = tealInk,
        secondary = amber, secondaryContainer = amberSoft, onSecondaryContainer = amber,
        tertiary = indigo, tertiaryContainer = indigoSoft, onTertiaryContainer = indigo,
        background = ground, onBackground = ink, surface = ground, onSurface = ink,
        surfaceVariant = faint, onSurfaceVariant = inkSoft,
        surfaceContainerLowest = card, surfaceContainerLow = card, surfaceContainer = card,
        surfaceContainerHigh = card, surfaceContainerHighest = faint,
        outline = outline, outlineVariant = line, error = rose, errorContainer = roseSoft,
        inverseSurface = ink, inverseOnSurface = ground,
    )
}

/** Monet needs Android 12; older phones quietly get the NoteWorky palette. */
fun monetAvailable() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
fun resolveColors(mode: ThemeMode, palette: Palette): NWColors {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    if (palette == Palette.MONET && monetAvailable()) {
        val ctx = LocalContext.current
        return fromScheme(if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx), dark)
    }
    return if (dark) DarkColors else LightColors
}

@Composable
fun NoteWorkyTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    palette: Palette = Palette.NOTEWORKY,
    content: @Composable () -> Unit,
) {
    val c = resolveColors(mode, palette)
    CompositionLocalProvider(LocalNW provides c) {
        MaterialTheme(colorScheme = c.toScheme(), typography = NWTypography, content = content)
    }
}
