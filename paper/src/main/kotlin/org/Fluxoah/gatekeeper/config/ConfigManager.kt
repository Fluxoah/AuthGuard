package org.Fluxoah.gatekeeper.config

import org.Fluxoah.gatekeeper.Gatekeeper
import org.bukkit.configuration.file.FileConfiguration
import org.bukkit.configuration.file.YamlConfiguration
import java.io.File

class ConfigManager(private val plugin: Gatekeeper) : PlatformConfig {

    private lateinit var file: File
    private lateinit var config: FileConfiguration

    fun load() {
        file = File(plugin.dataFolder, "config.yml")
        if (!file.exists()) plugin.saveResource("config.yml", false)
        config = YamlConfiguration.loadConfiguration(file)
        validate()
    }

    fun reload() = load()

    fun get(): FileConfiguration = config

    override fun getInt(path: String, def: Int): Int = config.getInt(path, def)
    override fun getBoolean(path: String, def: Boolean): Boolean = config.getBoolean(path, def)
    override fun getString(path: String, def: String): String = config.getString(path, def) ?: def
    override fun getDouble(path: String, def: Double): Double = config.getDouble(path, def)
    override fun getStringList(path: String): List<String> = config.getStringList(path)

    /**
     * Whether a top-level command is enabled in `config.yml`.
     */
    fun isCommandEnabled(command: String): Boolean =
            config.getBoolean("commands.$command", true)

    /**
     * Keeps hand-edited values inside the range the auth code can actually work
     * with, and writes any correction back so the file matches what is loaded.
     */
    private fun validate() {
        var changed = false

        changed = ensureBoolean("commands.register", true) || changed
        changed = ensureBoolean("commands.login", true) || changed
        changed = ensureBoolean("commands.changepassword", true) || changed
        changed = ensureBoolean("commands.logout", true) || changed
        changed = ensureBoolean("commands.unregister", true) || changed
        changed = ensureBoolean("commands.auth", true) || changed
        changed = ensureBoolean("auth.bossbar.enabled", true) || changed
        changed = ensureBoolean("bot-protection.enabled", true) || changed
        changed = ensureBoolean("integrations.fastlogin.auto-login", true) || changed

        var minLen = config.getInt("password.min-length", 6)
        if (minLen < 4) {
            config.set("password.min-length", 4)
            minLen = 4
            changed = true
        }
        val maxLen = config.getInt("password.max-length", 64)
        if (maxLen < minLen) {
            config.set("password.max-length", minLen)
            changed = true
        }

        changed = clamp("auth.timeout-seconds", 10, 86_400, 60) || changed
        changed = clamp("auth.timeout-check-ticks", 5, 200, 20) || changed
        changed = clamp("auth.join-message-delay-ticks", 1, 200, 2) || changed
        changed = clamp("auth.post-auth-teleport-delay-ticks", 0, 200, 2) || changed
        changed = clamp("auth.post-auth-settle-ticks", 0, 200, 5) || changed
        changed = clamp("auth.auth-spawn-delay-ticks", 0, 200, 2) || changed
        changed = clamp("auth.auth-spawn-retry-ticks", 0, 200, 2) || changed
        changed = clamp("auth.auth-spawn-settle-ticks", 0, 200, 20) || changed

        changed = clamp("password.argon2.memory-kb", 8, 1_048_576, 16384) || changed
        changed = clamp("password.argon2.iterations", 1, 20, 2) || changed
        changed = clamp("password.argon2.parallelism", 1, 16, 1) || changed
        // BouncyCastle rejects memory below 8 KiB per lane; without this check a
        // valid-looking pair such as memory=8, parallelism=16 breaks every login.
        val argon2Memory = config.getInt("password.argon2.memory-kb", 16384)
        val argon2Parallelism = config.getInt("password.argon2.parallelism", 1)
        if (argon2Memory < argon2Parallelism * 8) {
            config.set("password.argon2.memory-kb", argon2Parallelism * 8)
            changed = true
        }

        changed = clamp("bruteforce.max-failed-per-account", 1, 100, 5) || changed
        changed = clamp("bruteforce.max-failed-per-ip", 1, 1000, 10) || changed
        changed = clamp("bruteforce.failed-window-seconds", 1, 86_400, 300) || changed
        changed = clamp("bruteforce.account-lockout-seconds", 1, 86_400, 300) || changed
        changed = clamp("bruteforce.ip-lockout-seconds", 1, 86_400, 600) || changed
        changed = clamp("bruteforce.cooldown-base-seconds", 0, 300, 2) || changed
        changed = clamp("bruteforce.cooldown-max-seconds", 0, 3600, 30) || changed
        changed = clamp("bruteforce.registration-spam-window-seconds", 1, 86_400, 60) || changed
        changed = clamp("bruteforce.max-registrations-per-ip", 1, 1000, 3) || changed

        // Session restore is intentionally capped at 10 minutes.
        changed = clamp("sessions.expiry-seconds", 1, 600, 600) || changed
        changed = clamp("sessions.cleanup-seconds", 10, 3600, 60) || changed

        changed = clamp("connections.max-per-ip", 0, 10_000, 10) || changed
        changed = clamp("connections.reservation-seconds", 5, 600, 30) || changed

        changed = clamp("bot-protection.max-connections-global", 1, 100_000, 50) || changed
        changed = clamp("bot-protection.max-connections-per-ip", 1, 10_000, 20) || changed
        changed = clamp("bot-protection.window-seconds", 1, 3600, 10) || changed
        changed = clamp("bot-protection.min-interval-millis", 0, 60_000, 250) || changed
        changed = clamp("bot-protection.attack-lockout-seconds", 0, 3600, 5) || changed
        changed = clamp("bot-protection.cleanup-seconds", 10, 3600, 60) || changed

        if (changed) save()
    }

    private fun ensureBoolean(path: String, def: Boolean): Boolean {
        if (config.isSet(path)) return false
        config.set(path, def)
        return true
    }

    /** Writes missing numeric keys so older config files gain every new option. */
    private fun clamp(path: String, min: Int, max: Int, def: Int): Boolean {
        if (!config.isSet(path)) {
            config.set(path, def)
            return true
        }
        val value = config.getInt(path, def)
        val corrected = maxOf(min, minOf(max, value))
        if (corrected == value) return false
        config.set(path, corrected)
        return true
    }

    private fun save() {
        try {
            config.save(file)
        } catch (e: Exception) {
            plugin.logger.warning("Failed to save config.yml: ${e.message}")
        }
    }
}
