package com.example.ui

import com.example.data.ai.AiAssistantUiState
import com.example.data.download.DownloadManagerState
import com.example.data.json.SchemaValidationResult
import com.example.data.model.AppSelfUpdateInfo
import com.example.data.model.BetaApplication
import com.example.data.model.BetaFormSchema
import com.example.data.model.BootloaderRequirement
import com.example.data.model.BuildType
import com.example.data.model.ChangelogSections
import com.example.data.model.DefaultRegistrySeeds
import com.example.data.model.DeviceQueryContext
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.GitHubReleaseSummary
import com.example.data.model.LocalPackageFileInfo
import com.example.data.model.NetworkPolicy
import com.example.data.model.OtaRelease
import com.example.data.model.OtaV5RuntimeConfig
import com.example.data.model.OtaV5SyncContract
import com.example.data.model.PackageType
import com.example.data.model.PromotionPipeline
import com.example.data.model.PromotionPipelineMode
import com.example.data.model.PromotionStageStep
import com.example.data.model.PurgeReceipt
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RepoTreeScanResult
import com.example.data.model.RolloutSlab
import com.example.data.model.RolloutTelemetrySettings
import com.example.data.model.RolloutTelemetryStats
import com.example.data.model.ScheduleMode
import com.example.data.model.TombstoneRecord
import com.example.data.model.TrackControlState
import com.example.data.model.UserDownloadPackage
import com.example.data.network.GitHubCommitEntry
import com.example.data.network.RepoConnectionStatus
import com.example.data.security.DeveloperAccessConfig
import com.example.domain.LocalReleaseSnapshot
import com.example.domain.SessionActivityEntry
import com.example.domain.UpdateQueryFilter
import com.example.domain.UpdateResolution

enum class PortalRoute(val routeSlug: String, val label: String) {
  ENTRY("/", "Portal Switcher"),
  USER("/user", "User Portal"),
  DEVELOPER("/developer", "Developer Mode"),
}

enum class AdminSection(val label: String) {
  SETUP("Setup"),
  DEVICES("Devices"),
  RELEASES("Releases"),
  TOOLS("Tools");

  companion object {
    fun fromDeveloperSection(section: DeveloperSection): AdminSection =
      when (section) {
        DeveloperSection.SETUP -> SETUP
        DeveloperSection.DEVICES, DeveloperSection.HEALTH -> DEVICES
        DeveloperSection.AUTHORING, DeveloperSection.ROLLOUT, DeveloperSection.QUERIES -> RELEASES
        DeveloperSection.ASSISTANT -> TOOLS
      }
  }
}

enum class DeveloperSection(val label: String, val navLabel: String) {
  SETUP("Setup", "Setup"),
  DEVICES("Devices", "Devices"),
  AUTHORING("Build", "Build"),
  ROLLOUT("Releases", "Releases"),
  QUERIES("Search", "Check"),
  HEALTH("Beta", "Beta"),
  ASSISTANT("AI Helper", "AI");

  companion object {
    /** Primary workflow order for Admin: Setup (GitHub) -> Devices -> Releases. */
    val PRIMARY_SECTIONS: List<DeveloperSection> = listOf(SETUP, DEVICES, ROLLOUT)
  }
}

data class UpdaterUiState(
  val device: String = "",
  val region: String = "",
  val currentIncremental: String = "100",
  val channelFilter: ReleaseChannel? = ReleaseChannel.STABLE,
  val clientBucket: Int = 12,
  val cacheBust: Boolean = true,
  // Consumer Device Context for OEM Compatibility Gates
  val hardwareLabel: String = "",
  val manualTelemetryOverride: Boolean = false,
  val backgroundAlertsEnabled: Boolean = false,
  val currentOsVersion: String = "15",
  val carrierSku: String = "",
  val hardwareRevision: String = "",
  val nvId: String = "",
  val isBootloaderLocked: Boolean = true,
  val batteryPercent: Int = 85,
  val isWifiConnected: Boolean = true,
  // Network & Evaluation State
  val isChecking: Boolean = false,
  val lastCheckedUrl: String = "",
  val errorMessage: String? = null,
  val fetchedReleases: List<OtaRelease> = emptyList(),
  val userDownloadPackages: List<UserDownloadPackage> = emptyList(),
  val resolution: UpdateResolution? = null,
  val rawManifestPreview: String = "",
  val localPackages: List<LocalPackageFileInfo> = emptyList(),
  val pendingMismatchExportType: PackageType? = null,
  // Early Access & Closed Beta Access Gate
  val applications: List<BetaApplication> = emptyList(),
  val trackControls: List<TrackControlState> = emptyList(),
  val betaFormSchema: BetaFormSchema = BetaFormSchema(),
  val applicantName: String = "",
  val applicantEmail: String = "",
  val applicantHandle: String = "",
  val showBetaApplicationDialog: Boolean = false,
  val pendingApplicationTrack: ReleaseChannel = ReleaseChannel.BETA,
) {
  fun toDeviceQueryContext(): DeviceQueryContext =
    DeviceQueryContext(
      currentOsVersion = currentOsVersion,
      carrierSku = carrierSku,
      hardwareRevision = hardwareRevision,
      nvId = nvId,
      isBootloaderLocked = isBootloaderLocked,
      batteryPercent = batteryPercent.coerceIn(0, 100),
      isWifiConnected = isWifiConnected,
    )
}

