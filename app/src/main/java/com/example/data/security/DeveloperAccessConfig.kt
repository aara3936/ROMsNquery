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
 * - Zero plain-text PINs, static hashes, or biometric/screen-lock bypasses exist in this app.
 * - Developer Mode requires a build-time provisioned salted PBKDF2-HMAC-SHA256 hash
 *   ([BuildConfig.NEXTOS_DEV_CODE_HASH], injected from GitHub Actions secret `NEXTOS_DEV_CODE_HASH`).
 *   Unprovisioned builds keep Developer Mode strictly locked (no first-time TOFU setup).
 * - Owner Recovery is strictly non-biometric and verifies against the build-provisioned
 *   [BuildConfig.NEXTOS_DEV_RECOVERY_HASH] (or [BuildConfig.NEXTOS_DEV_CODE_HASH] when no separate recovery hash is set).
 * - Brute-force protection enforces constant-time verification and a lockout cooldown after
 *   [MAX_FAILED_ATTEMPTS].
 */
object DeveloperAccessConfig {

  private const val PBKDF2_PREFIX = "pbkdf2_sha256"
  private const val PBKDF2_MIN_ITERATIONS = 100_000
  private const val PBKDF2_MAX_ITERATIONS = 1_000_000
  private const val PBKDF2_ITERATIONS = 120_000
  private const val PBKDF2_KEY_BITS = 256
  private val hexRegex = Regex("^[0-9a-f]+$")
  private val hex64Regex = Regex("^[0-9a-f]{64}$")

  val BUILD_DEFAULT_DEV_CODE_HASH: String
    get() =
      BuildConfig.NEXTOS_DEV_CODE_HASH.trim().takeIf { isValidStoredHash(it) } ?: ""

  val BUILD_DEV_CODE_HASH_STATE: String
    get() =
      when {
        hasBuildDefaultPin() -> "PROVISIONED"
        BuildConfig.NEXTOS_DEV_CODE_HASH_STATE == "INVALID_FORMAT" -> "INVALID_FORMAT"
        else -> "MISSING"
      }

  val BUILD_OWNER_RECOVERY_HASH: String
    get() =
      BuildConfig.NEXTOS_DEV_RECOVERY_HASH.trim().takeIf { isValidStoredHash(it) } ?: ""

  fun hasBuildDefaultPin(): Boolean = BUILD_DEFAULT_DEV_CODE_HASH.isNotEmpty()

  fun hasDedicatedRecoverySecret(): Boolean = BUILD_OWNER_RECOVERY_HASH.isNotEmpty()

  fun effectiveOwnerRecoveryHash(): String =
    when {
      !hasBuildDefaultPin() -> ""
      BUILD_OWNER_RECOVERY_HASH.isNotEmpty() -> BUILD_OWNER_RECOVERY_HASH
      else -> BUILD_DEFAULT_DEV_CODE_HASH
    }

  /** Auto-lock inactivity timeout presets in minutes (0 disables auto-lock). */
  val AUTO_LOCK_TIMEOUT_OPTIONS_MINUTES: List<Int> = listOf(5, 15, 30, 0)

  const val DEFAULT_AUTO_LOCK_MINUTES: Int = 15

  const val MAX_FAILED_ATTEMPTS: Int = 5
  const val LOCKOUT_DURATION_MILLIS: Long = 30_000L
  const val MIN_CUSTOM_PIN_LENGTH: Int = 6

  fun isValidStoredHash(storedHash: String?): Boolean {
    val clean = storedHash?.trim().orEmpty()
    if (clean.isEmpty()) return false
    val parts = clean.split('$')
    if (parts.size != 4 || parts[0] != PBKDF2_PREFIX) return false
    val iters = parts[1].toIntOrNull() ?: return false
    val saltHex = parts[2].lowercase(Locale.US)
    val digestHex = parts[3].lowercase(Locale.US)
    return iters in PBKDF2_MIN_ITERATIONS..PBKDF2_MAX_ITERATIONS &&
      saltHex.length in 16..128 &&
      saltHex.length % 2 == 0 &&
      hexRegex.matches(saltHex) &&
      hex64Regex.matches(digestHex)
  }

  fun hashPasscodePbkdf2(
    rawInput: String,
    saltHex: String? = null,
    iterations: Int = PBKDF2_ITERATIONS,
  ): String {
    val safeIterations = iterations.coerceIn(PBKDF2_MIN_ITERATIONS, PBKDF2_MAX_ITERATIONS)
    val cleanSalt =
      saltHex?.trim()?.lowercase(Locale.US)?.takeIf {
        it.length in 16..128 && it.length % 2 == 0 && hexRegex.matches(it)
      } ?: ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(Locale.US, it) }

    val saltBytes = cleanSalt.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    val spec = PBEKeySpec(rawInput.toCharArray(), saltBytes, safeIterations, PBKDF2_KEY_BITS)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val derived =
      try {
        factory.generateSecret(spec).encoded
      } finally {
        spec.clearPassword()
      }
    val digestHex = derived.joinToString("") { "%02x".format(Locale.US, it) }
    return "$PBKDF2_PREFIX$$safeIterations$$cleanSalt$$digestHex"
  }

  fun verifyAccessCode(
    candidateCode: String,
    expectedHash: String = BUILD_DEFAULT_DEV_CODE_HASH,
  ): Boolean {
    val cleanCandidate = candidateCode.trim()
    val cleanExpected = expectedHash.trim()
    if (cleanCandidate.isEmpty() || !isValidStoredHash(cleanExpected)) return false

    val parts = cleanExpected.split('$')
    val iterations = parts[1].toInt()
    val saltHex = parts[2].lowercase(Locale.US)
    val expectedDigestHex = parts[3].lowercase(Locale.US)
    val computed = hashPasscodePbkdf2(cleanCandidate, saltHex, iterations)
    val computedDigestHex = computed.substringAfterLast('$')
    return MessageDigest.isEqual(
      computedDigestHex.toByteArray(StandardCharsets.US_ASCII),
      expectedDigestHex.toByteArray(StandardCharsets.US_ASCII),
    )
  }

  fun formatTimeoutLabel(minutes: Int): String =
    if (minutes <= 0) "Off" else "$minutes min"
}
