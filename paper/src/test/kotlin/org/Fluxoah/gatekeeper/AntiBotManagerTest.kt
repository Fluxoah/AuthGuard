package org.Fluxoah.gatekeeper

import be.seeseemelk.mockbukkit.MockBukkit
import be.seeseemelk.mockbukkit.ServerMock
import org.Fluxoah.gatekeeper.auth.AntiBotManager
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class AntiBotManagerTest {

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
    fun perIpWindowRejectsExcessAttempts() {
        plugin.configManager.get().set("bot-protection.min-interval-millis", 0)
        plugin.configManager.get().set("bot-protection.max-connections-global", 1000)
        plugin.configManager.get().set("bot-protection.max-connections-per-ip", 3)

        val manager = AntiBotManager(plugin.configManager)
        assertTrue(manager.check("one", "198.51.100.1").allowed)
        assertTrue(manager.check("two", "198.51.100.1").allowed)
        assertTrue(manager.check("three", "198.51.100.1").allowed)
        val denied = manager.check("four", "198.51.100.1")
        assertFalse(denied.allowed)
        assertTrue("ip" == denied.reason)
    }

    @Test
    fun globalWindowRejectsExcessAttempts() {
        plugin.configManager.get().set("bot-protection.min-interval-millis", 0)
        plugin.configManager.get().set("bot-protection.max-connections-global", 2)
        plugin.configManager.get().set("bot-protection.max-connections-per-ip", 1000)
        plugin.configManager.get().set("bot-protection.attack-lockout-seconds", 0)

        val manager = AntiBotManager(plugin.configManager)
        assertTrue(manager.check("one", "198.51.100.2").allowed)
        assertTrue(manager.check("two", "198.51.100.3").allowed)
        val denied = manager.check("three", "198.51.100.4")
        assertFalse(denied.allowed)
        assertTrue("global" == denied.reason)
    }

    @Test
    fun perIpDenialDoesNotConsumeGlobalBudget() {
        plugin.configManager.get().set("bot-protection.min-interval-millis", 0)
        plugin.configManager.get().set("bot-protection.max-connections-global", 3)
        plugin.configManager.get().set("bot-protection.max-connections-per-ip", 1)
        plugin.configManager.get().set("bot-protection.attack-lockout-seconds", 0)

        val manager = AntiBotManager(plugin.configManager)
        assertTrue(manager.check("one", "198.51.100.10").allowed)
        assertFalse(manager.check("two", "198.51.100.10").allowed)
        assertTrue(manager.check("three", "198.51.100.11").allowed)
        assertTrue(manager.check("four", "198.51.100.12").allowed)
        assertFalse(manager.check("five", "198.51.100.13").allowed)
    }

    @Test
    fun whitelistSkipsChecks() {
        plugin.configManager.get().set("bot-protection.max-connections-per-ip", 1)
        plugin.configManager.get().set("bot-protection.min-interval-millis", 60000)
        plugin.configManager.get().set("bot-protection.max-connections-global", 1)
        plugin.configManager.get().set("bot-protection.whitelist", listOf("TrustedBot"))

        val manager = AntiBotManager(plugin.configManager)
        assertTrue(manager.check("TrustedBot", "198.51.100.5").allowed)
        assertTrue(manager.check("trustedbot", "198.51.100.5").allowed)
    }
}
