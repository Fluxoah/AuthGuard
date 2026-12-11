package org.Fluxoah.gatekeeper.db

import org.bukkit.Location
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
    fun createAccount(account: Account)
    fun updatePassword(usernameLower: String, passwordHash: String)
    fun updateLastLogin(usernameLower: String, timestamp: Long)
    fun updateLastLocation(usernameLower: String, location: Location?)
    fun getLastLocation(usernameLower: String): Location?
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
            val secretHash: String
    )
}
