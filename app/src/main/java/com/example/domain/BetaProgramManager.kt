package com.example.domain

import com.example.data.model.BetaApplication
import com.example.data.model.BetaApplicationStatus
import com.example.data.model.OtaRelease
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.ScheduleMode
import com.example.data.model.TrackControlState
import com.example.data.model.TrackGateStatus

data class TrackAvailability(
  val stableOpen: Boolean,
  val earlyAccessOpen: Boolean,
  val betaOpen: Boolean,
  val cbOpen: Boolean,
  val earlyAccessStatus: TrackGateStatus = if (earlyAccessOpen) TrackGateStatus.ACTIVE else TrackGateStatus.UNPUBLISHED,
  val closedBetaStatus: TrackGateStatus = if (betaOpen) TrackGateStatus.OPEN else TrackGateStatus.UNPUBLISHED,
  val matchedControl: TrackControlState? = null,
) {
  fun isTrackOpen(channel: ReleaseChannel?): Boolean =
    when (channel) {
      null -> true
      ReleaseChannel.STABLE -> true
      ReleaseChannel.STAGED -> earlyAccessOpen
      ReleaseChannel.BETA -> betaOpen
      ReleaseChannel.CB -> cbOpen
      else -> false
    }
}

object BetaProgramManager {

  fun isApplicationRequired(track: ReleaseChannel?): Boolean =
    track == ReleaseChannel.BETA || track == ReleaseChannel.CB

  fun findTrackControl(
    trackControls: List<TrackControlState>,
    device: String,
    region: String,
    aliases: List<String> = emptyList(),
  ): TrackControlState? {
    val cleanReg = region.trim().lowercase()
    val validDevices = (aliases + device).map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
    return trackControls.firstOrNull { ctrl ->
      ctrl.device.trim().lowercase() in validDevices &&
        ctrl.region.trim().equals(cleanReg, ignoreCase = true)
    } ?: trackControls.firstOrNull { ctrl ->
      ctrl.device.trim().lowercase() in validDevices &&
        ctrl.region.isBlank()
    }
  }

  /**
   * Computes deterministic track availability combining verified manifest releases with optional
   * live-synced Admin TrackControlState overrides:
   * - Early Access (STAGED): open opt-in (NO application required). Unlocked automatically when
   *   a verified Early Access release is published/active and not explicitly locked in Admin.
   * - Closed Beta (BETA): application-gated. Locked for non-approved users even when published;
   *   requires either an APPROVED application or an allowlisted user ID/handle/email.
   */
  fun computeTrackAvailability(
    releases: List<OtaRelease>,
    device: String,
    region: String,
    aliases: List<String> = emptyList(),
    nowMillis: Long = System.currentTimeMillis(),
    trackControls: List<TrackControlState> = emptyList(),
  ): TrackAvailability {
    val cleanReg = region.trim().lowercase()
    val validDevices = (aliases + device).map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
    val control = findTrackControl(trackControls, device, region, aliases)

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

    val hasVerifiedEarly = openVerified.any { it.channel == ReleaseChannel.STAGED }
    val hasVerifiedBeta = openVerified.any { it.channel == ReleaseChannel.BETA }

    val earlyExplicitlyLocked = control != null && (control.earlyAccessLocked || !control.earlyAccessEnabled)
    val earlyLiveOpened =
      control != null && control.earlyAccessEnabled && control.earlyAccessPublished && !control.earlyAccessLocked
    val earlyOpen = !earlyExplicitlyLocked && (earlyLiveOpened || hasVerifiedEarly)
    val earlyStatus =
      when {
        earlyExplicitlyLocked -> TrackGateStatus.LOCKED
        earlyOpen -> TrackGateStatus.ACTIVE
        control?.earlyAccessPublished == true -> TrackGateStatus.OPEN
        else -> TrackGateStatus.UNPUBLISHED
      }

    val betaExplicitlyLocked = control != null && (control.closedBetaLocked || !control.closedBetaEnabled)
    val betaLiveOpened =
      control != null && control.closedBetaEnabled && control.closedBetaPublished && !control.closedBetaLocked
    val betaOpen = !betaExplicitlyLocked && (betaLiveOpened || hasVerifiedBeta)
    val isClosedBetaOpenMode = control?.closedBetaOpenMode == true
    val betaStatus =
      when {
        betaExplicitlyLocked -> TrackGateStatus.LOCKED
        betaOpen && isClosedBetaOpenMode -> TrackGateStatus.ACTIVE
        betaOpen -> TrackGateStatus.OPEN
        control?.closedBetaPublished == true -> TrackGateStatus.PENDING_APPROVAL
        else -> TrackGateStatus.UNPUBLISHED
      }

    return TrackAvailability(
      stableOpen = openVerified.any { it.channel == ReleaseChannel.STABLE },
      earlyAccessOpen = earlyOpen,
      betaOpen = betaOpen,
      cbOpen = openVerified.any { it.channel == ReleaseChannel.CB },
      earlyAccessStatus = earlyStatus,
      closedBetaStatus = betaStatus,
      matchedControl = control,
    )
  }

