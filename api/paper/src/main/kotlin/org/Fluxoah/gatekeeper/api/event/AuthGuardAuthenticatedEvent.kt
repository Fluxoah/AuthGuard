package org.Fluxoah.gatekeeper.api.event

import org.bukkit.event.Event
import org.bukkit.event.HandlerList
import java.util.UUID

/** Fired after a player successfully logs in or registers. */
class AuthGuardAuthenticatedEvent(
        val playerId: UUID,
        val username: String,
        val newAccount: Boolean
) : Event() {

    override fun getHandlers(): HandlerList = HANDLERS

    companion object {
        @JvmStatic
        fun getHandlerList(): HandlerList = HANDLERS

        private val HANDLERS = HandlerList()
    }
}
