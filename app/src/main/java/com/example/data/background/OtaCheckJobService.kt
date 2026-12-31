package com.example.data.background

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.example.data.OtaServiceLocator
import com.example.data.model.DeviceQueryContext
import com.example.data.security.SecureConfigStore
import com.example.domain.BetaProgramManager
import com.example.domain.OtaIntegrityGuard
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

          val rawTargetDevice = savedDev.ifBlank { telemetry.deviceCodename }.trim()
          val deletedRegionCodes =
            store.loadTombstones()
              .filter { it.entityType == com.example.data.model.DeletedEntityType.REGION }
              .map { it.normalizedId() }
              .toSet()
          val cachedRegions =
            store.loadRegionRegistryJson()?.let {
              runCatching { SecureConfigStore.decodeRegions(it) }.getOrNull()
            }.orEmpty()
              .filterNot { it.code.trim().lowercase() in deletedRegionCodes }
          val savedRegionClean = savedRegion.trim().lowercase()
          val targetRegion =
            if (savedRegionClean.isNotEmpty() && savedRegionClean !in deletedRegionCodes) {
              savedRegionClean
            } else {
              cachedRegions.firstOrNull { it.isActive }?.code?.trim()?.lowercase().orEmpty()
            }
          val targetIncremental = savedInc.ifBlank { telemetry.incrementalBuild }
          if (rawTargetDevice.isBlank() || targetRegion.isBlank()) return@launch

          val cachedDevices =
            store.loadDeviceRegistryJson()?.let {
              runCatching { SecureConfigStore.decodeDevices(it) }.getOrNull()
            }.orEmpty()
          val matchedDevice =
            cachedDevices.firstOrNull { entry ->
              entry.codename.equals(rawTargetDevice, ignoreCase = true) ||
                entry.displayName.equals(rawTargetDevice, ignoreCase = true) ||
                entry.aliases.any { alias -> alias.equals(rawTargetDevice, ignoreCase = true) }
            }
          val canonicalDevice = matchedDevice?.codename?.trim()?.lowercase()?.ifBlank { rawTargetDevice.lowercase() }
            ?: rawTargetDevice.lowercase()
          val deviceAliases =
            buildSet {
              add(canonicalDevice)
              add(rawTargetDevice)
              matchedDevice?.let { entry ->
                if (entry.codename.isNotBlank()) add(entry.codename)
                if (entry.displayName.isNotBlank()) add(entry.displayName)
                entry.aliases.filter { it.isNotBlank() }.forEach { add(it) }
              }
            }

          val gitHubClient = OtaServiceLocator.gitHubClient()
          val manifestRes =
            gitHubClient.fetchRawManifest(
              config = config,
              device = canonicalDevice,
              region = targetRegion,
              cacheBust = ext.cacheBust,
              readOnlyToken = readOnlyToken,
            )
          val releases =
            manifestRes.getOrNull()?.second
              ?: gitHubClient
                .fetchUserDownloadFeed(
                  config = config,
                  device = canonicalDevice,
                  region = targetRegion,
                  cacheBust = ext.cacheBust,
                  readOnlyToken = readOnlyToken,
                )
                .getOrNull()
                ?.packages
                ?.map { it.toOtaRelease() }
              ?: return@launch

          val savedApplications = store.loadBetaApplications()
          val (_, savedEmail) = store.loadApplicantIdentity()
          val requestedTrack =
            when (ext.channelFilter) {
              com.example.data.model.ReleaseChannel.STAGED,
              com.example.data.model.ReleaseChannel.BETA -> ext.channelFilter
              else -> com.example.data.model.ReleaseChannel.STABLE
            }
          val filteredReleases =
            BetaProgramManager.filterPublicOrApprovedReleases(
              releases = releases,
              selectedTrack = requestedTrack,
              device = canonicalDevice,
              region = targetRegion,
              applicantEmail = savedEmail,
              applications = savedApplications,
              aliases = deviceAliases.toList(),
            )
          val effectiveChannel =
            if (requestedTrack == com.example.data.model.ReleaseChannel.BETA) {
              if (BetaProgramManager.isUserApprovedForTrack(
                  applications = savedApplications,
                  track = requestedTrack,
                  device = canonicalDevice,
                  region = targetRegion,
                  applicantEmail = savedEmail,
                  aliases = deviceAliases.toList(),
                )
              ) {
                requestedTrack
              } else {
                com.example.data.model.ReleaseChannel.STABLE
              }
            } else {
              requestedTrack
            }

          val rawResolution =
            OtaResolver.resolve(
              releases = filteredReleases,
              device = canonicalDevice,
              region = targetRegion,
              currentIncremental = targetIncremental,
              channelFilter = effectiveChannel,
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
          val resolution = OtaIntegrityGuard.guardUserDownloadResolution(rawResolution)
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
        } catch (e: kotlinx.coroutines.CancellationException) {
          throw e
        } catch (_: Throwable) {
          // Swallow transient background check errors so JobService never crashes the app.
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
  private const val ONE_HOUR_MILLIS = 60L * 60L * 1000L
  val ALLOWED_INTERVALS_HOURS: List<Int> = listOf(6, 12, 24)

  fun normalizeIntervalHours(hours: Int): Int =
    when {
      hours >= 24 -> 24
      hours >= 12 -> 12
      else -> 6
    }

  fun isScheduled(context: Context): Boolean {
    val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return false
    return scheduler.getPendingJob(OTA_CHECK_JOB_ID) != null
  }

  fun schedulePeriodicCheck(context: Context, enabled: Boolean, intervalHours: Int = 6) {
    val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
    if (!enabled) {
      scheduler.cancel(OTA_CHECK_JOB_ID)
      return
    }
    val safeHours = normalizeIntervalHours(intervalHours)
    val component = ComponentName(context, OtaCheckJobService::class.java)
    val builder =
      JobInfo.Builder(OTA_CHECK_JOB_ID, component)
        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
        .setPeriodic(safeHours * ONE_HOUR_MILLIS)
        .setPersisted(true)
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
      builder.setRequiresBatteryNotLow(true)
    }
    runCatching { scheduler.schedule(builder.build()) }
  }
}
