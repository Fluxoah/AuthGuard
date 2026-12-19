package org.Fluxoah.gatekeeper.velocity

import org.Fluxoah.gatekeeper.api.velocity.ProxyAuthState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class ProxyAuthRegistryTest {

    private val registry = ProxyAuthRegistry()

    @Test
    fun unknownUntilBackendReports() {
        val id = UUID.randomUUID()
        assertEquals(ProxyAuthState.UNKNOWN, registry.state(id))
        assertFalse(registry.isAuthenticated(id))
        assertNull(registry.username(id))
    }

    @Test
    fun tracksAuthenticationAndServer() {
        val id = UUID.randomUUID()
        registry.update(id, "Fluxoah", false, "auth")
        assertEquals(ProxyAuthState.UNAUTHENTICATED, registry.state(id))
        assertEquals("Fluxoah", registry.username(id))
        assertEquals("auth", registry.serverName(id))

        registry.update(id, "Fluxoah", true, "auth")
        assertTrue(registry.isAuthenticated(id))

        registry.recordServer(id, "survival")
        assertEquals("survival", registry.serverName(id))
        assertTrue(registry.isAuthenticated(id))
    }

    @Test
    fun removeDropsState() {
        val id = UUID.randomUUID()
        registry.update(id, "Fluxoah", true, "survival")
        registry.remove(id)
        assertEquals(ProxyAuthState.UNKNOWN, registry.state(id))
    }

    @Test
    fun recordServerForUnknownPlayerIsIgnored() {
        val id = UUID.randomUUID()
        registry.recordServer(id, "survival")
        assertEquals(ProxyAuthState.UNKNOWN, registry.state(id))
        assertNull(registry.serverName(id))
    }
}
