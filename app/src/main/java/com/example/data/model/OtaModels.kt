package com.example.data.model

enum class PackageType(val wireValue: String, val badgeLabel: String) {
  INCREMENTAL("incremental", "INCREMENTAL OTA"),
  FULL("full", "FULL ROM");

  companion object {
    fun fromWire(value: String?): PackageType =
      entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: FULL
  }
}

enum class ReleaseChannel(val wireValue: String, val label: String) {
  CANARY("canary", "Canary"),
  BETA("beta", "Beta"),
  STAGED("staged", "Early Access"),
  STABLE("stable", "Stable"),
  CB("cb", "CB"),
  HOTFIX("hotfix", "Hotfix");

  companion object {
    /** Channels exposed strictly in Developer & Admin controls. */
    val ADMIN_CHANNELS: List<ReleaseChannel> = listOf(STABLE, STAGED, BETA, CB)

    /** Quick Stage filter channels for Admin views (Stage = Stable / Beta). */
    val STAGE_FILTER_CHANNELS: List<ReleaseChannel> = listOf(STABLE, BETA)

    fun fromWire(value: String?): ReleaseChannel {
      val v = value?.trim()?.lowercase()?.replace('-', '_')
      return when (v) {
        "alpha" -> CANARY
        "early_access", "earlyaccess" -> STAGED
        "closed_beta", "closedbeta" -> BETA
        else -> entries.firstOrNull { it.wireValue == v } ?: STABLE
      }
    }
  }
}

enum class BuildType(val wireValue: String) {
  USER("user"),
  USERDEBUG("userdebug");

  companion object {
    fun fromWire(value: String?): BuildType =
      entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: USER
  }
}

enum class ScheduleMode(val wireValue: String, val label: String) {
  IMMEDIATE("immediate", "Immediate"),
  SCHEDULED("scheduled", "Scheduled");

  companion object {
    fun fromWire(value: String?): ScheduleMode =
      entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: IMMEDIATE
  }
}

enum class ReleaseStatus(val wireValue: String, val label: String) {
  DRAFT("draft", "Draft"),
  SCHEDULED("scheduled", "Scheduled"),
  ACTIVE("active", "Active"),
  PAUSED("paused", "Paused"),
  HALTED("halted", "Halted"),
  ROLLED_BACK("rolled_back", "Rolled Back"),
  EOL("eol", "EOL"),
  SUPERSEDED("superseded", "Superseded");

  val isPublished: Boolean
    get() = this == ACTIVE

  companion object {
    fun fromWire(value: String?): ReleaseStatus {
      val normalized = value?.trim()?.lowercase()
      if (normalized == "published") return ACTIVE
      return entries.firstOrNull { it.wireValue.equals(normalized, ignoreCase = true) } ?: ACTIVE
    }
  }
}

enum class BootloaderRequirement(val wireValue: String, val label: String) {
  ANY("any", "Any"),
  LOCKED("locked", "Locked Only"),
  UNLOCKED("unlocked", "Unlocked Only");

  companion object {
    fun fromWire(value: String?): BootloaderRequirement =
      entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: ANY
  }
}

enum class NetworkPolicy(val wireValue: String, val label: String) {
  WIFI_ONLY("wifi_only", "Wi-Fi Only"),
  WIFI_AND_CELLULAR("wifi_and_cellular", "Wi-Fi + Mobile Data");

  companion object {
    fun fromWire(value: String?): NetworkPolicy =
      entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) }
        ?: WIFI_AND_CELLULAR
  }
}

