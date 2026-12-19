package org.Fluxoah.gatekeeper.velocity

import com.google.gson.JsonParser
import org.Fluxoah.gatekeeper.velocity.config.ProxySettings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ProxySettingsTest {

    @TempDir
    lateinit var directory: Path

    @Test
    fun writesDefaultsWhenFileIsMissing() {
        val settings = ProxySettings.load(directory)
        val file = directory.resolve("config.json")

        assertTrue(Files.isRegularFile(file))
        assertTrue(settings.enabled)
        assertTrue(settings.enforceAuthServer)
        assertTrue(settings.restrictChat)
        assertTrue(settings.restrictCommands)
        assertTrue(settings.allowedCommand("/login"))
        assertTrue(settings.allowedCommand("authguard:register"))
        assertFalse(settings.allowedCommand("gamemode"))
    }

    @Test
    fun readsPartialConfigAndKeepsDefaultsForMissingKeys() {
        Files.writeString(directory.resolve("config.json"), """
            {
              "authServer": "auth",
              "fallbackServer": "survival",
              "restrictChat": false,
              "allowedCommands": ["login", " AuthGuard "]
            }
        """.trimIndent())

        val settings = ProxySettings.load(directory)

        assertEquals("auth", settings.authServer)
        assertEquals("survival", settings.fallbackServer)
        assertFalse(settings.restrictChat)
        assertTrue(settings.restrictCommands)
        assertFalse(settings.allowedCommand("ag"))
        assertTrue(settings.allowedCommand("authguard"))
    }

    @Test
    fun unknownKeysSurviveARewrite() {
        val file = directory.resolve("config.json")
        Files.writeString(file, """
            {
              "authServer": "auth",
              "customSetting": "keep-me",
              "messages": { "customMessage": "also-keep-me" }
            }
        """.trimIndent())

        val settings = ProxySettings.load(directory)
        settings.save()

        val root = JsonParser.parseString(Files.readString(file)).asJsonObject
        assertEquals("keep-me", root.get("customSetting").asString)
        assertEquals("also-keep-me", root.getAsJsonObject("messages").get("customMessage").asString)
        assertEquals("auth", root.get("authServer").asString)
    }

    @Test
    fun invalidJsonIsReplacedWithDefaults() {
        val file = directory.resolve("config.json")
        Files.writeString(file, "{ this is not json")

        val settings = ProxySettings.load(directory)

        assertEquals("", settings.authServer)
        assertTrue(Files.readString(file).contains("\"enabled\""))
    }
}
