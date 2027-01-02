package com.example

import com.example.data.json.OtaJsonCodec
import com.example.data.json.OtaJsonSchemaValidator
import com.example.data.model.BetaLifecycleStage
import com.example.data.model.DeletedEntityType
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.FailClosedIntegrityGate
import com.example.data.model.GitHubConfig
import com.example.data.model.OtaRelease
import com.example.data.model.OtaV5RuntimeConfig
import com.example.data.model.OtaV5SyncContract
import com.example.data.model.PackageType
import com.example.data.model.PurgeReceipt
import com.example.data.model.RedactedDiagnosticBundle
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.SafeJsonGuard
import com.example.data.network.GitHubOtaClient
import com.example.data.security.SecureConfigStore
import com.example.domain.ManifestSyncMerger
import com.example.ui.NextOsUiState
import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OtaV5Phase34HardeningTest {

  private fun sampleRelease(
    url: String = "https://github.com/example-org/example-repo/releases/download/v5.0/rom.zip",
    sha256: String = "a".repeat(64),
  ): OtaRelease =
    OtaRelease(
      releaseId = "x10-gl-full-to-5",
      device = "x10",
      region = "gl",
      channel = ReleaseChannel.STABLE,
      fromIncremental = "*",
      toIncremental = "5",
      packageType = PackageType.FULL,
      status = ReleaseStatus.ACTIVE,
      url = url,
      sizeBytes = 1024L * 1024L * 120L,
      sha256 = sha256,
    )

  @Test
  fun userPortalReadWorksWithZeroPatConfigured() = runBlocking {
    val sampleJson = OtaJsonCodec.serializeReleases(listOf(sampleRelease()))
    var observedAuthHeader: String? = "UNSET"
    val mockClient =
      OkHttpClient.Builder()
        .addInterceptor(
          Interceptor { chain ->
            val req = chain.request()
            observedAuthHeader = req.header("Authorization")
            Response.Builder()
              .request(req)
              .protocol(Protocol.HTTP_1_1)
              .code(200)
              .message("OK")
              .body(sampleJson.toResponseBody("application/json".toMediaType()))
              .build()
          }
        )
        .build()
    val client = GitHubOtaClient(okHttpClient = mockClient)
    val cfg = GitHubConfig(owner = "public-org", repo = "public-ota", branch = "main", dataRoot = "releases")

    val res = client.fetchRawManifest(cfg, device = "x10", region = "gl", cacheBust = true, readOnlyToken = "")
    assertTrue(res.isSuccess)
    assertEquals(1, res.getOrThrow().second.size)
    assertEquals(null, observedAuthHeader)
  }

  @Test
  fun permanentDeletePurgesLocalResidueAndBumpsEpochAndCreatesRedactedReceipt() = runBlocking {
    val ctx = RuntimeEnvironment.getApplication()
    val store = SecureConfigStore(ctx)
    store.saveUpdaterContext(device = "x10", region = "gl", currentIncremental = "100")

    val epochBefore = store.loadPurgeEpoch()
    val epochAfter = store.bumpPurgeEpoch()
    assertTrue(epochAfter == epochBefore + 1L)

    val cleared = store.purgeLocalResidueForDevice("x10")
    assertTrue(cleared.contains("user_device_selection"))

    val receipt =
      PurgeReceipt.createRedacted(
        entityKind = "DEVICE",
        targetLabel = "Phone X10 (releases/x10/gl.json)",
        remotePurgeStatus = "Remote purge verified with ghp_1234567890abcdefghijklmnop",
        purgeEpoch = epochAfter,
        clearedLocalSlices = cleared + "memory_cache",
        timestampUtc = "2026-12-27T00:00:00Z",
      )
    assertFalse(receipt.targetLabel.contains("releases/x10"))
    assertFalse(receipt.remotePurgeStatus.contains("ghp_"))
    store.savePurgeReceipts(listOf(receipt))
    val loadedReceipts = store.loadPurgeReceipts()
    assertTrue(loadedReceipts.any { it.receiptId == receipt.receiptId })
  }

  @Test
  fun syncRaceDoesNotResurrectPurgedDeviceOrRegion() {
    val remoteDevs = listOf(DeviceRegistryEntry("x10", "Device X10"), DeviceRegistryEntry("y20", "Device Y20"))
    val remoteRegs = listOf(RegionRegistryEntry("gl", "Global"), RegionRegistryEntry("pk", "Pakistan"))

    val merged =
      ManifestSyncMerger.mergeRegistry(
        remoteDevices = remoteDevs,
        localDevices = listOf(DeviceRegistryEntry("y20", "Device Y20")),
        removedDeviceCodenames = setOf("x10"),
        remoteRegions = remoteRegs,
        localRegions = listOf(RegionRegistryEntry("gl", "Global")),
        removedRegionCodes = setOf("pk"),
      )
    assertEquals(listOf("y20"), merged.devices.map { it.codename })
    assertEquals(listOf("gl"), merged.regions.map { it.code })

    val contract =
      OtaV5SyncContract(
        purgeEpoch = 3L,
        activeDeviceCodes = setOf("y20"),
        activeRegionCodes = setOf("gl"),
        tombstoneIds = setOf("device:x10", "region:pk"),
        isReadOnlyAdminMode = true,
        userDownloadsRequirePat = false,
      )
    assertTrue(contract.isEntityPurged(DeletedEntityType.DEVICE, "x10"))
    assertFalse(contract.isDeviceAvailableForUsers("x10"))
    assertFalse(contract.isRegionAvailableForUsers("pk"))
    assertTrue(contract.isRegionAvailableForUsers("gl"))
    assertFalse(contract.userDownloadsRequirePat)
  }

  @Test
  fun runtimeConfigValidatesAndQuarantinesMalformedConfigs() {
    val valid = OtaV5RuntimeConfig.FROZEN_DEFAULT.validate()
    assertTrue(valid.isValid)
    assertFalse(valid.quarantined)

    val bad =
      OtaV5RuntimeConfig(
        schemaVersion = 2,
        allowPatInUserReads = true,
        enforceHttpsForDownloads = false,
        maxJsonPayloadBytes = 100,
      ).validate()
    assertFalse(bad.isValid)
    assertTrue(bad.quarantined)
    assertTrue(bad.errors.size >= 3)
    assertEquals(OtaV5RuntimeConfig.FROZEN_DEFAULT, bad.effectiveConfig)
  }

  @Test
  fun failClosedIntegrityGateBlocksSecretsInsecureUrlsAndBadSha() {
    val cleanJson = OtaJsonCodec.serializeReleases(listOf(sampleRelease()))
    val cleanGate = FailClosedIntegrityGate.checkReleasePublish(cleanJson, listOf(sampleRelease()))
    assertTrue(cleanGate.allowed)

    val leakedJson = cleanJson.replace("NextOS", "ghp_1234567890abcdefghijklmnop")
    val secretGate = FailClosedIntegrityGate.checkReleasePublish(leakedJson, listOf(sampleRelease()))
    assertFalse(secretGate.allowed)
    assertTrue(secretGate.blockers.any { it.contains("Secret", ignoreCase = true) })

    val httpRelease = sampleRelease(url = "http://insecure.example.com/rom.zip")
    val httpGate =
      FailClosedIntegrityGate.checkReleasePublish(
        OtaJsonCodec.serializeReleases(listOf(httpRelease)),
        listOf(httpRelease),
        enforceHttps = true,
      )
    assertFalse(httpGate.allowed)

    val emptyShaRelease = sampleRelease(sha256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
    val shaGate =
      FailClosedIntegrityGate.checkReleasePublish(
        OtaJsonCodec.serializeReleases(listOf(emptyShaRelease)),
        listOf(emptyShaRelease),
      )
    assertFalse(shaGate.allowed)
  }

  @Test
  fun safeJsonGuardRejectsPrototypePollutionAndOversizedPayloads() {
    val polluted = """[{"release_id":"r1","__proto__":{"polluted":true}}]"""
    assertFalse(SafeJsonGuard.validatePayload(polluted).isSafe)
    assertFalse(OtaJsonSchemaValidator.validateManifest(polluted).isValid)
    assertTrue(OtaJsonCodec.parseReleases(polluted).isFailure)

    val constructorPolluted = """{"devices":[],"constructor":{"evil":1}}"""
    assertFalse(SafeJsonGuard.validatePayload(constructorPolluted).isSafe)
    assertTrue(OtaJsonCodec.parseRegistry(constructorPolluted).isFailure)

    val oversized = "{" + "\"a\":\"" + "x".repeat(200) + "\"}"
    assertFalse(SafeJsonGuard.validatePayload(oversized, maxBytes = 64).isSafe)
  }

  @Test
  fun cancelInFlightFetchesLeavesZeroOrphanedFetches() {
    val client =
      GitHubOtaClient(
        okHttpClient =
          OkHttpClient.Builder()
            .addInterceptor { throw IOException("simulated offline") }
            .build()
      )
    client.cancelInFlightFetches()
    assertEquals(0, client.inFlightFetchCount())
  }

  @Test
  fun redactedDiagnosticBundleExcludesSecretsPathsAndEmails() {
    val bundle =
      RedactedDiagnosticBundle.buildJson(
        configResult = OtaV5RuntimeConfig.FROZEN_DEFAULT.validate(),
        purgeEpoch = 4L,
        isReadOnlyAdminMode = true,
        deviceCount = 2,
        activeRegionCount = 3,
        tombstoneCount = 1,
        betaStageCounts = mapOf(BetaLifecycleStage.PUBLISHED to 1),
        recentPurgeReceipts =
          listOf(
            PurgeReceipt.createRedacted(
              entityKind = "REGION",
              targetLabel = "releases/x10/pk.json",
              remotePurgeStatus = "Purged",
              purgeEpoch = 4L,
              clearedLocalSlices = listOf("memory_cache"),
              timestampUtc = "2026-12-27T00:00:00Z",
            )
          ),
        sanitizedErrorCodes = listOf(
          "HTTP_429",
          "token=ghp_1234567890abcdefghijklmnop user@example.com releases/x10/gl.json",
        ),
        explicitSecrets = listOf("ghp_1234567890abcdefghijklmnop"),
      )
    assertNotNull(bundle)
    assertTrue(bundle.contains("nextos.diagnostic_bundle.v5"))
    assertFalse(bundle.contains("ghp_1234567890"))
    assertFalse(bundle.contains("user@example.com"))
    assertFalse(bundle.contains("releases/x10"))
    assertEquals(false, NextOsUiState().buildSyncContract().userDownloadsRequirePat)
  }

  @Test
  fun leakGuardRedactsIpv4WhilePreservingSemver_andIntegrityGateChecksPromotionPipeline() {
    val logWithIpAndVersion = "NextOS 1.2.0-canary.3 client error from 203.0.113.42 internal host 10.0.4.18"
    val report = com.example.data.security.SecretAndPathLeakGuard.scanAndSanitize(logWithIpAndVersion)
    assertFalse(report.sanitizedText.contains("203.0.113.42"))
    assertFalse(report.sanitizedText.contains("10.0.4.18"))
    assertTrue(report.sanitizedText.contains("1.2.0-canary.3"))

    val invalidPipelineRelease =
      sampleRelease().copy(
        promotionPipeline =
          com.example.data.model.PromotionPipeline(
            enabled = true,
            steps =
              listOf(
                com.example.data.model.PromotionStageStep(
                  id = "invalid-step-1",
                  channel = ReleaseChannel.STABLE,
                  slab = com.example.data.model.RolloutSlab(startPercent = 80, endPercent = 20),
                  offsetHours = -2,
                )
              ),
          )
      )
    val gate =
      FailClosedIntegrityGate.checkReleasePublish(
        OtaJsonCodec.serializeReleases(listOf(invalidPipelineRelease)),
        listOf(invalidPipelineRelease),
      )
    assertFalse(gate.allowed)
    assertTrue(gate.blockers.any { it.contains("pipeline step", ignoreCase = true) })
  }

  @Test
  fun downloadManagerBlocksHaltedMissingShaAndInsecureHttpUrls() {
    val context = RuntimeEnvironment.getApplication()
    val manager =
      com.example.data.download.IndependentDownloadManager(
        context = context,
        okHttpClient = OkHttpClient(),
      )

    manager.startOrResume(sampleRelease().copy(halted = true, haltReason = "Emergency stop"))
    assertEquals(
      com.example.data.download.DownloadStatus.FAILED,
      manager.state.value.fullSlot.status,
    )
    assertTrue(manager.state.value.fullSlot.statusMessage.contains("Emergency stop"))

    manager.startOrResume(sampleRelease().copy(sha256 = ""))
    assertEquals(
      com.example.data.download.DownloadStatus.FAILED,
      manager.state.value.fullSlot.status,
    )
    assertTrue(manager.state.value.fullSlot.statusMessage.contains("SHA-256"))

    manager.startOrResume(sampleRelease(url = "http://cdn.example.org/rom.zip"))
    assertEquals(
      com.example.data.download.DownloadStatus.FAILED,
      manager.state.value.fullSlot.status,
    )
    assertTrue(manager.state.value.fullSlot.statusMessage.contains("HTTPS"))
  }
}