  /**
   * Returns a deterministic human-readable explanation of why a track is open or gated.
   */
  fun explainTrackState(availability: TrackAvailability, channel: ReleaseChannel): String =
    when (channel) {
      ReleaseChannel.STABLE ->
        if (availability.stableOpen) "Stable track has a verified public build ready."
        else "Stable track has no verified build for this device/region yet."
      ReleaseChannel.STAGED ->
        when (availability.earlyAccessStatus) {
          TrackGateStatus.ACTIVE -> "Early Access is OPEN live (no application or PAT required)."
          TrackGateStatus.LOCKED -> "Early Access is locked by Developer Mode toggle."
          TrackGateStatus.OPEN -> "Early Access is enabled and waiting for a verified build."
          else -> "Early Access is unpublished for this device/region."
        }
      ReleaseChannel.BETA ->
        when {
          availability.closedBetaStatus == TrackGateStatus.LOCKED ->
            "Closed Beta is locked by Developer Mode."
          availability.betaOpen && availability.matchedControl?.closedBetaOpenMode == true ->
            "Closed Beta Type B (Direct Release Gate) is OPEN to all users on this device/region."
          availability.betaOpen ->
            "Closed Beta Type A (Application-Gated) is OPEN for approved applicants & allowlisted users."
          else ->
            "Closed Beta is unpublished for this device/region."
        }
      else -> "Channel state: ${channel.label}"
    }

  /**
   * Finds the user's application for a given track & device.
   * When applicantEmail/userHandle is supplied, prefers matching entries;
   * otherwise falls back to the latest application submitted from this device for that track/phone.
   */
  fun findMatchingApplication(
    applications: List<BetaApplication>,
    track: ReleaseChannel,
    device: String,
    region: String,
    applicantEmail: String,
    aliases: List<String> = emptyList(),
    userHandle: String = "",
  ): BetaApplication? {
    if (!isApplicationRequired(track)) return null
    val cleanEmail = applicantEmail.trim().lowercase()
    val cleanHandle = userHandle.trim().lowercase().removePrefix("@")
    val validDevices = (aliases + device).map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()

    val deviceTrackMatches =
      applications.filter { app ->
        app.track == track &&
          (validDevices.isEmpty() || app.device.trim().lowercase() in validDevices) &&
          (region.isBlank() || app.region.isBlank() || app.region.equals(region.trim(), ignoreCase = true))
      }

    val identityMatches =
      if (cleanEmail.isNotBlank() || cleanHandle.isNotBlank()) {
        deviceTrackMatches.filter { app ->
          (cleanEmail.isNotBlank() && app.applicantEmail.trim().lowercase() == cleanEmail) ||
            (cleanHandle.isNotBlank() && app.userHandle.trim().lowercase().removePrefix("@") == cleanHandle)
        }
      } else {
        deviceTrackMatches
      }

    return identityMatches.sortedWith(
      compareBy<BetaApplication> {
        when (it.status) {
          BetaApplicationStatus.APPROVED -> 0
          BetaApplicationStatus.PENDING -> 1
          BetaApplicationStatus.REVOKED -> 2
          BetaApplicationStatus.DECLINED -> 3
        }
      }.thenByDescending { it.reviewedAt.ifBlank { it.submittedAt } }
    ).firstOrNull()
  }

  fun isUserAllowlisted(
    trackControls: List<TrackControlState>,
    device: String,
    region: String,
    applicantEmail: String,
    userHandle: String = "",
    aliases: List<String> = emptyList(),
  ): Boolean {
    val control = findTrackControl(trackControls, device, region, aliases) ?: return false
    val allowset = control.normalizedAllowlist()
    if (allowset.isEmpty()) return false
    val cleanEmail = applicantEmail.trim().lowercase()
    val cleanHandle = userHandle.trim().lowercase().removePrefix("@")
    return (cleanEmail.isNotBlank() && cleanEmail in allowset) ||
      (cleanHandle.isNotBlank() && cleanHandle in allowset)
  }

  fun isUserApprovedForTrack(
    applications: List<BetaApplication>,
    track: ReleaseChannel?,
    device: String,
    region: String,
    applicantEmail: String,
    aliases: List<String> = emptyList(),
    trackControls: List<TrackControlState> = emptyList(),
    userHandle: String = "",
  ): Boolean {
    if (track == null || !isApplicationRequired(track)) return true
    val matchedApp =
      findMatchingApplication(
        applications = applications,
        track = track,
        device = device,
        region = region,
        applicantEmail = applicantEmail,
        aliases = aliases,
        userHandle = userHandle,
      )
    // Explicit rejection or revocation overrides a stale allowlist entry.
    if (matchedApp?.status == BetaApplicationStatus.REVOKED ||
        matchedApp?.status == BetaApplicationStatus.DECLINED) {
      return false
    }
    if (matchedApp?.status == BetaApplicationStatus.APPROVED) return true
    if (track == ReleaseChannel.BETA &&
        isUserAllowlisted(
          trackControls = trackControls,
          device = device,
          region = region,
          applicantEmail = applicantEmail,
          userHandle = userHandle,
          aliases = aliases,
        )) {
      return true
    }
    return false
  }

