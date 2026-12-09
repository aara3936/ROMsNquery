package com.example

import com.example.data.model.GitHubConfig
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.model.ScheduleMode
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
      device = "poco_c71",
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
      device = "poco_c71",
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
  fun `prefers incremental match over full fallback and exposes alternate full`() {
    val result =
      OtaResolver.resolve(
        releases = listOf(sampleFull("105"), sampleIncremental("100", "105")),
        device = "poco_c71",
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
        device = "poco_c71",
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
        device = "poco_c71",
        region = "in",
        currentIncremental = "100",
        clientBucket = 42,
      )

    assertTrue(result is UpdateResolution.StagedNotInSlab)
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
        device = "poco_c71",
        region = "in",
        currentIncremental = "100",
        clientBucket = 5,
        evaluationTimeMillis = beforePublish,
      )
    assertTrue(beforeResult is UpdateResolution.ScheduledComingSoon)

    val afterResult =
      OtaResolver.resolve(
        releases = listOf(rel),
        device = "poco_c71",
        region = "in",
        currentIncremental = "100",
        clientBucket = 5,
        evaluationTimeMillis = afterPublish,
      )
    assertTrue(afterResult is UpdateResolution.UpdateAvailable)
  }

  @Test
  fun `returns BuildHalted when release is halted or rolled back`() {
    val result =
      OtaResolver.resolve(
        releases = listOf(sampleIncremental("100", "105", status = ReleaseStatus.HALTED)),
        device = "poco_c71",
        region = "in",
        currentIncremental = "100",
        clientBucket = 5,
      )
    assertTrue(result is UpdateResolution.BuildHalted)
  }

  @Test
  fun `detects up to date when current matches target`() {
    val result =
      OtaResolver.resolve(
        releases = listOf(sampleFull("105")),
        device = "poco_c71",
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
      "https://raw.githubusercontent.com/acme/ota-repo/main/releases/poco_c71/in.json",
      cfg.rawUrl("poco_c71", "in"),
    )
    assertEquals("releases/registry.json", cfg.registryPath())
    assertTrue(Formatters.isValidHttpUrl("https://cdn.example.org/rom.zip"))
    assertFalse(Formatters.isValidHttpUrl("javascript:alert(1)"))
  }
}
