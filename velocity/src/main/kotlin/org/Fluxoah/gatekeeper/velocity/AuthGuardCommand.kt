package org.Fluxoah.gatekeeper.velocity

import com.velocitypowered.api.command.CommandSource
import com.velocitypowered.api.command.SimpleCommand
import com.velocitypowered.api.proxy.ProxyServer
import net.kyori.adventure.text.minimessage.MiniMessage
import org.Fluxoah.gatekeeper.velocity.config.ProxySettings

/**
 * `/authguard` proxy command: status, reload and version.
 *
 * <p>Player-facing auth (`/login`, `/register`) stays on the backend so the
 * password is never seen by the proxy.</p>
 */
class AuthGuardCommand(
        private val server: ProxyServer,
        private val settings: ProxySettings,
        private val registry: ProxyAuthRegistry,
        private val version: String
) : SimpleCommand {

    private val mini = MiniMessage.miniMessage()

    override fun execute(invocation: SimpleCommand.Invocation) {
        val source = invocation.source()
        if (!source.hasPermission("authguard.admin")) {
            source.sendMessage(render(settings.messages.noPermission))
            return
        }
        val args = invocation.arguments()
        when (args.firstOrNull()?.lowercase()) {
            null, "status" -> status(source)
            "reload" -> {
                settings.reload()
                source.sendMessage(render(settings.messages.reloaded))
            }
            "version" -> source.sendMessage(
                    render(settings.messages.version, mapOf("version" to version))
            )
            else -> source.sendMessage(render(settings.messages.usage))
        }
    }

    override fun suggest(invocation: SimpleCommand.Invocation): List<String> {
        if (!invocation.source().hasPermission("authguard.admin")) return emptyList()
        return listOf("status", "reload", "version")
    }

    private fun status(source: CommandSource) {
        val tracked = registry.tracked()
        val authenticated = tracked.values.count { it.authenticated }
        val pending = tracked.size - authenticated
        val authServer = if (settings.authServer.isBlank()) {
            settings.messages.statusUnconfigured
        } else {
            "<white>${settings.authServer}</white>"
        }
        source.sendMessage(render(
                settings.messages.status,
                mapOf(
                        "tracked" to tracked.size.toString(),
                        "authenticated" to authenticated.toString(),
                        "pending" to pending.toString(),
                        "authServer" to authServer,
                        "online" to server.playerCount.toString()
                )
        ))
        tracked.entries.take(20).forEach { (id, entry) ->
            val state = if (entry.authenticated) {
                settings.messages.statusAuthenticated
            } else {
                settings.messages.statusPending
            }
            source.sendMessage(render(
                    settings.messages.statusEntry,
                    mapOf(
                            "username" to entry.username,
                            "id" to id.toString(),
                            "state" to state
                    )
            ))
        }
    }

    private fun render(template: String, placeholders: Map<String, String> = emptyMap()): net.kyori.adventure.text.Component {
        var text = template
        placeholders.forEach { (key, value) -> text = text.replace("{$key}", value) }
        return mini.deserialize(text)
    }
}
