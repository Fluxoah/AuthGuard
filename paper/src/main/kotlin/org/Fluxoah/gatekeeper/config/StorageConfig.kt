package org.Fluxoah.gatekeeper.config

import org.Fluxoah.gatekeeper.Gatekeeper
import org.bukkit.configuration.file.FileConfiguration
import org.bukkit.configuration.file.YamlConfiguration
import java.io.File

class StorageConfig(private val plugin: Gatekeeper) {

    private lateinit var config: FileConfiguration

    fun load() {
        val f = File(plugin.dataFolder, "storage.yml")
        if (!f.exists()) plugin.saveResource("storage.yml", false)
        config = YamlConfiguration.loadConfiguration(f)
    }

    fun reload() {
        val f = File(plugin.dataFolder, "storage.yml")
        config = YamlConfiguration.loadConfiguration(f)
    }

    fun get(): FileConfiguration = config
    fun getDatabaseType(): String = config.getString("database.type", "sqlite") ?: "sqlite"
    fun getSqliteFile(): String = config.getString("database.sqlite.file", "authguard.db") ?: "authguard.db"
}
