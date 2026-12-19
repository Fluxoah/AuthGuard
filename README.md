<div align="center">

# AuthGuard

Secure, lightweight authentication for Minecraft servers.

Password accounts, brute-force protection, and a locked-down pre-login area for Paper, Purpur,
Spigot, Bukkit-compatible forks, and Folia — with an optional Velocity companion.

[![Version](https://img.shields.io/badge/version-1.0.1-blue)](https://github.com/Fluxoah/AuthGuard/releases)
[![CI](https://github.com/Fluxoah/AuthGuard/actions/workflows/ci.yml/badge.svg)](https://github.com/Fluxoah/AuthGuard/actions/workflows/ci.yml)
[![License](https://img.shields.io/badge/license-MIT-green)](LICENSE)

</div>

## Downloads

| Jar | Use it on |
|---|---|
| `AuthGuard-1.0.1.jar` | Paper, Purpur, Spigot, Bukkit-compatible forks, and Folia |
| `AuthGuard-Velocity-1.0.1.jar` | Velocity 4.3.x proxies, only if you run a proxy network |

The server jar works on its own. The Velocity jar is optional and never sees passwords.

## Quick start

### Single server

1. Put `AuthGuard-1.0.1.jar` in the server's `plugins/` folder.
2. Start the server once to generate its files.
3. Set the waiting area with `/auth setspawn`.
4. Edit `plugins/AuthGuard/config.yml` and `messages.yml` as needed.
5. Run `/auth reload` after editing config or messages; restart after editing `storage.yml`.

The server jar needs **Java 21 or newer**. The same Java 21 bytecode runs on 1.21.x and 26.x servers.

### Velocity network

1. Install `AuthGuard-1.0.1.jar` on each backend that authenticates players.
2. Put `AuthGuard-Velocity-1.0.1.jar` in the proxy's `plugins/` folder.
3. Set `authServer` in `plugins/authguard/config.json`.
4. Restart the proxy and backends.

Velocity 4.3.x needs **Java 25** on the proxy. With `authServer` configured, new players go to the
auth server first and cannot chat or run game commands until they log in.

## What it does

- Password accounts with `/register` and `/login`, hashed with Argon2id and a per-account salt
- Brute-force limits, IP locks, cooldowns, registration limits, IP connection caps, and bot-flood protection
- Optional remembered sessions that are IP-bound and online-mode-only by default
- Players are frozen at the auth spawn until they authenticate, with customizable restrictions
- Safe auth, post-auth, fallback, and first-join spawns
- All messages live in `messages.yml` and support MiniMessage
- SQLite storage with automatic schema setup and migration
- Granular `authguard.*` permissions and a small read-only Bukkit/Velocity API
- Optional FastLogin premium auto-login integration

## Commands

| Command | Aliases | Use |
|---|---|---|
| `/register <password> <confirmPassword>` | `/reg` | Create an account |
| `/login <password>` | `/l` | Log in |
| `/logout` | `/lo` | End your session |
| `/unregister` | `/unreg` | Delete your account |
| `/auth` | `/authguard`, `/ag` | Show plugin info |

Admins use `/auth help` to list subcommands. The main ones are:

| Command | Permission |
|---|---|
| `/auth reload` | `authguard.admin.reload` |
| `/auth setspawn`, `/auth setfallbackspawn` | `authguard.admin.setspawn` |
| `/auth status <player>` | `authguard.admin.status` |
| `/auth unregister <player>` | `authguard.admin.unregister` |
| `/auth resetpassword <player>` | `authguard.admin.resetpassword` |
| `/auth unlock <player>` | `authguard.admin.unlock` |
| `/auth revoke <player>` | `authguard.admin.revoke` |

Proxy commands are `/authguard status`, `/authguard reload`, and `/authguard version` (alias `/ag`).

## Permissions

Player command permissions are granted through `authguard.use`. `authguard.bypass` skips
authentication and should only go to trusted bots, NPCs, or service accounts.

Administrators use `authguard.admin` or the individual `authguard.admin.*` nodes. Operator status is
never required by the code. Every node is declared in `plugin.yml`, so permission managers pick them
up automatically.

## Configuration

Files live in `plugins/AuthGuard/`:

| File | Purpose |
|---|---|
| `config.yml` | Passwords, limits, sessions, spawns, restrictions, messages behavior, integrations |
| `messages.yml` | Player-facing messages |
| `storage.yml` | Database type and SQLite file name |
| `authguard.db` | SQLite database, created on first start |

Useful options include `auth.timeout-seconds`, `password.min-length`, `bruteforce.*`,
`connections.max-per-ip`, `bot-protection.*`, `sessions.*`, `spawn.*`, and `restrictions.*`.
Defaults and comments are in `config.yml`.

## Security notes

- Passwords are hashed with Argon2id; plaintext is never stored or logged.
- Failed attempts are tracked per account and per IP.
- IP addresses come from the server connection, never forwarding headers.
- Sessions are server-side and IP-bound by default.
- SQL uses prepared statements and synchronized storage access.
- The Velocity plugin never receives passwords and rejects client-originated state messages.

## Supported versions

| Platform | Coverage |
|---|---|
| Paper | 1.21 – 1.21.11, 26.1 – 26.1.2, 26.2, 26.3 |
| Purpur | 26.1.2, 26.2, 26.3 |
| Spigot / Bukkit-compatible | 1.21 – 26.3 |
| Folia | 1.21 – 26.3 |
| Velocity | 4.3.x |

The server jar declares `api-version: "1.21"` and is compiled against the Spigot 1.21 API floor.
Each supported API line is compile-checked in CI. Paper/Purpur 26.x artifacts are experimental, and
there is no Folia 26.4 API yet.

## Building

Requires Java 21 and the bundled Gradle wrapper.

```bash
./gradlew clean test compileBukkitApi compilePurpurApi compileFoliaApi buildAll
```

The two jars are written to `build/libs/`.

## License

AuthGuard is released under the [MIT License](LICENSE). Do not republish it as your own work.
