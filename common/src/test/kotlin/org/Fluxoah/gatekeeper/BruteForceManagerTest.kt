package org.Fluxoah.gatekeeper

import org.Fluxoah.gatekeeper.auth.BruteForceManager
import org.Fluxoah.gatekeeper.config.PlatformConfig
import org.Fluxoah.gatekeeper.db.Storage
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class BruteForceManagerTest {

    private class TestConfig : PlatformConfig {
        private val values = mutableMapOf(
                "bruteforce.max-registrations-per-ip" to 3,
                "bruteforce.registration-spam-window-seconds" to 60
        )

        override fun getInt(path: String, def: Int): Int = values[path] ?: def
        override fun getBoolean(path: String, def: Boolean): Boolean = def
        override fun getString(path: String, def: String): String = def
        override fun getDouble(path: String, def: Double): Double = def
        override fun getStringList(path: String): List<String> = emptyList()
    }

    private class MemoryStorage : Storage {
        private val accounts = ConcurrentHashMap<String, Storage.Account>()
        private val failedAttempts = ConcurrentHashMap<String, Int>()
        private val firstFailedAt = ConcurrentHashMap<String, Long>()
        private val lockUntil = ConcurrentHashMap<String, Long>()
        private val ipSecurity = ConcurrentHashMap<String, Storage.IpSecurity>()

        override fun init() = Unit
        override fun close() = Unit

        override fun accountExists(usernameLower: String): Boolean = accounts.containsKey(usernameLower)
        override fun getAccount(usernameLower: String): Storage.Account? = accounts[usernameLower]
        override fun getAccountByUuid(uuid: UUID): Storage.Account? =
                accounts.values.firstOrNull { it.uuid == uuid }

        override fun createAccount(account: Storage.Account): Boolean {
            accounts[account.usernameLower] = account
            return true
        }

        override fun updatePassword(usernameLower: String, passwordHash: String) = Unit
        override fun updateLastLogin(usernameLower: String, timestamp: Long) = Unit
        override fun updateLastLocation(usernameLower: String, location: Storage.StoredLocation?) = Unit
        override fun getLastLocation(usernameLower: String): Storage.StoredLocation? = null
        override fun deleteAccount(usernameLower: String) {
            accounts.remove(usernameLower)
        }

        override fun incrementFailed(usernameLower: String) {
            failedAttempts.merge(usernameLower, 1) { a, b -> a + b }
        }

        override fun resetFailed(usernameLower: String) {
            failedAttempts.remove(usernameLower)
            firstFailedAt.remove(usernameLower)
        }

        override fun setLockUntil(usernameLower: String, until: Long) {
            lockUntil[usernameLower] = until
        }

        override fun getLockUntil(usernameLower: String): Long = lockUntil[usernameLower] ?: 0L
        override fun getFailedAttempts(usernameLower: String): Int = failedAttempts[usernameLower] ?: 0
        override fun getFirstFailedAt(usernameLower: String): Long = firstFailedAt[usernameLower] ?: 0L

        override fun setFailedState(usernameLower: String, attempts: Int, firstFailedAt: Long, lockUntil: Long) {
            this.failedAttempts[usernameLower] = attempts
            this.firstFailedAt[usernameLower] = firstFailedAt
            this.lockUntil[usernameLower] = lockUntil
        }

        override fun setFirstFailedAt(usernameLower: String, ts: Long) {
            firstFailedAt[usernameLower] = ts
        }

        override fun getIpSecurity(ip: String): Storage.IpSecurity =
                ipSecurity[ip] ?: Storage.IpSecurity(ip, 0, 0, 0)

        override fun upsertIpSecurity(sec: Storage.IpSecurity) {
            ipSecurity[sec.ip] = sec
        }

        override fun createSession(session: Storage.Session) = Unit
        override fun getSession(usernameLower: String, ip: String): Storage.Session? = null
        override fun deleteSessions(usernameLower: String) = Unit
        override fun deleteExpiredSessions(now: Long) = Unit
        override fun getSessions(usernameLower: String): List<Storage.Session> = emptyList()
        override fun getSchemaVersion(): Int = 0
        override fun setSchemaVersion(v: Int) = Unit
    }

    @Test
    fun registrationLimitCannotBeRaced() {
        val manager = BruteForceManager(MemoryStorage(), TestConfig())
        val pool = Executors.newFixedThreadPool(16)
        val start = CountDownLatch(1)
        val successes = AtomicInteger()

        val tasks = (1..32).map {
            pool.submit {
                start.await()
                if (manager.reserveRegistration("203.0.113.7")) successes.incrementAndGet()
            }
        }
        start.countDown()
        tasks.forEach { it.get(5, TimeUnit.SECONDS) }
        pool.shutdownNow()

        assertEquals(3, successes.get())
    }

    @Test
    fun lockedAccountKeepsEscalatedCooldown() {
        val manager = BruteForceManager(MemoryStorage(), TestConfig())

        repeat(5) { manager.recordFailure("player", "198.51.100.1") }

        assertTrue(manager.accountCooldownRemaining("player") > 20_000L)
        assertTrue(manager.ipCooldownRemaining("198.51.100.1") > 20_000L)
    }

    @Test
    fun onlyOnePasswordAttemptPerAccountAndIp() {
        val manager = BruteForceManager(MemoryStorage(), TestConfig())

        val first = manager.tryBeginLoginAttempt("player", "198.51.100.1")
        assertNotNull(first)
        assertNull(manager.tryBeginLoginAttempt("player", "198.51.100.2"))
        assertNull(manager.tryBeginLoginAttempt("other", "198.51.100.1"))

        first!!.release()
        assertNotNull(manager.tryBeginLoginAttempt("player", "198.51.100.1"))
    }
}