data class RolloutSlab(
  val startPercent: Int = 0,
  val endPercent: Int = 100,
) {
  fun containsBucket(bucket: Int): Boolean {
    val clampedBucket = bucket.coerceIn(0, 99)
    val start = startPercent.coerceIn(0, 100)
    val end = endPercent.coerceIn(0, 100)
    if (end <= start) return false
    return clampedBucket in start until end
  }

  fun formattedWindow(): String = "${startPercent.coerceIn(0, 100)}–${endPercent.coerceIn(0, 100)}%"

  fun nextPromotedSlab(): RolloutSlab =
    when {
      endPercent <= 5 -> WAVE_1_5_25
      endPercent <= 25 -> WAVE_2_25_50
      endPercent <= 50 -> WAVE_3_50_100
      else -> FULL_0_100
    }

  companion object {
    val CANARY_0_5 = RolloutSlab(0, 5)
    val WAVE_1_5_25 = RolloutSlab(5, 25)
    val WAVE_2_25_50 = RolloutSlab(25, 50)
    val WAVE_3_50_100 = RolloutSlab(50, 100)
    val FULL_0_100 = RolloutSlab(0, 100)

    val PRESETS =
      listOf(
        "Canary 0–5%" to CANARY_0_5,
        "Wave 1 (5–25%)" to WAVE_1_5_25,
        "Wave 2 (25–50%)" to WAVE_2_25_50,
        "Wave 3 (50–100%)" to WAVE_3_50_100,
        "Full 0–100%" to FULL_0_100,
      )
  }
}

enum class PromotionPipelineMode(
  val wireValue: String,
  val label: String,
  val shortLabel: String,
  val description: String,
) {
  FULL_THREE_TRACK(
    wireValue = "full_three_track",
    label = "Beta → Early Access → Stable",
    shortLabel = "All 3 Tracks",
    description = "One release graduates from Closed Beta to Early Access, then auto-expands across Stable waves.",
  ),
  EA_TO_STABLE(
    wireValue = "ea_to_stable",
    label = "Early Access → Stable",
    shortLabel = "EA → Stable",
    description = "Start on Early Access, then promote automatically into Stable rollout waves.",
  ),
  BETA_TO_STABLE(
    wireValue = "beta_to_stable",
    label = "Beta → Stable",
    shortLabel = "Beta → Stable",
    description = "Short Closed Beta canary, then direct promotion to Stable waves.",
  ),
  DIRECT_STABLE(
    wireValue = "direct_stable",
    label = "Direct to Stable",
    shortLabel = "Direct Stable",
    description = "Skip pre-release tracks and auto-expand straight through Stable waves to 100%.",
  ),
  CUSTOM(
    wireValue = "custom",
    label = "Custom Schedule",
    shortLabel = "Custom",
    description = "Define exact track order, rollout batch windows, and wait times per step.",
  );

  companion object {
    fun fromWire(value: String?): PromotionPipelineMode =
      entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: FULL_THREE_TRACK
  }
}

data class PromotionStageStep(
  val id: String,
  val channel: ReleaseChannel,
  val slab: RolloutSlab,
  val offsetHours: Int = 0,
  val activateAtIso: String = "",
  val label: String = "",
) {
  fun displayLabel(): String =
    label.ifBlank { "${channel.label} ${slab.formattedWindow()}" }
}

data class PromotionPipeline(
  val enabled: Boolean = false,
  val mode: PromotionPipelineMode = PromotionPipelineMode.FULL_THREE_TRACK,
  val startAtIso: String = "",
  val autoAdvanceByTime: Boolean = true,
  val requireHealthGate: Boolean = true,
  val steps: List<PromotionStageStep> = emptyList(),
)

data class ChangelogSections(
  val security: String = "",
  val system: String = "",
  val ui: String = "",
  val camera: String = "",
  val performance: String = "",
  val bugFixes: String = "",
  val regionalNotes: Map<String, String> = emptyMap(),
) {
  fun hasStructuredEntries(): Boolean =
    listOf(security, system, ui, camera, performance, bugFixes).any { it.isNotBlank() } ||
      regionalNotes.isNotEmpty()

  fun nonEmptyCategories(region: String): List<Pair<String, String>> = buildList {
    if (security.isNotBlank()) add("Security" to security)
    if (system.isNotBlank()) add("System" to system)
    if (ui.isNotBlank()) add("UI & Experience" to ui)
    if (camera.isNotBlank()) add("Camera" to camera)
    if (performance.isNotBlank()) add("Performance" to performance)
    if (bugFixes.isNotBlank()) add("Bug Fixes" to bugFixes)
    val regional = regionalNotes[region.lowercase()] ?: regionalNotes[region]
    if (!regional.isNullOrBlank()) add("Regional (${region.uppercase()})" to regional)
  }
}

