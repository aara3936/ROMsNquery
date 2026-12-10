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

  fun isValidHttpUrl(url: String): Boolean {
    val trimmed = url.trim().lowercase(Locale.US)
    return trimmed.startsWith("https://") || trimmed.startsWith("http://")
  }

  fun isValidSha256(sha: String): Boolean {
    val clean = sha.trim()
    return clean.length == 64 && clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
  }
}
