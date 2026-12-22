@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.daybook.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.daybook.app.R

private fun family(res: Int) = FontFamily(
    listOf(400, 500, 600, 700, 800).map {
        Font(res, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    }
)

val Inter = family(R.font.inter)
val Fraunces = family(R.font.fraunces)

data class Palette(
    val dark: Boolean,
    val bg: Color,
    val card: Color,
    val text: Color,
    val sub: Color,
    val line: Color,
    val accent: Color,
    val onAccent: Color,
    val second: Color,
    val third: Color,
    val warn: Color,
    val heading: FontFamily,
)

/** Dark mode is the "Activity" design. */
val Activity = Palette(
    true, Color(0xFF000000), Color(0xFF1A1A1D), Color.White, Color(0xFF98989F), Color(0xFF2C2C2E),
    Color(0xFFA6F03C), Color.Black, Color(0xFFFA114F), Color(0xFF00D9FF), Color(0xFFFF9F0A), Inter,
)

/** Light mode is the "Journal" design. */
val Journal = Palette(
    false, Color(0xFFF6F1E9), Color(0xFFFFFDF9), Color(0xFF2A241D), Color(0xFF8A7C68), Color(0xFFE6DDCF),
    Color(0xFFC2562F), Color.White, Color(0xFF3D6B52), Color(0xFF5B5387), Color(0xFFB7791F), Fraunces,
)

val LocalPalette = staticCompositionLocalOf { Journal }

@Composable
fun DaybookTheme(dark: Boolean, content: @Composable () -> Unit) {
    val p = if (dark) Activity else Journal
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = p.accent, onPrimary = p.onAccent, background = p.bg, onBackground = p.text,
        surface = p.card, onSurface = p.text, onSurfaceVariant = p.sub, outline = p.line,
        surfaceContainerLow = p.card, surfaceContainerHigh = p.card, surfaceContainerHighest = p.line,
        secondaryContainer = p.line, onSecondaryContainer = p.text,
    )
    val base = Typography()
    val type = base.copy(
        bodyLarge = base.bodyLarge.copy(fontFamily = Inter),
        bodyMedium = base.bodyMedium.copy(fontFamily = Inter),
        bodySmall = base.bodySmall.copy(fontFamily = Inter),
        labelLarge = base.labelLarge.copy(fontFamily = Inter),
        titleLarge = base.titleLarge.copy(fontFamily = p.heading),
        headlineSmall = base.headlineSmall.copy(fontFamily = p.heading),
    )
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}
