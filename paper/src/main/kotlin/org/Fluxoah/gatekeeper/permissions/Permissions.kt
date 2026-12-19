package org.Fluxoah.gatekeeper.permissions

/**
 * Permission nodes declared in `plugin.yml`. LuckPerms and Bukkit both read
 * those declarations, so these constants only keep the Kotlin checks and the
 * YAML in sync.
 */
object Permissions {

    /** Use the player authentication commands. */
    const val USE = "authguard.use"

    /** Individual command nodes, also inherited through [USE]. */
    const val COMMAND_REGISTER = "authguard.command.register"
    const val COMMAND_LOGIN = "authguard.command.login"
    const val COMMAND_LOGOUT = "authguard.command.logout"
    const val COMMAND_UNREGISTER = "authguard.command.unregister"
    const val COMMAND_AUTH = "authguard.command.auth"

    /** Skip authentication entirely (trusted accounts, bots, NPCs). */
    const val BYPASS = "authguard.bypass"

    /** Parent node granting every admin sub-permission. */
    const val ADMIN = "authguard.admin"
    const val ADMIN_RELOAD = "authguard.admin.reload"
    const val ADMIN_SETSPAWN = "authguard.admin.setspawn"
    const val ADMIN_STATUS = "authguard.admin.status"
    const val ADMIN_UNREGISTER = "authguard.admin.unregister"
    const val ADMIN_RESETPASSWORD = "authguard.admin.resetpassword"
    const val ADMIN_UNLOCK = "authguard.admin.unlock"
    const val ADMIN_REVOKE = "authguard.admin.revoke"
    const val ADMIN_NOTIFY = "authguard.admin.notify"
}
