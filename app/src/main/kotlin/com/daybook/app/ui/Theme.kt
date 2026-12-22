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

val Day = Palette(
    false, Color(0xFFF6F1E9), Color(0xFFFFFDF9), Color(0xFF2A241D), Color(0xFF8A7C68), Color(0xFFE6DDCF),
    Color(0xFFC2562F), Color.White, Color(0xFF3D6B52), Color(0xFF5B5387), Color(0xFFB7791F), Fraunces,
)

/** The same journal by lamplight. */
val Night = Palette(
    true, Color(0xFF17130F), Color(0xFF221C16), Color(0xFFF1E9DC), Color(0xFFA89A85), Color(0xFF3A3128),
    Color(0xFFE5794F), Color(0xFF1B120C), Color(0xFF7FB295), Color(0xFFA79DDB), Color(0xFFD9A441), Fraunces,
)

val LocalPalette = staticCompositionLocalOf { Day }

@Composable
fun DaybookTheme(dark: Boolean, content: @Composable () -> Unit) {
    val p = if (dark) Night else Day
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
