package com.example.domain

import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.ScheduleMode
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class TraceStep(
  val releaseId: String,
  val packageType: PackageType,
  val routeLabel: String,
  val passed: Boolean,
  val reason: String,
)

sealed class UpdateResolution {
  data class UpdateAvailable(
    val primaryRelease: OtaRelease,
    val alternateFullRelease: OtaRelease? = null,
    val matchReason: String,
    val trace: List<TraceStep>,
  ) : UpdateResolution()

  data class ScheduledComingSoon(
    val scheduledReleases: List<OtaRelease>,
    val publishAtIso: String,
    val publishAtMillis: Long?,
    val reasonSummary: String,
    val trace: List<TraceStep>,
  ) : UpdateResolution()

  data class StagedNotInSlab(
    val heldReleases: List<OtaRelease>,
    val clientBucket: Int,
    val reasonSummary: String,
    val trace: List<TraceStep>,
  ) : UpdateResolution()

  data class BuildHalted(
    val haltedReleases: List<OtaRelease>,
    val statusLabel: String,
    val reasonSummary: String,
    val trace: List<TraceStep>,
  ) : UpdateResolution()

  data class UpToDate(
    val currentIncremental: String,
    val trace: List<TraceStep>,
  ) : UpdateResolution()

  data class NoUpdateAvailable(
    val reason: String,
    val trace: List<TraceStep>,
  ) : UpdateResolution()
}

object OtaResolver {

  fun resolve(
    releases: List<OtaRelease>,
    device: String,
    region: String,
    currentIncremental: String,
    channelFilter: ReleaseChannel? = null,
    clientBucket: Int = 0,
    evaluationTimeMillis: Long = System.currentTimeMillis(),
  ): UpdateResolution {
    val cleanDevice = device.trim()
    val cleanRegion = region.trim()
    val cleanCurrent = currentIncremental.trim()
    val trace = mutableListOf<TraceStep>()

    val scoped =
      releases.filter {
        it.device.equals(cleanDevice, ignoreCase = true) &&
          it.region.equals(cleanRegion, ignoreCase = true)
      }

    if (scoped.isEmpty()) {
      return UpdateResolution.NoUpdateAvailable(
        reason = "No manifest entries match device '$cleanDevice' and region '$cleanRegion'.",
        trace = trace,
      )
    }

    val eligible = mutableListOf<OtaRelease>()
    val scheduledHeld = mutableListOf<OtaRelease>()
    val slabHeld = mutableListOf<OtaRelease>()
    val haltedHeld = mutableListOf<OtaRelease>()
    var sawAlreadyAtTarget = false

    for (release in scoped) {
      val routeLabel =
        "${release.fromIncremental} -> ${release.toIncremental} (${release.packageType.badgeLabel})"

      if (channelFilter != null && release.channel != channelFilter) {
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = false,
            reason = "Skipped: channel '${release.channel.label}' != '${channelFilter.label}'",
          )
        continue
      }

      val isMatchesTargetPath =
        (release.packageType == PackageType.INCREMENTAL &&
          release.fromIncremental == cleanCurrent &&
          release.toIncremental != cleanCurrent) ||
          (release.fromIncremental == "*" &&
            release.packageType == PackageType.FULL &&
            release.toIncremental != cleanCurrent)

      if (release.toIncremental == cleanCurrent &&
          (release.fromIncremental == "*" || release.fromIncremental == cleanCurrent)) {
        sawAlreadyAtTarget = true
      }

      // 1. Draft / EOL / Superseded filtering
      if (release.status == ReleaseStatus.DRAFT ||
          release.status == ReleaseStatus.SUPERSEDED ||
          release.status == ReleaseStatus.EOL) {
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = false,
            reason = "Filtered: release status is ${release.status.label}",
          )
        continue
      }

