package org.Fluxoah.gatekeeper.auth

import org.Fluxoah.gatekeeper.Gatekeeper
import org.Fluxoah.gatekeeper.db.Storage
import org.Fluxoah.gatekeeper.messages.MessageManager
import org.Fluxoah.gatekeeper.permissions.Permissions
import org.Fluxoah.gatekeeper.restrictions.RestrictionManager
import org.Fluxoah.gatekeeper.spawn.SpawnManager
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.boss.BarColor
import org.bukkit.boss.BarStyle
import org.bukkit.boss.BossBar
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.AsyncPlayerPreLoginEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerLoginEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.util.Vector
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Consumer

class AuthManager(val plugin: Gatekeeper) : Listener {

    private val storage: Storage = plugin.storage
    private var passwordHasher: PasswordHasher = createPasswordHasher()
    val bruteForce = BruteForceManager(plugin, storage)
    val sessions = SessionManager(plugin, storage)
    val spawns = SpawnManager(plugin)
    val restrictions = RestrictionManager(plugin)
    val messages = MessageManager(plugin)

    private val ipLimiter = IpConnectionLimiter(plugin)
    private val antiBot = AntiBotManager(plugin)
    private val random = SecureRandom()

    private val authenticated: MutableSet<UUID> = ConcurrentHashMap.newKeySet()
    private val pending: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

    /** Where each player was standing before being moved to the auth spawn. */
    private val preAuthLocations = ConcurrentHashMap<UUID, Location>()
    private val authBossBars = ConcurrentHashMap<UUID, BossBar>()
    private val joinTimes = ConcurrentHashMap<UUID, Long>()

    private var commandExecutor: AuthCommandExecutor? = null
    private var listeners: AuthListenerSet? = null

    init {
        messages.load()
    }

    private fun createPasswordHasher(): PasswordHasher = PasswordHasher(
            plugin.configManager.getInt("password.argon2.memory-kb", 16384),
            plugin.configManager.getInt("password.argon2.iterations", 2),
            plugin.configManager.getInt("password.argon2.parallelism", 1),
            16, 32
    )

    fun init() {
        // periodic session cleanup
        plugin.scheduler.runAsyncTimer({
            try {
                sessions.revokeAllExpired()
            } catch (_: Exception) {
            }
        }, 20L * 60, 20L * 60)
        // stale anti-bot windows
        plugin.scheduler.runAsyncTimer({
            try {
                antiBot.cleanup()
            } catch (_: Exception) {
            }
        }, 20L * 60, 20L * 60)
        // auth timeout checker
        plugin.scheduler.runGlobalTimer({ checkTimeouts() }, 20L, 20L)
    }

    fun shutdown() {
        for (p in Bukkit.getOnlinePlayers()) {
            try {
                removeBossBar(p)
                if (isPending(p) || restrictions.isUnauthenticated(p)) {
                    spawns.clearPlatform(p)
                    restrictions.markAuthenticated(p)
                }
                unhide(p)
            } catch (_: Exception) {
            }
        }
        authenticated.clear()
        pending.clear()
        joinTimes.clear()
        preAuthLocations.clear()
        authBossBars.clear()
        ipLimiter.clear()
        antiBot.clear()
    }

    fun registerCommands() {
        val executor = AuthCommandExecutor(this)
        commandExecutor = executor
        for (name in COMMAND_NAMES) {
            val command = plugin.getCommand(name) ?: continue
            command.setExecutor(executor)
            command.setTabCompleter(executor)
        }
    }

    fun registerListeners() {
        val set = AuthListenerSet(this)
        listeners = set
        plugin.server.pluginManager.registerEvents(set, plugin)
        plugin.server.pluginManager.registerEvents(this, plugin)
    }

    // ---- state helpers ----

    fun isAuthenticated(p: Player?): Boolean = p != null && authenticated.contains(p.uniqueId)

    fun isAuthenticated(id: UUID): Boolean = authenticated.contains(id)

