package org.Fluxoah.gatekeeper

import be.seeseemelk.mockbukkit.MockBukkit
import be.seeseemelk.mockbukkit.ServerMock
import org.Fluxoah.gatekeeper.api.event.AuthGuardAccountDeleteEvent
import org.Fluxoah.gatekeeper.api.event.AuthGuardAuthenticatedEvent
import org.Fluxoah.gatekeeper.api.event.AuthGuardLogoutEvent
import org.Fluxoah.gatekeeper.api.event.AuthGuardPreRegisterEvent
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.UUID

/** Covers the public event contract without starting a full login. */
class ApiEventTest {

    private lateinit var server: ServerMock

    @BeforeEach
    fun setUp() {
        server = MockBukkit.mock()
    }

    @AfterEach
    fun tearDown() {
        MockBukkit.unmock()
    }

    @Test
    fun preRegisterEventIsCancellable() {
        val player = server.addPlayer()
        val event = AuthGuardPreRegisterEvent(player, "Tester")

        assertFalse(event.isCancelled)
        event.isCancelled = true
        assertTrue(event.isCancelled)
        assertEquals("Tester", event.username)
    }

    @Test
    fun eventsExposeTheirFieldsAndHandlerLists() {
        val id = UUID.randomUUID()

        val authenticated = AuthGuardAuthenticatedEvent(id, "Tester", true)
        assertEquals(id, authenticated.playerId)
        assertTrue(authenticated.newAccount)
        assertNotNull(AuthGuardAuthenticatedEvent.getHandlerList())

        val logout = AuthGuardLogoutEvent(id, "Tester")
        assertEquals("Tester", logout.username)
        assertNotNull(AuthGuardLogoutEvent.getHandlerList())

        val deleted = AuthGuardAccountDeleteEvent(null, "Tester")
        assertEquals("Tester", deleted.username)
        assertNotNull(AuthGuardAccountDeleteEvent.getHandlerList())
    }
}
