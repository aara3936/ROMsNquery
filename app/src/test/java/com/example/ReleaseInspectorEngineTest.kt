package com.example

import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.data.model.RolloutSlab
import com.example.domain.InspectorSeverity
import com.example.domain.ReleaseInspectorEngine
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReleaseInspectorEngineTest {

  private val validSha = "f6439402ab78d9613b3da41a7b98cf0218ec2b801afa84b530e381a77282e076"

  private fun sampleRelease(
    id: String = "nextos-dev1-global-101",
    url: String = "https://cdn.example.org/nextos-101.zip",
    sha: String = validSha,
    size: Long = 1_024L,
    battery: Int = 30,
    from: String = "100",
    to: String = "101",
    slab: RolloutSlab = RolloutSlab(0, 100),
    changelog: String = "Security patch update",
  ) = OtaRelease(
    releaseId = id,
    device = "device1",
    region = "global",
    channel = ReleaseChannel.STABLE,
    fromIncremental = from,
    toIncremental = to,
    packageType = PackageType.INCREMENTAL,
    rolloutSlab = slab,
    batteryMinPercent = battery,
    url = url,
    sizeBytes = size,
    sha256 = sha,
    changelog = changelog,
  )

  @Test
  fun auditReleases_emptyInput_returnsCleanEmptyReport() {
    val report = ReleaseInspectorEngine.auditReleases(emptyList())
    assertEquals(0, report.totalReleases)
    assertEquals(0, report.errorCount)
    assertTrue(report.isPublishSafe)
  }

  @Test
  fun auditReleases_validRelease_passesSafely() {
    val report = ReleaseInspectorEngine.auditReleases(listOf(sampleRelease()))
    assertEquals(1, report.totalReleases)
    assertEquals(0, report.errorCount)
    assertEquals(0, report.warningCount)
    assertEquals(1, report.passCount)
    assertTrue(report.isPublishSafe)
  }

  @Test
  fun auditReleases_catchesHttpBadShaZeroSizeLowBatteryDuplicateAndOverlap() {
    val r1 = sampleRelease(
      id = "dup-id",
      url = "http://insecure.example.org/a.zip",
      sha = "not-a-hash",
      size = 0L,
      battery = 15,
      changelog = "",
    )
    val r2 = sampleRelease(
      id = "dup-id",
      to = "102",
    )
    val report = ReleaseInspectorEngine.auditReleases(listOf(r1, r2))
    assertFalse(report.isPublishSafe)
    assertTrue(report.findings.any { it.category == "HTTPS URL" && it.severity == InspectorSeverity.ERROR })
    assertTrue(report.findings.any { it.category == "SHA-256" && it.severity == InspectorSeverity.ERROR })
    assertTrue(report.findings.any { it.category == "Package Size" && it.severity == InspectorSeverity.ERROR })
    assertTrue(report.findings.any { it.category == "Duplicate ID" && it.severity == InspectorSeverity.ERROR })
    assertTrue(report.findings.any { it.category == "Battery Safety" && it.severity == InspectorSeverity.WARNING })
    assertTrue(report.findings.any { it.category == "Release Notes" && it.severity == InspectorSeverity.WARNING })
    assertTrue(report.findings.any { it.category == "Route Overlap" && it.severity == InspectorSeverity.WARNING })
  }

  @Test
  fun validateHttpsUrl_rejectsBlankMalformedAndNonHttps() {
    assertTrue(ReleaseInspectorEngine.validateHttpsUrl("").orEmpty().isNotBlank())
    assertTrue(ReleaseInspectorEngine.validateHttpsUrl("http://a.org/f.zip").orEmpty().contains("HTTPS"))
    assertTrue(ReleaseInspectorEngine.validateHttpsUrl("ftp://a.org/f.zip").orEmpty().contains("HTTPS"))
    assertTrue(ReleaseInspectorEngine.validateHttpsUrl("not a url").orEmpty().isNotBlank())
    assertNull(ReleaseInspectorEngine.validateHttpsUrl("https://cdn.example.org/f.zip"))
  }

  @Test
  fun probeReleaseUrl_rejectsNonHttpsImmediatelyWithoutNetworkCall() = runBlocking {
    val result = ReleaseInspectorEngine.probeReleaseUrl(sampleRelease(url = "http://example.org/f.zip"))
    assertFalse(result.reachable)
    assertNull(result.httpCode)
    assertTrue(result.detail.contains("HTTPS"))
  }

  @Test
  fun formatStructuredReleaseJson_groupsSectionsCleanly() {
    val json = ReleaseInspectorEngine.formatStructuredReleaseJson(sampleRelease())
    val obj = JSONObject(json)
    assertTrue(obj.getString("schema").startsWith("nextos.release.preview.v"))
    assertEquals("nextos-dev1-global-101", obj.getJSONObject("meta").getString("release_id"))
    assertEquals("device1", obj.getJSONObject("target").getString("device"))
    assertEquals(30, obj.getJSONObject("compatibility").getInt("battery_min_percent"))
    assertTrue(obj.getJSONObject("integrity").getBoolean("https_only"))
    assertEquals(100, obj.getJSONObject("rollout").getInt("max_percent"))
    assertEquals("Security patch update", obj.getJSONObject("notes").getString("summary"))
  }

  @Test
  fun formatRedactedAuditSummary_redactsSecrets() {
    val r = sampleRelease(url = "https://cdn.example.org/ghp_1234567890abcdefghijklmnop.zip")
    val report = ReleaseInspectorEngine.auditReleases(listOf(r))
    val summary = ReleaseInspectorEngine.formatRedactedAuditSummary(report)
    assertTrue(summary.contains("NextOS Pre-Flight Audit Summary"))
    assertFalse(summary.contains("ghp_1234567890abcdefghijklmnop"))
  }

  @Test
  fun probeReleaseUrl_handlesLocalServerGracefully() = runBlocking {
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    val port = server.address.port
    server.createContext("/ok") { ex ->
      ex.responseHeaders.add("Content-Length", "1024")
      ex.sendResponseHeaders(200, -1)
      ex.close()
    }
    server.start()
    try {
      // Our HTTPS-only guard intentionally blocks plain http:// URLs even on loopback.
      val res = ReleaseInspectorEngine.probeReleaseUrl(
        sampleRelease(url = "http://127.0.0.1:$port/ok"),
        client = OkHttpClient(),
      )
      assertFalse(res.reachable)
      assertTrue(res.detail.contains("HTTPS"))
    } finally {
      server.stop(0)
    }
  }
}
