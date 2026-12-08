package com.pokerlanka.mixflix.core.account

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Hashes the account PIN and profile PINs, so none is kept as typed, on the device
 * or in the synced copy. PBKDF2 with HMAC-SHA256, written out here because Android has the
 * built-in SHA-256 version only from Android 8, and the hash must check on every device.
 *
 * Stored form: `pbkdf2_sha256$<iterations>$<salt hex>$<hash hex>`.
 */
object SecretHasher {
    private const val SCHEME = "pbkdf2_sha256"
    private const val SALT_BYTES = 16
    private const val KEY_BYTES = 32

    /** A 4-digit PIN has only 10,000 values, so more rounds would only slow down the TV. */
    const val PIN_ITERATIONS = 5_000

    private val random = SecureRandom()

    fun hash(secret: String, iterations: Int, salt: ByteArray = randomSalt()): String {
        val key = pbkdf2Sha256(secret.toByteArray(Charsets.UTF_8), salt, iterations, KEY_BYTES)
        return "$SCHEME$$iterations$${salt.toHex()}$${key.toHex()}"
    }

    /** True when [secret] matches [encoded]. False for a missing or damaged hash. */
    fun verify(secret: String, encoded: String?): Boolean {
        if (secret.isEmpty()) return false
        val parts = encoded?.split('$') ?: return false
        if (parts.size != 4 || parts[0] != SCHEME) return false
        val iterations = parts[1].toIntOrNull()?.takeIf { it in 1..10_000_000 } ?: return false
        val salt = parts[2].hexToBytes() ?: return false
        val expected = parts[3].hexToBytes() ?: return false
        val actual = pbkdf2Sha256(secret.toByteArray(Charsets.UTF_8), salt, iterations, expected.size)
        return MessageDigest.isEqual(actual, expected)
    }

    /** PBKDF2 (RFC 8018) with HMAC-SHA256. */
    internal fun pbkdf2Sha256(password: ByteArray, salt: ByteArray, iterations: Int, keyLength: Int): ByteArray {
        // PINs and passwords are never empty; SecretKeySpec refuses an empty key anyway.
        require(password.isNotEmpty() && iterations > 0 && keyLength > 0)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password, "HmacSHA256"))
        val hLen = mac.macLength
        val blocks = (keyLength + hLen - 1) / hLen
        val out = ByteArray(keyLength)
        for (block in 1..blocks) {
            mac.update(salt)
            mac.update(byteArrayOf((block ushr 24).toByte(), (block ushr 16).toByte(), (block ushr 8).toByte(), block.toByte()))
            var u = mac.doFinal()
            val t = u.copyOf()
            repeat(iterations - 1) {
                u = mac.doFinal(u)
                for (i in t.indices) t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
            }
            val offset = (block - 1) * hLen
            System.arraycopy(t, 0, out, offset, minOf(hLen, keyLength - offset))
        }
        return out
    }

    private fun randomSalt() = ByteArray(SALT_BYTES).also { random.nextBytes(it) }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun String.hexToBytes(): ByteArray? {
        if (length % 2 != 0 || isEmpty()) return null
        return ByteArray(length / 2) { i ->
            val hi = Character.digit(this[i * 2], 16)
            val lo = Character.digit(this[i * 2 + 1], 16)
            if (hi < 0 || lo < 0) return null
            ((hi shl 4) or lo).toByte()
        }
    }
}
