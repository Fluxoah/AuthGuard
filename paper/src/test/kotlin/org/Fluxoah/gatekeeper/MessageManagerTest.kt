package org.Fluxoah.gatekeeper

import be.seeseemelk.mockbukkit.MockBukkit
import be.seeseemelk.mockbukkit.ServerMock
import org.Fluxoah.gatekeeper.messages.MessageManager
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.file.Files

class MessageManagerTest {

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
    fun literalPlaceholdersSurviveLegacyRendering() {
        val messages = MessageManager(plugin)
        messages.load()

        val rendered = messages.legacyText(
                "<gray>Usage:</gray> <white>/register \\<password> \\<confirmPassword></white>")

        assertTrue(rendered.contains("<password>"), rendered)
        assertTrue(rendered.contains("<confirmPassword>"), rendered)
    }

    @Test
    fun shippedRegisterMessageKeepsLiteralPlaceholders() {
        val messages = MessageManager(plugin)
        messages.load()

        val raw = messages.raw("register.required")

        assertTrue(raw.contains("\\<password> \\<password>"), raw)
    }

    @Test
    fun unescapedPlaceholdersAreRepairedOnEveryLoad() {
        val file = File(plugin.dataFolder, "messages.yml")
        Files.writeString(file.toPath(),
                "messages-version: 3\n" +
                        "prefix: \"<gray>[</gray><aqua>ᴀ</aqua><#D7D7D7>ɢ</#D7D7D7><gray>]</gray>\"\n" +
                        "register:\n" +
                        "  usage: \"<gray>Usage:</gray> <aqua>/register <password> <confirmPassword></aqua>\"\n")

        val messages = MessageManager(plugin)
        messages.load()

        val raw = messages.raw("register.usage")
        assertTrue(raw.contains("\\<password>"), raw)
        assertTrue(raw.contains("\\<confirmPassword>"), raw)
    }

    @Test
    fun everyShippedMessageRendersCompletely() {
        val messages = MessageManager(plugin)
        messages.load()

        val file = File(plugin.dataFolder, "messages.yml")
        val yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file)
        for (key in yaml.getKeys(true)) {
            val value = yaml.getString(key) ?: continue
            val rendered = messages.legacyText(value)
            for (tag in listOf("<gray>", "<red>", "<aqua>", "<white>", "<#D7D7D7>")) {
                assertTrue(!rendered.contains(tag), "$key still contains $tag: $rendered")
            }
        }
    }

    @Test
    fun prefixUsesSmallCapitalGlyphs() {
        val messages = MessageManager(plugin)
        messages.load()

        val prefix = messages.raw("prefix")

        assertTrue(prefix.contains("\u1D00"), prefix)
        assertTrue(prefix.contains("\u0262"), prefix)
        assertTrue(prefix.contains("<white>\u0262</white>"), prefix)
    }
}
