package org.Fluxoah.gatekeeper

import org.Fluxoah.gatekeeper.protocol.AuthGuardProtocol
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.UUID

class AuthGuardProtocolTest {

    @Test
    fun authStateRoundTrips() {
        val message = AuthGuardProtocol.Message(
                type = AuthGuardProtocol.Type.AUTH_STATE,
                playerId = UUID.randomUUID(),
                username = "Fluxoah",
                authenticated = true,
                server = "survival",
                onlineMode = true,
                sessionsEnabled = true
        )

        val decoded = AuthGuardProtocol.decode(AuthGuardProtocol.encode(message))

        assertNotNull(decoded)
        assertEquals(message, decoded)
    }

    @Test
    fun quitRoundTrips() {
        val message = AuthGuardProtocol.Message(
                type = AuthGuardProtocol.Type.PLAYER_QUIT,
                playerId = UUID.randomUUID(),
                username = "player",
                authenticated = false
        )
        assertEquals(message, AuthGuardProtocol.decode(AuthGuardProtocol.encode(message)))
    }

    @Test
    fun rejectsEmptyGarbageAndTruncatedPayloads() {
        assertNull(AuthGuardProtocol.decode(ByteArray(0)))
        assertNull(AuthGuardProtocol.decode("not-a-plugin-message".toByteArray()))
        val valid = AuthGuardProtocol.encode(
                AuthGuardProtocol.Message(
                        AuthGuardProtocol.Type.AUTH_STATE,
                        UUID.randomUUID(),
                        "name",
                        false
                )
        )
        assertNull(AuthGuardProtocol.decode(valid.copyOf(valid.size - 3)))
        assertNull(AuthGuardProtocol.decode(valid + byteArrayOf(0, 1, 2)))
    }

    @Test
    fun rejectsOversizedStringLength() {
        val payload = ByteArray(8 + 4 + 4)
        // magic "AGUD", version 1, then a huge string length
        payload[0] = 0x41
        payload[1] = 0x47
        payload[2] = 0x55
        payload[3] = 0x44
        payload[7] = 1
        payload[8] = 0x7F
        payload[9] = 0xFF.toByte()
        payload[10] = 0xFF.toByte()
        payload[11] = 0xFF.toByte()
        assertNull(AuthGuardProtocol.decode(payload))
    }
}
