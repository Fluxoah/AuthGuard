package org.Fluxoah.gatekeeper

import be.seeseemelk.mockbukkit.MockBukkit
import be.seeseemelk.mockbukkit.ServerMock
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class GatekeeperLifecycleTest {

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
    fun pluginLoads() {
        assertNotNull(plugin)
        assertTrue(plugin.isEnabled)
    }
}