      // 2. Halt / Pause / Rollback check
      if (release.status == ReleaseStatus.PAUSED ||
          release.status == ReleaseStatus.HALTED ||
          release.status == ReleaseStatus.ROLLED_BACK) {
        if (isMatchesTargetPath) haltedHeld += release
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = false,
            reason = "Blocked: release is ${release.status.label}",
          )
        continue
      }

      // 3. Expiration check
      val expiresMillis = parseIsoMillis(release.expiresAt)
      if (expiresMillis != null && evaluationTimeMillis >= expiresMillis) {
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = false,
            reason = "Filtered: expired at ${release.expiresAt}",
          )
        continue
      }

      // 4. Schedule check
      if (release.scheduleMode == ScheduleMode.SCHEDULED || release.status == ReleaseStatus.SCHEDULED) {
        val publishMillis = parseIsoMillis(release.publishAt)
        if (publishMillis != null && evaluationTimeMillis < publishMillis) {
          if (isMatchesTargetPath) scheduledHeld += release
          trace +=
            TraceStep(
              releaseId = release.releaseId,
              packageType = release.packageType,
              routeLabel = routeLabel,
              passed = false,
              reason = "Scheduled: gated until ${release.publishAt}",
            )
          continue
        }
      }

      // 5. Minimum required incremental & Force Full ROM check for incremental deltas
      if (release.packageType == PackageType.INCREMENTAL) {
        if (release.forceFullRom) {
          trace +=
            TraceStep(
              releaseId = release.releaseId,
              packageType = release.packageType,
              routeLabel = routeLabel,
              passed = false,
              reason = "Skipped incremental: force_full_rom is enabled",
            )
          continue
        }
        val minReq = release.minRequiredIncremental.trim()
        if (minReq.isNotEmpty() && isVersionBelowMin(cleanCurrent, minReq)) {
          trace +=
            TraceStep(
              releaseId = release.releaseId,
              packageType = release.packageType,
              routeLabel = routeLabel,
              passed = false,
              reason = "Blocked delta: current '$cleanCurrent' is below min_required_incremental '$minReq'",
            )
          continue
        }
      }

      // 6. Rollout slab gate
      if (!release.rolloutSlab.containsBucket(clientBucket)) {
        if (isMatchesTargetPath) slabHeld += release
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = false,
            reason =
              "Held in rollout slab ${release.rolloutSlab.formattedWindow()} (bucket $clientBucket outside window)",
          )
        continue
      }

      if (isMatchesTargetPath) {
        eligible += release
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = true,
            reason =
              "Eligible (${release.packageType.badgeLabel}, slab ${release.rolloutSlab.formattedWindow()})",
          )
      } else {
        val msg =
          if (release.toIncremental == cleanCurrent) {
            "Current build '$cleanCurrent' already matches target '${release.toIncremental}'"
          } else {
            "Build mismatch: requires from_incremental '${release.fromIncremental}', device is '$cleanCurrent'"
          }
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = false,
            reason = msg,
          )
      }
    }

    val forceFullRequired = eligible.any { it.forceFullRom }
    val incrementalMatch =
      if (forceFullRequired) null
      else
        eligible.firstOrNull {
          it.packageType == PackageType.INCREMENTAL && it.fromIncremental == cleanCurrent
        }
    val fullFallback =
      eligible.firstOrNull { it.packageType == PackageType.FULL && it.fromIncremental == "*" }

    if (incrementalMatch != null) {
      return UpdateResolution.UpdateAvailable(
        primaryRelease = incrementalMatch,
        alternateFullRelease = fullFallback,
        matchReason =
          "Exact incremental delta ($cleanCurrent -> ${incrementalMatch.toIncremental}) in slab ${incrementalMatch.rolloutSlab.formattedWindow()}.",
        trace = trace,
      )
    }

    if (fullFallback != null) {
      return UpdateResolution.UpdateAvailable(
        primaryRelease = fullFallback,
        alternateFullRelease = null,
        matchReason =
          if (forceFullRequired)
            "Full ROM required by release rule (* -> ${fullFallback.toIncremental})."
          else
            "No eligible incremental delta from '$cleanCurrent'; matched Full ROM fallback (* -> ${fullFallback.toIncremental}).",
        trace = trace,
      )
    }

    if (scheduledHeld.isNotEmpty()) {
      val first = scheduledHeld.first()
      return UpdateResolution.ScheduledComingSoon(
        scheduledReleases = scheduledHeld,
        publishAtIso = first.publishAt,
        publishAtMillis = parseIsoMillis(first.publishAt),
        reasonSummary =
          "Build ${first.toIncremental} is scheduled for release at ${first.publishAt}.",
        trace = trace,
      )
    }

    if (slabHeld.isNotEmpty()) {
      val first = slabHeld.first()
      return UpdateResolution.StagedNotInSlab(
        heldReleases = slabHeld,
        clientBucket = clientBucket,
        reasonSummary =
          "Build ${first.toIncremental} is rolling out to slab ${first.rolloutSlab.formattedWindow()} (your bucket is $clientBucket).",
        trace = trace,
      )
    }

    if (haltedHeld.isNotEmpty()) {
      val first = haltedHeld.first()
      return UpdateResolution.BuildHalted(
        haltedReleases = haltedHeld,
        statusLabel = first.status.label.uppercase(),
        reasonSummary =
          "Build ${first.toIncremental} is currently ${first.status.label.lowercase()} by release engineering.",
        trace = trace,
      )
    }

    if (sawAlreadyAtTarget) {
      return UpdateResolution.UpToDate(
        currentIncremental = cleanCurrent,
        trace = trace,
      )
    }

    return UpdateResolution.NoUpdateAvailable(
      reason = "No active incremental chain or full ROM fallback found for build '$cleanCurrent'.",
      trace = trace,
    )
  }

  private fun isVersionBelowMin(current: String, minRequired: String): Boolean {
    val curNum = current.toLongOrNull()
    val minNum = minRequired.toLongOrNull()
    return if (curNum != null && minNum != null) {
      curNum < minNum
    } else {
      current < minRequired
    }
  }

  fun parseIsoMillis(isoString: String): Long? {
    val clean = isoString.trim()
    if (clean.isEmpty()) return null
    val patterns =
      listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm'Z'",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd HH:mm:ss",
      )
    for (pattern in patterns) {
      try {
        val sdf = SimpleDateFormat(pattern, Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        sdf.isLenient = false
        val parsed = sdf.parse(clean)
        if (parsed != null) return parsed.time
      } catch (_: Exception) {
        // Try next format
      }
    }
    return null
  }
}