data class OtaRelease(
  val releaseId: String,
  val buildId: String = "",
  val device: String,
  val region: String,
  val channel: ReleaseChannel = ReleaseChannel.STABLE,
  val fromIncremental: String,
  val toIncremental: String,
  val packageType: PackageType,
  val androidVersion: String = "15",
  val securityPatch: String = "2026-12-05",
  val romVersion: String = "NextOS 1.0",
  val buildType: BuildType = BuildType.USER,
  val rolloutSlab: RolloutSlab = RolloutSlab(),
  val scheduleMode: ScheduleMode = ScheduleMode.IMMEDIATE,
  val publishAt: String = "",
  val expiresAt: String = "",
  val status: ReleaseStatus = ReleaseStatus.ACTIVE,
  val minRequiredIncremental: String = "",
  val forceFullRom: Boolean = false,
  // Enterprise OEM Targeting & Compatibility Rules
  val targetAndroidVersions: List<String> = emptyList(),
  val minOsVersion: String = "",
  val maxOsVersion: String = "",
  val carrierSku: String = "",
  val regionLock: String = "",
  val hardwareRevision: String = "",
  val nvId: String = "",
  val bootloaderStatus: BootloaderRequirement = BootloaderRequirement.ANY,
  val batteryMinPercent: Int = 30,
  val networkPolicy: NetworkPolicy = NetworkPolicy.WIFI_AND_CELLULAR,
  val mandatoryUpdate: Boolean = false,
  // Global Kill-Switch
  val halted: Boolean = false,
  val haltReason: String = "",
  // Artifact Metadata
  val url: String,
  val sizeBytes: Long,
  val sha256: String,
  val md5: String = "",
  val gpgSignature: String = "",
  val mirrorUrls: List<String> = emptyList(),
  val changelog: String = "",
  val changelogSections: ChangelogSections = ChangelogSections(),
  // Single-release automated multi-track & batch promotion pipeline
  val promotionPipeline: PromotionPipeline? = null,
)

data class DeviceQueryContext(
  val currentOsVersion: String = "",
  val carrierSku: String = "",
  val hardwareRevision: String = "",
  val nvId: String = "",
  val isBootloaderLocked: Boolean? = null,
  val batteryPercent: Int? = null,
  val isWifiConnected: Boolean? = null,
)

enum class UpgradePolicyTier(
  val wireValue: String,
  val label: String,
  val defaultCadenceDays: Int,
  val defaultSoakDays: Int,
) {
  MONTHLY_30("monthly_30", "Monthly (30d)", 30, 2),
  BIMONTHLY_60("bimonthly_60", "Bi-Monthly (60d)", 60, 3),
  QUARTERLY_90("quarterly_90", "Quarterly (90d)", 90, 4),
  CUSTOM("custom", "Custom", 45, 2);

  companion object {
    fun fromWire(value: String?): UpgradePolicyTier =
      entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: MONTHLY_30
  }
}

data class DeviceRegistryEntry(
  val codename: String,
  val displayName: String,
  val soc: String = "Snapdragon 7s Gen 3",
  val partitionNotes: String = "A/B Virtual",
  val dynamicPartitions: Boolean = true,
  val buildTags: String = "release-keys",
  val defaultRomProps: String = "",
  val defaultFallbackToFull: Boolean = true,
  val aliases: List<String> = emptyList(),
  val defaultCarrierSku: String = "",
  val defaultHardwareRevision: String = "",
  val defaultNvId: String = "",
  val defaultBootloaderStatus: BootloaderRequirement = BootloaderRequirement.ANY,
  val policyTier: UpgradePolicyTier = UpgradePolicyTier.MONTHLY_30,
  val cadenceDays: Int = 30,
  val majorOsSupportCount: Int = 3,
  val securitySupportYears: Int = 4,
  val eolDate: String = "",
  val soakDaysPerWave: Int = 2,
  val closedBetaLeadDays: Int = 21,
  val earlyAccessLeadDays: Int = 10,
  val buildPrepLeadDays: Int = 14,
)

