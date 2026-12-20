package com.example.domain

import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.OtaRelease
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.model.ScheduleMode
import com.example.util.Formatters
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure status filters for Update Queries. Stage/Channel (Stable, Staged, Beta, CB)
 * lives in its own single row so there are never duplicate boxes.
 */
enum class UpdateQueryPreset(val label: String) {
  ALL("All Updates"),
  DOWNLOAD_READY("Ready"),
  BLOCKED_OR_HALTED("Blocked / Stopped"),
  NEEDS_ATTENTION("Needs Check"),
  MISSING_DETAILS("Missing Link / Check"),
}

enum class UpdateQuerySort(val label: String) {
  NEWEST_BUILD("Newest Build"),
  DEVICE_AZ("Phone A–Z"),
  LARGEST_FIRST("Largest File"),
  ISSUES_FIRST("Problems First"),
  ROLLOUT_HIGH("Highest Rollout %"),
}

data class UpdateQueryFilter(
  val searchText: String = "",
  val preset: UpdateQueryPreset = UpdateQueryPreset.ALL,
  val deviceFilter: String = "ALL",
  val regionFilter: String = "ALL",
  val adminChannelFilter: ReleaseChannel? = null,
  val sortBy: UpdateQuerySort = UpdateQuerySort.NEWEST_BUILD,
)

data class RegionCoverageRow(
  val deviceCodename: String,
  val regionCode: String,
  val statusLabel: String,
  val isReady: Boolean,
  val releaseCount: Int,
  val blockedCount: Int,
  val detail: String,
)

data class DeviceHealthSummary(
  val deviceCodename: String,
  val displayName: String,
  val totalReleases: Int,
  val readyCount: Int,
  val blockedCount: Int,
  val coveredRegions: Int,
  val totalActiveRegions: Int,
)

data class ReleaseCheckItem(
  val label: String,
  val ok: Boolean,
  val detail: String,
)

data class DuplicateConflict(
  val title: String,
  val detail: String,
  val releases: List<OtaRelease>,
)

data class ReadinessReport(
  val scorePercent: Int,
  val totalReleases: Int,
  val readyCount: Int,
  val haltedOrBlockedCount: Int,
  val scheduledCount: Int,
  val pausedCount: Int,
  val missingOrInvalidCount: Int,
  val coveredRegions: Int,
  val totalActiveRegions: Int,
  val insights: List<String>,
)

enum class ScheduleWatchCategory(val label: String) {
  SCHEDULED("Opening Soon"),
  EXPIRING_SOON("Ending Within 7 Days"),
  EXPIRED("Ended"),
}

data class ScheduleWatchItem(
  val release: OtaRelease,
  val category: ScheduleWatchCategory,
  val dateIso: String,
  val note: String,
)

enum class BulkAdminAction(val label: String) {
  PAUSE_ACTIVE("Pause Active"),
  RESUME_VERIFIED("Resume Safe"),
  PROMOTE_NEXT_WAVE("Next Group (+25%)"),
  ROLLOUT_100("Open to 100%"),
}

data class BulkActionResult(
  val updatedReleases: List<OtaRelease>,
  val appliedCount: Int,
  val skippedCount: Int,
  val blockedIds: List<String>,
  val summary: String,
)

data class SessionActivityEntry(
  val id: String,
  val timestampLabel: String,
  val action: String,
  val detail: String,
  val isWarning: Boolean = false,
)

data class LocalReleaseSnapshot(
  val id: String,
  val timestampLabel: String,
  val label: String,
  val manifestsJsonByPath: Map<String, String>,
)

object OtaAdminOperations {

