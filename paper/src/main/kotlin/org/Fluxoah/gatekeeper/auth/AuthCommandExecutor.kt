package org.Fluxoah.gatekeeper.auth

import org.Fluxoah.gatekeeper.permissions.Permissions
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player
import java.util.Locale

class AuthCommandExecutor(private val auth: AuthManager) : CommandExecutor, TabCompleter {

    private data class SubCommand(
            val name: String,
            val permission: String,
            val playerOnly: Boolean,
            val needsTarget: Boolean
    )

    override fun onCommand(
            sender: CommandSender,
            command: Command,
            label: String,
            args: Array<out String>
    ): Boolean {
        val name = canonical(command, label)
        if (!auth.plugin.configManager.isCommandEnabled(name)) {
            auth.messages.send(sender, "error.command-disabled", mapOf("command" to name))
            return true
        }
        when (name) {
            "register" -> handleRegister(sender, args)
            "login" -> handleLogin(sender, args)
            "changepassword" -> handleChangePassword(sender, args)
            "logout" -> handleLogout(sender)
            "unregister" -> handleUnregister(sender)
            "auth" -> handleAuth(sender, args)
            else -> auth.messages.send(sender, "error.unknown-command", mapOf())
        }
        return true
    }

    private fun handleRegister(sender: CommandSender, args: Array<out String>) {
        val p = player(sender) ?: return
        if (!useAllowed(sender, Permissions.COMMAND_REGISTER)) return
        if (args.size != 2) {
            auth.messages.send(p, "register.usage")
            return
        }
        auth.doRegister(p, args[0], args[1])
    }

    private fun handleLogin(sender: CommandSender, args: Array<out String>) {
        val p = player(sender) ?: return
        if (!useAllowed(sender, Permissions.COMMAND_LOGIN)) return
        if (args.size != 1) {
            auth.messages.send(p, "login.usage")
            return
        }
        auth.doLogin(p, args[0])
    }

    /**
     * Admin shortcut for `/auth changepassword <player> <newPassword>`.
     * Normal players never get this command; the permission is checked here and
     * again by Bukkit from the `permission` entry in plugin.yml.
     */
    private fun handleChangePassword(sender: CommandSender, args: Array<out String>) {
        if (!useAllowed(sender, Permissions.ADMIN_RESETPASSWORD)) return
        if (args.size != 2) {
            auth.messages.send(sender, "changepassword.usage")
            return
        }
        val target = args[0]
        val newPassword = args[1]
        auth.adminForceChangePassword(target, newPassword) { changed ->
            if (changed) {
                auth.messages.send(sender, "admin.force-password-changed", mapOf("player" to target))
            } else {
                auth.messages.send(sender, "admin.not-registered", mapOf("player" to target))
            }
        }
    }

    private fun handleLogout(sender: CommandSender) {
        val p = player(sender) ?: return
        if (!useAllowed(sender, Permissions.COMMAND_LOGOUT)) return
        auth.doLogout(p)
    }

    private fun handleUnregister(sender: CommandSender) {
        val p = player(sender) ?: return
        if (!useAllowed(sender, Permissions.COMMAND_UNREGISTER)) return
        auth.doUnregister(p)
    }

