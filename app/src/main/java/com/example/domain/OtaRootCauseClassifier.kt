package com.example.domain

import com.example.data.diagnostics.DiagnosticClassification
import com.example.data.diagnostics.DiagnosticLogEntry
import com.example.data.diagnostics.DiagnosticSource
import com.example.data.diagnostics.OtaDiagnosticLogger
import com.example.data.diagnostics.RootCauseVerdict
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.OtaRelease
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.UserDownloadFeed
import java.util.Locale

data class RootCauseDiagnosticInput(
  val source: DiagnosticSource,
  val config: GitHubConfig,
  val rawDeviceInput: String,
  val resolvedDevice: String,
  val rawRegionInput: String,
  val normalizedRegion: String,
  val currentIncremental: String,
  val clientBucket: Int,
  val selectedChannel: ReleaseChannel?,
  val hasReadToken: Boolean,
  val registryDevices: List<DeviceRegistryEntry>,
  val registryRegions: List<RegionRegistryEntry>,
  val manifestFetchAttempted: Boolean = true,
  val manifestHttpCode: Int? = null,
  val manifestError: String? = null,
  val manifestReleases: List<OtaRelease> = emptyList(),
  val feedFetchAttempted: Boolean = true,
  val feedHttpCode: Int? = null,
  val feedError: String? = null,
  val userDownloadFeed: UserDownloadFeed? = null,
  val servedStaleCache: Boolean = false,
  val resolution: UpdateResolution?,
  val uiHidingValidMatch: Boolean = false,
  val recentLogs: List<DiagnosticLogEntry> = emptyList(),
)

/**
 * Classifies why an expected OTA update was or was not detected after a release,
 * separating GitHub/repository issues from app/client-logic issues and partial-sync conflicts.
 */
object OtaRootCauseClassifier {

