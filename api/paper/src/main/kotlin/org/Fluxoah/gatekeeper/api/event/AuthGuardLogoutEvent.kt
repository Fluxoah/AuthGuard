package org.Fluxoah.gatekeeper.api.event

import org.bukkit.event.Event
import org.bukkit.event.HandlerList
import java.util.UUID

/** Fired after a player logs out and becomes unauthenticated again. */
class AuthGuardLogoutEvent(
        val playerId: UUID,
        val username: String
) : Event() {

    override fun getHandlers(): HandlerList = HANDLERS

    companion object {
        @JvmStatic
        fun getHandlerList(): HandlerList = HANDLERS

        private val HANDLERS = HandlerList()
    }
}
