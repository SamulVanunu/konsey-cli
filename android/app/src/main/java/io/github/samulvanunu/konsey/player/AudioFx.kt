package io.github.samulvanunu.konsey.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import io.github.samulvanunu.konsey.core.KonseySettings

/** Ekolayzer ön ayarları, bas güçlendirme ve ses yükseltme (oynatıcının ses oturumuna bağlı) */
class AudioFx(sessionId: Int) {

    private val eq = runCatching { Equalizer(0, sessionId) }.getOrNull()
    private val bass = runCatching { BassBoost(0, sessionId) }.getOrNull()
    private val loud = runCatching { LoudnessEnhancer(sessionId) }.getOrNull()

    fun apply(s: KonseySettings) {
        eq?.let { e ->
            runCatching {
                val flat = s.eqPreset == "normal"
                e.enabled = !flat
                if (!flat) {
                    val range = e.bandLevelRange // mB
                    for (b in 0 until e.numberOfBands) {
                        val hz = e.getCenterFreq(b.toShort()) / 1000
                        val db = gainDb(s.eqPreset, hz)
                        val mb = (db * 100).toInt().coerceIn(range[0].toInt(), range[1].toInt())
                        e.setBandLevel(b.toShort(), mb.toShort())
                    }
                }
            }
        }
        bass?.let { b ->
            runCatching {
                b.enabled = s.bassStrength > 0
                if (b.strengthSupported && s.bassStrength > 0) b.setStrength(s.bassStrength.coerceIn(0, 1000).toShort())
            }
        }
        loud?.let { l ->
            runCatching {
                l.enabled = s.loudnessMb > 0
                if (s.loudnessMb > 0) l.setTargetGain(s.loudnessMb.coerceIn(0, 1500))
            }
        }
    }

    fun release() {
        runCatching { eq?.release() }
        runCatching { bass?.release() }
        runCatching { loud?.release() }
    }

    companion object {
        val presets = listOf(
            "normal" to "Normal",
            "bass" to "Bas",
            "vocal" to "Vokal",
            "treble" to "Tiz",
            "rock" to "Rock",
            "night" to "Gece",
        )

        /** Ön ayarın verilen frekanstaki kazancı (dB) */
        fun gainDb(preset: String, hz: Int): Float = when (preset) {
            "bass" -> when { hz <= 120 -> 7f; hz <= 300 -> 5f; hz <= 1000 -> 1f; else -> 0f }
            "vocal" -> when { hz <= 150 -> -3f; hz <= 400 -> 0f; hz <= 4000 -> 4f; hz <= 8000 -> 2f; else -> -1f }
            "treble" -> when { hz <= 1000 -> 0f; hz <= 4000 -> 3f; else -> 6f }
            "rock" -> when { hz <= 150 -> 5f; hz <= 500 -> 2f; hz <= 2000 -> -2f; hz <= 6000 -> 2f; else -> 4f }
            "night" -> when { hz <= 150 -> -5f; hz <= 400 -> -1f; hz <= 4000 -> 3f; else -> -3f }
            else -> 0f
        }
    }
}
