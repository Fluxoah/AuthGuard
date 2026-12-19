# Changelog

All notable changes to AuthGuard are documented here. This project follows
[Semantic Versioning](https://semver.org/).

## 1.0.1 - 2026-12-19

### Fixes

- Post-auth invulnerability no longer gets stuck: restriction state is restored on the owning player
  region thread (Folia-safe) and re-applied after auth/post-login teleports, so authenticated players
  can take damage normally again.

## 1.0.0 - 2026-12-13

Initial release. AuthGuard ships as one universal server jar plus an optional Velocity companion,
both versioned from a single central version.

### Features

- Password-based accounts with `/register`, `/login`, `/logout` and `/unregister`, backed by
  Argon2id hashing with a per-account salt.
- Optional FastLogin integration: premium auto-login events from FastLogin can authenticate players
  in AuthGuard (`integrations.fastlogin.auto-login`, enabled by default).
- Brute-force protection with per-account and per-IP attempt windows, lockouts and cooldowns, plus
  per-IP registration rate limiting.
- Connection-flood and bot protection with global and per-IP join-rate windows, a minimum interval
  between attempts, a temporary global lockout and a username whitelist.
- Per-IP connection cap (`connections.max-per-ip`, default `10`) with pre-login reservations and
  automatic release on quit or failed login.
- Optional remembered sessions that are IP-bound and restricted to online mode by default.
- Pre-login lockdown for unauthenticated players: movement, chat/commands, block break/place,
  interaction, entity interaction, damage, PvP, inventory, containers, vehicles and portals, with
  configurable allowed commands.
- Configurable auth spawn, fallback spawn and first-join spawn, with safe teleport placement so
  players are never dropped inside blocks.
- Countdown boss bar for unauthenticated players.
- Admin commands under `/auth` (`help`, `reload`, `setspawn`, `setfallbackspawn`, `status`,
  `unregister`, `resetpassword`, `changepassword`, `forcechangepassword`, `seepassword`, `unlock`,
  `revoke`) with granular `authguard.admin.*` permissions.
- MiniMessage and legacy message rendering with a cyan and soft-gray theme, a compact small-capital
  `[ᴀɢ]` prefix and literal `<password>`/`<player>` placeholders.
- SQLite storage with automatic schema initialization and migration.
- Paper, Purpur, Spigot/Bukkit-compatible forks and Folia support through a scheduler adapter with
  feature detection and correct region/entity/global scheduling.
- Optional Velocity companion (`AuthGuard-Velocity-1.0.0.jar`) that routes unauthenticated players
  to an auth server, blocks game-server switching, and restricts chat and non-auth commands.
- One-way `authguard:main` plugin-message protocol between backends and the proxy. Client-originated
  state messages are rejected.
- Public Bukkit API (`AuthGuardAPI`, `AuthGuardProvider`) and four events: pre-register,
  authenticated, logout and account-delete.
- Public Velocity API (`VelocityAuthGuardAPI`, `AuthGuardVelocityProvider`) for querying proxy-side
  authentication state.
- `/authguard status`, `/authguard reload` and `/authguard version` proxy commands.
- One universal server jar covering Minecraft 1.21 through 26.3, built with a Kotlin DSL
  multi-module layout, a version catalog, and shared `build-logic` convention plugins.

### Fixes

- Restriction toggles for PvP, entity damage, incoming damage and mob targeting are now respected
  instead of being ignored while unauthenticated.
- The legacy renderer keeps literal `<password>` and `<command>` placeholders instead of dropping
  them when Adventure is unavailable.
- Proxy chat and usage messages render literal angle brackets correctly.
- The secondary auth-spawn teleport now uses the same safe, platform-aware path as the first one,
  including on Folia.
- Post-teleport fall-distance and velocity resets now run on the owning region thread on Folia.
- Blocked proxy chat is sent privately to the player instead of being broadcast as a chat message.
- Malformed backend plugin messages are swallowed instead of being forwarded to clients.
- Concurrent login commands can no longer race past the cooldown and lock checks while Argon2
  verifies, and concurrent registrations can no longer bypass the per-IP cap.
- Hidden pending players stay hidden when an authenticated player joins with bypass or a session.
- Argon2 memory and parallelism are validated together so no combination can break every login.
- `storage.yml` changes are documented as requiring a restart; `/auth reload` refreshes config and
  messages only.
- Remembered sessions are documented as server-side username records with no client token, and the
  unused secret generation was removed.
- Unused message keys and helpers were removed from the shipped configuration and code.
- Remembered sessions now default to 10 minutes and are hard-capped at 10 minutes with
  `sessions.expiry-seconds`.
- Timer intervals, teleport/message delays and boss bar color/style are now configurable instead of
  being hardcoded.
- Missing numeric options are written into older `config.yml` files on load, and registration no
  longer marks a player authenticated if the account could not be saved.
- Pre-login rejections from IP limits and lockouts no longer consume the global flood budget.
- Escalated login cooldowns are retained after a lockout expires instead of dropping to the base
  delay.
- Backend plugin messages with trailing bytes are rejected, and unknown Velocity config keys now
  survive a rewrite.
- Added `scripts/verify-jars.py` to check every shipped jar, descriptor, resource and shaded class.

### Notes

- Java 21 is required to build and run the server jar; 26.x servers run it on Java 25 unchanged.
- The Velocity companion is compiled against the vendored 4.3.2 API and boot-tested on Velocity
  4.3.1.
- Release smoke test: the server jar loaded and enabled on Paper, Purpur and Folia 1.21.11 with
  Java 21 and on the same three platforms at 26.3 with Java 25. The proxy jar loaded on Velocity
  4.3.1 with Java 25. Spigot is compile-checked but was not boot-tested here, and full player
  behavior still needs a staging-server check.
