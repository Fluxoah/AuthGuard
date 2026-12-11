package org.Fluxoah.gatekeeper.auth

import org.Fluxoah.gatekeeper.Gatekeeper
import org.Fluxoah.gatekeeper.db.Storage
import java.util.ArrayDeque
import java.util.Deque
import java.util.concurrent.ConcurrentHashMap

class BruteForceManager(
        private val plugin: Gatekeeper,
        private val storage: Storage
) {

    // in-memory soft cooldowns
    private val accountNextAllowed = ConcurrentHashMap<String, Long>()
    private val ipNextAllowed = ConcurrentHashMap<String, Long>()

    // in-memory registration timestamps per IP
    private val registrationAttempts = ConcurrentHashMap<String, Deque<Long>>()

    private fun cfg(key: String, def: Int): Int = plugin.configManager.getInt(key, def)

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
        if (attempts >= maxAcc) {
            lockUntil = now + lockSec * 1000L
            attempts = 0 // reset after lock
            firstFailed = 0
        }
        storage.setFailedState(usernameLower, attempts, firstFailed, lockUntil)

        // soft cooldown
        val delaySec = minOf(baseDelay * (1 shl minOf(attempts, 6)), maxDelay)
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
        if (ipAttempts >= maxIp) {
            ipLockUntil = now + ipLockSec * 1000L
            ipAttempts = 0
            ipFirst = 0
        }
        storage.upsertIpSecurity(Storage.IpSecurity(ip, ipAttempts, ipFirst, ipLockUntil))
        val ipDelaySec = minOf(baseDelay * (1 shl minOf(ipAttempts, 6)), maxDelay)
        ipNextAllowed[ip] = now + ipDelaySec * 1000L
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

    /** Simple in-memory registration rate limit per IP. */
    fun canRegister(ip: String): Boolean {
        val max = cfg("bruteforce.max-registrations-per-ip", 3)
        val windowSec = cfg("bruteforce.registration-spam-window-seconds", 60)
        if (max <= 0 || windowSec <= 0) return true
        val now = System.currentTimeMillis()
        val windowMs = windowSec * 1000L
        val q = registrationAttempts.computeIfAbsent(ip) { ArrayDeque() }
        synchronized(q) {
            while (q.isNotEmpty() && now - (q.peekFirst() ?: now) > windowMs) q.pollFirst()
            return q.size < max
        }
    }

    /** Records a successful registration for IP rate limiting. */
    fun recordRegistration(ip: String) {
        val max = cfg("bruteforce.max-registrations-per-ip", 3)
        val windowSec = cfg("bruteforce.registration-spam-window-seconds", 60)
        if (max <= 0 || windowSec <= 0) return
        val now = System.currentTimeMillis()
        val windowMs = windowSec * 1000L
        val q = registrationAttempts.computeIfAbsent(ip) { ArrayDeque() }
        synchronized(q) {
            while (q.isNotEmpty() && now - (q.peekFirst() ?: now) > windowMs) q.pollFirst()
            q.addLast(now)
        }
    }
}
