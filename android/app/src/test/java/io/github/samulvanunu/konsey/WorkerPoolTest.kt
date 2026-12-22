package io.github.samulvanunu.konsey

import io.github.samulvanunu.konsey.download.WorkerPool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class WorkerPoolTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = ConcurrentLinkedQueue<String>()

    @After
    fun tearDown() = scope.cancel()

    private fun CountDownLatch.ok() = await(5, TimeUnit.SECONDS)

    /** Bildirilen hata: ilk indirme sürerken eklenen ikincisi, birincinin bitmesini bekliyordu */
    @Test
    fun laterJobStartsWhileFirstIsRunning() {
        val release = CountDownLatch(1)
        val firstStarted = CountDownLatch(1)
        val secondDone = CountDownLatch(1)
        val pool = WorkerPool(scope, { 2 }, queue::poll, { id ->
            if (id == "uzun") { firstStarted.countDown(); release.ok() } else secondDone.countDown()
        }, {})
        queue += "uzun"; pool.kick()
        assertTrue(firstStarted.ok())
        queue += "kisa"; pool.kick()
        assertTrue("ikinci iş birinciyi bekledi", secondDone.ok())
        assertEquals(1L, release.count)
        release.countDown()
    }

    @Test
    fun neverExceedsLimitAndRunsEverythingOnce() {
        val now = AtomicInteger(); val peak = AtomicInteger(); val ran = ConcurrentLinkedQueue<String>()
        val all = CountDownLatch(200)
        val pool = WorkerPool(scope, { 3 }, queue::poll, { id ->
            peak.accumulateAndGet(now.incrementAndGet(), ::maxOf)
            Thread.sleep(1)
            ran += id
            now.decrementAndGet()
            all.countDown()
        }, {})
        val adders = (0 until 4).map { t -> Thread { repeat(50) { queue += "$t-$it"; pool.kick() } }.apply { start() } }
        adders.forEach { it.join() }
        assertTrue(all.ok())
        assertEquals(200, ran.toSet().size)
        assertEquals(200, ran.size)
        assertTrue("en fazla ${peak.get()}", peak.get() <= 3)
    }

    @Test
    fun raisedLimitAppliesToRunningQueue() {
        var limit = 1
        val release = CountDownLatch(1)
        val both = CountDownLatch(2)
        val pool = WorkerPool(scope, { limit }, queue::poll, { both.countDown(); release.ok() }, {})
        queue += listOf("a", "b"); pool.kick()
        assertFalse(both.await(200, TimeUnit.MILLISECONDS))
        limit = 2; pool.kick()
        assertTrue(both.ok())
        release.countDown()
    }

    @Test
    fun idleIsReportedOnceAfterLastJob() {
        val idle = CountDownLatch(1); val count = AtomicInteger()
        val pool = WorkerPool(scope, { 2 }, queue::poll, { Thread.sleep(5) }, { count.incrementAndGet(); idle.countDown() })
        queue += (1..10).map { "$it" }; pool.kick()
        assertTrue(idle.ok())
        assertEquals(0, pool.active)
        assertTrue(queue.isEmpty())
        Thread.sleep(50)
        assertEquals(1, count.get())
    }
}
