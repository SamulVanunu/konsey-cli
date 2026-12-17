package io.github.samulvanunu.konsey.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Uyku zamanlayıcısı. Durumu burada tutulur; süreyi PlaybackService işletir
 * (uygulama arka planda / ekran kapalıyken de çalışsın diye).
 */
object SleepTimer {
    data class State(val endsAt: Long = 0L, val endOfItem: Boolean = false) {
        val active: Boolean get() = endsAt > 0L || endOfItem
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    val options = listOf(15, 30, 45, 60, 90)

    fun startMinutes(min: Int) {
        _state.value = State(endsAt = System.currentTimeMillis() + min * 60_000L)
    }

    fun endOfItem() {
        _state.value = State(endOfItem = true)
    }

    fun cancel() {
        _state.value = State()
    }

    fun label(s: State, now: Long = System.currentTimeMillis()): String? = when {
        s.endOfItem -> "Parça bitince"
        s.endsAt > 0L -> {
            val left = ((s.endsAt - now).coerceAtLeast(0) / 1000).toInt()
            "%d:%02d".format(left / 60, left % 60)
        }
        else -> null
    }
}
