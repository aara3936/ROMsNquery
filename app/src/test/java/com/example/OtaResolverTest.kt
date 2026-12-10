package com.example

import com.example.data.json.OtaJsonSchemaValidator
import com.example.data.model.BootloaderRequirement
import com.example.data.model.DefaultRegistrySeeds
import com.example.data.model.DeviceQueryContext
import com.example.data.model.GitHubConfig
import com.example.data.model.NetworkPolicy
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.model.ScheduleMode
import com.example.data.security.DeveloperAccessConfig
import com.example.domain.OtaResolver
import com.example.domain.UpdateResolution
import com.example.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OtaResolverTest {

  private fun sampleIncremental(
    from: String = "100",
    to: String = "105",
    slab: RolloutSlab = RolloutSlab.FULL_0_100,
    scheduleMode: ScheduleMode = ScheduleMode.IMMEDIATE,
    publishAt: String = "",
    status: ReleaseStatus = ReleaseStatus.ACTIVE,
    minRequiredIncremental: String = "",
    forceFullRom: Boolean = false,
  ) =
    OtaRelease(
      releaseId = "rel-inc-$from-$to",
      device = "test_device",
      region = "in",
      channel = ReleaseChannel.STABLE,
      fromIncremental = from,
      toIncremental = to,
      packageType = PackageType.INCREMENTAL,
      rolloutSlab = slab,
      scheduleMode = scheduleMode,
      publishAt = publishAt,
      status = status,
      minRequiredIncremental = minRequiredIncremental,
      forceFullRom = forceFullRom,
      url = "https://cdn.example.org/inc_$from-$to.zip",
      sizeBytes = 120_000_000L,
      sha256 = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
    )

  private fun sampleFull(
    to: String = "105",
    slab: RolloutSlab = RolloutSlab.FULL_0_100,
    status: ReleaseStatus = ReleaseStatus.ACTIVE,
  ) =
    OtaRelease(
      releaseId = "rel-full-$to",
      device = "test_device",
      region = "in",
      channel = ReleaseChannel.STABLE,
      fromIncremental = "*",
      toIncremental = to,
      packageType = PackageType.FULL,
      rolloutSlab = slab,
      status = status,
      url = "https://cdn.example.org/full_$to.zip",
      sizeBytes = 2_400_000_000L,
      sha256 = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
    )

  @Test
  fun `default device registry seed has no hardcoded vendor sample devices`() {
    assertTrue(DefaultRegistrySeeds.devices.isEmpty())
    val defaultCfg = GitHubConfig()
    assertEquals("aara3936", defaultCfg.owner)
    assertEquals("ROMsNquery", defaultCfg.repo)
    assertEquals(
      "https://raw.githubusercontent.com/aara3936/ROMsNquery/main/releases/registry.json",
      defaultCfg.rawRegistryUrl(),
    )
  }

  @Test
  fun `prefers incremental match over full fallback and exposes alternate full`() {
    val result =
      OtaResolver.resolve(
        releases = listOf(sampleFull("105"), sampleIncremental("100", "105")),
        device = "test_device",
        region = "in",
        currentIncremental = "100",
        clientBucket = 10,
      )

    assertTrue(result is UpdateResolution.UpdateAvailable)
    val available = result as UpdateResolution.UpdateAvailable
    assertEquals(PackageType.INCREMENTAL, available.primaryRelease.packageType)
    assertEquals("105", available.primaryRelease.toIncremental)
    assertEquals(PackageType.FULL, available.alternateFullRelease?.packageType)
  }

  @Test
  fun `falls back to full rom when forceFullRom or minRequiredIncremental blocks delta`() {
    val result =
      OtaResolver.resolve(
        releases =
          listOf(
            sampleFull("105"),
            sampleIncremental("100", "105", minRequiredIncremental = "102"),
          ),
        device = "test_device",
        region = "in",
        currentIncremental = "100",
        clientBucket = 50,
      )

    assertTrue(result is UpdateResolution.UpdateAvailable)
    val available = result as UpdateResolution.UpdateAvailable
    assertEquals(PackageType.FULL, available.primaryRelease.packageType)
  }

  @Test
  fun `returns StagedNotInSlab when client bucket is outside rollout slab`() {
    val result =
      OtaResolver.resolve(
        releases = listOf(sampleIncremental("100", "105", slab = RolloutSlab(0, 25))),
        device = "test_device",
        region = "in",
        currentIncremental = "100",
        clientBucket = 42,
      )

    assertTrue(result is UpdateResolution.StagedNotInSlab)
    val held = result as UpdateResolution.StagedNotInSlab
    assertTrue(held.reasonSummary.contains("Blocked: Rollout Bucket 42 outside 0–25% slab"))
  }

  @Test
  fun `returns ScheduledComingSoon until publishAt timestamp is reached`() {
    val publishIso = "2026-12-10T12:00:00Z"
    val beforePublish = OtaResolver.parseIsoMillis("2026-12-10T11:00:00Z")!!
    val afterPublish = OtaResolver.parseIsoMillis("2026-12-10T13:00:00Z")!!

    val rel =
      sampleIncremental(
        from = "100",
        to = "105",
        scheduleMode = ScheduleMode.SCHEDULED,
        publishAt = publishIso,
        status = ReleaseStatus.SCHEDULED,
      )

    val beforeResult =
      OtaResolver.resolve(
        releases = listOf(rel),
        device = "test_device",
        region = "in",
        currentIncremental = "100",
        clientBucket = 5,
        evaluationTimeMillis = beforePublish,
      )
    assertTrue(beforeResult is UpdateResolution.ScheduledComingSoon)

    val afterResult =
      OtaResolver.resolve(
        releases = listOf(rel),
        device = "test_device",
        region = "in",
        currentIncremental = "100",
        clientBucket = 5,
        evaluationTimeMillis = afterPublish,
      )
    assertTrue(afterResult is UpdateResolution.UpdateAvailable)
  }

  @Test
  fun `returns BuildHalted when release is halted or kill-switched`() {
    val result =
      OtaResolver.resolve(
        releases = listOf(sampleIncremental("100", "105", status = ReleaseStatus.HALTED)),
        device = "test_device",
        region = "in",
        currentIncremental = "100",
        clientBucket = 5,
      )
    assertTrue(result is UpdateResolution.BuildHalted)

    val killSwitched =
      sampleIncremental("100", "105").copy(
        halted = true,
        haltReason = "Critical modem regression detected",
      )
    val killResult =
      OtaResolver.resolve(
        releases = listOf(killSwitched),
        device = "test_device",
        region = "in",
        currentIncremental = "100",
        clientBucket = 5,
      )
    assertTrue(killResult is UpdateResolution.BuildHalted)
    val halted = killResult as UpdateResolution.BuildHalted
    assertTrue(halted.reasonSummary.contains("Critical modem regression detected"))
  }

  @Test
  fun `detects up to date when current matches target`() {
    val result =
      OtaResolver.resolve(
        releases = listOf(sampleFull("105")),
        device = "test_device",
        region = "in",
        currentIncremental = "105",
        clientBucket = 5,
      )
    assertTrue(result is UpdateResolution.UpToDate)
  }

  @Test
  fun `validates github raw url, registry path, and http url safety`() {
    val cfg = GitHubConfig(owner = "acme", repo = "ota-repo", branch = "main", dataRoot = "releases")
    assertEquals(
      "https://raw.githubusercontent.com/acme/ota-repo/main/releases/test_device/in.json",
      cfg.rawUrl("test_device", "in"),
    )
    assertEquals("releases/registry.json", cfg.registryPath())
    assertTrue(Formatters.isValidHttpUrl("https://cdn.example.org/rom.zip"))
    assertFalse(Formatters.isValidHttpUrl("javascript:alert(1)"))
  }

  @Test
  fun `verifies developer access code and rotated custom pin via constant-time sha256 digest`() {
    assertEquals(
      DeveloperAccessConfig.DEFAULT_DEV_CODE_HASH,
      DeveloperAccessConfig.sha256Hex("009988"),
    )
    assertTrue(DeveloperAccessConfig.verifyAccessCode("009988"))
    assertFalse(DeveloperAccessConfig.verifyAccessCode("246810"))
    assertFalse(DeveloperAccessConfig.verifyAccessCode("000000"))
    assertFalse(DeveloperAccessConfig.verifyAccessCode(""))

    val customHash = DeveloperAccessConfig.sha256Hex("998877")
    assertTrue(DeveloperAccessConfig.verifyAccessCode("998877", customHash))
    assertFalse(DeveloperAccessConfig.verifyAccessCode("009988", customHash))
    assertEquals(5, DeveloperAccessConfig.MAX_FAILED_ATTEMPTS)
  }

  @Test
  fun `promotes rollout slab waves in deterministic sequence`() {
    assertEquals(RolloutSlab.WAVE_1_5_25, RolloutSlab.CANARY_0_5.nextPromotedSlab())
    assertEquals(RolloutSlab.WAVE_2_25_50, RolloutSlab.WAVE_1_5_25.nextPromotedSlab())
    assertEquals(RolloutSlab.WAVE_3_50_100, RolloutSlab.WAVE_2_25_50.nextPromotedSlab())
    assertEquals(RolloutSlab.FULL_0_100, RolloutSlab.WAVE_3_50_100.nextPromotedSlab())
  }

  @Test
  fun `evaluates advanced oem compatibility rules and reports clear blocker reasons`() {
    val oemRelease =
      sampleIncremental("100", "105").copy(
        targetAndroidVersions = listOf("14", "15"),
        minOsVersion = "14",
        maxOsVersion = "15",
        carrierSku = "OPEN",
        regionLock = "IN,PK",
        hardwareRevision = "EVT2",
        nvId = "NV42",
        bootloaderStatus = BootloaderRequirement.LOCKED,
        batteryMinPercent = 30,
        networkPolicy = NetworkPolicy.WIFI_ONLY,
        mandatoryUpdate = true,
      )

    val matchingCtx =
      DeviceQueryContext(
        currentOsVersion = "15",
        carrierSku = "OPEN",
        hardwareRevision = "EVT2",
        nvId = "NV42",
        isBootloaderLocked = true,
        batteryPercent = 80,
        isWifiConnected = true,
      )
    val matched =
      OtaResolver.resolve(
        releases = listOf(oemRelease),
        device = "test_device",
        region = "in",
        currentIncremental = "100",
        clientBucket = 10,
        deviceContext = matchingCtx,
      )
    assertTrue(matched is UpdateResolution.UpdateAvailable)
    assertTrue((matched as UpdateResolution.UpdateAvailable).primaryRelease.mandatoryUpdate)

    val lowBatteryResult =
      OtaResolver.resolve(
        releases = listOf(oemRelease),
        device = "test_device",
        region = "in",
        currentIncremental = "100",
        clientBucket = 10,
        deviceContext = matchingCtx.copy(batteryPercent = 20),
      )
    assertTrue(lowBatteryResult is UpdateResolution.NoUpdateAvailable)
    assertTrue((lowBatteryResult as UpdateResolution.NoUpdateAvailable).reason.contains("Battery 20% below required 30%"))

    val unlockedResult =
      OtaResolver.resolve(
        releases = listOf(oemRelease),
        device = "test_device",
        region = "in",
        currentIncremental = "100",
        clientBucket = 10,
        deviceContext = matchingCtx.copy(isBootloaderLocked = false),
      )
    assertTrue(unlockedResult is UpdateResolution.NoUpdateAvailable)
    assertTrue((unlockedResult as UpdateResolution.NoUpdateAvailable).reason.contains("Requires Locked Bootloader"))

    val wrongWifiResult =
      OtaResolver.resolve(
        releases = listOf(oemRelease),
        device = "test_device",
        region = "in",
        currentIncremental = "100",
        clientBucket = 10,
        deviceContext = matchingCtx.copy(isWifiConnected = false),
      )
    assertTrue(wrongWifiResult is UpdateResolution.NoUpdateAvailable)
    assertTrue((wrongWifiResult as UpdateResolution.NoUpdateAvailable).reason.contains("Wi-Fi Only"))
  }

  @Test
  fun `analyzes multi-stage upgrade path matrices and flags missing fallbacks`() {
    val hop1 = sampleIncremental("100", "102")
    val hop2 = sampleIncremental("102", "105")
    val full105 = sampleFull("105")

    val brokenMatrices = OtaResolver.analyzeUpgradePaths(listOf(hop1, hop2, full105))
    assertEquals(1, brokenMatrices.size)
    val m1 = brokenMatrices.first()
    assertTrue(m1.orderedChainStrings.contains("100 -> 102 -> 105"))
    assertTrue(m1.hasBrokenChains)

    val healthyMatrices = OtaResolver.analyzeUpgradePaths(listOf(hop1, hop2, sampleFull("102"), full105))
    assertFalse(healthyMatrices.first().hasBrokenChains)
  }

  @Test
  fun `validates json schema and blocks malformed digests or duplicate release ids`() {
    val okRes = OtaJsonSchemaValidator.validateReleaseList(listOf(sampleIncremental("100", "105")))
    assertTrue(okRes.isValid)

    val duplicateRes =
      OtaJsonSchemaValidator.validateReleaseList(
        listOf(sampleIncremental("100", "105"), sampleIncremental("100", "105"))
      )
    assertFalse(duplicateRes.isValid)
    assertTrue(duplicateRes.errors.any { it.contains("Duplicate release_id") })

    val badDigestRes =
      OtaJsonSchemaValidator.validateReleaseList(
        listOf(sampleIncremental("100", "105").copy(sha256 = "short"))
      )
    assertFalse(badDigestRes.isValid)
    assertTrue(badDigestRes.errors.any { it.contains("64-character hexadecimal") })

    val badUrlAndSize =
      OtaJsonSchemaValidator.validateReleaseList(
        listOf(sampleIncremental("100", "105").copy(url = "ftp://bad", sizeBytes = 0L))
      )
    assertFalse(badUrlAndSize.isValid)
    assertTrue(badUrlAndSize.errors.any { it.contains("invalid artifact 'url'") })
    assertTrue(badUrlAndSize.errors.any { it.contains("greater than 0 bytes") })

    val emptyJson = OtaJsonSchemaValidator.validateManifest("not-json")
    assertFalse(emptyJson.isValid)
  }
}