  fun filterReleasesForQuery(
    releases: List<OtaRelease>,
    filter: UpdateQueryFilter,
  ): List<OtaRelease> {
    val q = filter.searchText.trim().lowercase()
    val filtered =
      releases.filter { rel ->
        if (filter.deviceFilter != "ALL" &&
            !rel.device.equals(filter.deviceFilter, ignoreCase = true)) {
          return@filter false
        }
        if (filter.regionFilter != "ALL" &&
            !rel.region.equals(filter.regionFilter, ignoreCase = true)) {
          return@filter false
        }
        if (filter.adminChannelFilter != null && rel.channel != filter.adminChannelFilter) {
          return@filter false
        }

        val integrity = OtaIntegrityGuard.validateReleaseForUserDownload(rel)
        val hasMissingDetails =
          rel.url.isBlank() ||
            !Formatters.isValidHttpsUrl(rel.url) ||
            rel.sizeBytes <= 0L ||
            !Formatters.isValidSha256(rel.sha256) ||
            Formatters.isEmptyFileSha256(rel.sha256)

        val presetMatches =
          when (filter.preset) {
            UpdateQueryPreset.ALL -> true
            UpdateQueryPreset.DOWNLOAD_READY -> integrity is IntegrityCheckResult.Valid
            UpdateQueryPreset.BLOCKED_OR_HALTED ->
              rel.halted ||
                rel.status == ReleaseStatus.HALTED ||
                integrity is IntegrityCheckResult.Blocked
            UpdateQueryPreset.NEEDS_ATTENTION ->
              rel.status == ReleaseStatus.PAUSED ||
                rel.status == ReleaseStatus.DRAFT ||
                rel.status == ReleaseStatus.SCHEDULED ||
                integrity is IntegrityCheckResult.Blocked
            UpdateQueryPreset.MISSING_DETAILS -> hasMissingDetails
          }
        if (!presetMatches) return@filter false

        if (q.isEmpty()) return@filter true
        listOf(
          rel.releaseId,
          rel.buildId,
          rel.device,
          rel.region,
          rel.romVersion,
          rel.fromIncremental,
          rel.toIncremental,
          rel.channel.label,
          rel.status.label,
          rel.changelog,
          rel.haltReason,
          rel.url,
        ).any { it.contains(q, ignoreCase = true) }
      }

    return when (filter.sortBy) {
      UpdateQuerySort.NEWEST_BUILD ->
        filtered.sortedWith(
          compareByDescending<OtaRelease> { it.toIncremental.toIntOrNull() ?: -1 }
            .thenBy { it.device.lowercase() }
            .thenBy { it.region.lowercase() }
        )
      UpdateQuerySort.DEVICE_AZ ->
        filtered.sortedWith(
          compareBy<OtaRelease> { it.device.lowercase() }
            .thenBy { it.region.lowercase() }
            .thenByDescending { it.toIncremental.toIntOrNull() ?: -1 }
        )
      UpdateQuerySort.LARGEST_FIRST ->
        filtered.sortedByDescending { it.sizeBytes }
      UpdateQuerySort.ISSUES_FIRST ->
        filtered.sortedWith(
          compareBy<OtaRelease> {
            if (OtaIntegrityGuard.validateReleaseForUserDownload(it) is IntegrityCheckResult.Blocked) 0 else 1
          }.thenBy { it.device.lowercase() }
        )
      UpdateQuerySort.ROLLOUT_HIGH ->
        filtered.sortedByDescending { it.rolloutSlab.endPercent - it.rolloutSlab.startPercent }
    }
  }

  fun diagnoseReleaseChecklist(release: OtaRelease): List<ReleaseCheckItem> =
    listOf(
      ReleaseCheckItem(
        label = "Safe HTTPS link",
        ok = release.url.isNotBlank() && Formatters.isValidHttpsUrl(release.url),
        detail =
          when {
            release.url.isBlank() -> "No download link yet"
            !Formatters.isValidHttpsUrl(release.url) -> "Link must start with https://"
            else -> "Link format looks good"
          },
      ),
      ReleaseCheckItem(
        label = "Real file size",
        ok = release.sizeBytes > 0L,
        detail =
          if (release.sizeBytes > 0L) Formatters.formatBytes(release.sizeBytes)
          else "File size is missing (0 bytes)",
      ),
      ReleaseCheckItem(
        label = "File check (SHA-256)",
        ok = Formatters.isValidSha256(release.sha256) && !Formatters.isEmptyFileSha256(release.sha256),
        detail =
          when {
            release.sha256.isBlank() -> "Missing fingerprint"
            Formatters.isEmptyFileSha256(release.sha256) -> "Points to an empty file (e3b0c442...)"
            !Formatters.isValidSha256(release.sha256) -> "Must be 64 letters/numbers"
            else -> "Valid fingerprint"
          },
      ),
      ReleaseCheckItem(
        label = "Release status",
        ok = !release.halted && release.status == ReleaseStatus.ACTIVE,
        detail =
          when {
            release.halted -> release.haltReason.ifBlank { "Stopped for safety" }
            release.status != ReleaseStatus.ACTIVE -> "Currently ${release.status.label.lowercase()}"
            else -> "Active and open"
          },
      ),
    )

