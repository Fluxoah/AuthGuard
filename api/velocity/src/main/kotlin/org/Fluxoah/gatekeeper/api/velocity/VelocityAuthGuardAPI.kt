package org.Fluxoah.gatekeeper.api.velocity

import java.util.UUID

/** Authentication state as seen by the Velocity proxy. */
enum class ProxyAuthState {
    /** No backend has reported on this player yet. */
    UNKNOWN,

    /** The player must still log in or register. */
    UNAUTHENTICATED,

    /** A backend confirmed a successful login or session restore. */
    AUTHENTICATED
}

/**
 * Read-only proxy-side view of player authentication. Backends push updates
 * over the `authguard:main` plugin channel.
 */
interface VelocityAuthGuardAPI {

    fun state(playerId: UUID): ProxyAuthState

    fun isAuthenticated(playerId: UUID): Boolean = state(playerId) == ProxyAuthState.AUTHENTICATED

    fun username(playerId: UUID): String?

    fun serverName(playerId: UUID): String?
}

object AuthGuardVelocityProvider {

    @Volatile
    private var api: VelocityAuthGuardAPI? = null

    fun get(): VelocityAuthGuardAPI? = api

    fun register(instance: VelocityAuthGuardAPI) {
        api = instance
    }

    fun unregister(instance: VelocityAuthGuardAPI) {
        if (api === instance) api = null
    }
}
