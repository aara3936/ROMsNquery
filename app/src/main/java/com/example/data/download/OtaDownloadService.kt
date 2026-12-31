package com.example.data.download

import android.Manifest
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.data.OtaServiceLocator
import com.example.data.background.OtaNotificationHelper
import com.example.data.model.PackageType
import com.example.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class OtaDownloadService : Service() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var observerJob: Job? = null
  private var isForegroundStarted = false

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val manager = OtaServiceLocator.downloadManager(applicationContext)
    when (intent?.action) {
      ACTION_PAUSE -> {
        val type = PackageType.fromWire(intent.getStringExtra(EXTRA_PACKAGE_TYPE))
        manager.pause(type)
        stopSelfIfNoActiveWork(manager.state.value)
        return START_NOT_STICKY
      }
      ACTION_CANCEL -> {
        val type = PackageType.fromWire(intent.getStringExtra(EXTRA_PACKAGE_TYPE))
        manager.cancel(type)
        stopSelfIfNoActiveWork(manager.state.value)
        return START_NOT_STICKY
      }
    }

    promoteToForegroundIfNeeded(manager.state.value)
    if (observerJob == null) {
      observerJob =
        serviceScope.launch {
          manager.state.collectLatest { dmState ->
            val activeSlot = pickActiveSlot(dmState)
            if (activeSlot == null) {
              stopForegroundAndSelf()
            } else {
              updateForegroundNotification(activeSlot)
            }
          }
        }
    }
    return START_STICKY
  }

  private fun pickActiveSlot(state: DownloadManagerState): DownloadSlotState? {
    val slots = listOf(state.incrementalSlot, state.fullSlot)
    return slots.firstOrNull {
      it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.VERIFYING
    }
  }

  private fun promoteToForegroundIfNeeded(state: DownloadManagerState) {
    val slot = pickActiveSlot(state) ?: state.incrementalSlot
    val notif = buildNotificationForSlot(slot)
    if (!isForegroundStarted) {
      val fgType =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
          0
        }
      val started =
        runCatching {
          ServiceCompat.startForeground(
            this,
            OtaNotificationHelper.NOTIF_ID_FOREGROUND,
            notif,
            fgType,
          )
        }.isSuccess
      isForegroundStarted = started
      if (!started) {
        notifyForegroundSafely(notif)
      }
    } else {
      notifyForegroundSafely(notif)
    }
  }

  private fun updateForegroundNotification(slot: DownloadSlotState) {
    val notif = buildNotificationForSlot(slot)
    if (!isForegroundStarted) {
      promoteToForegroundIfNeeded(DownloadManagerState(incrementalSlot = slot))
    } else {
      notifyForegroundSafely(notif)
    }
  }

  private fun notifyForegroundSafely(notif: android.app.Notification) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED) {
      return
    }
    try {
      NotificationManagerCompat.from(this).notify(OtaNotificationHelper.NOTIF_ID_FOREGROUND, notif)
    } catch (_: SecurityException) {
      // Ignored if notification permission was revoked
    }
  }

  private fun buildNotificationForSlot(slot: DownloadSlotState): android.app.Notification {
    val releaseLabel =
      slot.release?.let { "${it.device.uppercase()} • ${it.toIncremental}" }
        ?: slot.packageType.badgeLabel
    val title =
      if (slot.status == DownloadStatus.VERIFYING) "Verifying SHA-256: $releaseLabel"
      else "Downloading ${slot.packageType.badgeLabel}: $releaseLabel"
    val speedPart =
      if (slot.speedBytesPerSec > 0L) " • ${Formatters.formatSpeed(slot.speedBytesPerSec)}" else ""
    val body =
      if (slot.status == DownloadStatus.VERIFYING) {
        "Computing cryptographic checksum..."
      } else {
        "${Formatters.formatBytes(slot.downloadedBytes)}" +
          (if (slot.totalBytes > 0L) " / ${Formatters.formatBytes(slot.totalBytes)}" else "") +
          speedPart
      }

    val pausePi =
      if (slot.status == DownloadStatus.DOWNLOADING) {
        PendingIntent.getService(
          this,
          slot.packageType.ordinal * 10 + 1,
          Intent(this, OtaDownloadService::class.java).apply {
            action = ACTION_PAUSE
            putExtra(EXTRA_PACKAGE_TYPE, slot.packageType.wireValue)
          },
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      } else {
        null
      }

    val cancelPi =
      PendingIntent.getService(
        this,
        slot.packageType.ordinal * 10 + 2,
        Intent(this, OtaDownloadService::class.java).apply {
          action = ACTION_CANCEL
          putExtra(EXTRA_PACKAGE_TYPE, slot.packageType.wireValue)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    return OtaNotificationHelper.buildForegroundDownloadNotification(
      context = this,
      title = title,
      body = body,
      downloadedBytes = slot.downloadedBytes,
      totalBytes = slot.totalBytes,
      pauseIntent = pausePi,
      cancelIntent = cancelPi,
    )
  }

  private fun stopSelfIfNoActiveWork(state: DownloadManagerState) {
    if (pickActiveSlot(state) == null) {
      stopForegroundAndSelf()
    }
  }

  private fun stopForegroundAndSelf() {
    observerJob?.cancel()
    observerJob = null
    if (isForegroundStarted) {
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
      isForegroundStarted = false
    }
    stopSelf()
  }

  override fun onDestroy() {
    observerJob?.cancel()
    serviceScope.cancel()
    super.onDestroy()
  }

  companion object {
    const val ACTION_START = "com.example.action.OTA_DOWNLOAD_START"
    const val ACTION_PAUSE = "com.example.action.OTA_DOWNLOAD_PAUSE"
    const val ACTION_CANCEL = "com.example.action.OTA_DOWNLOAD_CANCEL"
    const val EXTRA_PACKAGE_TYPE = "extra_package_type"

    fun startForegroundMonitor(context: Context, packageType: PackageType) {
      runCatching {
        val intent =
          Intent(context.applicationContext, OtaDownloadService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_PACKAGE_TYPE, packageType.wireValue)
          }
        ContextCompat.startForegroundService(context.applicationContext, intent)
      }
    }
  }
}
