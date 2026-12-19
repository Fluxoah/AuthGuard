package org.Fluxoah.gatekeeper.spawn

import org.Fluxoah.gatekeeper.Gatekeeper
import org.Fluxoah.gatekeeper.db.Storage
import org.bukkit.HeightMap
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.entity.Player
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class SpawnManager(private val plugin: Gatekeeper) {

    /** Client-side blocks sent to a single player so they have something to stand on. */
    private val platforms = ConcurrentHashMap<UUID, Location>()

    fun getAuthSpawn(): Location? {
        val loc = read("spawn.auth", 0.0, 64.0, 0.0) ?: return null
        val world = loc.world ?: return loc
        if (aboveGroundAuthSpawn()) {
            loc.y = groundY(world, loc.x, loc.z, loc.y)
        } else {
            loc.y = clearOfBlocks(world, loc)
        }
        return loc
    }

    /**
     * Whether the auth spawn should be snapped to the terrain surface. Configs
     * written before this option existed keep a hand-picked spawn, but the
     * default 0 / 64 / 0 spot (which tends to sit inside terrain) is snapped.
     */
    private fun aboveGroundAuthSpawn(): Boolean {
        val config = plugin.configManager.get()
        if (config.isSet("spawn.auth.above-ground")) {
            return config.getBoolean("spawn.auth.above-ground", true)
        }
        return Math.abs(config.getDouble("spawn.auth.x", 0.0) - 0.0) < 1.0E-6 &&
                Math.abs(config.getDouble("spawn.auth.z", 0.0) - 0.0) < 1.0E-6 &&
                Math.abs(config.getDouble("spawn.auth.y", 64.0) - 64.0) < 1.0E-6
    }

    fun getFallbackSpawn(): Location? = safeLocation(read("spawn.fallback", 0.0, 64.0, 0.0))

    /**
     * Optional post-auth destination. Returns null when mode is last-location.
     * mode=coords teleports players to spawn.post-auth.* after login/register.
     */
    fun getPostAuthSpawn(): Location? {
        val mode = plugin.configManager.getString("spawn.post-auth.mode", "last-location")
        if (!mode.equals("coords", ignoreCase = true)) return null
        return safeLocation(read("spawn.post-auth", 0.0, 64.0, 0.0))
    }

    fun getFirstJoinSpawn(): Location? {
        if (plugin.configManager.getBoolean("spawn.first-join.enabled", true)) {
            val worldName = plugin.configManager.getString("spawn.first-join.world", "")
            if (worldName.isNotEmpty()) {
                val configured = read("spawn.first-join", 0.0, 64.0, 0.0)
                if (configured != null) return safeLocation(configured)
            }
        }
        // world spawn
        val world = plugin.server.worlds.firstOrNull() ?: return null
        return safeLocation(world.spawnLocation)
    }

    /**
     * Returns a copy of [loc] with its Y moved to the nearest safe standing
     * spot, so teleports never place a player inside terrain.
     */
    fun safeLocation(loc: Location?): Location? {
        if (loc == null || loc.world == null) return loc
        val safe = loc.clone()
        safe.y = clearOfBlocks(loc.world, safe)
        return safe
    }

    fun setAuthSpawn(loc: Location) {
        val config = plugin.configManager.get()
        config.set("spawn.auth.world", loc.world?.name ?: return)
        config.set("spawn.auth.x", loc.x)
        config.set("spawn.auth.y", loc.y)
        config.set("spawn.auth.z", loc.z)
        config.set("spawn.auth.yaw", loc.yaw.toDouble())
        config.set("spawn.auth.pitch", loc.pitch.toDouble())
        // An admin-chosen spot is authoritative: stop snapping it to the terrain.
        config.set("spawn.auth.above-ground", false)
        saveConfig()
    }

    fun setFallbackSpawn(loc: Location) {
        val config = plugin.configManager.get()
        config.set("spawn.fallback.world", loc.world?.name ?: return)
        config.set("spawn.fallback.x", loc.x)
        config.set("spawn.fallback.y", loc.y)
        config.set("spawn.fallback.z", loc.z)
        config.set("spawn.fallback.yaw", loc.yaw.toDouble())
        config.set("spawn.fallback.pitch", loc.pitch.toDouble())
        saveConfig()
    }

    /**
     * True when the location is inside the authentication area, where the auth
     * spawn and the saved return position must not overwrite each other.
     */
    fun isAuthArea(loc: Location?): Boolean {
        if (loc == null || loc.world == null) return false
        val auth = getAuthSpawn() ?: return false
        if (auth.world == null) return false
        if (auth.world != loc.world) return false
        return loc.distanceSquared(auth) <= 64.0
    }

    /**
     * Makes sure an unauthenticated player has ground under their feet. If there
     * is no block below them, a barrier block is sent to that player only: it is
     * invisible in survival and just as solid as normal terrain, so only they
     * can stand on it.
     */
    fun ensurePlatform(player: Player?) {
        if (player == null || !player.isOnline) return
        val feet = player.location
        if (feet.world == null) return
        val below = feet.block.getRelative(BlockFace.DOWN)
        if (isStandable(below)) {
            clearPlatform(player)
            // Ground exists: keep gravity so the player stands on it.
            try {
                player.setGravity(true)
            } catch (_: Throwable) {
            }
            return
        }
        // No ground below: send an invisible platform and disable gravity so
        // the player floats on it instead of falling through (server-side the
        // barrier is air, so gravity would drop them).
        try {
            player.setGravity(false)
        } catch (_: Throwable) {
        }
        try {
            player.sendBlockChange(below.location, Material.BARRIER.createBlockData())
            platforms[player.uniqueId] = below.location
        } catch (_: Throwable) {
        }
    }

    /** Restores the real block where a platform was sent, if any. */
    fun clearPlatform(player: Player?) {
        if (player == null) return
        val loc = platforms.remove(player.uniqueId) ?: return
        if (loc.world == null || !player.isOnline) return
        try {
            player.sendBlockChange(loc, loc.block.blockData)
        } catch (_: Throwable) {
        }
        try {
            player.setGravity(true)
        } catch (_: Throwable) {
        }
    }

    /** Drops bookkeeping for a player who left. */
    fun forget(player: Player?) {
        if (player == null) return
        platforms.remove(player.uniqueId)
    }

    private fun isStandable(block: Block): Boolean =
            !block.type.isAir && !block.isPassable && !block.isLiquid

    /**
     * Keeps a safe spawn where it is, and otherwise moves it to clear ground.
     * "Safe" means the block below is solid and the feet/head blocks are free.
     */
    private fun clearOfBlocks(world: World?, loc: Location): Double {
        if (world == null) return loc.y
        val bx = loc.blockX
        val bz = loc.blockZ
        val start = maxOf(
                world.minHeight + 1,
                minOf(loc.blockY, world.maxHeight - 2)
        )
        if (isSafeStanding(world, bx, start, bz)) return start.toDouble()

        val ground = groundY(world, loc.x, loc.z, start.toDouble())
        var y = maxOf(
                world.minHeight + 1,
                minOf(Math.floor(ground).toInt(), world.maxHeight - 2)
        )
        while (y < world.maxHeight - 1 && !isSafeStanding(world, bx, y, bz)) y++
        return if (isSafeStanding(world, bx, y, bz)) y.toDouble() else ground
    }

    private fun isSafeStanding(world: World, x: Int, y: Int, z: Int): Boolean {
        if (y <= world.minHeight || y >= world.maxHeight - 1) return false
        return isStandable(world.getBlockAt(x, y - 1, z)) &&
                isClear(world.getBlockAt(x, y, z)) &&
                isClear(world.getBlockAt(x, y + 1, z))
    }

    private fun isClearColumn(world: World, x: Int, y: Int, z: Int): Boolean =
            isClear(world.getBlockAt(x, y, z)) && isClear(world.getBlockAt(x, y + 1, z))

    private fun isClear(block: Block): Boolean =
            block.type.isAir || (block.isPassable && !block.isLiquid)

    /** Y of the first air block above the terrain at a column, so nobody spawns inside a block. */
    private fun groundY(world: World?, x: Double, z: Double, fallback: Double): Double {
        if (world == null) return fallback
        val bx = Math.floor(x).toInt()
        val bz = Math.floor(z).toInt()
        val minY = world.minHeight
        val top = try {
            world.getHighestBlockYAt(bx, bz, HeightMap.MOTION_BLOCKING)
        } catch (_: Throwable) {
            world.getHighestBlockYAt(bx, bz)
        }
        var y = minOf(top, world.maxHeight - 2)
        while (y > minY) {
            val block = world.getBlockAt(bx, y, bz)
            if (isStandable(block)) {
                var feet = y + 1
                while (feet < world.maxHeight - 1 && !isClearColumn(world, bx, feet, bz)) feet++
                return feet.toDouble()
            }
            y--
        }
        return fallback
    }

    private fun read(path: String, defX: Double, defY: Double, defZ: Double): Location? {
        val worldName = plugin.configManager.getString("$path.world", "world")
        var world = plugin.server.getWorld(worldName)
        if (world == null) world = plugin.server.worlds.firstOrNull()
        if (world == null) return null
        val x = plugin.configManager.getDouble("$path.x", defX)
        val y = plugin.configManager.getDouble("$path.y", defY)
        val z = plugin.configManager.getDouble("$path.z", defZ)
        val yaw = plugin.configManager.getDouble("$path.yaw", 0.0).toFloat()
        val pitch = plugin.configManager.getDouble("$path.pitch", 0.0).toFloat()
        return Location(world, x, y, z, yaw, pitch)
    }

    private fun saveConfig() {
        try {
            plugin.configManager.get().save(File(plugin.dataFolder, "config.yml"))
        } catch (e: Exception) {
            plugin.logger.warning("Failed to save config: ${e.message}")
        }
    }

    /** Resolves a platform-neutral stored position into a Bukkit location. */
    fun toLocation(stored: Storage.StoredLocation?): Location? {
        if (stored == null) return null
        val world = plugin.server.getWorld(stored.world) ?: return null
        return Location(world, stored.x, stored.y, stored.z, stored.yaw, stored.pitch)
    }
}
