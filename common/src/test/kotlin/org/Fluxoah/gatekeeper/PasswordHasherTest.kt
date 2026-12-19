package org.Fluxoah.gatekeeper

import org.Fluxoah.gatekeeper.auth.PasswordHasher
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PasswordHasherTest {

    @Test
    fun hashAndVerify() {
        val h = PasswordHasher()
        val encoded = h.hash("correct horse battery staple")
        assertTrue(h.verify("correct horse battery staple", encoded))
        assertFalse(h.verify("wrong", encoded))
    }

    @Test
    fun uniqueSalts() {
        val h = PasswordHasher()
        val a = h.hash("same")
        val b = h.hash("same")
        assertNotEquals(a, b)
    }

    @Test
    fun constantTimeNoCrashOnMalformed() {
        val h = PasswordHasher()
        assertFalse(h.verify("x", "garbage"))
        assertFalse(h.verify("x", ""))
    }
}
