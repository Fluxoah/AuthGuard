<div align="center">

# AuthGuard

Secure, lightweight authentication for Minecraft servers.

AuthGuard adds password-based accounts, brute-force protection, optional remembered sessions, and a locked-down lobby for players who haven't authenticated yet. It supports Paper, Purpur, Spigot, Bukkit-compatible servers, and Folia.

[![Version](https://img.shields.io/badge/version-1.0.0-blue)](https://github.com/Fluxoah/AuthGuard/releases)
[![CI](https://github.com/Fluxoah/AuthGuard/actions/workflows/ci.yml/badge.svg)](https://github.com/Fluxoah/AuthGuard/actions/workflows/ci.yml)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.x%20%7C%2026.x-3fb950)](https://papermc.io)
[![Java](https://img.shields.io/badge/Java-21-orange)](https://adoptium.net)
[![License](https://img.shields.io/badge/license-MIT-green)](LICENSE)

</div>

---

## Table of contents

- [Why AuthGuard](#why-authguard)
- [Features](#features)
- [Installation](#installation)
- [Version support](#version-support)
- [Commands](#commands)
- [Permissions](#permissions)
- [LuckPerms setup](#luckperms-setup)
- [Configuration](#configuration)
- [Security model](#security-model)
- [Offline-mode limitations](#offline-mode-limitations)
- [Platform support](#platform-support)
- [Building from source](#building-from-source)
- [Database](#database)
- [License](#license)

---

## Why AuthGuard

AuthGuard wraps the login step of a Minecraft server into a small, dependable plugin: one config
file, one SQLite database, and clear permission nodes. Unauthenticated players are frozen in place,
hidden from the world and unable to chat, build, fight, open containers, ride vehicles, take damage
or use portals until they register or log in.

Everything is deliberately boring in the good way: Argon2id hashes, explicit per-node permission
checks, and no external services to run.

## Features

| | Feature | Notes |
|---|---|---|
| 🔐 | **Argon2id password hashing** | Per-account salt via BouncyCastle, parameters tunable in `config.yml` |
| 🛡️ | **Brute-force protection** | Per-account and per-IP rolling windows, lockouts and cooldowns |
| 🌐 | **Per-IP connection cap** | Limits simultaneous connections from one address (default `10`) |
| 🤖 | **Bot-flood protection** | Global and per-IP join-rate windows with a short attack lockout |
| 🧠 | **Remembered sessions** | Optional, online-mode only by default, IP-bound |
| 🚪 | **Auth spawn + return** | Teleport to the auth spawn, then back to where the player left off |
| 🧊 | **Restriction lockdown** | 20+ independently toggleable restrictions for unauthenticated players |
| 🎨 | **MiniMessage messages** | Small-capital `[ᴀɢ]` prefix, cyan/soft-gray theme, and messages from `messages.yml` |
| 🗄️ | **SQLite storage** | Schema migrations run automatically on startup |
| ⚡ | **Folia-aware scheduling** | Entity/region/async schedulers with Bukkit fallbacks |
| 🧩 | **Granular permissions** | Every admin action has its own node; works with LuckPerms negations |
| 👻 | **Visibility control** | Optionally hide unauthenticated players from everyone, and vice versa |

## Installation

1. Download `AuthGuard-<version>.jar` from [releases](https://github.com/Fluxoah/AuthGuard/releases).
2. Drop it into your server's `plugins/` folder.
3. Restart the server.
4. Edit `plugins/AuthGuard/config.yml`, `messages.yml` and `storage.yml` as needed.
5. Run `/auth setspawn` in-game to set the authentication spawn.

AuthGuard needs **Java 21 or newer**. 26.x servers run Java 25; the jar's Java 21 bytecode runs on both.

> **Upgrading from Gatekeeper:** the plugin data folder is now `plugins/AuthGuard`, permission nodes
> use the `authguard.*` prefix, and the default database file is `authguard.db`. Move your existing
> data and LuckPerms grants accordingly.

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
| `/changepassword <player> <newPassword>` | `authguard.admin.resetpassword` |
| `/auth seepassword <player>` | `authguard.admin.status` |
| `/auth unlock <player>` | `authguard.admin.unlock` |
| `/auth revoke <player>` | `authguard.admin.revoke` |

`/changepassword` is a shortcut for `/auth changepassword`. It is declared with the
`authguard.admin.resetpassword` permission in `plugin.yml`, so Minecraft hides it from normal players
in `/help` and gives them a permission error instead of running it.

Tab completion only suggests the subcommands the sender is allowed to use, and only lists online
players for subcommands that take a target.

## Permissions

Every node is declared in `plugin.yml`, so LuckPerms and any other Bukkit permission manager pick
them up automatically — no manual registration required.

### Player nodes

| Node | Default | Description |
|---|---|---|
| `authguard.use` | everyone | Parent node for all player command permissions below |
| `authguard.command.register` | everyone | Use `/register` |
| `authguard.command.login` | everyone | Use `/login` |
| `authguard.command.logout` | everyone | Use `/logout` |
| `authguard.command.unregister` | everyone | Use `/unregister` |
| `authguard.command.auth` | everyone | View `/auth` info; admin subcommands still need their own nodes |
| `authguard.bypass` | nobody | Skip authentication entirely — trusted accounts, bots, NPCs |

Command toggles in `config.yml` work independently of permissions: a command must be enabled in
config **and** the sender must have its permission node.

### Admin nodes

| Node | Default | Grants |
|---|---|---|
| `authguard.admin` | op | Every `authguard.admin.*` node below |
| `authguard.admin.reload` | op | `/auth reload` |
| `authguard.admin.setspawn` | op | `/auth setspawn`, `/auth setfallbackspawn` |
| `authguard.admin.status` | op | `/auth status` |
| `authguard.admin.unregister` | op | `/auth unregister` |
| `authguard.admin.resetpassword` | op | `/auth resetpassword`, `/auth changepassword`, `/changepassword` |
| `authguard.admin.unlock` | op | `/auth unlock` |
| `authguard.admin.revoke` | op | `/auth revoke` |
| `authguard.admin.notify` | op | In-game lockout alerts |
| `authguard.*` | op | Everything above |

Admin checks use their own node — operator status is never required. That means LuckPerms negations,
temporary grants and per-group permissions all behave exactly as expected.

## LuckPerms setup

AuthGuard does not need the LuckPerms API: declarations in `plugin.yml` are enough, and the console
logs when LuckPerms is detected on startup.

```bash
# Everyone can authenticate (this also grants the authguard.command.* nodes)
/lp group default permission set authguard.use true

# Control each command individually (after enabling it in config.yml)
/lp group default permission set authguard.command.login true
/lp group default permission set authguard.command.register true
/lp group default permission set authguard.command.logout true
/lp group default permission set authguard.command.unregister true
/lp group default permission set authguard.command.auth true

# Helpers can inspect and unlock accounts
/lp group helper permission set authguard.admin.status true
/lp group helper permission set authguard.admin.unlock true

# Admins get the whole admin tree
/lp group admin permission set authguard.admin true

# Trusted bot account skips auth entirely
/lp user BuildBot permission set authguard.bypass true

# Deny a specific admin while keeping the group grant
/lp user SomeMod permission set authguard.admin.resetpassword false
```

AuthGuard declares `LuckPerms` as a soft dependency so it loads after LuckPerms when both are
installed. The console log also confirms when LuckPerms is detected.

Granting `authguard.admin` also grants every node listed under its `children` in `plugin.yml`, so
`/auth` shows the full subcommand set to those groups.

## Configuration

Files live in `plugins/AuthGuard/` and reload with `/auth reload`.

| File | Purpose |
|---|---|
| `config.yml` | Passwords, brute force, connection limits, bot protection, sessions, spawns, restrictions, logging |
| `messages.yml` | Every user-facing message (MiniMessage format); missing keys are filled in automatically on load |
| `storage.yml` | Database type and file name |

### Key options

| Key | Default | Meaning |
|---|---|---|
| `commands.register` / `commands.login` / `commands.logout` / `commands.unregister` / `commands.auth` | `true` | Enable or disable each top-level command |
| `commands.changepassword` | `true` | Enable the admin `/changepassword` shortcut (still requires `authguard.admin.resetpassword`) |
| `auth.timeout-seconds` | `60` | Kick unauthenticated players after this long |
| `auth.bossbar.enabled` | `true` | Show a countdown boss bar to unauthenticated players |
| `auth.bossbar.title` | login message | Boss bar text; `{seconds}` is replaced with the time left |
| `password.min-length` / `max-length` | `6` / `64` | Accepted password length |
| `password.argon2.memory-kb` | `16384` | Argon2id memory cost |
| `password.argon2.iterations` | `2` | Argon2id time cost |
| `password.argon2.parallelism` | `1` | Argon2id lanes |
| `bruteforce.max-failed-per-account` | `5` | Failures before an account lock |
| `bruteforce.max-failed-per-ip` | `10` | Failures before an IP lock |
| `bruteforce.failed-window-seconds` | `300` | Rolling window for failure counting |
| `bruteforce.account-lockout-seconds` | `300` | Account lock duration |
| `bruteforce.ip-lockout-seconds` | `600` | IP lock duration |
| `connections.max-per-ip` | `10` | Maximum simultaneous connections from one IP; `0` disables the cap |
| `connections.reservation-seconds` | `30` | How long a pre-login slot is held if a player never finishes joining |
| `bot-protection.enabled` | `true` | Enable join-flood and bot protection |
| `bot-protection.max-connections-global` | `50` | Join attempts allowed server-wide inside the window |
| `bot-protection.max-connections-per-ip` | `20` | Join attempts allowed from one IP inside the window |
| `bot-protection.window-seconds` | `10` | Sliding window used by both flood limits |
| `bot-protection.min-interval-millis` | `250` | Minimum gap between two connections from one IP |
| `bot-protection.attack-lockout-seconds` | `5` | Pause applied to all new connections after a flood |
| `bot-protection.whitelist` | `[]` | Usernames that always skip flood checks |
| `sessions.enabled` | `true` | Enable remembered sessions |
| `sessions.expiry-seconds` | `86400` | Session lifetime |
| `sessions.online-mode-only` | `true` | Refuse sessions unless the server is online-mode |
| `spawn.auth.world` | `world` | World unauth players wait in (any world name, including Multiverse-Core worlds) |
| `spawn.auth.above-ground` | `true` | Place the auth spawn on top of the terrain at its X/Z so nobody lands inside a block |
| `spawn.auth.x` / `y` / `z` | `0.0` / `64.0` / `0.0` | Auth spawn coordinates |
| `spawn.post-auth.mode` | `last-location` | `last-location` returns players to where they joined; `coords` always uses the coordinates below |
| `spawn.post-auth.world` / `x` / `y` / `z` | `world` / `0.0` / `64.0` / `0.0` | Fixed post-login/register destination when mode is `coords` |
| `restrictions.prevent-targeting` | `true` | Stop mobs from targeting unauthenticated players |
| `restrictions.*` | mostly `true` | Toggle each lockdown rule individually |
| `restrictions.allowed-commands` | auth commands | Commands unauth players may still run |
| `logging.admin-notifications` | `true` | Send lockout alerts to `authguard.admin.notify` holders |

`restrictions` covers movement, block break/place, interaction, entity interaction, damage, PvP,
item drop/pickup, inventories, chat, commands, eating, containers, vehicles, portals, flight,
damage intake, mob targeting and optional invisibility. Values are validated on load and corrected
values are written back to `config.yml`.

### Connection protection

AuthGuard checks every connection before the player joins. `connections.max-per-ip` caps how many
players can be online from one address at the same time; a pre-login reservation prevents a burst of
simultaneous connections from racing past the limit, and the slot is released on quit. Set it to `0`
to disable the cap, or raise it for households, schools and proxies that share one public IP.

`bot-protection` adds three independent flood checks: a server-wide join-attempt window, a per-IP
window, and a minimum interval between attempts from the same IP. Crossing the global limit puts the
server into a short attack lockout (`attack-lockout-seconds`) so a bot storm is rejected cheaply.
Trusted automated accounts can skip these checks with `bot-protection.whitelist`, and
`authguard.bypass` accounts still authenticate without a password.

### Authentication area

While a player is unauthenticated they are held at the auth spawn, which defaults to **0 / 0 in the
first world, on top of the terrain**. Spawn and return teleports are checked for safe ground first,
so players are not dropped inside terrain. There they are invulnerable and untargetable, so mobs,
other players and explosions cannot hurt them. If the spawn column has nothing to stand on (a void
world or a spot above the build limit), the plugin sends a barrier block to that player alone: it is
invisible in survival, solid like normal ground, and only they can stand on it.

After a successful `/login` or `/register` the player is teleported back to the exact spot they
joined at (or their last saved position). Set `spawn.post-auth.mode: coords` to send everyone to the
configured `spawn.post-auth` world and coordinates instead. After `/logout` or `/unregister` they
return to the auth spawn.

## Security model

- Passwords are hashed with Argon2id and a per-account salt; plaintext is never stored or logged.
- Failed attempts are tracked per account **and** per IP with a rolling window.
- IP addresses come from the server connection, never from spoofable forwarding headers.
- Per-IP connection caps and join-flood checks run before the player joins, so a bot storm is
  rejected without creating player objects or touching the database.
- Remembered sessions are bound to the IP by default and are refused entirely unless the server is
  in online mode (`sessions.online-mode-only: true`).
- `/auth resetpassword` generates a random temporary password and forces the target to re-authenticate.
- `/auth changepassword` lets an admin set a new password directly; plaintext passwords cannot be
  viewed because only Argon2id hashes are stored (`/auth seepassword` explains this in-game).

## Offline-mode limitations

Minecraft's offline mode does not authenticate players, so AuthGuard can only protect the account
with a password. Remembered sessions rely on identity checks that offline mode cannot provide, which
is why they are disabled unless `sessions.online-mode-only` is turned off. Only do that if you accept
the risk of session hijacking by username/IP.

## Version support

One jar covers the whole modern line. It is compiled against the **oldest API it calls** (Minecraft
1.21.1) and declares `api-version: "1.21"`, so newer servers accept it rather than refusing it:

| Release line | Versions | Status |
|---|---|---|
| 1.21.x | 1.21 – 1.21.11 (last release of the old numbering) | ✅ Supported |
| 26.x | 26.1, 26.1.1, 26.1.2, 26.2, 26.3 | ✅ Supported |

- Bukkit only rejects a plugin whose `api-version` is **newer** than the server, so `1.21` is the
  compatibility floor: every later release, including the calendar-versioned 26.x line, loads the
  same jar.
- Java 21 bytecode runs unchanged on the Java 21 (1.21.x) and Java 25 (26.x) runtimes.
- Version-sensitive features use feature detection instead of version-string parsing: Folia is
  detected by class presence, teleports use `teleportAsync` when present, player item picks use
  `EntityPickupItemEvent`, and kicks prefer the Component API with a string fallback. Nothing tests
  for a `1.` prefix, so the switch from `1.21.11` to `26.1` does not affect loading or behavior.
- `folia-supported: true` stays declared, so Folia builds load without a separate jar.

## Platform support

| Platform | Status |
|---|---|
| Paper 1.21.x | ✅ Tested (unit suite + build) |
| Paper 26.1 – 26.3 | ✅ Same API floor, no separate build |
| Purpur | ✅ Compiles against the Purpur API (`compilePurpurApi`) |
| Spigot 1.21.x – 26.x | ✅ Compiles against the Spigot API (`compileBukkitApi`) |
| Bukkit-compatible forks | ✅ Expected to work |
| Folia | ✅ Compiles against the Folia API (`compileFoliaApi`); uses region/entity/async schedulers |

If a platform behaves differently, please open an issue with the server software and version.

## Building from source

Requires **Java 21** and the bundled Gradle wrapper. The plugin is written in Kotlin 2.5 and
compiled to Java 21 bytecode; the Kotlin runtime is shaded into the jar, so servers do not need
Kotlin installed.

```bash
./gradlew clean test compileBukkitApi compilePurpurApi compileFoliaApi buildAll
```

| Task | What it does |
|---|---|
| `test` | Runs the JUnit 5 suite (MockBukkit lifecycle + hashing + message rendering) |
| `compileBukkitApi` | Compiles all sources against the Spigot/Bukkit API baseline |
| `compilePurpurApi` | Compiles all sources against the Purpur API baseline |
| `compileFoliaApi` | Compiles all sources against the Folia API baseline |
| `buildAll` | Builds the shaded jar |

The GitHub Actions workflow runs every task above as a separate job, one per platform. Paper runs
the full unit suite; Purpur, Spigot/Bukkit and Folia are compile-verified against their own APIs.

Output: `build/libs/AuthGuard-1.0.0.jar`. `plugin.yml` placeholders (`${version}`, `${apiVersion}`,
`${foliaSupported}`) are expanded during `processResources`, and the Kotlin runtime plus the vendored
BouncyCastle and SQLite JDBC libraries are shaded into the jar.

The default build targets the 1.21 API floor, which is what keeps one jar working on 1.21.x and 26.x.
To compile against a newer API surface instead:

```bash
./gradlew clean test compileBukkitApi buildAll -PpaperApiVersion=26.1.2.build.+ -PapiVersion=26.1
```

Raising `-PapiVersion` makes the resulting jar refuse to load on 1.21.x servers, so keep the default
unless you ship a separate build per release line.

## Database

SQLite by default at `plugins/AuthGuard/authguard.db`. Schema migrations run automatically on
startup, so upgrading the jar is enough to move an existing database forward.

## License

AuthGuard is released under the [MIT License](LICENSE).

You may use it on any server, modify it to your liking, and share your changes. If you publish or
redistribute the plugin, modified or not, you must keep the copyright notice and clearly credit
**Fluxoah** with a link back to [this project](https://github.com/Fluxoah/AuthGuard). Do not publish
it as your own work.