    fun isPending(p: Player?): Boolean = p != null && pending.contains(p.uniqueId)

    // ---- join handling ----

    @EventHandler
    fun onPreLogin(e: AsyncPlayerPreLoginEvent) {
        val ip = e.address?.hostAddress ?: "unknown"

        // Cheap flood checks run first so a bot storm never reaches the database.
        val decision = antiBot.check(e.name, ip)
        if (!decision.allowed) {
            val key = when (decision.reason) {
                "global" -> "connection.flood-global"
                "ip" -> "connection.flood-ip"
                "interval" -> "connection.flood-interval"
                else -> "connection.flood-global"
            }
            deny(e, key)
            return
        }

        if (bruteForce.isIpLocked(ip)) {
            deny(e, "auth.ip-locked")
            return
        }

        if (!ipLimiter.tryAcquire(e.uniqueId, ip)) {
            deny(e, "connection.limit-exceeded", mapOf("max" to ipLimiter.maxPerIp().toString()))
        }
    }

    /**
     * Frees the pre-login reservation when another plugin or the server denies
     * the login, so failed attempts cannot hold an IP slot for the full
     * reservation timeout.
     */
    @EventHandler
    fun onLogin(e: PlayerLoginEvent) {
        if (e.result != PlayerLoginEvent.Result.ALLOWED) {
            ipLimiter.release(e.player.uniqueId)
        }
    }

    @EventHandler
    fun onJoin(e: PlayerJoinEvent) {
        val p = e.player
        val ip = ipOf(p)
        // Confirm the pre-login reservation; re-acquire when the event was
        // missed (plugin reload, bypass, or a server that skips pre-login).
        // If the slot cannot be reserved, fail closed instead of letting the
        // connection slip past the cap.
        if (!ipLimiter.tryAcquire(p.uniqueId, ip)) {
            kick(p, "connection.limit-exceeded", mapOf("max" to ipLimiter.maxPerIp().toString()))
            return
        }
        ipLimiter.confirm(p.uniqueId)

        // Permission-based bypass for trusted accounts (LuckPerms: authguard.bypass).
        if (p.hasPermission(Permissions.BYPASS)) {
            authenticated.add(p.uniqueId)
            pending.remove(p.uniqueId)
            restrictions.markAuthenticated(p)
            unhide(p)
            plugin.scheduler.runGlobalLater({
                if (p.isOnline) messages.send(p, "login.bypass")
            }, 2L)
            return
        }

        val nameLower = p.name.lowercase(Locale.ROOT)
        // case-consistency: ensure account lookup by lower name
        val uuid = p.uniqueId
        val registered = storage.accountExists(nameLower)
        // Also check by uuid for online mode identity
        val accByUuid = storage.getAccountByUuid(uuid)

        // session check
        var sessionOk = false
        if (registered || accByUuid != null) {
            val uname = accByUuid?.usernameLower ?: nameLower
            if (sessions.validateSession(uname, ip)) sessionOk = true
        }

        if (sessionOk) {
            // auto login
            val uname = accByUuid?.usernameLower ?: nameLower
            markAuthenticated(p, uname, false, "login.session-restored")
            return
        }

        // need auth
        pending.add(uuid)
        recordJoinTime(uuid)

        // Remember exactly where the player joined. Authenticating returns them
        // there (when configured), so registration does not strand anyone.
        val joinedAt = p.location.clone()
        if (joinedAt.world != null && !spawns.isAuthArea(joinedAt)) {
            preAuthLocations[uuid] = joinedAt
            if (registered || accByUuid != null) {
                val uname = accByUuid?.usernameLower ?: nameLower
                storage.updateLastLocation(uname, joinedAt)
            }
        }

        restrictions.markUnauthenticated(p)
        sendToAuthSpawn(p)

        val showLogin = registered || accByUuid != null
        plugin.scheduler.runGlobalLater({
            if (!p.isOnline || isAuthenticated(p)) return@runGlobalLater
            messages.send(p, if (showLogin) "login.required" else "register.required")
            createAuthBossBar(p)
        }, 2L)
        // hide unauth players
        applyHiding(p)
    }

