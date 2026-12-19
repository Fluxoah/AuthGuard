package org.Fluxoah.gatekeeper.config

/**
 * The small slice of configuration the platform-neutral auth services need.
 *
 * <p>Paper backs this with Bukkit's YAML [org.bukkit.configuration.file.FileConfiguration];
 * the proxy does not use these services, so it has its own config model.</p>
 */
interface PlatformConfig {

    fun getInt(path: String, def: Int): Int

    fun getBoolean(path: String, def: Boolean): Boolean

    fun getString(path: String, def: String): String

    fun getDouble(path: String, def: Double): Double

    fun getStringList(path: String): List<String>
}
