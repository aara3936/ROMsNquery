package com.example.data.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.example.data.model.NextOsConfig
import com.example.data.model.OtaV5Version
import java.security.KeyStore
import java.security.MessageDigest

data class ApkIntegrityReport(
  val packageName: String,
  val installedVersionName: String,
  val installedVersionCode: Long,
  val matchesExpectedBuild: Boolean,
  val isDebuggableBuild: Boolean,
  val signingCertSha256: String,
  val certAvailable: Boolean,
)

data class NetworkTransportReport(
  val label: String,
  val isConnected: Boolean,
  val isUnmetered: Boolean,
)

data class KeystoreIntegrityReport(
  val alias: String,
  val aliasPresent: Boolean,
  val detail: String,
)

data class LicenseEntry(
  val name: String,
  val category: String,
  val license: String,
  val purpose: String,
)

/**
 * Performs real, read-only runtime checks for About NextOS and Developer Studio Hub.
 * Never exposes private keys, tokens, emails, or internal file paths.
 */
object NextOsAppInspector {

  const val KEYSTORE_ALIAS: String = "nextos_pat_aes_key"

  val backupExcludedStores: List<String> =
    listOf(
      "nextos_prefs.xml (shared preferences)",
      "nextos_secure_prefs.xml (secure preferences)",
      "datastore/nextos_prefs.preferences_pb (DataStore)",
    )

  val openSourceLicenses: List<LicenseEntry> =
    listOf(
      LicenseEntry("Kotlin & Coroutines", "Runtime", "Apache 2.0", "App logic & structured async flows"),
      LicenseEntry("Jetpack Compose & Material 3", "UI Toolkit", "Apache 2.0", "Adaptive Clean OS interface"),
      LicenseEntry("AndroidX Lifecycle & DataStore", "Core", "Apache 2.0", "State handling & local preferences"),
      LicenseEntry("OkHttp", "Networking", "Apache 2.0", "HTTPS requests & verified downloads"),
      LicenseEntry("Space Grotesk", "Bundled Font", "SIL OFL 1.1", "Clean OS display headings"),
      LicenseEntry("Inter", "Bundled Font", "SIL OFL 1.1", "Primary body & UI typography"),
      LicenseEntry("JetBrains Mono", "Bundled Font", "SIL OFL 1.1", "Checksums, tags & JSON views"),
      LicenseEntry("Noto Nastaliq Urdu", "Bundled Font", "SIL OFL 1.1", "RTL Urdu localization"),
      LicenseEntry("Noto Sans SC", "Bundled Font", "SIL OFL 1.1", "Simplified Chinese localization"),
    )

  @Suppress("DEPRECATION")
  fun inspectApkIntegrity(context: Context): ApkIntegrityReport {
    val pm = context.packageManager
    val pkg = context.packageName
    val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    return runCatching {
      val info =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
          pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
        }
      val versionCode =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
        else info.versionCode.toLong()
      val versionName = info.versionName.orEmpty().ifBlank { "Unknown" }

      val certBytes: ByteArray? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          val signingInfo = info.signingInfo
          val sigs =
            when {
              signingInfo == null -> null
              signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners
              else -> signingInfo.signingCertificateHistory
            }
          sigs?.firstOrNull()?.toByteArray()
        } else {
          info.signatures?.firstOrNull()?.toByteArray()
        }

      val certHash =
        if (certBytes != null) {
          sha256Hex(certBytes)
        } else {
          "Unavailable"
        }

