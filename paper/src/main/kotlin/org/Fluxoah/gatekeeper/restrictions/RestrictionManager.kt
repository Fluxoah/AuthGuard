package org.Fluxoah.gatekeeper.restrictions

import org.Fluxoah.gatekeeper.Gatekeeper
import org.bukkit.GameMode
import org.bukkit.entity.Player
import org.bukkit.util.Vector
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class RestrictionManager(private val plugin: Gatekeeper) {

    class State {
        var walkSpeed: Float = 0f
        var flySpeed: Float = 0f
        var allowFlight: Boolean = false
        var flying: Boolean = false
        var invulnerable: Boolean = false
        var gameMode: GameMode = GameMode.SURVIVAL
    }

    private val unauth: MutableSet<UUID> = ConcurrentHashMap.newKeySet()
    private val saved = ConcurrentHashMap<UUID, State>()

    fun isUnauthenticated(uuid: UUID): Boolean = unauth.contains(uuid)

    fun isUnauthenticated(p: Player?): Boolean = p != null && unauth.contains(p.uniqueId)

    fun markUnauthenticated(p: Player?) {
        if (p == null) return
        val id = p.uniqueId
        if (unauth.contains(id)) {
            // Re-apply on the owning region so Folia does not miss invulnerability
            // or movement restrictions after a teleport.
            runForPlayer(p) { if (p.isOnline && unauth.contains(id)) applyRestrictions(p) }
            return
        }
        // Mark immediately so listeners block right away.
        if (!unauth.add(id)) return
        runForPlayer(p) {
            if (!p.isOnline) return@runForPlayer
            if (!unauth.contains(id)) return@runForPlayer
            if (saved.containsKey(id)) {
                applyRestrictions(p)
                return@runForPlayer
            }
            val state = State().apply {
                walkSpeed = p.walkSpeed
                flySpeed = p.flySpeed
                allowFlight = p.allowFlight
                flying = p.isFlying
                invulnerable = p.isInvulnerable
                gameMode = p.gameMode
            }
            if (unauth.contains(id)) {
                saved.putIfAbsent(id, state)
                applyRestrictions(p)
            }
        }
    }

    fun markAuthenticated(p: Player?) {
        if (p == null) return
        val id = p.uniqueId
        val wasUnauth = unauth.remove(id)
        if (!wasUnauth && !saved.containsKey(id)) return
        runForPlayer(p) {
            if (!p.isOnline) return@runForPlayer
            // If the player became unauthenticated again before this ran, keep the new state.
            if (unauth.contains(id)) return@runForPlayer
            val state = saved.remove(id)
            if (state != null) {
                restore(p, state)
                return@runForPlayer
            }
            // Failsafe: never leave a player stuck in restricted state.
            try {
                p.isInvulnerable = false
                try {
                    p.isCollidable = true
                } catch (_: Throwable) {
                }
                p.fallDistance = 0f
                p.fireTicks = 0
                p.walkSpeed = 0.2f
                p.flySpeed = 0.1f
            } catch (_: Exception) {
            }
        }
    }

    private fun runForPlayer(p: Player, task: Runnable) {
        if (plugin.scheduler.isFolia()) plugin.scheduler.runAt(p.location, task) else task.run()
    }

    private fun applyRestrictions(p: Player) {
        try {
            // Unauthenticated players are protected while logging in.
            p.isInvulnerable = plugin.configManager.getBoolean("restrictions.receiving-damage", true)
            try {
                p.isCollidable = false
            } catch (_: Throwable) {
            }
            // Keep gravity on so the player stands on the terrain/platform instead
            // of floating. Only the auth spawn placement (above-ground) guarantees
            // solid ground beneath them.
            p.fallDistance = 0f
            p.fireTicks = 0
            if (plugin.configManager.getBoolean("restrictions.freeze", true)) {
                p.walkSpeed = 0f
                p.flySpeed = 0f
                p.velocity = Vector(0, 0, 0)
            }
            if (plugin.configManager.getBoolean("restrictions.disable-flight", true)) {
                p.allowFlight = false
                p.isFlying = false
            }
            if (plugin.configManager.getBoolean("restrictions.gamemode-adventure", false)) {
                p.gameMode = GameMode.ADVENTURE
            }
        } catch (e: Exception) {
            plugin.logger.warning("restrict apply failed: ${e.message}")
        }
    }

    private fun restore(p: Player, state: State) {
        try {
            p.walkSpeed = state.walkSpeed
        } catch (_: Exception) {
        }
        try {
            p.flySpeed = state.flySpeed
        } catch (_: Exception) {
        }
        try {
            p.allowFlight = state.allowFlight
        } catch (_: Exception) {
        }
        try {
            p.isFlying = state.flying && state.allowFlight
        } catch (_: Exception) {
        }
        try {
            p.isInvulnerable = state.invulnerable
        } catch (_: Exception) {
        }
        try {
            p.isCollidable = true
        } catch (_: Throwable) {
        }
        try {
            p.fallDistance = 0f
        } catch (_: Exception) {
        }
        try {
            p.fireTicks = 0
        } catch (_: Exception) {
        }
        try {
            if (plugin.configManager.getBoolean("restrictions.restore-gamemode", true)) {
                p.gameMode = state.gameMode
            }
        } catch (_: Exception) {
        }
    }

    fun allowedCommand(cmd: String): Boolean {
        // returns true if command allowed for unauth
        val allowed = plugin.configManager.get().getStringList("restrictions.allowed-commands")
        var lower = cmd.lowercase().trim()
        // strip leading slash
        if (lower.startsWith("/")) lower = lower.substring(1)
        val base = lower.split(" ")[0]
        for (a in allowed) {
            if (a.equals(base, ignoreCase = true) || a.equals(lower, ignoreCase = true)) return true
        }
        // auth commands always allowed
        if (base == "register" || base == "reg" || base == "login" || base == "l" ||
                base == "auth" || base == "authguard" || base == "ag") return true
        return false
    }

    fun restriction(key: String): Boolean =
            plugin.configManager.getBoolean("restrictions.$key", true)
}
