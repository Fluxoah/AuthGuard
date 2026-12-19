package org.Fluxoah.gatekeeper.integration

import org.Fluxoah.gatekeeper.api.AuthGuardAPI
import org.Fluxoah.gatekeeper.auth.AuthManager
import java.util.UUID

/** Adapter that exposes [AuthManager] through the public API contract. */
class AuthGuardApiImpl(private val auth: AuthManager) : AuthGuardAPI {

    override fun isAuthenticated(playerId: UUID): Boolean = auth.isAuthenticated(playerId)

    override fun isPending(playerId: UUID): Boolean = auth.isPendingById(playerId)

    override fun isRegistered(username: String): Boolean = auth.isRegistered(username)

    override fun lastKnownUsername(playerId: UUID): String? = auth.lastKnownUsername(playerId)
}
