package org.Fluxoah.gatekeeper.auth

import org.Fluxoah.gatekeeper.Gatekeeper
import java.util.ArrayDeque
import java.util.Locale

/**
 * Connection flood protection.
 *
 * <p>Three independent checks run before a player is allowed into the server:</p>
 * <ul>
 *   <li>a global sliding window of accepted connection attempts,</li>
 *   <li>a per-IP sliding window, and</li>
 *   <li>a minimum interval between two attempts from one IP.</li>
 * </ul>
 *
 * <p>When the global limit is crossed the manager enters a short "attack mode"
 * where new connections are refused until the configured lockout ends. Known
 * usernames can be listed in {@code bot-protection.whitelist}.</p>
 *
 * <p>Attempts rejected by the per-IP checks do not consume the global budget,
 * so one noisy client cannot lock out everyone else.</p>
 */
class AntiBotManager(private val plugin: Gatekeeper) {

    data class Decision(val allowed: Boolean, val reason: String? = null)

    private val lock = Any()
    private val globalAttempts = ArrayDeque<Long>()
    private val ipAttempts = HashMap<String, ArrayDeque<Long>>()
    private val lastAttempt = HashMap<String, Long>()

    @Volatile
    private var blockedUntil = 0L

    private fun enabled(): Boolean = plugin.configManager.getBoolean("bot-protection.enabled", true)
    private fun maxGlobal(): Int = plugin.configManager.getInt("bot-protection.max-connections-global", 50)
    private fun maxPerIp(): Int = plugin.configManager.getInt("bot-protection.max-connections-per-ip", 20)
    private fun windowMillis(): Long = plugin.configManager.getInt("bot-protection.window-seconds", 10) * 1000L
    private fun minIntervalMillis(): Long = plugin.configManager.getInt("bot-protection.min-interval-millis", 250).toLong()
    private fun attackLockoutMillis(): Long =
            plugin.configManager.getInt("bot-protection.attack-lockout-seconds", 5) * 1000L

    private fun whitelist(): Set<String> =
            plugin.configManager.get().getStringList("bot-protection.whitelist")
                    .map { it.lowercase(Locale.ROOT) }
                    .toSet()

    fun check(username: String, ip: String): Decision {
        if (!enabled()) return Decision(true)
        if (username.lowercase(Locale.ROOT) in whitelist()) return Decision(true)

        val now = System.currentTimeMillis()
        synchronized(lock) {
            if (blockedUntil > now) {
                return Decision(false, "global")
            }

            val windowMs = windowMillis()
            prune(globalAttempts, now, windowMs)

            val attempts = ipAttempts[ip]
            if (attempts != null) {
                prune(attempts, now, windowMs)
                if (attempts.size >= maxPerIp()) {
                    return Decision(false, "ip")
                }
            }

            val last = lastAttempt[ip]
            if (last != null && now - last < minIntervalMillis()) {
                return Decision(false, "interval")
            }

            if (globalAttempts.size >= maxGlobal()) {
                if (attackLockoutMillis() > 0) {
                    blockedUntil = now + attackLockoutMillis()
                    plugin.logger.warning(
                            "Connection flood detected: ${globalAttempts.size} attempts in " +
                                    "${windowMs / 1000}s. New connections are paused for " +
                                    "${attackLockoutMillis() / 1000}s."
                    )
                }
                return Decision(false, "global")
            }

            // Only accepted attempts count toward either window.
            globalAttempts.addLast(now)
            (attempts ?: ArrayDeque<Long>().also { ipAttempts[ip] = it }).addLast(now)
            lastAttempt[ip] = now
            return Decision(true)
        }
    }

    /** Removes stale windows so long-lived servers do not leak memory. */
    fun cleanup() {
        val now = System.currentTimeMillis()
        val windowMs = windowMillis()
        synchronized(lock) {
            prune(globalAttempts, now, windowMs)
            val iterator = ipAttempts.entries.iterator()
            while (iterator.hasNext()) {
                val (ip, attempts) = iterator.next()
                prune(attempts, now, windowMs)
                if (attempts.isEmpty()) {
                    iterator.remove()
                    lastAttempt.remove(ip)
                }
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            globalAttempts.clear()
            ipAttempts.clear()
            lastAttempt.clear()
            blockedUntil = 0L
        }
    }

    private fun prune(attempts: ArrayDeque<Long>, now: Long, windowMs: Long) {
        while (attempts.isNotEmpty() && now - (attempts.peekFirst() ?: now) > windowMs) {
            attempts.pollFirst()
        }
    }
}
