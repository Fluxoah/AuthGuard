package org.Fluxoah.gatekeeper.db

import org.Fluxoah.gatekeeper.Gatekeeper
import org.Fluxoah.gatekeeper.config.StorageConfig
import org.bukkit.Location
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException
import java.util.UUID
import java.util.logging.Level

class SqliteStorage(
        private val plugin: Gatekeeper,
        private val storageConfig: StorageConfig
) : Storage {

    private val dbLock = Any()
    private lateinit var connection: Connection

    @Throws(Exception::class)
    override fun init() {
        val file = storageConfig.getSqliteFile()
        val dbFile = File(plugin.dataFolder, file)
        dbFile.parentFile?.mkdirs()
        Class.forName("org.sqlite.JDBC")
        connection = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")
        connection.autoCommit = true
        createSchema()
        migrate()
    }

    private fun createSchema() {
        connection.createStatement().use { s ->
            s.execute(
                    "CREATE TABLE IF NOT EXISTS schema_version (version INTEGER NOT NULL)"
            )
            s.execute(
                    "CREATE TABLE IF NOT EXISTS accounts (" +
                            "username_lower TEXT PRIMARY KEY," +
                            "uuid TEXT NOT NULL," +
                            "password_hash TEXT NOT NULL," +
                            "created_at INTEGER NOT NULL," +
                            "last_login INTEGER NOT NULL DEFAULT 0," +
                            "failed_attempts INTEGER NOT NULL DEFAULT 0," +
                            "first_failed_at INTEGER NOT NULL DEFAULT 0," +
                            "lock_until INTEGER NOT NULL DEFAULT 0," +
                            "last_world TEXT," +
                            "last_x REAL," +
                            "last_y REAL," +
                            "last_z REAL," +
                            "last_yaw REAL," +
                            "last_pitch REAL" +
                            ")"
            )
            s.execute(
                    "CREATE TABLE IF NOT EXISTS ip_security (" +
                            "ip TEXT PRIMARY KEY," +
                            "failed_attempts INTEGER NOT NULL DEFAULT 0," +
                            "first_failed_at INTEGER NOT NULL DEFAULT 0," +
                            "lock_until INTEGER NOT NULL DEFAULT 0" +
                            ")"
            )
            s.execute(
                    "CREATE TABLE IF NOT EXISTS sessions (" +
                            "username_lower TEXT NOT NULL," +
                            "ip TEXT NOT NULL," +
                            "created_at INTEGER NOT NULL," +
                            "expires_at INTEGER NOT NULL," +
                            "secret_hash TEXT NOT NULL," +
                            "PRIMARY KEY (username_lower, ip)" +
                            ")"
            )
            // ensure schema_version row
            s.executeQuery("SELECT COUNT(*) FROM schema_version").use { rs ->
                if (rs.next() && rs.getInt(1) == 0) {
                    s.execute("INSERT INTO schema_version (version) VALUES (1)")
                }
            }
        }
    }

    private fun migrate() {
        val version = getSchemaVersion()
        // Migration framework: bump CURRENT_SCHEMA as schema changes.
        val current = 1
        if (version < current) {
            setSchemaVersion(current)
        }
    }

    override fun getSchemaVersion(): Int = synchronized(dbLock) {
        try {
            connection.createStatement().use { s ->
                s.executeQuery("SELECT version FROM schema_version LIMIT 1").use { rs ->
                    if (rs.next()) return@synchronized rs.getInt(1)
                }
            }
        } catch (e: SQLException) {
            plugin.logger.log(Level.WARNING, "schema version read failed", e)
        }
        0
    }

    override fun setSchemaVersion(v: Int) {
        synchronized(dbLock) {
            try {
                connection.prepareStatement("UPDATE schema_version SET version = ?").use { ps ->
                    ps.setInt(1, v)
                    ps.executeUpdate()
                }
            } catch (e: SQLException) {
                plugin.logger.log(Level.WARNING, "schema version write failed", e)
            }
        }
    }

    @Throws(Exception::class)
    override fun close() {
        if (::connection.isInitialized && !connection.isClosed) connection.close()
    }

    override fun accountExists(usernameLower: String): Boolean = synchronized(dbLock) {
        try {
            connection.prepareStatement("SELECT 1 FROM accounts WHERE username_lower = ?").use { ps ->
                ps.setString(1, usernameLower)
                ps.executeQuery().use { rs -> return@synchronized rs.next() }
            }
        } catch (e: SQLException) {
            log(e)
            false
        }
    }

    override fun getAccount(usernameLower: String): Storage.Account? = synchronized(dbLock) {
        try {
            connection.prepareStatement(
                    "SELECT username_lower, uuid, password_hash, created_at, last_login FROM accounts WHERE username_lower = ?"
            ).use { ps ->
                ps.setString(1, usernameLower)
                ps.executeQuery().use { rs ->
                    if (rs.next()) {
                        return@synchronized Storage.Account(
                                rs.getString(1),
                                UUID.fromString(rs.getString(2)),
                                rs.getString(3),
                                rs.getLong(4),
                                rs.getLong(5),
                                true
                        )
                    }
                }
            }
        } catch (e: SQLException) {
            log(e)
        }
        null
    }

    override fun getAccountByUuid(uuid: UUID): Storage.Account? = synchronized(dbLock) {
        try {
            connection.prepareStatement(
                    "SELECT username_lower, uuid, password_hash, created_at, last_login FROM accounts WHERE uuid = ?"
            ).use { ps ->
                ps.setString(1, uuid.toString())
                ps.executeQuery().use { rs ->
                    if (rs.next()) {
                        return@synchronized Storage.Account(
                                rs.getString(1),
                                UUID.fromString(rs.getString(2)),
                                rs.getString(3),
                                rs.getLong(4),
                                rs.getLong(5),
                                true
                        )
                    }
                }
            }
        } catch (e: SQLException) {
            log(e)
        }
        null
    }

    override fun createAccount(account: Storage.Account) {
        synchronized(dbLock) {
            try {
                connection.prepareStatement(
                        "INSERT INTO accounts (username_lower, uuid, password_hash, created_at, last_login) VALUES (?,?,?,?,?)"
                ).use { ps ->
                    ps.setString(1, account.usernameLower)
                    ps.setString(2, account.uuid.toString())
                    ps.setString(3, account.passwordHash)
                    ps.setLong(4, account.createdAt)
                    ps.setLong(5, account.lastLogin)
                    ps.executeUpdate()
                }
            } catch (e: SQLException) {
                log(e)
            }
        }
    }

    override fun updatePassword(usernameLower: String, passwordHash: String) {
        synchronized(dbLock) {
            try {
                connection.prepareStatement(
                        "UPDATE accounts SET password_hash = ? WHERE username_lower = ?"
                ).use { ps ->
                    ps.setString(1, passwordHash)
                    ps.setString(2, usernameLower)
                    ps.executeUpdate()
                }
            } catch (e: SQLException) {
                log(e)
            }
        }
    }

    override fun updateLastLogin(usernameLower: String, timestamp: Long) {
        synchronized(dbLock) {
            try {
                connection.prepareStatement(
                        "UPDATE accounts SET last_login = ?, failed_attempts = 0, first_failed_at = 0, lock_until = 0 WHERE username_lower = ?"
                ).use { ps ->
                    ps.setLong(1, timestamp)
                    ps.setString(2, usernameLower)
                    ps.executeUpdate()
                }
            } catch (e: SQLException) {
                log(e)
            }
        }
    }

    override fun updateLastLocation(usernameLower: String, location: Location?) {
        val world = location?.world ?: return
        synchronized(dbLock) {
            try {
                connection.prepareStatement(
                        "UPDATE accounts SET last_world = ?, last_x = ?, last_y = ?, last_z = ?, last_yaw = ?, last_pitch = ? WHERE username_lower = ?"
                ).use { ps ->
                    ps.setString(1, world.name)
                    ps.setDouble(2, location.x)
                    ps.setDouble(3, location.y)
                    ps.setDouble(4, location.z)
                    ps.setFloat(5, location.yaw)
                    ps.setFloat(6, location.pitch)
                    ps.setString(7, usernameLower)
                    ps.executeUpdate()
                }
            } catch (e: SQLException) {
                log(e)
            }
        }
    }

    override fun getLastLocation(usernameLower: String): Location? = synchronized(dbLock) {
        try {
            connection.prepareStatement(
                    "SELECT last_world, last_x, last_y, last_z, last_yaw, last_pitch FROM accounts WHERE username_lower = ?"
            ).use { ps ->
                ps.setString(1, usernameLower)
                ps.executeQuery().use { rs ->
                    if (rs.next()) {
                        val worldName = rs.getString(1) ?: return@synchronized null
                        val world = plugin.server.getWorld(worldName) ?: return@synchronized null
                        return@synchronized Location(
                                world,
                                rs.getDouble(2),
                                rs.getDouble(3),
                                rs.getDouble(4),
                                rs.getFloat(5),
                                rs.getFloat(6)
                        )
                    }
                }
            }
        } catch (e: SQLException) {
            log(e)
        }
        null
    }

    override fun deleteAccount(usernameLower: String) {
        synchronized(dbLock) {
            try {
                connection.prepareStatement("DELETE FROM accounts WHERE username_lower = ?").use { ps ->
                    ps.setString(1, usernameLower)
                    ps.executeUpdate()
                }
            } catch (e: SQLException) {
                log(e)
            }
            deleteSessions(usernameLower)
        }
    }

    override fun incrementFailed(usernameLower: String) {
        synchronized(dbLock) {
            try {
                connection.prepareStatement(
                        "UPDATE accounts SET failed_attempts = failed_attempts + 1 WHERE username_lower = ?"
                ).use { ps ->
                    ps.setString(1, usernameLower)
                    ps.executeUpdate()
                }
            } catch (e: SQLException) {
                log(e)
            }
        }
    }

    override fun resetFailed(usernameLower: String) {
        synchronized(dbLock) {
            try {
                connection.prepareStatement(
                        "UPDATE accounts SET failed_attempts = 0, first_failed_at = 0, lock_until = 0 WHERE username_lower = ?"
                ).use { ps ->
                    ps.setString(1, usernameLower)
                    ps.executeUpdate()
                }
            } catch (e: SQLException) {
                log(e)
            }
        }
    }

    override fun setLockUntil(usernameLower: String, until: Long) {
        synchronized(dbLock) {
            try {
                connection.prepareStatement(
                        "UPDATE accounts SET lock_until = ? WHERE username_lower = ?"
                ).use { ps ->
                    ps.setLong(1, until)
                    ps.setString(2, usernameLower)
                    ps.executeUpdate()
                }
            } catch (e: SQLException) {
                log(e)
            }
        }
    }

    override fun getLockUntil(usernameLower: String): Long = synchronized(dbLock) {
        try {
            connection.prepareStatement(
                    "SELECT lock_until FROM accounts WHERE username_lower = ?"
            ).use { ps ->
                ps.setString(1, usernameLower)
                ps.executeQuery().use { rs ->
                    if (rs.next()) return@synchronized rs.getLong(1)
                }
            }
        } catch (e: SQLException) {
            log(e)
        }
        0
    }

    override fun getFailedAttempts(usernameLower: String): Int = synchronized(dbLock) {
        try {
            connection.prepareStatement(
                    "SELECT failed_attempts FROM accounts WHERE username_lower = ?"
            ).use { ps ->
                ps.setString(1, usernameLower)
                ps.executeQuery().use { rs ->
                    if (rs.next()) return@synchronized rs.getInt(1)
                }
            }
        } catch (e: SQLException) {
            log(e)
        }
        0
    }

    override fun getFirstFailedAt(usernameLower: String): Long = synchronized(dbLock) {
        try {
            connection.prepareStatement(
                    "SELECT first_failed_at FROM accounts WHERE username_lower = ?"
            ).use { ps ->
                ps.setString(1, usernameLower)
                ps.executeQuery().use { rs ->
                    if (rs.next()) return@synchronized rs.getLong(1)
                }
            }
        } catch (e: SQLException) {
            log(e)
        }
        0
    }

    override fun setFailedState(usernameLower: String, attempts: Int, firstFailedAt: Long, lockUntil: Long) {
        synchronized(dbLock) {
            try {
                connection.prepareStatement(
                        "UPDATE accounts SET failed_attempts = ?, first_failed_at = ?, lock_until = ? WHERE username_lower = ?"
                ).use { ps ->
                    ps.setInt(1, attempts)
                    ps.setLong(2, firstFailedAt)
                    ps.setLong(3, lockUntil)
                    ps.setString(4, usernameLower)
                    ps.executeUpdate()
                }
            } catch (e: SQLException) {
                log(e)
            }
        }
    }

    override fun setFirstFailedAt(usernameLower: String, ts: Long) {
        synchronized(dbLock) {
            try {
                connection.prepareStatement(
                        "UPDATE accounts SET first_failed_at = ? WHERE username_lower = ? AND first_failed_at = 0"
                ).use { ps ->
                    ps.setLong(1, ts)
                    ps.setString(2, usernameLower)
                    ps.executeUpdate()
                }
            } catch (e: SQLException) {
                log(e)
            }
        }
    }

    override fun getIpSecurity(ip: String): Storage.IpSecurity = synchronized(dbLock) {
        try {
            connection.prepareStatement(
                    "SELECT failed_attempts, first_failed_at, lock_until FROM ip_security WHERE ip = ?"
            ).use { ps ->
                ps.setString(1, ip)
                ps.executeQuery().use { rs ->
                    if (rs.next()) {
                        return@synchronized Storage.IpSecurity(ip, rs.getInt(1), rs.getLong(2), rs.getLong(3))
                    }
                }
            }
        } catch (e: SQLException) {
            log(e)
        }
        Storage.IpSecurity(ip, 0, 0, 0)
    }

    override fun upsertIpSecurity(sec: Storage.IpSecurity) {
        synchronized(dbLock) {
            try {
                connection.prepareStatement(
                        "INSERT INTO ip_security (ip, failed_attempts, first_failed_at, lock_until) VALUES (?,?,?,?) " +
                                "ON CONFLICT(ip) DO UPDATE SET failed_attempts=excluded.failed_attempts, first_failed_at=excluded.first_failed_at, lock_until=excluded.lock_until"
                ).use { ps ->
                    ps.setString(1, sec.ip)
                    ps.setInt(2, sec.failedAttempts)
                    ps.setLong(3, sec.firstFailedAt)
                    ps.setLong(4, sec.lockUntil)
                    ps.executeUpdate()
                }
            } catch (e: SQLException) {
                // fallback for older sqlite
                try {
                    connection.prepareStatement(
                            "INSERT OR REPLACE INTO ip_security (ip, failed_attempts, first_failed_at, lock_until) VALUES (?,?,?,?)"
                    ).use { ps2 ->
                        ps2.setString(1, sec.ip)
                        ps2.setInt(2, sec.failedAttempts)
                        ps2.setLong(3, sec.firstFailedAt)
                        ps2.setLong(4, sec.lockUntil)
                        ps2.executeUpdate()
                    }
                } catch (e2: SQLException) {
                    log(e2)
                }
            }
        }
    }

    override fun createSession(session: Storage.Session) {
        synchronized(dbLock) {
            try {
                connection.prepareStatement(
                        "INSERT OR REPLACE INTO sessions (username_lower, ip, created_at, expires_at, secret_hash) VALUES (?,?,?,?,?)"
                ).use { ps ->
                    ps.setString(1, session.usernameLower)
                    ps.setString(2, session.ip)
                    ps.setLong(3, session.createdAt)
                    ps.setLong(4, session.expiresAt)
                    ps.setString(5, session.secretHash)
                    ps.executeUpdate()
                }
            } catch (e: SQLException) {
                log(e)
            }
        }
    }

    override fun getSession(usernameLower: String, ip: String): Storage.Session? = synchronized(dbLock) {
        try {
            connection.prepareStatement(
                    "SELECT username_lower, ip, created_at, expires_at, secret_hash FROM sessions WHERE username_lower = ? AND ip = ?"
            ).use { ps ->
                ps.setString(1, usernameLower)
                ps.setString(2, ip)
                ps.executeQuery().use { rs ->
                    if (rs.next()) {
                        return@synchronized Storage.Session(
                                rs.getString(1),
                                rs.getString(2),
                                rs.getLong(3),
                                rs.getLong(4),
                                rs.getString(5)
                        )
                    }
                }
            }
        } catch (e: SQLException) {
            log(e)
        }
        null
    }

    override fun deleteSessions(usernameLower: String) {
        synchronized(dbLock) {
            try {
                connection.prepareStatement("DELETE FROM sessions WHERE username_lower = ?").use { ps ->
                    ps.setString(1, usernameLower)
                    ps.executeUpdate()
                }
            } catch (e: SQLException) {
                log(e)
            }
        }
    }

    override fun deleteExpiredSessions(now: Long) {
        synchronized(dbLock) {
            try {
                connection.prepareStatement("DELETE FROM sessions WHERE expires_at < ?").use { ps ->
                    ps.setLong(1, now)
                    ps.executeUpdate()
                }
            } catch (e: SQLException) {
                log(e)
            }
        }
    }

    override fun getSessions(usernameLower: String): List<Storage.Session> = synchronized(dbLock) {
        val out = ArrayList<Storage.Session>()
        try {
            connection.prepareStatement(
                    "SELECT username_lower, ip, created_at, expires_at, secret_hash FROM sessions WHERE username_lower = ?"
            ).use { ps ->
                ps.setString(1, usernameLower)
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        out.add(
                                Storage.Session(
                                        rs.getString(1),
                                        rs.getString(2),
                                        rs.getLong(3),
                                        rs.getLong(4),
                                        rs.getString(5)
                                )
                        )
                    }
                }
            }
        } catch (e: SQLException) {
            log(e)
        }
        out
    }

    private fun log(e: SQLException) {
        plugin.logger.log(Level.WARNING, "Storage error", e)
    }
}
