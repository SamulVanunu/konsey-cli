package io.github.samulvanunu.konsey.download

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Aynı anda en fazla [limit] iş çalıştırır. Yeni iş eklendiğinde [kick] çağrılır; boş yer varsa iş hemen başlar.
 * (Eskiden işçiler yalnızca kuyruk boşalınca yeniden kuruluyordu: tek tek eklenen indirmeler birbirini bekliyordu.)
 */
class WorkerPool(
    private val scope: CoroutineScope,
    private val limit: () -> Int,
    /** Sıradaki işi üstlenir; yoksa null */
    private val claim: () -> String?,
    private val run: (String) -> Unit,
    /** Son iş de bitince çağrılır */
    private val onIdle: () -> Unit,
) {
    private var running = 0

    val active: Int @Synchronized get() = running

    @Synchronized
    fun kick() {
        while (running < limit()) {
            val id = claim() ?: return
            running++
            scope.launch {
                try {
                    run(id)
                } finally {
                    finished()
                }
            }
        }
    }

    private fun finished() {
        val idle = synchronized(this) {
            running--
            kick()
            running == 0
        }
        if (idle) onIdle()
    }
}
