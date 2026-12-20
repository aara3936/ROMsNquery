package com.example

import com.example.data.json.OtaJsonCodec
import com.example.data.model.GitHubConfig
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.UserDownloadPackage
import com.example.data.network.GitHubOtaClient
import com.example.domain.IntegrityCheckResult
import com.example.domain.OtaIntegrityGuard
import com.example.domain.UpdateResolution
import com.example.util.Formatters
import java.io.IOException
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloudSyncAndIntegrityGuardTest {

  private val validSha = "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789"
  private val validHttpsUrl = "https://cdn.example.org/roms/ota_lava_in_105.zip"
  private val validSize = 1_500_000_000L

  private fun validRelease(id: String = "lava-in-full-105") =
    OtaRelease(
      releaseId = id,
      buildId = "AP3A.261220.001",
      device = "lava",
      region = "in",
      channel = ReleaseChannel.STABLE,
      fromIncremental = "*",
      toIncremental = "105",
      packageType = PackageType.FULL,
      status = ReleaseStatus.ACTIVE,
      halted = false,
      url = validHttpsUrl,
      sizeBytes = validSize,
      sha256 = validSha,
    )

  @Test
  fun integrityGuard_blocksMalformedNonHttpsZeroSizeAndEmptyShaAsBuildHalted() {
    assertTrue(OtaIntegrityGuard.validateReleaseForUserDownload(validRelease()) is IntegrityCheckResult.Valid)

    val cases =
      listOf(
        "empty direct_url" to validRelease().copy(url = ""),
        "invalid url" to validRelease().copy(url = "https://"),
        "non-HTTPS http url" to validRelease().copy(url = "http://cdn.example.org/roms/ota.zip"),
        "zero size" to validRelease().copy(sizeBytes = 0L),
        "negative size" to validRelease().copy(sizeBytes = -1024L),
        "malformed sha256" to validRelease().copy(sha256 = "not-a-sha"),
        "empty-file sha256" to validRelease().copy(sha256 = Formatters.EMPTY_FILE_SHA256),
      )

    for ((label, badRelease) in cases) {
      val check = OtaIntegrityGuard.validateReleaseForUserDownload(badRelease)
      assertTrue("Expected Blocked for $label, got $check", check is IntegrityCheckResult.Blocked)

      val rawRes =
        UpdateResolution.UpdateAvailable(
          primaryRelease = badRelease,
          alternateFullRelease = null,
          matchReason = "raw match",
          oemDiagnostics = emptyList(),
          trace = emptyList(),
        )
      val guarded = OtaIntegrityGuard.guardUserDownloadResolution(rawRes)
      assertTrue("Expected BuildHalted for $label, got $guarded", guarded is UpdateResolution.BuildHalted)
      val halted = guarded as UpdateResolution.BuildHalted
      assertEquals(OtaIntegrityGuard.STATUS_INTEGRITY_BLOCKED, halted.statusLabel)
      assertTrue(halted.reasonSummary.isNotBlank())
      assertEquals(1, halted.trace.size)
    }

    // Empty-file SHA-256 is also blocked by OtaJsonCodec downloadability filter
    assertFalse(OtaJsonCodec.isUserDownloadAvailable(validRelease().copy(sha256 = Formatters.EMPTY_FILE_SHA256)))
    val feedJson =
      OtaJsonCodec.serializeUserDownloadFeed(
        device = "lava",
        region = "in",
        releases = listOf(validRelease().copy(sha256 = Formatters.EMPTY_FILE_SHA256)),
      )
    assertTrue(OtaJsonCodec.parseUserDownloadFeed(feedJson).getOrThrow().packages.isEmpty())
  }

  @Test
  fun integrityGuard_validatesFeedPackageAndDropsInvalidAlternateFullFallback() {
    val badAlt = validRelease("bad-alt").copy(url = "http://insecure.example.org/rom.zip")
    val guarded =
      OtaIntegrityGuard.guardUserDownloadResolution(
        UpdateResolution.UpdateAvailable(
          primaryRelease = validRelease("good-primary"),
          alternateFullRelease = badAlt,
          matchReason = "ok",
          oemDiagnostics = emptyList(),
          trace = emptyList(),
        )
      )
    assertTrue(guarded is UpdateResolution.UpdateAvailable)
    assertNull((guarded as UpdateResolution.UpdateAvailable).alternateFullRelease)

    val badPkg =
      UserDownloadPackage(
        releaseId = "bad-pkg",
        device = "lava",
        region = "in",
        packageType = PackageType.FULL,
        fromIncremental = "*",
        toIncremental = "105",
        fileName = "ota.zip",
        downloadUrl = "https://0.198727777.ROMS/9288.o",
        sizeBytes = 5_000_000_000L,
        sha256 = Formatters.EMPTY_FILE_SHA256,
        available = true,
      )
    val pkgCheck = OtaIntegrityGuard.validateFeedPackage(badPkg)
    assertTrue(pkgCheck is IntegrityCheckResult.Blocked)
    assertTrue((pkgCheck as IntegrityCheckResult.Blocked).reason.contains("e3b0c442"))
  }

  @Test
  fun cloudReader_sendsEtagAndLastModified_handles304_andFallsBackToVerifiedSnapshotOnErrors() =
    runTest {
      val cfg = GitHubConfig(owner = "aara3936", repo = "ROMsNquery", branch = "main", dataRoot = "releases")
      val cacheKey = "https://mock.raw.test/aara3936/ROMsNquery/main/releases/lava/in.json"
      val validJsonV1 = OtaJsonCodec.serializeReleases(listOf(validRelease("lava-in-full-105")))
      val validJsonV2 = OtaJsonCodec.serializeReleases(listOf(validRelease("lava-in-full-106").copy(toIncremental = "106")))

      var mode = "OK_V1"
      var lastIfNoneMatch: String? = null
      var lastIfModifiedSince: String? = null

      val mockHttp =
        OkHttpClient.Builder()
          .addInterceptor(
            Interceptor { chain ->
              val req = chain.request()
              lastIfNoneMatch = req.header("If-None-Match")
              lastIfModifiedSince = req.header("If-Modified-Since")
              when (mode) {
                "OK_V1" ->
                  Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("ETag", "\"etag-v1\"")
                    .header("Last-Modified", "Sun, 20 Dec 2026 12:00:00 GMT")
                    .body(validJsonV1.toResponseBody("application/json".toMediaType()))
                    .build()
                "NOT_MODIFIED" ->
                  Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(304)
                    .message("Not Modified")
                    .body("".toResponseBody(null))
                    .build()
                "ERROR_503" ->
                  Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(503)
                    .message("Service Unavailable")
                    .body("temporary outage".toResponseBody("text/plain".toMediaType()))
                    .build()
                "IO_OFFLINE" -> throw IOException("Simulated network offline")
                "CORRUPT_200" ->
                  Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("<html>bad gateway proxy page</html>".toResponseBody("text/html".toMediaType()))
                    .build()
                else ->
                  Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("ETag", "\"etag-v2\"")
                    .header("Last-Modified", "Sun, 20 Dec 2026 13:00:00 GMT")
                    .body(validJsonV2.toResponseBody("application/json".toMediaType()))
                    .build()
              }
            }
          )
          .build()

      val client =
        GitHubOtaClient(
          okHttpClient = mockHttp,
          apiBaseUrl = "https://mock.api.test",
          rawBaseUrl = "https://mock.raw.test",
        )

      // 1. First verified fetch populates ETag + Last-Modified cache
      val r1 = client.fetchRawManifest(cfg, "lava", "in", cacheBust = false).getOrThrow()
      assertEquals("lava-in-full-105", r1.second.first().releaseId)
      val snap1 = client.getCachedSnapshot(cacheKey)
      assertNotNull(snap1)
      assertEquals("\"etag-v1\"", snap1?.etag)
      assertEquals("Sun, 20 Dec 2026 12:00:00 GMT", snap1?.lastModified)
      assertFalse(client.isStaleFallbackActive(cacheKey))

      // 2. Conditional fetch sends If-None-Match + If-Modified-Since and honors 304
      mode = "NOT_MODIFIED"
      val r2 = client.fetchRawManifest(cfg, "lava", "in", cacheBust = false).getOrThrow()
      assertEquals("\"etag-v1\"", lastIfNoneMatch)
      assertEquals("Sun, 20 Dec 2026 12:00:00 GMT", lastIfModifiedSince)
      assertEquals("lava-in-full-105", r2.second.first().releaseId)
      assertFalse(client.isStaleFallbackActive(cacheKey))

      // 3. HTTP 503 outage serves last verified snapshot cleanly
      mode = "ERROR_503"
      val r3 = client.fetchRawManifest(cfg, "lava", "in", cacheBust = true).getOrThrow()
      assertEquals("lava-in-full-105", r3.second.first().releaseId)
      assertTrue(client.isStaleFallbackActive(cacheKey))

      // 4. Offline IOException serves last verified snapshot cleanly
      mode = "IO_OFFLINE"
      val r4 = client.fetchRawManifest(cfg, "lava", "in", cacheBust = true).getOrThrow()
      assertEquals("lava-in-full-105", r4.second.first().releaseId)
      assertTrue(client.isStaleFallbackActive(cacheKey))

      // 5. Corrupt HTTP 200 HTML payload does NOT overwrite cached snapshot
      mode = "CORRUPT_200"
      val r5 = client.fetchRawManifest(cfg, "lava", "in", cacheBust = true).getOrThrow()
      assertEquals("lava-in-full-105", r5.second.first().releaseId)
      assertTrue(client.isStaleFallbackActive(cacheKey))
      assertEquals(validJsonV1, client.getCachedSnapshot(cacheKey)?.body)

      // 6. Fresh healthy 200 OK replaces snapshot and clears stale flag
      mode = "OK_V2"
      val r6 = client.fetchRawManifest(cfg, "lava", "in", cacheBust = false).getOrThrow()
      assertEquals("lava-in-full-106", r6.second.first().releaseId)
      assertFalse(client.isStaleFallbackActive(cacheKey))
      assertEquals("\"etag-v2\"", client.getCachedSnapshot(cacheKey)?.etag)
      assertEquals("Sun, 20 Dec 2026 13:00:00 GMT", client.getCachedSnapshot(cacheKey)?.lastModified)
    }
}
