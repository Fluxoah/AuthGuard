package org.Fluxoah.gatekeeper.protocol

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Plugin-message protocol shared by the Paper server and the Velocity proxy.
 *
 * <p>The payload is intentionally tiny and dependency-free: a magic number, a
 * protocol version and a length-prefixed UTF string per field. Paper sends state
 * updates to Velocity; Velocity never needs to send anything back.</p>
 */
object AuthGuardProtocol {

    /** Bump when the payload layout changes in an incompatible way. */
    const val VERSION = 1

    /** Namespaced channel used by both sides. */
    const val CHANNEL = "authguard:main"

    private const val MAGIC = 0x41475544 // "AGUD"

    /** Hard limits so a malformed payload can never allocate unbounded memory. */
    private const val MAX_STRING = 4096

    enum class Type {
        /** A player's authentication state changed. */
        AUTH_STATE,

        /** A player disconnected; drop all proxy-side state. */
        PLAYER_QUIT
    }

    data class Message(
            val type: Type,
            val playerId: UUID,
            val username: String,
            val authenticated: Boolean,
            val server: String = "",
            val onlineMode: Boolean = false,
            val sessionsEnabled: Boolean = false
    )

    fun encode(message: Message): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(MAGIC)
            out.writeInt(VERSION)
            writeString(out, message.type.name)
            out.writeLong(message.playerId.mostSignificantBits)
            out.writeLong(message.playerId.leastSignificantBits)
            writeString(out, message.username)
            out.writeBoolean(message.authenticated)
            writeString(out, message.server)
            out.writeBoolean(message.onlineMode)
            out.writeBoolean(message.sessionsEnabled)
        }
        return bytes.toByteArray()
    }

    fun decode(payload: ByteArray): Message? {
        if (payload.isEmpty()) return null
        return try {
            DataInputStream(ByteArrayInputStream(payload)).use { input ->
                if (input.readInt() != MAGIC) return null
                if (input.readInt() != VERSION) return null
                val type = Type.valueOf(readString(input))
                val id = UUID(input.readLong(), input.readLong())
                val username = readString(input)
                val authenticated = input.readBoolean()
                val server = readString(input)
                val onlineMode = input.readBoolean()
                val sessionsEnabled = input.readBoolean()
                if (input.available() != 0) return null
                Message(type, id, username, authenticated, server, onlineMode, sessionsEnabled)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun writeString(out: DataOutputStream, value: String) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        out.writeInt(bytes.size)
        out.write(bytes)
    }

    private fun readString(input: DataInputStream): String {
        val length = input.readInt()
        if (length < 0 || length > MAX_STRING) throw IllegalArgumentException("bad string length")
        val bytes = ByteArray(length)
        input.readFully(bytes)
        return String(bytes, StandardCharsets.UTF_8)
    }
}
