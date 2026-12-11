# Changelog

## Initial release

### Added
- The project now builds from Kotlin 2.5 sources with the Kotlin runtime shaded into the jar; Java 21 bytecode and the single-jar Paper/Purpur/Spigot/Folia support are unchanged.
- Configurable per-IP connection cap (`connections.max-per-ip`, default `10`) with a short pre-login reservation so simultaneous joins cannot exceed the limit.
- Bot-flood protection with global and per-IP join-rate windows, a minimum interval between attempts, an attack lockout, and a username whitelist.
- Initial AuthGuard 1.0.0 release (rebranded from Gatekeeper).
- Cyan and soft-gray message theme, rewritten chat messages, and a compact small-capital `[ᴀɢ]` prefix with a cyan A and a white G.
- Join prompts now show only the register/login line instead of the AuthGuard header.
- Safe spawn and teleport placement so players are never dropped inside blocks.
- Welcome messages after logging in, registering, and logging out.
- Per-command `config.yml` toggles for every command.
- Per-command LuckPerms nodes under `authguard.command.*`, plus a LuckPerms soft dependency.
- Existing `messages.yml` files are upgraded in place: missing keys are added and the shipped default prefix is refreshed without touching custom values.
- Password-based authentication: `/register`, `/login`, `/logout`, `/unregister`.
- Admin-only `/changepassword <player> <newPassword>` and `/auth changepassword` (requires `authguard.admin.resetpassword`); normal players no longer see the command.
- Literal command placeholders such as `<password>` and `<player>` render correctly in chat, titles and action bars instead of being stripped as MiniMessage tags.
- Admin commands under `/auth` (`help`, `reload`, `setspawn`, `setfallbackspawn`, `status`, `unregister`, `resetpassword`, `changepassword`, `seepassword`, `unlock`, `revoke`) with granular `authguard.admin.*` permissions.
- Configurable auth spawn world/coordinates (including Multiverse-Core worlds) and a post-auth destination mode (`last-location` or fixed `coords`).
- Countdown boss bar (60 seconds by default) for unauthenticated players.
- Join prompts are sent just after the join message instead of before it.
- Argon2id password hashing with per-account salt.
- Brute-force protection (per-account/per-IP failed-attempt windows, lockouts, cooldowns) and per-IP registration rate limiting.
- Optional remembered sessions (IP-bound, online-mode only by default).
- Auth spawn / fallback spawn handling with safe return to previous location.
- Restriction lockdown for unauthenticated players (movement, chat/commands, interaction, damage, inventory, vehicles/portals, etc.) with configurable allowed commands.
- SQLite storage with automatic schema initialization/migration.
- Folia/Paper/Bukkit scheduler adapter support and MiniMessage-based messages.
