package org.Fluxoah.gatekeeper.api.event

import org.bukkit.event.Event
import org.bukkit.event.HandlerList
import java.util.UUID

/** Fired after an account is deleted, by the player or by an administrator. */
class AuthGuardAccountDeleteEvent(
        val playerId: UUID?,
        val username: String
) : Event() {

    override fun getHandlers(): HandlerList = HANDLERS

    companion object {
        @JvmStatic
        fun getHandlerList(): HandlerList = HANDLERS

        private val HANDLERS = HandlerList()
    }
}
