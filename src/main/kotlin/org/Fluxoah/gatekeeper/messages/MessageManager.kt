package org.Fluxoah.gatekeeper.messages

import org.Fluxoah.gatekeeper.Gatekeeper
import org.bukkit.ChatColor
import org.bukkit.command.CommandSender
import org.bukkit.configuration.file.FileConfiguration
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.lang.reflect.Method
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * Loads `messages.yml` and renders MiniMessage text for every server type.
 *
 * When Adventure is available, MiniMessage components are sent directly. On
 * servers without Adventure, messages are converted to legacy section codes
 * instead, so colours still render on Paper, Purpur, Spigot, Bukkit and Folia.
 */
class MessageManager(private val plugin: Gatekeeper) {

    private lateinit var messages: FileConfiguration

    // Adventure is resolved reflectively so older/plain servers that do not ship
    // MiniMessage still work through the built-in tag translator below.
    private var miniMessage: Any? = null
    private var miniDeserialize: Method? = null
    private var sendComponent: Method? = null

    init {
        initAdventure()
    }

    private fun initAdventure() {
        miniMessage = null
        miniDeserialize = null
        sendComponent = null
        try {
            val component = Class.forName("net.kyori.adventure.text.Component")
            val mini = Class.forName("net.kyori.adventure.text.minimessage.MiniMessage")
            miniMessage = mini.getMethod("miniMessage").invoke(null)
            miniDeserialize = mini.getMethod("deserialize", String::class.java)
            val audience = Class.forName("net.kyori.adventure.audience.Audience")
            sendComponent = audience.getMethod("sendMessage", component)
        } catch (_: Throwable) {
            miniMessage = null
            miniDeserialize = null
            sendComponent = null
        }
    }

    fun load() {
        val f = File(plugin.dataFolder, "messages.yml")
        if (!f.exists()) plugin.saveResource("messages.yml", false)
        messages = YamlConfiguration.loadConfiguration(f)

        // Migrate before merging defaults: mergeDefaults would otherwise add the
        // current messages-version and skip the upgrade.
        var changed = migrate(f)
        changed = mergeDefaults() || changed
        if (changed) {
            try {
                messages.save(f)
            } catch (e: Exception) {
                plugin.logger.warning("Could not update messages.yml: ${e.message}")
            }
        }
    }

    /**
     * Adds keys that are new in the shipped messages.yml without overwriting
     * anything the server owner already customised.
     */
    private fun mergeDefaults(): Boolean {
        var changed = false
        val defaults = loadDefaults() ?: return false
        for (key in defaults.getKeys(true)) {
            if (defaults.isConfigurationSection(key)) continue
            if (!messages.isSet(key)) {
                messages.set(key, defaults.get(key))
                changed = true
            }
        }
        return changed
    }

    private fun loadDefaults(): YamlConfiguration? {
        try {
            val input: InputStream = plugin.getResource("messages.yml") ?: return null
            return input.use {
                YamlConfiguration.loadConfiguration(InputStreamReader(it, StandardCharsets.UTF_8))
            }
        } catch (_: Exception) {
            // A broken/absent resource should never stop the plugin loading.
            return null
        }
    }

    /**
     * Upgrades older messages files. Files that still use a shipped prefix are
     * replaced with the updated defaults (after taking a backup); files with a
     * custom prefix keep their text but get literal placeholders repaired.
     */
    private fun migrate(file: File): Boolean {
        // Always repair literal placeholders, even for files that already claim
        // the current version: a hand-edited <password> would otherwise lose its
        // text on servers without Adventure.
        var changed = repairLiteralPlaceholders()

        val version = messages.getInt("messages-version", 0)
        if (version >= MESSAGES_VERSION) return changed

        val prefix = messages.getString("prefix", "") ?: ""
        val defaults = loadDefaults()
        if (version < 3 && isShippedPrefix(prefix) && isOldShippedDefaults() && defaults != null) {
            // Pristine file from an older build: replace it so the new theme,
            // escaped placeholders and new keys are all picked up.
            backup(file)
            messages = defaults
            messages.set("messages-version", MESSAGES_VERSION)
            return true
        }

        if (isShippedPrefix(prefix)) {
            messages.set("prefix", DEFAULT_PREFIX)
        }
        messages.set("messages-version", MESSAGES_VERSION)
        return true
    }

    /** @return true when the file still matches the shipped v2 messages. */
    private fun isOldShippedDefaults(): Boolean =
            V2_REGISTER_USAGE == messages.getString("register.usage") &&
                    V2_LOGIN_USAGE == messages.getString("login.usage")

    private fun isShippedPrefix(prefix: String?): Boolean =
            prefix.isNullOrEmpty() ||
                    DEFAULT_PREFIX == prefix ||
                    prefix in OLD_PREFIXES

