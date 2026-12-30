package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build

data class LiveDeviceTelemetry(
  val deviceCodename: String,
  val hardwareDisplayLabel: String,
  val osVersion: String,
  val incrementalBuild: String,
  val batteryPercent: Int,
  val isWifiConnected: Boolean,
)

object DeviceTelemetryProvider {

  fun readLiveTelemetry(context: Context): LiveDeviceTelemetry {
    val codename =
      Build.DEVICE
        ?.trim()
        ?.lowercase()
        ?.takeIf { it.isNotEmpty() && !it.equals("generic", ignoreCase = true) }
        ?: Build.MODEL?.trim()?.lowercase()?.replace(Regex("[^a-z0-9]+"), "_")?.trim('_')
        ?: "android_device"

    val brandModel =
      listOfNotNull(
          Build.MANUFACTURER?.trim()?.takeIf { it.isNotEmpty() },
          Build.MODEL?.trim()?.takeIf { it.isNotEmpty() },
        )
        .distinct()
        .joinToString(" ")
        .ifBlank { codename }

    val osVersion = Build.VERSION.RELEASE?.trim()?.ifEmpty { "15" } ?: "15"

    val incremental =
      Build.VERSION.INCREMENTAL
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?: Build.ID?.trim()?.takeIf { it.isNotEmpty() }
        ?: "100"

    val batteryPercent =
      runCatching {
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val rawBattery = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        if (rawBattery in 0..100) rawBattery else 85
      }.getOrDefault(85)

    val isWifi =
      runCatching {
        val connectivityManager =
          context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = connectivityManager?.activeNetwork
        val capabilities = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
        capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
          capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
      }.getOrDefault(false)

    return LiveDeviceTelemetry(
      deviceCodename = codename,
      hardwareDisplayLabel = brandModel,
      osVersion = osVersion,
      incrementalBuild = incremental,
      batteryPercent = batteryPercent,
      isWifiConnected = isWifi,
    )
  }
}