    @EventHandler
    fun onQuit(e: PlayerQuitEvent) {
        val p = e.player
        val id = p.uniqueId
        ipLimiter.release(id)
        removeBossBar(p)
        if (authenticated.contains(id)) {
            // save last location
            val uname = usernameFor(p)
            storage.updateLastLocation(uname, p.location)
            authenticated.remove(id)
        }
        // unauth: do NOT overwrite saved location
        pending.remove(id)
        joinTimes.remove(id)
        preAuthLocations.remove(id)
        spawns.forget(p)
        restrictions.markAuthenticated(p) // cleanup state
        // unhide
        unhide(p)
    }

    private fun usernameFor(p: Player): String {
        val a = storage.getAccountByUuid(p.uniqueId)
        return a?.usernameLower ?: p.name.lowercase(Locale.ROOT)
    }

    private fun markAuthenticated(p: Player, usernameLower: String, newAccount: Boolean) {
        markAuthenticated(p, usernameLower, newAccount, if (newAccount) "register.success" else "login.success")
    }

    private fun markAuthenticated(
            p: Player,
            usernameLower: String,
            newAccount: Boolean,
            successMessageKey: String
    ) {
        val id = p.uniqueId
        authenticated.add(id)
        pending.remove(id)
        joinTimes.remove(id)
        removeBossBar(p)
        restrictions.markAuthenticated(p)

        // update last login
        storage.updateLastLogin(usernameLower, System.currentTimeMillis())

        // session
        sessions.createSession(usernameLower, ipOf(p))

        // Return them to where they joined, and remember that spot for new accounts
        // so the next login restores it too.
        val dest = resolveDestination(p, usernameLower)
        if (newAccount && dest != null) storage.updateLastLocation(usernameLower, dest)
        if (dest != null) {
            plugin.scheduler.runGlobalLater({
                spawns.clearPlatform(p)
                safeTeleport(p, dest)
                plugin.scheduler.runGlobalLater({
                    if (!p.isOnline) return@runGlobalLater
                    p.fallDistance = 0f
                    p.velocity = Vector(0, 0, 0)
                }, 5L)
            }, 2L)
        } else {
            spawns.clearPlatform(p)
        }

        // messages (deferred so they land after the join message)
        plugin.scheduler.runGlobalLater({
            if (p.isOnline) messages.send(p, successMessageKey)
        }, 2L)
        applyUnhide(p)
    }

    /**
     * The spot a player should be teleported to after authenticating.
     * Mode `coords` uses configured post-auth coordinates.
     * Mode `last-location` returns to the pre-auth position (or a safe fallback).
     */
    private fun resolveDestination(p: Player, usernameLower: String): Location? {
        val joinedAt = spawns.safeLocation(preAuthLocations.remove(p.uniqueId))
        val saved = spawns.safeLocation(storage.getLastLocation(usernameLower))
        val configured = spawns.getPostAuthSpawn()
        if (configured != null) return configured

        if (joinedAt != null && joinedAt.world != null && !spawns.isAuthArea(joinedAt)) {
            return joinedAt
        }
        if (saved != null && saved.world != null && !spawns.isAuthArea(saved)) {
            return saved
        }
        val firstJoin = spawns.getFirstJoinSpawn()
        if (firstJoin != null) return firstJoin
        return spawns.getFallbackSpawn()
    }

    /** Remembers a player's current position so a later registration returns them there. */
    private fun rememberCurrentLocation(p: Player?) {
        if (p == null) return
        val loc = p.location.clone()
        if (loc.world != null && !spawns.isAuthArea(loc)) {
            preAuthLocations[p.uniqueId] = loc
        }
    }