  fun computeAllDeviceSummaries(
    devices: List<DeviceRegistryEntry>,
    regions: List<RegionRegistryEntry>,
    allReleases: List<OtaRelease>,
  ): List<DeviceHealthSummary> {
    val activeRegionCodes = regions.filter { it.isActive }.map { it.code.trim().lowercase() }.toSet()
    val deviceMap = devices.associateBy { it.codename.trim().lowercase() }
    val allCodenames =
      (deviceMap.keys + allReleases.map { it.device.trim().lowercase() })
        .filter { it.isNotBlank() }
        .distinct()
        .sorted()

    return allCodenames.map { code ->
      val rels = allReleases.filter { it.device.trim().equals(code, ignoreCase = true) }
      val readyRels =
        rels.filter { OtaIntegrityGuard.validateReleaseForUserDownload(it) is IntegrityCheckResult.Valid }
      val covered =
        readyRels
          .map { it.region.trim().lowercase() }
          .distinct()
          .count { it in activeRegionCodes }
      DeviceHealthSummary(
        deviceCodename = code,
        displayName = deviceMap[code]?.displayName?.ifBlank { code } ?: code,
        totalReleases = rels.size,
        readyCount = readyRels.size,
        blockedCount = rels.size - readyRels.size,
        coveredRegions = covered,
        totalActiveRegions = activeRegionCodes.size,
      )
    }
  }

  fun detectDuplicateConflicts(releases: List<OtaRelease>): List<DuplicateConflict> {
    val conflicts = mutableListOf<DuplicateConflict>()

    // 1. Overlapping active upgrade paths for same phone + region + from -> to
    releases
      .filter { !it.halted && it.status == ReleaseStatus.ACTIVE }
      .groupBy {
        "${it.device.trim().lowercase()}|${it.region.trim().lowercase()}|${it.fromIncremental.trim()}|${it.toIncremental.trim()}"
      }
      .filterValues { it.size > 1 }
      .values
      .forEach { group ->
        val sample = group.first()
        conflicts +=
          DuplicateConflict(
            title = "Overlapping upgrade: ${sample.device}/${sample.region.uppercase()}",
            detail = "${group.size} active updates all go from ${sample.fromIncremental} to ${sample.toIncremental}. Keep only one active to avoid confusion.",
            releases = group,
          )
      }

    // 2. Duplicate download URL shared across different build versions
    releases
      .filter { it.url.isNotBlank() }
      .groupBy { it.url.trim().lowercase() }
      .filterValues { group -> group.map { "${it.device}:${it.toIncremental}" }.distinct().size > 1 }
      .values
      .forEach { group ->
        conflicts +=
          DuplicateConflict(
            title = "Same download link reused (${group.size} updates)",
            detail = "Different phones or build versions share the exact same link. Make sure each update points to its own file.",
            releases = group,
          )
      }

    return conflicts
  }

