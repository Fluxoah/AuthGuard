package org.Fluxoah.gatekeeper.auth

import org.Fluxoah.gatekeeper.Gatekeeper
import org.Fluxoah.gatekeeper.db.Storage
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

class SessionManager(
        private val plugin: Gatekeeper,
        private val storage: Storage
) {

    private val random = SecureRandom()

    private fun enabled(): Boolean = plugin.configManager.getBoolean("sessions.enabled", true)
    private fun expirySeconds(): Int = plugin.configManager.getInt("sessions.expiry-seconds", 86400)
    private fun ipMatch(): Boolean = plugin.configManager.getBoolean("sessions.ip-match", true)
    private fun onlineModeOnly(): Boolean = plugin.configManager.getBoolean("sessions.online-mode-only", true)

    fun isOnlineMode(): Boolean = try {
        plugin.server.onlineMode
    } catch (_: Throwable) {
        false
    }

    fun canUseSessions(): Boolean {
        if (!enabled()) return false
        if (onlineModeOnly() && !isOnlineMode()) return false
        return true
    }

    fun createSession(usernameLower: String, ip: String): String? {
        if (!canUseSessions()) return null
        val now = System.currentTimeMillis()
        val exp = now + expirySeconds() * 1000L
        val secret = ByteArray(32)
        random.nextBytes(secret)
        val secretRaw = Base64.getEncoder().withoutPadding().encodeToString(secret)
        val secretHash = hashSecret(secretRaw)
        storage.createSession(Storage.Session(usernameLower, ip, now, exp, secretHash))
        return secretRaw
    }

    fun validateSession(usernameLower: String, ip: String): Boolean {
        if (!canUseSessions()) return false
        val session = if (ipMatch()) {
            storage.getSession(usernameLower, ip)
        } else {
            storage.getSessions(usernameLower).firstOrNull()
        } ?: return false
        val now = System.currentTimeMillis()
        if (session.expiresAt < now) {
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

    private fun hashSecret(raw: String): String = try {
        val md = MessageDigest.getInstance("SHA-256")
        Base64.getEncoder().encodeToString(md.digest(raw.toByteArray(StandardCharsets.UTF_8)))
    } catch (_: Exception) {
        raw
    }
}