    /**
     * Moves an unauthenticated player to the auth spawn and guarantees they can
     * stand there: the spawn is above the terrain, and over empty space they get
     * an invisible per-player block so they never fall.
     */
    fun sendToAuthSpawn(p: Player?) {
        if (p == null) return
        val authSpawn = spawns.getAuthSpawn() ?: return
        plugin.scheduler.runGlobalLater({
            safeTeleport(p, authSpawn)
            plugin.scheduler.runGlobalLater({
                if (!p.isOnline || !restrictions.isUnauthenticated(p)) return@runGlobalLater
                val fresh = spawns.getAuthSpawn()
                if (fresh != null && fresh.world != null) {
                    try {
                        p.teleport(fresh)
                    } catch (_: Throwable) {
                    }
                }
                p.fallDistance = 0f
                p.velocity = Vector(0, 0, 0)
                spawns.ensurePlatform(p)
            }, 2L)
            plugin.scheduler.runGlobalLater({
                if (!p.isOnline || !restrictions.isUnauthenticated(p)) return@runGlobalLater
                p.fallDistance = 0f
                spawns.ensurePlatform(p)
            }, 20L)
        }, 2L)
    }

    // ---- public auth actions ----

    fun doRegister(p: Player, password: String, confirm: String) {
        if (isAuthenticated(p)) {
            messages.send(p, "register.already-authenticated")
            return
        }
        val nameLower = p.name.lowercase(Locale.ROOT)
        val uuid = p.uniqueId
        val ip = ipOf(p)

        // validation
        if (password.length < plugin.configManager.getInt("password.min-length", 6)) {
            messages.send(p, "password.too-short")
            return
        }
        if (password.length > plugin.configManager.getInt("password.max-length", 64)) {
            messages.send(p, "password.too-long")
            return
        }
        if (password != confirm) {
            messages.send(p, "register.mismatch")
            return
        }
        if (!validInput(password)) {
            messages.send(p, "password.invalid")
            return
        }
        // duplicate account / case
        if (storage.accountExists(nameLower)) {
            messages.send(p, "register.already")
            return
        }
        // also check uuid
        if (storage.getAccountByUuid(uuid) != null) {
            messages.send(p, "register.already")
            return
        }
        // registration spam protection
        if (bruteForce.isIpLocked(ip)) {
            messages.send(p, "auth.ip-locked")
            return
        }
        if (!bruteForce.canRegister(ip)) {
            messages.send(p, "register.too-many")
            return
        }

        // async hash
        plugin.scheduler.runAsync({
            try {
                val hash = passwordHasher.hash(password)
                plugin.scheduler.runGlobal({
                    if (!p.isOnline) return@runGlobal
                    // re-check existence (race)
                    if (storage.accountExists(nameLower) || storage.getAccountByUuid(uuid) != null) {
                        messages.send(p, "register.already")
                        return@runGlobal
                    }
                    val acc = Storage.Account(
                            nameLower, uuid, hash, System.currentTimeMillis(), 0, true
                    )
                    storage.createAccount(acc)
                    bruteForce.recordRegistration(ip)
                    // new account -> back to where the player joined
                    markAuthenticated(p, nameLower, true)
                })
            } catch (e: Exception) {
                plugin.logger.warning("register hash failed: ${e.message}")
                plugin.scheduler.runGlobal({ if (p.isOnline) messages.send(p, "error.generic") })
            }
        })
    }

