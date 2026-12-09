package com.example.data.model

enum class PackageType(val wireValue: String, val badgeLabel: String) {
  INCREMENTAL("incremental", "INCREMENTAL"),
  FULL("full", "FULL ROM");

  companion object {
    fun fromWire(value: String?): PackageType =
      entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: FULL
  }
}

enum class ReleaseChannel(val wireValue: String, val label: String) {
  ALPHA("alpha", "Alpha"),
  BETA("beta", "Beta"),
  STAGED("staged", "Staged"),
  STABLE("stable", "Stable"),
  HOTFIX("hotfix", "Hotfix");

  companion object {
    fun fromWire(value: String?): ReleaseChannel =
      entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: STABLE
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
  SUPERSEDED("superseded", "Superseded");

  companion object {
    fun fromWire(value: String?): ReleaseStatus =
      entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: ACTIVE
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

  companion object {
    val CANARY_5 = RolloutSlab(0, 5)
    val WAVE_1_25 = RolloutSlab(0, 25)
    val WAVE_2_50 = RolloutSlab(0, 50)
    val FULL_100 = RolloutSlab(0, 100)

    val PRESETS =
      listOf(
        "Canary 5%" to CANARY_5,
        "Wave 1 (25%)" to WAVE_1_25,
        "Wave 2 (50%)" to WAVE_2_50,
        "Full 100%" to FULL_100,
      )
  }
}

data class OtaRelease(
  val releaseId: String,
  val device: String,
  val region: String,
  val channel: ReleaseChannel = ReleaseChannel.STABLE,
  val fromIncremental: String,
  val toIncremental: String,
  val packageType: PackageType,
  val rolloutSlab: RolloutSlab = RolloutSlab(),
  val scheduleMode: ScheduleMode = ScheduleMode.IMMEDIATE,
  val publishAt: String = "",
  val expiresAt: String = "",
  val status: ReleaseStatus = ReleaseStatus.ACTIVE,
  val url: String,
  val sizeBytes: Long,
  val sha256: String,
  val mirrorUrls: List<String> = emptyList(),
  val changelog: String = "",
)

data class DeviceRegistryEntry(
  val codename: String,
  val displayName: String,
  val partitionNotes: String = "A/B Dynamic • VAB",
  val buildTags: String = "release-keys",
  val defaultFallbackToFull: Boolean = true,
)

data class RegionRegistryEntry(
  val code: String,
  val carrierTag: String = "Open Market",
  val notes: String = "",
  val isActive: Boolean = true,
)

data class GitHubConfig(
  val owner: String = "",
  val repo: String = "",
  val branch: String = "main",
  val dataRoot: String = "ota-data",
) {
  fun manifestPath(device: String, region: String): String {
    val cleanRoot = dataRoot.trim().trim('/')
    val cleanDevice = device.trim().lowercase()
    val cleanRegion = region.trim().lowercase()
    return if (cleanRoot.isEmpty()) "$cleanDevice/$cleanRegion.json"
    else "$cleanRoot/$cleanDevice/$cleanRegion.json"
  }

  fun rawUrl(device: String, region: String): String {
    val cleanOwner = owner.trim()
    val cleanRepo = repo.trim()
    val cleanBranch = branch.trim().ifEmpty { "main" }
    return "https://raw.githubusercontent.com/$cleanOwner/$cleanRepo/$cleanBranch/${manifestPath(device, region)}"
  }

  fun isValidRepoConfig(): Boolean =
    owner.isNotBlank() && repo.isNotBlank() && branch.isNotBlank()
}

object DefaultRegistrySeeds {
  val devices =
    listOf(
      DeviceRegistryEntry(
        codename = "serenity",
        displayName = "Serenity 5G",
        partitionNotes = "A/B Virtual • init_boot",
        buildTags = "release-keys",
        defaultFallbackToFull = true,
      ),
      DeviceRegistryEntry(
        codename = "aurora",
        displayName = "Aurora Pro",
        partitionNotes = "A/B Dynamic • Retrofit",
        buildTags = "release-keys",
        defaultFallbackToFull = true,
      ),
      DeviceRegistryEntry(
        codename = "phoenix",
        displayName = "Phoenix Ultra",
        partitionNotes = "A/B Virtual • vendor_boot",
        buildTags = "release-keys",
        defaultFallbackToFull = true,
      ),
      DeviceRegistryEntry(
        codename = "vortex",
        displayName = "Vortex Fold",
        partitionNotes = "A/B Dynamic • Dual-Slot",
        buildTags = "release-keys",
        defaultFallbackToFull = true,
      ),
      DeviceRegistryEntry(
        codename = "obsidian",
        displayName = "Obsidian Lite",
        partitionNotes = "A-Only • Legacy Recovery",
        buildTags = "release-keys",
        defaultFallbackToFull = false,
      ),
    )

  val regionCodes =
    listOf("in", "eu", "id", "tr", "ru", "global", "mea", "tw", "kr", "jp", "br", "mx", "ph")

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
          else -> code.uppercase()
        }
      RegionRegistryEntry(code = code, carrierTag = carrier, isActive = true)
    }
}
