package org.Fluxoah.gatekeeper

import be.seeseemelk.mockbukkit.MockBukkit
import be.seeseemelk.mockbukkit.ServerMock
import be.seeseemelk.mockbukkit.entity.PlayerMock
import org.Fluxoah.gatekeeper.permissions.Permissions
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** Exercises command toggles and permission-filtered tab completion through the real plugin. */
class CommandPermissionTest {

    private lateinit var server: ServerMock
    private lateinit var plugin: Gatekeeper

    @BeforeEach
    fun setUp() {
        server = MockBukkit.mock()
        plugin = MockBukkit.load(Gatekeeper::class.java)
    }

    @AfterEach
    fun tearDown() {
        MockBukkit.unmock()
    }

    @Test
    fun disabledCommandRepliesWithNotice() {
        plugin.configManager.get().set("commands.login", false)

        val command = plugin.getCommand("login")
        assertNotNull(command)
        command!!.execute(server.consoleSender, "login", arrayOf("secret"))

        val reply = server.consoleSender.nextMessage() ?: ""
        assertTrue(reply.contains("disabled"), "Unexpected reply: $reply")
    }

    @Test
    fun adminCompletionOnlySuggestsPermittedSubcommands() {
        val player = PlayerMock(server, "Tester")
        val command = plugin.getCommand("auth")
        assertNotNull(command)

        player.addAttachment(plugin, Permissions.COMMAND_AUTH, true)
        player.addAttachment(plugin, Permissions.ADMIN_STATUS, true)
        player.addAttachment(plugin, Permissions.ADMIN_UNLOCK, true)

        val suggestions = command!!.tabCompleter!!
                .onTabComplete(player, command, "auth", arrayOf(""))
                ?.map { it.lowercase() }
                ?: emptyList()

        assertTrue(suggestions.contains("status"), "status was not suggested: $suggestions")
        assertTrue(suggestions.contains("unlock"), "unlock was not suggested: $suggestions")
        assertFalse(suggestions.contains("reload"), "reload must stay hidden: $suggestions")
        assertFalse(suggestions.contains("revoke"), "revoke must stay hidden: $suggestions")
    }
}
