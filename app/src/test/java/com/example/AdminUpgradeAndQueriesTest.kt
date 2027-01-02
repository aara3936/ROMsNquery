package com.example

import com.example.data.json.OtaJsonCodec
import com.example.data.model.AccessControlBundle
import com.example.data.model.BetaApplication
import com.example.data.model.BetaApplicationStatus
import com.example.data.model.BetaFormSchema
import com.example.data.model.DeletedEntityType
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.model.ScheduleMode
import com.example.data.model.TombstoneRecord
import com.example.data.model.TrackControlState
import com.example.data.model.TrackGateStatus
import com.example.domain.BetaProgramManager
import com.example.domain.BulkAdminAction
import com.example.domain.ManifestSyncMerger
import com.example.domain.OtaAdminOperations
import com.example.domain.OtaIntegrityGuard
import com.example.domain.OtaResolver
import com.example.domain.ScheduleWatchCategory
import com.example.domain.UpdateQueryFilter
import com.example.domain.UpdateQueryPreset
import com.example.domain.UpdateQuerySort
import com.example.domain.UpdateResolution
import com.example.ui.DeveloperSection
import com.example.ui.UpdaterUiState
import com.example.util.Formatters
import java.io.File
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdminUpgradeAndQueriesTest {

  private val validSha = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
  private val validUrl = "https://cdn.example.org/roms/ota_verified.zip"

  private fun sampleRelease(
    id: String,
    device: String = "lava",
    region: String = "in",
    channel: ReleaseChannel = ReleaseChannel.STABLE,
    status: ReleaseStatus = ReleaseStatus.ACTIVE,
    halted: Boolean = false,
    slab: RolloutSlab = RolloutSlab(0, 25),
    url: String = validUrl,
    sizeBytes: Long = 1_200_000_000L,
    sha256: String = validSha,
    fromInc: String = "100",
    toInc: String = "105",
    publishAt: String = "",
    expiresAt: String = "",
    changelog: String = "Security and speed improvements",
  ) =
    OtaRelease(
      releaseId = id,
      buildId = "AP3A.261220.001",
      device = device,
      region = region,
      channel = channel,
      fromIncremental = fromInc,
      toIncremental = toInc,
      packageType = PackageType.INCREMENTAL,
      rolloutSlab = slab,
      scheduleMode = if (publishAt.isNotBlank()) ScheduleMode.SCHEDULED else ScheduleMode.IMMEDIATE,
      publishAt = publishAt,
      expiresAt = expiresAt,
      status = status,
      halted = halted,
      url = url,
      sizeBytes = sizeBytes,
      sha256 = sha256,
      changelog = changelog,
    )

  @Test
  fun adminChannelScope_restrictsToStableStagedBetaCb_andHasNoDuplicateStagePresets() {
    assertEquals(
      listOf(ReleaseChannel.STABLE, ReleaseChannel.STAGED, ReleaseChannel.BETA, ReleaseChannel.CB),
      ReleaseChannel.ADMIN_CHANNELS,
    )
    assertFalse(ReleaseChannel.CANARY in ReleaseChannel.ADMIN_CHANNELS)
    assertFalse(ReleaseChannel.HOTFIX in ReleaseChannel.ADMIN_CHANNELS)
    assertEquals(ReleaseChannel.CB, ReleaseChannel.fromWire("cb"))
    assertEquals(ReleaseChannel.CANARY, ReleaseChannel.fromWire("canary"))
    assertEquals(ReleaseChannel.HOTFIX, ReleaseChannel.fromWire("hotfix"))

    // Ensure status presets do NOT duplicate Stable/Beta/Staged/CB stage chips
    val presetLabels = UpdateQueryPreset.entries.map { it.label }
    assertFalse(presetLabels.any { it.contains("Stage:", ignoreCase = true) })
    assertFalse(presetLabels.any { it.equals("Staged", ignoreCase = true) })
    assertFalse(presetLabels.any { it.equals("CB", ignoreCase = true) })

    val rolloutScreen = File("src/main/java/com/example/ui/developer_portal/DeveloperRolloutAndPublishScreen.kt")
    if (rolloutScreen.exists()) {
      assertFalse(
        "Rollout filter chips must not show duplicate 'Stage:' prefix",
        rolloutScreen.readText().contains("\"Stage: "),
      )
    }
  }

  @Test
  fun developerSections_defaultToSetupFirst_withCleanFourTabLayout() {
    val primary = DeveloperSection.PRIMARY_SECTIONS
    assertEquals(3, primary.size)
    assertEquals(
      listOf(DeveloperSection.SETUP, DeveloperSection.DEVICES, DeveloperSection.ROLLOUT),
      primary,
    )
    assertEquals(DeveloperSection.SETUP, com.example.ui.AdminUiState().section)
    assertEquals(com.example.ui.AdminSection.SETUP, com.example.ui.AdminUiState().activeAdminTab)
    assertEquals(
      listOf(
        com.example.ui.AdminSection.SETUP,
        com.example.ui.AdminSection.DEVICES,
        com.example.ui.AdminSection.RELEASES,
        com.example.ui.AdminSection.TOOLS,
      ),
      com.example.ui.AdminSection.entries,
    )
    assertEquals("Devices", DeveloperSection.DEVICES.label)
    assertEquals("Beta", DeveloperSection.HEALTH.label)
    assertEquals("Releases", DeveloperSection.ROLLOUT.label)
    assertEquals("Setup", DeveloperSection.SETUP.label)
    assertEquals("Build", DeveloperSection.AUTHORING.label)
    assertEquals(7, DeveloperSection.entries.size)

    val shellFile = File("src/main/java/com/example/ui/developer_portal/DeveloperPortalShell.kt")
    if (shellFile.exists()) {
      val shellSource = shellFile.readText()
      assertTrue(shellSource.contains("dev_open_diagnostics_topbar_button"))
      assertTrue(shellSource.contains("dev_open_setup_topbar_button"))
    }
  }

  @Test
  fun userMode_defaultsToStable_hidesTrackPillRow_andUsesOverflowMenuForOptionalTracks() {
    val defaultUpdater = UpdaterUiState()
    assertEquals(ReleaseChannel.STABLE, defaultUpdater.channelFilter)
    assertEquals("Early Access", ReleaseChannel.STAGED.label)

    val userScreenFile = File("src/main/java/com/example/ui/user_portal/UserPortalScreen.kt")
    val trackCardsFile = File("src/main/java/com/example/ui/user_portal/UserBetaApplicationCards.kt")
    val mainActivityFile = File("src/main/java/com/example/MainActivity.kt")
    if (userScreenFile.exists() && trackCardsFile.exists() && mainActivityFile.exists()) {
      val screenSource = userScreenFile.readText()
      val cardsSource = trackCardsFile.readText()
      val activitySource = mainActivityFile.readText()

      // No cluttered track pill row or locked-state helper wall in /user
      assertFalse("UserPortalScreen must not show Preferred Channel", screenSource.contains("Preferred Channel"))
      assertFalse("UserPortalScreen must not iterate ReleaseChannel.entries", screenSource.contains("ReleaseChannel.entries"))
      assertFalse("UserPortalScreen must not render UserUpdateTrackCard pill row", screenSource.contains("UserUpdateTrackCard"))
      assertFalse("Track cards must not include Any Safe pill", cardsSource.contains("Any Safe"))
      assertFalse("Track cards must not include Beta (Closed) pill", cardsSource.contains("Beta (Closed)"))
      assertFalse("Track cards must not include CB (Closed) pill", cardsSource.contains("CB (Closed)"))
      assertFalse("Track cards must not expose Canary", cardsSource.contains("Canary"))
      assertFalse("Track cards must not expose Hotfix", cardsSource.contains("Hotfix"))
      assertTrue("UserPortalScreen must show subtle active indicator only when Early Access/Beta selected", screenSource.contains("ActiveTrackIndicatorBanner"))
      assertTrue("UserPortalScreen must keep BetaApplicationFormDialog", screenSource.contains("BetaApplicationFormDialog"))

      // Top-right overflow menu (⋮) with Check for updates, Early Access, Beta (and NO CB)
      assertTrue("MainActivity must provide user overflow menu button", activitySource.contains("user_overflow_menu_button"))
      assertTrue(
        "MainActivity overflow menu must include localized Check for updates",
        activitySource.contains("menuStrings.checkForUpdates") &&
          com.example.ui.i18n.OtaLocalization.english.checkForUpdates == "Check for updates",
      )
      assertTrue("MainActivity overflow menu must gate Early Access", activitySource.contains("earlyAccessOpen"))
      assertTrue("MainActivity overflow menu must gate Beta", activitySource.contains("betaOpen"))
      assertFalse("MainActivity overflow menu must keep CB out of User Mode", activitySource.contains("ReleaseChannel.CB"))
    }
  }

  @Test
  fun queryFiltering_singleStageFilter_sorting_coverageAndExports() {
    val releases =
      listOf(
        sampleRelease("r-stable", device = "lava", toInc = "105", sizeBytes = 500L, channel = ReleaseChannel.STABLE, changelog = "Fix, \"camera\" crash"),
        sampleRelease("r-beta", device = "x9", region = "eu", toInc = "110", sizeBytes = 900L, channel = ReleaseChannel.BETA),
        sampleRelease("r-staged", device = "lava", toInc = "102", sizeBytes = 300L, channel = ReleaseChannel.STAGED, status = ReleaseStatus.PAUSED),
        sampleRelease("r-cb", device = "lava", region = "pk", toInc = "108", sizeBytes = 700L, channel = ReleaseChannel.CB),
        sampleRelease("r-bad-sha", device = "lava", region = "global", toInc = "101", sizeBytes = 200L, sha256 = Formatters.EMPTY_FILE_SHA256),
      )

    assertEquals(5, OtaAdminOperations.filterReleasesForQuery(releases, UpdateQueryFilter()).size)
    assertEquals(
      listOf("r-stable", "r-bad-sha"),
      OtaAdminOperations.filterReleasesForQuery(releases, UpdateQueryFilter(adminChannelFilter = ReleaseChannel.STABLE)).map { it.releaseId },
    )
    assertEquals(
      listOf("r-beta"),
      OtaAdminOperations.filterReleasesForQuery(releases, UpdateQueryFilter(adminChannelFilter = ReleaseChannel.BETA)).map { it.releaseId },
    )
    assertEquals(
      listOf("r-staged"),
      OtaAdminOperations.filterReleasesForQuery(releases, UpdateQueryFilter(adminChannelFilter = ReleaseChannel.STAGED)).map { it.releaseId },
    )
    assertEquals(
      listOf("r-cb"),
      OtaAdminOperations.filterReleasesForQuery(releases, UpdateQueryFilter(adminChannelFilter = ReleaseChannel.CB)).map { it.releaseId },
    )
    assertEquals(
      listOf("r-staged", "r-bad-sha"),
      OtaAdminOperations.filterReleasesForQuery(releases, UpdateQueryFilter(preset = UpdateQueryPreset.BLOCKED_OR_HALTED)).map { it.releaseId },
    )
    assertEquals(
      listOf("r-bad-sha"),
      OtaAdminOperations.filterReleasesForQuery(releases, UpdateQueryFilter(preset = UpdateQueryPreset.MISSING_DETAILS)).map { it.releaseId },
    )
    assertEquals(
      listOf("r-stable"),
      OtaAdminOperations.filterReleasesForQuery(releases, UpdateQueryFilter(searchText = "camera")).map { it.releaseId },
    )
    // Sorting check
    assertEquals(
      "r-beta",
      OtaAdminOperations.filterReleasesForQuery(releases, UpdateQueryFilter(sortBy = UpdateQuerySort.NEWEST_BUILD)).first().releaseId,
    )
    assertEquals(
      "r-beta",
      OtaAdminOperations.filterReleasesForQuery(releases, UpdateQueryFilter(sortBy = UpdateQuerySort.LARGEST_FIRST)).first().releaseId,
    )
    assertTrue(
      OtaAdminOperations.filterReleasesForQuery(releases, UpdateQueryFilter(sortBy = UpdateQuerySort.ISSUES_FIRST))
        .first().releaseId in setOf("r-staged", "r-bad-sha"),
    )

    val regions =
      listOf(
        RegionRegistryEntry(code = "in", carrierTag = "IN", isActive = true),
        RegionRegistryEntry(code = "global", carrierTag = "GL", isActive = true),
        RegionRegistryEntry(code = "jp", carrierTag = "JP", isActive = true),
      )
    val coverage = OtaAdminOperations.computeRegionCoverage("lava", regions, releases).associateBy { it.regionCode }
    assertEquals("Ready", coverage["in"]?.statusLabel)
    assertEquals("Blocked", coverage["global"]?.statusLabel)
    assertEquals("Not Set Up", coverage["jp"]?.statusLabel)

    val csv = OtaAdminOperations.exportReleasesCsv(releases)
    assertTrue(csv.startsWith("release_id,device,region,stage,status,"))
    assertTrue(csv.contains("r-bad-sha"))
    assertTrue(csv.contains("BLOCKED"))

    val jsonArr = JSONArray(OtaAdminOperations.exportReleasesJson(releases))
    assertEquals(5, jsonArr.length())
    assertTrue(jsonArr.getJSONObject(0).has("stage"))

    val summary = OtaAdminOperations.exportQuerySummaryText(releases, "All Updates")
    assertTrue(summary.contains("Total updates shown: 5"))
    assertTrue(summary.contains("Ready to download: 3"))
  }

  @Test
  fun diagnostics_allDeviceSummaries_andConflictDetection_spotIssuesClearly() {
    val devices = listOf(DeviceRegistryEntry(codename = "lava", displayName = "Lava Phone"))
    val regions =
      listOf(
        RegionRegistryEntry(code = "in", carrierTag = "IN", isActive = true),
        RegionRegistryEntry(code = "eu", carrierTag = "EU", isActive = true),
      )
    val dupA = sampleRelease("dup-a", device = "lava", region = "in", fromInc = "100", toInc = "105", url = "https://cdn.example.org/shared.zip")
    val dupB = sampleRelease("dup-b", device = "lava", region = "in", fromInc = "100", toInc = "105", url = "https://cdn.example.org/other.zip")
    val sharedUrl = sampleRelease("shared-eu", device = "x9", region = "eu", fromInc = "200", toInc = "201", url = "https://cdn.example.org/shared.zip")
    val badEntry = sampleRelease("bad", url = "http://insecure.example.org/rom.zip", sizeBytes = 0L, sha256 = Formatters.EMPTY_FILE_SHA256)

    val checklist = OtaAdminOperations.diagnoseReleaseChecklist(badEntry)
    assertEquals(3, checklist.count { !it.ok })

    val conflicts = OtaAdminOperations.detectDuplicateConflicts(listOf(dupA, dupB, sharedUrl))
    assertEquals(2, conflicts.size)

    val summaries = OtaAdminOperations.computeAllDeviceSummaries(devices, regions, listOf(dupA, dupB, sharedUrl))
    assertEquals(2, summaries.size)
    assertEquals("Lava Phone", summaries.first { it.deviceCodename == "lava" }.displayName)
    assertEquals(1, summaries.first { it.deviceCodename == "lava" }.coveredRegions)
  }

  @Test
  fun bulkActions_strictlyBlockUnverifiedEmptyShaNonHttpsAndZeroSize() {
    val validActive = sampleRelease("good-active", status = ReleaseStatus.ACTIVE, slab = RolloutSlab(0, 25))
    val validPaused = sampleRelease("good-paused", status = ReleaseStatus.PAUSED, slab = RolloutSlab(0, 25))
    val badEmptySha = sampleRelease("bad-empty-sha", status = ReleaseStatus.PAUSED, sha256 = Formatters.EMPTY_FILE_SHA256)
    val badHttp = sampleRelease("bad-http", status = ReleaseStatus.ACTIVE, url = "http://cdn.example.org/rom.zip")
    val badZeroSize = sampleRelease("bad-size", status = ReleaseStatus.ACTIVE, sizeBytes = 0L)
    val badEmptyUrl = sampleRelease("bad-url", status = ReleaseStatus.ACTIVE, url = "")
    val all = listOf(validActive, validPaused, badEmptySha, badHttp, badZeroSize, badEmptyUrl)

    val resumed = OtaAdminOperations.applyBulkActionWithGuard(all, BulkAdminAction.RESUME_VERIFIED)
    assertEquals(1, resumed.appliedCount)
    assertEquals(listOf("bad-empty-sha"), resumed.blockedIds)
    assertEquals(ReleaseStatus.ACTIVE, resumed.updatedReleases.first { it.releaseId == "good-paused" }.status)
    assertEquals(ReleaseStatus.PAUSED, resumed.updatedReleases.first { it.releaseId == "bad-empty-sha" }.status)

    val promoted = OtaAdminOperations.applyBulkActionWithGuard(all, BulkAdminAction.PROMOTE_NEXT_WAVE)
    assertEquals(1, promoted.appliedCount)
    assertEquals(setOf("good-paused", "bad-empty-sha", "bad-http", "bad-size", "bad-url"), promoted.blockedIds.toSet())
    assertEquals(RolloutSlab(0, 25), promoted.updatedReleases.first { it.releaseId == "bad-http" }.rolloutSlab)

    val full = OtaAdminOperations.applyBulkActionWithGuard(all, BulkAdminAction.ROLLOUT_100)
    assertEquals(1, full.appliedCount)
    assertEquals(setOf("good-paused", "bad-empty-sha", "bad-http", "bad-size", "bad-url"), full.blockedIds.toSet())
    assertEquals(RolloutSlab.FULL_0_100, full.updatedReleases.first { it.releaseId == "good-active" }.rolloutSlab)
    assertEquals(RolloutSlab(0, 25), full.updatedReleases.first { it.releaseId == "bad-size" }.rolloutSlab)

    val paused = OtaAdminOperations.applyBulkActionWithGuard(listOf(validActive, validPaused), BulkAdminAction.PAUSE_ACTIVE)
    assertEquals(1, paused.appliedCount)
    assertEquals(ReleaseStatus.PAUSED, paused.updatedReleases.first { it.releaseId == "good-active" }.status)
  }

  @Test
  fun readinessAndScheduleWatch_reflectHealthAndStaleFallback() {
    val nowMs = 1_797_760_000_000L
    val devices = listOf(DeviceRegistryEntry(codename = "lava", displayName = "Lava"))
    val regions = listOf(RegionRegistryEntry(code = "in", carrierTag = "IN", isActive = true))
    val healthy = sampleRelease(id = "ok", publishAt = "2026-12-30T00:00:00Z", expiresAt = "2026-12-22T00:00:00Z")
    val expired = sampleRelease(id = "old", expiresAt = "2026-12-01T00:00:00Z")

    val freshReport =
      OtaAdminOperations.computeReadinessReport(listOf(healthy), devices, regions, isRepoConnected = true, isStaleFallbackActive = false)
    val staleReport =
      OtaAdminOperations.computeReadinessReport(listOf(healthy), devices, regions, isRepoConnected = true, isStaleFallbackActive = true)
    assertEquals(100, freshReport.scorePercent)
    assertEquals(85, staleReport.scorePercent)
    assertTrue(staleReport.insights.any { it.contains("last saved snapshot") })

    val watch = OtaAdminOperations.evaluateScheduleAndExpiryWatch(listOf(healthy, expired), nowMillis = nowMs)
    val categories = watch.map { it.category }.toSet()
    assertTrue(ScheduleWatchCategory.SCHEDULED in categories)
    assertTrue(ScheduleWatchCategory.EXPIRING_SOON in categories)
    assertTrue(ScheduleWatchCategory.EXPIRED in categories)
  }

  @Test
  fun betaProgram_tracksStayClosedUntilVerifiedBetaOrCbReleaseExists() {
    val stable = sampleRelease("r-stable", device = "lava", region = "in", channel = ReleaseChannel.STABLE)
    val early = sampleRelease("r-early", device = "lava", region = "in", channel = ReleaseChannel.STAGED)
    val unverifiedBeta =
      sampleRelease(
        id = "r-beta-bad",
        device = "lava",
        region = "in",
        channel = ReleaseChannel.BETA,
        sha256 = Formatters.EMPTY_FILE_SHA256,
      )
    val haltedCb =
      sampleRelease(
        id = "r-cb-halted",
        device = "lava",
        region = "in",
        channel = ReleaseChannel.CB,
        halted = true,
      )

    val closedAvail =
      BetaProgramManager.computeTrackAvailability(
        releases = listOf(stable, early, unverifiedBeta, haltedCb),
        device = "lava",
        region = "in",
      )
    assertTrue(closedAvail.stableOpen)
    assertTrue(closedAvail.earlyAccessOpen)
    assertFalse("Unverified Beta release must keep Beta track closed", closedAvail.betaOpen)
    assertFalse("Halted CB release must keep CB track closed", closedAvail.cbOpen)

    val validBeta = sampleRelease("r-beta-ok", device = "lava", region = "in", channel = ReleaseChannel.BETA)
    val validCb = sampleRelease("r-cb-ok", device = "lava", region = "in", channel = ReleaseChannel.CB)
    val openAvail =
      BetaProgramManager.computeTrackAvailability(
        releases = listOf(stable, validBeta, validCb),
        device = "lava",
        region = "in",
      )
    assertTrue(openAvail.betaOpen)
    assertTrue(openAvail.cbOpen)
  }

  @Test
  fun betaProgram_isolatesPublicTracks_andRequiresPerPersonDeveloperApproval() {
    val stable = sampleRelease("r-stable", device = "lava", region = "in", channel = ReleaseChannel.STABLE)
    val early = sampleRelease("r-early", device = "lava", region = "in", channel = ReleaseChannel.STAGED)
    val beta = sampleRelease("r-beta", device = "lava", region = "in", channel = ReleaseChannel.BETA)
    val cb = sampleRelease("r-cb", device = "lava", region = "in", channel = ReleaseChannel.CB)
    val all = listOf(stable, early, beta, cb)

    val aliceApproved =
      BetaApplication(
        applicationId = "app-alice",
        applicantName = "Alice",
        applicantEmail = "alice@example.com",
        device = "lava",
        region = "in",
        track = ReleaseChannel.BETA,
        status = BetaApplicationStatus.APPROVED,
        submittedAt = "2026-12-20T05:00:00Z",
      )
    val bobDeclined =
      BetaApplication(
        applicationId = "app-bob",
        applicantName = "Bob",
        applicantEmail = "bob@example.com",
        device = "lava",
        region = "in",
        track = ReleaseChannel.BETA,
        status = BetaApplicationStatus.DECLINED,
        submittedAt = "2026-12-20T06:00:00Z",
      )
    val apps = listOf(aliceApproved, bobDeclined)

    // Public Any Safe / Stable / Early Access never leak Beta or CB builds, even for approved testers.
    val publicVisible =
      BetaProgramManager.filterPublicOrApprovedReleases(
        releases = all,
        selectedTrack = null,
        device = "lava",
        region = "in",
        applicantEmail = "alice@example.com",
        applications = apps,
      )
    assertEquals(listOf("r-stable", "r-early"), publicVisible.map { it.releaseId })

    // Unapproved / declined user cannot access Beta or CB downloads.
    assertTrue(
      BetaProgramManager.filterPublicOrApprovedReleases(
        releases = all,
        selectedTrack = ReleaseChannel.BETA,
        device = "lava",
        region = "in",
        applicantEmail = "bob@example.com",
        applications = apps,
      ).isEmpty(),
    )
    assertFalse(
      BetaProgramManager.isUserApprovedForTrack(
        applications = apps,
        track = ReleaseChannel.CB,
        device = "lava",
        region = "in",
        applicantEmail = "alice@example.com",
      ),
    )

    // Approved user unlocks only the approved track.
    val aliceBeta =
      BetaProgramManager.filterPublicOrApprovedReleases(
        releases = all,
        selectedTrack = ReleaseChannel.BETA,
        device = "lava",
        region = "in",
        applicantEmail = "alice@example.com",
        applications = apps,
      )
    assertEquals(listOf("r-beta"), aliceBeta.map { it.releaseId })
  }

  @Test
  fun betaApplications_jsonCodecRoundTrip_andMergePrefersReviewedStatus() {
    val pendingLocal =
      BetaApplication(
        applicationId = "app-1",
        applicantName = "Neha",
        applicantEmail = "neha@example.com",
        device = "lava",
        region = "in",
        track = ReleaseChannel.CB,
        currentBuild = "100",
        note = "Ready to test CB",
        status = BetaApplicationStatus.PENDING,
        submittedAt = "2026-12-20T04:00:00Z",
      )
    val singleJson = OtaJsonCodec.serializeSingleApplication(pendingLocal)
    val parsedSingle = OtaJsonCodec.parseSingleApplication(singleJson).getOrThrow()
    assertEquals("Neha", parsedSingle.applicantName)
    assertEquals(ReleaseChannel.CB, parsedSingle.track)

    val approvedRemote =
      pendingLocal.copy(
        status = BetaApplicationStatus.APPROVED,
        reviewedAt = "2026-12-20T06:00:00Z",
        reviewNote = "Welcome to CB",
      )
    val serializedList = OtaJsonCodec.serializeBetaApplications(listOf(approvedRemote), "2026-12-20T06:00:00Z")
    val parsedList = OtaJsonCodec.parseBetaApplications(serializedList).getOrThrow()
    assertEquals(1, parsedList.size)
    assertEquals(BetaApplicationStatus.APPROVED, parsedList.first().status)

    val merged = BetaProgramManager.mergeApplications(listOf(pendingLocal), parsedList)
    assertEquals(1, merged.size)
    assertEquals(BetaApplicationStatus.APPROVED, merged.first().status)
    assertEquals("Welcome to CB", merged.first().reviewNote)
  }

  @Test
  fun earlyAccessAndBeta_preserveOtaIntegrityGuardBuildHaltedAndKeepCbOutOfUserMode() {
    val badEarlyAccess =
      sampleRelease(
        id = "r-ea-empty-sha",
        device = "lava",
        region = "in",
        channel = ReleaseChannel.STAGED,
        sha256 = Formatters.EMPTY_FILE_SHA256,
      )
    val badBetaZeroSize =
      sampleRelease(
        id = "r-beta-zero-size",
        device = "lava",
        region = "in",
        channel = ReleaseChannel.BETA,
        sizeBytes = 0L,
      )
    val badEarlyHttp =
      sampleRelease(
        id = "r-ea-http",
        device = "lava",
        region = "in",
        channel = ReleaseChannel.STAGED,
        url = "http://insecure.example.org/rom.zip",
      )
    val validCb = sampleRelease("r-cb-internal", device = "lava", region = "in", channel = ReleaseChannel.CB)

    // Unverified Early Access and Beta entries stay unavailable in overflow track availability
    val avail =
      BetaProgramManager.computeTrackAvailability(
        releases = listOf(badEarlyAccess, badBetaZeroSize, badEarlyHttp, validCb),
        device = "lava",
        region = "in",
      )
    assertFalse(avail.earlyAccessOpen)
    assertFalse(avail.betaOpen)

    // CB is strictly excluded from User Mode even if selected directly
    assertTrue(
      BetaProgramManager.filterPublicOrApprovedReleases(
        releases = listOf(validCb),
        selectedTrack = ReleaseChannel.CB,
        device = "lava",
        region = "in",
        applicantEmail = "alice@example.com",
        applications =
          listOf(
            BetaApplication(
              applicationId = "app-cb",
              applicantName = "Alice",
              applicantEmail = "alice@example.com",
              device = "lava",
              region = "in",
              track = ReleaseChannel.CB,
              status = BetaApplicationStatus.APPROVED,
            )
          ),
      ).isEmpty(),
    )

    // Resolving Early Access or approved Beta with bad artifacts still triggers BuildHalted
    val eaRes =
      OtaIntegrityGuard.guardUserDownloadResolution(
        OtaResolver.resolve(
          releases = listOf(badEarlyAccess),
          device = "lava",
          region = "in",
          currentIncremental = "100",
          channelFilter = ReleaseChannel.STAGED,
          clientBucket = 12,
        )
      )
    assertTrue(eaRes is UpdateResolution.BuildHalted)

    val betaRes =
      OtaIntegrityGuard.guardUserDownloadResolution(
        OtaResolver.resolve(
          releases = listOf(badBetaZeroSize),
          device = "lava",
          region = "in",
          currentIncremental = "100",
          channelFilter = ReleaseChannel.BETA,
          clientBucket = 12,
        )
      )
    assertTrue(betaRes is UpdateResolution.BuildHalted)
  }

  @Test
  fun channelAliases_andAccessControlBundleV2RoundTrip_andV1BackwardsCompat() {
    assertEquals(ReleaseChannel.STAGED, ReleaseChannel.fromWire("early_access"))
    assertEquals(ReleaseChannel.STAGED, ReleaseChannel.fromWire("earlyaccess"))
    assertEquals(ReleaseChannel.BETA, ReleaseChannel.fromWire("closed_beta"))
    assertEquals(ReleaseChannel.BETA, ReleaseChannel.fromWire("closedbeta"))
    assertEquals(BetaApplicationStatus.DECLINED, BetaApplicationStatus.fromWire("rejected"))
    assertEquals(BetaApplicationStatus.REVOKED, BetaApplicationStatus.fromWire("revoked"))
    assertEquals("Rejected", BetaApplicationStatus.DECLINED.label)
    assertEquals("Revoked", BetaApplicationStatus.REVOKED.label)

    val bundle =
      AccessControlBundle(
        updatedAt = "2026-12-22T03:00:00Z",
        trackControls =
          listOf(
            TrackControlState(
              device = "x10",
              region = "gl",
              earlyAccessEnabled = true,
              earlyAccessPublished = true,
              earlyAccessLocked = false,
              earlyAccessReleaseId = "x10-gl-ea-1",
              closedBetaEnabled = true,
              closedBetaPublished = true,
              closedBetaLocked = false,
              closedBetaReleaseId = "x10-gl-cb-1",
              closedBetaAllowlist = listOf("tester_handle", "vip@example.com"),
              updatedAt = "2026-12-22T03:00:00Z",
            )
          ),
        applications =
          listOf(
            BetaApplication(
              applicationId = "app-handle",
              applicantName = "Zain",
              applicantEmail = "",
              userHandle = "tester_handle",
              device = "x10",
              region = "gl",
              track = ReleaseChannel.BETA,
              consentAccepted = true,
              status = BetaApplicationStatus.APPROVED,
              submittedAt = "2026-12-22T02:00:00Z",
            )
          ),
      )

    val serialized = OtaJsonCodec.serializeAccessControlBundle(bundle)
    assertTrue(serialized.contains("nextos.beta_applications.v2"))
    val parsed = OtaJsonCodec.parseAccessControlBundle(serialized).getOrThrow()
    assertEquals(1, parsed.trackControls.size)
    assertEquals("x10-gl-ea-1", parsed.trackControls.first().earlyAccessReleaseId)
    assertEquals(listOf("tester_handle", "vip@example.com"), parsed.trackControls.first().closedBetaAllowlist)
    assertEquals(1, parsed.applications.size)
    assertEquals("tester_handle", parsed.applications.first().userHandle)
    assertTrue(parsed.applications.first().consentAccepted)

    val v1Json = """{"schema":"otaforge.beta_applications.v1","updated_at":"2026-12-20T00:00:00Z","applications":[]}"""
    val parsedV1 = OtaJsonCodec.parseAccessControlBundle(v1Json).getOrThrow()
    assertTrue(parsedV1.trackControls.isEmpty())
    assertTrue(parsedV1.applications.isEmpty())
  }

  @Test
  fun earlyAccess_nonApplicationMode_respectsAdminLockAndPublishState() {
    val eaRelease = sampleRelease("r-ea", device = "x10", region = "gl", channel = ReleaseChannel.STAGED)
    val lockedControl =
      TrackControlState(
        device = "x10",
        region = "gl",
        earlyAccessEnabled = true,
        earlyAccessPublished = false,
        earlyAccessLocked = true,
      )

    val lockedAvail =
      BetaProgramManager.computeTrackAvailability(
        releases = listOf(eaRelease),
        device = "x10",
        region = "gl",
        trackControls = listOf(lockedControl),
      )
    assertFalse(lockedAvail.earlyAccessOpen)
    assertFalse(lockedAvail.isTrackOpen(ReleaseChannel.STAGED))
    assertEquals(TrackGateStatus.LOCKED, lockedAvail.earlyAccessStatus)
    assertTrue(
      BetaProgramManager.filterPublicOrApprovedReleases(
        releases = listOf(eaRelease),
        selectedTrack = ReleaseChannel.STAGED,
        device = "x10",
        region = "gl",
        applicantEmail = "",
        applications = emptyList(),
        trackControls = listOf(lockedControl),
      ).isEmpty()
    )

    val openControl =
      lockedControl.copy(
        earlyAccessPublished = true,
        earlyAccessLocked = false,
        earlyAccessReleaseId = "r-ea",
      )
    val openAvail =
      BetaProgramManager.computeTrackAvailability(
        releases = listOf(eaRelease),
        device = "x10",
        region = "gl",
        trackControls = listOf(openControl),
      )
    assertTrue(openAvail.earlyAccessOpen)
    assertTrue(openAvail.isTrackOpen(ReleaseChannel.STAGED))
    assertEquals(TrackGateStatus.ACTIVE, openAvail.earlyAccessStatus)
    assertEquals(
      listOf("r-ea"),
      BetaProgramManager.filterPublicOrApprovedReleases(
        releases = listOf(eaRelease),
        selectedTrack = ReleaseChannel.STAGED,
        device = "x10",
        region = "gl",
        applicantEmail = "",
        applications = emptyList(),
        trackControls = listOf(openControl),
      ).map { it.releaseId },
    )
  }

  @Test
  fun closedBeta_applicationAllowlistApproveAndRevokeLifecycle() {
    val cbRelease = sampleRelease("r-beta-1", device = "x10", region = "gl", channel = ReleaseChannel.BETA)
    val otherBeta = sampleRelease("r-beta-2", device = "x10", region = "gl", channel = ReleaseChannel.BETA)
    val control =
      TrackControlState(
        device = "x10",
        region = "gl",
        closedBetaEnabled = true,
        closedBetaPublished = true,
        closedBetaLocked = false,
        closedBetaReleaseId = "r-beta-1",
        closedBetaAllowlist = listOf("sara_id"),
      )

    // Pending applicant stays locked
    val pendingApp =
      BetaApplication(
        applicationId = "app-omar",
        applicantName = "Omar",
        applicantEmail = "omar@example.com",
        userHandle = "omar_id",
        device = "x10",
        region = "gl",
        track = ReleaseChannel.BETA,
        status = BetaApplicationStatus.PENDING,
      )
    assertFalse(
      BetaProgramManager.isUserApprovedForTrack(
        applications = listOf(pendingApp),
        track = ReleaseChannel.BETA,
        device = "x10",
        region = "gl",
        applicantEmail = "omar@example.com",
        userHandle = "omar_id",
        trackControls = listOf(control),
      )
    )
    val betaFeedAvail =
      BetaProgramManager.computeTrackAvailability(
        releases = listOf(cbRelease, otherBeta),
        device = "x10",
        region = "gl",
        trackControls = listOf(control),
      )
    assertTrue(betaFeedAvail.betaOpen)
    assertEquals(TrackGateStatus.OPEN, betaFeedAvail.closedBetaStatus)
    assertEquals(
      BetaApplicationStatus.PENDING,
      BetaProgramManager.findMatchingApplication(
        applications = listOf(pendingApp),
        track = ReleaseChannel.BETA,
        device = "x10",
        region = "gl",
        applicantEmail = "omar@example.com",
        userHandle = "omar_id",
      )?.status,
    )

    // Allowlisted user unlocks only scoped release ID
    assertEquals(
      listOf("r-beta-1"),
      BetaProgramManager.filterPublicOrApprovedReleases(
        releases = listOf(cbRelease, otherBeta),
        selectedTrack = ReleaseChannel.BETA,
        device = "x10",
        region = "gl",
        applicantEmail = "",
        applications = emptyList(),
        trackControls = listOf(control),
        userHandle = "sara_id",
      ).map { it.releaseId },
    )

    // Explicit REVOKED status overrides stale allowlist entry
    val revokedApp = pendingApp.copy(userHandle = "sara_id", applicantEmail = "sara@example.com", status = BetaApplicationStatus.REVOKED)
    assertFalse(
      BetaProgramManager.isUserApprovedForTrack(
        applications = listOf(revokedApp),
        track = ReleaseChannel.BETA,
        device = "x10",
        region = "gl",
        applicantEmail = "sara@example.com",
        userHandle = "sara_id",
        trackControls = listOf(control),
      )
    )
  }

  @Test
  fun userPortal_excludesTechnicalDiagnostics_andGatesLogsBehindAdminUnlock() {
    val userScreen = File("src/main/java/com/example/ui/user_portal/UserPortalScreen.kt").readText()
    val userCards = File("src/main/java/com/example/ui/user_portal/UserPortalUpdateCards.kt").readText()
    val mainActivity = File("src/main/java/com/example/MainActivity.kt").readText()
    val setupScreen = File("src/main/java/com/example/ui/developer_portal/DeveloperSetupScreen.kt").readText()

    assertFalse(userScreen.contains("user_error_open_diagnostics_button"))
    assertFalse(userScreen.contains("user_resolution_open_diagnostics_button"))
    assertFalse(userScreen.contains("manifestPath"))
    assertFalse(userCards.contains("toggle_user_diagnostics_trace"))
    assertFalse(userCards.contains("OemChecksBox"))
    assertFalse(mainActivity.contains("user_menu_diagnostics"))
    val normalizedMain = mainActivity.replace(Regex("\\s+"), " ")
    assertTrue(
      normalizedMain.contains("uiState.showDiagnosticsSheet && uiState.portalRoute == PortalRoute.DEVELOPER && uiState.admin.isDeveloperUnlocked")
    )
    assertTrue(setupScreen.contains("setup_open_diagnostics_button"))
  }

  @Test
  fun tombstones_persistInRegistryAndBundle_andPreventResurrection() {
    val devices =
      listOf(
        DeviceRegistryEntry(codename = "x10", displayName = "X10"),
        DeviceRegistryEntry(codename = "olddev", displayName = "Old Device"),
      )
    val regions = listOf(RegionRegistryEntry(code = "gl", carrierTag = "GL", isActive = true))
    val registryJson =
      OtaJsonCodec.serializeRegistry(
        devices = listOf(devices.first()),
        regions = regions,
        deletedIds = setOf("olddev", "releases/olddev/gl.json"),
      )
    assertTrue(registryJson.contains("deleted_ids"))
    val parsedDeleted = OtaJsonCodec.parseRegistryDeletedIds(registryJson)
    assertTrue("olddev" in parsedDeleted)
    assertTrue("releases/olddev/gl.json" in parsedDeleted)

    // Merging remote devices containing the tombstoned device must NOT resurrect it
    val mergedRegistry =
      ManifestSyncMerger.mergeRegistry(
        remoteDevices = devices,
        localDevices = listOf(devices.first()),
        removedDeviceCodenames = parsedDeleted,
        remoteRegions = regions,
        localRegions = regions,
      )
    assertEquals(listOf("x10"), mergedRegistry.devices.map { it.codename })

    // Bundle tombstones round-trip and filter out deleted Beta applications
    val keepApp =
      BetaApplication(
        applicationId = "app-keep",
        applicantName = "Keep User",
        applicantEmail = "keep@example.com",
        device = "x10",
        region = "gl",
        track = ReleaseChannel.BETA,
        status = BetaApplicationStatus.PENDING,
      )
    val deletedApp =
      BetaApplication(
        applicationId = "app-del",
        applicantName = "Deleted User",
        applicantEmail = "deleted@example.com",
        device = "x10",
        region = "gl",
        track = ReleaseChannel.BETA,
        status = BetaApplicationStatus.PENDING,
      )
    val tombstones =
      listOf(
        TombstoneRecord(
          id = "app-del",
          entityType = DeletedEntityType.APPLICATION,
          label = "Deleted User (x10/GL)",
          deletedAt = "2026-12-23T01:00:00Z",
          syncedToRepo = true,
        )
      )
    val bundleJson =
      OtaJsonCodec.serializeAccessControlBundle(
        AccessControlBundle(
          applications = listOf(keepApp, deletedApp),
          deletedIds = setOf("app-del"),
          tombstones = tombstones,
          updatedAt = "2026-12-23T01:00:00Z",
        )
      )
    val parsedBundle = OtaJsonCodec.parseAccessControlBundle(bundleJson).getOrThrow()
    assertEquals(listOf("app-keep"), parsedBundle.applications.map { it.applicationId })
    assertEquals(1, parsedBundle.tombstones.size)
    assertTrue(parsedBundle.tombstones.first().syncedToRepo)

    val mergedApps =
      BetaProgramManager.mergeApplications(
        localApps = listOf(keepApp),
        remoteApps = listOf(keepApp, deletedApp),
        deletedIds = parsedBundle.deletedIds,
      )
    assertEquals(listOf("app-keep"), mergedApps.map { it.applicationId })
  }

  @Test
  fun openCb_unlocksBetaDirectly_whileClosedCbBlocksUnapprovedUsers() {
    val betaRelease = sampleRelease("r-beta-open", device = "x10", region = "gl", channel = ReleaseChannel.BETA)
    val openCbControl =
      TrackControlState(
        device = "x10",
        region = "gl",
        closedBetaEnabled = true,
        closedBetaPublished = true,
        closedBetaLocked = false,
        closedBetaOpenMode = true,
      )
    val closedCbControl = openCbControl.copy(closedBetaOpenMode = false)

    val openAvail =
      BetaProgramManager.computeTrackAvailability(
        releases = listOf(betaRelease),
        device = "x10",
        region = "gl",
        trackControls = listOf(openCbControl),
      )
    assertTrue(openAvail.betaOpen)
    assertEquals(TrackGateStatus.ACTIVE, openAvail.closedBetaStatus)
    assertEquals(
      listOf("r-beta-open"),
      BetaProgramManager.filterPublicOrApprovedReleases(
        releases = listOf(betaRelease),
        selectedTrack = ReleaseChannel.BETA,
        device = "x10",
        region = "gl",
        applicantEmail = "",
        applications = emptyList(),
        trackControls = listOf(openCbControl),
      ).map { it.releaseId },
    )

    val closedAvail =
      BetaProgramManager.computeTrackAvailability(
        releases = listOf(betaRelease),
        device = "x10",
        region = "gl",
        trackControls = listOf(closedCbControl),
      )
    assertEquals(TrackGateStatus.OPEN, closedAvail.closedBetaStatus)
    assertTrue(
      BetaProgramManager.filterPublicOrApprovedReleases(
        releases = listOf(betaRelease),
        selectedTrack = ReleaseChannel.BETA,
        device = "x10",
        region = "gl",
        applicantEmail = "",
        applications = emptyList(),
        trackControls = listOf(closedCbControl),
      ).isEmpty()
    )
  }

  @Test
  fun betaFormSchema_jsonRoundTrip_preservesOptionalAndRequiredFields() {
    val customSchema =
      BetaFormSchema(
        title = "Join X10 Closed Beta",
        subtitle = "Short tester signup",
        requireDevice = true,
        requireRegion = true,
        showCurrentBuild = true,
        requireCurrentBuild = true,
        showName = true,
        requireName = false,
        showContact = true,
        requireContact = false,
        contactLabel = "Optional Handle",
        showNote = true,
        requireNote = false,
        noteLabel = "Why test?",
        consentText = "I accept pre-release risks.",
        requireConsent = true,
        updatedAt = "2026-12-23T02:00:00Z",
      )
    val json = OtaJsonCodec.serializeBetaFormSchema(customSchema)
    val parsed = OtaJsonCodec.parseBetaFormSchema(json)
    assertEquals(customSchema.title, parsed.title)
    assertEquals(customSchema.subtitle, parsed.subtitle)
    assertTrue(parsed.requireCurrentBuild)
    assertFalse(parsed.requireName)
    assertFalse(parsed.requireContact)
    assertEquals("Optional Handle", parsed.contactLabel)
    assertEquals("Why test?", parsed.noteLabel)

    val bundleJson =
      OtaJsonCodec.serializeAccessControlBundle(
        AccessControlBundle(betaFormSchema = customSchema, updatedAt = "2026-12-23T02:00:00Z")
      )
    val parsedBundle = OtaJsonCodec.parseAccessControlBundle(bundleJson).getOrThrow()
    assertEquals("Join X10 Closed Beta", parsedBundle.betaFormSchema.title)
    assertFalse(parsedBundle.betaFormSchema.requireName)
  }

  @Test
  fun v2Rewrite_acceptingApplicationsRoundTrip_whatsNewVersion_andGlassContrastContract() {
    val pausedControl =
      TrackControlState(
        device = "x10",
        region = "gl",
        acceptingApplications = false,
      )
    val serialized =
      OtaJsonCodec.serializeAccessControlBundle(
        AccessControlBundle(trackControls = listOf(pausedControl))
      )
    assertTrue(serialized.contains("accepting_applications"))
    val parsed = OtaJsonCodec.parseAccessControlBundle(serialized).getOrThrow()
    assertFalse(parsed.trackControls.first().acceptingApplications)

    // Backward compat: older JSON omitting accepting_applications defaults to true
    val legacyJson =
      """{"schema":"otaforge.beta_applications.v2","track_controls":[{"device":"x10","region":"gl","closed_beta":{"enabled":true,"published":true,"locked":false}}],"applications":[]}"""
    val parsedLegacy = OtaJsonCodec.parseAccessControlBundle(legacyJson).getOrThrow()
    assertTrue(parsedLegacy.trackControls.first().acceptingApplications)

    // What's New metadata & side button presence
    assertEquals("1.2.0-canary.3", com.example.ui.NextOsUiState.CURRENT_APP_UPDATE_VERSION)
    val mainActivity = File("src/main/java/com/example/MainActivity.kt").readText()
    assertTrue(mainActivity.contains("WhatsNewDialog"))
    assertTrue(mainActivity.contains("WhatsNewSideButton"))

    // Contrast regression guards: glass containers & icon buttons enforce high-contrast onSurface
    val liquidGlass = File("src/main/java/com/example/ui/components/LiquidGlass.kt").readText()
    val occurrences =
      Regex("LocalContentColor provides MaterialTheme\\.colorScheme\\.onSurface")
        .findAll(liquidGlass)
        .count()
    assertTrue("Expected LocalContentColor provided in backdrop, surface, and floating bar", occurrences >= 3)

    val controls = File("src/main/java/com/example/ui/components/ForgeGlassControls.kt").readText()
    assertTrue(controls.contains("contentColor = MaterialTheme.colorScheme.onSurface"))

    val vm = File("src/main/java/com/example/ui/NextOsViewModel.kt").readText()
    assertFalse("Noisy unlock snackbar must be removed", vm.contains("emitMessage(\"Developer Portal unlocked\")"))
  }
}