data class RegionBatchOverride(
  val regionCode: String,
  val url: String = "",
  val sizeBytesInput: String = "",
  val sha256: String = "",
  val regionalNote: String = "",
)

data class ReleaseBuilderState(
  val releaseId: String = "",
  val buildId: String = "AP3A.261205.001",
  val device: String = "",
  val selectedRegions: Set<String> = emptySet(),
  val customRegionInput: String = "",
  val channel: ReleaseChannel = ReleaseChannel.STABLE,
  val fromIncremental: String = "100",
  val toIncremental: String = "105",
  val packageType: PackageType = PackageType.INCREMENTAL,
  val androidVersion: String = "15",
  val securityPatch: String = "2026-12-05",
  val romVersion: String = "NextOS 1.0",
  val buildType: BuildType = BuildType.USER,
  val slabStart: Int = 0,
  val slabEnd: Int = 100,
  val scheduleMode: ScheduleMode = ScheduleMode.IMMEDIATE,
  val publishAt: String = "",
  val expiresAt: String = "",
  val status: ReleaseStatus = ReleaseStatus.ACTIVE,
  val minRequiredIncremental: String = "",
  val forceFullRom: Boolean = false,
  // Enterprise OEM Targeting & Policies
  val targetAndroidVersionsInput: String = "",
  val minOsVersion: String = "",
  val maxOsVersion: String = "",
  val carrierSku: String = "",
  val regionLock: String = "",
  val hardwareRevision: String = "",
  val nvId: String = "",
  val bootloaderStatus: BootloaderRequirement = BootloaderRequirement.ANY,
  val batteryMinPercentInput: String = "30",
  val networkPolicy: NetworkPolicy = NetworkPolicy.WIFI_AND_CELLULAR,
  val mandatoryUpdate: Boolean = false,
  // Kill-Switch
  val halted: Boolean = false,
  val haltReason: String = "",
  // Artifact Metadata & Auto-Digest
  val url: String = "",
  val sizeBytesInput: String = "",
  val sha256: String = "",
  val md5: String = "",
  val gpgSignature: String = "",
  val mirrorsInput: String = "",
  val isProbingDigest: Boolean = false,
  val digestDownloadedBytes: Long = 0L,
  val digestTotalBytes: Long? = null,
  val digestStatusMessage: String? = null,
  // Changelogs & Batch Overrides
  val changelog: String = "",
  val secSecurity: String = "",
  val secSystem: String = "",
  val secUi: String = "",
  val secCamera: String = "",
  val secPerformance: String = "",
  val secBugFixes: String = "",
  val usePerRegionOverrides: Boolean = false,
  val regionOverrides: Map<String, RegionBatchOverride> = emptyMap(),
  // Single-release automated multi-track & batch promotion pipeline
  val autoPipelineEnabled: Boolean = false,
  val pipelineMode: PromotionPipelineMode = PromotionPipelineMode.FULL_THREE_TRACK,
  val pipelineStartAtIso: String = "",
  val pipelineAutoAdvanceByTime: Boolean = true,
  val pipelineRequireHealthGate: Boolean = true,
  val pipelineSteps: List<PromotionStageStep> = emptyList(),
) {
  fun buildReleaseForRegion(regionCode: String): OtaRelease {
    val cleanRegion = regionCode.trim().lowercase()
    val cleanDevice = device.trim().lowercase()
    val cleanFrom =
      fromIncremental.trim().ifEmpty { if (packageType == PackageType.FULL) "*" else "100" }
    val cleanTo = toIncremental.trim()
    val effectiveId =
      releaseId.trim().takeIf { it.isNotEmpty() && selectedRegions.size <= 1 }
        ?: "$cleanDevice-$cleanRegion-${packageType.wireValue}-${cleanFrom.replace("*", "full")}-to-$cleanTo"

    val override = if (usePerRegionOverrides) regionOverrides[cleanRegion] else null
    val effectiveUrl = override?.url?.trim()?.ifEmpty { null } ?: url.trim()
    val effectiveSize =
      override?.sizeBytesInput?.trim()?.toLongOrNull()
        ?: sizeBytesInput.trim().toLongOrNull()
        ?: 0L
    val effectiveSha =
      override?.sha256?.trim()?.lowercase()?.ifEmpty { null } ?: sha256.trim().lowercase()
    val regionalNotesMap =
      regionOverrides.mapNotNull { (k, v) ->
        v.regionalNote.trim().takeIf { it.isNotEmpty() }?.let { k to it }
      }.toMap()

    val mirrors =
      mirrorsInput
        .split(",", "\n")
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    val targetOsList =
      targetAndroidVersionsInput
        .split(",", ";")
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    val minBat = batteryMinPercentInput.trim().toIntOrNull()?.coerceIn(0, 100) ?: 30

    return OtaRelease(
      releaseId = effectiveId,
      buildId = buildId.trim(),
      device = cleanDevice,
      region = cleanRegion,
      channel = channel,
      fromIncremental = cleanFrom,
      toIncremental = cleanTo,
      packageType = packageType,
      androidVersion = androidVersion.trim().ifEmpty { "15" },
      securityPatch = securityPatch.trim(),
      romVersion = romVersion.trim(),
      buildType = buildType,
      rolloutSlab = RolloutSlab(slabStart.coerceIn(0, 100), slabEnd.coerceIn(0, 100)),
      scheduleMode = scheduleMode,
      publishAt = if (scheduleMode == ScheduleMode.SCHEDULED) publishAt.trim() else "",
      expiresAt = expiresAt.trim(),
      status = if (halted) ReleaseStatus.HALTED else status,
      minRequiredIncremental = minRequiredIncremental.trim(),
      forceFullRom = forceFullRom,
      targetAndroidVersions = targetOsList,
      minOsVersion = minOsVersion.trim(),
      maxOsVersion = maxOsVersion.trim(),
      carrierSku = carrierSku.trim(),
      regionLock = regionLock.trim(),
      hardwareRevision = hardwareRevision.trim(),
      nvId = nvId.trim(),
      bootloaderStatus = bootloaderStatus,
      batteryMinPercent = minBat,
      networkPolicy = networkPolicy,
      mandatoryUpdate = mandatoryUpdate,
      halted = halted || status == ReleaseStatus.HALTED,
      haltReason = haltReason.trim(),
      url = effectiveUrl,
      sizeBytes = effectiveSize.coerceAtLeast(0L),
      sha256 = effectiveSha,
      md5 = md5.trim().lowercase(),
      gpgSignature = gpgSignature.trim(),
      mirrorUrls = mirrors,
      changelog = changelog.trim(),
      changelogSections =
        ChangelogSections(
          security = secSecurity.trim(),
          system = secSystem.trim(),
          ui = secUi.trim(),
          camera = secCamera.trim(),
          performance = secPerformance.trim(),
          bugFixes = secBugFixes.trim(),
          regionalNotes = regionalNotesMap,
        ),
      promotionPipeline =
        if (autoPipelineEnabled && pipelineSteps.isNotEmpty()) {
          val resolvedStart =
            pipelineStartAtIso.trim().ifBlank {
              if (scheduleMode == ScheduleMode.SCHEDULED) publishAt.trim() else ""
            }
          PromotionPipeline(
            enabled = true,
            mode = pipelineMode,
            startAtIso = resolvedStart,
            autoAdvanceByTime = pipelineAutoAdvanceByTime,
            requireHealthGate = pipelineRequireHealthGate,
            steps = pipelineSteps,
          )
        } else {
          null
        },
    )
  }
}

