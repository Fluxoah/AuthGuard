package org.Fluxoah.gatekeeper.db

import java.util.UUID

interface Storage {

    @Throws(Exception::class)
    fun init()

    @Throws(Exception::class)
    fun close()

    // Accounts
    fun accountExists(usernameLower: String): Boolean
    fun getAccount(usernameLower: String): Account?
    fun getAccountByUuid(uuid: UUID): Account?
    /** @return true when the account was persisted; false on a database failure. */
    fun createAccount(account: Account): Boolean
    fun updatePassword(usernameLower: String, passwordHash: String)
    fun updateLastLogin(usernameLower: String, timestamp: Long)
    fun updateLastLocation(usernameLower: String, location: StoredLocation?)
    fun getLastLocation(usernameLower: String): StoredLocation?
    fun deleteAccount(usernameLower: String)
    fun incrementFailed(usernameLower: String)
    fun resetFailed(usernameLower: String)
    fun setLockUntil(usernameLower: String, until: Long)
    fun getLockUntil(usernameLower: String): Long
    fun getFailedAttempts(usernameLower: String): Int
    fun getFirstFailedAt(usernameLower: String): Long
    fun setFailedState(usernameLower: String, attempts: Int, firstFailedAt: Long, lockUntil: Long)
    fun setFirstFailedAt(usernameLower: String, ts: Long)

    // IP security
    fun getIpSecurity(ip: String): IpSecurity
    fun upsertIpSecurity(sec: IpSecurity)

    // Sessions
    fun createSession(session: Session)
    fun getSession(usernameLower: String, ip: String): Session?
    fun deleteSessions(usernameLower: String)
    fun deleteExpiredSessions(now: Long)
    fun getSessions(usernameLower: String): List<Session>

    // Schema migration version
    fun getSchemaVersion(): Int
    fun setSchemaVersion(v: Int)

    /**
     * A saved position without any platform classes. The server adapter turns
     * this into a Bukkit [org.bukkit.Location] when a world exists.
     */
    data class StoredLocation(
            val world: String,
            val x: Double,
            val y: Double,
            val z: Double,
            val yaw: Float,
            val pitch: Float
    )

    // Records
    data class Account(
            val usernameLower: String,
            val uuid: UUID,
            val passwordHash: String,
            val createdAt: Long,
            val lastLogin: Long,
            val registered: Boolean
    )

    data class IpSecurity(
            val ip: String,
            val failedAttempts: Int,
            val firstFailedAt: Long,
            val lockUntil: Long
    )

    data class Session(
            val usernameLower: String,
            val ip: String,
            val createdAt: Long,
            val expiresAt: Long,
            /** Kept for schema compatibility; AuthGuard issues no client-side token. */
            val secretHash: String
    )
}
