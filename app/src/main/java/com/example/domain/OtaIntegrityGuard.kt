package com.example.domain

import com.example.data.model.OtaRelease
import com.example.data.model.ReleaseStatus
import com.example.data.model.UserDownloadPackage
import com.example.util.Formatters

sealed class IntegrityCheckResult {
  data object Valid : IntegrityCheckResult()

  data class Blocked(
    val statusLabel: String,
    val reason: String,
  ) : IntegrityCheckResult()
}

/**
 * Strict pre-download validator for User Mode manifests and user_downloads.v1 feeds.
 * Blocks empty/invalid/non-HTTPS direct_url, non-positive size, malformed SHA-256,
 * and empty-file placeholder SHA-256 (e3b0c442...) before any download begins.
 */
object OtaIntegrityGuard {

  const val STATUS_INTEGRITY_BLOCKED = "INTEGRITY BLOCKED"

  fun validateReleaseForUserDownload(
    release: OtaRelease,
    directUrlOverride: String? = null,
    requireHttps: Boolean = true,
    clientBucket: Int? = null,
  ): IntegrityCheckResult {
    if (release.halted) {
      return IntegrityCheckResult.Blocked(
        statusLabel = "KILL-SWITCH HALTED",
        reason = release.haltReason.ifBlank { "Build ${release.toIncremental} halted by release engineering." },
      )
    }
    if (!release.status.isPublished) {
      return IntegrityCheckResult.Blocked(
        statusLabel = release.status.label.uppercase(),
        reason = "Release ${release.toIncremental} is currently ${release.status.label.lowercase()} (must be published).",
      )
    }
    if (clientBucket != null && !release.rolloutSlab.containsBucket(clientBucket)) {
      return IntegrityCheckResult.Blocked(
        statusLabel = "NOT IN BATCH",
        reason = "Device bucket ${clientBucket.coerceIn(0, 99)}% is outside batch window ${release.rolloutSlab.formattedWindow()}.",
      )
    }
    val effectiveUrl = (directUrlOverride ?: release.url).trim()
    return validateArtifactFields(
      directUrl = effectiveUrl,
      sizeBytes = release.sizeBytes,
      sha256 = release.sha256,
      requireHttps = requireHttps,
      label = release.releaseId.ifBlank { release.toIncremental },
    )
  }

  fun validateFeedPackage(
    pkg: UserDownloadPackage,
    requireHttps: Boolean = true,
  ): IntegrityCheckResult {
    if (!pkg.available) {
      return IntegrityCheckResult.Blocked(
        statusLabel = STATUS_INTEGRITY_BLOCKED,
        reason = "Package '${pkg.releaseId}' is marked unavailable.",
      )
    }
    return validateArtifactFields(
      directUrl = pkg.downloadUrl.trim(),
      sizeBytes = pkg.sizeBytes,
      sha256 = pkg.sha256,
      requireHttps = requireHttps,
      label = pkg.releaseId.ifBlank { pkg.toIncremental },
    )
  }

  fun validateArtifactFields(
    directUrl: String,
    sizeBytes: Long,
    sha256: String,
    requireHttps: Boolean = true,
    label: String = "release",
  ): IntegrityCheckResult {
    val cleanUrl = directUrl.trim()
    if (cleanUrl.isEmpty()) {
      return IntegrityCheckResult.Blocked(
        statusLabel = STATUS_INTEGRITY_BLOCKED,
        reason = "Blocked '$label': empty or missing direct_url.",
      )
    }
    if (!Formatters.isValidHttpUrl(cleanUrl)) {
      return IntegrityCheckResult.Blocked(
        statusLabel = STATUS_INTEGRITY_BLOCKED,
        reason = "Blocked '$label': invalid download URL '$cleanUrl'.",
      )
    }
    if (requireHttps && !Formatters.isValidHttpsUrl(cleanUrl)) {
      return IntegrityCheckResult.Blocked(
        statusLabel = STATUS_INTEGRITY_BLOCKED,
        reason = "Blocked '$label': non-HTTPS download URL rejected for User Mode ('$cleanUrl').",
      )
    }
    if (sizeBytes <= 0L) {
      return IntegrityCheckResult.Blocked(
        statusLabel = STATUS_INTEGRITY_BLOCKED,
        reason = "Blocked '$label': invalid package size ($sizeBytes bytes); must be > 0.",
      )
    }
    val cleanSha = sha256.trim()
    if (!Formatters.isValidSha256(cleanSha)) {
      return IntegrityCheckResult.Blocked(
        statusLabel = STATUS_INTEGRITY_BLOCKED,
        reason = "Blocked '$label': missing or malformed 64-character SHA-256 checksum.",
      )
    }
    if (Formatters.isEmptyFileSha256(cleanSha)) {
      return IntegrityCheckResult.Blocked(
        statusLabel = STATUS_INTEGRITY_BLOCKED,
        reason = "Blocked '$label': empty-file SHA-256 (e3b0c442...) indicates a placeholder or empty artifact.",
      )
    }
    return IntegrityCheckResult.Valid
  }

  /**
   * Guards a resolved User Mode outcome before download UI or download manager attachment.
   * Any malformed, non-HTTPS, zero-size, or empty-file-SHA-256 primary build is converted into
   * [UpdateResolution.BuildHalted]. Invalid alternate Full ROM fallbacks are dropped safely.
   */
  fun guardUserDownloadResolution(
    resolution: UpdateResolution,
    requireHttps: Boolean = true,
    clientBucket: Int? = null,
  ): UpdateResolution {
    if (resolution !is UpdateResolution.UpdateAvailable) return resolution

    val primaryCheck =
      validateReleaseForUserDownload(
        release = resolution.primaryRelease,
        requireHttps = requireHttps,
        clientBucket = clientBucket,
      )
    if (primaryCheck is IntegrityCheckResult.Blocked) {
      val rel = resolution.primaryRelease
      return if (primaryCheck.statusLabel == "NOT IN BATCH" && clientBucket != null) {
        UpdateResolution.StagedNotInSlab(
          heldReleases = listOf(rel),
          clientBucket = clientBucket.coerceIn(0, 99),
          reasonSummary = primaryCheck.reason,
          trace =
            resolution.trace +
              TraceStep(
                releaseId = rel.releaseId,
                packageType = rel.packageType,
                routeLabel = "${rel.fromIncremental} -> ${rel.toIncremental}",
                passed = false,
                reason = primaryCheck.reason,
              ),
        )
      } else {
        UpdateResolution.BuildHalted(
          haltedReleases = listOf(rel),
          statusLabel = primaryCheck.statusLabel,
          reasonSummary = primaryCheck.reason,
          trace =
            resolution.trace +
              TraceStep(
                releaseId = rel.releaseId,
                packageType = rel.packageType,
                routeLabel = "${rel.fromIncremental} -> ${rel.toIncremental}",
                passed = false,
                reason = primaryCheck.reason,
              ),
        )
      }
    }

    val safeAlternate =
      resolution.alternateFullRelease?.takeIf { alt ->
        validateReleaseForUserDownload(alt, requireHttps = requireHttps, clientBucket = clientBucket) is IntegrityCheckResult.Valid
      }
    return if (safeAlternate == resolution.alternateFullRelease) {
      resolution
    } else {
      resolution.copy(alternateFullRelease = safeAlternate)
    }
  }
}