data class RegionRegistryEntry(
  val code: String,
  val carrierTag: String = "Open Market",
  val notes: String = "",
  val buildPropOverrides: String = "",
  val isActive: Boolean = true,
  val releaseOffsetDays: Int = 0,
  val requiresCarrierCert: Boolean = false,
  val certBufferDays: Int = 0,
)

data class GitHubConfig(
  val owner: String = "aara3936",
  val repo: String = "ROMsNquery",
  val branch: String = "main",
  val dataRoot: String = "releases",
) {
  fun manifestPath(device: String, region: String): String {
    val cleanRoot = dataRoot.trim().trim('/')
    val cleanDevice = device.trim().lowercase()
    val cleanRegion = region.trim().lowercase()
    return if (cleanRoot.isEmpty()) "$cleanDevice/$cleanRegion.json"
    else "$cleanRoot/$cleanDevice/$cleanRegion.json"
  }

  fun userDownloadsPath(device: String, region: String): String {
    val cleanRoot = dataRoot.trim().trim('/')
    val cleanDevice = device.trim().lowercase()
    val cleanRegion = region.trim().lowercase()
    return if (cleanRoot.isEmpty()) "downloads/$cleanDevice/$cleanRegion.json"
    else "$cleanRoot/downloads/$cleanDevice/$cleanRegion.json"
  }

  fun registryPath(): String {
    val cleanRoot = dataRoot.trim().trim('/')
    return if (cleanRoot.isEmpty()) "registry.json" else "$cleanRoot/registry.json"
  }

  fun applicationsPath(): String {
    val cleanRoot = dataRoot.trim().trim('/')
    return if (cleanRoot.isEmpty()) "applications.json" else "$cleanRoot/applications.json"
  }

  fun rawUrl(device: String, region: String): String {
    val cleanOwner = owner.trim()
    val cleanRepo = repo.trim()
    val cleanBranch = branch.trim().ifEmpty { "main" }
    return "https://raw.githubusercontent.com/$cleanOwner/$cleanRepo/$cleanBranch/${manifestPath(device, region)}"
  }

  fun rawUserDownloadsUrl(device: String, region: String): String {
    val cleanOwner = owner.trim()
    val cleanRepo = repo.trim()
    val cleanBranch = branch.trim().ifEmpty { "main" }
    return "https://raw.githubusercontent.com/$cleanOwner/$cleanRepo/$cleanBranch/${userDownloadsPath(device, region)}"
  }

  fun rawRegistryUrl(): String {
    val cleanOwner = owner.trim()
    val cleanRepo = repo.trim()
    val cleanBranch = branch.trim().ifEmpty { "main" }
    return "https://raw.githubusercontent.com/$cleanOwner/$cleanRepo/$cleanBranch/${registryPath()}"
  }

  fun isDirectRepoWriteAllowed(targetPath: String): Boolean {
    val normalized = targetPath.trim().trimStart('/').replace('\\', '/')
    if (normalized.isEmpty() || normalized.contains("..")) return false
    val lower = normalized.lowercase()
    if (lower == ".github" || lower.startsWith(".github/") || lower.contains("/.github/")) {
      return false
    }
    val cleanRoot = dataRoot.trim().trim('/')
    if (cleanRoot.isEmpty()) return true
    return normalized == cleanRoot || normalized.startsWith("$cleanRoot/")
  }

  fun isValidRepoConfig(): Boolean =
    owner.isNotBlank() && repo.isNotBlank() && branch.isNotBlank()
}

object DefaultRegistrySeeds {
  val devices: List<DeviceRegistryEntry> = emptyList()