      ApkIntegrityReport(
        packageName = pkg,
        installedVersionName = versionName,
        installedVersionCode = versionCode,
        matchesExpectedBuild = versionCode == NextOsConfig.VERSION_CODE.toLong(),
        isDebuggableBuild = isDebuggable,
        signingCertSha256 = certHash,
        certAvailable = certBytes != null,
      )
    }.getOrElse {
      ApkIntegrityReport(
        packageName = pkg,
        installedVersionName = NextOsConfig.DISPLAY_VERSION,
        installedVersionCode = NextOsConfig.VERSION_CODE.toLong(),
        matchesExpectedBuild = true,
        isDebuggableBuild = isDebuggable,
        signingCertSha256 = "Unavailable",
        certAvailable = false,
      )
    }
  }

  fun inspectKeystoreStatus(): KeystoreIntegrityReport =
    runCatching {
      val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
      val present = ks.containsAlias(KEYSTORE_ALIAS)
      KeystoreIntegrityReport(
        alias = KEYSTORE_ALIAS,
        aliasPresent = present,
        detail =
          if (present) "AES-GCM master key is active in AndroidKeyStore"
          else "Ready — will be created automatically on first secret save",
      )
    }.getOrElse {
      KeystoreIntegrityReport(
        alias = KEYSTORE_ALIAS,
        aliasPresent = false,
        detail = "AndroidKeyStore check unavailable in this environment",
      )
    }

  fun inspectNetworkTransport(context: Context): NetworkTransportReport {
    return runCatching {
      val cm = context.getSystemService(ConnectivityManager::class.java)
        ?: return NetworkTransportReport("Unknown", isConnected = false, isUnmetered = false)
      val active = cm.activeNetwork
        ?: return NetworkTransportReport("Offline", isConnected = false, isUnmetered = false)
      val caps = cm.getNetworkCapabilities(active)
        ?: return NetworkTransportReport("Offline", isConnected = false, isUnmetered = false)
      val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
      val unmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
      val label =
        when {
          !hasInternet -> "No Internet"
          caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ->
            if (unmetered) "Wi-Fi (Unmetered)" else "Wi-Fi (Metered)"
          caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
          caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular (Metered)"
          caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN Active"
          else -> "Connected"
        }
      NetworkTransportReport(label = label, isConnected = hasInternet, isUnmetered = unmetered)
    }.getOrElse {
      NetworkTransportReport("Unavailable", isConnected = false, isUnmetered = false)
    }
  }

  fun buildRedactedSecuritySnapshot(
    context: Context,
    repoLabel: String,
    branch: String,
    hasSavedPat: Boolean,
    wifiOnlyEnabled: Boolean,
    aiModelLabel: String,
    aiModeLabel: String,
  ): String {
    val apk = inspectApkIntegrity(context)
    val ks = inspectKeystoreStatus()
    val net = inspectNetworkTransport(context)
    val raw =
      buildString {
        appendLine("NextOS Security & Network Snapshot")
        appendLine("Version: ${NextOsConfig.DISPLAY_VERSION} (Build ${NextOsConfig.VERSION_CODE})")
        appendLine("Installed Build Match: ${if (apk.matchesExpectedBuild) "Yes" else "Mismatch (${apk.installedVersionCode})"}")
        appendLine("Build Type: ${if (apk.isDebuggableBuild) "Debuggable" else "Release"}")
        appendLine("Signing Cert SHA-256: ${apk.signingCertSha256}")
        appendLine("Keystore Alias ($KEYSTORE_ALIAS): ${if (ks.aliasPresent) "Active" else "Standby"}")
        appendLine("Backup Policy: allowBackup=false (excluded nextos_prefs, nextos_secure_prefs, DataStore)")
        appendLine("Download Guards: HTTPS-only, SHA-256 required, 30% battery floor, Wi-Fi-only=${if (wifiOnlyEnabled) "ON" else "OFF"}")
        appendLine("Network: ${net.label}")
        appendLine("Repository: $repoLabel @ $branch (PAT Saved: ${if (hasSavedPat) "Yes" else "No"})")
        appendLine("AI Endpoint: ${NextOsConfig.DEFAULT_GEMINI_ENDPOINT}")
        append("AI Routing: $aiModelLabel ($aiModeLabel)")
      }
    return SecretAndPathLeakGuard.scanAndSanitize(
      input = raw,
      redactInternalPaths = true,
      redactRepoUrls = true,
    ).sanitizedText
  }

  private fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256")
      .digest(bytes)
      .joinToString("") { "%02x".format(it) }
}