  fun computeRegionCoverage(
    deviceCodename: String,
    regions: List<RegionRegistryEntry>,
    allReleases: List<OtaRelease>,
  ): List<RegionCoverageRow> {
    val cleanDev = deviceCodename.trim().lowercase()
    val activeRegions = regions.filter { it.isActive }
    return activeRegions.map { reg ->
      val code = reg.code.trim().lowercase()
      val matches =
        allReleases.filter {
          it.device.trim().equals(cleanDev, ignoreCase = true) &&
            it.region.trim().equals(code, ignoreCase = true)
        }
      val readyCount =
        matches.count { OtaIntegrityGuard.validateReleaseForUserDownload(it) is IntegrityCheckResult.Valid }
      val blockedCount = matches.size - readyCount
      when {
        matches.isEmpty() ->
          RegionCoverageRow(
            deviceCodename = cleanDev,
            regionCode = code,
            statusLabel = "Not Set Up",
            isReady = false,
            releaseCount = 0,
            blockedCount = 0,
            detail = "No update file loaded yet",
          )
        readyCount > 0 ->
          RegionCoverageRow(
            deviceCodename = cleanDev,
            regionCode = code,
            statusLabel = "Ready",
            isReady = true,
            releaseCount = matches.size,
            blockedCount = blockedCount,
            detail = "$readyCount ready to download" + if (blockedCount > 0) ", $blockedCount paused/blocked" else "",
          )
        else ->
          RegionCoverageRow(
            deviceCodename = cleanDev,
            regionCode = code,
            statusLabel = "Blocked",
            isReady = false,
            releaseCount = matches.size,
            blockedCount = blockedCount,
            detail = "Safety check stopped $blockedCount file(s)",
          )
      }
    }
  }

