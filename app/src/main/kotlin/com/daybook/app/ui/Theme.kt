@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.daybook.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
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

enum class Style(val key: String, val label: String, val hasDark: Boolean) {
    ACTIVITY("activity", "Activity", false),
    JOURNAL("journal", "Journal", true),
    CARDS("cards", "Cards", true),
    POCKETS("pockets", "Pockets", false);

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: POCKETS
    }
}

data class Palette(
    val style: Style,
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
    val radius: Int = 18,
    val border: Color = line,
    val sheet: Color = card,
    val dock: Color = bg,
    val mic: Color = accent,
    val onMic: Color = onAccent,
    /** Behind a chosen chip or tab. */
    val selected: Color = line,
    /** Painted behind everything when the style is more than one flat colour. */
    val wash: Brush? = null,
)

private val JournalDay = Palette(
    Style.JOURNAL, false, Color(0xFFF6F1E9), Color(0xFFFFFDF9), Color(0xFF2A241D), Color(0xFF8A7C68), Color(0xFFE6DDCF),
    Color(0xFFC2562F), Color.White, Color(0xFF3D6B52), Color(0xFF5B5387), Color(0xFFB7791F), Fraunces,
    mic = Color(0xFF2A241D), onMic = Color(0xFFF6F1E9),
)

private val JournalNight = Palette(
    Style.JOURNAL, true, Color(0xFF17130F), Color(0xFF221C16), Color(0xFFF1E9DC), Color(0xFFA89A85), Color(0xFF3A3128),
    Color(0xFFE5794F), Color(0xFF1B120C), Color(0xFF7FB295), Color(0xFFA79DDB), Color(0xFFD9A441), Fraunces,
)

private val ActivityBlack = Palette(
    Style.ACTIVITY, true, Color.Black, Color(0xFF1A1A1D), Color.White, Color(0xFF98989F), Color(0xFF2C2C2E),
    Color(0xFFA6F03C), Color.Black, Color(0xFFFA114F), Color(0xFF00D9FF), Color(0xFFFF9F0A), Inter,
    radius = 24, border = Color.Transparent,
)

private val CardsDay = Palette(
    Style.CARDS, false, Color(0xFFF2F2F7), Color.White, Color(0xFF111111), Color(0xFF8A8A8E), Color(0xFFE5E5EA),
    Color(0xFF007AFF), Color.White, Color(0xFF0A9D58), Color(0xFFAF52DE), Color(0xFFFF6A00), Inter,
    radius = 22, border = Color.Transparent,
)

private val CardsNight = Palette(
    Style.CARDS, true, Color.Black, Color(0xFF1C1C1E), Color(0xFFF5F5F7), Color(0xFF98989F), Color(0xFF2C2C2E),
    Color(0xFF0A84FF), Color.White, Color(0xFF30D158), Color(0xFFBF5AF2), Color(0xFFFF9F0A), Inter,
    radius = 22, border = Color.Transparent,
)

private val PocketsDay = Palette(
    Style.POCKETS, false, Color(0xFFFDFDFD), Color(0xFFF1F4F2), Color(0xFF12211D), Color(0xFF66716D), Color(0xFFE6EAE8),
    Color(0xFF12211D), Color.White, Color(0xFF1D5C45), Color(0xFF1F56A8), Color(0xFFE8743B), Inter,
    radius = 26, border = Color.Transparent, sheet = Color(0xFFFDFDFD), selected = Color(0xFFDFF5D0),
)

fun paletteFor(style: Style, night: Boolean): Palette = when (style) {
    Style.ACTIVITY -> ActivityBlack
    Style.JOURNAL -> if (night) JournalNight else JournalDay
    Style.CARDS -> if (night) CardsNight else CardsDay
    Style.POCKETS -> PocketsDay
}

val LocalPalette = staticCompositionLocalOf { JournalDay }

@Composable
fun DaybookTheme(p: Palette, content: @Composable () -> Unit) {
    val dark = p.dark
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = p.accent, onPrimary = p.onAccent, background = p.bg, onBackground = p.text,
        surface = p.sheet, onSurface = p.text, onSurfaceVariant = p.sub, outline = p.line,
        surfaceContainerLow = p.sheet, surfaceContainerHigh = p.sheet, surfaceContainerHighest = p.line,
        secondaryContainer = p.selected, onSecondaryContainer = p.text,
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