    fun doLogin(p: Player, password: String) {
        if (isAuthenticated(p)) {
            messages.send(p, "login.already-authenticated")
            return
        }
        val nameLower = p.name.lowercase(Locale.ROOT)
        val uuid = p.uniqueId
        val ip = ipOf(p)

        val acc = storage.getAccount(nameLower) ?: storage.getAccountByUuid(uuid)
        if (acc == null) {
            messages.send(p, "login.not-registered")
            return
        }
        val uname = acc.usernameLower

        // brute force
        if (bruteForce.isAccountLocked(uname)) {
            messages.send(p, "auth.account-locked")
            return
        }
        if (bruteForce.isIpLocked(ip)) {
            messages.send(p, "auth.ip-locked")
            return
        }
        val cd = maxOf(bruteForce.accountCooldownRemaining(uname), bruteForce.ipCooldownRemaining(ip))
        if (cd > 0) {
            messages.send(p, "auth.cooldown", mapOf("seconds" to ((cd / 1000) + 1).toString()))
            return
        }

        // async verify
        plugin.scheduler.runAsync({
            val ok = passwordHasher.verify(password, acc.passwordHash)
            plugin.scheduler.runGlobal({
                if (!p.isOnline) return@runGlobal
                // state may have changed while hashing (admin action / timeout)
                if (isAuthenticated(p)) return@runGlobal
                if (ok) {
                    bruteForce.recordSuccess(uname, ip)
                    markAuthenticated(p, uname, false)
                } else {
                    bruteForce.recordFailure(uname, ip)
                    if (bruteForce.isAccountLocked(uname)) {
                        messages.send(p, "auth.account-locked")
                        notifyAdmins("admin.notify-locked", mapOf("player" to uname, "ip" to ip))
                    } else if (bruteForce.isIpLocked(ip)) {
                        messages.send(p, "auth.ip-locked")
                        notifyAdmins("admin.notify-locked", mapOf("player" to uname, "ip" to ip))
                    } else {
                        messages.send(p, "login.wrong")
                    }
                }
            })
        })
    }

    fun doLogout(p: Player) {
        if (!isAuthenticated(p)) {
            messages.send(p, "auth.not-authenticated")
            return
        }
        val uname = usernameFor(p)
        // save location
        storage.updateLastLocation(uname, p.location)
        sessions.revokeUser(uname)
        authenticated.remove(p.uniqueId)
        pending.add(p.uniqueId)
        recordJoinTime(p.uniqueId)
        restrictions.markUnauthenticated(p)
        // teleport to auth spawn? After logout, send to auth spawn
        sendToAuthSpawn(p)
        createAuthBossBar(p)
        messages.send(p, "logout.success")
        applyHiding(p)
    }

    fun doUnregister(p: Player) {
        if (!isAuthenticated(p)) {
            messages.send(p, "auth.not-authenticated")
            return
        }
        val uname = usernameFor(p)
        rememberCurrentLocation(p)
        storage.deleteAccount(uname)
        sessions.revokeUser(uname)
        authenticated.remove(p.uniqueId)
        pending.add(p.uniqueId)
        recordJoinTime(p.uniqueId)
        restrictions.markUnauthenticated(p)
        sendToAuthSpawn(p)
        createAuthBossBar(p)
        messages.send(p, "unregister.success")
        applyHiding(p)
    }

    // ---- admin helpers (return false when the target is not registered) ----

    fun adminUnregister(targetName: String): Boolean {
        val lower = targetName.lowercase(Locale.ROOT)
        if (!storage.accountExists(lower)) return false
        val tp = Bukkit.getPlayerExact(targetName)
        if (tp != null) rememberCurrentLocation(tp)
        storage.deleteAccount(lower)
        sessions.revokeUser(lower)
        if (tp != null) {
            authenticated.remove(tp.uniqueId)
            pending.add(tp.uniqueId)
            recordJoinTime(tp.uniqueId)
            restrictions.markUnauthenticated(tp)
            messages.send(tp, "admin.account-deleted")
            sendToAuthSpawn(tp)
            createAuthBossBar(tp)
            applyHiding(tp)
        }
        return true
    }

    /**
     * Resets the target's password and, when online, forces them to authenticate again.
     * Hashing runs off the server thread; the callback receives the temporary
     * password (or `null` when the account does not exist).
     */
    fun adminResetPassword(targetName: String, callback: Consumer<String?>) {
        val lower = targetName.lowercase(Locale.ROOT)
        if (!storage.accountExists(lower)) {
            callback.accept(null)
            return
        }
        val temp = generateTempPassword()
        plugin.scheduler.runAsync({
            val hash = passwordHasher.hash(temp)
            plugin.scheduler.runGlobal({
                storage.updatePassword(lower, hash)
                sessions.revokeUser(lower)
                val tp = Bukkit.getPlayerExact(targetName)
                if (tp != null) forceReauth(tp, "admin.password-reset", mapOf("password" to temp))
                callback.accept(temp)
            })
        })
    }

