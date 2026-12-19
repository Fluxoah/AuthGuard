package org.Fluxoah.gatekeeper.api

import java.util.UUID

/**
 * Read-only view of AuthGuard's authentication state.
 *
 * <p>Other plugins should obtain this through [AuthGuardProvider] after
 * AuthGuard enables and must not hold on to it across a reload.</p>
 */
interface AuthGuardAPI {

    fun isAuthenticated(playerId: UUID): Boolean

    fun isPending(playerId: UUID): Boolean

    fun isRegistered(username: String): Boolean

    fun lastKnownUsername(playerId: UUID): String?
}

object AuthGuardProvider {

    @Volatile
    private var api: AuthGuardAPI? = null

    @JvmStatic
    fun get(): AuthGuardAPI? = api

    @JvmStatic
    fun register(instance: AuthGuardAPI) {
        api = instance
    }

    @JvmStatic
    fun unregister(instance: AuthGuardAPI) {
        if (api === instance) api = null
    }
}
