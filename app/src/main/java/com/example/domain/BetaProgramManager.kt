package com.example.domain

import com.example.data.model.BetaApplication
import com.example.data.model.BetaApplicationStatus
import com.example.data.model.OtaRelease
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.ScheduleMode

data class TrackAvailability(
  val stableOpen: Boolean,
  val earlyAccessOpen: Boolean,
  val betaOpen: Boolean,
  val cbOpen: Boolean,
) {
  fun isTrackOpen(channel: ReleaseChannel?): Boolean =
    when (channel) {
      null -> true
      ReleaseChannel.STABLE -> true
      ReleaseChannel.STAGED -> true
      ReleaseChannel.BETA -> betaOpen
      ReleaseChannel.CB -> cbOpen
      else -> false
    }
}

object BetaProgramManager {

  fun isApplicationRequired(track: ReleaseChannel?): Boolean =
    track == ReleaseChannel.BETA || track == ReleaseChannel.CB

  /**
   * Computes which tracks have a real, verified, non-halted build released by the Developer
   * for the selected phone and region. Beta and CB ONLY open when the Developer actually
   * releases a valid build in that track.
   */
  fun computeTrackAvailability(
    releases: List<OtaRelease>,
    device: String,
    region: String,
    aliases: List<String> = emptyList(),
    nowMillis: Long = System.currentTimeMillis(),
  ): TrackAvailability {
    val cleanReg = region.trim().lowercase()
    val validDevices = (aliases + device).map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()

    val openVerified =
      releases.filter { rel ->
        val matchesDev =
          validDevices.isEmpty() || rel.device.isBlank() || rel.device.trim().lowercase() in validDevices
        val matchesReg = cleanReg.isBlank() || rel.region.trim().equals(cleanReg, ignoreCase = true)
        val expMs = OtaResolver.parseIsoMillis(rel.expiresAt)
        val notExpired = expMs == null || nowMillis < expMs
        val pubMs =
          if (rel.scheduleMode == ScheduleMode.SCHEDULED || rel.status == ReleaseStatus.SCHEDULED) {
            OtaResolver.parseIsoMillis(rel.publishAt)
          } else null
        val started = pubMs == null || nowMillis >= pubMs
        matchesDev &&
          matchesReg &&
          notExpired &&
          started &&
          OtaIntegrityGuard.validateReleaseForUserDownload(rel) is IntegrityCheckResult.Valid
      }

    return TrackAvailability(
      stableOpen = openVerified.any { it.channel == ReleaseChannel.STABLE },
      earlyAccessOpen = openVerified.any { it.channel == ReleaseChannel.STAGED },
      betaOpen = openVerified.any { it.channel == ReleaseChannel.BETA },
      cbOpen = openVerified.any { it.channel == ReleaseChannel.CB },
    )
  }

  /**
   * Finds the user's application for a given track & device.
   * When applicantEmail is supplied, prefers applications matching that email;
   * otherwise falls back to the latest application submitted from this device for that track/phone.
   */
  fun findMatchingApplication(
    applications: List<BetaApplication>,
    track: ReleaseChannel,
    device: String,
    region: String,
    applicantEmail: String,
    aliases: List<String> = emptyList(),
  ): BetaApplication? {
    if (!isApplicationRequired(track)) return null
    val cleanEmail = applicantEmail.trim().lowercase()
    val validDevices = (aliases + device).map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()

    val deviceTrackMatches =
      applications.filter { app ->
        app.track == track &&
          (validDevices.isEmpty() || app.device.trim().lowercase() in validDevices) &&
          (region.isBlank() || app.region.isBlank() || app.region.equals(region.trim(), ignoreCase = true))
      }

    val emailMatches =
      if (cleanEmail.isNotBlank()) {
        deviceTrackMatches.filter { it.applicantEmail.trim().lowercase() == cleanEmail }
      } else {
        deviceTrackMatches
      }

    return emailMatches.sortedWith(
      compareBy<BetaApplication> {
        when (it.status) {
          BetaApplicationStatus.APPROVED -> 0
          BetaApplicationStatus.PENDING -> 1
          BetaApplicationStatus.DECLINED -> 2
        }
      }.thenByDescending { it.submittedAt }
    ).firstOrNull()
  }

  fun isUserApprovedForTrack(
    applications: List<BetaApplication>,
    track: ReleaseChannel?,
    device: String,
    region: String,
    applicantEmail: String,
    aliases: List<String> = emptyList(),
  ): Boolean {
    if (track == null || !isApplicationRequired(track)) return true
    return findMatchingApplication(
      applications = applications,
      track = track,
      device = device,
      region = region,
      applicantEmail = applicantEmail,
      aliases = aliases,
    )?.status == BetaApplicationStatus.APPROVED
  }

  /**
   * Keeps User Mode tracks isolated and keeps internal CB out of User Mode:
   * - STABLE shows only Stable builds.
   * - STAGED (Early Access) shows only Early Access builds.
   * - BETA is ONLY returned when the user is APPROVED by the Developer.
   * - CB is strictly Developer/Admin-only and returns empty in User Mode.
   */
  fun filterPublicOrApprovedReleases(
    releases: List<OtaRelease>,
    selectedTrack: ReleaseChannel?,
    device: String,
    region: String,
    applicantEmail: String,
    applications: List<BetaApplication>,
    aliases: List<String> = emptyList(),
  ): List<OtaRelease> =
    when (selectedTrack) {
      ReleaseChannel.BETA -> {
        val approved =
          isUserApprovedForTrack(
            applications = applications,
            track = ReleaseChannel.BETA,
            device = device,
            region = region,
            applicantEmail = applicantEmail,
            aliases = aliases,
          )
        if (!approved) emptyList()
        else releases.filter { it.channel == ReleaseChannel.BETA }
      }
      ReleaseChannel.STAGED -> releases.filter { it.channel == ReleaseChannel.STAGED }
      ReleaseChannel.CB -> emptyList()
      ReleaseChannel.STABLE -> releases.filter { it.channel == ReleaseChannel.STABLE }
      null -> releases.filter { it.channel == ReleaseChannel.STABLE || it.channel == ReleaseChannel.STAGED }
      else -> releases.filter { it.channel == ReleaseChannel.STABLE }
    }

  fun mergeApplications(
    localApps: List<BetaApplication>,
    remoteApps: List<BetaApplication>,
  ): List<BetaApplication> {
    val byId = linkedMapOf<String, BetaApplication>()
    localApps.forEach { byId[it.applicationId] = it }
    remoteApps.forEach { remote ->
      val existing = byId[remote.applicationId]
      byId[remote.applicationId] =
        when {
          existing == null -> remote
          remote.status != BetaApplicationStatus.PENDING && existing.status == BetaApplicationStatus.PENDING -> remote
          remote.reviewedAt > existing.reviewedAt -> remote
          else -> existing
        }
    }
    return byId.values.sortedByDescending { it.submittedAt }
  }
}
