package org.Fluxoah.gatekeeper.auth

import org.Fluxoah.gatekeeper.config.PlatformConfig
import org.Fluxoah.gatekeeper.db.Storage
import java.util.ArrayDeque
import java.util.Deque
import java.util.concurrent.ConcurrentHashMap

class BruteForceManager(
        private val storage: Storage,
        private val config: PlatformConfig
) {

    // in-memory soft cooldowns
    private val accountNextAllowed = ConcurrentHashMap<String, Long>()
    private val ipNextAllowed = ConcurrentHashMap<String, Long>()

    // in-memory registration timestamps per IP
    private val registrationAttempts = ConcurrentHashMap<String, Deque<Long>>()

    // Only one password attempt may be in flight per account or IP. The checks
    // above are fast, but Argon2 verification is slow; without these guards a
    // burst of commands could all pass the cooldown before any failure is stored.
    private val attemptLock = Any()
    private val inFlightAccounts = HashSet<String>()
    private val inFlightIps = HashSet<String>()

    private fun cfg(key: String, def: Int): Int = config.getInt(key, def)

    fun isAccountLocked(usernameLower: String): Boolean {
        val until = storage.getLockUntil(usernameLower)
        val now = System.currentTimeMillis()
        if (until > now) return true
        if (until > 0 && until <= now) {
            storage.resetFailed(usernameLower)
        }
        return false
    }

    fun isIpLocked(ip: String): Boolean {
        val sec = storage.getIpSecurity(ip)
        val now = System.currentTimeMillis()
        if (sec.lockUntil > now) return true
        if (sec.lockUntil > 0 && sec.lockUntil <= now) {
            storage.upsertIpSecurity(Storage.IpSecurity(ip, 0, 0, 0))
        }
        return false
    }

    fun accountLockRemaining(usernameLower: String): Long =
            maxOf(0L, storage.getLockUntil(usernameLower) - System.currentTimeMillis())

    fun ipLockRemaining(ip: String): Long =
            maxOf(0L, storage.getIpSecurity(ip).lockUntil - System.currentTimeMillis())

    fun accountCooldownRemaining(usernameLower: String): Long {
        val t = accountNextAllowed[usernameLower] ?: return 0
        return maxOf(0L, t - System.currentTimeMillis())
    }

    fun ipCooldownRemaining(ip: String): Long {
        val t = ipNextAllowed[ip] ?: return 0
        return maxOf(0L, t - System.currentTimeMillis())
    }

    fun recordFailure(usernameLower: String, ip: String) {
        val now = System.currentTimeMillis()
        val maxAcc = cfg("bruteforce.max-failed-per-account", 5)
        val windowSec = cfg("bruteforce.failed-window-seconds", 300)
        val lockSec = cfg("bruteforce.account-lockout-seconds", 300)
        val maxIp = cfg("bruteforce.max-failed-per-ip", 10)
        val ipLockSec = cfg("bruteforce.ip-lockout-seconds", 600)
        val baseDelay = cfg("bruteforce.cooldown-base-seconds", 2)
        val maxDelay = cfg("bruteforce.cooldown-max-seconds", 30)

        // account
        var firstFailed = storage.getFirstFailedAt(usernameLower)
        var attempts = storage.getFailedAttempts(usernameLower)
        if (firstFailed == 0L || now - firstFailed > windowSec * 1000L) {
            attempts = 0
            firstFailed = now
        }
        attempts++
        var lockUntil = 0L
        // Keep the escalation from the failure that triggered the lock; resetting
        // the counter must not hand an attacker the cheapest cooldown again.
        val cooldownAttempts = attempts
        if (attempts >= maxAcc) {
            lockUntil = now + lockSec * 1000L
            attempts = 0 // reset after lock
            firstFailed = 0
        }
        storage.setFailedState(usernameLower, attempts, firstFailed, lockUntil)

        // soft cooldown
        val delaySec = minOf(baseDelay * (1 shl minOf(cooldownAttempts, 6)), maxDelay)
        accountNextAllowed[usernameLower] = now + delaySec * 1000L

        // ip
        val ipSec = storage.getIpSecurity(ip)
        var ipFirst = ipSec.firstFailedAt
        var ipAttempts = ipSec.failedAttempts
        if (ipFirst == 0L || now - ipFirst > windowSec * 1000L) {
            ipAttempts = 0
            ipFirst = now
        }
        ipAttempts++
        var ipLockUntil = ipSec.lockUntil
        val ipCooldownAttempts = ipAttempts
        if (ipAttempts >= maxIp) {
            ipLockUntil = now + ipLockSec * 1000L
            ipAttempts = 0
            ipFirst = 0
        }
        storage.upsertIpSecurity(Storage.IpSecurity(ip, ipAttempts, ipFirst, ipLockUntil))
        val ipDelaySec = minOf(baseDelay * (1 shl minOf(ipCooldownAttempts, 6)), maxDelay)
        ipNextAllowed[ip] = now + ipDelaySec * 1000L
    }

    /**
     * Reserves a single in-flight login for this account and IP. Callers must
     * release the returned handle when verification finishes, including on
     * failure and disconnect.
     */
    fun tryBeginLoginAttempt(usernameLower: String, ip: String): LoginAttempt? =
            synchronized(attemptLock) {
                when {
                    isAccountLocked(usernameLower) || isIpLocked(ip) -> null
                    accountCooldownRemaining(usernameLower) > 0 || ipCooldownRemaining(ip) > 0 -> null
                    usernameLower in inFlightAccounts || ip in inFlightIps -> null
                    else -> {
                        inFlightAccounts.add(usernameLower)
                        inFlightIps.add(ip)
                        LoginAttempt(usernameLower, ip)
                    }
                }
            }

    inner class LoginAttempt internal constructor(
            private val usernameLower: String,
            private val ip: String
    ) {
        private var released = false

        fun release() {
            synchronized(attemptLock) {
                if (released) return@synchronized
                released = true
                inFlightAccounts.remove(usernameLower)
                inFlightIps.remove(ip)
            }
        }
    }

    fun recordSuccess(usernameLower: String, ip: String) {
        storage.resetFailed(usernameLower)
        storage.upsertIpSecurity(Storage.IpSecurity(ip, 0, 0, 0))
        accountNextAllowed.remove(usernameLower)
        // don't remove ip cooldown entirely? reset ip attempts
        ipNextAllowed.remove(ip)
    }

    fun unlockAccount(usernameLower: String) {
        storage.resetFailed(usernameLower)
        storage.setLockUntil(usernameLower, 0)
        accountNextAllowed.remove(usernameLower)
    }

    fun unlockIp(ip: String) {
        storage.upsertIpSecurity(Storage.IpSecurity(ip, 0, 0, 0))
        ipNextAllowed.remove(ip)
    }

    /**
     * Atomically checks the IP registration limit and records an attempt, so
     * parallel commands from one IP cannot all slip past the cap.
     */
    fun reserveRegistration(ip: String): Boolean {
        val max = cfg("bruteforce.max-registrations-per-ip", 3)
        val windowSec = cfg("bruteforce.registration-spam-window-seconds", 60)
        if (max <= 0 || windowSec <= 0) return true
        val now = System.currentTimeMillis()
        val windowMs = windowSec * 1000L
        val q = registrationAttempts.computeIfAbsent(ip) { ArrayDeque() }
        synchronized(q) {
            while (q.isNotEmpty() && now - (q.peekFirst() ?: now) > windowMs) q.pollFirst()
            if (q.size >= max) return false
            q.addLast(now)
            return true
        }
    }
}