data class StagedManifest(
  val path: String,
  val device: String,
  val region: String,
  val remoteSha: String?,
  val existedOnGitHub: Boolean,
  val originalJson: String,
  val originalReleases: List<OtaRelease>,
  val releases: List<OtaRelease>,
  val editableJson: String,
  val jsonParseError: String? = null,
  val schemaValidation: SchemaValidationResult? = null,
  val commitMessage: String,
  val lastSyncStatus: String? = null,
  val hasShaConflict: Boolean = false,
  val lastCommitUrl: String? = null,
  val deletedReleaseIds: Set<String> = emptySet(),
  val isExplicitSnapshotRevert: Boolean = false,
) {
  val hasUnsavedChanges: Boolean
    get() = editableJson.trim() != originalJson.trim()

  /**
   * Single source of truth mutator: always updates `releases` and regenerates
   * `editableJson`, clearing parse errors and re-running schema validation.
   */
  fun withReleases(
    updatedReleases: List<OtaRelease>,
    extraDeletedIds: Set<String> = emptySet(),
  ): StagedManifest {
    val regeneratedJson = com.example.data.json.OtaJsonCodec.serializeReleases(updatedReleases)
    return copy(
      releases = updatedReleases,
      editableJson = regeneratedJson,
      jsonParseError = null,
      schemaValidation = com.example.data.json.OtaJsonSchemaValidator.validateManifest(regeneratedJson),
      deletedReleaseIds = deletedReleaseIds + extraDeletedIds,
    )
  }
}

