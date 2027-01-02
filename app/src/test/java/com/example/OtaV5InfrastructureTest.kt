package com.example

import com.example.data.model.ActionIdempotencyGuard
import com.example.data.model.BetaLifecycleStage
import com.example.data.model.OtaRelease
import com.example.data.model.OtaV5Version
import com.example.data.model.PackageType
import com.example.data.model.RegionalRoutingPolicy
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.SyncBackoffPolicy
import com.example.data.model.TrackControlState
import com.example.data.model.OtaIndexedQueryEngine
import com.example.data.security.SecretAndPathLeakGuard
import com.example.domain.ManifestSyncMerger
import com.example.ui.NextOsUiState
import com.example.ui.i18n.AppLocale
import com.example.ui.i18n.OtaLocalization
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OtaV5InfrastructureTest {

  private fun sampleRelease(
    id: String,
    device: String = "x10",
    region: String = "global",
    channel: ReleaseChannel = ReleaseChannel.STABLE,
    status: ReleaseStatus = ReleaseStatus.ACTIVE,
    toBuild: String = "200",
  ): OtaRelease =
    OtaRelease(
      releaseId = id,
      device = device,
      region = region,
      channel = channel,
      fromIncremental = "*",
      toIncremental = toBuild,
      packageType = PackageType.FULL,
      status = status,
      url = "https://downloads.example.com/$id.zip",
      sizeBytes = 1_024L,
      sha256 = "a".repeat(64),
    )

  @Test
  fun unifiedV5VersionConstantsMatchAcrossAppAndSchema() {
    assertEquals(1, OtaV5Version.MAJOR_VERSION)
    assertEquals(2, OtaV5Version.SERVICE_PACK)
    assertEquals("SP2", OtaV5Version.SERVICE_PACK_LABEL)
    assertEquals(122, OtaV5Version.APP_VERSION_CODE)
    assertEquals("1.2.0-canary.3", OtaV5Version.APP_VERSION_NAME)
    assertEquals("1.2 Canary 3", OtaV5Version.SHORT_DISPLAY_VERSION)
    assertEquals("1.2.0-canary.3", OtaV5Version.DISPLAY_VERSION)
    assertEquals("1.2.0-canary.3", OtaV5Version.RELEASE_LABEL)
    assertEquals("1.2.0-canary.3", OtaV5Version.formatReleaseVersion(1, 2, 0, "canary", 3))
    assertEquals("1.2.0", OtaV5Version.formatReleaseVersion(1, 2, 0, "stable", null))
    assertEquals(
      "f6439402ab78d9613b3da41a7b98cf0218ec2b801afa84b530e381a77282e076",
      OtaV5Version.OFFICIAL_RELEASE_SHA256,
    )
    assertEquals(64, OtaV5Version.OFFICIAL_RELEASE_SHA256.length)
    assertEquals(5, OtaV5Version.SCHEMA_VERSION)
    assertEquals("5.SP06", OtaV5Version.formatServicePackVersion(5, 6))
    assertEquals(506, OtaV5Version.computeVersionCode(5, 6))
    assertEquals(OtaV5Version.DISPLAY_VERSION, NextOsUiState.CURRENT_APP_UPDATE_VERSION)
  }

  @Test
  fun betaLifecycleFourStageStateMachineTransitionsCleanly() {
    val base = TrackControlState(device = "x10", region = "global")

    val open = BetaLifecycleStage.applyTransition(base, BetaLifecycleStage.DRAFT_OPEN)
    assertEquals(BetaLifecycleStage.DRAFT_OPEN, BetaLifecycleStage.inferFromTrackControl(open))
    assertTrue(open.acceptingApplications)
    assertFalse(open.closedBetaPublished)

    val review = BetaLifecycleStage.applyTransition(open, BetaLifecycleStage.REVIEW_SELECT)
    assertEquals(BetaLifecycleStage.REVIEW_SELECT, BetaLifecycleStage.inferFromTrackControl(review))
    assertFalse(review.acceptingApplications)
    assertTrue(review.closedBetaLocked)

    val live = BetaLifecycleStage.applyTransition(review, BetaLifecycleStage.PUBLISHED, openAccessMode = true)
    assertEquals(BetaLifecycleStage.PUBLISHED, BetaLifecycleStage.inferFromTrackControl(live))
    assertTrue(live.closedBetaPublished)
    assertFalse(live.closedBetaLocked)

    val paused = BetaLifecycleStage.applyTransition(live, BetaLifecycleStage.PAUSED_ARCHIVED)
    assertEquals(BetaLifecycleStage.PAUSED_ARCHIVED, BetaLifecycleStage.inferFromTrackControl(paused))
    assertFalse(paused.closedBetaEnabled)
    assertFalse(paused.closedBetaPublished)
  }

  @Test
  fun tombstoneAlwaysWinsOverStaleRemoteAndLocalRecords() {
    val kept = sampleRelease("rel-keep")
    val deleted = sampleRelease("rel-deleted")
    val added = sampleRelease("rel-new")

    val merged =
      ManifestSyncMerger.mergeWithTombstonePrecedence(
        remoteReleases = listOf(kept, deleted),
        localReleases = listOf(kept, deleted, added),
        originalReleases = listOf(kept),
        tombstoneIds = setOf("REL-DELETED"),
      )

    assertEquals(listOf("rel-keep", "rel-new"), merged.map { it.releaseId })
  }

  @Test
  fun diffPreviewReportsAddedUpdatedAndRemovedIds() {
    val r1 = sampleRelease("r1", toBuild = "100")
    val r2Before = sampleRelease("r2", toBuild = "110")
    val r2After = sampleRelease("r2", toBuild = "111")
    val r3 = sampleRelease("r3", toBuild = "120")

    val diff = ManifestSyncMerger.computeDiffPreview("path.json", listOf(r1, r2Before), listOf(r2After, r3))
    assertTrue(diff.hasChanges)
    assertEquals(listOf("r3"), diff.addedIds)
    assertEquals(listOf("r2"), diff.updatedIds)
    assertEquals(listOf("r1"), diff.removedIds)
  }

  @Test
  fun regionalRoutingPolicyNormalizesAliasesAndFallsBackPredictably() {
    assertEquals("global", RegionalRoutingPolicy.normalizeRegion("GL"))
    assertEquals("global", RegionalRoutingPolicy.normalizeRegion("ROW"))
    assertEquals("in", RegionalRoutingPolicy.normalizeRegion("India"))
    assertEquals("eu", RegionalRoutingPolicy.normalizeRegion("EEA"))

    val exact = RegionalRoutingPolicy.resolveRegionMatch("in", listOf("in", "global"))
    assertEquals(RegionalRoutingPolicy.MatchTier.EXACT, exact.tier)
    assertEquals("in", exact.resolvedRegion)

    val alias = RegionalRoutingPolicy.resolveRegionMatch("gl", listOf("global", "in"))
    assertEquals(RegionalRoutingPolicy.MatchTier.NORMALIZED_ALIAS, alias.tier)
    assertEquals("global", alias.resolvedRegion)

    val fallback = RegionalRoutingPolicy.resolveRegionMatch("jp", listOf("in", "gl"))
    assertEquals(RegionalRoutingPolicy.MatchTier.GLOBAL_FALLBACK, fallback.tier)
    assertEquals("gl", fallback.resolvedRegion)
  }

  @Test
  fun indexedQueryEngineFiltersByDeviceRegionChannelAndStatus() {
    val engine =
      OtaIndexedQueryEngine(
        listOf(
          sampleRelease("s1", device = "x10", region = "global", channel = ReleaseChannel.STABLE),
          sampleRelease("b1", device = "x10", region = "gl", channel = ReleaseChannel.BETA, status = ReleaseStatus.PAUSED),
          sampleRelease("s2", device = "clx1", region = "in", channel = ReleaseChannel.STABLE),
        )
      )

    assertEquals(listOf("s1", "b1"), engine.query(device = "x10", region = "global").map { it.releaseId })
    assertEquals(listOf("b1"), engine.query(device = "x10", channel = ReleaseChannel.BETA, status = ReleaseStatus.PAUSED).map { it.releaseId })
    assertEquals(2, engine.countByChannel()[ReleaseChannel.STABLE])
  }

  @Test
  fun idempotencyGuardBlocksDuplicateClicksDuringInFlightAndCooldown() {
    var now = 1_000L
    val guard = ActionIdempotencyGuard(cooldownMillis = 1_500L, clock = { now })

    assertTrue(guard.tryAcquire("commit:x10"))
    assertFalse(guard.tryAcquire("commit:x10"))
    guard.release("commit:x10", markCompleted = true)

    now = 1_500L
    assertFalse(guard.tryAcquire("commit:x10"))

    now = 3_000L
    assertTrue(guard.tryAcquire("commit:x10"))
  }

  @Test
  fun backoffPolicyRespectsRetryAfterAndCapsDelay() {
    assertTrue(SyncBackoffPolicy.isRetryableStatus(429))
    assertTrue(SyncBackoffPolicy.isRetryableStatus(503))
    assertFalse(SyncBackoffPolicy.isRetryableStatus(404))
    assertEquals(400L, SyncBackoffPolicy.delayMillisForAttempt(0))
    assertEquals(800L, SyncBackoffPolicy.delayMillisForAttempt(1))
    assertEquals(3_000L, SyncBackoffPolicy.delayMillisForAttempt(0, retryAfterSeconds = 3L))
    assertEquals(4_000L, SyncBackoffPolicy.delayMillisForAttempt(10))
  }

  @Test
  fun secretAndPathLeakGuardRedactsSecretsEmailsPrivateUrlsAndInternalPaths() {
    val sampleToken = "ghp_" + "A".repeat(24)
    val sampleKey = "AIza" + "B".repeat(28)
    val raw =
      "Authorization: Bearer secret_token_123456 | $sampleToken | $sampleKey | user@example.org | " +
        "https://raw.githubusercontent.com/privateOwner/privateRepo/main/releases/x10/gl.json | releases/registry.json"

    val report = SecretAndPathLeakGuard.scanAndSanitize(raw)
    assertFalse(report.isClean)
    assertFalse(report.sanitizedText.contains(sampleToken))
    assertFalse(report.sanitizedText.contains(sampleKey))
    assertFalse(report.sanitizedText.contains("user@example.org"))
    assertFalse(report.sanitizedText.contains("privateOwner/privateRepo"))
    assertFalse(report.sanitizedText.contains("releases/registry.json"))

    val userSafe =
      SecretAndPathLeakGuard.sanitizeForUserPortal(
        raw = "HTTP 404 rate limit exceeded at releases/x10/gl.json",
        fallback = "Friendly offline message",
      )
    assertEquals("Friendly offline message", userSafe)
  }

  @Test
  fun localizationSupportsEnglishUrduRtlAndChinese() {
    assertFalse(AppLocale.EN.isRtl)
    assertTrue(AppLocale.UR.isRtl)
    assertFalse(AppLocale.ZH.isRtl)

    val en = OtaLocalization.forLocale(AppLocale.EN)
    val ur = OtaLocalization.forLocale(AppLocale.UR)
    val zh = OtaLocalization.forLocale(AppLocale.ZH)

    assertTrue(en.appTitle.isNotBlank() && ur.appTitle.isNotBlank() && zh.appTitle.isNotBlank())
    assertTrue(en.sectionBatteryGate.contains("30%") && ur.sectionBatteryGate.contains("30%") && zh.sectionBatteryGate.contains("30%"))
    assertTrue(ur.sectionIntegrity.contains("SHA-256") && zh.sectionIntegrity.contains("SHA-256"))
  }
}
