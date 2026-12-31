@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.noteworky.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.noteworky.app.R
import com.noteworky.core.Tag

/** Colours from the mock-ups. Every text colour here passes 4.5:1 on its background. */
object NW {
    val Ground = Color(0xFFF4F5F2)
    val Card = Color(0xFFFFFFFF)
    val Ink = Color(0xFF1B1D1A)
    val InkSoft = Color(0xFF50564F)
    val Line = Color(0xFFE3E6E0)
    val Faint = Color(0xFFF1F3EF)
    val Teal = Color(0xFF0B6B5D)
    val TealSoft = Color(0xFFE3F0EC)
    val TealInk = Color(0xFF0B5F53)
    val Amber = Color(0xFF9A4410)
    val AmberSoft = Color(0xFFFFF1E5)
    val Indigo = Color(0xFF34428A)
    val IndigoSoft = Color(0xFFE6E9F6)
    val Night = Color(0xFF0E2723)
    val Mint = Color(0xFF7FE0C8)

    fun tagInk(t: Tag) = when (t) { Tag.SHOPPING -> TealInk; Tag.TASK -> Amber; Tag.APPOINTMENT -> Indigo }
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

private val colors = lightColorScheme(
    primary = NW.Teal,
    onPrimary = Color.White,
    primaryContainer = NW.TealSoft,
    onPrimaryContainer = NW.TealInk,
    secondary = NW.Amber,
    secondaryContainer = NW.AmberSoft,
    onSecondaryContainer = NW.Amber,
    tertiary = NW.Indigo,
    background = NW.Ground,
    onBackground = NW.Ink,
    surface = NW.Ground,
    onSurface = NW.Ink,
    surfaceVariant = NW.Faint,
    onSurfaceVariant = NW.InkSoft,
    surfaceContainerLowest = NW.Card,
    surfaceContainerLow = NW.Card,
    surfaceContainer = NW.Card,
    surfaceContainerHigh = NW.Card,
    outline = Color(0xFF8A9188),
    outlineVariant = NW.Line,
)

@Composable
fun NoteWorkyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = NWTypography, content = content)
}