    /**
     * Sets a new password for the target account without knowing the old one.
     * Hashing runs off the server thread; the callback receives `false`
     * when the account does not exist or the password is invalid.
     */
    fun adminForceChangePassword(
            targetName: String,
            newPassword: String?,
            callback: Consumer<Boolean>
    ) {
        val lower = targetName.lowercase(Locale.ROOT)
        if (!storage.accountExists(lower) || newPassword == null) {
            callback.accept(false)
            return
        }
        val min = plugin.configManager.getInt("password.min-length", 6)
        val max = plugin.configManager.getInt("password.max-length", 64)
        if (newPassword.length < min || newPassword.length > max || !validInput(newPassword)) {
            callback.accept(false)
            return
        }
        plugin.scheduler.runAsync({
            val hash = passwordHasher.hash(newPassword)
            plugin.scheduler.runGlobal({
                storage.updatePassword(lower, hash)
                sessions.revokeUser(lower)
                val tp = Bukkit.getPlayerExact(targetName)
                if (tp != null) forceReauth(tp, "admin.force-password-target", null)
                callback.accept(true)
            })
        })
    }

    /** Removes auth state from an online player and sends them back to the auth spawn. */
    private fun forceReauth(tp: Player, messageKey: String, placeholders: Map<String, String>?) {
        // The player is already online, so the saved last location may be
        // stale. Remember the current spot before moving them to the auth area.
        rememberCurrentLocation(tp)
        authenticated.remove(tp.uniqueId)
        pending.add(tp.uniqueId)
        recordJoinTime(tp.uniqueId)
        restrictions.markUnauthenticated(tp)
        messages.send(tp, messageKey, placeholders)
        sendToAuthSpawn(tp)
        createAuthBossBar(tp)
        applyHiding(tp)
    }

    fun generateTempPassword(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789"
        val sb = StringBuilder()
        for (i in 0 until 10) sb.append(chars[random.nextInt(chars.length)])
        return sb.toString()
    }

    fun adminUnlock(targetName: String): Boolean {
        val lower = targetName.lowercase(Locale.ROOT)
        if (!storage.accountExists(lower)) return false
        bruteForce.unlockAccount(lower)
        val tp = Bukkit.getPlayerExact(targetName)
        if (tp != null) {
            tp.address?.address?.hostAddress?.let { bruteForce.unlockIp(it) }
        }
        return true
    }

    fun adminRevoke(targetName: String): Boolean {
        val lower = targetName.lowercase(Locale.ROOT)
        if (!storage.accountExists(lower)) return false
        sessions.revokeUser(lower)
        val tp = Bukkit.getPlayerExact(targetName)
        if (tp != null && isAuthenticated(tp)) {
            authenticated.remove(tp.uniqueId)
            pending.add(tp.uniqueId)
            recordJoinTime(tp.uniqueId)
            restrictions.markUnauthenticated(tp)
            sendToAuthSpawn(tp)
            createAuthBossBar(tp)
            messages.send(tp, "session.revoked")
            applyHiding(tp)
        }
        return true
    }

    fun adminSetSpawn(admin: Player, fallback: Boolean) {
        if (fallback) spawns.setFallbackSpawn(admin.location)
        else spawns.setAuthSpawn(admin.location)
    }

    /** @return a status line, or `null` when the account is not registered. */
    fun status(targetName: String): String? {
        val lower = targetName.lowercase(Locale.ROOT)
        val acc = storage.getAccount(lower) ?: return null
        val locked = bruteForce.isAccountLocked(lower)
        val failed = storage.getFailedAttempts(lower)
        val lockRem = bruteForce.accountLockRemaining(lower)
        val session = sessions.canUseSessions()
        return "registered=" + acc.registered +
                " failed=" + failed +
                " locked=" + locked +
                " lockRemaining=" + (lockRem / 1000) + "s" +
                " sessions=" + session
    }