    private fun handleAuth(sender: CommandSender, args: Array<out String>) {
        if (!useAllowed(sender, Permissions.COMMAND_AUTH)) return
        if (args.isEmpty()) {
            val key = if (sender.hasPermission(Permissions.ADMIN)) "auth.admin-info" else "auth.info"
            auth.messages.send(sender, key, mapOf())
            return
        }
        val name = args[0].lowercase(Locale.ROOT)
        val sub = find(name)
        if (sub == null) {
            auth.messages.send(sender, "auth.unknown-subcommand", mapOf("subcommand" to args[0]))
            return
        }
        if (!sender.hasPermission(sub.permission)) {
            auth.messages.send(sender, "error.no-permission", mapOf())
            return
        }
        val player = sender as? Player
        if (sub.playerOnly && player == null) {
            auth.messages.send(sender, "auth.players-only", mapOf())
            return
        }
        var target: String? = null
        if (sub.needsTarget) {
            if (args.size < 2) {
                auth.messages.send(
                        sender, "auth.usage",
                        mapOf("usage" to "/auth ${sub.name} <player>")
                )
                return
            }
            target = args[1]
        }
        val finalTarget = target ?: ""
        when (sub.name) {
            "help" -> sendHelp(sender)
            "reload" -> {
                auth.reload()
                auth.messages.send(sender, "admin.reload", mapOf())
            }
            "setspawn" -> {
                auth.adminSetSpawn(player!!, false)
                auth.messages.send(player, "admin.setspawn")
            }
            "setfallbackspawn" -> {
                auth.adminSetSpawn(player!!, true)
                auth.messages.send(player, "admin.setfallbackspawn")
            }
            "status" -> {
                val status = auth.status(finalTarget)
                if (status == null) {
                    auth.messages.send(sender, "admin.not-registered", mapOf("player" to finalTarget))
                } else {
                    auth.messages.send(
                            sender, "admin.status",
                            mapOf("player" to finalTarget, "status" to status)
                    )
                }
            }
            "unregister" -> {
                if (auth.adminUnregister(finalTarget)) {
                    auth.messages.send(sender, "admin.unregistered", mapOf("player" to finalTarget))
                } else {
                    auth.messages.send(sender, "admin.not-registered", mapOf("player" to finalTarget))
                }
            }
            "resetpassword" -> auth.adminResetPassword(finalTarget) { temp ->
                if (temp == null) {
                    auth.messages.send(
                            sender, "admin.not-registered",
                            mapOf("player" to finalTarget)
                    )
                } else {
                    auth.messages.send(
                            sender, "admin.password-reset-sender",
                            mapOf("player" to finalTarget, "password" to temp)
                    )
                }
            }
            "changepassword", "forcechangepassword" -> {
                if (args.size < 3) {
                    auth.messages.send(
                            sender, "auth.usage",
                            mapOf("usage" to "/auth changepassword <player> <newPassword>")
                    )
                    return
                }
                val newPassword = args[2]
                auth.adminForceChangePassword(finalTarget, newPassword) { changed ->
                    if (changed) {
                        auth.messages.send(
                                sender, "admin.force-password-changed",
                                mapOf("player" to finalTarget)
                        )
                    } else {
                        auth.messages.send(
                                sender, "admin.not-registered",
                                mapOf("player" to finalTarget)
                        )
                    }
                }
            }
            "seepassword" -> auth.messages.send(
                    sender, "admin.password-cannot-view", mapOf("player" to finalTarget)
            )
            "unlock" -> {
                if (auth.adminUnlock(finalTarget)) {
                    auth.messages.send(sender, "admin.unlocked", mapOf("player" to finalTarget))
                } else {
                    auth.messages.send(sender, "admin.not-registered", mapOf("player" to finalTarget))
                }
            }
            "revoke" -> {
                if (auth.adminRevoke(finalTarget)) {
                    auth.messages.send(sender, "admin.revoked", mapOf("player" to finalTarget))
                } else {
                    auth.messages.send(sender, "admin.not-registered", mapOf("player" to finalTarget))
                }
            }
            else -> auth.messages.send(
                    sender, "auth.unknown-subcommand", mapOf("subcommand" to args[0])
            )
        }
    }

    override fun onTabComplete(
            sender: CommandSender,
            command: Command,
            alias: String,
            args: Array<out String>
    ): List<String> {
        val name = canonical(command, alias)
        if (name == "changepassword") {
            if (!sender.hasPermission(Permissions.ADMIN_RESETPASSWORD)) return emptyList()
            if (args.size != 1) return emptyList()
            return filter(Bukkit.getOnlinePlayers().map { it.name }, args[0])
        }
        if (name != "auth") return emptyList()
        if (!auth.plugin.configManager.isCommandEnabled("auth")) return emptyList()
        if (!sender.hasPermission(Permissions.COMMAND_AUTH)) return emptyList()
        if (args.size == 1) {
            val names = SUB_COMMANDS
                    .filter { sender.hasPermission(it.permission) }
                    .map { it.name }
            return filter(names, args[0])
        }
        if (args.size == 2) {
            val sub = find(args[0].lowercase(Locale.ROOT))
            if (sub == null || !sub.needsTarget || !sender.hasPermission(sub.permission)) {
                return emptyList()
            }
            return filter(Bukkit.getOnlinePlayers().map { it.name }, args[1])
        }
        return emptyList()
    }