data class DeltaChainValidation(
  val device: String,
  val region: String,
  val chainLabel: String,
  val hasFullFallback: Boolean,
  val hasBaseOrTargetValid: Boolean,
  val message: String,
)

data class InspectorSimulatorState(
  val device: String = "",
  val region: String = "",
  val currentIncremental: String = "100",
  val bucket: Int = 12,
  val simulatedTimeIso: String = "",
  val channelFilter: ReleaseChannel? = null,
  // OEM Query Simulation Parameters
  val currentOsVersion: String = "15",
  val carrierSku: String = "",
  val hardwareRevision: String = "",
  val nvId: String = "",
  val isBootloaderLocked: Boolean = true,
  val batteryPercent: Int = 85,
  val isWifiConnected: Boolean = true,
  val result: UpdateResolution? = null,
) {
  fun toDeviceQueryContext(): DeviceQueryContext =
    DeviceQueryContext(
      currentOsVersion = currentOsVersion,
      carrierSku = carrierSku,
      hardwareRevision = hardwareRevision,
      nvId = nvId,
      isBootloaderLocked = isBootloaderLocked,
      batteryPercent = batteryPercent.coerceIn(0, 100),
      isWifiConnected = isWifiConnected,
    )
}

data class ReleaseFilterState(
  val deviceFilter: String = "ALL",
  val regionFilter: String = "ALL",
  val channelFilter: ReleaseChannel? = null,
  val statusFilter: ReleaseStatus? = null,
  val slabQuery: String = "",
)

data class AdminUiState(
  val section: DeveloperSection = DeveloperSection.SETUP,
  val activeAdminTab: AdminSection = AdminSection.SETUP,
  val showLogsPane: Boolean = false,
  // Zero-Leak Security Access Gate
  val isDeveloperUnlocked: Boolean = false,
  val pinInput: String = "",
  val showPin: Boolean = false,
  val pinErrorMessage: String? = null,
  val failedPinAttempts: Int = 0,
  val lockoutUntilMillis: Long = 0L,
  val hasCustomPin: Boolean = false,
  val isDevPinConfigured: Boolean = DeveloperAccessConfig.hasBuildDefaultPin(),
  val hideDeveloperEntry: Boolean = false,
  val autoLockMinutes: Int = DeveloperAccessConfig.DEFAULT_AUTO_LOCK_MINUTES,
  val lastActivityMillis: Long = System.currentTimeMillis(),
  // GitHub PAT & Connection (never logged or exposed)
  val tokenInput: String = "",
  val hasSavedToken: Boolean = false,
  val showToken: Boolean = false,
  val readOnlyTokenInput: String = "",
  val hasSavedReadOnlyToken: Boolean = false,
  val isTestingConnection: Boolean = false,
  val connectionStatus: RepoConnectionStatus? = null,
  // Registries & Repo Tree Drift Detection
  val devices: List<DeviceRegistryEntry> = DefaultRegistrySeeds.devices,
  val regions: List<RegionRegistryEntry> = DefaultRegistrySeeds.regions,
  val registryRemoteSha: String? = null,
  val removedDeviceCodenames: Set<String> = emptySet(),
  val removedRegionCodes: Set<String> = emptySet(),
  val hasLocalRegistryEdits: Boolean = false,
  val treeScanResult: RepoTreeScanResult? = null,
  val isScanningTree: Boolean = false,
  // Release Builder & Staged Manifests
  val builder: ReleaseBuilderState = ReleaseBuilderState(),
  val stagedManifests: Map<String, StagedManifest> = emptyMap(),
  val activeManifestPath: String? = null,
  val restoredDraftsCount: Int = 0,
  val isSyncingGitHub: Boolean = false,
  val syncBannerMessage: String? = null,
  val syncErrorMessage: String? = null,
  val syncErrorHint: String? = null,
  // GitHub Releases Asset Manager
  val gitHubReleases: List<GitHubReleaseSummary> = emptyList(),
  val selectedReleaseTag: String = "",
  val isLoadingReleases: Boolean = false,
  val isUploadingAsset: Boolean = false,
  val assetUploadStatus: String? = null,
  // Self-Update Check (latest-apk) & Opt-In Telemetry
  val selfUpdateInfo: AppSelfUpdateInfo? = null,
  val isCheckingSelfUpdate: Boolean = false,
  val telemetrySettings: RolloutTelemetrySettings = RolloutTelemetrySettings(),
  val telemetryStats: RolloutTelemetryStats = RolloutTelemetryStats(),
  // Audit & Commit History
  val commitHistory: List<GitHubCommitEntry> = emptyList(),
  val isFetchingCommits: Boolean = false,
  val commitHistoryError: String? = null,
  val inspectedCommitSha: String? = null,
  val inspectedCommitPath: String? = null,
  val inspectedCommitJson: String? = null,
  // Simulator, Queries, Health & Filters
  val inspector: InspectorSimulatorState = InspectorSimulatorState(),
  val filters: ReleaseFilterState = ReleaseFilterState(),
  val queryFilter: UpdateQueryFilter = UpdateQueryFilter(),
  val activityLog: List<SessionActivityEntry> = emptyList(),
  val localSnapshots: List<LocalReleaseSnapshot> = emptyList(),
  val lastBulkActionSummary: String? = null,
  val applications: List<BetaApplication> = emptyList(),
  val trackControls: List<TrackControlState> = emptyList(),
  val betaFormSchema: BetaFormSchema = BetaFormSchema(),
  val tombstones: List<TombstoneRecord> = emptyList(),
  val deletedIds: Set<String> = emptySet(),
  val purgeEpoch: Long = 0L,
  val purgeReceipts: List<PurgeReceipt> = emptyList(),
  val runtimeConfigValid: Boolean = true,
  val runtimeConfigNote: String? = null,
  val isSyncingApplications: Boolean = false,
  // Developer AI Assistant
  val aiAssistant: AiAssistantUiState = AiAssistantUiState(),
) {
  val isReadOnlyAdminMode: Boolean
    get() = !hasSavedToken
}

