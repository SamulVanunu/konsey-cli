package io.github.samulvanunu.konsey.player

import android.util.Rational
import kotlinx.coroutines.flow.MutableStateFlow

/** Pencere içinde pencere (PiP) durumu: oynatıcı ekranı uygunluğu bildirir, MainActivity uygular */
object PipState {
    val inPip = MutableStateFlow(false)

    /** Video ekranı açık ve oynuyorsa true: uygulamadan çıkınca PiP'e geçilir */
    @Volatile
    var eligible: Boolean = false

    @Volatile
    var aspect: Rational = Rational(16, 9)

    fun setAspect(width: Int, height: Int) {
        aspect = if (width > 0 && height > 0) {
            // Android 2.39:1 ile 1:2.39 arasını kabul eder
            val r = width.toFloat() / height
            when {
                r > 2.39f -> Rational(239, 100)
                r < 1f / 2.39f -> Rational(100, 239)
                else -> Rational(width, height)
            }
        } else Rational(16, 9)
    }
}
