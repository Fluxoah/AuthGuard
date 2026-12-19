<div align="center">

# AuthGuard

Secure, lightweight authentication for Minecraft servers.

<a href="https://github.com/Fluxoah/AuthGuard"><img src="https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/compact/available/github_vector.svg" alt="Available on GitHub" height="32"></a>
<a href="https://purpurmc.org"><img src="https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/compact/supported/purpur_vector.svg" alt="Purpur" height="32"></a>
<a href="https://papermc.io/software/velocity"><img src="https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/compact/supported/velocity_vector.svg" alt="Velocity" height="32"></a>

AuthGuard adds password accounts, brute-force protection, optional remembered sessions, and a locked-down pre-login area to Minecraft servers. It runs as one universal server jar on Paper, Purpur, Spigot, Bukkit-compatible forks, and Folia. A separate Velocity companion handles routing and restrictions on proxy networks.

</div>

---

## What it does

Unauthenticated players stay at the auth spawn and cannot chat, run game commands, build, fight, open containers, ride vehicles, take damage, or use portals. Once they register or log in, AuthGuard returns them to where they joined and restores their normal state.

The server side is self-contained: one SQLite database, a few YAML files, and no external service. Passwords are hashed with Argon2id and a per-account salt.

AuthGuard can also integrate with [FastLogin](https://github.com/TuxCoding/FastLogin): when FastLogin verifies a premium player, AuthGuard can log them in automatically without weakening password, session, brute-force, or proxy checks for other players.

## Features

- Argon2id password hashing through BouncyCastle, with cost settings in `config.yml`
- Per-account and per-IP login attempt windows, lockouts, and cooldowns
- Per-IP registration rate limiting
- Per-IP simultaneous connection cap with pre-login reservations
- Join-flood and bot protection with global/per-IP windows, minimum interval, temporary lockout, and a username whitelist
- Optional remembered sessions, IP-bound and online-mode-only by default
- Configurable auth, post-auth, fallback, and first-join spawns with safe placement
- Individually toggleable restrictions for unauthenticated players
- Countdown boss bar and MiniMessage messages with a small-capital `[ᴀɢ]` prefix
- SQLite storage with automatic schema initialization and migration
- Bukkit/Paper/Purpur/Spigot/Folia support through one jar and a scheduler adapter with feature detection
- Granular `authguard.*` permissions, including separate nodes for every admin action
- Optional Velocity routing that keeps pending players on the auth server
- Optional FastLogin integration for premium auto-login
- Public Bukkit and Velocity APIs for other plugins

## Downloads

| Artifact | Install it on |
|---|---|
| `AuthGuard-1.0.0.jar` | Paper, Purpur, Spigot, Bukkit-compatible forks, and Folia |
| `AuthGuard-Velocity-1.0.0.jar` | Velocity 4.3.x proxies, if you run a proxy network |

The server jar works on its own. The Velocity jar is optional and never sees passwords.

## Version support

| Platform | Supported versions |
|---|---|
| Paper | 1.21 – 1.21.11, 26.1 – 26.1.2, 26.2, 26.3 |
| Purpur | 26.1.2, 26.2, 26.3 |
| Spigot / Bukkit-compatible | 1.21 – 26.3 |
| Folia | 1.21 – 26.3 |
| Velocity | 4.3.x |

The server jar declares `api-version: "1.21"` and is compiled to Java 21 bytecode.

Velocity 4.3.x requires Java 25 on the proxy. Backend servers only need Java 21 or newer.

## Installation

### Single server

1. Put `AuthGuard-1.0.0.jar` in the server's `plugins/` folder.
2. Start the server once to generate the configuration files.
3. Edit `plugins/AuthGuard/config.yml` and `messages.yml` as needed.
4. Set the waiting area with `/auth setspawn`.
5. Run `/auth reload` after editing `config.yml` or `messages.yml`; restart the server after editing `storage.yml`.

### Velocity network

1. Install `AuthGuard-1.0.0.jar` on every backend that should authenticate players.
2. Put `AuthGuard-Velocity-1.0.0.jar` in the proxy's `plugins/` folder.
3. Set `authServer` in `plugins/authguard/config.json`.
4. Restart the proxy and backends.

With `authServer` configured, the proxy sends new players to the auth server first, blocks game-server switching until a backend reports success, and locks chat and non-auth commands. With an empty `authServer`, it only mirrors state.

## Commands

| Command | Aliases | Use |
|---|---|---|
| `/register <password> <confirmPassword>` | `/reg` | Create an account |
| `/login <password>` | `/l` | Log in |
| `/logout` | `/lo` | End the session |
| `/unregister` | `/unreg` | Delete your account |
| `/auth` | `/authguard`, `/ag` | Show plugin info |
| `/changepassword <player> <newPassword>` | `/changepass`, `/cp` | Admin password change shortcut |

Admin subcommands:

| Command | Permission |
|---|---|
| `/auth help` | `authguard.admin` |
| `/auth reload` | `authguard.admin.reload` |
| `/auth setspawn` | `authguard.admin.setspawn` |
| `/auth setfallbackspawn` | `authguard.admin.setspawn` |
| `/auth status <player>` | `authguard.admin.status` |
| `/auth unregister <player>` | `authguard.admin.unregister` |
| `/auth resetpassword <player>` | `authguard.admin.resetpassword` |
| `/auth changepassword <player> <newPassword>` | `authguard.admin.resetpassword` |
| `/auth forcechangepassword <player> <newPassword>` | `authguard.admin.resetpassword` |
| `/auth seepassword <player>` | `authguard.admin.status` |
| `/auth unlock <player>` | `authguard.admin.unlock` |
| `/auth revoke <player>` | `authguard.admin.revoke` |

Proxy commands are `/authguard status`, `/authguard reload`, and `/authguard version` (alias `/ag`), all requiring `authguard.admin`.

## Permissions

Player commands are enabled for everyone through `authguard.use` and its children. `authguard.bypass` skips authentication and should only go to trusted bots, NPCs, or service accounts.

Admin nodes are `authguard.admin` or its individual children. Operator status is never required by the code. A command must be enabled in `config.yml` and allowed by its permission node.

All nodes are declared in `plugin.yml`, so LuckPerms and other permission managers pick them up automatically.

## Configuration

Files live in `plugins/AuthGuard/`:

| File | Purpose |
|---|---|
| `config.yml` | Commands, passwords, brute force, connections, bot protection, sessions, spawns, restrictions, logging |
| `messages.yml` | Every player-facing message, using MiniMessage |
| `storage.yml` | Database type and SQLite file name |
| `authguard.db` | SQLite database, created on first start |

Common settings:

| Key | Default | Meaning |
|---|---|---|
| `auth.timeout-seconds` | `60` | Kick pending players after this many seconds |
| `auth.timeout-check-ticks` | `20` | How often the timeout check runs |
| `auth.join-message-delay-ticks` | `2` | Delay join/login messages |
| `auth.post-auth-teleport-delay-ticks` | `2` | Delay the return teleport after login |
| `auth.post-auth-settle-ticks` | `5` | Delay velocity/fall reset after that teleport |
| `auth.auth-spawn-delay-ticks` | `2` | Delay the initial auth-spawn teleport |
| `auth.auth-spawn-retry-ticks` | `2` | Delay the auth-spawn safety retry |
| `auth.auth-spawn-settle-ticks` | `20` | Delay the final platform/fall check |
| `auth.bossbar.enabled` | `true` | Show the login countdown boss bar |
| `auth.bossbar.color` / `style` | `BLUE` / `SOLID` | Boss bar appearance |
| `password.min-length` / `max-length` | `6` / `64` | Accepted password length |
| `password.argon2.memory-kb` | `16384` | Argon2id memory cost |
| `password.argon2.iterations` | `2` | Argon2id time cost |
| `bruteforce.max-failed-per-account` | `5` | Failures before an account lock |
| `bruteforce.max-failed-per-ip` | `10` | Failures before an IP lock |
| `connections.max-per-ip` | `10` | Simultaneous connections per IP; `0` disables |
| `bot-protection.enabled` | `true` | Enable join-flood checks |
| `bot-protection.cleanup-seconds` | `60` | How often stale flood windows are purged |
| `sessions.enabled` | `true` | Enable remembered sessions |
| `sessions.ip-match` | `true` | Bind sessions to the player's IP |
| `sessions.online-mode-only` | `true` | Refuse sessions unless the server is online-mode |
| `sessions.cleanup-seconds` | `60` | How often expired sessions are purged |
| `sessions.expiry-seconds` | `600` | Session lifetime; capped at 10 minutes |
| `spawn.post-auth.mode` | `last-location` | Return to the pre-auth spot, or use fixed `coords` |
| `restrictions.*` | mostly `true` | Toggle each pre-login lockdown rule |

Values are validated on load, and corrected values are written back to `config.yml`.

## Security notes

- Passwords are never stored or logged; only Argon2id hashes are kept.
- IPs come from the server connection, never from forwarding headers.
- Failed logins are tracked per account and per IP, with cooldowns and lockouts.
- `/auth resetpassword` creates a random temporary password and forces re-authentication.
- SQL values use prepared statements and storage access is synchronized.
- The proxy receives authentication state only. Client-originated state messages are rejected.
- Remembered sessions are server-side username records with no client token; they are IP-bound by default.
- Offline mode cannot verify identity. Remembered sessions are disabled on offline-mode servers unless `sessions.online-mode-only` is changed, which allows username/IP session hijacking.

## Plugin API

Bukkit:

```kotlin
val api = org.Fluxoah.gatekeeper.api.AuthGuardProvider.get()
if (api != null && api.isAuthenticated(player.uniqueId)) {
    // authenticated
}
```

The Bukkit API exposes `isAuthenticated`, `isPending`, `isRegistered`, and `lastKnownUsername`, plus pre-register, authenticated, logout, and account-delete events.

Velocity:

```kotlin
val api = org.Fluxoah.gatekeeper.api.velocity.AuthGuardVelocityProvider.get()
val authenticated = api?.isAuthenticated(player.uniqueId) ?: false
```

## Building

Requires Java 21 and the included Gradle wrapper.

```bash
./gradlew clean test compileBukkitApi compilePurpurApi compileFoliaApi buildAll
```

The build produces:

```text
build/libs/AuthGuard-1.0.0.jar
build/libs/AuthGuard-Velocity-1.0.0.jar
```

CI compiles the same server sources against every supported Paper, Spigot, Purpur, and Folia API, then builds both distribution jars.

## Documentation and support

- [Documentation](https://github.com/Fluxoah/AuthGuard/tree/main/wiki)
- [Installation](https://github.com/Fluxoah/AuthGuard/blob/main/wiki/Installation.md)
- [Compatibility](https://github.com/Fluxoah/AuthGuard/blob/main/wiki/Compatibility.md)
- [Configuration](https://github.com/Fluxoah/AuthGuard/blob/main/wiki/Configuration.md)
- [Commands and permissions](https://github.com/Fluxoah/AuthGuard/blob/main/wiki/Commands-and-Permissions.md)
- [Velocity setup](https://github.com/Fluxoah/AuthGuard/blob/main/wiki/Velocity-Setup.md)
- [API](https://github.com/Fluxoah/AuthGuard/blob/main/wiki/API.md)
- [Troubleshooting](https://github.com/Fluxoah/AuthGuard/blob/main/wiki/Troubleshooting.md)
- [Report an issue](https://github.com/Fluxoah/AuthGuard/issues)

## License

AuthGuard is released under the [MIT License](https://github.com/Fluxoah/AuthGuard/blob/main/LICENSE). If you publish or redistribute it, keep the copyright notice and credit **Fluxoah** with a link back to [the project](https://github.com/Fluxoah/AuthGuard).
