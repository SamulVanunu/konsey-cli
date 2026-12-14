@file:OptIn(ExperimentalTextApi::class)

package io.github.samulvanunu.konsey.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import io.github.samulvanunu.konsey.R

/** Tasarım tuvalindeki renkler + CLI'daki 7 tema (src/themes.mjs) */
@Immutable
data class KonseyPalette(
    val id: String,
    val label: String,
    val swatchA: Color,
    val swatchB: Color,
    val bg: Color = Color(0xFF0A0A0C),
    val bar: Color = Color(0xFF0D0E11),
    val field: Color = Color(0xFF111317),
    val surface: Color = Color(0xFF16181D),
    val surface2: Color = Color(0xFF23262D),
    val border: Color = Color(0xFF2C3038),
    val divider: Color = Color(0xFF1E2127),
    val text: Color = Color(0xFFC2C7D0),
    val bright: Color = Color(0xFFE8ECF2),
    val muted: Color = Color(0xFF8A919D),
    val faint: Color = Color(0xFF5A606B),
    val accent: Color,          // dolgu (buton, anahtar)
    val accentText: Color,      // koyu zeminde okunur vurgu yazısı
    val success: Color = Color(0xFF40D47E),
    val warn: Color = Color(0xFFD99B26),
    val error: Color = Color(0xFFFF8A8A),
) {
    val onAccent: Color get() = if (accent.luminance() > 0.45f) Color(0xFF0A0A0C) else Color.White
    val accentSoft: Color get() = lerp(bg, accent, 0.14f)
    val chipBg: Color get() = lerp(bg, accent, 0.22f)
}

object Palettes {
    val konsey = KonseyPalette(
        id = "konsey", label = "Konsey",
        swatchA = Color(0xFFC2C7D0), swatchB = Color(0xFF9E1010),
        accent = Color(0xFF9E1010), accentText = Color(0xFFE04848),
    )
    val all = listOf(
        konsey,
        KonseyPalette("cyberpunk", "Cyberpunk", Color(0xFFFF2A85), Color(0xFF00F0FF), accent = Color(0xFFFF2A85), accentText = Color(0xFFFF5CA3)),
        KonseyPalette("emerald", "Emerald", Color(0xFF10B981), Color(0xFF38BDF8), accent = Color(0xFF0E9F6E), accentText = Color(0xFF34D399)),
        KonseyPalette("dracula", "Dracula", Color(0xFFBD93F9), Color(0xFF8BE9FD), accent = Color(0xFF8A5CD6), accentText = Color(0xFFBD93F9)),
        KonseyPalette("sunset", "Sunset", Color(0xFFFF7B54), Color(0xFFFFB26B), accent = Color(0xFFD9542E), accentText = Color(0xFFFF8F6B)),
        KonseyPalette("ocean", "Ocean", Color(0xFF3B82F6), Color(0xFF22D3EE), accent = Color(0xFF2563EB), accentText = Color(0xFF60A5FA)),
        KonseyPalette("mono", "Mono", Color(0xFFF5F5F5), Color(0xFF8C8C8C), accent = Color(0xFFE8E8E8), accentText = Color(0xFFF5F5F5)),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id } ?: konsey
}

object KonseyFonts {
    val display = FontFamily(
        Font(R.font.spacegrotesk_medium, FontWeight.Medium),
        Font(R.font.spacegrotesk_bold, FontWeight.Bold),
    )
    val body = FontFamily(
        Font(R.font.inter, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
        Font(R.font.inter, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
        Font(R.font.inter, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    )
    val mono = FontFamily(
        Font(R.font.jetbrainsmono_regular, FontWeight.Normal),
        Font(R.font.jetbrainsmono_semibold, FontWeight.SemiBold),
    )
}

val LocalKonsey = staticCompositionLocalOf { Palettes.konsey }

object K {
    val c: KonseyPalette
        @Composable get() = LocalKonsey.current
}

@Composable
fun KonseyTheme(themeId: String, content: @Composable () -> Unit) {
    val p = Palettes.byId(themeId)
    val scheme = darkColorScheme(
        primary = p.accent,
        onPrimary = p.onAccent,
        background = p.bg,
        onBackground = p.text,
        surface = p.surface,
        onSurface = p.bright,
        surfaceVariant = p.surface2,
        onSurfaceVariant = p.muted,
        outline = p.border,
        error = p.error,
    )
    CompositionLocalProvider(LocalKonsey provides p) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
