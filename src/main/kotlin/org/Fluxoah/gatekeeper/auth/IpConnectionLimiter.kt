package org.Fluxoah.gatekeeper.auth

import org.Fluxoah.gatekeeper.Gatekeeper
import java.util.UUID

/**
 * Limits how many devices can be connected from one IP at the same time.
 *
 * <p>Pre-login reservations are kept briefly so simultaneous connections cannot
 * race past the limit before the players actually join. Once a player joins the
 * reservation is confirmed; it is released on quit.</p>
 */
class IpConnectionLimiter(private val plugin: Gatekeeper) {

    private data class Reservation(
            val ip: String,
            val confirmed: Boolean,
            val expiresAt: Long
    )

    private val lock = Any()
    private val reservations = HashMap<UUID, Reservation>()
    private val byIp = HashMap<String, MutableSet<UUID>>()

    fun maxPerIp(): Int = plugin.configManager.getInt("connections.max-per-ip", 10)

    private fun reservationMillis(): Long =
            plugin.configManager.getInt("connections.reservation-seconds", 30) * 1000L

    /**
     * Reserves a slot for a connecting player.
     *
     * @return true when the connection may continue.
     */
    fun tryAcquire(uuid: UUID, ip: String): Boolean {
        val max = maxPerIp()
        if (max <= 0) return true

        synchronized(lock) {
            val now = System.currentTimeMillis()
            prune(now)

            val existing = reservations[uuid]
            if (existing != null && existing.ip == ip) {
                reservations[uuid] = existing.copy(expiresAt = now + reservationMillis())
                return true
            }
            if (existing != null) {
                releaseLocked(uuid)
            }

            val connections = byIp.getOrPut(ip) { HashSet() }
            if (connections.size >= max) return false

            connections.add(uuid)
            reservations[uuid] = Reservation(ip, false, now + reservationMillis())
            return true
        }
    }

    /** Marks a reservation as a real, online connection. */
    fun confirm(uuid: UUID) {
        synchronized(lock) {
            val existing = reservations[uuid] ?: return
            reservations[uuid] = existing.copy(confirmed = true, expiresAt = Long.MAX_VALUE)
        }
    }

    /** Releases a connection slot when a player leaves. */
    fun release(uuid: UUID) {
        synchronized(lock) {
            releaseLocked(uuid)
        }
    }

    fun count(ip: String): Int = synchronized(lock) {
        prune(System.currentTimeMillis())
        byIp[ip]?.size ?: 0
    }

    fun clear() {
        synchronized(lock) {
            reservations.clear()
            byIp.clear()
        }
    }

    private fun releaseLocked(uuid: UUID) {
        val existing = reservations.remove(uuid) ?: return
        val connections = byIp[existing.ip]
        if (connections != null) {
            connections.remove(uuid)
            if (connections.isEmpty()) byIp.remove(existing.ip)
        }
    }

    /** Drops pre-login reservations for players who never actually joined. */
    private fun prune(now: Long) {
        val expired = reservations.entries
                .filter { !it.value.confirmed && it.value.expiresAt < now }
                .map { it.key }
        for (uuid in expired) {
            releaseLocked(uuid)
        }
    }
}
