package org.Fluxoah.gatekeeper.velocity

import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.command.CommandExecuteEvent
import com.velocitypowered.api.event.connection.DisconnectEvent
import com.velocitypowered.api.event.connection.PluginMessageEvent
import com.velocitypowered.api.event.player.PlayerChatEvent
import com.velocitypowered.api.event.player.PlayerChooseInitialServerEvent
import com.velocitypowered.api.event.player.ServerConnectedEvent
import com.velocitypowered.api.event.player.ServerPreConnectEvent
import com.velocitypowered.api.proxy.Player
import com.velocitypowered.api.proxy.ProxyServer
import com.velocitypowered.api.proxy.ServerConnection
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier
import com.velocitypowered.api.proxy.server.RegisteredServer
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import org.Fluxoah.gatekeeper.api.velocity.ProxyAuthState
import org.Fluxoah.gatekeeper.protocol.AuthGuardProtocol
import org.Fluxoah.gatekeeper.velocity.config.ProxySettings
import org.slf4j.Logger
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Applies the authentication state reported by backend servers.
 *
 * <p>When an `auth-server` is configured, new players are sent there first. The
 * proxy refuses to move them to a game server until a backend confirms a
 * successful login, and it limits chat/commands in the meantime. If no
 * `auth-server` is configured the proxy only mirrors state and never reroutes
 * or restricts players.</p>
 */
