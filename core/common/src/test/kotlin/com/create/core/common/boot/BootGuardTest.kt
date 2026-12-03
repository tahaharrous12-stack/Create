package com.create.core.common.boot

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BootGuardTest {

    private fun newGuard(): BootGuard {
        val dir = Files.createTempDirectory("boot-test").toFile()
        return BootGuard(File(dir, "boot.txt"))
    }

    @Test
    fun `dos arranques fallidos activan el modo seguro`() {
        val guard = newGuard()
        guard.registerStartup()
        assertFalse(guard.shouldEnterSafeMode())
        guard.registerStartup()
        assertTrue(guard.shouldEnterSafeMode())
    }

    @Test
    fun `un arranque sano resetea el contador`() {
        val guard = newGuard()
        guard.registerStartup()
        guard.registerStartup()
        assertTrue(guard.shouldEnterSafeMode())
        guard.markHealthy()
        assertEquals(0, guard.failedBootCount())
        assertFalse(guard.shouldEnterSafeMode())
    }
}