  /**
   * Keeps User Mode tracks isolated and keeps internal CB out of User Mode:
   * - STABLE shows only Stable builds.
   * - STAGED (Early Access) shows Early Access builds when not explicitly locked in Admin.
   * - BETA (Closed Beta) is ONLY returned when the user is APPROVED / allowlisted AND not locked.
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
    trackControls: List<TrackControlState> = emptyList(),
    userHandle: String = "",
  ): List<OtaRelease> {
    val control = findTrackControl(trackControls, device, region, aliases)
    return when (selectedTrack) {
      ReleaseChannel.BETA -> {
        val explicitlyLocked = control != null && (control.closedBetaLocked || !control.closedBetaEnabled)
        if (explicitlyLocked) return emptyList()
        val isOpenCb = control?.closedBetaOpenMode == true
        val approved =
          isOpenCb ||
            isUserApprovedForTrack(
              applications = applications,
              track = ReleaseChannel.BETA,
              device = device,
              region = region,
              applicantEmail = applicantEmail,
              aliases = aliases,
              trackControls = trackControls,
              userHandle = userHandle,
            )
        if (!approved) emptyList()
        else {
          val scopedId = control?.closedBetaReleaseId.orEmpty().trim()
          val betas = releases.filter { it.channel == ReleaseChannel.BETA }
          if (scopedId.isNotBlank()) betas.filter { it.releaseId == scopedId }.ifEmpty { betas }
          else betas
        }
      }
      ReleaseChannel.STAGED -> {
        val explicitlyLocked = control != null && (control.earlyAccessLocked || !control.earlyAccessEnabled)
        if (explicitlyLocked) emptyList()
        else {
          val scopedId = control?.earlyAccessReleaseId.orEmpty().trim()
          val early = releases.filter { it.channel == ReleaseChannel.STAGED }
          if (scopedId.isNotBlank()) early.filter { it.releaseId == scopedId }.ifEmpty { early }
          else early
        }
      }
      ReleaseChannel.CB -> emptyList()
      ReleaseChannel.STABLE -> releases.filter { it.channel == ReleaseChannel.STABLE }
      null -> {
        val earlyLocked = control != null && (control.earlyAccessLocked || !control.earlyAccessEnabled)
        releases.filter {
          it.channel == ReleaseChannel.STABLE || (!earlyLocked && it.channel == ReleaseChannel.STAGED)
        }
      }
      else -> releases.filter { it.channel == ReleaseChannel.STABLE }
    }
  }

  fun mergeApplications(
    localApps: List<BetaApplication>,
    remoteApps: List<BetaApplication>,
    deletedIds: Set<String> = emptySet(),
  ): List<BetaApplication> {
    val deletedNorm = deletedIds.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
    val byId = linkedMapOf<String, BetaApplication>()
    localApps.forEach {
      if (it.applicationId.trim().lowercase() !in deletedNorm) byId[it.applicationId] = it
    }
    remoteApps.forEach { remote ->
      if (remote.applicationId.trim().lowercase() in deletedNorm) return@forEach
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

  fun mergeTombstones(
    local: List<com.example.data.model.TombstoneRecord>,
    remote: List<com.example.data.model.TombstoneRecord>,
  ): List<com.example.data.model.TombstoneRecord> {
    val byKey = linkedMapOf<String, com.example.data.model.TombstoneRecord>()
    (local + remote).forEach { t ->
      val key = t.normalizedId()
      if (key.isBlank()) return@forEach
      val existing = byKey[key]
      byKey[key] =
        when {
          existing == null -> t
          t.syncedToRepo && !existing.syncedToRepo -> t
          t.deletedAt > existing.deletedAt -> t
          else -> existing
        }
    }
    return byKey.values.sortedByDescending { it.deletedAt }
  }

  fun mergeTrackControls(
    localControls: List<TrackControlState>,
    remoteControls: List<TrackControlState>,
  ): List<TrackControlState> {
    val byKey = linkedMapOf<String, TrackControlState>()
    localControls.forEach { byKey[it.key()] = it }
    remoteControls.forEach { remote ->
      val key = remote.key()
      val existing = byKey[key]
      byKey[key] =
        when {
          existing == null -> remote
          remote.updatedAt >= existing.updatedAt -> remote
          else -> existing
        }
    }
    return byKey.values.sortedBy { it.key() }
  }
}
