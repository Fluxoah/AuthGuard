package org.Fluxoah.gatekeeper.integration

import org.Fluxoah.gatekeeper.Gatekeeper
import org.Fluxoah.gatekeeper.protocol.AuthGuardProtocol
import org.bukkit.entity.Player

/**
 * Sends authentication state changes to a Velocity proxy over the shared
 * plugin-message channel. On a standalone server the channel is registered but
 * no proxy receives anything, which is harmless.
 */
class AuthMessenger(private val plugin: Gatekeeper) {

    private val channel = AuthGuardProtocol.CHANNEL

    @Volatile
    private var registered = false

    fun register() {
        if (registered) return
        try {
            plugin.server.messenger.registerOutgoingPluginChannel(plugin, channel)
            registered = true
        } catch (e: Exception) {
            plugin.logger.warning("Could not register proxy messaging channel: ${e.message}")
        }
    }

    fun unregister() {
        if (!registered) return
        try {
            plugin.server.messenger.unregisterOutgoingPluginChannel(plugin, channel)
        } catch (_: Exception) {
        }
        registered = false
    }

    fun publishState(player: Player, authenticated: Boolean) {
        publish(
                player,
                AuthGuardProtocol.Type.AUTH_STATE,
                authenticated
        )
    }

    fun publishQuit(player: Player) {
        publish(player, AuthGuardProtocol.Type.PLAYER_QUIT, false)
    }

    private fun publish(player: Player, type: AuthGuardProtocol.Type, authenticated: Boolean) {
        if (!registered || !player.isOnline) return
        val message = AuthGuardProtocol.Message(
                type = type,
                playerId = player.uniqueId,
                username = player.name,
                authenticated = authenticated,
                server = "",
                onlineMode = try {
                    plugin.server.onlineMode
                } catch (_: Throwable) {
                    false
                },
                sessionsEnabled = plugin.configManager.getBoolean("sessions.enabled", true)
        )
        try {
            player.sendPluginMessage(plugin, channel, AuthGuardProtocol.encode(message))
        } catch (_: Exception) {
            // Proxy messaging is optional; never let it break authentication.
        }
    }
}
