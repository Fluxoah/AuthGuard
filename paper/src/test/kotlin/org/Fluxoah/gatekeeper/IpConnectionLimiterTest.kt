package org.Fluxoah.gatekeeper

import be.seeseemelk.mockbukkit.MockBukkit
import be.seeseemelk.mockbukkit.ServerMock
import org.Fluxoah.gatekeeper.auth.IpConnectionLimiter
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.UUID

class IpConnectionLimiterTest {

    private lateinit var server: ServerMock
    private lateinit var plugin: Gatekeeper
    private lateinit var limiter: IpConnectionLimiter

    @BeforeEach
    fun setUp() {
        server = MockBukkit.mock()
        plugin = MockBukkit.load(Gatekeeper::class.java)
        plugin.configManager.get().set("connections.max-per-ip", 2)
        limiter = IpConnectionLimiter(plugin.configManager)
    }

    @AfterEach
    fun tearDown() {
        MockBukkit.unmock()
    }

    @Test
    fun rejectsConnectionsAboveLimit() {
        val ip = "203.0.113.10"
        val first = UUID.randomUUID()
        val second = UUID.randomUUID()
        val third = UUID.randomUUID()

        assertTrue(limiter.tryAcquire(first, ip))
        assertTrue(limiter.tryAcquire(second, ip))
        assertFalse(limiter.tryAcquire(third, ip))
        assertEquals(2, limiter.count(ip))
    }

    @Test
    fun releasingFreesSlot() {
        val ip = "203.0.113.11"
        val first = UUID.randomUUID()
        val second = UUID.randomUUID()
        val third = UUID.randomUUID()

        assertTrue(limiter.tryAcquire(first, ip))
        assertTrue(limiter.tryAcquire(second, ip))
        limiter.release(first)
        assertTrue(limiter.tryAcquire(third, ip))
        assertEquals(2, limiter.count(ip))
    }

    @Test
    fun zeroDisablesLimit() {
        plugin.configManager.get().set("connections.max-per-ip", 0)
        repeat(100) {
            assertTrue(limiter.tryAcquire(UUID.randomUUID(), "203.0.113.12"))
        }
    }
}
