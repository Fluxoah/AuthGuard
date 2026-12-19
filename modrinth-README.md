<div align="center">

# AuthGuard

Secure, lightweight authentication for Minecraft servers.

<a href="https://github.com/Fluxoah/AuthGuard"><img src="https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/compact/available/github_vector.svg" alt="Available on GitHub" height="33"></a>
<a href="https://purpurmc.org"><img src="https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/compact/supported/purpur_vector.svg" alt="Purpur" height="33"></a>
<a href="https://papermc.io/software/velocity"><img src="https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/compact/supported/velocity_vector.svg" alt="Velocity" height="33"></a>

</div>

AuthGuard adds password login/register protection for Minecraft servers. Players who are not logged in stay in a safe auth area and can’t play until they authenticate.

## Highlights

- Password auth (`/register`, `/login`) with Argon2id hashing
- Brute-force protection, IP limits, and optional remembered sessions
- Optional FastLogin premium auto-login
- Works on Paper, Purpur, Spigot, Bukkit-compatible forks, and Folia (one server jar)
- Optional Velocity companion for proxy networks

## Install (quick)

1. Drop `AuthGuard-1.0.1.jar` into your server `plugins/` folder.
2. Start the server, then set the auth spawn with `/auth setspawn`.
3. (Optional) For Velocity networks, install `AuthGuard-Velocity-1.0.1.jar` on the proxy and set `authServer` in `plugins/authguard/config.json`.
