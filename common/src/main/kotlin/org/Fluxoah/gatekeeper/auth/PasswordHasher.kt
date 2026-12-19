package org.Fluxoah.gatekeeper.auth

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

class PasswordHasher @JvmOverloads constructor(
        private val memoryKb: Int = 16384,
        private val iterations: Int = 2,
        private val parallelism: Int = 1,
        private val saltLength: Int = 16,
        private val hashLength: Int = 32
) {

    private val random = SecureRandom()

    fun hash(password: String): String {
        val salt = ByteArray(saltLength)
        random.nextBytes(salt)
        val hash = compute(password, salt)
        val saltB64 = Base64.getEncoder().withoutPadding().encodeToString(salt)
        val hashB64 = Base64.getEncoder().withoutPadding().encodeToString(hash)
        return "\$argon2id\$v=19\$m=$memoryKb,t=$iterations,p=$parallelism\$$saltB64\$$hashB64"
    }

    fun verify(password: String, encoded: String): Boolean {
        try {
            val parts = encoded.split('$')
            // parts[0] empty, parts[1]=argon2id, parts[2]=v=19, parts[3]=params, parts[4]=salt, parts[5]=hash
            if (parts.size != 6 || parts[1] != "argon2id") return false
            val params = parts[3].split(',')
            var m = 0
            var t = 0
            var p = 0
            for (kv in params) {
                val kv2 = kv.split('=')
                if (kv2.size != 2) continue
                when (kv2[0]) {
                    "m" -> m = kv2[1].toInt()
                    "t" -> t = kv2[1].toInt()
                    "p" -> p = kv2[1].toInt()
                }
            }
            if (m <= 0 || t <= 0 || p <= 0) return false
            val salt = Base64.getDecoder().decode(parts[4])
            val expected = Base64.getDecoder().decode(parts[5])
            // recompute with parsed params
            val ap = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                    .withSalt(salt)
                    .withMemoryAsKB(m)
                    .withIterations(t)
                    .withParallelism(p)
                    .build()
            val gen = Argon2BytesGenerator()
            gen.init(ap)
            val actual = ByteArray(expected.size)
            gen.generateBytes(password.toByteArray(StandardCharsets.UTF_8), actual, 0, actual.size)
            return MessageDigest.isEqual(expected, actual)
        } catch (_: Exception) {
            return false
        }
    }

    private fun compute(password: String, salt: ByteArray): ByteArray {
        val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withSalt(salt)
                .withMemoryAsKB(memoryKb)
                .withIterations(iterations)
                .withParallelism(parallelism)
                .build()
        val gen = Argon2BytesGenerator()
        gen.init(params)
        val hash = ByteArray(hashLength)
        gen.generateBytes(password.toByteArray(StandardCharsets.UTF_8), hash, 0, hash.size)
        return hash
    }

    fun needsRehash(encoded: String): Boolean =
            !encoded.contains("m=$memoryKb") ||
                    !encoded.contains("t=$iterations") ||
                    !encoded.contains("p=$parallelism")
}
