package com.example

import android.util.Base64
import com.example.data.diagnostics.DiagnosticSource
import com.example.data.diagnostics.OtaDiagnosticLogger
import com.example.data.diagnostics.RootCauseVerdict
import com.example.data.diagnostics.SecretMasker
import com.example.data.json.OtaJsonCodec
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.model.UserDownloadFeed
import com.example.data.model.UserDownloadPackage
import com.example.data.network.GitHubOtaClient
import com.example.domain.OtaRootCauseClassifier
import com.example.domain.RootCauseDiagnosticInput
import com.example.domain.UpdateResolution
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OtaDiagnosticsAndRootCauseTest {

  private val validSha = "1234567890abcdef1234567890abcdef1234567890abcdef1234567890abcdef"
  private val otherSha = "fedcba0987654321fedcba0987654321fedcba0987654321fedcba0987654321"
  private val emptySha = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
  private val validUrl = "https://cdn.example.org/roms/x10_gl_1.zip"
  private val cfg = GitHubConfig(owner = "aara3936", repo = "ROMsNquery", branch = "main", dataRoot = "releases")
  private val devices = listOf(DeviceRegistryEntry(codename = "x10", displayName = "X10"))
  private val activeRegions = listOf(RegionRegistryEntry(code = "gl", isActive = true))
  private val inactiveInRegions = listOf(RegionRegistryEntry(code = "in", isActive = false))

  private fun sampleRelease(
    id: String = "x10-gl-1",
    device: String = "x10",
    region: String = "gl",
    channel: ReleaseChannel = ReleaseChannel.STABLE,
    fromInc: String = "*",
    toInc: String = "105",
    slab: RolloutSlab = RolloutSlab.FULL_0_100,
    sha256: String = validSha,
    sizeBytes: Long = 1_200_000_000L,
    url: String = validUrl,
    status: ReleaseStatus = ReleaseStatus.ACTIVE,
  ) =
    OtaRelease(
      releaseId = id,
      device = device,
      region = region,
      channel = channel,
      fromIncremental = fromInc,
      toIncremental = toInc,
      packageType = PackageType.FULL,
      rolloutSlab = slab,
      status = status,
      url = url,
      sizeBytes = sizeBytes,
      sha256 = sha256,
    )

  private fun sampleFeed(release: OtaRelease) =
    UserDownloadFeed(
      device = release.device,
      region = release.region,
      updatedAt = "2026-12-21T00:00:00Z",
      packages =
        listOf(
          UserDownloadPackage(
            releaseId = release.releaseId,
            device = release.device,
            region = release.region,
            packageType = release.packageType,
            channel = release.channel,
            fromIncremental = release.fromIncremental,
            toIncremental = release.toIncremental,
            fileName = "${release.device}_${release.region}_${release.toIncremental}.zip",
            downloadUrl = release.url,
            sizeBytes = release.sizeBytes,
            sha256 = release.sha256,
            available = true,
          )
        ),
    )

  @Test
  fun secretMaskerRedactsTokensHeadersAndUserLocalKeys() {
    val fakePat = "github_pat_11FAKEEXAMPLE000000000000000000000000"
    val fakeClassic = "ghp_ExampleFakeClassicToken1234567890"
    val fakeGemini = "AIzaSyFakeKeyForUnitTestOnly123456789012"
    val customSecret = "my_custom_device_secret_value_99"
    val raw =
      "Authorization: Bearer $fakePat | x-goog-api-key: $fakeGemini | url=https://example.org?key=$fakeGemini " +
        "| classic=$fakeClassic | custom=$customSecret"

    val masked = SecretMasker.mask(raw, explicitSecrets = listOf(customSecret))

    assertFalse(masked.contains(fakePat))
    assertFalse(masked.contains(fakeClassic))
    assertFalse(masked.contains(fakeGemini))
    assertFalse(masked.contains(customSecret))
    assertTrue(masked.contains("***"))
    assertFalse(masked.contains("***REDACTED***"))
  }

  @Test
  fun secretMaskerRedactsPiiAndPrivateRepoUrlsAsTripleAsterisk() {
    val email = "tester.alice@example.com"
    val phone = "+92 300 1234567"
    val rawUrl = "https://raw.githubusercontent.com/privateOwner/secretRepo/main/releases/x10/gl.json"
    val apiUrl = "https://api.github.com/repos/privateOwner/secretRepo/contents/releases/applications.json"
    val webUrl = "https://github.com/privateOwner/secretRepo/commit/abc1234"
    val fakeGemini = "AIzaSyFakeKeyForRedactionCheck1234567890"
    val text =
      "User=$email phone=$phone raw=$rawUrl api=$apiUrl web=$webUrl key=$fakeGemini ts=2026-12-22T03:00:00Z"

    val masked = SecretMasker.mask(text, explicitSecrets = listOf("privateOwner/secretRepo"))

    assertFalse(masked.contains(email))
    assertFalse(masked.contains("300 1234567"))
    assertFalse(masked.contains("privateOwner"))
    assertFalse(masked.contains("secretRepo"))
    assertFalse(masked.contains(fakeGemini))
    assertTrue(masked.contains("2026-12-22T03:00:00Z"))
    assertTrue(masked.contains("***"))
    assertFalse(masked.contains("***REDACTED***"))

    val summary = SecretMasker.maskRepoSummary("privateOwner", "secretRepo", "main", "releases")
    assertFalse(summary.contains("privateOwner"))
    assertFalse(summary.contains("secretRepo"))
    assertTrue(summary.contains("***"))
  }

  @Test
  fun classifierReturnsHealthyForCleanUpdateMatch() {
    val rel = sampleRelease()
    val res =
      UpdateResolution.UpdateAvailable(
        primaryRelease = rel,
        matchReason = "Matched",
        trace = emptyList(),
      )
    val result =
      OtaRootCauseClassifier.classify(
        RootCauseDiagnosticInput(
          source = DiagnosticSource.USER_PORTAL,
          config = cfg,
          rawDeviceInput = "x10",
          resolvedDevice = "x10",
          rawRegionInput = "gl",
          normalizedRegion = "gl",
          currentIncremental = "100",
          clientBucket = 20,
          selectedChannel = ReleaseChannel.STABLE,
          hasReadToken = false,
          registryDevices = devices,
          registryRegions = activeRegions,
          manifestReleases = listOf(rel),
          userDownloadFeed = sampleFeed(rel),
          resolution = res,
        )
      )
    assertEquals(RootCauseVerdict.HEALTHY, result.verdict)
    assertTrue(result.summaryUr.isNotBlank())
  }

  @Test
  fun classifierDetectsGithubIssueForInactiveRegionAndMissing404() {
    val result =
      OtaRootCauseClassifier.classify(
        RootCauseDiagnosticInput(
          source = DiagnosticSource.USER_PORTAL,
          config = cfg,
          rawDeviceInput = "x10",
          resolvedDevice = "x10",
          rawRegionInput = "in",
          normalizedRegion = "in",
          currentIncremental = "100",
          clientBucket = 10,
          selectedChannel = ReleaseChannel.STABLE,
          hasReadToken = false,
          registryDevices = devices,
          registryRegions = inactiveInRegions,
          manifestHttpCode = 404,
          manifestError = "HTTP 404: Not found",
          feedHttpCode = 404,
          feedError = "HTTP 404: Not found",
          resolution = UpdateResolution.NoUpdateAvailable("Missing files", emptyList()),
        )
      )
    assertEquals(RootCauseVerdict.GITHUB_ISSUE, result.verdict)
    assertTrue(result.reasons.any { it.contains("active=false") })
    assertTrue(result.reasons.any { it.contains("404") })
  }

  @Test
  fun classifierDetectsGithubIssueForRateLimitAndEmptySha() {
    val logger = OtaDiagnosticLogger()
    logger.record(
      step = "MANIFEST • API_FALLBACK",
      responseCode = 403,
      rateLimitInfo = "remaining=0 | limit=60",
      failureReason = "API rate limit exceeded",
    )
    val badRel = sampleRelease(sha256 = emptySha, sizeBytes = 0L)
    val result =
      OtaRootCauseClassifier.classify(
        RootCauseDiagnosticInput(
          source = DiagnosticSource.USER_PORTAL,
          config = cfg,
          rawDeviceInput = "x10",
          resolvedDevice = "x10",
          rawRegionInput = "gl",
          normalizedRegion = "gl",
          currentIncremental = "100",
          clientBucket = 10,
          selectedChannel = ReleaseChannel.STABLE,
          hasReadToken = false,
          registryDevices = devices,
          registryRegions = activeRegions,
          manifestReleases = listOf(badRel),
          userDownloadFeed = sampleFeed(badRel),
          resolution = UpdateResolution.NoUpdateAvailable("Blocked", emptyList()),
          recentLogs = logger.snapshotEntries(),
        )
      )
    assertEquals(RootCauseVerdict.GITHUB_ISSUE, result.verdict)
    assertTrue(result.reasons.any { it.contains("rate limit", ignoreCase = true) })
    assertTrue(result.reasons.any { it.contains("integrity", ignoreCase = true) })
  }

  @Test
  fun classifierDetectsAppIssueForChannelMismatchCaseSlabAndBuildComparison() {
    val betaRel =
      sampleRelease(
        channel = ReleaseChannel.BETA,
        toInc = "100",
        slab = RolloutSlab(0, 5),
      )
    val result =
      OtaRootCauseClassifier.classify(
        RootCauseDiagnosticInput(
          source = DiagnosticSource.USER_PORTAL,
          config = cfg,
          rawDeviceInput = "X10",
          resolvedDevice = "x10",
          rawRegionInput = "GL",
          normalizedRegion = "gl",
          currentIncremental = "100",
          clientBucket = 45,
          selectedChannel = ReleaseChannel.STABLE,
          hasReadToken = false,
          registryDevices = devices,
          registryRegions = activeRegions,
          manifestReleases = listOf(betaRel),
          userDownloadFeed = sampleFeed(betaRel),
          servedStaleCache = true,
          uiHidingValidMatch = true,
          resolution = UpdateResolution.NoUpdateAvailable("Filtered", emptyList()),
        )
      )
    assertEquals(RootCauseVerdict.APP_ISSUE, result.verdict)
    assertTrue(result.reasons.any { it.contains("Track/channel mismatch") })
    assertTrue(result.reasons.any { it.contains("stale cached snapshot", ignoreCase = true) })
    assertTrue(result.reasons.any { it.contains("uppercase", ignoreCase = true) })
  }

  @Test
  fun classifierDetectsBothForPartialSyncAndMetadataConflict() {
    val manifestRel = sampleRelease(sha256 = validSha, sizeBytes = 1_200_000_000L)
    val conflictingFeed =
      sampleFeed(manifestRel.copy(sha256 = otherSha, sizeBytes = 900_000_000L))
    val result =
      OtaRootCauseClassifier.classify(
        RootCauseDiagnosticInput(
          source = DiagnosticSource.USER_PORTAL,
          config = cfg,
          rawDeviceInput = "x10",
          resolvedDevice = "x10",
          rawRegionInput = "gl",
          normalizedRegion = "gl",
          currentIncremental = "100",
          clientBucket = 10,
          selectedChannel = ReleaseChannel.STABLE,
          hasReadToken = false,
          registryDevices = devices,
          registryRegions = activeRegions,
          manifestReleases = listOf(manifestRel),
          userDownloadFeed = conflictingFeed,
          resolution = UpdateResolution.NoUpdateAvailable("Mismatch", emptyList()),
        )
      )
    assertEquals(RootCauseVerdict.BOTH, result.verdict)
    assertTrue(result.reasons.any { it.contains("Metadata conflict") })
  }

  @Test
  fun instrumentedGitHubClientCapturesEtag304RateLimitAndMasksTokenInReport() = runTest {
    val logger = OtaDiagnosticLogger()
    val fakeReadToken = "github_pat_11SECRETTOKENVALUE00000000000000"
    logger.setSecretsProvider { listOf(fakeReadToken) }
    val validJson = OtaJsonCodec.serializeReleases(listOf(sampleRelease()))
    val callCount = AtomicInteger(0)

    val interceptor = Interceptor { chain ->
      val req = chain.request()
      val n = callCount.incrementAndGet()
      if (n == 1) {
        val encoded = Base64.encodeToString(validJson.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val payload =
          JSONObject()
            .put("encoding", "base64")
            .put("content", encoded)
            .put("sha", "abc123")
            .toString()
        Response.Builder()
          .request(req)
          .protocol(Protocol.HTTP_1_1)
          .code(200)
          .message("OK")
          .header("ETag", "\"etag-v1\"")
          .header("X-RateLimit-Remaining", "58")
          .header("X-RateLimit-Limit", "60")
          .body(payload.toResponseBody("application/json".toMediaType()))
          .build()
      } else {
        assertEquals("\"etag-v1\"", req.header("If-None-Match"))
        Response.Builder()
          .request(req)
          .protocol(Protocol.HTTP_1_1)
          .code(304)
          .message("Not Modified")
          .header("ETag", "\"etag-v1\"")
          .header("X-RateLimit-Remaining", "57")
          .header("X-RateLimit-Limit", "60")
          .body("".toResponseBody("application/json".toMediaType()))
          .build()
      }
    }

    val client =
      GitHubOtaClient(
        okHttpClient = OkHttpClient.Builder().addInterceptor(interceptor).build(),
        diagnosticLogger = logger,
      )

    val first = client.fetchRawManifest(cfg, "x10", "gl", cacheBust = false, readOnlyToken = fakeReadToken)
    val second = client.fetchRawManifest(cfg, "x10", "gl", cacheBust = false, readOnlyToken = fakeReadToken)
    assertTrue(first.isSuccess)
    assertTrue(second.isSuccess)

    val entries = logger.snapshotEntries()
    assertTrue(entries.any { it.responseCode == 304 && it.fromEtagCache304 })
    assertTrue(entries.any { it.rateLimitInfo.contains("remaining=58") })
    assertTrue(entries.any { it.requestCacheHeaders.contains("If-None-Match: \"etag-v1\"") })

    val report = logger.formatReport(extraSecrets = listOf(fakeReadToken))
    assertFalse(report.contains(fakeReadToken))
    assertTrue(report.contains("***"))
    assertFalse(report.contains("***REDACTED***"))
    assertTrue(report.contains("304_CACHE_HIT"))
  }
}
