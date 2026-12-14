package io.github.samulvanunu.konsey

import io.github.samulvanunu.konsey.core.AppUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun versionCompare() {
        assertTrue(AppUpdater.isNewer("1.0.2", "1.0.1"))
        assertTrue(AppUpdater.isNewer("mobile-v1.1.0", "1.0.9"))
        assertTrue(AppUpdater.isNewer("1.0.1", "1.0.0-dev.6"))
        assertTrue(!AppUpdater.isNewer("1.0.1", "1.0.1"))
        assertTrue(!AppUpdater.isNewer("1.0.0", "1.0.1"))
        assertTrue(!AppUpdater.isNewer("1.0.0", "1.0.0-dev.3"))
        assertEquals(listOf(1, 2, 0), AppUpdater.parseVersion("mobile-v1.2.0"))
    }
}
