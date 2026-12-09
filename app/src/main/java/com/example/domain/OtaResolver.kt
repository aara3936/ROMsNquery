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

  data class HeldBack(
    val heldReleases: List<OtaRelease>,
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
    val heldByScheduleOrSlab = mutableListOf<OtaRelease>()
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

      if (release.status == ReleaseStatus.DRAFT ||
          release.status == ReleaseStatus.PAUSED ||
          release.status == ReleaseStatus.SUPERSEDED) {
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

      // Check schedule gate
      if (release.scheduleMode == ScheduleMode.SCHEDULED || release.status == ReleaseStatus.SCHEDULED) {
        val publishMillis = parseIsoMillis(release.publishAt)
        if (publishMillis != null && evaluationTimeMillis < publishMillis) {
          if (isMatchesTargetPath) heldByScheduleOrSlab += release
          trace +=
            TraceStep(
              releaseId = release.releaseId,
              packageType = release.packageType,
              routeLabel = routeLabel,
              passed = false,
              reason = "Held by schedule until ${release.publishAt}",
            )
          continue
        }
      }

      // Check rollout slab gate
      if (!release.rolloutSlab.containsBucket(clientBucket)) {
        if (isMatchesTargetPath) heldByScheduleOrSlab += release
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = false,
            reason =
              "Held by rollout slab ${release.rolloutSlab.formattedWindow()} (bucket $clientBucket outside window)",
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
            "Current build '$cleanCurrent' is already at target '${release.toIncremental}'"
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

    val incrementalMatch =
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
          "Exact incremental match ($cleanCurrent -> ${incrementalMatch.toIncremental}) in slab ${incrementalMatch.rolloutSlab.formattedWindow()}.",
        trace = trace,
      )
    }

    if (fullFallback != null) {
      return UpdateResolution.UpdateAvailable(
        primaryRelease = fullFallback,
        alternateFullRelease = null,
        matchReason =
          "No incremental delta from '$cleanCurrent'; matched Full ROM fallback (* -> ${fullFallback.toIncremental}) in slab ${fullFallback.rolloutSlab.formattedWindow()}.",
        trace = trace,
      )
    }

    if (heldByScheduleOrSlab.isNotEmpty()) {
      val firstHeld = heldByScheduleOrSlab.first()
      val reason =
        if (firstHeld.scheduleMode == ScheduleMode.SCHEDULED ||
            firstHeld.status == ReleaseStatus.SCHEDULED) {
          "Update ${firstHeld.toIncremental} is scheduled for ${firstHeld.publishAt.ifBlank { "later release" }} or gated by rollout slab ${firstHeld.rolloutSlab.formattedWindow()} (bucket $clientBucket)."
        } else {
          "Update ${firstHeld.toIncremental} is held back in rollout slab ${firstHeld.rolloutSlab.formattedWindow()} (your client bucket is $clientBucket)."
        }
      return UpdateResolution.HeldBack(
        heldReleases = heldByScheduleOrSlab,
        reasonSummary = reason,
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