  val regionCodes =
    listOf(
      "in", "eu", "id", "tr", "ru", "global", "mea", "tw", "kr", "jp", "br", "mx", "ph", "th", "vn", "pk",
    )

  val regions =
    regionCodes.map { code ->
      val carrier =
        when (code) {
          "in" -> "IN-OPEN"
          "eu" -> "EEA-GDPR"
          "id" -> "ID-TKDN"
          "tr" -> "TR-BTK"
          "ru" -> "RU-EAC"
          "global" -> "ROW-GLOBAL"
          "mea" -> "MEA-DUAL"
          "tw" -> "TW-NCC"
          "kr" -> "KR-KCC"
          "jp" -> "JP-FELICA"
          "br" -> "BR-ANATEL"
          "mx" -> "MX-IFT"
          "ph" -> "PH-NTC"
          "th" -> "TH-NBTC"
          "vn" -> "VN-MIC"
          "pk" -> "PK-PTA"
          else -> code.uppercase()
        }
      RegionRegistryEntry(code = code, carrierTag = carrier, isActive = true)
    }
}

data class RepoTreeScanResult(
  val scannedBranch: String,
  val totalManifestFiles: Int,
  val discoveredDevices: List<String>,
  val deviceRegionsMap: Map<String, List<String>>,
  val unlistedDevices: List<String>,
  val orphanManifests: List<String>,
  val registryDevicesCount: Int,
)

data class GitHubReleaseAssetInfo(
  val id: Long,
  val name: String,
  val sizeBytes: Long,
  val downloadUrl: String,
  val contentType: String = "",
  val updatedAt: String = "",
  val downloadCount: Long = 0L,
)

data class GitHubReleaseSummary(
  val id: Long,
  val tagName: String,
  val name: String,
  val body: String = "",
  val htmlUrl: String = "",
  val uploadUrl: String = "",
  val draft: Boolean = false,
  val prerelease: Boolean = false,
  val createdAt: String = "",
  val publishedAt: String = "",
  val assets: List<GitHubReleaseAssetInfo> = emptyList(),
)

data class AppSelfUpdateInfo(
  val currentVersionName: String,
  val currentVersionCode: Long,
  val remoteTagName: String,
  val remoteTitle: String,
  val releaseNotes: String,
  val releaseHtmlUrl: String,
  val apkDownloadUrl: String,
  val apkFileName: String,
  val apkSizeBytes: Long,
  val publishedAt: String,
  val hasNewerBuild: Boolean,
  val statusSummary: String,
)

data class LocalPackageFileInfo(
  val fileName: String,
  val absolutePath: String,
  val sizeBytes: Long,
  val lastModifiedMillis: Long,
  val isPartial: Boolean,
  val hasMetaSidecar: Boolean,
  val isZip: Boolean,
)

data class ShareableOtaConfig(
  val owner: String,
  val repo: String,
  val branch: String,
  val dataRoot: String,
  val device: String,
  val region: String,
  val channel: String? = null,
)

data class RolloutTelemetrySettings(
  val optInEnabled: Boolean = false,
  val webhookUrl: String = "",
)

data class RolloutTelemetryStats(
  val downloadsSucceeded: Int = 0,
  val downloadsFailed: Int = 0,
  val shaMismatches: Int = 0,
  val webhookEventsSent: Int = 0,
  val lastEventSummary: String = "",
)

data class AtomicFileWrite(
  val path: String,
  val utf8Content: String,
)

data class GitHubCommitBatchResult(
  val commitSha: String,
  val commitUrl: String,
  val filesCommitted: Int,
  val usedAtomicTreeApi: Boolean,
  val message: String,
  val fileBlobShas: Map<String, String> = emptyMap(),
)

data class RemoteDigestProbeResult(
  val sizeBytes: Long,
  val sha256: String,
  val usedSidecar: Boolean,
)