    /** Sends the admin help lines the sender is actually allowed to use. */
    private fun sendHelp(sender: CommandSender) {
        auth.messages.send(sender, "admin.help-header", mapOf())
        if (sender.hasPermission(Permissions.ADMIN_RELOAD)) auth.messages.send(sender, "admin.help-reload")
        if (sender.hasPermission(Permissions.ADMIN_SETSPAWN)) {
            auth.messages.send(sender, "admin.help-setspawn")
            auth.messages.send(sender, "admin.help-setfallbackspawn")
        }
        if (sender.hasPermission(Permissions.ADMIN_STATUS)) {
            auth.messages.send(sender, "admin.help-status")
            auth.messages.send(sender, "admin.help-seepassword")
        }
        if (sender.hasPermission(Permissions.ADMIN_UNREGISTER)) auth.messages.send(sender, "admin.help-unregister")
        if (sender.hasPermission(Permissions.ADMIN_RESETPASSWORD)) {
            auth.messages.send(sender, "admin.help-resetpassword")
            auth.messages.send(sender, "admin.help-changepassword")
            auth.messages.send(sender, "admin.help-forcepw")
        }
        if (sender.hasPermission(Permissions.ADMIN_UNLOCK)) auth.messages.send(sender, "admin.help-unlock")
        if (sender.hasPermission(Permissions.ADMIN_REVOKE)) auth.messages.send(sender, "admin.help-revoke")
    }

    private fun find(name: String): SubCommand? = SUB_COMMANDS.firstOrNull { it.name == name }

    private fun filter(options: List<String>, prefix: String): List<String> {
        val lower = prefix.lowercase(Locale.ROOT)
        return options.filter { it.lowercase(Locale.ROOT).startsWith(lower) }
    }

    private fun player(sender: CommandSender): Player? {
        val p = sender as? Player
        if (p == null) auth.messages.send(sender, "auth.players-only", mapOf())
        return p
    }

    private fun useAllowed(sender: CommandSender, permission: String): Boolean {
        if (sender.hasPermission(permission)) return true
        auth.messages.send(sender, "error.no-permission", mapOf())
        return false
    }

    private fun canonical(command: Command, label: String): String =
            when (label.lowercase(Locale.ROOT)) {
                "reg" -> "register"
                "l" -> "login"
                "changepass", "cp" -> "changepassword"
                "lo" -> "logout"
                "unreg" -> "unregister"
                "authguard", "ag" -> "auth"
                else -> command.name.lowercase(Locale.ROOT)
            }

    private companion object {
        private val SUB_COMMANDS = listOf(
                SubCommand("help", Permissions.ADMIN, false, false),
                SubCommand("reload", Permissions.ADMIN_RELOAD, false, false),
                SubCommand("setspawn", Permissions.ADMIN_SETSPAWN, true, false),
                SubCommand("setfallbackspawn", Permissions.ADMIN_SETSPAWN, true, false),
                SubCommand("status", Permissions.ADMIN_STATUS, false, true),
                SubCommand("unregister", Permissions.ADMIN_UNREGISTER, false, true),
                SubCommand("resetpassword", Permissions.ADMIN_RESETPASSWORD, false, true),
                SubCommand("changepassword", Permissions.ADMIN_RESETPASSWORD, false, true),
                SubCommand("forcechangepassword", Permissions.ADMIN_RESETPASSWORD, false, true),
                SubCommand("seepassword", Permissions.ADMIN_STATUS, false, true),
                SubCommand("unlock", Permissions.ADMIN_UNLOCK, false, true),
                SubCommand("revoke", Permissions.ADMIN_REVOKE, false, true)
        )
    }
}
