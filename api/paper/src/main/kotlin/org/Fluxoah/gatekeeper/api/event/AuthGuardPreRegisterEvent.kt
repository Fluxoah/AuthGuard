package org.Fluxoah.gatekeeper.api.event

import org.bukkit.entity.Player
import org.bukkit.event.Cancellable
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * Fired before AuthGuard creates an account. Cancelling it aborts registration
 * before the password is hashed.
 */
class AuthGuardPreRegisterEvent(
        val player: Player,
        val username: String
) : Event(), Cancellable {

    private var cancelled = false

    override fun isCancelled(): Boolean = cancelled

    override fun setCancelled(cancel: Boolean) {
        cancelled = cancel
    }

    override fun getHandlers(): HandlerList = HANDLERS

    companion object {
        @JvmStatic
        fun getHandlerList(): HandlerList = HANDLERS

        private val HANDLERS = HandlerList()
    }
}