    /** Escapes literal `<password>`-style placeholders in custom files. */
    private fun repairLiteralPlaceholders(): Boolean {
        var changed = false
        for (key in messages.getKeys(true)) {
            if (messages.isConfigurationSection(key)) continue
            val value = messages.get(key)
            if (value !is String) continue
            val fixed = LITERAL_PLACEHOLDER.matcher(value).replaceAll("\\\\<\$1>")
            if (fixed != value) {
                messages.set(key, fixed)
                changed = true
            }
        }
        return changed
    }

    private fun backup(file: File) {
        try {
            val backup = File(file.parentFile, "messages.yml.bak")
            if (!backup.exists()) {
                Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (_: Exception) {
            // Backup is best-effort; never block a message upgrade.
        }
    }

    fun reload() = load()

    fun raw(key: String): String =
            messages.getString(key, "<red>Missing message: $key</red>") ?: "<red>Missing message: $key</red>"

    fun raw(key: String, def: String): String = messages.getString(key, def) ?: def

    /** Parses MiniMessage into a component, or `null` when unavailable. */
    fun parse(text: String): Any? {
        val message = miniMessage ?: return null
        val deserialize = miniDeserialize ?: return null
        return try {
            deserialize.invoke(message, text)
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Renders MiniMessage (or `&` codes) into a legacy section string.
     *
     * Only the built-in tag translator is used: it does not depend on any
     * specific Adventure version, so colours are consistent on Paper, Spigot,
     * Bukkit and Folia.
     */
    fun legacyText(text: String?): String {
        if (text == null) return ""
        // Plain text and & codes do not need MiniMessage, so skip it entirely.
        if (!text.contains('<')) return ChatColor.translateAlternateColorCodes('&', text)
        return fallback(text)
    }

    /**
     * Fallback used when Adventure/MiniMessage is missing or rejects the text:
     * translate the common MiniMessage tags, then `&` codes, then drop anything
     * still tag-shaped so no raw markup is ever shown to players.
     */
    private fun fallback(text: String): String {
        var out = translateTags(protectEscapes(text))
        out = ChatColor.translateAlternateColorCodes('&', out)
        out = MINI_TAG.matcher(out).replaceAll("")
        return restoreEscapes(out)
    }

    /**
     * Protects MiniMessage escapes such as `\<password>` from the legacy tag
     * stripper, so literal angle brackets survive on servers without Adventure.
     */
    private fun protectEscapes(text: String): String {
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '\\' && i + 1 < text.length) {
                when (text[i + 1]) {
                    '<' -> {
                        sb.append('\u0001')
                        i += 2
                        continue
                    }
                    '>' -> {
                        sb.append('\u0002')
                        i += 2
                        continue
                    }
                    '\\' -> {
                        sb.append('\u0003')
                        i += 2
                        continue
                    }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun restoreEscapes(text: String): String =
            text.replace('\u0001', '<').replace('\u0002', '>').replace('\u0003', '\\')

    /**
     * Escapes user-provided values so a username, subcommand or usage string
     * cannot inject MiniMessage tags and so literal `<player>` text shows.
     */
    private fun escapeValue(value: String?): String {
        if (value == null) return ""
        return value.replace("\\", "\\\\").replace("<", "\\<")
    }

    private fun translateTags(text: String): String {
        val matcher: Matcher = KNOWN_TAG.matcher(text)
        val sb = StringBuilder(text.length)
        var last = 0
        while (matcher.find()) {
            sb.append(text, last, matcher.start())
            val closing = matcher.group(1).isNotEmpty()
            val code = if (closing) null else miniColor(matcher.group(2))
            sb.append(code ?: matcher.group())
            last = matcher.end()
        }
        sb.append(text.substring(last))
        return sb.toString()
    }

    private fun miniColor(name: String): String? = when (name) {
        "black" -> "\u00a70"
        "dark_blue" -> "\u00a71"
        "dark_green" -> "\u00a72"
        "dark_aqua" -> "\u00a73"
        "dark_red" -> "\u00a74"
        "dark_purple" -> "\u00a75"
        "gold" -> "\u00a76"
        "gray", "grey" -> "\u00a77"
        "dark_gray", "dark_grey" -> "\u00a78"
        "blue" -> "\u00a79"
        "green" -> "\u00a7a"
        "aqua" -> "\u00a7b"
        "red" -> "\u00a7c"
        "light_purple" -> "\u00a7d"
        "yellow" -> "\u00a7e"
        "white" -> "\u00a7f"
        "bold" -> "\u00a7l"
        "italic" -> "\u00a7o"
        "underlined" -> "\u00a7n"
        "strikethrough" -> "\u00a7m"
        "obfuscated" -> "\u00a7k"
        "reset" -> "\u00a7r"
        else -> if (name.startsWith("#")) hexColor(name) else null
    }

    private fun hexColor(hex: String): String? {
        if (hex.length != 7) return null
        val sb = StringBuilder("\u00a7x")
        for (i in 1 until 7) {
            sb.append('\u00a7').append(hex[i].lowercaseChar())
        }
        return sb.toString()
    }

    private fun composeRaw(key: String, placeholders: Map<String, String>?): String {
        var text = raw(key)
        if (placeholders != null) {
            for ((name, value) in placeholders) {
                text = text.replace("{$name}", escapeValue(value))
            }
        }
        val prefix = messages.getString("prefix", "") ?: ""
        if (prefix.isNotEmpty() && key != "prefix") {
            text = "$prefix $text"
        }
        return text
    }

    /**
     * Sends the MiniMessage component when Adventure is available, which keeps
     * features such as `<font:minecraft:uniform>` working. Falls back to the
     * legacy translator on servers without Adventure.
     */
    private fun sendViaComponent(player: Player, text: String): Boolean {
        val message = miniMessage ?: return false
        val deserialize = miniDeserialize ?: return false
        val send = sendComponent ?: return false
        val component = try {
            deserialize.invoke(message, text)
        } catch (_: Throwable) {
            return false
        }
        return try {
            send.invoke(player, component)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun send(player: Player, key: String) = send(player, key, null)

    fun sendTitle(player: Player, titleKey: String, subtitleKey: String, placeholders: Map<String, String>?) {
        val title = legacyText(formatRaw(titleKey, placeholders))
        val subtitle = legacyText(formatRaw(subtitleKey, placeholders))
        try {
            player.sendTitle(title, subtitle, 10, 70, 20)
        } catch (_: Throwable) {
        }
    }

    private fun formatRaw(key: String, placeholders: Map<String, String>?): String {
        var text = raw(key, "")
        if (text.isEmpty()) return ""
        if (placeholders != null) {
            for ((name, value) in placeholders) {
                text = text.replace("{$name}", escapeValue(value))
            }
        }
        return text
    }

    fun send(sender: CommandSender, key: String) = send(sender, key, null)

    fun send(sender: CommandSender, key: String, placeholders: Map<String, String>?) {
        if (sender is Player) {
            send(sender, key, placeholders)
            return
        }
        sender.sendMessage(ChatColor.stripColor(legacyText(composeRaw(key, placeholders))) ?: "")
    }

    fun send(player: Player, key: String, placeholders: Map<String, String>?) {
        val text = composeRaw(key, placeholders)
        if (sendViaComponent(player, text)) return
        player.sendMessage(legacyText(text))
    }

    fun sendRaw(player: Player, text: String) {
        if (sendViaComponent(player, text)) return
        player.sendMessage(legacyText(text))
    }

    fun get(): FileConfiguration = messages

    private companion object {
        private val MINI_TAG = Pattern.compile("<[^<>]+>")
        private val KNOWN_TAG = Pattern.compile("<(/?)([a-zA-Z_#0-9]+)>")
        private val LITERAL_PLACEHOLDER = Pattern.compile(
                "(?<!\\\\)<(password|confirmPassword|oldPassword|newPassword|player|ip|seconds|subcommand|usage|command)>"
        )

        /** Default prefix uses real small-capital glyphs (not the full-size Unifont). */
        private const val DEFAULT_PREFIX =
                "<gray>[</gray><aqua>\u1D00</aqua><white>\u0262</white><gray>]</gray>"

        /** Prefix strings shipped by earlier builds; safe to upgrade in place. */
        private val OLD_PREFIXES = setOf(
                "<font:minecraft:uniform><gray>[</gray><aqua>A</aqua><#D7D7D7>G</#D7D7D7><gray>]</gray></font>",
                "<gray>[</gray><aqua>A</aqua><#D7D7D7>G</#D7D7D7><gray>]</gray>",
                "<gray>[</gray><aqua>AG</aqua><gray>]</gray>",
                "<aqua>[AuthGuard]</aqua>",
                "<gray>[</gray><aqua>\u1D00</aqua><#D7D7D7>\u0262</#D7D7D7><gray>]</gray>"
        )

        /** Bump when the shipped messages.yml gains keys or changes defaults. */
        private const val MESSAGES_VERSION = 5

        /** Two untouched v2 defaults used to recognise a pristine messages.yml. */
        private const val V2_REGISTER_USAGE =
                "<gray>Usage:</gray> <aqua>/register <password> <confirmPassword></aqua>"
        private const val V2_LOGIN_USAGE =
                "<gray>Usage:</gray> <aqua>/login <password></aqua>"
    }
}
