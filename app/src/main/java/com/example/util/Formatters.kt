package com.example.util

import java.util.Locale

object Formatters {
  fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var index = 0
    while (value >= 1024.0 && index < units.lastIndex) {
      value /= 1024.0
      index++
    }
    return if (index == 0) {
      "${bytes} B"
    } else {
      String.format(Locale.US, "%.2f %s", value, units[index])
    }
  }

  fun formatSpeed(bytesPerSecond: Long): String {
    if (bytesPerSecond <= 0L) return "0 B/s"
    return "${formatBytes(bytesPerSecond)}/s"
  }

  const val EMPTY_FILE_SHA256 =
    "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"

  fun isValidHttpUrl(url: String): Boolean {
    val trimmed = url.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return false
    return try {
      val uri = java.net.URI(trimmed)
      val scheme = uri.scheme?.lowercase(Locale.US)
      val host = uri.host?.trim().orEmpty()
      (scheme == "https" || scheme == "http") &&
        host.isNotEmpty() &&
        (host.equals("localhost", ignoreCase = true) || host.contains('.'))
    } catch (_: Exception) {
      false
    }
  }

  fun isValidHttpsUrl(url: String): Boolean {
    val trimmed = url.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it.code < 0x20 }) return false
    return try {
      val uri = java.net.URI(trimmed)
      val scheme = uri.scheme?.lowercase(Locale.US)
      val host = uri.host?.trim().orEmpty()
      scheme == "https" &&
        uri.userInfo.isNullOrEmpty() &&
        host.isNotEmpty() &&
        !host.startsWith('.') &&
        !host.endsWith('.') &&
        (host.equals("localhost", ignoreCase = true) || host.contains('.'))
    } catch (_: Exception) {
      false
    }
  }

  /**
   * Returns a safe, trimmed HTTPS URL for external browser opening or null if invalid/insecure.
   */
  fun sanitizeExternalHttpsUrl(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return null
    return trimmed.takeIf { isValidHttpsUrl(it) }
  }

  fun isValidSha256(sha: String): Boolean {
    val clean = sha.trim()
    return clean.length == 64 && clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
  }

  fun isEmptyFileSha256(sha: String): Boolean =
    sha.trim().equals(EMPTY_FILE_SHA256, ignoreCase = true)
}