data class NextOsUiState(
  val portalRoute: PortalRoute = PortalRoute.ENTRY,
  val isDarkTheme: Boolean = true,
  val ambientLightEnabled: Boolean = false,
  val wifiOnlyDownloads: Boolean = false,
  val openDirectToUser: Boolean = false,
  val backgroundCheckIntervalHours: Int = 6,
  val userLocaleCode: String = "en",
  val showDiagnosticsSheet: Boolean = false,
  val showWhatsNewDialog: Boolean = false,
  val whatsNewDismissedVersion: String = "",
  val gitHubConfig: GitHubConfig = GitHubConfig(),
  val updater: UpdaterUiState = UpdaterUiState(),
  val admin: AdminUiState = AdminUiState(),
  val downloads: DownloadManagerState = DownloadManagerState(),
) {
  fun buildSyncContract(): OtaV5SyncContract {
    val stagedReleases = admin.stagedManifests.values.flatMap { it.releases }
    val allKnown = (stagedReleases + updater.fetchedReleases).distinctBy { it.releaseId }
    val activePipelines = allKnown.mapNotNull { it.promotionPipeline }.filter { it.enabled }
    return OtaV5SyncContract(
      schemaVersion = com.example.data.model.OtaV5Version.SCHEMA_VERSION,
      purgeEpoch = admin.purgeEpoch,
      activeDeviceCodes = admin.devices.map { it.codename.trim().lowercase() }.toSet(),
      activeRegionCodes = admin.regions.filter { it.isActive }.map { it.code.trim().lowercase() }.toSet(),
      trackControls = admin.trackControls,
      tombstoneIds = admin.tombstones.map { "${it.entityType.wireValue}:${it.normalizedId()}" }.toSet(),
      isReadOnlyAdminMode = admin.isReadOnlyAdminMode,
      userDownloadsRequirePat = false,
      autoPromotionReleasesCount = activePipelines.size,
      activePromotionModes = activePipelines.map { it.mode.wireValue }.toSet(),
    )
  }

  companion object {
    const val CURRENT_APP_UPDATE_VERSION = com.example.data.model.OtaV5Version.DISPLAY_VERSION
    val FROZEN_RUNTIME_CONFIG: OtaV5RuntimeConfig = OtaV5RuntimeConfig.FROZEN_DEFAULT
  }
}
