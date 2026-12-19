package org.Fluxoah.gatekeeper

import org.Fluxoah.gatekeeper.api.AuthGuardProvider
import org.Fluxoah.gatekeeper.auth.AuthManager
import org.Fluxoah.gatekeeper.config.ConfigManager
import org.Fluxoah.gatekeeper.config.StorageConfig
import org.Fluxoah.gatekeeper.db.SqliteStorage
import org.Fluxoah.gatekeeper.db.Storage
import org.Fluxoah.gatekeeper.integration.AuthGuardApiImpl
import org.Fluxoah.gatekeeper.utils.scheduler.BukkitSchedulerAdapter
import org.Fluxoah.gatekeeper.utils.scheduler.SchedulerAdapter
import org.Fluxoah.gatekeeper.utils.scheduler.Schedulers
import org.bukkit.plugin.java.JavaPlugin
import java.io.File

open class Gatekeeper : JavaPlugin() {

    lateinit var scheduler: SchedulerAdapter
        private set

    lateinit var configManager: ConfigManager
        private set

    lateinit var storageConfig: StorageConfig
        private set

    lateinit var storage: Storage
        private set

    lateinit var authManager: AuthManager
        private set

    private var apiImpl: AuthGuardApiImpl? = null

    override fun onEnable() {
        instance = this
        scheduler = Schedulers.forPlugin(this)

        saveDefaultConfig()
        // ensure resource files exist
        saveResourceIfMissing("messages.yml")
        saveResourceIfMissing("storage.yml")

        configManager = ConfigManager(this)
        storageConfig = StorageConfig(this)
        configManager.load()
        storageConfig.load()

        // Database init (synchronous, lightweight: creates file/schema)
        try {
            storage = SqliteStorage(dataFolder, storageConfig.getSqliteFile(), logger)
            storage.init()
        } catch (e: Exception) {
            logger.severe("Failed to initialise storage: ${e.message}")
            server.pluginManager.disablePlugin(this)
            return
        }

        authManager = AuthManager(this)
        authManager.init()
        val api = AuthGuardApiImpl(authManager)
        apiImpl = api
        AuthGuardProvider.register(api)

        registerCommands()
        registerListeners()

        if (server.pluginManager.isPluginEnabled("LuckPerms")) {
            logger.info(
                    "LuckPerms detected: manage AuthGuard nodes with " +
                            "'/lp group <group> permission set authguard.<node> true'."
            )
        }
        if (server.pluginManager.isPluginEnabled("FastLogin")) {
            logger.info("FastLogin detected: premium auto-login integration is available.")
        }
        logger.info("AuthGuard enabled.")
    }

    override fun onDisable() {
        apiImpl?.let { AuthGuardProvider.unregister(it) }
        apiImpl = null
        if (::authManager.isInitialized) authManager.shutdown()
        if (::storage.isInitialized) {
            try {
                storage.close()
            } catch (_: Exception) {
            }
        }
        if (::scheduler.isInitialized && scheduler is BukkitSchedulerAdapter) {
            try {
                server.scheduler.cancelTasks(this)
            } catch (_: Exception) {
            }
        }
        instance = null
        logger.info("AuthGuard disabled.")
    }

    private fun saveResourceIfMissing(name: String) {
        val f = File(dataFolder, name)
        if (!f.exists()) {
            try {
                saveResource(name, false)
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    private fun registerCommands() {
        // Commands registered via plugin.yml; handlers set in AuthManager
        authManager.registerCommands()
    }

    private fun registerListeners() {
        authManager.registerListeners()
    }

    companion object {
        private var instance: Gatekeeper? = null

        @JvmStatic
        fun getInstance(): Gatekeeper? = instance
    }
}