class VelocityListener(
        private val server: ProxyServer,
        private val settings: ProxySettings,
        private val registry: ProxyAuthRegistry,
        private val logger: Logger
) {

    private val channel = MinecraftChannelIdentifier.from(AuthGuardProtocol.CHANNEL)
    private val miniMessage = MiniMessage.miniMessage()

    /** The server a player wanted before being diverted to the auth server. */
    private val intendedServers = ConcurrentHashMap<UUID, String>()

    private fun restrictionsActive(): Boolean =
            settings.enabled && settings.authServer.isNotBlank()

    private fun authServer(): RegisteredServer? =
            settings.authServer.takeIf { it.isNotBlank() }
                    ?.let { server.getServer(it).orElse(null) }

    // ------------------------------------------------------------------
    // Backend -> proxy state updates
    // ------------------------------------------------------------------

    @Subscribe
    fun onPluginMessage(event: PluginMessageEvent) {
        if (event.identifier != channel) return

        // Only backend servers may report authentication. A client that sends
        // this channel is trying to spoof state; swallow the message entirely.
        val source = event.source
        if (source !is ServerConnection) {
            event.setResult(PluginMessageEvent.ForwardResult.handled())
            return
        }

        // Swallow malformed backend payloads too; never forward garbage to the
        // client or to another plugin listening on the channel.
        val message = AuthGuardProtocol.decode(event.data)
        event.setResult(PluginMessageEvent.ForwardResult.handled())
        if (message == null) return

        val player = server.getPlayer(message.playerId).orElse(null)
        if (player == null) {
            if (message.type == AuthGuardProtocol.Type.PLAYER_QUIT) registry.remove(message.playerId)
            return
        }
        if (!player.username.equals(message.username, ignoreCase = true)) {
            logger.warn(
                    "Ignoring auth state for {} sent by {}: username mismatch",
                    message.playerId,
                    source.serverInfo.name
            )
            return
        }

        val currentServer = player.currentServer.map { it.serverInfo.name }.orElse("")
        when (message.type) {
            AuthGuardProtocol.Type.PLAYER_QUIT -> {
                registry.remove(message.playerId)
                intendedServers.remove(message.playerId)
            }

            AuthGuardProtocol.Type.AUTH_STATE -> {
                registry.update(message.playerId, player.username, message.authenticated, currentServer)
                if (message.authenticated) {
                    releaseIfOnAuthServer(player)
                } else {
                    divertToAuthServer(player)
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Routing
    // ------------------------------------------------------------------

    @Subscribe
    fun onChooseInitialServer(event: PlayerChooseInitialServerEvent) {
        if (!restrictionsActive()) return
        val auth = authServer() ?: run {
            logger.warn("authServer '{}' is not registered; letting {} connect normally",
                    settings.authServer, event.player.username)
            return
        }
        if (registry.isAuthenticated(event.player.uniqueId)) {
            return
        }
        val intended = event.initialServer.orElse(null)
                ?: fallbackServer()
                ?: server.allServers.firstOrNull { it.serverInfo.name != auth.serverInfo.name }
        intended?.let { intendedServers[event.player.uniqueId] = it.serverInfo.name }
        event.setInitialServer(auth)
    }

    @Subscribe
    fun onServerPreConnect(event: ServerPreConnectEvent) {
        if (!restrictionsActive()) return
        val player = event.player
        if (registry.isAuthenticated(player.uniqueId)) return

        val target = event.originalServer
        val auth = authServer() ?: return
        if (target.serverInfo.name == auth.serverInfo.name) return

        // Remember where the player actually wanted to go, but do not let an
        // unauthenticated player reach a game server.
        intendedServers[player.uniqueId] = target.serverInfo.name
        if (settings.enforceAuthServer) {
            event.result = ServerPreConnectEvent.ServerResult.allowed(auth)
        }
    }

    @Subscribe
    fun onServerConnected(event: ServerConnectedEvent) {
        val player = event.player
        val serverName = event.server.serverInfo.name
        registry.recordServer(player.uniqueId, serverName)
        if (!restrictionsActive()) return
        if (!registry.isAuthenticated(player.uniqueId)) return
        val auth = authServer() ?: return
        if (serverName == auth.serverInfo.name) releaseIfOnAuthServer(player)
    }

    @Subscribe
    fun onDisconnect(event: DisconnectEvent) {
        registry.remove(event.player.uniqueId)
        intendedServers.remove(event.player.uniqueId)
    }

    private fun divertToAuthServer(player: Player) {
        if (!restrictionsActive()) return
        val auth = authServer() ?: return
        val current = player.currentServer.map { it.serverInfo.name }.orElse("")
        if (current == auth.serverInfo.name) return
        player.createConnectionRequest(auth).connect()
    }

    private fun releaseIfOnAuthServer(player: Player) {
        if (!restrictionsActive()) return
        if (registry.state(player.uniqueId) != ProxyAuthState.AUTHENTICATED) return
        val auth = authServer() ?: return
        val current = player.currentServer.map { it.serverInfo.name }.orElse("")
        if (current != auth.serverInfo.name) return

        val targetName = intendedServers.remove(player.uniqueId)
                ?: fallbackServer()?.serverInfo?.name
                ?: server.allServers
                        .filter { it.serverInfo.name != auth.serverInfo.name }
                        .map { it.serverInfo.name }
                        .firstOrNull()
                ?: return
        val target = server.getServer(targetName).orElse(null) ?: return
        player.createConnectionRequest(target).connect()
    }

    private fun fallbackServer(): RegisteredServer? =
            settings.fallbackServer.takeIf { it.isNotBlank() }
                    ?.let { server.getServer(it).orElse(null) }

    // ------------------------------------------------------------------
    // Restrictions while unauthenticated
    // ------------------------------------------------------------------

    @Subscribe
    fun onChat(event: PlayerChatEvent) {
        if (!restrictionsActive() || !settings.restrictChat) return
        if (registry.isAuthenticated(event.player.uniqueId)) return
        // Deny the line so the blocked notice is not broadcast as chat, then
        // send the styled reason privately to the player who tried to talk.
        event.player.sendMessage(component(settings.messages.chatBlocked))
        event.setResult(PlayerChatEvent.ChatResult.denied())
    }

    @Subscribe
    fun onCommand(event: CommandExecuteEvent) {
        if (!restrictionsActive() || !settings.restrictCommands) return
        val player = event.commandSource as? Player ?: return
        if (registry.isAuthenticated(player.uniqueId)) return
        val alias = event.command.trimStart('/').substringBefore(' ').lowercase()
        if (settings.allowedCommand(alias)) return
        player.sendMessage(component(settings.messages.commandBlocked))
        event.result = CommandExecuteEvent.CommandResult.denied()
    }

    private fun component(text: String): Component = miniMessage.deserialize(text)
}
