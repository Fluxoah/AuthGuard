<div align="center">

# AuthGuard

Secure, lightweight authentication for Minecraft servers.

Password accounts, brute-force protection, optional remembered sessions, and a locked-down
pre-login area for Paper, Purpur, Spigot, Bukkit-compatible forks, and Folia — with an optional
Velocity companion for proxy networks.

[![Version](https://img.shields.io/badge/version-1.0.0-blue)](https://github.com/Fluxoah/AuthGuard/releases)
[![CI](https://github.com/Fluxoah/AuthGuard/actions/workflows/ci.yml/badge.svg)](https://github.com/Fluxoah/AuthGuard/actions/workflows/ci.yml)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.x%20%7C%2026.x-3fb950)](https://papermc.io)
[![Java](https://img.shields.io/badge/Java-21-orange)](https://adoptium.net)
[![License](https://img.shields.io/badge/license-MIT-green)](LICENSE)

</div>

---

## Why AuthGuard

AuthGuard wraps the login step of a Minecraft server into a small, dependable plugin: one config
file, one SQLite database, and clear permission nodes. Unauthenticated players are frozen in place,
optionally hidden from the world and unable to chat, build, fight, open containers, ride vehicles,
take damage or use portals until they register or log in.

Everything is deliberately boring in the good way: Argon2id hashes, explicit per-node permission
checks, and no external services to run.

## Downloads

AuthGuard 1.0.0 ships exactly two artifacts:

| Artifact | Use it on |
|---|---|
| `AuthGuard-1.0.0.jar` | Paper, Purpur, Spigot, Bukkit-compatible forks, and Folia — one universal server jar |
| `AuthGuard-Velocity-1.0.0.jar` | Velocity 4.3.x proxies, only for proxy-side routing and restrictions |

The server jar works standalone. The Velocity jar is optional and never stores passwords. Use both
only when you run a Velocity network with a dedicated authentication server.

## Features

| | Feature | Notes |
|---|---|---|
| 🔐 | **Argon2id password hashing** | Per-account salt via BouncyCastle; parameters tunable in `config.yml` |
| 🛡️ | **Brute-force protection** | Per-account and per-IP rolling windows, lockouts and cooldowns |
| 🌐 | **Per-IP connection cap** | Limits simultaneous connections from one address (default `10`) |
| 🤖 | **Bot-flood protection** | Global and per-IP join-rate windows with a short attack lockout |
| 🧠 | **Remembered sessions** | Optional, online-mode only by default, IP-bound |
| 🚪 | **Auth spawn + return** | Teleport to the auth spawn, then back to where the player left off |
| 🧊 | **Restriction lockdown** | 20+ independently toggleable restrictions for unauthenticated players |
| 🎨 | **MiniMessage messages** | Small-capital `[ᴀɢ]` prefix, cyan/soft-gray theme, all text in `messages.yml` |
| 🗄️ | **SQLite storage** | Schema migrations run automatically on startup |
| ⚡ | **Folia-aware scheduling** | Entity/region/async schedulers with Bukkit fallbacks |
| 🧩 | **Granular permissions** | Every admin action has its own node; works with LuckPerms negations |
| 💎 | **FastLogin integration** | Optional premium auto-login when FastLogin verifies a player |
| 🔌 | **Plugin API** | Bukkit events/provider on servers, query API on Velocity |
| 🌐 | **Velocity routing** | Unauthenticated players stay on the auth server; chat and commands are locked |

## Installation

### Single server

1. Download `AuthGuard-1.0.0.jar`.
2. Drop it into your server's `plugins/` folder.
3. Restart the server.
4. Edit `plugins/AuthGuard/config.yml`, `messages.yml` and `storage.yml` as needed.
5. Run `/auth setspawn` in-game to set the authentication spawn.

AuthGuard needs **Java 21 or newer**. The same jar runs on Java 21 (1.21.x) and Java 25 (26.x)
because it is compiled to Java 21 bytecode.

### Velocity network

The proxy itself needs **Java 25** when running Velocity 4.3.x; backend servers still only need
Java 21.

1. Install `AuthGuard-1.0.0.jar` on every backend server that should authenticate players.
2. Install `AuthGuard-Velocity-1.0.0.jar` in the proxy's `plugins/` folder.
3. Set `authServer` in `plugins/authguard/config.json` on the proxy.
4. Restart the proxy and the backends.

See [Velocity setup](wiki/Velocity-Setup.md) for the full walkthrough and the plugin-message
contract.

> **Upgrading from Gatekeeper:** the data folder is `plugins/AuthGuard`, permission nodes use the
> `authguard.*` prefix, and the default database is `authguard.db`. Move existing data and
> LuckPerms grants accordingly.

## Version support

| Platform | Coverage |
|---|---|
| Paper | 1.21 – 1.21.11, 26.1 – 26.1.2, 26.2, 26.3 |
| Purpur | 26.1.2, 26.2, 26.3 (each compiled against its Purpur API) |
| Spigot / Bukkit-compatible | 1.21 – 26.3 (API floor is Spigot 1.21) |
| Folia | 1.21 – 26.3 |
| Velocity | 4.3.x (boot-tested on 4.3.1) |

The universal server jar declares `api-version: "1.21"` and is compiled against the Spigot 1.21 API.
Every supported Paper, Spigot, Purpur and Folia line is then compiled against its own API in CI so a
removed or changed method is caught before release.

## Commands

### Player commands

| Command | Aliases | Description |
|---|---|---|
| `/register <password> <confirmPassword>` | `/reg` | Create an account |
| `/login <password>` | `/l` | Log in |
| `/logout` | `/lo` | End your session |
| `/unregister` | `/unreg` | Delete your account |
| `/auth` | `/authguard`, `/ag` | Show plugin info |

### Admin commands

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
| `/changepassword <player> <newPassword>` | `authguard.admin.resetpassword` |

`/changepassword` is a shortcut for `/auth changepassword`. Tab completion only suggests
subcommands the sender may use and only lists online players for target subcommands.

### Proxy command

| Command | Permission | Description |
|---|---|---|
| `/authguard status` | `authguard.admin` | Show tracked proxy state |
| `/authguard reload` | `authguard.admin` | Reload `config.json` |
| `/authguard version` | `authguard.admin` | Show the proxy plugin version |

Alias: `/ag`.

## Permissions

Every node is declared in `plugin.yml`, so LuckPerms and other Bukkit permission managers pick them
up automatically.

### Player nodes

| Node | Default | Description |
|---|---|---|
| `authguard.use` | everyone | Parent node for all player command permissions |
| `authguard.command.register` | everyone | Use `/register` |
| `authguard.command.login` | everyone | Use `/login` |
| `authguard.command.logout` | everyone | Use `/logout` |
| `authguard.command.unregister` | everyone | Use `/unregister` |
| `authguard.command.auth` | everyone | View `/auth` info |
| `authguard.bypass` | nobody | Skip authentication entirely — trusted accounts, bots, NPCs |

### Admin nodes

| Node | Default | Grants |
|---|---|---|
| `authguard.admin` | op | Every `authguard.admin.*` node below |
| `authguard.admin.reload` | op | `/auth reload` |
| `authguard.admin.setspawn` | op | `/auth setspawn`, `/auth setfallbackspawn` |
| `authguard.admin.status` | op | `/auth status`, `/auth seepassword` |
| `authguard.admin.unregister` | op | `/auth unregister` |
| `authguard.admin.resetpassword` | op | Password reset/change commands |
| `authguard.admin.unlock` | op | `/auth unlock` |
| `authguard.admin.revoke` | op | `/auth revoke` |
| `authguard.admin.notify` | op | In-game lockout alerts |
| `authguard.*` | op | Everything above |

Admin checks use their own node — operator status is never required. Command toggles in
`config.yml` work independently of permissions: a command must be enabled in config **and** the
sender must have its permission node.

## Configuration

Files live in `plugins/AuthGuard/`. `/auth reload` refreshes `config.yml` and `messages.yml`; changing `storage.yml` requires a server restart.

| File | Purpose |
|---|---|
| `config.yml` | Passwords, brute force, connections, bot protection, sessions, spawns, restrictions, logging |
| `messages.yml` | Every player-facing message (MiniMessage); missing keys are filled on load |
| `storage.yml` | Database type and SQLite file name |
| `authguard.db` | SQLite database, created on first start |

### Key options

| Key | Default | Meaning |
|---|---|---|
| `commands.*` | `true` | Enable or disable each top-level command |
| `auth.timeout-seconds` | `60` | Kick unauthenticated players after this long |
| `auth.timeout-check-ticks` | `20` | How often the timeout check runs |
| `auth.join-message-delay-ticks` | `2` | Delay login/register/bypass messages after join |
| `auth.post-auth-teleport-delay-ticks` | `2` | Delay the return teleport after login |
| `auth.post-auth-settle-ticks` | `5` | Delay velocity/fall reset after that teleport |
| `auth.auth-spawn-delay-ticks` | `2` | Delay the initial auth-spawn teleport |
| `auth.auth-spawn-retry-ticks` | `2` | Delay the auth-spawn safety retry |
| `auth.auth-spawn-settle-ticks` | `20` | Delay the final platform/fall check |
| `auth.bossbar.enabled` | `true` | Show a countdown boss bar to unauthenticated players |
| `auth.bossbar.color` / `style` | `BLUE` / `SOLID` | Boss bar appearance |
| `password.min-length` / `max-length` | `6` / `64` | Accepted password length |
| `password.argon2.memory-kb` | `16384` | Argon2id memory cost |
| `password.argon2.iterations` | `2` | Argon2id time cost |
| `password.argon2.parallelism` | `1` | Argon2id lanes |
| `bruteforce.max-failed-per-account` | `5` | Failures before an account lock |
| `bruteforce.max-failed-per-ip` | `10` | Failures before an IP lock |
| `bruteforce.registration-spam-window-seconds` | `60` | Registration rate window |
| `bruteforce.max-registrations-per-ip` | `3` | Registration attempts per IP per window |
| `connections.max-per-ip` | `10` | Simultaneous connections per IP; `0` disables |
| `connections.reservation-seconds` | `30` | Pre-login slot reservation timeout |
| `bot-protection.enabled` | `true` | Enable join-flood and bot protection |
| `bot-protection.max-connections-global` | `50` | Join attempts allowed server-wide |
| `bot-protection.max-connections-per-ip` | `20` | Join attempts allowed per IP |
| `bot-protection.window-seconds` | `10` | Sliding window for both limits |
| `bot-protection.min-interval-millis` | `250` | Minimum gap between connections from one IP |
| `bot-protection.attack-lockout-seconds` | `5` | Global pause after a flood |
| `bot-protection.cleanup-seconds` | `60` | How often stale flood windows are purged |
| `bot-protection.whitelist` | `[]` | Usernames that skip flood checks |
| `sessions.enabled` | `true` | Enable remembered sessions |
| `sessions.expiry-seconds` | `600` | Session lifetime; capped at 600 seconds (10 minutes) |
| `sessions.ip-match` | `true` | Bind sessions to the player's IP |
| `sessions.online-mode-only` | `true` | Refuse sessions unless the server is online-mode |
| `sessions.cleanup-seconds` | `60` | How often expired sessions are purged |
| `spawn.auth.*` | first world, above ground | Where unauthenticated players wait |
| `spawn.post-auth.mode` | `last-location` | `last-location` or fixed `coords` after login |
| `spawn.fallback.*` | first world | Fallback destination |
| `spawn.first-join.*` | enabled | Optional first-join destination |
| `restrictions.*` | mostly `true` | Toggle each lockdown rule independently |
| `restrictions.allowed-commands` | `register`, `reg`, `login`, `l`, `auth`, `authguard`, `ag` | Commands unauthenticated players may run |
| `logging.admin-notifications` | `true` | Send lockout alerts to `authguard.admin.notify` holders |

Values are validated on load and corrected values are written back to `config.yml`.

### Connection protection

AuthGuard checks every connection before the player joins. `connections.max-per-ip` caps how many
players can be online from one address at the same time; a pre-login reservation prevents a burst of
simultaneous connections from racing past the limit, and the slot is released on quit. Set it to `0`
to disable the cap, or raise it for households, schools and proxies that share one public IP.

`bot-protection` adds three independent flood checks: a server-wide join-attempt window, a per-IP
window, and a minimum interval between attempts from the same IP. Crossing the global limit puts the
server into a short attack lockout so a bot storm is rejected cheaply. Trusted automated accounts can
skip these checks with `bot-protection.whitelist`, and `authguard.bypass` accounts still authenticate
without a password.

### Authentication area

While unauthenticated, a player is held at the auth spawn, which defaults to the first world above
the terrain. Spawn and return teleports are checked for safe ground first, so players are not dropped
inside terrain. There they are invulnerable and untargetable. If the spawn column has nothing to
stand on (a void world or a spot above the build limit), the plugin sends a barrier block to that
player alone, invisible in survival but solid like normal ground.

After a successful `/login` or `/register` the player returns to the exact spot they joined at (or
the configured fixed coordinates). After `/logout` or `/unregister` they return to the auth spawn.

## Security model

- Passwords are hashed with Argon2id and a per-account salt; plaintext is never stored or logged.
- Failed attempts are tracked per account **and** per IP with a rolling window.
- IP addresses come from the server connection, never from spoofable forwarding headers.
- Per-IP connection caps and join-flood checks run before the player joins.
- Remembered sessions are server-side username records, IP-bound by default, with no client token.
  They are refused unless the server is online-mode (`sessions.online-mode-only: true`).
- `/auth resetpassword` generates a random temporary password and forces re-authentication.
- `/auth changepassword` sets a new password directly; existing passwords cannot be viewed because
  only Argon2id hashes are stored (`/auth seepassword` explains this in-game).
- SQL values always use prepared statements, and storage access is synchronized.
- The Velocity plugin never sees passwords and rejects client-originated state messages.

## FastLogin

AuthGuard can optionally integrate with [FastLogin](https://github.com/TuxCoding/FastLogin). When
FastLogin verifies a premium player and fires its auto-login event, AuthGuard marks that player as
authenticated without asking for an AuthGuard password.

- Optional: FastLogin is a `softdepend`; AuthGuard works normally without it.
- Enabled by default: `integrations.fastlogin.auto-login: true`.
- Safe by default: this only applies to FastLogin's premium auto-login event and does not weaken
  password, session, brute-force, or proxy checks for other players.

## Offline-mode limitations

Minecraft's offline mode does not authenticate players, so AuthGuard can only protect the account
with a password. Remembered sessions rely on identity checks that offline mode cannot provide, which
is why they are disabled unless `sessions.online-mode-only` is turned off. Only do that if you accept
the risk of session hijacking by username/IP.

## Velocity

The Velocity companion is optional. When `authServer` is configured it:

- sends new players to the auth server first,
- prevents unauthenticated players from switching to a game server,
- locks chat and non-auth commands until a backend reports a successful login,
- returns authenticated players to the server they originally wanted.

When `authServer` is empty the proxy only mirrors state and never reroutes or restricts anyone.

Backends send state over the `authguard:main` plugin channel. The protocol is one-way
(backend → proxy), versioned, and rejects malformed or client-originated payloads.

## Plugin API

### Bukkit

```kotlin
val api = org.Fluxoah.gatekeeper.api.AuthGuardProvider.get() ?: return
if (api.isAuthenticated(player.uniqueId)) {
    // player has authenticated
}
```

`AuthGuardAPI` exposes `isAuthenticated`, `isPending`, `isRegistered`, and `lastKnownUsername`.
The API module also defines four cancellable/observable events:

- `AuthGuardPreRegisterEvent`
- `AuthGuardAuthenticatedEvent`
- `AuthGuardLogoutEvent`
- `AuthGuardAccountDeleteEvent`

### Velocity

```kotlin
val api = org.Fluxoah.gatekeeper.api.velocity.AuthGuardVelocityProvider.get() ?: return
when (api.state(player.uniqueId)) {
    ProxyAuthState.AUTHENTICATED -> { /* ... */ }
    ProxyAuthState.UNAUTHENTICATED -> { /* ... */ }
    ProxyAuthState.UNKNOWN -> { /* ... */ }
}
```

See [API](wiki/API.md) for details and build coordinates.

## Building from source

Requires **Java 21** and the bundled Gradle wrapper. AuthGuard is Kotlin 2.5 compiled to Java 21
bytecode; Kotlin, BouncyCastle and SQLite JDBC are shaded into the server jar, so servers do not need
Kotlin installed.

```bash
./gradlew clean test compileBukkitApi compilePurpurApi compileFoliaApi buildAll
```

| Task | What it does |
|---|---|
| `test` | Runs the JUnit 5 suite for `common`, `paper` and `velocity` |
| `compileBukkitApi` | Compiles the server sources against the Spigot/Bukkit API |
| `compilePurpurApi` | Compiles the server sources against every supported Purpur API |
| `compileFoliaApi` | Compiles the server sources against every supported Folia API |
| `buildAll` | Builds the two distribution jars |

Output:

```text
build/libs/AuthGuard-1.0.0.jar
build/libs/AuthGuard-Velocity-1.0.0.jar
```

`python3 scripts/verify-jars.py` checks the built archives, descriptors, resources, Java 21 class
versions and shading. It does not replace a live-server boot test.

The CI workflow runs one job per platform and one for Velocity. Paper runs the unit suite, every
Paper compatibility compile, and the full distribution build; Purpur, Spigot/Bukkit and Folia are
compile-verified against their own APIs.

### Project layout

```text
common/        Platform-independent protocol, storage, hashing and security managers
paper/         Universal Bukkit/Paper/Purpur/Spigot/Folia plugin
velocity/      Velocity proxy companion
api/paper/     Public Bukkit API and events
api/velocity/  Public Velocity query API
build-logic/   Shared Gradle convention plugins
wiki/          User and developer documentation
```

## Database

SQLite by default at `plugins/AuthGuard/authguard.db`. Schema migrations run automatically on
startup, so upgrading the jar is enough to move an existing database forward.

## Documentation

- [Installation](wiki/Installation.md)
- [Compatibility](wiki/Compatibility.md)
- [Configuration](wiki/Configuration.md)
- [Commands and permissions](wiki/Commands-and-Permissions.md)
- [Velocity setup](wiki/Velocity-Setup.md)
- [API](wiki/API.md)
- [Troubleshooting](wiki/Troubleshooting.md)
- [Building from source](wiki/Building-from-Source.md)

## License

AuthGuard is released under the [MIT License](LICENSE).

You may use it on any server, modify it to your liking, and share your changes. If you publish or
redistribute the plugin, modified or not, you must keep the copyright notice and clearly credit
**Fluxoah** with a link back to [this project](https://github.com/Fluxoah/AuthGuard). Do not publish
it as your own work.
