package com.example.data.background

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.example.data.model.DeviceQueryContext
import com.example.data.network.GitHubOtaClient
import com.example.data.security.SecureConfigStore
import com.example.domain.OtaResolver
import com.example.domain.UpdateResolution
import com.example.util.DeviceTelemetryProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class OtaCheckJobService : JobService() {

  private var serviceScope: CoroutineScope? = null
  private var activeJob: Job? = null

  override fun onStartJob(params: JobParameters?): Boolean {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { serviceScope = it }
    activeJob =
      scope.launch {
        try {
          val store = SecureConfigStore(applicationContext)
          if (!store.loadBackgroundAlertsEnabled()) return@launch

          val config = store.configFlow.first()
          if (!config.isValidRepoConfig()) return@launch

          val (savedDev, savedRegion, savedInc) = store.lastUpdaterDeviceFlow.first()
          val ext = store.loadExtendedUpdaterContext()
          val readOnlyToken = store.loadReadOnlyToken()
          val bucket = store.clientBucketFlow.first()
          val telemetry = DeviceTelemetryProvider.readLiveTelemetry(applicationContext)

          val targetDevice = savedDev.ifBlank { telemetry.deviceCodename }
          val targetRegion = savedRegion.ifBlank { "in" }
          val targetIncremental = savedInc.ifBlank { telemetry.incrementalBuild }
          if (targetDevice.isBlank()) return@launch

          val cachedDevices =
            store.loadDeviceRegistryJson()?.let {
              runCatching { SecureConfigStore.decodeDevices(it) }.getOrNull()
            }.orEmpty()
          val deviceAliases =
            cachedDevices
              .filter {
                it.codename.equals(targetDevice, ignoreCase = true) ||
                  it.displayName.equals(targetDevice, ignoreCase = true)
              }
              .flatMap { listOf(it.codename, it.displayName) }
              .filter { it.isNotBlank() }
              .toSet()

          val manifestRes =
            GitHubOtaClient()
              .fetchRawManifest(
                config = config,
                device = targetDevice,
                region = targetRegion,
                cacheBust = ext.cacheBust,
                readOnlyToken = readOnlyToken,
              )
          val releases = manifestRes.getOrNull()?.second ?: return@launch
          val resolution =
            OtaResolver.resolve(
              releases = releases,
              device = targetDevice,
              region = targetRegion,
              currentIncremental = targetIncremental,
              channelFilter = ext.channelFilter,
              clientBucket = bucket,
              deviceContext =
                DeviceQueryContext(
                  currentOsVersion = telemetry.osVersion,
                  carrierSku = ext.carrierSku,
                  hardwareRevision = ext.hardwareRevision,
                  nvId = ext.nvId,
                  isBootloaderLocked = ext.isBootloaderLocked,
                  batteryPercent = telemetry.batteryPercent,
                  isWifiConnected = telemetry.isWifiConnected,
                ),
              deviceAliases = deviceAliases,
            )
          if (resolution is UpdateResolution.UpdateAvailable) {
            val releaseId = resolution.primaryRelease.releaseId
            val lastNotified = store.loadLastNotifiedReleaseId()
            if (releaseId.isNotBlank() && releaseId != lastNotified) {
              OtaNotificationHelper.showUpdateAvailableNotification(
                context = applicationContext,
                release = resolution.primaryRelease,
              )
              store.saveLastNotifiedReleaseId(releaseId)
            }
          }
        } finally {
          jobFinished(params, false)
        }
      }
    return true
  }

  override fun onStopJob(params: JobParameters?): Boolean {
    activeJob?.cancel()
    serviceScope?.cancel()
    return true
  }
}

object OtaJobScheduler {
  private const val OTA_CHECK_JOB_ID = 4107
  private const val SIX_HOURS_MILLIS = 6L * 60L * 60L * 1000L

  fun schedulePeriodicCheck(context: Context, enabled: Boolean) {
    val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
    if (!enabled) {
      scheduler.cancel(OTA_CHECK_JOB_ID)
      return
    }
    val component = ComponentName(context, OtaCheckJobService::class.java)
    val jobInfo =
      JobInfo.Builder(OTA_CHECK_JOB_ID, component)
        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
        .setPeriodic(SIX_HOURS_MILLIS)
        .setPersisted(true)
        .build()
    runCatching { scheduler.schedule(jobInfo) }
  }
}
