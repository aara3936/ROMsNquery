package com.example.ui

import com.example.data.download.DownloadManagerState
import com.example.data.model.DefaultRegistrySeeds
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.model.ScheduleMode
import com.example.data.network.RepoConnectionStatus
import com.example.domain.UpdateResolution

enum class AppMode(val label: String) {
  UPDATER("Updater"),
  ADMIN("Admin Console"),
}

enum class AdminSubTab(val label: String) {
  CONNECTION("Connection"),
  REGISTRY("Registry"),
  BUILDER("Release Form"),
  INSPECTOR_SYNC("Inspector & Sync"),
}

data class UpdaterUiState(
  val device: String = "serenity",
  val region: String = "in",
  val currentIncremental: String = "100",
  val channelFilter: ReleaseChannel? = null,
  val clientBucket: Int = 12,
  val cacheBust: Boolean = true,
  val isChecking: Boolean = false,
  val lastCheckedUrl: String = "",
  val errorMessage: String? = null,
  val fetchedReleases: List<OtaRelease> = emptyList(),
  val resolution: UpdateResolution? = null,
  val rawManifestPreview: String = "",
)

data class ReleaseBuilderState(
  val releaseId: String = "",
  val device: String = "serenity",
  val selectedRegions: Set<String> = setOf("in"),
  val customRegionInput: String = "",
  val channel: ReleaseChannel = ReleaseChannel.STABLE,
  val fromIncremental: String = "100",
  val toIncremental: String = "105",
  val packageType: PackageType = PackageType.INCREMENTAL,
  val slabStart: Int = 0,
  val slabEnd: Int = 100,
  val scheduleMode: ScheduleMode = ScheduleMode.IMMEDIATE,
  val publishAt: String = "",
  val expiresAt: String = "",
  val status: ReleaseStatus = ReleaseStatus.ACTIVE,
  val url: String = "",
  val sizeBytesInput: String = "",
  val sha256: String = "",
  val mirrorsInput: String = "",
  val changelog: String = "",
) {
  fun buildReleaseForRegion(regionCode: String): OtaRelease {
    val cleanRegion = regionCode.trim().lowercase()
    val cleanDevice = device.trim().lowercase()
    val cleanFrom = fromIncremental.trim().ifEmpty { if (packageType == PackageType.FULL) "*" else "100" }
    val cleanTo = toIncremental.trim()
    val effectiveId =
      releaseId.trim().takeIf { it.isNotEmpty() && selectedRegions.size <= 1 }
        ?: "$cleanDevice-$cleanRegion-${packageType.wireValue}-${cleanFrom.replace("*", "full")}-to-$cleanTo"

    val mirrors =
      mirrorsInput
        .split(",", "\n")
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    return OtaRelease(
      releaseId = effectiveId,
      device = cleanDevice,
      region = cleanRegion,
      channel = channel,
      fromIncremental = cleanFrom,
      toIncremental = cleanTo,
      packageType = packageType,
      rolloutSlab = RolloutSlab(slabStart.coerceIn(0, 100), slabEnd.coerceIn(0, 100)),
      scheduleMode = scheduleMode,
      publishAt = if (scheduleMode == ScheduleMode.SCHEDULED) publishAt.trim() else "",
      expiresAt = expiresAt.trim(),
      status = status,
      url = url.trim(),
      sizeBytes = sizeBytesInput.trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
      sha256 = sha256.trim().lowercase(),
      mirrorUrls = mirrors,
      changelog = changelog.trim(),
    )
  }
}

data class StagedManifest(
  val path: String,
  val device: String,
  val region: String,
  val remoteSha: String?,
  val existedOnGitHub: Boolean,
  val originalReleases: List<OtaRelease>,
  val releases: List<OtaRelease>,
  val editableJson: String,
  val jsonParseError: String? = null,
  val commitMessage: String,
  val lastSyncStatus: String? = null,
  val hasShaConflict: Boolean = false,
  val lastCommitUrl: String? = null,
)

data class InspectorSimulatorState(
  val device: String = "serenity",
  val region: String = "in",
  val currentIncremental: String = "100",
  val bucket: Int = 12,
  val simulatedTimeIso: String = "",
  val channelFilter: ReleaseChannel? = null,
  val result: UpdateResolution? = null,
)

data class ReleaseFilterState(
  val deviceFilter: String = "ALL",
  val regionFilter: String = "ALL",
  val channelFilter: ReleaseChannel? = null,
  val statusFilter: ReleaseStatus? = null,
  val slabQuery: String = "",
)

data class AdminUiState(
  val subTab: AdminSubTab = AdminSubTab.CONNECTION,
  val tokenInput: String = "",
  val hasSavedToken: Boolean = false,
  val showToken: Boolean = false,
  val isTestingConnection: Boolean = false,
  val connectionStatus: RepoConnectionStatus? = null,
  val devices: List<DeviceRegistryEntry> = DefaultRegistrySeeds.devices,
  val regions: List<RegionRegistryEntry> = DefaultRegistrySeeds.regions,
  val builder: ReleaseBuilderState = ReleaseBuilderState(),
  val stagedManifests: Map<String, StagedManifest> = emptyMap(),
  val activeManifestPath: String? = null,
  val isSyncingGitHub: Boolean = false,
  val syncBannerMessage: String? = null,
  val syncErrorMessage: String? = null,
  val syncErrorHint: String? = null,
  val inspector: InspectorSimulatorState = InspectorSimulatorState(),
  val filters: ReleaseFilterState = ReleaseFilterState(),
)

data class OtaForgeUiState(
  val appMode: AppMode = AppMode.UPDATER,
  val gitHubConfig: GitHubConfig = GitHubConfig(),
  val updater: UpdaterUiState = UpdaterUiState(),
  val admin: AdminUiState = AdminUiState(),
  val downloads: DownloadManagerState = DownloadManagerState(),
)
