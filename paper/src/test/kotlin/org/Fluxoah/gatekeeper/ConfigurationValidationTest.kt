package org.Fluxoah.gatekeeper

import be.seeseemelk.mockbukkit.MockBukkit
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.File

class ConfigurationValidationTest {

    private lateinit var plugin: Gatekeeper

    @BeforeEach
    fun setUp() {
        MockBukkit.mock()
        plugin = MockBukkit.load(Gatekeeper::class.java)
    }

    @AfterEach
    fun tearDown() {
        MockBukkit.unmock()
    }

    private fun saveConfig() {
        plugin.configManager.get().save(File(plugin.dataFolder, "config.yml"))
    }

    @Test
    fun sessionExpiryIsCappedAtTenMinutes() {
        plugin.configManager.get().set("sessions.expiry-seconds", 86_400)
        saveConfig()
        plugin.configManager.reload()

        assertEquals(600, plugin.configManager.getInt("sessions.expiry-seconds", 86_400))
    }

    @Test
    fun missingNumericKeysAreWrittenOnLoad() {
        plugin.configManager.get().set("sessions.expiry-seconds", null)
        saveConfig()
        plugin.configManager.reload()

        assertEquals(600, plugin.configManager.getInt("sessions.expiry-seconds", 60))
        assertTrue(File(plugin.dataFolder, "config.yml").readText().contains("expiry-seconds: 600"))
    }

    @Test
    fun newlyConfigurableTimingValuesAreClamped() {
        plugin.configManager.get().set("auth.timeout-check-ticks", 0)
        plugin.configManager.get().set("auth.bossbar.color", "PINK")
        saveConfig()
        plugin.configManager.reload()

        assertEquals(5, plugin.configManager.getInt("auth.timeout-check-ticks", 20))
        assertEquals("PINK", plugin.configManager.getString("auth.bossbar.color", "BLUE"))
    }

    @Test
    fun fastLoginIntegrationDefaultsAreWritten() {
        plugin.configManager.get().set("integrations.fastlogin.auto-login", null)
        saveConfig()
        plugin.configManager.reload()

        assertTrue(plugin.configManager.getBoolean("integrations.fastlogin.auto-login", false))
        assertTrue(File(plugin.dataFolder, "config.yml").readText().contains("auto-login: true"))
    }
}
