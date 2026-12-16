package com.example.data.background

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.OtaRelease
import com.example.util.Formatters

object OtaNotificationHelper {

  const val CHANNEL_UPDATES = "ota_updates_channel"
  const val CHANNEL_DOWNLOADS = "ota_downloads_channel"
  const val NOTIF_ID_UPDATE = 4101
  const val NOTIF_ID_DOWNLOAD = 4102
  const val NOTIF_ID_FOREGROUND = 4103

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    val updateChannel =
      NotificationChannel(
        CHANNEL_UPDATES,
        "OTA System Updates",
        NotificationManager.IMPORTANCE_DEFAULT,
      ).apply {
        description = "Notifies when an eligible OTA release is published for your device"
      }
    val downloadChannel =
      NotificationChannel(
        CHANNEL_DOWNLOADS,
        "OTA Package Downloads",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = "Shows ROM download completion and SHA-256 verification status"
      }
    manager.createNotificationChannel(updateChannel)
    manager.createNotificationChannel(downloadChannel)
  }

  private fun launchIntent(context: Context): PendingIntent {
    val intent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    return PendingIntent.getActivity(
      context,
      0,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  fun showUpdateAvailableNotification(context: Context, release: OtaRelease) {
    if (!hasNotificationPermission(context)) return
    ensureChannels(context)
    val prefix = if (release.mandatoryUpdate) "Mandatory Update" else "System Update Available"
    val title = "$prefix: ${release.romVersion.ifBlank { release.toIncremental }}"
    val body =
      "${release.device.uppercase()} (${release.region.uppercase()}) • ${release.fromIncremental} -> ${release.toIncremental} • ${Formatters.formatBytes(release.sizeBytes)}"

    val notif =
      NotificationCompat.Builder(context, CHANNEL_UPDATES)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(
          if (release.mandatoryUpdate) NotificationCompat.PRIORITY_HIGH
          else NotificationCompat.PRIORITY_DEFAULT
        )
        .setAutoCancel(true)
        .setContentIntent(launchIntent(context))
        .build()

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED) {
      try {
        NotificationManagerCompat.from(context).notify(NOTIF_ID_UPDATE, notif)
      } catch (_: SecurityException) {
        // Ignored when notification permission is revoked at runtime
      }
    }
  }

  fun showDownloadStatusNotification(
    context: Context,
    title: String,
    body: String,
    isError: Boolean = false,
  ) {
    if (!hasNotificationPermission(context)) return
    ensureChannels(context)
    val notif =
      NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(
          if (isError) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_LOW
        )
        .setAutoCancel(true)
        .setContentIntent(launchIntent(context))
        .build()

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED) {
      try {
        NotificationManagerCompat.from(context).notify(NOTIF_ID_DOWNLOAD, notif)
      } catch (_: SecurityException) {
        // Ignored when notification permission is revoked at runtime
      }
    }
  }

  fun buildForegroundDownloadNotification(
    context: Context,
    title: String,
    body: String,
    downloadedBytes: Long,
    totalBytes: Long,
    pauseIntent: PendingIntent?,
    cancelIntent: PendingIntent?,
  ): android.app.Notification {
    ensureChannels(context)
    val indeterminate = totalBytes <= 0L
    val progressPct =
      if (totalBytes > 0L) ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0
    return NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(body)
      .setOnlyAlertOnce(true)
      .setOngoing(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setProgress(100, progressPct, indeterminate)
      .setContentIntent(launchIntent(context))
      .apply {
        if (pauseIntent != null) {
          addAction(0, "Pause", pauseIntent)
        }
        if (cancelIntent != null) {
          addAction(0, "Cancel", cancelIntent)
        }
      }
      .build()
  }
}
