package com.example

import com.example.data.model.NextOsConfig
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.domain.AuditSeverity
import com.example.domain.NextOsManifestAuditor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NextOsAuditorTest {

  private val validSha = "f6439402ab78d9613b3da41a7b98cf0218ec2b801afa84b530e381a77282e076"

  @Test
  fun `nextOsConfig exposes V5 SP10 build 110 and official endpoint`() {
    assertEquals("NextOS", NextOsConfig.APP_NAME)
    assertEquals("1.2.0-canary.1", NextOsConfig.DISPLAY_VERSION)
    assertEquals(120, NextOsConfig.VERSION_CODE)
    assertEquals("https://generativelanguage.googleapis.com", NextOsConfig.DEFAULT_GEMINI_ENDPOINT)
    assertEquals(validSha, NextOsConfig.OFFICIAL_RELEASE_SHA256)
  }

  @Test
  fun `auditor accepts healthy active full ROM release`() {
    val release =
      OtaRelease(
        releaseId = "r1",
        device = "clx1",
        region = "global",
        channel = ReleaseChannel.STABLE,
        fromIncremental = "",
        toIncremental = "510",
        packageType = PackageType.FULL,
        status = ReleaseStatus.ACTIVE,
        url = "https://example.com/NextOS-510-full.zip",
        sizeBytes = 1_500_000_000L,
        sha256 = validSha,
      )

    val report = NextOsManifestAuditor.audit(listOf(release))
    assertTrue(report.isHealthy)
    assertEquals(1, report.groupCount)
    assertEquals(0, report.errorCount)
    assertEquals(0, report.warningCount)
    assertEquals(1, report.activeCount)
  }

  @Test
  fun `auditor flags insecure url invalid sha and missing full rom fallback`() {
    val release =
      OtaRelease(
        releaseId = "r2",
        device = "clx1",
        region = "in",
        channel = ReleaseChannel.STABLE,
        fromIncremental = "",
        toIncremental = "510",
        packageType = PackageType.INCREMENTAL,
        status = ReleaseStatus.ACTIVE,
        url = "http://insecure.example.com/inc.zip",
        sizeBytes = 250_000_000L,
        sha256 = "not-a-sha",
      )

    val report = NextOsManifestAuditor.audit(listOf(release))
    assertFalse(report.isHealthy)
    assertEquals(2, report.findings.count { it.severity == AuditSeverity.ERROR })
    assertEquals(2, report.findings.count { it.severity == AuditSeverity.WARNING })
  }
}
