package org.Fluxoah.gatekeeper.velocity.config

import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

/**
 * Proxy configuration loaded from `plugins/authguard/config.json`.
 *
 * <p>Every field is optional in the file. Missing values fall back to the
 * defaults below, so an older or hand-trimmed config never stops the proxy from
 * starting. Unknown fields are left alone when the file is rewritten.</p>
 */
class ProxySettings private constructor(private val file: Path) {

    var enabled: Boolean = true
    var authServer: String = ""
    var fallbackServer: String = ""
    var enforceAuthServer: Boolean = true
    var restrictChat: Boolean = true
    var restrictCommands: Boolean = true
    var allowedCommands: MutableList<String> = mutableListOf(
            "login", "register", "authguard", "ag", "velocity", "server"
    )
    var messages: ProxyMessages = ProxyMessages()

    /** Parsed file kept as a base when saving, so user-added keys survive reloads. */
    private var rawRoot: JsonObject = JsonObject()

    fun reload() {
        if (!Files.isRegularFile(file)) {
            rawRoot = JsonObject()
            save()
            return
        }
        val text = Files.readString(file, StandardCharsets.UTF_8)
        val root = try {
            JsonParser.parseString(text).asJsonObject
        } catch (_: Exception) {
            rawRoot = JsonObject()
            save()
            return
        }
        rawRoot = JsonParser.parseString(root.toString()).asJsonObject
        enabled = root.boolean("enabled", enabled)
        authServer = root.string("authServer", authServer)
        fallbackServer = root.string("fallbackServer", fallbackServer)
        enforceAuthServer = root.boolean("enforceAuthServer", enforceAuthServer)
        restrictChat = root.boolean("restrictChat", restrictChat)
        restrictCommands = root.boolean("restrictCommands", restrictCommands)

        val commands = root.getAsJsonArray("allowedCommands")
        if (commands != null) {
            allowedCommands = commands
                    .mapNotNull { if (it.isJsonPrimitive) it.asString else null }
                    .map { it.lowercase() }
                    .toMutableList()
        }

        val messageObject = root.getAsJsonObject("messages")
        if (messageObject != null) {
            messages = ProxyMessages(
                    notAuthenticated = messageObject.string(
                            "notAuthenticated", messages.notAuthenticated
                    ),
                    chatBlocked = messageObject.string("chatBlocked", messages.chatBlocked),
                    commandBlocked = messageObject.string(
                            "commandBlocked", messages.commandBlocked
                    ),
                    authServerMissing = messageObject.string(
                            "authServerMissing", messages.authServerMissing
                    ),
                    alreadyAuthenticated = messageObject.string(
                            "alreadyAuthenticated", messages.alreadyAuthenticated
                    ),
                    noPermission = messageObject.string(
                            "noPermission", messages.noPermission
                    ),
                    reloaded = messageObject.string("reloaded", messages.reloaded),
                    usage = messageObject.string("usage", messages.usage),
                    status = messageObject.string("status", messages.status),
                    statusEntry = messageObject.string("statusEntry", messages.statusEntry),
                    statusAuthenticated = messageObject.string(
                            "statusAuthenticated", messages.statusAuthenticated
                    ),
                    statusPending = messageObject.string(
                            "statusPending", messages.statusPending
                    ),
                    statusUnconfigured = messageObject.string(
                            "statusUnconfigured", messages.statusUnconfigured
                    ),
                    version = messageObject.string("version", messages.version)
            )
        }
    }

    /** Rewrites the file using the current values so users can discover every key. */
    fun save() {
        try {
            Files.createDirectories(file.parent)
            val root = rawRoot
            root.addProperty("enabled", enabled)
            root.addProperty("authServer", authServer)
            root.addProperty("fallbackServer", fallbackServer)
            root.addProperty("enforceAuthServer", enforceAuthServer)
            root.addProperty("restrictChat", restrictChat)
            root.addProperty("restrictCommands", restrictCommands)
            root.add("allowedCommands", gson.toJsonTree(allowedCommands))
            val messageObject = root.get("messages") as? JsonObject ?: JsonObject().also {
                root.add("messages", it)
            }
            val currentMessages = gson.toJsonTree(messages).asJsonObject
            for ((key, value) in currentMessages.entrySet()) {
                messageObject.add(key, value)
            }
            Files.writeString(
                    file,
                    gson.toJson(root) + "\n",
                    StandardCharsets.UTF_8
            )
        } catch (_: Exception) {
            // A read-only data directory must not stop the proxy.
        }
    }

    fun allowedCommand(alias: String): Boolean {
        val normalized = alias.trim().trimStart('/').substringAfterLast(':').lowercase()
        return allowedCommands.any {
            it.trim().substringAfterLast(':').lowercase() == normalized
        }
    }

    companion object {
        private val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()

        fun load(dataDirectory: Path): ProxySettings {
            val settings = ProxySettings(dataDirectory.resolve("config.json"))
            settings.reload()
            if (!Files.isRegularFile(settings.file)) settings.save()
            return settings
        }
    }
}

data class ProxyMessages(
        val notAuthenticated: String =
                "<red>You must log in before you can do that.</red>",
        val chatBlocked: String =
                "<red>Chat is locked until you log in.</red> <gray>Use</gray> <white>/login \\<password></white> <gray>or</gray> <white>/register \\<password> \\<password></white><gray>.</gray>",
        val commandBlocked: String =
                "<red>That command is locked until you log in.</red>",
        val authServerMissing: String =
                "<red>AuthGuard is misconfigured: the auth server is not available.</red>",
        val alreadyAuthenticated: String =
                "<gray>You are already logged in.</gray>",
        val noPermission: String =
                "<red>You do not have permission to use this command.</red>",
        val reloaded: String =
                "<aqua>AuthGuard Velocity configuration reloaded.</aqua>",
        val usage: String =
                "<gray>Usage:</gray> <white>/authguard \\<status|reload|version></white>",
        val status: String =
                "<aqua>AuthGuard</aqua> <gray>-</gray> tracked=<white>{tracked}</white>" +
                        " authenticated=<white>{authenticated}</white>" +
                        " pending=<white>{pending}</white>" +
                        " auth-server={authServer}" +
                        " online=<white>{online}</white>",
        val statusEntry: String =
                "<gray> -</gray> <white>{username}</white> <dark_gray>{id}</dark_gray> {state}",
        val statusAuthenticated: String = "<green>authenticated</green>",
        val statusPending: String = "<yellow>pending</yellow>",
        val statusUnconfigured: String = "<red>not configured</red>",
        val version: String = "<gray>AuthGuard Velocity</gray> <white>{version}</white>"
)

private fun JsonObject.boolean(path: String, def: Boolean): Boolean {
    val element = get(path) ?: return def
    return if (element.isJsonPrimitive && element.asJsonPrimitive.isBoolean) element.asBoolean else def
}

private fun JsonObject.string(path: String, def: String): String {
    val element = get(path) ?: return def
    return if (element.isJsonPrimitive && element.asJsonPrimitive.isString) element.asString else def
}