    // timeout checker

    private fun checkTimeouts() {
        val timeoutSec = plugin.configManager.getInt("auth.timeout-seconds", 60)
        val now = System.currentTimeMillis()
        val timeoutMs = timeoutSec * 1000L
        for (id in ArrayList(pending)) {
            val p = Bukkit.getPlayer(id)
            if (p == null) {
                pending.remove(id)
                joinTimes.remove(id)
                removeBossBarById(id)
                continue
            }
            val jt = joinTimes[id]
            if (jt == null) {
                joinTimes[id] = now
                continue
            }
            val remaining = timeoutMs - (now - jt)
            if (remaining <= 0) {
                removeBossBar(p)
                kick(p, "auth.timeout")
                pending.remove(id)
                joinTimes.remove(id)
            } else {
                updateBossBar(p, remaining, timeoutSec)
            }
        }
    }

    private fun removeBossBarById(id: UUID) {
        val bar = authBossBars.remove(id) ?: return
        try {
            bar.removeAll()
        } catch (_: Throwable) {
        }
    }

    fun recordJoinTime(id: UUID) {
        joinTimes[id] = System.currentTimeMillis()
    }

    /**
     * Kicks a player, preferring the Component-based `kick` method and
     * falling back to the deprecated String overload on older servers.
     */
    private fun kick(
            player: Player,
            messageKey: String,
            placeholders: Map<String, String>? = null
    ) {
        var text = messages.raw(messageKey)
        if (placeholders != null) {
            for ((name, value) in placeholders) text = text.replace("{$name}", value)
        }
        val component = messages.parse(text)
        if (component != null) {
            try {
                val kickComponent = player.javaClass.getMethod(
                        "kick", Class.forName("net.kyori.adventure.text.Component")
                )
                kickComponent.invoke(player, component)
                return
            } catch (_: Throwable) {
            }
        }
        try {
            val kickString = player.javaClass.getMethod("kickPlayer", String::class.java)
            kickString.invoke(player, messages.legacyText(text))
        } catch (_: Throwable) {
        }
    }

    private fun deny(
            e: AsyncPlayerPreLoginEvent,
            messageKey: String,
            placeholders: Map<String, String>? = null
    ) {
        var text = messages.raw(messageKey)
        if (placeholders != null) {
            for ((name, value) in placeholders) text = text.replace("{$name}", value)
        }
        e.disallow(
                AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                messages.legacyText(text)
        )
    }

    fun safeTeleport(p: Player?, loc: Location?) {
        if (p == null || loc == null) return
        try {
            loc.world?.loadChunk(loc.blockX shr 4, loc.blockZ shr 4)
        } catch (_: Throwable) {
        }
        val target = spawns.safeLocation(loc) ?: return
        try {
            val m = p.javaClass.getMethod("teleportAsync", Location::class.java)
            m.invoke(p, target)
        } catch (_: NoSuchMethodException) {
            plugin.scheduler.runGlobal({ p.teleport(target) })
        } catch (e: Exception) {
            plugin.logger.warning("teleport failed: ${e.message}")
        }
    }

    private fun hideUnauthenticated(): Boolean =
            plugin.configManager.getBoolean("restrictions.hide-unauthenticated", false)

    /** Hides an unauthenticated player from everyone, and everyone from them. */
    fun applyHiding(p: Player?) {
        if (p == null || !hideUnauthenticated()) return
        for (other in Bukkit.getOnlinePlayers()) {
            if (other == p) continue
            try {
                other.hidePlayer(plugin, p)
                p.hidePlayer(plugin, other)
            } catch (_: Exception) {
            }
        }
    }

