package org.Fluxoah.gatekeeper.auth

import org.Fluxoah.gatekeeper.config.PlatformConfig
import org.Fluxoah.gatekeeper.db.Storage

class SessionManager(
        private val storage: Storage,
        private val config: PlatformConfig,
        private val onlineModeProvider: () -> Boolean
) {

    private fun enabled(): Boolean = config.getBoolean("sessions.enabled", true)
    // A remembered session never restores for longer than ten minutes, even if
    // an older record or a hand-edited config asks for more.
    private fun expirySeconds(): Int = maxOf(1, minOf(600, config.getInt("sessions.expiry-seconds", 600)))
    private fun ipMatch(): Boolean = config.getBoolean("sessions.ip-match", true)
    private fun onlineModeOnly(): Boolean = config.getBoolean("sessions.online-mode-only", true)

    fun isOnlineMode(): Boolean = try {
        onlineModeProvider()
    } catch (_: Throwable) {
        false
    }

    fun canUseSessions(): Boolean {
        if (!enabled()) return false
        if (onlineModeOnly() && !isOnlineMode()) return false
        return true
    }

    /**
     * Creates a server-side remembered session. There is no client token: the
     * record is keyed by username and, by default, IP. Online mode is required
     * unless the operator explicitly disables that safeguard.
     */
    fun createSession(usernameLower: String, ip: String) {
        if (!canUseSessions()) return
        val now = System.currentTimeMillis()
        val exp = now + expirySeconds() * 1000L
        storage.createSession(Storage.Session(usernameLower, ip, now, exp, ""))
    }

    fun validateSession(usernameLower: String, ip: String): Boolean {
        if (!canUseSessions()) return false
        val session = if (ipMatch()) {
            storage.getSession(usernameLower, ip)
        } else {
            storage.getSessions(usernameLower).firstOrNull()
        } ?: return false
        val now = System.currentTimeMillis()
        // Cap restore by the record's creation time as well, so lowering the
        // expiry in config.yml (or an old long-lived record) cannot extend a
        // session beyond the configured maximum.
        val effectiveExpiry = minOf(session.expiresAt, session.createdAt + expirySeconds() * 1000L)
        if (effectiveExpiry <= now) {
            storage.deleteSessions(usernameLower)
            return false
        }
        if (ipMatch() && session.ip != ip) return false
        return true
    }

    fun revokeUser(usernameLower: String) {
        storage.deleteSessions(usernameLower)
    }

    fun revokeAllExpired() {
        storage.deleteExpiredSessions(System.currentTimeMillis())
    }
}