  fun exportReleasesCsv(releases: List<OtaRelease>): String {
    fun csvCell(raw: String): String {
      val needsQuotes = raw.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
      return if (needsQuotes) "\"${raw.replace("\"", "\"\"")}\"" else raw
    }
    val sb = StringBuilder()
    sb.appendLine("release_id,device,region,stage,status,from_build,to_build,rollout_percent,size_bytes,sha256,safety_state,reason")
    releases.forEach { rel ->
      val check = OtaIntegrityGuard.validateReleaseForUserDownload(rel)
      val state = if (check is IntegrityCheckResult.Valid) "READY" else "BLOCKED"
      val reason = if (check is IntegrityCheckResult.Blocked) check.reason else "Verified"
      sb.appendLine(
        listOf(
          rel.releaseId,
          rel.device,
          rel.region,
          rel.channel.label,
          rel.status.label,
          rel.fromIncremental,
          rel.toIncremental,
          "${rel.rolloutSlab.startPercent}-${rel.rolloutSlab.endPercent}%",
          rel.sizeBytes.toString(),
          rel.sha256,
          state,
          reason,
        ).joinToString(",") { csvCell(it) }
      )
    }
    return sb.toString().trimEnd()
  }

  fun exportReleasesJson(releases: List<OtaRelease>): String {
    val arr = JSONArray()
    releases.forEach { rel ->
      val check = OtaIntegrityGuard.validateReleaseForUserDownload(rel)
      arr.put(
        JSONObject().apply {
          put("release_id", rel.releaseId)
          put("device", rel.device)
          put("region", rel.region)
          put("stage", rel.channel.wireValue)
          put("status", rel.status.wireValue)
          put("from_incremental", rel.fromIncremental)
          put("to_incremental", rel.toIncremental)
          put("rollout", rel.rolloutSlab.formattedWindow())
          put("size_bytes", rel.sizeBytes)
          put("sha256", rel.sha256)
          put("safety_ready", check is IntegrityCheckResult.Valid)
          if (check is IntegrityCheckResult.Blocked) {
            put("blocked_reason", check.reason)
          }
        }
      )
    }
    return arr.toString(2)
  }

  fun exportQuerySummaryText(
    releases: List<OtaRelease>,
    filterLabel: String,
  ): String {
    val ready =
      releases.count { OtaIntegrityGuard.validateReleaseForUserDownload(it) is IntegrityCheckResult.Valid }
    val blocked = releases.size - ready
    val devices = releases.map { it.device.lowercase() }.filter { it.isNotBlank() }.distinct().sorted()
    val regions = releases.map { it.region.uppercase() }.filter { it.isNotBlank() }.distinct().sorted()
    return buildString {
      appendLine("Update Report ($filterLabel)")
      appendLine("Total updates shown: ${releases.size}")
      appendLine("Ready to download: $ready | Blocked or paused: $blocked")
      appendLine("Phones: ${devices.ifEmpty { listOf("None") }.joinToString(", ")}")
      appendLine("Regions: ${regions.ifEmpty { listOf("None") }.joinToString(", ")}")
      releases.take(10).forEach { rel ->
        val ok = OtaIntegrityGuard.validateReleaseForUserDownload(rel) is IntegrityCheckResult.Valid
        appendLine("• ${rel.device}/${rel.region.uppercase()} ${rel.fromIncremental} -> ${rel.toIncremental} (${rel.channel.label}, ${if (ok) "Ready" else "Blocked"})")
      }
      if (releases.size > 10) {
        appendLine("...and ${releases.size - 10} more.")
      }
    }.trimEnd()
  }

  fun computeReadinessReport(
    releases: List<OtaRelease>,
    devices: List<DeviceRegistryEntry>,
    regions: List<RegionRegistryEntry>,
    isRepoConnected: Boolean,
    isStaleFallbackActive: Boolean = false,
  ): ReadinessReport {
    val activeRegions = regions.filter { it.isActive }
    val ready =
      releases.count { OtaIntegrityGuard.validateReleaseForUserDownload(it) is IntegrityCheckResult.Valid }
    val haltedOrBlocked =
      releases.count {
        it.halted ||
          it.status == ReleaseStatus.HALTED ||
          OtaIntegrityGuard.validateReleaseForUserDownload(it) is IntegrityCheckResult.Blocked
      }
    val scheduled = releases.count { it.status == ReleaseStatus.SCHEDULED || it.scheduleMode == ScheduleMode.SCHEDULED }
    val paused = releases.count { it.status == ReleaseStatus.PAUSED }
    val missingOrInvalid =
      releases.count {
        !it.halted &&
          it.status == ReleaseStatus.ACTIVE &&
          OtaIntegrityGuard.validateReleaseForUserDownload(it) is IntegrityCheckResult.Blocked
      }
    val coveredRegionCodes =
      releases
        .filter { OtaIntegrityGuard.validateReleaseForUserDownload(it) is IntegrityCheckResult.Valid }
        .map { it.region.trim().lowercase() }
        .toSet()
    val coveredCount = activeRegions.count { it.code.trim().lowercase() in coveredRegionCodes }

    var score = 0
    if (isRepoConnected) score += 20
    if (devices.isNotEmpty() && activeRegions.isNotEmpty()) score += 15
    if (!isStaleFallbackActive) score += 15
    if (releases.isNotEmpty()) {
      score += ((ready.toFloat() / releases.size.toFloat()) * 35f).toInt()
    }
    if (activeRegions.isNotEmpty()) {
      score += ((coveredCount.toFloat() / activeRegions.size.toFloat()) * 15f).toInt()
    }
    if (missingOrInvalid > 0) score -= (missingOrInvalid * 5).coerceAtMost(20)
    score = score.coerceIn(0, 100)

    val insights = buildList {
      if (!isRepoConnected) add("Connect your GitHub repository in Setup to save updates online.")
      if (isStaleFallbackActive) add("Showing your last saved snapshot because the network could not be reached.")
      if (missingOrInvalid > 0) {
        add("$missingOrInvalid active update(s) were stopped by safety checks (missing HTTPS link, file size, or fingerprint).")
      }
      if (ready > 0) add("$ready update(s) passed every safety check and are ready for users.")
      if (releases.isEmpty()) add("Load or create an update file to see live readiness details.")
      if (coveredCount == 0 && activeRegions.isNotEmpty()) {
        add("No region has a verified download yet.")
      }
    }

    return ReadinessReport(
      scorePercent = score,
      totalReleases = releases.size,
      readyCount = ready,
      haltedOrBlockedCount = haltedOrBlocked,
      scheduledCount = scheduled,
      pausedCount = paused,
      missingOrInvalidCount = missingOrInvalid,
      coveredRegions = coveredCount,
      totalActiveRegions = activeRegions.size,
      insights = insights,
    )
  }

  fun evaluateScheduleAndExpiryWatch(
    releases: List<OtaRelease>,
    nowMillis: Long = System.currentTimeMillis(),
  ): List<ScheduleWatchItem> {
    val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
    return buildList {
      releases.forEach { rel ->
        if (rel.publishAt.isNotBlank()) {
          val pubMs = OtaResolver.parseIsoMillis(rel.publishAt)
          if (pubMs != null && pubMs > nowMillis) {
            add(
              ScheduleWatchItem(
                release = rel,
                category = ScheduleWatchCategory.SCHEDULED,
                dateIso = rel.publishAt,
                note = "Planned to open on ${rel.publishAt.take(10)}",
              )
            )
          }
        }
        if (rel.expiresAt.isNotBlank()) {
          val expMs = OtaResolver.parseIsoMillis(rel.expiresAt)
          if (expMs != null) {
            if (expMs <= nowMillis) {
              add(
                ScheduleWatchItem(
                  release = rel,
                  category = ScheduleWatchCategory.EXPIRED,
                  dateIso = rel.expiresAt,
                  note = "Ended on ${rel.expiresAt.take(10)}",
                )
              )
            } else if (expMs - nowMillis <= sevenDaysMs) {
              add(
                ScheduleWatchItem(
                  release = rel,
                  category = ScheduleWatchCategory.EXPIRING_SOON,
                  dateIso = rel.expiresAt,
                  note = "Ends soon on ${rel.expiresAt.take(10)}",
                )
              )
            }
          }
        }
      }
    }
  }

  /**
   * Runs bulk changes safely with OtaIntegrityGuard checks.
   * No bulk Resume, Promote, or 100% Rollout can ever open an unverified,
   * non-HTTPS, zero-size, malformed-SHA, or empty-file-SHA (e3b0c442...) update.
   */
  fun applyBulkActionWithGuard(
    releases: List<OtaRelease>,
    action: BulkAdminAction,
  ): BulkActionResult {
    var applied = 0
    var skipped = 0
    val blockedIds = mutableListOf<String>()

    val updated =
      releases.map { rel ->
        when (action) {
          BulkAdminAction.PAUSE_ACTIVE -> {
            if (rel.status == ReleaseStatus.ACTIVE && !rel.halted) {
              applied++
              rel.copy(status = ReleaseStatus.PAUSED)
            } else {
              skipped++
              rel
            }
          }
          BulkAdminAction.RESUME_VERIFIED -> {
            if (rel.halted) {
              blockedIds += rel.releaseId
              return@map rel
            }
            val candidate = rel.copy(status = ReleaseStatus.ACTIVE, halted = false)
            val check = OtaIntegrityGuard.validateReleaseForUserDownload(candidate)
            if (rel.status == ReleaseStatus.PAUSED && check is IntegrityCheckResult.Valid) {
              applied++
              candidate
            } else if (rel.status == ReleaseStatus.PAUSED) {
              blockedIds += rel.releaseId
              rel
            } else {
              skipped++
              rel
            }
          }
          BulkAdminAction.PROMOTE_NEXT_WAVE -> {
            val check = OtaIntegrityGuard.validateReleaseForUserDownload(rel)
            if (check is IntegrityCheckResult.Blocked) {
              blockedIds += rel.releaseId
              rel
            } else {
              val nextSlab = rel.rolloutSlab.nextPromotedSlab()
              if (nextSlab != rel.rolloutSlab) {
                applied++
                rel.copy(rolloutSlab = nextSlab)
              } else {
                skipped++
                rel
              }
            }
          }
          BulkAdminAction.ROLLOUT_100 -> {
            val check = OtaIntegrityGuard.validateReleaseForUserDownload(rel)
            if (check is IntegrityCheckResult.Blocked) {
              blockedIds += rel.releaseId
              rel
            } else if (rel.rolloutSlab != RolloutSlab.FULL_0_100) {
              applied++
              rel.copy(rolloutSlab = RolloutSlab.FULL_0_100)
            } else {
              skipped++
              rel
            }
          }
        }
      }

    val summary =
      buildString {
        append("${action.label}: updated $applied")
        if (blockedIds.isNotEmpty()) append(", safely blocked ${blockedIds.size} needing fixes")
        if (skipped > 0) append(", skipped $skipped")
        append(".")
      }

    return BulkActionResult(
      updatedReleases = updated,
      appliedCount = applied,
      skippedCount = skipped,
      blockedIds = blockedIds,
      summary = summary,
    )
  }
}