    /** Restores visibility for a player who just authenticated. */
    fun applyUnhide(p: Player?) {
        if (p == null) return
        for (other in Bukkit.getOnlinePlayers()) {
            if (other == p) continue
            val otherAuthenticated = isAuthenticated(other)
            try {
                other.showPlayer(plugin, p)
                p.showPlayer(plugin, other)
            } catch (_: Exception) {
            }
            if (hideUnauthenticated() && !otherAuthenticated) {
                try {
                    other.hidePlayer(plugin, p)
                    p.hidePlayer(plugin, other)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun unhide(p: Player?) {
        if (p == null) return
        for (other in Bukkit.getOnlinePlayers()) {
            if (other == p) continue
            try {
                other.showPlayer(plugin, p)
                p.showPlayer(plugin, other)
            } catch (_: Exception) {
            }
        }
    }

    private fun ipOf(p: Player): String =
            p.address?.address?.hostAddress ?: "unknown"

    private fun validInput(s: String?): Boolean {
        if (s == null || s.isEmpty()) return false
        for (c in s) {
            if (Character.isISOControl(c)) return false
        }
        return true
    }

    // reload
    fun reload() {
        plugin.configManager.reload()
        messages.reload()
        plugin.storageConfig.reload()
        passwordHasher = createPasswordHasher()
    }

    private fun notifyAdmins(key: String, placeholders: Map<String, String>) {
        if (!plugin.configManager.getBoolean("logging.admin-notifications", true)) return
        for (online in Bukkit.getOnlinePlayers()) {
            if (online.hasPermission(Permissions.ADMIN_NOTIFY)) messages.send(online, key, placeholders)
        }
    }

    private fun createAuthBossBar(p: Player?) {
        if (p == null || !p.isOnline) return
        removeBossBar(p)
        if (!plugin.configManager.getBoolean("auth.bossbar.enabled", true)) return
        val timeoutSec = maxOf(1, plugin.configManager.getInt("auth.timeout-seconds", 60))
        val remainingMs = maxOf(0L, timeoutEndFor(p.uniqueId) - System.currentTimeMillis())
        val progress = maxOf(0.0, minOf(1.0, remainingMs / (timeoutSec * 1000.0)))
        val title = formatBossBarTitle(Math.ceil(remainingMs / 1000.0).toInt())
        try {
            val bar = Bukkit.createBossBar(title, BarColor.BLUE, BarStyle.SOLID)
            bar.progress = progress
            bar.addPlayer(p)
            authBossBars[p.uniqueId] = bar
        } catch (_: Throwable) {
        }
    }

    private fun updateBossBar(p: Player?, remainingMs: Long, timeoutSec: Int) {
        if (p == null) return
        val bar = authBossBars[p.uniqueId] ?: return
        val progress = maxOf(0.0, minOf(1.0, remainingMs / (maxOf(1, timeoutSec) * 1000.0)))
        try {
            bar.progress = progress
            bar.setTitle(formatBossBarTitle(Math.ceil(maxOf(0L, remainingMs) / 1000.0).toInt()))
        } catch (_: Throwable) {
        }
    }

    private fun formatBossBarTitle(secondsLeft: Int): String {
        val template = plugin.configManager.getString(
                "auth.bossbar.title",
                "<aqua>Login required</aqua> <gray>-</gray> <#D7D7D7>{seconds}s left</#D7D7D7>"
        )
        val text = template.replace("{seconds}", maxOf(0, secondsLeft).toString())
        // BossBar API takes legacy text; use MessageManager's formatter.
        return messages.legacyText(text)
    }

    private fun timeoutEndFor(id: UUID): Long {
        val timeoutSec = maxOf(1, plugin.configManager.getInt("auth.timeout-seconds", 60))
        val start = joinTimes[id] ?: System.currentTimeMillis()
        return start + timeoutSec * 1000L
    }

    fun removeBossBar(p: Player?) {
        if (p == null) return
        val bar = authBossBars.remove(p.uniqueId) ?: return
        try {
            bar.removeAll()
        } catch (_: Throwable) {
        }
    }

    private companion object {
        private val COMMAND_NAMES = listOf(
                "register", "login", "changepassword", "logout", "unregister", "auth"
        )
    }
}
