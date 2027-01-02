package com.example

import com.example.data.json.ConfigShareCodec
import com.example.data.json.OtaJsonCodec
import com.example.data.json.OtaJsonSchemaValidator
import com.example.data.model.BootloaderRequirement
import com.example.data.model.DefaultRegistrySeeds
import com.example.data.model.DeviceQueryContext
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.NetworkPolicy
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.model.ScheduleMode
import com.example.data.model.ShareableOtaConfig
import com.example.data.network.GitHubOtaClient
import com.example.data.security.DeveloperAccessConfig
import com.example.domain.ManifestSyncMerger
import com.example.domain.OtaResolver
import com.example.domain.UpdateResolution
import com.example.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
  fun `verifies developer access code strictly via salted PBKDF2-SHA256 with 5-attempt 30s cooldown`() {
    val unsaltedSha256 = "a".repeat(64)
    assertFalse(DeveloperAccessConfig.isValidStoredHash(unsaltedSha256))
    assertFalse(DeveloperAccessConfig.verifyAccessCode("any-passcode", unsaltedSha256))
    assertFalse(DeveloperAccessConfig.verifyAccessCode("any-passcode", ""))

    val weakPbkdf2 = "pbkdf2_sha256$10000$00112233445566778899aabbccddeeff$" + "b".repeat(64)
    assertFalse(DeveloperAccessConfig.isValidStoredHash(weakPbkdf2))
    assertFalse(DeveloperAccessConfig.verifyAccessCode("custom-secret-998877", weakPbkdf2))

    val workerCompatibleHash =
      DeveloperAccessConfig.hashPasscodePbkdf2("custom-secret-998877", iterations = 100_000)
    assertTrue(DeveloperAccessConfig.isValidStoredHash(workerCompatibleHash))
    assertTrue(DeveloperAccessConfig.verifyAccessCode("custom-secret-998877", workerCompatibleHash))
    assertFalse(DeveloperAccessConfig.verifyAccessCode("wrong-secret-112233", workerCompatibleHash))
    assertFalse(DeveloperAccessConfig.verifyAccessCode("", workerCompatibleHash))

    val androidDefaultHash = DeveloperAccessConfig.hashPasscodePbkdf2("owner-recovery-778899")
    assertTrue(DeveloperAccessConfig.isValidStoredHash(androidDefaultHash))
    assertTrue(DeveloperAccessConfig.verifyAccessCode("owner-recovery-778899", androidDefaultHash))
    assertFalse(DeveloperAccessConfig.verifyAccessCode("custom-secret-998877", androidDefaultHash))

    assertEquals(5, DeveloperAccessConfig.MAX_FAILED_ATTEMPTS)
    assertEquals(30_000L, DeveloperAccessConfig.LOCKOUT_DURATION_MILLIS)
    assertEquals(6, DeveloperAccessConfig.MIN_CUSTOM_PIN_LENGTH)

    assertEquals(
      DeveloperAccessConfig.isValidStoredHash(BuildConfig.NEXTOS_DEV_CODE_HASH),
      DeveloperAccessConfig.hasBuildDefaultPin(),
    )
    assertEquals(
      DeveloperAccessConfig.isValidStoredHash(BuildConfig.NEXTOS_DEV_RECOVERY_HASH),
      DeveloperAccessConfig.hasDedicatedRecoverySecret(),
    )
    assertTrue(
      DeveloperAccessConfig.BUILD_DEV_CODE_HASH_STATE in
        setOf("PROVISIONED", "INVALID_FORMAT", "MISSING")
    )
    assertEquals(
      "https://example.com/ota/NextOS.zip",
      Formatters.sanitizeExternalHttpsUrl("  https://example.com/ota/NextOS.zip  "),
    )
    assertNull(Formatters.sanitizeExternalHttpsUrl("http://example.com/ota/NextOS.zip"))
    assertNull(Formatters.sanitizeExternalHttpsUrl("https://user:pass@example.com/ota.zip"))
    assertNull(Formatters.sanitizeExternalHttpsUrl("javascript:alert(1)"))
    assertNull(Formatters.sanitizeExternalHttpsUrl("https://bad..host./ota.zip".replace("..", ".")))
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

  @Test
  fun `resolves case-insensitive device aliases, incremental IDs, and build_id up-to-date state`() {
    val inc =
      sampleIncremental("Beta100", "Beta105").copy(
        device = "lava",
        buildId = "AP3A.261205.001",
      )
    val full =
      sampleFull("Beta105").copy(
        device = "lava",
        buildId = "AP3A.261205.001",
      )

    val available =
      OtaResolver.resolve(
        releases = listOf(full, inc),
        device = "X9",
        region = "IN",
        currentIncremental = "beta100",
        clientBucket = 5,
        deviceAliases = setOf("lava", "X9"),
      )
    assertTrue(available is UpdateResolution.UpdateAvailable)
    assertEquals(PackageType.INCREMENTAL, (available as UpdateResolution.UpdateAvailable).primaryRelease.packageType)

    val upToDateByBuildId =
      OtaResolver.resolve(
        releases = listOf(inc),
        device = "LAVA",
        region = "in",
        currentIncremental = "ap3a.261205.001",
        clientBucket = 5,
      )
    assertTrue(upToDateByBuildId is UpdateResolution.UpToDate)
  }

  @Test
  fun `serializes clean json without escaped slashes and appends trailing newline and skip ci`() {
    val rawEscaped =
      """
      {
        "partition_type": "A\/B Virtual",
        "notes": "OP\/PK",
        "url": "https:\/\/cdn.example.org\/inc_100-105.zip"
      }
      """.trimIndent()
    val cleanJson = OtaJsonCodec.normalizePrettyJson(rawEscaped)
    assertFalse(cleanJson.contains("\\/"))
    assertTrue(cleanJson.contains("A/B Virtual"))
    assertTrue(cleanJson.contains("OP/PK"))
    assertTrue(cleanJson.contains("https://cdn.example.org/inc_100-105.zip"))
    assertTrue(cleanJson.endsWith("\n"))

    assertEquals(
      "[]\n",
      GitHubOtaClient.normalizeUtf8JsonWithTrailingNewline("\uFEFF[]  \r\n"),
    )
    assertEquals(
      "Update manifest [skip ci]",
      GitHubOtaClient.ensureSkipCiCommitMessage("Update manifest", "releases/lava/in.json"),
    )
    assertEquals(
      "Release lava in [skip ci]",
      GitHubOtaClient.ensureSkipCiCommitMessage("Release lava in [skip ci]", "releases/lava/in.json"),
    )
  }

  @Test
  fun `merges registry non-destructively while respecting explicit removals`() {
    val remoteDevices =
      listOf(
        DeviceRegistryEntry(codename = "lava", displayName = "Lava Blaze"),
        DeviceRegistryEntry(codename = "remote_only", displayName = "Remote Only"),
      )
    val localDevices =
      listOf(
        DeviceRegistryEntry(codename = "lava", displayName = "Lava Blaze 5G"),
        DeviceRegistryEntry(codename = "local_new", displayName = "Local New"),
      )
    val remoteRegions =
      listOf(
        RegionRegistryEntry(code = "in", carrierTag = "IN-OPEN"),
        RegionRegistryEntry(code = "pk", carrierTag = "PK-PTA"),
      )
    val localRegions =
      listOf(
        RegionRegistryEntry(code = "in", carrierTag = "IN-OPEN"),
        RegionRegistryEntry(code = "eu", carrierTag = "EEA-GDPR"),
      )

    val merged =
      ManifestSyncMerger.mergeRegistry(
        remoteDevices = remoteDevices,
        localDevices = localDevices,
        removedDeviceCodenames = emptySet(),
        remoteRegions = remoteRegions,
        localRegions = localRegions,
        removedRegionCodes = setOf("pk"),
      )

    assertEquals(listOf("lava", "remote_only", "local_new"), merged.devices.map { it.codename })
    assertEquals("Lava Blaze 5G", merged.devices.first().displayName)
    assertEquals(listOf("in", "eu"), merged.regions.map { it.code })
  }

  @Test
  fun `merges concurrent remote releases non-destructively and preserves deletions`() {
    val remote100 = sampleIncremental("95", "100")
    val remoteConcurrent = sampleFull("106")
    val remoteToDelete = sampleIncremental("90", "95")
    val updated100 = sampleIncremental("95", "100").copy(rolloutSlab = RolloutSlab(0, 50))
    val newlyStaged = sampleIncremental("100", "106")

    val merged =
      ManifestSyncMerger.mergeReleasesNonDestructive(
        remoteReleases = listOf(remote100, remoteToDelete, remoteConcurrent),
        stagedReleases = listOf(updated100, newlyStaged),
        originalStagedReleases = listOf(remote100, remoteToDelete),
        explicitlyDeletedIds = setOf(remoteToDelete.releaseId),
      )

    assertEquals(listOf("rel-inc-95-100", "rel-full-106", "rel-inc-100-106"), merged.map { it.releaseId })
    assertEquals(50, merged.first().rolloutSlab.endPercent)
  }

  @Test
  fun `encodes raw github url path and branch segments cleanly`() {
    val client = GitHubOtaClient()
    val cfg = GitHubConfig(owner = "aara3936", repo = "ROMsNquery", branch = "release/v1 beta", dataRoot = "releases dir")
    val url = client.buildRawFileUrl(cfg, "releases dir/lava/in.json")
    assertEquals(
      "https://raw.githubusercontent.com/aara3936/ROMsNquery/release/v1%20beta/releases%20dir/lava/in.json",
      url,
    )
  }

  @Test
  fun `filters incomplete releases lacking valid http url or digest and logs trace`() {
    val noUrl = sampleIncremental("100", "105").copy(url = "")
    val noDigestAndZeroSize = sampleFull("106").copy(sha256 = "badsha", sizeBytes = 0L)
    val result =
      OtaResolver.resolve(
        releases = listOf(noUrl, noDigestAndZeroSize),
        device = "test_device",
        region = "in",
        currentIncremental = "100",
        clientBucket = 10,
      )
    assertTrue(result is UpdateResolution.NoUpdateAvailable)
    val noMatch = result as UpdateResolution.NoUpdateAvailable
    assertEquals(2, noMatch.trace.size)
    assertTrue(noMatch.trace.any { it.reason.contains("missing/invalid", ignoreCase = true) })
    assertTrue(noMatch.trace.any { it.reason.contains("sha256", ignoreCase = true) || it.reason.contains("size", ignoreCase = true) })
  }

  @Test
  fun `compares multi-segment os versions numerically so 1_0_9 is below 1_0_10`() {
    val rel = sampleIncremental("100", "105").copy(minOsVersion = "1.0.10")
    val belowRes =
      OtaResolver.resolve(
        releases = listOf(rel),
        device = "test_device",
        region = "in",
        currentIncremental = "100",
        clientBucket = 10,
        deviceContext = DeviceQueryContext(currentOsVersion = "1.0.9"),
      )
    assertTrue(belowRes is UpdateResolution.NoUpdateAvailable)
    assertTrue((belowRes as UpdateResolution.NoUpdateAvailable).reason.contains("below min_os_version 1.0.10"))

    val okRes =
      OtaResolver.resolve(
        releases = listOf(rel),
        device = "test_device",
        region = "in",
        currentIncremental = "100",
        clientBucket = 10,
        deviceContext = DeviceQueryContext(currentOsVersion = "1.0.10"),
      )
    assertTrue(okRes is UpdateResolution.UpdateAvailable)
  }

  @Test
  fun `validates iso-8601 publish and expiry timestamps`() {
    val badTimestamp =
      sampleIncremental("100", "105").copy(
        scheduleMode = ScheduleMode.SCHEDULED,
        publishAt = "not-a-date",
      )
    val badRes = OtaJsonSchemaValidator.validateReleaseList(listOf(badTimestamp))
    assertFalse(badRes.isValid)
    assertTrue(badRes.errors.any { it.contains("publish_at") })

    val invertedExpiry =
      sampleIncremental("100", "105").copy(
        scheduleMode = ScheduleMode.SCHEDULED,
        publishAt = "2026-12-20T12:00:00Z",
        expiresAt = "2026-12-19T12:00:00Z",
      )
    val invertedRes = OtaJsonSchemaValidator.validateReleaseList(listOf(invertedExpiry))
    assertFalse(invertedRes.isValid)
    assertTrue(invertedRes.errors.any { it.contains("expires_at") })
  }

  @Test
  fun `round-trips ShareableOtaConfig deep link without sensitive fields`() {
    val input =
      ShareableOtaConfig(
        owner = "aara3936",
        repo = "ROMsNquery",
        branch = "main",
        dataRoot = "releases",
        device = "poco_c71",
        region = "global",
        channel = "beta",
      )
    val link = ConfigShareCodec.encodeToDeepLink(input)
    assertTrue(link.startsWith("nextos://config?"))
    assertFalse(link.contains("token", ignoreCase = true))
    assertFalse(link.contains("pin", ignoreCase = true))
    val fromLink = ConfigShareCodec.parse(link).getOrThrow()
    assertEquals(input, fromLink)
  }

  @Test
  fun `supports device registry aliases, OEM defaults, and repo rate-limit metadata`() {
    val dev =
      DeviceRegistryEntry(
        codename = "marble",
        displayName = "POCO F5",
        aliases = listOf("23049PCD8G", "23049PCD8I"),
        defaultCarrierSku = "OPEN",
        defaultHardwareRevision = "EVT2",
        defaultNvId = "NV_GLOBAL",
        defaultBootloaderStatus = BootloaderRequirement.LOCKED,
      )
    assertEquals(listOf("23049PCD8G", "23049PCD8I"), dev.aliases)
    assertEquals("OPEN", dev.defaultCarrierSku)
    assertEquals(BootloaderRequirement.LOCKED, dev.defaultBootloaderStatus)

    val status =
      com.example.data.network.RepoConnectionStatus(
        ok = true,
        fullName = "aara3936/ROMsNquery",
        defaultBranch = "main",
        canPush = true,
        rateLimitRemaining = 4998,
        rateLimitLimit = 5000,
        rateLimitResetEpochSec = 1797200000L,
      )
    assertEquals(4998, status.rateLimitRemaining)
    assertEquals(5000, status.rateLimitLimit)
  }

  @Test
  fun `enforces direct file commit path guards and user download package mapping`() {
    val cfg = GitHubConfig(owner = "aara3936", repo = "ROMsNquery", branch = "main", dataRoot = "releases")
    assertEquals("releases/downloads/lava/in.json", cfg.userDownloadsPath("lava", "in"))
    assertEquals(
      "https://raw.githubusercontent.com/aara3936/ROMsNquery/main/releases/downloads/lava/in.json",
      cfg.rawUserDownloadsUrl("lava", "in"),
    )
    assertTrue(cfg.isDirectRepoWriteAllowed("releases/lava/in.json"))
    assertTrue(cfg.isDirectRepoWriteAllowed("releases/downloads/lava/in.json"))
    assertTrue(cfg.isDirectRepoWriteAllowed("releases/registry.json"))
    assertFalse(cfg.isDirectRepoWriteAllowed(".github/workflows/release.yml"))
    assertFalse(cfg.isDirectRepoWriteAllowed(".github/workflows/validate-ota-manifests.yml"))
    assertFalse(cfg.isDirectRepoWriteAllowed("releases/../.github/workflows/ci.yml"))
    assertFalse(cfg.isDirectRepoWriteAllowed("other_dir/in.json"))

    val pkg =
      com.example.data.model.UserDownloadPackage(
        releaseId = "lava-in-full-106",
        title = "Lava 106 Full ROM",
        fileName = "lava_in_full_106.zip",
        device = "lava",
        region = "in",
        channel = ReleaseChannel.STABLE,
        packageType = PackageType.FULL,
        fromIncremental = "*",
        toIncremental = "106",
        downloadUrl = "https://cdn.example.org/lava_106.zip",
        mirrors = listOf("https://mirror.example.org/lava_106.zip"),
        sizeBytes = 2_400_000_000L,
        sha256 = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
        changelog = "Monthly security update",
        rolloutWindow = "5–25%",
      )
    val rel = pkg.toOtaRelease()
    assertEquals("lava-in-full-106", rel.releaseId)
    assertEquals("https://cdn.example.org/lava_106.zip", rel.url)
    assertEquals(listOf("https://mirror.example.org/lava_106.zip"), rel.mirrorUrls)
    assertEquals(PackageType.FULL, rel.packageType)
    assertEquals(ReleaseStatus.ACTIVE, rel.status)
    assertEquals(RolloutSlab(5, 25), rel.rolloutSlab)
    assertFalse(rel.halted)
  }

  @Test
  fun `user_download available flag is strict for ACTIVE non-halted valid packages`() {
    val activeValid = sampleIncremental("100", "105")
    val scheduled = activeValid.copy(releaseId = "sched-106", toIncremental = "106", status = ReleaseStatus.SCHEDULED)
    val zeroSize = activeValid.copy(releaseId = "zero-107", toIncremental = "107", sizeBytes = 0L)
    val badSha = activeValid.copy(releaseId = "badsha-108", toIncremental = "108", sha256 = "abc")
    val badUrl = activeValid.copy(releaseId = "badurl-109", toIncremental = "109", url = "ftp://cdn.example.org/rom.zip")
    val halted = activeValid.copy(releaseId = "halted-110", toIncremental = "110", halted = true)

    assertTrue(com.example.data.json.OtaJsonCodec.isUserDownloadAvailable(activeValid))
    assertFalse(com.example.data.json.OtaJsonCodec.isUserDownloadAvailable(scheduled))
    assertFalse(com.example.data.json.OtaJsonCodec.isUserDownloadAvailable(zeroSize))
    assertFalse(com.example.data.json.OtaJsonCodec.isUserDownloadAvailable(badSha))
    assertFalse(com.example.data.json.OtaJsonCodec.isUserDownloadAvailable(badUrl))
    assertFalse(com.example.data.json.OtaJsonCodec.isUserDownloadAvailable(halted))
  }
}
