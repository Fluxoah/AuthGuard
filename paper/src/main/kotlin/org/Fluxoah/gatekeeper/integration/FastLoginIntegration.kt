package org.Fluxoah.gatekeeper.integration

import org.Fluxoah.gatekeeper.Gatekeeper
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.plugin.EventExecutor
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Optional FastLogin hook.
 *
 * AuthGuard does not depend on FastLogin at compile time. When FastLogin is
 * installed and enabled, this listener watches for FastLogin's auto-login event
 * and marks the player authenticated in AuthGuard. This keeps premium
 * FastLogin users from being asked for an AuthGuard password while leaving the
 * normal password/session/brute-force flow unchanged for everyone else.
 */
class FastLoginIntegration(private val plugin: Gatekeeper) : Listener {

    private var registered = false
    private val autoLoginNames = ConcurrentHashMap.newKeySet<String>()

    fun register() {
        if (registered) return
        val fastLogin = Bukkit.getPluginManager().getPlugin("FastLogin") ?: return
        if (!fastLogin.isEnabled) return

        val eventClass = try {
            @Suppress("UNCHECKED_CAST")
            Class.forName("com.github.games647.fastlogin.bukkit.event.BukkitFastLoginAutoLoginEvent") as Class<out Event>
        } catch (_: Throwable) {
            plugin.logger.info("FastLogin detected, but its auto-login event class was not found; skipping FastLogin hook.")
            return
        }

        val executor = EventExecutor { _, event ->
            if (!eventClass.isInstance(event)) return@EventExecutor
            handleAutoLogin(event)
        }

        Bukkit.getPluginManager().registerEvent(eventClass, this, EventPriority.MONITOR, executor, plugin, true)
        registered = true
        plugin.logger.info("FastLogin detected: premium auto-login will authenticate AuthGuard sessions.")
    }

    fun unregister() {
        if (!registered) return
        try {
            org.bukkit.event.HandlerList.unregisterAll(this)
        } catch (_: Exception) {
        }
        autoLoginNames.clear()
        registered = false
    }

    /** Applies a pending FastLogin auto-login during/after join. */
    fun applyIfPending(player: Player) {
        if (!registered) return
        if (!plugin.configManager.getBoolean("integrations.fastlogin.auto-login", true)) return
        val key = player.name.lowercase(Locale.ROOT)
        if (!autoLoginNames.remove(key)) return
        if (!player.isOnline) return
        if (plugin.authManager.isAuthenticated(player) || !plugin.authManager.isPending(player)) return
        plugin.authManager.markAuthenticatedExternal(player, "login.fastlogin-auto")
    }

    private fun handleAutoLogin(event: Event) {
        if (!plugin.configManager.getBoolean("integrations.fastlogin.auto-login", true)) return
        if (isCancelled(event)) return

        val session = runCatching { event.javaClass.getMethod("getSession").invoke(event) }.getOrNull() ?: return
        val username = runCatching { session.javaClass.getMethod("getUsername").invoke(session) as? String }.getOrNull() ?: return
        val key = username.lowercase(Locale.ROOT)
        autoLoginNames.add(key)

        // If the player is already online (rare timing), apply immediately.
        val player = Bukkit.getPlayerExact(username)
        if (player != null) {
            plugin.scheduler.runGlobal({ applyIfPending(player) })
        }
    }

    private fun isCancelled(event: Event): Boolean {
        return try {
            val method = event.javaClass.getMethod("isCancelled")
            method.invoke(event) as? Boolean ?: false
        } catch (_: Throwable) {
            false
        }
    }
}
