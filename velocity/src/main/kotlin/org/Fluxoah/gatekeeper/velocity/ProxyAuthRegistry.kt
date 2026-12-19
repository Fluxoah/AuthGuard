package org.Fluxoah.gatekeeper.velocity

import org.Fluxoah.gatekeeper.api.velocity.ProxyAuthState
import org.Fluxoah.gatekeeper.api.velocity.VelocityAuthGuardAPI
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Tracks the authentication state every backend reports over the shared plugin
 * channel. The proxy never decides authentication itself: it only mirrors what
 * the authoritative Paper server said.
 */
class ProxyAuthRegistry : VelocityAuthGuardAPI {

    data class Entry(
            val username: String,
            var authenticated: Boolean,
            var server: String
    )

    private val states = ConcurrentHashMap<UUID, Entry>()

    fun update(playerId: UUID, username: String, authenticated: Boolean, server: String) {
        states.compute(playerId) { _, existing ->
            if (existing == null) {
                Entry(username, authenticated, server)
            } else {
                existing.authenticated = authenticated
                if (server.isNotBlank()) existing.server = server
                Entry(existing.username, existing.authenticated, existing.server)
            }
        }
    }

    fun recordServer(playerId: UUID, server: String) {
        states.computeIfPresent(playerId) { _, existing ->
            existing.server = server
            existing
        }
    }

    fun remove(playerId: UUID) {
        states.remove(playerId)
    }

    fun clear() {
        states.clear()
    }

    fun tracked(): Map<UUID, Entry> = states.toMap()

    override fun state(playerId: UUID): ProxyAuthState {
        val entry = states[playerId] ?: return ProxyAuthState.UNKNOWN
        return if (entry.authenticated) ProxyAuthState.AUTHENTICATED else ProxyAuthState.UNAUTHENTICATED
    }

    override fun username(playerId: UUID): String? = states[playerId]?.username

    override fun serverName(playerId: UUID): String? = states[playerId]?.server
}
