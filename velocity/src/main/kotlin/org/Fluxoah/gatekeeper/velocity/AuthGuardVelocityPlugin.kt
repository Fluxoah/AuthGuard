package org.Fluxoah.gatekeeper.velocity

import com.google.inject.Inject
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent
import com.velocitypowered.api.plugin.annotation.DataDirectory
import com.velocitypowered.api.proxy.ProxyServer
import org.Fluxoah.gatekeeper.api.velocity.AuthGuardVelocityProvider
import org.Fluxoah.gatekeeper.velocity.config.ProxySettings
import org.slf4j.Logger
import java.nio.file.Path

/**
 * Velocity companion for AuthGuard.
 *
 * <p>The proxy never stores passwords. Backend Paper servers remain the source
 * of truth and push state over `authguard:main`; the proxy uses that state to
 * keep unauthenticated players on a dedicated auth server and to lock chat and
 * commands until they log in.</p>
 *
 * <p>The plugin metadata lives in `velocity-plugin.json`, which the build
 * expands from the single central version. No annotation processor is used, so
 * the descriptor and the Gradle version cannot drift apart.</p>
 */
class AuthGuardVelocityPlugin @Inject constructor(
        private val server: ProxyServer,
        private val logger: Logger,
        @DataDirectory private val dataDirectory: Path
) {

    private lateinit var settings: ProxySettings
    private lateinit var registry: ProxyAuthRegistry

    @Subscribe
    fun onProxyInitialize(event: ProxyInitializeEvent) {
        settings = ProxySettings.load(dataDirectory)
        registry = ProxyAuthRegistry()
        AuthGuardVelocityProvider.register(registry)

        server.eventManager.register(this, VelocityListener(server, settings, registry, logger))
        registerCommand()

        logger.info(
                "AuthGuard Velocity ${pluginVersion()} enabled (auth-server='{}', enforce={})",
                settings.authServer.ifBlank { "<none>" },
                settings.enforceAuthServer
        )
        if (settings.enabled && settings.authServer.isBlank()) {
            logger.warn(
                    "No authServer is configured. AuthGuard will mirror state but will not " +
                            "route players or restrict chat/commands. Set \"authServer\" in " +
                            "plugins/authguard/config.json to enable proxy enforcement."
            )
        }
    }

    @Subscribe
    fun onProxyShutdown(event: ProxyShutdownEvent) {
        if (::registry.isInitialized) {
            AuthGuardVelocityProvider.unregister(registry)
            registry.clear()
        }
    }

    private fun registerCommand() {
        val meta = server.commandManager.metaBuilder("authguard")
                .aliases("ag")
                .plugin(this)
                .build()
        server.commandManager.register(meta, AuthGuardCommand(server, settings, registry, pluginVersion()))
    }

    private fun pluginVersion(): String =
            javaClass.`package`?.implementationVersion ?: "development"
}
