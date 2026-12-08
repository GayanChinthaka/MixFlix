package com.pokerlanka.mixflix.core.account

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class SecretHasherTest {

    /** The JDK's own PBKDF2-HMAC-SHA256, which Android has only from version 8. */
    private fun jdkPbkdf2(password: String, salt: ByteArray, iterations: Int, keyLength: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(password.toCharArray(), salt, iterations, keyLength * 8))
            .encoded

    @Test
    fun `matches the JDK implementation`() {
        val salt = "NaCl-salt-value!".toByteArray()
        for ((password, iterations, length) in listOf(Triple("1234", 1, 32), Triple("passwd", 2, 64), Triple("correct horse", 1000, 40))) {
            assertArrayEquals(
                "password=$password iterations=$iterations",
                jdkPbkdf2(password, salt, iterations, length),
                SecretHasher.pbkdf2Sha256(password.toByteArray(), salt, iterations, length)
            )
        }
    }

    @Test
    fun `verifies the right secret and refuses others`() {
        val hash = SecretHasher.hash("4821", SecretHasher.PIN_ITERATIONS)
        assertTrue(SecretHasher.verify("4821", hash))
        assertFalse(SecretHasher.verify("4822", hash))
        assertFalse(SecretHasher.verify("", hash))
    }

    @Test
    fun `the same secret hashes differently each time`() {
        val first = SecretHasher.hash("family-pass", 10)
        val second = SecretHasher.hash("family-pass", 10)
        assertNotEquals(first, second)
        assertTrue(SecretHasher.verify("family-pass", first))
        assertTrue(SecretHasher.verify("family-pass", second))
    }

    @Test
    fun `refuses missing or damaged hashes`() {
        assertFalse(SecretHasher.verify("1234", null))
        assertFalse(SecretHasher.verify("1234", ""))
        assertFalse(SecretHasher.verify("1234", "plain-text"))
        assertFalse(SecretHasher.verify("1234", "md5$1000$00ff$00ff"))
        assertFalse(SecretHasher.verify("1234", "pbkdf2_sha256\$abc$00ff$00ff"))
        assertFalse(SecretHasher.verify("1234", "pbkdf2_sha256$10\$zz$00ff"))
    }

    @Test
    fun `stores the iterations, so old hashes still check after the count changes`() {
        val hash = SecretHasher.hash("1234", 7)
        assertTrue(hash.startsWith("pbkdf2_sha256$7$"))
        assertTrue(SecretHasher.verify("1234", hash))
    }

    @Test
    fun `pin rules`() {
        assertTrue(isValidPin("0007"))
        assertFalse(isValidPin("123"))
        assertFalse(isValidPin("12345"))
        assertFalse(isValidPin("12a4"))
    }

    @Test
    fun `names are trimmed and cut`() {
        assertTrue(cleanName("  Amma   Thaththa ") == "Amma Thaththa")
        assertTrue(cleanName("x".repeat(40)).length == MAX_NAME_LENGTH)
    }
}