  fun classify(input: RootCauseDiagnosticInput): DiagnosticClassification {
    val githubReasons = mutableListOf<String>()
    val githubFixes = mutableListOf<String>()
    val appReasons = mutableListOf<String>()
    val appFixes = mutableListOf<String>()
    var sawPartialOrConflictBoth = false

    val manifestPath = input.config.manifestPath(input.resolvedDevice, input.normalizedRegion)
    val feedPath = input.config.userDownloadsPath(input.resolvedDevice, input.normalizedRegion)
    val repoSummary = "${input.config.owner}/${input.config.repo}@${input.config.branch} (${input.config.dataRoot}/)"
    val channelLabel = input.selectedChannel?.label ?: "Any (default Stable)"
    val querySummary =
      "device=${input.rawDeviceInput.ifBlank { input.resolvedDevice }}→${input.resolvedDevice}, " +
        "region=${input.rawRegionInput.ifBlank { input.normalizedRegion }}→${input.normalizedRegion}, " +
        "build=${input.currentIncremental.ifBlank { "<blank>" }}, bucket=${input.clientBucket}%, track=$channelLabel"

    // 1. Rate-limit detection across fetch logs and explicit status codes.
    val rateLimitHit =
      input.manifestHttpCode == 429 ||
        input.feedHttpCode == 429 ||
        input.recentLogs.any { log ->
          log.responseCode == 429 ||
            (log.responseCode == 403 &&
              (log.failureReason.contains("rate limit", ignoreCase = true) ||
                log.rateLimitInfo.contains("remaining=0", ignoreCase = true))) ||
            log.rateLimitInfo.contains("remaining=0", ignoreCase = true)
        }
    if (rateLimitHit) {
      githubReasons += "GitHub API rate limit exceeded (HTTP 429 or X-RateLimit-Remaining: 0)."
      githubFixes += "Wait until X-RateLimit-Reset passes or configure a read-only GitHub token in Developer Setup."
    }

    // 2. Private repo / auth / missing manifest & feed checks.
    val authDenied =
      input.manifestHttpCode in setOf(401, 403) && !rateLimitHit ||
        input.feedHttpCode in setOf(401, 403) && !rateLimitHit ||
        input.recentLogs.any { log ->
          log.responseCode == 401 ||
            (log.responseCode == 403 && !log.failureReason.contains("rate limit", ignoreCase = true))
        }
    if (authDenied) {
      githubReasons +=
        if (input.hasReadToken) {
          "GitHub rejected the configured token (HTTP 401/403). Token may be expired or missing Contents: Read."
        } else {
          "Repository returned HTTP 401/403 without authentication (private repo or restricted access)."
        }
      githubFixes += "Verify the repo visibility or supply a valid read-only Fine-Grained PAT (Contents: Read)."
    }

    val manifestMissing404 =
      input.manifestFetchAttempted &&
        (input.manifestHttpCode == 404 ||
          input.manifestError?.contains("404", ignoreCase = true) == true ||
          input.manifestError?.contains("not found", ignoreCase = true) == true ||
          input.manifestError?.contains("No OTA manifest published", ignoreCase = true) == true)
    val feedMissing404 =
      input.feedFetchAttempted &&
        (input.feedHttpCode == 404 ||
          input.feedError?.contains("404", ignoreCase = true) == true ||
          input.feedError?.contains("not found", ignoreCase = true) == true ||
          input.feedError?.contains("No user download feed", ignoreCase = true) == true)

    val manifestPresent = input.manifestFetchAttempted && !manifestMissing404 && input.manifestError == null
    val feedPresent = input.feedFetchAttempted && !feedMissing404 && input.feedError == null && input.userDownloadFeed != null

    if (manifestMissing404 && feedMissing404) {
      githubReasons +=
        if (!input.hasReadToken) {
          "Both '$manifestPath' and '$feedPath' returned 404 (unpushed file, wrong path/branch, or private repo without auth)."
        } else {
          "Both '$manifestPath' and '$feedPath' returned 404 on branch '${input.config.branch}'."
        }
      githubFixes += "Confirm files are committed under '${input.config.dataRoot}/${input.resolvedDevice}/${input.normalizedRegion}.json' and '${input.config.dataRoot}/downloads/${input.resolvedDevice}/${input.normalizedRegion}.json' on '${input.config.branch}'."
    } else if (manifestMissing404 && feedPresent) {
      sawPartialOrConflictBoth = true
      githubReasons += "Partial sync: '$feedPath' exists, but main manifest '$manifestPath' returned 404."
      appReasons += "Dual-file feed reader fell back to downloads feed without full rollout/channel metadata from '$manifestPath'."
      githubFixes += "Publish or push '$manifestPath' alongside '$feedPath' so both stay in sync."
    } else if (!manifestMissing404 && manifestPresent && feedMissing404) {
      sawPartialOrConflictBoth = true
      githubReasons += "Partial sync: '$manifestPath' exists, but companion download feed '$feedPath' returned 404."
      appReasons += "App synthesized download cards in memory from '$manifestPath' because '$feedPath' is missing."
      githubFixes += "Commit the paired '$feedPath' generated by OTA Forge so /user uses verified feed metadata directly."
    } else if (input.manifestError != null && !manifestMissing404 && !rateLimitHit && !authDenied) {
      githubReasons += "Manifest fetch/parse error for '$manifestPath': ${input.manifestError}"
      githubFixes += "Fix JSON syntax/schema errors in '$manifestPath' or inspect network status."
    }

    // 3. Registry device/region active=false check.
    val matchedRegion =
      input.registryRegions.firstOrNull {
        it.code.trim().equals(input.normalizedRegion, ignoreCase = true)
      }
    if (matchedRegion != null && !matchedRegion.isActive) {
      githubReasons +=
        "Registry region '${matchedRegion.code}' is marked active=false in '${input.config.registryPath()}'."
      githubFixes +=
        "Set \"active\": true for region '${matchedRegion.code}' in '${input.config.registryPath()}' and commit to '${input.config.branch}'."
    } else if (input.registryRegions.isNotEmpty() && matchedRegion == null) {
      githubReasons +=
        "Region '${input.normalizedRegion}' is not listed in '${input.config.registryPath()}'."
      githubFixes += "Add region '${input.normalizedRegion}' to '${input.config.registryPath()}' with active=true."
    }

    val matchedDevice =
      input.registryDevices.firstOrNull { d ->
        d.codename.trim().equals(input.resolvedDevice, ignoreCase = true) ||
          d.aliases.any { it.trim().equals(input.rawDeviceInput.trim(), ignoreCase = true) }
      }
    if (input.registryDevices.isNotEmpty() && matchedDevice == null && input.resolvedDevice.isNotBlank()) {
      githubReasons +=
        "Device '${input.resolvedDevice}' is missing from '${input.config.registryPath()}'."
      githubFixes += "Add '${input.resolvedDevice}' to registry.json so aliases and region paths resolve cleanly."
    }

    // 4. Case / path convention checks (APP_ISSUE).
    if (input.rawRegionInput.isNotBlank() && input.rawRegionInput.trim() != input.rawRegionInput.trim().lowercase(Locale.US)) {
      appReasons +=
        "Region input '${input.rawRegionInput}' uses uppercase letters while repo paths require lowercase '${input.normalizedRegion}.json'."
      appFixes += "Normalize device/region inputs to lowercase before fetching or storing in manifest entries."
    }
    if (input.rawDeviceInput.isNotBlank() && input.rawDeviceInput.trim() != input.rawDeviceInput.trim().lowercase(Locale.US)) {
      val exactDisplayMatch =
        matchedDevice?.displayName?.equals(input.rawDeviceInput.trim(), ignoreCase = true) == true
      if (!exactDisplayMatch) {
        appReasons +=
          "Device input '${input.rawDeviceInput}' uses uppercase casing; GitHub raw paths are case-sensitive ('${input.resolvedDevice}')."
        appFixes += "Use lowercase codename '${input.resolvedDevice}' for paths and manifest device fields."
      }
    }
    val manifestCaseMismatches =
      input.manifestReleases.filter { rel ->
        rel.device.trim() != rel.device.trim().lowercase(Locale.US) ||
          rel.region.trim() != rel.region.trim().lowercase(Locale.US)
      }
    if (manifestCaseMismatches.isNotEmpty()) {
      githubReasons +=
        "Manifest has uppercase device/region fields (${manifestCaseMismatches.first().device}/${manifestCaseMismatches.first().region})."
      githubFixes += "Use lowercase device and region identifiers in '$manifestPath'."
    }

    // 5. Integrity / schema validation checks on manifest entries (GITHUB_ISSUE).
    val invalidReleases =
      input.manifestReleases.mapNotNull { rel ->
        when (val check = OtaIntegrityGuard.validateReleaseForUserDownload(rel)) {
          is IntegrityCheckResult.Valid -> null
          is IntegrityCheckResult.Blocked -> "${rel.releaseId}: ${check.reason}"
        }
      }
    if (invalidReleases.isNotEmpty() && input.resolution !is UpdateResolution.UpdateAvailable) {
      githubReasons +=
        "Manifest entries failed integrity validation (${invalidReleases.take(2).joinToString(" | ")})."
      githubFixes +=
        "Fix empty/non-HTTPS direct_url, size_bytes <= 0, or placeholder/empty SHA-256 (e3b0c442...) in '$manifestPath'."
    }

    // 6. Conflicting metadata between releases/ and releases/downloads/ (BOTH).
    val feedPackages = input.userDownloadFeed?.packages.orEmpty()
    if (input.manifestReleases.isNotEmpty() && feedPackages.isNotEmpty()) {
      val manifestById = input.manifestReleases.associateBy { it.releaseId }
      val conflicts = mutableListOf<String>()
      for (pkg in feedPackages) {
        val m = manifestById[pkg.releaseId] ?: continue
        if (pkg.sha256.isNotBlank() && m.sha256.isNotBlank() && !pkg.sha256.equals(m.sha256, ignoreCase = true)) {
          conflicts += "SHA-256 mismatch on ${pkg.releaseId}"
        }
        if (pkg.sizeBytes > 0L && m.sizeBytes > 0L && pkg.sizeBytes != m.sizeBytes) {
          conflicts += "size_bytes mismatch on ${pkg.releaseId} (manifest=${m.sizeBytes}, feed=${pkg.sizeBytes})"
        }
        if (pkg.downloadUrl.isNotBlank() && m.url.isNotBlank() && pkg.downloadUrl.trim() != m.url.trim()) {
          conflicts += "direct_url mismatch on ${pkg.releaseId}"
        }
      }
      val missingInFeed =
        input.manifestReleases
          .filter { it.status == ReleaseStatus.ACTIVE && !it.halted }
          .map { it.releaseId }
          .filter { id -> feedPackages.none { it.releaseId == id } }
      if (conflicts.isNotEmpty()) {
        sawPartialOrConflictBoth = true
        githubReasons += "Metadata conflict between '$manifestPath' and '$feedPath': ${conflicts.take(2).joinToString("; ")}."
        appReasons += "User feed validation compares both sources and may block or pick mismatched download metadata."
        githubFixes += "Re-commit both '$manifestPath' and '$feedPath' together from the same release record."
      } else if (missingInFeed.isNotEmpty()) {
        sawPartialOrConflictBoth = true
        githubReasons += "Active manifest release(s) missing from '$feedPath': ${missingInFeed.take(3).joinToString()}."
        appReasons += "App may fall back to synthesized entries or miss updated direct download flags."
        githubFixes += "Regenerate '$feedPath' so every active release in '$manifestPath' has a matching feed entry."
      }
    }

    // 7. Stale cache check (APP_ISSUE).
    if (input.servedStaleCache) {
      appReasons += "App served a stale cached snapshot after a temporary network/CDN error, so newer commits may be hidden."
      appFixes += "Turn on Force Fresh Check (cacheBust) and re-run Check for updates once online."
    }

    // 8. Channel / track mismatch, build comparison, rollout slab %, UI hiding (APP_ISSUE).
    val targetChannel = input.selectedChannel ?: ReleaseChannel.STABLE
    val activeDeviceReleases =
      input.manifestReleases.filter { rel ->
        !rel.halted &&
          rel.status == ReleaseStatus.ACTIVE &&
          rel.region.trim().equals(input.normalizedRegion, ignoreCase = true)
      }
    if (input.resolution !is UpdateResolution.UpdateAvailable && activeDeviceReleases.isNotEmpty()) {
      val onOtherChannels = activeDeviceReleases.filter { it.channel != targetChannel }
      val onSelectedChannel = activeDeviceReleases.filter { it.channel == targetChannel }
      if (onSelectedChannel.isEmpty() && onOtherChannels.isNotEmpty()) {
        val channelsPresent = onOtherChannels.map { it.channel.label }.distinct().joinToString()
        appReasons +=
          "Track/channel mismatch: User check filters for '${targetChannel.label}', while active release(s) exist on: $channelsPresent."
        appFixes +=
          "Either switch to the matching track (overflow menu ⋮) or publish the build on '${targetChannel.label}'."
      }
      if (onSelectedChannel.isNotEmpty()) {
        val outsideSlab =
          onSelectedChannel.filter { !it.rolloutSlab.containsBucket(input.clientBucket) }
        if (outsideSlab.size == onSelectedChannel.size) {
          val windows = outsideSlab.map { it.rolloutSlab.formattedWindow() }.distinct().joinToString()
          appReasons +=
            "Rollout slab mismatch: device bucket ${input.clientBucket}% is outside published window(s) $windows."
          appFixes += "Promote rollout slab toward 0–100% or test with a bucket inside $windows."
        }
        val currNum = input.currentIncremental.trim().toIntOrNull()
        val olderOrEqualTargets =
          if (currNum != null) {
            onSelectedChannel.filter { rel ->
              val targetNum = rel.toIncremental.trim().toIntOrNull()
              targetNum != null && targetNum <= currNum
            }
          } else {
            emptyList()
          }
        if (currNum != null && olderOrEqualTargets.size == onSelectedChannel.size) {
          val targets = olderOrEqualTargets.map { it.toIncremental }.distinct().joinToString()
          appReasons +=
            "Build comparison blocked match: currentIncremental '$currNum' is >= target to_incremental ($targets)."
          appFixes +=
            "Check phone build number vs manifest to_incremental (or bump to_incremental if releasing a newer build)."
        }
      }
    }

    if (input.resolution is UpdateResolution.BuildHalted) {
      githubReasons += "Safety guard halted download: ${input.resolution.reasonSummary}"
      githubFixes += "Verify the release artifact URL, HTTPS scheme, file size (> 0), and non-empty SHA-256 checksum."
    }

    if (input.uiHidingValidMatch) {
      appReasons += "A valid update matched in resolver/manifest, but UI track/approval gating hid it from the card."
      appFixes += "Check Beta approval status, active track selection, and /user card visibility rules."
    }

    val isUpdateAvailable = input.resolution is UpdateResolution.UpdateAvailable
    val hasGithub = githubReasons.isNotEmpty()
    val hasApp = appReasons.isNotEmpty()

    val verdict =
      when {
        isUpdateAvailable && !hasGithub && !hasApp && !sawPartialOrConflictBoth ->
          RootCauseVerdict.HEALTHY
        sawPartialOrConflictBoth || (hasGithub && hasApp) ->
          RootCauseVerdict.BOTH
        hasGithub -> RootCauseVerdict.GITHUB_ISSUE
        hasApp -> RootCauseVerdict.APP_ISSUE
        isUpdateAvailable -> RootCauseVerdict.HEALTHY
        input.manifestReleases.isEmpty() && input.userDownloadFeed == null ->
          RootCauseVerdict.GITHUB_ISSUE
        else -> RootCauseVerdict.UNKNOWN
      }

    val (summaryEn, summaryUr) =
      buildBilingualSummary(
        verdict = verdict,
        resolution = input.resolution,
        githubReasons = githubReasons,
        appReasons = appReasons,
      )

    val allReasons = (githubReasons + appReasons).distinct().ifEmpty {
      if (isUpdateAvailable) {
        val primary = input.resolution.primaryRelease
        listOf("Verified ${primary.channel.label} release ${primary.fromIncremental} → ${primary.toIncremental} passed manifest, feed, and integrity checks.")
      } else {
        listOf("No specific fault signature was triggered; inspect raw trace events below.")
      }
    }
    val allFixes = (githubFixes + appFixes).distinct().ifEmpty {
      if (isUpdateAvailable) {
        listOf("No fix required. Ready for download.")
      } else {
        listOf("Copy this diagnostic report and inspect the latest GitHub commit and /user query inputs.")
      }
    }

    return DiagnosticClassification(
      verdict = verdict,
      summaryEn = summaryEn,
      summaryUr = summaryUr,
      reasons = allReasons,
      recommendedFixes = allFixes,
      source = input.source,
      repoSummary = repoSummary,
      querySummary = querySummary,
      checkedAtUtc = OtaDiagnosticLogger.nowUtcIso(),
    )
  }

