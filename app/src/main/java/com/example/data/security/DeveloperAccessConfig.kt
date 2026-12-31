package com.example.data.security

import com.example.BuildConfig
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Developer Portal access security configuration.
 *
 * SECURITY NOTES:
 * - Zero plain-text PINs or static PIN hashes are embedded in public source code.
 * - Optional build-time default hash comes strictly from private build secrets (`BuildConfig.DEV_ACCESS_HASH`),
 *   remaining empty in open/public builds unless configured privately by the maintainer.
 * - Custom rotated PINs use salted PBKDF2-HMAC-SHA256 digests encrypted via Android Keystore.
 * - Brute-force protection enforces a lockout cooldown after [MAX_FAILED_ATTEMPTS].
 */
object DeveloperAccessConfig {

  private const val PBKDF2_PREFIX = "pbkdf2_sha256"
  private const val PBKDF2_ITERATIONS = 120_000
  private const val PBKDF2_KEY_BITS = 256
  private val hex64Regex = Regex("^[0-9a-f]{64}$")

  val BUILD_DEFAULT_DEV_CODE_HASH: String
    get() =
      BuildConfig.DEV_ACCESS_HASH.trim().takeIf { isValidStoredHash(it) } ?: ""

  fun hasBuildDefaultPin(): Boolean = BUILD_DEFAULT_DEV_CODE_HASH.isNotEmpty()

  /** Auto-lock inactivity timeout presets in minutes (0 disables auto-lock). */
  val AUTO_LOCK_TIMEOUT_OPTIONS_MINUTES: List<Int> = listOf(5, 15, 30, 0)

  const val DEFAULT_AUTO_LOCK_MINUTES: Int = 15

  const val MAX_FAILED_ATTEMPTS: Int = 5
  const val LOCKOUT_DURATION_MILLIS: Long = 30_000L
  const val MIN_PIN_LENGTH: Int = 4
  const val MIN_CUSTOM_PIN_LENGTH: Int = 6

  fun isValidStoredHash(storedHash: String?): Boolean {
    val clean = storedHash?.trim().orEmpty()
    if (clean.isEmpty()) return false
    if (hex64Regex.matches(clean.lowercase(Locale.US))) return true
    val parts = clean.split('$')
    if (parts.size != 4 || parts[0] != PBKDF2_PREFIX) return false
    val iters = parts[1].toIntOrNull() ?: return false
    return iters in 10_000..1_000_000 &&
      parts[2].length in 16..128 &&
      parts[3].length == 64 &&
      parts[2].all { it in '0'..'9' || it in 'a'..'f' } &&
      parts[3].all { it in '0'..'9' || it in 'a'..'f' }
  }

  fun sha256Hex(rawInput: String): String {
    val bytes = rawInput.toByteArray(StandardCharsets.UTF_8)
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString(separator = "") { "%02x".format(Locale.US, it) }
  }

  fun hashPasscodePbkdf2(
    rawInput: String,
    saltHex: String? = null,
    iterations: Int = PBKDF2_ITERATIONS,
  ): String {
    val cleanSalt =
      saltHex?.trim()?.lowercase(Locale.US)?.takeIf {
        it.length >= 16 && it.length % 2 == 0 && it.all { c -> c in '0'..'9' || c in 'a'..'f' }
      } ?: ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(Locale.US, it) }

    val saltBytes = cleanSalt.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    val spec = PBEKeySpec(rawInput.toCharArray(), saltBytes, iterations, PBKDF2_KEY_BITS)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val derived =
      try {
        factory.generateSecret(spec).encoded
      } finally {
        spec.clearPassword()
      }
    val digestHex = derived.joinToString("") { "%02x".format(Locale.US, it) }
    return "$PBKDF2_PREFIX$$iterations$$cleanSalt$$digestHex"
  }

  fun verifyAccessCode(
    candidateCode: String,
    expectedHash: String = BUILD_DEFAULT_DEV_CODE_HASH,
  ): Boolean {
    val cleanCandidate = candidateCode.trim()
    val cleanExpected = expectedHash.trim()
    if (cleanCandidate.isEmpty() || cleanExpected.isEmpty()) return false

    if (cleanExpected.startsWith("$PBKDF2_PREFIX$")) {
      val parts = cleanExpected.split('$')
      if (parts.size != 4) return false
      val iterations = parts[1].toIntOrNull()?.takeIf { it in 10_000..1_000_000 } ?: return false
      val saltHex = parts[2].lowercase(Locale.US)
      val expectedDigestHex = parts[3].lowercase(Locale.US)
      if (!hex64Regex.matches(expectedDigestHex)) return false
      val computed = hashPasscodePbkdf2(cleanCandidate, saltHex, iterations)
      val computedDigestHex = computed.substringAfterLast('$')
      return MessageDigest.isEqual(
        computedDigestHex.toByteArray(StandardCharsets.US_ASCII),
        expectedDigestHex.toByteArray(StandardCharsets.US_ASCII),
      )
    }

    val expectedLower = cleanExpected.lowercase(Locale.US)
    if (!hex64Regex.matches(expectedLower)) return false
    val candidateBytes = sha256Hex(cleanCandidate).toByteArray(StandardCharsets.US_ASCII)
    val expectedBytes = expectedLower.toByteArray(StandardCharsets.US_ASCII)
    return MessageDigest.isEqual(candidateBytes, expectedBytes)
  }

  fun formatTimeoutLabel(minutes: Int): String =
    if (minutes <= 0) "Off" else "$minutes min"
}
