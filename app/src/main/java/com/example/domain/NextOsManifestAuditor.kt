package com.example.domain

import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseStatus

/**
 * Severity classification for NextOS release health findings.
 */
enum class AuditSeverity {
  ERROR,
  WARNING,
  INFO,
}

data class NextOsAuditFinding(
  val severity: AuditSeverity,
  val scope: String,
  val message: String,
)

data class NextOsAuditReport(
  val groupCount: Int,
  val releaseCount: Int,
  val activeCount: Int,
  val findings: List<NextOsAuditFinding>,
) {
  val errorCount: Int
    get() = findings.count { it.severity == AuditSeverity.ERROR }

  val warningCount: Int
    get() = findings.count { it.severity == AuditSeverity.WARNING }

  val isHealthy: Boolean
    get() = errorCount == 0
}

/**
 * Fast, pure-Kotlin release auditor shared across the NextOS Developer Studio.
 */
object NextOsManifestAuditor {
  private val sha256Regex = Regex("^[a-fA-F0-9]{64}$")

  fun audit(releases: List<OtaRelease>): NextOsAuditReport {
    val findings = mutableListOf<NextOsAuditFinding>()
    val grouped = releases.groupBy { it.device.trim().lowercase() to it.region.trim().lowercase() }
    var activeReleases = 0

    for ((pair, groupReleases) in grouped) {
      val (device, region) = pair
      val scopePrefix = "${device.ifBlank { "unset" }}/${region.ifBlank { "unset" }}"
      if (device.isBlank() || region.isBlank()) {
        findings +=
          NextOsAuditFinding(
            severity = AuditSeverity.ERROR,
            scope = scopePrefix,
            message = "Release group is missing device codename or region.",
          )
      }

      val seenTargets = mutableSetOf<String>()
      var hasActiveFullRom = false

      for (release in groupReleases) {
        val relScope = "$scopePrefix:${release.toIncremental.ifBlank { release.releaseId }}"
        if (release.status == ReleaseStatus.ACTIVE && !release.halted) {
          activeReleases++
          if (release.packageType == PackageType.FULL) {
            hasActiveFullRom = true
          }
        }

        val targetKey = "${release.toIncremental.trim()}:${release.channel.name}:${release.packageType.name}"
        if (release.toIncremental.isNotBlank() && !seenTargets.add(targetKey)) {
          findings +=
            NextOsAuditFinding(
              severity = AuditSeverity.WARNING,
              scope = relScope,
              message = "Duplicate target build '${release.toIncremental}' on ${release.channel.label}.",
            )
        }

        if (release.url.isBlank()) {
          findings +=
            NextOsAuditFinding(
              severity = AuditSeverity.ERROR,
              scope = relScope,
              message = "Download URL is empty.",
            )
        } else if (!release.url.startsWith("https://", ignoreCase = true)) {
          findings +=
            NextOsAuditFinding(
              severity = AuditSeverity.ERROR,
              scope = relScope,
              message = "Download URL must use HTTPS.",
            )
        }

        if (release.sha256.isBlank()) {
          findings +=
            NextOsAuditFinding(
              severity = AuditSeverity.ERROR,
              scope = relScope,
              message = "SHA-256 checksum is missing.",
            )
        } else if (!sha256Regex.matches(release.sha256.trim())) {
          findings +=
            NextOsAuditFinding(
              severity = AuditSeverity.ERROR,
              scope = relScope,
              message = "SHA-256 checksum is not a valid 64-character hex digest.",
            )
        }

        if (release.packageType == PackageType.INCREMENTAL && release.fromIncremental.isBlank()) {
          findings +=
            NextOsAuditFinding(
              severity = AuditSeverity.WARNING,
              scope = relScope,
              message = "Incremental package should define a source fromIncremental.",
            )
        }
      }

      if (groupReleases.isNotEmpty() && !hasActiveFullRom) {
        findings +=
          NextOsAuditFinding(
            severity = AuditSeverity.WARNING,
            scope = scopePrefix,
            message = "No active Full ROM fallback found for recovery or fresh installs.",
          )
      }
    }

    return NextOsAuditReport(
      groupCount = grouped.size,
      releaseCount = releases.size,
      activeCount = activeReleases,
      findings = findings,
    )
  }
}
