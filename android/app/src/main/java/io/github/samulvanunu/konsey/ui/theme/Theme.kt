@file:OptIn(ExperimentalTextApi::class)

package io.github.samulvanunu.konsey.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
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
    /** Ekranın üstündeki yumuşak ışıltı */
    val glow: Color get() = accent.copy(alpha = if (id == "mono") 0.06f else if (isLight) 0.10f else 0.16f)
    val isLight: Boolean get() = bg.luminance() > 0.5f

    /** Açık görünüm: nötr renkler açık, vurgu korunur (okunurluk için koyulaştırılır) */
    fun toLight(): KonseyPalette {
        val acc = if (id == "mono") Color(0xFF2A2F38) else accent
        val tint = if (id == "konsey" || id == "mono") Color(0xFF808890) else swatchA
        return copy(
            bg = lerp(Color(0xFFF6F7F9), tint, 0.03f),
            bar = Color(0xFFFFFFFF),
            field = Color(0xFFFFFFFF),
            surface = Color(0xFFFFFFFF),
            surface2 = lerp(Color(0xFFE9ECF1), tint, 0.06f),
            border = lerp(Color(0xFFD3D8E0), tint, 0.08f),
            divider = Color(0xFFE6E9EE),
            text = Color(0xFF2A2F38),
            bright = Color(0xFF0E1116),
            muted = Color(0xFF5B626E),
            faint = Color(0xFF8A919D),
            accent = acc,
            accentText = lerp(acc, Color.Black, if (acc.luminance() > 0.35f) 0.45f else 0.1f),
            success = Color(0xFF1B7F45),
            warn = Color(0xFF9A6100),
            error = Color(0xFFC62828),
        )
    }
}

object Palettes {
    val konsey = KonseyPalette(
        id = "konsey", label = "Konsey",
        swatchA = Color(0xFFC2C7D0), swatchB = Color(0xFF9E1010),
        accent = Color(0xFF9E1010), accentText = Color(0xFFE04848),
    )
    /**
     * Arka plan uyumu: zemin, kartlar, çizgiler temanın rengine hafifçe bürünür.
     * Oranlar düşük tutuldu; yazı kontrastı (4.5:1) korunur.
     */
    private fun tinted(id: String, label: String, a: Color, b: Color, accent: Color, accentText: Color, tint: Color = a) =
        KonseyPalette(
            id = id, label = label, swatchA = a, swatchB = b, accent = accent, accentText = accentText,
            bg = lerp(Color(0xFF09090B), tint, 0.055f),
            bar = lerp(Color(0xFF0C0D10), tint, 0.07f),
            field = lerp(Color(0xFF101216), tint, 0.07f),
            surface = lerp(Color(0xFF15171C), tint, 0.09f),
            surface2 = lerp(Color(0xFF21242B), tint, 0.12f),
            border = lerp(Color(0xFF2A2E36), tint, 0.16f),
            divider = lerp(Color(0xFF1C1F25), tint, 0.11f),
        )

    val all = listOf(
        konsey,
        tinted("cyberpunk", "Cyberpunk", Color(0xFFFF2A85), Color(0xFF00F0FF), Color(0xFFFF2A85), Color(0xFFFF5CA3), tint = Color(0xFF6A2BFF)),
        tinted("emerald", "Emerald", Color(0xFF10B981), Color(0xFF38BDF8), Color(0xFF0E9F6E), Color(0xFF34D399)),
        tinted("dracula", "Dracula", Color(0xFFBD93F9), Color(0xFF8BE9FD), Color(0xFF8A5CD6), Color(0xFFBD93F9)),
        tinted("sunset", "Sunset", Color(0xFFFF7B54), Color(0xFFFFB26B), Color(0xFFD9542E), Color(0xFFFF8F6B)),
        tinted("ocean", "Ocean", Color(0xFF3B82F6), Color(0xFF22D3EE), Color(0xFF2563EB), Color(0xFF60A5FA)),
        tinted("mono", "Mono", Color(0xFFF5F5F5), Color(0xFF8C8C8C), Color(0xFFE8E8E8), Color(0xFFF5F5F5), tint = Color(0xFF808080)),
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
fun KonseyTheme(themeId: String, appearance: String = "dark", content: @Composable () -> Unit) {
    val light = when (appearance) {
        "light" -> true
        "system" -> !isSystemInDarkTheme()
        else -> false
    }
    val p = Palettes.byId(themeId).let { if (light) it.toLight() else it }
    // Durum ve gezinme çubuğu simgeleri: açık temada koyu
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        }
    }
    val base = if (light) lightColorScheme() else darkColorScheme()
    val scheme = base.copy(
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