data class UserDownloadPackage(
  val releaseId: String,
  val title: String = "",
  val device: String,
  val region: String,
  val packageType: PackageType,
  val fromIncremental: String,
  val toIncremental: String,
  val buildId: String = "",
  val romVersion: String = "",
  val androidVersion: String = "15",
  val securityPatch: String = "",
  val channel: ReleaseChannel = ReleaseChannel.STABLE,
  val fileName: String,
  val downloadUrl: String,
  val mirrors: List<String> = emptyList(),
  val sizeBytes: Long,
  val sha256: String,
  val md5: String = "",
  val gpgSignature: String = "",
  val changelog: String = "",
  val changelogSections: ChangelogSections = ChangelogSections(),
  val mandatoryUpdate: Boolean = false,
  val rolloutWindow: String = "0–100%",
  val networkPolicy: NetworkPolicy = NetworkPolicy.WIFI_AND_CELLULAR,
  val batteryMinPercent: Int = 30,
  val minRequiredIncremental: String = "",
  val forceFullRom: Boolean = false,
  val publishAt: String = "",
  val expiresAt: String = "",
  val targetAndroidVersions: List<String> = emptyList(),
  val minOsVersion: String = "",
  val maxOsVersion: String = "",
  val carrierSku: String = "",
  val regionLock: String = "",
  val hardwareRevision: String = "",
  val nvId: String = "",
  val bootloaderStatus: BootloaderRequirement = BootloaderRequirement.ANY,
  val available: Boolean = true,
) {
  fun toOtaRelease(): OtaRelease {
    val parsedSlab = parseRolloutWindow(rolloutWindow)
    return OtaRelease(
      releaseId = releaseId,
      buildId = buildId,
      device = device,
      region = region,
      channel = channel,
      fromIncremental = fromIncremental,
      toIncremental = toIncremental,
      packageType = packageType,
      androidVersion = androidVersion,
      securityPatch = securityPatch,
      romVersion = romVersion,
      rolloutSlab = parsedSlab,
      publishAt = publishAt,
      expiresAt = expiresAt,
      minRequiredIncremental = minRequiredIncremental,
      forceFullRom = forceFullRom,
      targetAndroidVersions = targetAndroidVersions,
      minOsVersion = minOsVersion,
      maxOsVersion = maxOsVersion,
      carrierSku = carrierSku,
      regionLock = regionLock,
      hardwareRevision = hardwareRevision,
      nvId = nvId,
      bootloaderStatus = bootloaderStatus,
      batteryMinPercent = batteryMinPercent,
      networkPolicy = networkPolicy,
      mandatoryUpdate = mandatoryUpdate,
      status = ReleaseStatus.ACTIVE,
      halted = false,
      url = downloadUrl,
      sizeBytes = sizeBytes,
      sha256 = sha256,
      md5 = md5,
      gpgSignature = gpgSignature,
      mirrorUrls = mirrors,
      changelog = changelog,
      changelogSections = changelogSections,
    )
  }

  private fun parseRolloutWindow(raw: String): RolloutSlab {
    val nums = Regex("\\d+").findAll(raw).mapNotNull { it.value.toIntOrNull() }.toList()
    if (nums.size < 2) return RolloutSlab.FULL_0_100
    val start = nums[0].coerceIn(0, 100)
    val end = nums[1].coerceIn(start, 100)
    return RolloutSlab(startPercent = start, endPercent = end)
  }
}

data class UserDownloadFeed(
  val schema: String = USER_DOWNLOAD_SCHEMA_V1,
  val device: String,
  val region: String,
  val updatedAt: String = "",
  val packages: List<UserDownloadPackage> = emptyList(),
) {
  companion object {
    const val USER_DOWNLOAD_SCHEMA_V1 = "nextos.user_downloads.v1"
  }
}

enum class BetaApplicationStatus(val wireValue: String, val label: String) {
  PENDING("pending", "Pending"),
  APPROVED("approved", "Approved"),
  DECLINED("declined", "Rejected"),
  REVOKED("revoked", "Revoked");

  companion object {
    fun fromWire(value: String?): BetaApplicationStatus =
      when (value?.trim()?.lowercase()) {
        "rejected", "declined" -> DECLINED
        "revoked" -> REVOKED
        "approved" -> APPROVED
        else -> PENDING
      }
  }
}

