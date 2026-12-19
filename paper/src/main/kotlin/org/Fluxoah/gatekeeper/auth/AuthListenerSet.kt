package org.Fluxoah.gatekeeper.auth

import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockExplodeEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.entity.EntityTargetLivingEntityEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.event.player.AsyncPlayerChatEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractAtEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemConsumeEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.player.PlayerToggleFlightEvent
import org.bukkit.event.vehicle.VehicleEnterEvent
import org.bukkit.inventory.InventoryHolder

/**
 * Cancels gameplay actions for players who have not authenticated yet.
 * Every handler is a no-op once the player is authenticated.
 */
class AuthListenerSet(private val auth: AuthManager) : Listener {

    private fun unauth(p: Player): Boolean = auth.restrictions.isUnauthenticated(p)

    private fun blocked(p: Player, restriction: String): Boolean =
            unauth(p) && auth.restrictions.restriction(restriction)

    @EventHandler(priority = EventPriority.LOWEST)
    fun onMove(e: PlayerMoveEvent) {
        val p = e.player
        if (!unauth(p)) return
        if (!auth.restrictions.restriction("movement") && !auth.restrictions.restriction("freeze")) return
        val from = e.from ?: return
        val to = e.to ?: return
        if (from.blockX != to.blockX ||
                from.blockY != to.blockY ||
                from.blockZ != to.blockZ) {
            e.setTo(from)
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onBlockBreak(e: BlockBreakEvent) {
        if (blocked(e.player, "block-break")) e.setCancelled(true)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onBlockPlace(e: BlockPlaceEvent) {
        if (blocked(e.player, "block-place")) e.setCancelled(true)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onInteract(e: PlayerInteractEvent) {
        val p = e.player
        if (!unauth(p)) return
        if (auth.restrictions.restriction("interaction")) {
            e.setCancelled(true)
            return
        }
        val clicked = e.clickedBlock
        if (clicked != null &&
                auth.restrictions.restriction("containers") &&
                clicked.state is InventoryHolder) {
            e.setCancelled(true)
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onInteractEntity(e: PlayerInteractEntityEvent) {
        if (blocked(e.player, "entity-interaction")) e.setCancelled(true)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onInteractAtEntity(e: PlayerInteractAtEntityEvent) {
        if (blocked(e.player, "entity-interaction")) e.setCancelled(true)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onDamage(e: EntityDamageEvent) {
        val victim = e.entity
        if (victim is Player && unauth(victim) && auth.restrictions.restriction("receiving-damage")) {
            e.setCancelled(true)
            return
        }
        if (e is EntityDamageByEntityEvent) {
            val damager = e.damager
            if (damager is Player && unauth(damager)) {
                if (!auth.restrictions.restriction("take-damage")) return
                val key = if (e.entity is Player) "pvp" else "entity-damage"
                if (auth.restrictions.restriction(key)) e.setCancelled(true)
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onEntityExplode(e: EntityExplodeEvent) {
        // Prevent explosions from harming unauthenticated players nearby.
        val world = e.location.world ?: return
        for (entity in world.getNearbyEntities(e.location, 8.0, 8.0, 8.0)) {
            if (entity is Player && unauth(entity)) {
                e.setCancelled(true)
                return
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onBlockExplode(e: BlockExplodeEvent) {
        for (entity in e.block.world.getNearbyEntities(e.block.location, 8.0, 8.0, 8.0)) {
            if (entity is Player && unauth(entity)) {
                e.setCancelled(true)
                return
            }
        }
    }

    /** Keeps mobs from chasing (and hitting) players who are still logging in. */
    @EventHandler(priority = EventPriority.LOWEST)
    fun onTarget(e: EntityTargetLivingEntityEvent) {
        val target = e.target
        if (target !is Player || !unauth(target)) return
        if (!auth.restrictions.restriction("prevent-targeting")) return
        e.setTarget(null)
        e.setCancelled(true)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onDrop(e: PlayerDropItemEvent) {
        if (blocked(e.player, "item-drop")) e.setCancelled(true)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onPickup(e: EntityPickupItemEvent) {
        val entity = e.entity
        if (entity is Player && blocked(entity, "item-pickup")) e.setCancelled(true)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onInventoryOpen(e: InventoryOpenEvent) {
        val player = e.player
        if (player is Player && blocked(player, "inventory-open")) e.setCancelled(true)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onInventoryClick(e: InventoryClickEvent) {
        val player = e.whoClicked
        if (player is Player && blocked(player, "inventory-interaction")) e.setCancelled(true)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onChat(e: AsyncPlayerChatEvent) {
        if (blocked(e.player, "chat")) e.setCancelled(true)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onCommand(e: PlayerCommandPreprocessEvent) {
        if (!unauth(e.player)) return
        if (auth.restrictions.allowedCommand(e.message)) return
        if (auth.restrictions.restriction("commands")) e.setCancelled(true)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onFlightToggle(e: PlayerToggleFlightEvent) {
        if (blocked(e.player, "flight")) e.setCancelled(true)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onVehicleEnter(e: VehicleEnterEvent) {
        val entered = e.entered
        if (entered is Player && blocked(entered, "vehicles")) e.setCancelled(true)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onTeleport(e: PlayerTeleportEvent) {
        if (!unauth(e.player)) return
        if (e.cause == PlayerTeleportEvent.TeleportCause.NETHER_PORTAL ||
                e.cause == PlayerTeleportEvent.TeleportCause.END_PORTAL) {
            if (auth.restrictions.restriction("portals")) e.setCancelled(true)
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onConsume(e: PlayerItemConsumeEvent) {
        if (blocked(e.player, "eating")) e.setCancelled(true)
    }

    @EventHandler(priority = EventPriority.NORMAL)
    fun onRespawn(e: PlayerRespawnEvent) {
        if (!unauth(e.player)) return
        val authSpawn: Location = auth.spawns.getAuthSpawn() ?: return
        e.setRespawnLocation(authSpawn)
        val p = e.player
        auth.plugin.scheduler.runGlobalLater({
            if (p.isOnline && unauth(p)) {
                p.fallDistance = 0f
                auth.spawns.ensurePlatform(p)
            }
        }, 10L)
    }
}
