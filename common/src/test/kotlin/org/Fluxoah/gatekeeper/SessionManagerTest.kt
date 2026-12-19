package org.Fluxoah.gatekeeper

import org.Fluxoah.gatekeeper.auth.SessionManager
import org.Fluxoah.gatekeeper.config.PlatformConfig
import org.Fluxoah.gatekeeper.db.Storage
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class SessionManagerTest {

    private class TestConfig : PlatformConfig {
        val values = mutableMapOf<String, Any>(
                "sessions.enabled" to true,
                "sessions.expiry-seconds" to 600,
                "sessions.ip-match" to true,
                "sessions.online-mode-only" to true
        )

        @Suppress("UNCHECKED_CAST")
        private fun <T> get(path: String, def: T): T = values[path] as? T ?: def

        override fun getInt(path: String, def: Int): Int = get(path, def)
        override fun getBoolean(path: String, def: Boolean): Boolean = get(path, def)
        override fun getString(path: String, def: String): String = get(path, def)
        override fun getDouble(path: String, def: Double): Double = get(path, def)
        override fun getStringList(path: String): List<String> = get(path, emptyList<String>())
    }

    private class SessionStorage : Storage {
        var session: Storage.Session? = null

        override fun init() = Unit
        override fun close() = Unit
        override fun accountExists(usernameLower: String): Boolean = false
        override fun getAccount(usernameLower: String): Storage.Account? = null
        override fun getAccountByUuid(uuid: UUID): Storage.Account? = null
        override fun createAccount(account: Storage.Account): Boolean = true
        override fun updatePassword(usernameLower: String, passwordHash: String) = Unit
        override fun updateLastLogin(usernameLower: String, timestamp: Long) = Unit
        override fun updateLastLocation(usernameLower: String, location: Storage.StoredLocation?) = Unit
        override fun getLastLocation(usernameLower: String): Storage.StoredLocation? = null
        override fun deleteAccount(usernameLower: String) = Unit
        override fun incrementFailed(usernameLower: String) = Unit
        override fun resetFailed(usernameLower: String) = Unit
        override fun setLockUntil(usernameLower: String, until: Long) = Unit
        override fun getLockUntil(usernameLower: String): Long = 0L
        override fun getFailedAttempts(usernameLower: String): Int = 0
        override fun getFirstFailedAt(usernameLower: String): Long = 0L
        override fun setFailedState(usernameLower: String, attempts: Int, firstFailedAt: Long, lockUntil: Long) = Unit
        override fun setFirstFailedAt(usernameLower: String, ts: Long) = Unit
        override fun getIpSecurity(ip: String): Storage.IpSecurity = Storage.IpSecurity(ip, 0, 0, 0)
        override fun upsertIpSecurity(sec: Storage.IpSecurity) = Unit
        override fun createSession(session: Storage.Session) {
            this.session = session
        }

        override fun getSession(usernameLower: String, ip: String): Storage.Session? =
                session?.takeIf { it.usernameLower == usernameLower && it.ip == ip }

        override fun getSessions(usernameLower: String): List<Storage.Session> =
                session?.takeIf { it.usernameLower == usernameLower }?.let(::listOf) ?: emptyList()

        override fun deleteSessions(usernameLower: String) {
            session = null
        }

        override fun deleteExpiredSessions(now: Long) {
            if (session?.expiresAt?.let { it <= now } == true) session = null
        }

        override fun getSchemaVersion(): Int = 0
        override fun setSchemaVersion(v: Int) = Unit
    }

    @Test
    fun sessionIsRestoredWithinTenMinutes() {
        val config = TestConfig()
        val storage = SessionStorage()
        val manager = SessionManager(storage, config) { true }

        manager.createSession("player", "127.0.0.1")
        assertTrue(manager.validateSession("player", "127.0.0.1"))
    }

    @Test
    fun longExpiryFromConfigOrOldRecordCannotExtendRestore() {
        val config = TestConfig()
        config.values["sessions.expiry-seconds"] = 86_400
        val storage = SessionStorage()
        val manager = SessionManager(storage, config) { true }

        manager.createSession("player", "127.0.0.1")
        val stored = storage.session!!
        storage.session = stored.copy(createdAt = System.currentTimeMillis() - 601_000L)
        assertFalse(manager.validateSession("player", "127.0.0.1"))
    }

    @Test
    fun sessionsCanBeDisabledAndAreIpBound() {
        val config = TestConfig()
        val storage = SessionStorage()
        val manager = SessionManager(storage, config) { true }

        config.values["sessions.enabled"] = false
        manager.createSession("player", "127.0.0.1")
        assertFalse(manager.validateSession("player", "127.0.0.1"))

        config.values["sessions.enabled"] = true
        manager.createSession("player", "127.0.0.1")
        assertFalse(manager.validateSession("player", "10.0.0.1"))
    }
}