enum class TrackGateStatus(val wireValue: String, val label: String) {
  LOCKED("locked", "Locked"),
  OPEN("open", "Open"),
  PENDING_APPROVAL("pending_approval", "Pending Approval"),
  ACTIVE("active", "Active"),
  UNPUBLISHED("unpublished", "Unpublished"),
}

data class BetaApplication(
  val applicationId: String,
  val applicantName: String,
  val applicantEmail: String,
  val device: String,
  val region: String,
  val track: ReleaseChannel = ReleaseChannel.BETA,
  val currentBuild: String = "",
  val note: String = "",
  val status: BetaApplicationStatus = BetaApplicationStatus.PENDING,
  val submittedAt: String = "",
  val reviewedAt: String = "",
  val reviewNote: String = "",
  val userHandle: String = "",
  val consentAccepted: Boolean = true,
)

data class TrackControlState(
  val device: String,
  val region: String,
  val earlyAccessEnabled: Boolean = true,
  val earlyAccessPublished: Boolean = false,
  val earlyAccessLocked: Boolean = false,
  val earlyAccessReleaseId: String = "",
  val closedBetaEnabled: Boolean = true,
  val closedBetaPublished: Boolean = false,
  val closedBetaLocked: Boolean = true,
  val closedBetaOpenMode: Boolean = false,
  val acceptingApplications: Boolean = true,
  val closedBetaReleaseId: String = "",
  val closedBetaAllowlist: List<String> = emptyList(),
  val updatedAt: String = "",
) {
  fun key(): String = "${device.trim().lowercase()}/${region.trim().lowercase()}"

  fun normalizedAllowlist(): Set<String> =
    closedBetaAllowlist.map { it.trim().lowercase().removePrefix("@") }.filter { it.isNotBlank() }.toSet()
}

enum class DeletedEntityType(val wireValue: String, val label: String) {
  DEVICE("device", "Device"),
  MANIFEST("manifest", "File / Manifest"),
  LOCAL_FILE("local_file", "Local File"),
  APPLICATION("application", "Beta Application"),
  REGION("region", "Region");

  companion object {
    fun fromWire(value: String?): DeletedEntityType =
      entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: MANIFEST
  }
}

data class TombstoneRecord(
  val id: String,
  val entityType: DeletedEntityType,
  val label: String,
  val deletedAt: String = "",
  val syncedToRepo: Boolean = false,
) {
  fun normalizedId(): String = id.trim().lowercase()
}

data class BetaCustomField(
  val id: String,
  val label: String,
  val placeholder: String = "",
  val required: Boolean = false,
)

data class BetaFormSchema(
  val title: String = "Closed Beta Application",
  val subtitle: String = "Complete this short form to request Closed Beta access.",
  val requireDevice: Boolean = true,
  val requireRegion: Boolean = true,
  val showCurrentBuild: Boolean = true,
  val requireCurrentBuild: Boolean = false,
  val showName: Boolean = true,
  val requireName: Boolean = true,
  val showContact: Boolean = true,
  val requireContact: Boolean = true,
  val contactLabel: String = "Email or Tester Handle (Optional if either provided)",
  val showNote: Boolean = true,
  val requireNote: Boolean = false,
  val noteLabel: String = "Optional Note",
  val consentText: String = "I understand Closed Beta software is pre-release and downloads follow track access rules.",
  val requireConsent: Boolean = true,
  val allowedRegionsCsv: String = "",
  val eligibilityRulesNote: String = "",
  val customFields: List<BetaCustomField> = emptyList(),
  val updatedAt: String = "",
)

data class AccessControlBundle(
  val applications: List<BetaApplication> = emptyList(),
  val trackControls: List<TrackControlState> = emptyList(),
  val deletedIds: Set<String> = emptySet(),
  val tombstones: List<TombstoneRecord> = emptyList(),
  val betaFormSchema: BetaFormSchema = BetaFormSchema(),
  val updatedAt: String = "",
)
