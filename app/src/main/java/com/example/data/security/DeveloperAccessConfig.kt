package com.example.data.security

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale

/**
 * Developer Portal access security configuration.
 *
 * SECURITY NOTES:
 * - Plain-text developer access codes are NEVER stored, logged, or displayed anywhere in the app.
 * - Verification uses constant-time SHA-256 digest comparison against a custom rotated hash
 *   (stored encrypted via Android Keystore) or [DEFAULT_DEV_CODE_HASH].
 * - Brute-force protection enforces a temporary lockout cooldown after [MAX_FAILED_ATTEMPTS].
 */
object DeveloperAccessConfig {

  /**
   * Default SHA-256 hash (hex lowercase) for the initial Developer Portal access code.
   * Change this constant or rotate inside Setup & Connection prior to shipping.
   * Initial build-time hash corresponds to default starter code "246810".
   */
  const val DEFAULT_DEV_CODE_HASH: String =
    "7c2523c985881fb2c2b4cfbe917eb12c4c4b61e898ad4e7160cfca487ca3c4f3"

  /** Auto-lock inactivity timeout presets in minutes (0 disables auto-lock). */
  val AUTO_LOCK_TIMEOUT_OPTIONS_MINUTES: List<Int> = listOf(5, 15, 30, 0)

  const val DEFAULT_AUTO_LOCK_MINUTES: Int = 15

  const val MAX_FAILED_ATTEMPTS: Int = 5
  const val LOCKOUT_DURATION_MILLIS: Long = 30_000L
  const val MIN_PIN_LENGTH: Int = 4

  fun sha256Hex(rawInput: String): String {
    val bytes = rawInput.toByteArray(StandardCharsets.UTF_8)
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString(separator = "") { "%02x".format(Locale.US, it) }
  }

  fun verifyAccessCode(
    candidateCode: String,
    expectedHash: String = DEFAULT_DEV_CODE_HASH,
  ): Boolean {
    val cleanCandidate = candidateCode.trim()
    val cleanExpected = expectedHash.trim().lowercase(Locale.US)
    if (cleanCandidate.isEmpty() || cleanExpected.length != 64) return false
    val candidateBytes = sha256Hex(cleanCandidate).toByteArray(StandardCharsets.US_ASCII)
    val expectedBytes = cleanExpected.toByteArray(StandardCharsets.US_ASCII)
    return MessageDigest.isEqual(candidateBytes, expectedBytes)
  }

  fun formatTimeoutLabel(minutes: Int): String =
    if (minutes <= 0) "Off" else "$minutes min"
}