  private fun buildBilingualSummary(
    verdict: RootCauseVerdict,
    resolution: UpdateResolution?,
    githubReasons: List<String>,
    appReasons: List<String>,
  ): Pair<String, String> =
    when (verdict) {
      RootCauseVerdict.HEALTHY -> {
        val primary = (resolution as? UpdateResolution.UpdateAvailable)?.primaryRelease
        val relLabel = primary?.let { "${it.fromIncremental} → ${it.toIncremental} (${it.channel.label})" } ?: "verified build"
        "Update detected cleanly ($relLabel) — GitHub and app checks passed." to
          "اپ ڈیٹ درست طریقے سے مل گئی ہے ($relLabel) — GitHub اور ایپ دونوں چیک پاس ہیں۔"
      }
      RootCauseVerdict.GITHUB_ISSUE -> {
        val lead = githubReasons.firstOrNull() ?: "Repository file, registry, or manifest check failed."
        "GitHub/Repo issue: $lead" to
          "یہ مسئلہ GitHub یا ریپو فائل کی وجہ سے ہے: غلط/غائب فائل، active=false، rate limit، یا invalid manifest۔"
      }
      RootCauseVerdict.APP_ISSUE -> {
        val lead = appReasons.firstOrNull() ?: "Client filter, cache, or build comparison hid the update."
        "App/Client issue: $lead" to
          "یہ مسئلہ ایپ کے فلٹر یا کیش کی وجہ سے ہے: channel/track mismatch، stale cache، rollout slab، یا build نمبر کا فرق۔"
      }
      RootCauseVerdict.BOTH ->
        "Both GitHub and App issues detected (partial sync or conflicting metadata plus client checks)." to
          "GitHub اور ایپ دونوں میں مسئلہ ہے: releases/ اور downloads/ میں فرق یا نامکمل sync کے ساتھ ایپ چیک بھی اثر انداز ہے۔"
      RootCauseVerdict.UNKNOWN ->
        "No matching update found yet; review the live HTTP trace below." to
          "ابھی کوئی واضح وجہ نہیں ملی؛ نیچے موجود لائیو HTTP لاگز دیکھیں۔"
    }
}
