package org.Fluxoah.gatekeeper

import org.Fluxoah.gatekeeper.permissions.Permissions
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/** Keeps [Permissions] and `plugin.yml` from drifting apart. */
class PermissionsTest {

    private fun pluginYml(): YamlConfiguration {
        val stream = javaClass.getResourceAsStream("/plugin.yml")
                ?: error("plugin.yml is missing from the test classpath")
        return InputStreamReader(stream, StandardCharsets.UTF_8).use {
            YamlConfiguration.loadConfiguration(it)
        }
    }

    @Test
    fun permissionConstantsAreDeclared() {
        val permissions = pluginYml().getConfigurationSection("permissions")
                ?: error("plugin.yml has no permissions section")
        val constants = listOf(
                Permissions.USE,
                Permissions.COMMAND_REGISTER,
                Permissions.COMMAND_LOGIN,
                Permissions.COMMAND_LOGOUT,
                Permissions.COMMAND_UNREGISTER,
                Permissions.COMMAND_AUTH,
                Permissions.BYPASS,
                Permissions.ADMIN,
                Permissions.ADMIN_RELOAD,
                Permissions.ADMIN_SETSPAWN,
                Permissions.ADMIN_STATUS,
                Permissions.ADMIN_UNREGISTER,
                Permissions.ADMIN_RESETPASSWORD,
                Permissions.ADMIN_UNLOCK,
                Permissions.ADMIN_REVOKE,
                Permissions.ADMIN_NOTIFY
        )

        constants.forEach { node ->
            assertTrue(permissions.contains(node), "Missing permission node in plugin.yml: $node")
        }
    }

    @Test
    fun commandPermissionsAreDeclared() {
        val config = pluginYml()
        val permissions = config.getConfigurationSection("permissions")
                ?: error("plugin.yml has no permissions section")
        val commands = config.getConfigurationSection("commands")
                ?: error("plugin.yml has no commands section")

        commands.getKeys(false).forEach { name ->
            val node = commands.getString("$name.permission") ?: return@forEach
            assertTrue(permissions.contains(node), "Command /$name uses undeclared permission: $node")
        }
    }

    @Test
    fun parentNodesGrantTheirChildren() {
        val permissions = pluginYml().getConfigurationSection("permissions")
                ?: error("plugin.yml has no permissions section")

        listOf(
                Permissions.COMMAND_REGISTER,
                Permissions.COMMAND_LOGIN,
                Permissions.COMMAND_LOGOUT,
                Permissions.COMMAND_UNREGISTER,
                Permissions.COMMAND_AUTH
        ).forEach { child ->
            assertTrue(
                    permissions.getBoolean("${Permissions.USE}.children.$child"),
                    "${Permissions.USE} does not grant $child"
            )
        }

        listOf(
                Permissions.ADMIN_RELOAD,
                Permissions.ADMIN_SETSPAWN,
                Permissions.ADMIN_STATUS,
                Permissions.ADMIN_UNREGISTER,
                Permissions.ADMIN_RESETPASSWORD,
                Permissions.ADMIN_UNLOCK,
                Permissions.ADMIN_REVOKE,
                Permissions.ADMIN_NOTIFY
        ).forEach { child ->
            assertTrue(
                    permissions.getBoolean("${Permissions.ADMIN}.children.$child"),
                    "${Permissions.ADMIN} does not grant $child"
            )
        }
    }
}
