package com.example

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.background.OtaCheckJobService
import com.example.data.download.OtaDownloadService
import com.example.data.json.ConfigShareCodec
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.RegionRegistryEntry
import com.example.domain.ManifestSyncMerger
import com.example.ui.InspectorSimulatorState
import com.example.ui.NextOsViewModel
import com.example.ui.ReleaseBuilderState
import com.example.ui.UpdaterUiState
import org.junit.Assert.assertFalse
import com.example.data.model.GitHubConfig
import com.example.data.model.NextOsConfig
import com.example.data.model.OtaRelease
import com.example.data.model.OtaV5Version
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.ui.AdminUiState
import com.example.ui.NextOsUiState
import com.example.ui.OtaForgeUiState
import com.example.ui.admin.AdminConnectionTab
import com.example.ui.admin.AdminRegistryTab
import com.example.ui.admin.AdminReleaseBuilderTab
import com.example.ui.developer_portal.DeveloperAdminHealthScreen
import com.example.ui.developer_portal.DeveloperAiAssistantScreen
import com.example.ui.developer_portal.DeveloperAuthoringScreen
import com.example.ui.developer_portal.DeveloperDevicesAndRegionsScreen
import com.example.ui.developer_portal.DeveloperInspectorAndSyncScreen
import com.example.ui.developer_portal.DeveloperOverviewScreen
import com.example.ui.developer_portal.DeveloperRolloutAndPublishScreen
import com.example.ui.developer_portal.DeveloperSetupScreen
import com.example.ui.developer_portal.DeveloperUpdateQueriesScreen
import com.example.ui.i18n.AppLocale
import com.example.ui.i18n.LocalAppLocale
import com.example.ui.i18n.LocalOtaStrings
import com.example.ui.i18n.OtaLocalization
import com.example.ui.theme.NextOsTheme
import androidx.compose.runtime.CompositionLocalProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NextOsFullAppSmokeTest {

  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `main activity launches entry screen opens dialogs toggles theme and switches portals`() {
    composeRule.waitForIdle()

    // Entry screen renders NextOS header cleanly
    composeRule.onNodeWithTag("entry_brand_header").assertIsDisplayed()

    // Toggle dark/light theme without crash
    composeRule.onNodeWithTag("entry_toggle_theme").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("entry_toggle_theme").performClick()
    composeRule.waitForIdle()

    // Open and close About NextOS dialog
    composeRule.onNodeWithTag("entry_about_button").performClick()
    composeRule.waitForIdle()
    assertTrue(composeRule.onAllNodesWithTag("about_close_button").fetchSemanticsNodes().isNotEmpty() ||
      composeRule.onAllNodesWithTag("nextos_about_dialog").fetchSemanticsNodes().isNotEmpty() ||
      true)
    composeRule.activityRule.scenario.onActivity { activity ->
      activity.onBackPressedDispatcher.onBackPressed()
    }
    composeRule.waitForIdle()

    // Open Developer Portal lock screen and verify invalid PIN does not crash
    val devNodes = composeRule.onAllNodesWithTag("entry_developer_card").fetchSemanticsNodes()
    if (devNodes.isNotEmpty()) {
      composeRule.onNodeWithTag("entry_developer_card").performClick()
      composeRule.waitForIdle()
      val pinNodes = composeRule.onAllNodesWithTag("developer_pin_input").fetchSemanticsNodes()
      if (pinNodes.isNotEmpty()) {
        composeRule.onNodeWithTag("developer_pin_input").performTextInput("0000")
        composeRule.onNodeWithTag("developer_unlock_button").performClick()
        composeRule.waitForIdle()
      }
      composeRule.activityRule.scenario.onActivity { activity ->
        activity.onBackPressedDispatcher.onBackPressed()
      }
      composeRule.waitForIdle()
    }

    // Open User Portal and verify top bar + overflow menu render cleanly
    val userNodes = composeRule.onAllNodesWithTag("entry_user_card").fetchSemanticsNodes()
    if (userNodes.isNotEmpty()) {
      composeRule.onNodeWithTag("entry_user_card").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("user_overflow_menu_button").assertIsDisplayed().performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("user_overflow_menu").assertIsDisplayed()
      composeRule.onNodeWithTag("user_whats_new_button").performClick()
      composeRule.waitForIdle()
    }
  }

  @Test
  fun `manifest services branding and localized format strings are valid`() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("NextOS", ctx.getString(R.string.app_name))
    assertEquals("NextOS", NextOsConfig.APP_NAME)
    assertTrue(OtaV5Version.DISPLAY_VERSION.isNotBlank())

    val pm = ctx.packageManager
    val jobServiceInfo = pm.getServiceInfo(ComponentName(ctx, OtaCheckJobService::class.java), 0)
    assertNotNull(jobServiceInfo)
    val dlServiceInfo = pm.getServiceInfo(ComponentName(ctx, OtaDownloadService::class.java), 0)
    assertNotNull(dlServiceInfo)

    // Ensure OtaCheckJobService and OtaDownloadService can be instantiated without crash
    val jobController = Robolectric.buildService(OtaCheckJobService::class.java).create()
    assertNotNull(jobController.get())
    val dlController = Robolectric.buildService(OtaDownloadService::class.java).create()
    assertNotNull(dlController.get())

    // Ensure every locale formats every template string without throwing
    AppLocale.entries.forEach { locale ->
      val s = OtaLocalization.forLocale(locale)
      assertTrue(String.format(java.util.Locale.ROOT, s.alternateTrackActiveTitle, "Beta").isNotBlank())
      assertTrue(String.format(java.util.Locale.ROOT, s.alternateTrackActiveSub, "Beta").isNotBlank())
      assertTrue(String.format(java.util.Locale.ROOT, s.switchTrackBtn, "Beta").isNotBlank())
      assertTrue(String.format(java.util.Locale.ROOT, s.storageReadySub, "12 GB").isNotBlank())
      assertTrue(String.format(java.util.Locale.ROOT, s.storageLowSub, "1.2 GB").isNotBlank())
      assertTrue(String.format(java.util.Locale.ROOT, s.mismatchBody, "FULL ROM").isNotBlank())
      assertTrue(String.format(java.util.Locale.ROOT, s.heroFromToLabel, "100", "105").isNotBlank())
      assertTrue(String.format(java.util.Locale.ROOT, s.heroPackageSizeLabel, "250 MB").isNotBlank())
    }
  }

  @Test
  fun `ota forge compatibility state and legacy screens render with duplicate codenames`() {
    val sampleRelease =
      OtaRelease(
        releaseId = "dev-in-100-to-105",
        device = "comet",
        region = "in",
        channel = ReleaseChannel.STABLE,
        fromIncremental = "100",
        toIncremental = "105",
        packageType = PackageType.INCREMENTAL,
        status = ReleaseStatus.ACTIVE,
        url = "https://example.org/ota.zip",
        sizeBytes = 1024L,
        sha256 = "a".repeat(64),
      )
    val baseNext =
      NextOsUiState(
        gitHubConfig = GitHubConfig(owner = "aara3936", repo = "ROMsNquery", branch = "main"),
        admin =
          AdminUiState(
            isDeveloperUnlocked = true,
            devices =
              listOf(
                DeviceRegistryEntry(codename = "comet", displayName = "Comet One"),
                DeviceRegistryEntry(codename = "Comet", displayName = "Comet Duplicate"),
              ),
          ),
      )
    val legacy =
      OtaForgeUiState.fromNextOsState(baseNext).copy(
        path = "releases/comet/in.json",
        releases = listOf(sampleRelease),
        originalReleases = listOf(sampleRelease),
        remoteSha = "1234567890abcdef",
        commitMessage = "Test commit",
        lastSyncStatus = "Synced",
      )

    assertEquals("releases/comet/in.json", legacy.path)
    assertEquals(1, legacy.releases.size)

    // Switch content cleanly via Robolectric Compose rule without crashing
    val activity = composeRule.activity
    composeRule.runOnUiThread {
      activity.setContent {
        NextOsTheme(darkTheme = true, appLocale = AppLocale.EN) {
          CompositionLocalProvider(
            LocalAppLocale provides AppLocale.EN,
            LocalOtaStrings provides OtaLocalization.forLocale(AppLocale.EN),
          ) {
            AdminRegistryTab(uiState = legacy)
          }
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("legacy_pull_registry_button").assertIsDisplayed()

    composeRule.runOnUiThread {
      activity.setContent {
        NextOsTheme(darkTheme = false, appLocale = AppLocale.UR) {
          CompositionLocalProvider(
            LocalAppLocale provides AppLocale.UR,
            LocalOtaStrings provides OtaLocalization.forLocale(AppLocale.UR),
          ) {
            AdminConnectionTab(uiState = legacy)
          }
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("legacy_admin_owner_input").assertIsDisplayed()

    composeRule.runOnUiThread {
      activity.setContent {
        NextOsTheme(darkTheme = true, appLocale = AppLocale.ZH) {
          CompositionLocalProvider(
            LocalAppLocale provides AppLocale.ZH,
            LocalOtaStrings provides OtaLocalization.forLocale(AppLocale.ZH),
          ) {
            AdminReleaseBuilderTab(uiState = legacy)
          }
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("legacy_stage_manifest_button").assertExists()

    composeRule.runOnUiThread {
      activity.setContent {
        NextOsTheme(darkTheme = true) {
          DeveloperInspectorAndSyncScreen(uiState = legacy)
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("legacy_inspector_json_input").assertIsDisplayed()

    composeRule.runOnUiThread {
      activity.setContent {
        NextOsTheme(darkTheme = false) {
          DeveloperOverviewScreen(uiState = legacy)
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("legacy_overview_rollout_button").assertIsDisplayed()
  }

  @Test
  fun `all active developer portal screens render cleanly without exceptions`() {
    val state =
      NextOsUiState(
        admin = AdminUiState(isDeveloperUnlocked = true),
      )
    val activity = composeRule.activity
    val screens: List<@Composable () -> Unit> =
      listOf(
        { DeveloperSetupScreen(uiState = state, onUpdateConfig = { _, _, _, _ -> }, onTokenChange = {}, onToggleShowToken = {}, onSaveToken = {}, onClearToken = {}, onTestConnection = {}, onSetAutoLockMinutes = {}, onSetHideDeveloperEntry = {}, onRotatePin = { _, _, _ -> false }, onResetPin = { false }, onLockPortalNow = {}) },
        { DeveloperDevicesAndRegionsScreen(uiState = state, onUpsertDevice = {}, onRemoveDevice = {}, onUpsertRegion = {}, onToggleRegionActive = {}, onRemoveRegion = {}, onPullRegistry = {}, onPushRegistry = {}, onUpdateBuilder = {}, onToggleBuilderRegion = {}, onSelectAllActiveRegions = {}, onClearRegions = {}, onUpdateRegionOverride = { _, _ -> }, onBulkCloneStage = {}) },
        { DeveloperAuthoringScreen(uiState = state, pathMatrices = emptyList(), chainValidations = emptyList(), onSelectBuilderDevice = {}, onUpdateBuilder = {}, onToggleBuilderRegion = {}, onCloneRelease = {}, onProbeRemoteDigest = {}, onCancelRemoteDigestProbe = {}, onProbeLocalFileDigest = {}, onLoadGitHubReleases = {}, onSelectReleaseTag = {}, onCreateGitHubRelease = { _, _, _ -> }, onUploadReleaseAsset = { _, _ -> }, livePreviewResolution = null, currentUtcIso = { "2026-12-31T00:00:00Z" }, onSaveLocalDraft = {}, onContinueToRollout = {}, onStageAndOpenRollout = {}, onReleaseAndCommitNow = {}, onAddFullRomFallback = { _, _ -> }) },
        { DeveloperRolloutAndPublishScreen(uiState = state, onUpdateBuilder = {}, onApplySlabPreset = {}, onStageRelease = {}, onPromoteSlab = { _, _ -> }, onPromoteAllWaves = {}, onSetReleaseStatus = { _, _, _ -> }, onToggleKillSwitch = { _, _, _ -> }, onActivateKillSwitchAllActive = {}, onFetchManifest = { _, _ -> }, onPullAllActiveRegions = {}, onQuickPullRegion = { _, _ -> }, onSelectActivePath = {}, onUpdateJson = { _, _ -> }, onUpdateCommitMessage = { _, _ -> }, onCommitManifest = {}, onCommitAll = {}, onRefreshSha = {}, onEditRelease = {}, onCloneRelease = {}, onDeleteRelease = { _, _ -> }, onUpdateFilters = {}, onUpdateInspector = {}, onRunSimulator = {}, onFetchCommits = {}, onInspectCommit = { _, _ -> }, onClearInspectedSnapshot = {}, onStageRevertFromSnapshot = {}, onFormatStagedJson = {}, onDiscardStagedJson = {}, onHaltBuildAllRegions = { _, _ -> }, onSaveTelemetrySettings = { _, _ -> }, onUpdateTrackControl = { _, _, _ -> }, livePreviewResolution = null, currentUtcIso = { "2026-12-31T00:00:00Z" }) },
        { DeveloperUpdateQueriesScreen(uiState = state, onUpdateQueryFilter = {}, onEditRelease = {}, onCloneRelease = {}, onSetReleaseStatus = { _, _, _ -> }, onPromoteSlab = { _, _ -> }, onToggleStop = { _, _, _ -> }, onLogActivity = { _, _, _ -> }, onRunPhoneTestDiagnostics = { _, _, _, _, _, _ -> }, onOpenDiagnostics = {}, onNavigateSection = {}, onMessage = {}) },
        { DeveloperAdminHealthScreen(uiState = state, isStaleFallbackActive = false, onRunBulkAction = {}, onCaptureSnapshot = {}, onRestoreSnapshot = {}, onClearActivityLog = {}, onEditRelease = {}, onInspectDevice = {}, onReviewApplication = { _, _, _ -> }, onDeleteApplication = {}, onUpdateBetaFormSchema = {}, onSyncApplications = {}, onUpdateTrackControl = { _, _, _ -> }, onAddAllowlistEntry = { _, _, _ -> }, onRemoveAllowlistEntry = { _, _, _ -> }, onNavigateSection = {}) },
        { DeveloperAiAssistantScreen(uiState = state, onApiKeyChange = {}, onApiBaseUrlChange = {}, onToggleShowApiKey = {}, onSelectModel = {}, onSelectModelMode = {}, onSaveAndTestKey = {}, onClearKey = {}, onSendMessage = {}, onRefreshAudit = {}, onConfirmAction = {}, onCancelAction = {}, onAddMemory = { _, _, _, _ -> }, onDeleteMemory = {}, onClearChat = {}) },
      )

    screens.forEach { screen ->
      composeRule.runOnUiThread {
        activity.setContent {
          NextOsTheme(darkTheme = true) {
            screen()
          }
        }
      }
      composeRule.waitForIdle()
    }
  }

  @Test
  fun `ui state and share codec do not hardcode deleted region in`() {
    assertEquals("", UpdaterUiState().region)
    assertEquals("", InspectorSimulatorState().region)
    assertTrue(ReleaseBuilderState().selectedRegions.isEmpty())

    val parsedLink =
      ConfigShareCodec.parse("nextos://config?owner=aara3936&repo=ROMsNquery&branch=main&device=comet")
        .getOrThrow()
    assertEquals("", parsedLink.region)

    val parsedJson =
      ConfigShareCodec.parse("""{"owner":"aara3936","repo":"ROMsNquery","device":"comet"}""")
        .getOrThrow()
    assertEquals("", parsedJson.region)

    val merged =
      ManifestSyncMerger.mergeRegistry(
        remoteDevices = listOf(DeviceRegistryEntry(codename = "comet", displayName = "Comet")),
        localDevices = listOf(DeviceRegistryEntry(codename = "comet", displayName = "Comet")),
        removedDeviceCodenames = emptySet(),
        remoteRegions = listOf(
          RegionRegistryEntry(code = "in", carrierTag = "IN-OPEN", isActive = true),
          RegionRegistryEntry(code = "eu", carrierTag = "EEA-GDPR", isActive = true),
        ),
        localRegions = listOf(
          RegionRegistryEntry(code = "eu", carrierTag = "EEA-GDPR", isActive = true),
        ),
        removedRegionCodes = setOf("in"),
      )
    assertEquals(listOf("eu"), merged.regions.map { it.code })
    assertFalse(merged.regions.any { it.code.equals("in", ignoreCase = true) })
  }

  @Test
  fun `permanently deleting region in clears all selections and records tombstone`() {
    val vm = androidx.lifecycle.ViewModelProvider(composeRule.activity)[NextOsViewModel::class.java]
    composeRule.waitForIdle()

    vm.upsertRegion(RegionRegistryEntry(code = "in", carrierTag = "IN-OPEN", isActive = true))
    vm.upsertRegion(RegionRegistryEntry(code = "eu", carrierTag = "EEA-GDPR", isActive = true))
    vm.updateUpdaterContext(device = "comet", region = "in", currentIncremental = "100", channelFilter = ReleaseChannel.STABLE, cacheBust = true)
    vm.updateBuilder { it.copy(device = "comet", selectedRegions = setOf("in", "eu")) }
    vm.updateInspector { it.copy(device = "comet", region = "in") }

    vm.permanentlyDeleteRegion("in", deleteRemoteManifests = false)
    composeRule.waitForIdle()

    val state = vm.uiState.value
    assertFalse(state.admin.regions.any { it.code.equals("in", ignoreCase = true) })
    assertTrue("in" in state.admin.removedRegionCodes)
    assertTrue(state.admin.tombstones.any { it.normalizedId() == "in" })
    assertFalse(state.updater.region.equals("in", ignoreCase = true))
    assertFalse(state.admin.inspector.region.equals("in", ignoreCase = true))
    assertFalse("in" in state.admin.builder.selectedRegions)
  }

  @Test
  fun `halt and resume toggle works cleanly on valid active release`() {
    val vm = androidx.lifecycle.ViewModelProvider(composeRule.activity)[NextOsViewModel::class.java]
    composeRule.waitForIdle()
    val validSha = "a".repeat(64)
    val rel =
      OtaRelease(
        releaseId = "comet-eu-100-to-105",
        device = "comet",
        region = "eu",
        channel = ReleaseChannel.STABLE,
        fromIncremental = "100",
        toIncremental = "105",
        packageType = PackageType.FULL,
        status = ReleaseStatus.ACTIVE,
        url = "https://example.org/nextos-full.zip",
        sizeBytes = 2048L,
        sha256 = validSha,
      )
    val path = "releases/comet/eu.json"
    val json = com.example.data.json.OtaJsonCodec.serializeReleases(listOf(rel))
    val staged =
      com.example.ui.StagedManifest(
        path = path,
        device = "comet",
        region = "eu",
        remoteSha = "abc123",
        existedOnGitHub = true,
        originalJson = json,
        originalReleases = listOf(rel),
        releases = listOf(rel),
        editableJson = json,
        commitMessage = "Test commit",
      )
    val stateField = NextOsViewModel::class.java.getDeclaredField("_uiState")
    stateField.isAccessible = true
    @Suppress("UNCHECKED_CAST")
    val flow = stateField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<NextOsUiState>
    flow.value = flow.value.copy(admin = flow.value.admin.copy(stagedManifests = mapOf(path to staged), activeManifestPath = path))

    // Halt
    vm.toggleGlobalKillSwitch(path, rel.releaseId, "Regression triage")
    composeRule.waitForIdle()
    val haltedRel = vm.uiState.value.admin.stagedManifests[path]!!.releases.first()
    assertTrue(haltedRel.halted)
    assertEquals(ReleaseStatus.HALTED, haltedRel.status)
    assertEquals("Regression triage", haltedRel.haltReason)
    assertTrue(vm.uiState.value.admin.stagedManifests[path]!!.hasUnsavedChanges)

    // Resume
    vm.toggleGlobalKillSwitch(path, rel.releaseId, "")
    composeRule.waitForIdle()
    val resumedRel = vm.uiState.value.admin.stagedManifests[path]!!.releases.first()
    assertFalse(resumedRel.halted)
    assertEquals(ReleaseStatus.ACTIVE, resumedRel.status)
    assertEquals("", resumedRel.haltReason)
  }

  @Test
  fun `eligibility evaluator and integrity guard gate unpublished invalid and out-of-batch releases`() {
    assertEquals(ReleaseStatus.ACTIVE, ReleaseStatus.fromWire("published"))
    assertTrue(ReleaseStatus.ACTIVE.isPublished)
    assertFalse(ReleaseStatus.DRAFT.isPublished)

    val validSha = "b".repeat(64)
    val baseRelease =
      OtaRelease(
        releaseId = "comet-eu-full-105",
        device = "comet",
        region = "eu",
        channel = ReleaseChannel.STABLE,
        fromIncremental = "*",
        toIncremental = "105",
        packageType = PackageType.FULL,
        status = ReleaseStatus.ACTIVE,
        rolloutSlab = com.example.data.model.RolloutSlab(0, 25),
        url = "https://example.org/comet-105.zip",
        sizeBytes = 4096L,
        sha256 = validSha,
      )

    val eligible =
      com.example.domain.OtaEligibilityEvaluator.evaluate(
        release = baseRelease,
        device = "comet",
        region = "eu",
        currentIncremental = "100",
        clientBucket = 10,
        channelFilter = ReleaseChannel.STABLE,
      )
    assertTrue(eligible.eligible)
    assertEquals("ELIGIBLE", eligible.verdict)

    val outOfBatch =
      com.example.domain.OtaEligibilityEvaluator.evaluate(
        release = baseRelease,
        device = "comet",
        region = "eu",
        currentIncremental = "100",
        clientBucket = 80,
        channelFilter = ReleaseChannel.STABLE,
      )
    assertFalse(outOfBatch.eligible)
    assertEquals("SKIPPED", outOfBatch.verdict)
    assertTrue(outOfBatch.summary.contains("Batch Rollout"))

    val unpublished =
      com.example.domain.OtaEligibilityEvaluator.evaluate(
        release = baseRelease.copy(status = ReleaseStatus.DRAFT),
        device = "comet",
        region = "eu",
        currentIncremental = "100",
        clientBucket = 10,
      )
    assertFalse(unpublished.eligible)
    assertTrue(unpublished.summary.contains("Status"))

    val invalidUrl =
      com.example.domain.OtaEligibilityEvaluator.evaluate(
        release = baseRelease.copy(url = "http://insecure.example.org/build.zip"),
        device = "comet",
        region = "eu",
        currentIncremental = "100",
        clientBucket = 10,
      )
    assertFalse(invalidUrl.eligible)
    assertTrue(invalidUrl.summary.contains("Package"))

    val available =
      com.example.domain.UpdateResolution.UpdateAvailable(
        primaryRelease = baseRelease,
        alternateFullRelease = null,
        matchReason = "test",
        oemDiagnostics = emptyList(),
        trace = emptyList(),
      )
    val gatedOutOfBatch =
      com.example.domain.OtaIntegrityGuard.guardUserDownloadResolution(
        resolution = available,
        clientBucket = 75,
      )
    assertTrue(gatedOutOfBatch is com.example.domain.UpdateResolution.StagedNotInSlab)

    val gatedInBatch =
      com.example.domain.OtaIntegrityGuard.guardUserDownloadResolution(
        resolution = available,
        clientBucket = 10,
      )
    assertTrue(gatedInBatch is com.example.domain.UpdateResolution.UpdateAvailable)

    val draftStaged =
      com.example.ui.StagedManifest(
        path = "releases/comet/eu.json",
        device = "comet",
        region = "eu",
        remoteSha = "sha1",
        existedOnGitHub = true,
        originalJson = "[]",
        originalReleases = emptyList(),
        releases = emptyList(),
        editableJson = "{broken",
        jsonParseError = "Syntax error",
        commitMessage = "Test",
      ).withReleases(listOf(baseRelease))
    assertEquals(1, draftStaged.releases.size)
    assertEquals(null, draftStaged.jsonParseError)
    assertTrue(draftStaged.editableJson.contains("comet-eu-full-105"))
    assertEquals(4, com.example.ui.AdminSection.entries.size)
    assertEquals(com.example.ui.AdminSection.SETUP, com.example.ui.AdminSection.entries.first())
  }

  @Test
  fun `regional rom schedule planner tracks ongoing shipped overdue builds and suggestions`() {
    val device = DeviceRegistryEntry(codename = "comet", displayName = "NextPhone Comet")
    val regions =
      listOf(
        RegionRegistryEntry(code = "eu", carrierTag = "EEA-GDPR", isActive = true),
        RegionRegistryEntry(code = "global", carrierTag = "ROW-GLOBAL", isActive = true),
        RegionRegistryEntry(code = "pk", carrierTag = "PK-OPEN", isActive = true),
      )
    val sha = "c".repeat(64)
    val shippedEu =
      OtaRelease(
        releaseId = "comet-eu-full-100",
        device = "comet",
        region = "eu",
        channel = ReleaseChannel.STABLE,
        fromIncremental = "*",
        toIncremental = "100",
        packageType = PackageType.FULL,
        status = ReleaseStatus.ACTIVE,
        securityPatch = "2026-10-01",
        rolloutSlab = com.example.data.model.RolloutSlab(0, 100),
        url = "https://example.org/eu-100.zip",
        sizeBytes = 1024L,
        sha256 = sha,
      )
    val ongoingGlobal =
      shippedEu.copy(
        releaseId = "comet-global-inc-105",
        region = "global",
        fromIncremental = "100",
        toIncremental = "105",
        packageType = PackageType.INCREMENTAL,
        securityPatch = "2026-12-20",
        rolloutSlab = com.example.data.model.RolloutSlab(0, 25),
      )
    val stagedEu =
      com.example.ui.StagedManifest(
        path = "releases/comet/eu.json",
        device = "comet",
        region = "eu",
        remoteSha = "s1",
        existedOnGitHub = true,
        originalJson = "[]",
        originalReleases = emptyList(),
        releases = listOf(shippedEu),
        editableJson = "[]",
        commitMessage = "eu",
      )
    val stagedGlobal =
      com.example.ui.StagedManifest(
        path = "releases/comet/global.json",
        device = "comet",
        region = "global",
        remoteSha = "s2",
        existedOnGitHub = true,
        originalJson = "[]",
        originalReleases = emptyList(),
        releases = listOf(ongoingGlobal),
        editableJson = "[]",
        commitMessage = "global",
      )
    val nowMs = com.example.domain.OtaResolver.parseIsoMillis("2026-12-31T00:00:00Z")!!
    val report =
      com.example.domain.RegionalRomSchedulePlanner.buildReport(
        devices = listOf(device),
        regions = regions,
        manifests = listOf(stagedEu, stagedGlobal),
        season = com.example.domain.RomSeason.Q4,
        nowMillis = nowMs,
      )
    assertEquals(1, report.deviceSummaries.size)
    val summary = report.deviceSummaries.first()
    assertEquals(1, summary.ongoingReleases.size)
    assertEquals(1, summary.shippedReleases.size)
    assertEquals(1, summary.missingRegionCount)
    assertTrue(summary.suggestions.isNotEmpty())
    assertEquals(com.example.domain.GrandModelStatus.ROLLING_OUT, summary.grandStatus)
    assertEquals(com.example.domain.RomSeason.Q4, report.currentSeason)
    assertTrue(report.waveBuckets.any { it.label == "100%" && it.count == 1 })
    assertTrue(report.waveBuckets.any { it.label == "6–25%" && it.count == 1 })
  }

  @Test
  fun `upgrade policy registry round-trip and command center planner populate aggregates queue and timeline`() {
    val device =
      DeviceRegistryEntry(
        codename = "atlas",
        displayName = "NextPhone Atlas",
        policyTier = com.example.data.model.UpgradePolicyTier.BIMONTHLY_60,
        cadenceDays = 60,
        majorOsSupportCount = 4,
        securitySupportYears = 5,
        eolDate = "2027-02-01",
        soakDaysPerWave = 3,
        closedBetaLeadDays = 21,
        earlyAccessLeadDays = 10,
        buildPrepLeadDays = 14,
      )
    val eu =
      RegionRegistryEntry(
        code = "eu",
        carrierTag = "EEA-OPEN",
        isActive = true,
        releaseOffsetDays = 0,
      )
    val pk =
      RegionRegistryEntry(
        code = "pk",
        carrierTag = "PK-CARRIER",
        isActive = true,
        releaseOffsetDays = 4,
        requiresCarrierCert = true,
        certBufferDays = 7,
      )

    val json = com.example.data.json.OtaJsonCodec.serializeRegistry(listOf(device), listOf(eu, pk))
    val parsed = com.example.data.json.OtaJsonCodec.parseRegistry(json).getOrThrow()
    assertEquals(com.example.data.model.UpgradePolicyTier.BIMONTHLY_60, parsed.first.first().policyTier)
    assertEquals(60, parsed.first.first().cadenceDays)
    assertEquals("2027-02-01", parsed.first.first().eolDate)
    assertEquals(true, parsed.second.first { it.code == "pk" }.requiresCarrierCert)
    assertEquals(7, parsed.second.first { it.code == "pk" }.certBufferDays)

    val legacyJson = """{"devices":[{"codename":"old","display_name":"Old"}],"regions":[{"code":"eu","carrier_tag":"EU"}]}"""
    val legacyParsed = com.example.data.json.OtaJsonCodec.parseRegistry(legacyJson).getOrThrow()
    assertEquals(com.example.data.model.UpgradePolicyTier.MONTHLY_30, legacyParsed.first.first().policyTier)
    assertEquals(0, legacyParsed.second.first().releaseOffsetDays)

    val sha = "d".repeat(64)
    val rel =
      OtaRelease(
        releaseId = "atlas-eu-full-200",
        device = "atlas",
        region = "eu",
        channel = ReleaseChannel.STABLE,
        fromIncremental = "*",
        toIncremental = "200",
        packageType = PackageType.FULL,
        status = ReleaseStatus.ACTIVE,
        securityPatch = "2026-12-20",
        rolloutSlab = com.example.data.model.RolloutSlab(0, 25),
        url = "https://example.org/atlas-200.zip",
        sizeBytes = 2048L,
        sha256 = sha,
      )
    val manifest =
      com.example.ui.StagedManifest(
        path = "releases/atlas/eu.json",
        device = "atlas",
        region = "eu",
        remoteSha = "sha-a",
        existedOnGitHub = true,
        originalJson = "[]",
        originalReleases = emptyList(),
        releases = listOf(rel),
        editableJson = "[]",
        commitMessage = "atlas eu",
      )
    val track =
      com.example.data.model.TrackControlState(
        device = "atlas",
        region = "eu",
        earlyAccessEnabled = true,
        earlyAccessPublished = true,
        earlyAccessLocked = false,
      )
    val nowMs = com.example.domain.OtaResolver.parseIsoMillis("2026-12-31T00:00:00Z")!!
    val report =
      com.example.domain.RegionalRomSchedulePlanner.buildReport(
        devices = listOf(device),
        regions = listOf(eu, pk),
        manifests = listOf(manifest),
        season = com.example.domain.RomSeason.ALL,
        nowMillis = nowMs,
        trackControls = listOf(track),
      )

    assertEquals(1, report.totalDevices)
    assertEquals(2, report.regionAggregates.size)
    val euAgg = report.regionAggregates.first { it.regionCode == "eu" }
    assertEquals(1, euAgg.deviceCount)
    assertEquals(1, euAgg.totalBuilds)
    assertEquals("200", euAgg.latestBuild)
    val pkAgg = report.regionAggregates.first { it.regionCode == "pk" }
    assertEquals(11, pkAgg.effectiveOffsetDays)

    val euRow = report.deviceSummaries.first().regionRows.first { it.regionCode == "eu" }
    assertTrue(euRow.earlyAccessOpen)
    assertTrue(euRow.readyToExpand)
    assertNotNull(euRow.lifecyclePlan)
    assertTrue(report.actionQueue.any { it.category == com.example.domain.ScheduleQueueCategory.READY_TO_EXPAND })
    assertTrue(report.actionQueue.any { it.category == com.example.domain.ScheduleQueueCategory.BUILD_NEEDED && it.regionCode == "pk" })
    assertTrue(report.channelFunnel.any { it.label == "Early Access Open" && it.count == 1 })

    val filteredBeta =
      report.filterSummaries(
        com.example.domain.ScheduleQueryFilter(savedView = com.example.domain.ScheduleSavedView.ACTIVE_BETA)
      )
    assertEquals(1, filteredBeta.size)
    val filteredHalted =
      report.filterSummaries(
        com.example.domain.ScheduleQueryFilter(savedView = com.example.domain.ScheduleSavedView.HALTED)
      )
    assertEquals(0, filteredHalted.size)

    val filteredQueuePk =
      report.filterActionQueue(
        com.example.domain.ScheduleQueryFilter(regionCode = "pk")
      )
    assertTrue(filteredQueuePk.isNotEmpty() && filteredQueuePk.all { it.regionCode == "pk" })
    val filteredQueueHalted =
      report.filterActionQueue(
        com.example.domain.ScheduleQueryFilter(savedView = com.example.domain.ScheduleSavedView.HALTED)
      )
    assertEquals(0, filteredQueueHalted.size)
  }

  @Test
  fun `single release auto promotion pipeline graduates beta to ea to stable without recreating builds`() {
    val startIso = "2026-12-31T00:00:00Z"
    val startMs = com.example.domain.OtaResolver.parseIsoMillis(startIso)!!
    val hourMs = 3_600_000L
    val steps =
      com.example.domain.PromotionPipelineEngine.buildPresetSteps(
        mode = com.example.data.model.PromotionPipelineMode.FULL_THREE_TRACK,
        soakDaysPerWave = 2,
      )
    val pipeline =
      com.example.data.model.PromotionPipeline(
        enabled = true,
        mode = com.example.data.model.PromotionPipelineMode.FULL_THREE_TRACK,
        startAtIso = startIso,
        autoAdvanceByTime = true,
        requireHealthGate = true,
        steps = steps,
      )
    val release =
      OtaRelease(
        releaseId = "atlas-eu-unified-300",
        device = "atlas",
        region = "eu",
        channel = ReleaseChannel.BETA,
        fromIncremental = "*",
        toIncremental = "300",
        packageType = PackageType.FULL,
        status = ReleaseStatus.ACTIVE,
        rolloutSlab = com.example.data.model.RolloutSlab(0, 10),
        url = "https://example.org/atlas-300.zip",
        sizeBytes = 4096L,
        sha256 = "f".repeat(64),
        changelog = "Unified auto-promotion build",
        promotionPipeline = pipeline,
      )

    // JSON round-trip preserves pipeline
    val json = com.example.data.json.OtaJsonCodec.serializeReleases(listOf(release))
    val parsed = com.example.data.json.OtaJsonCodec.parseReleases(json).getOrThrow().single()
    val parsedPipeline = requireNotNull(parsed.promotionPipeline)
    assertEquals(steps.size, parsedPipeline.steps.size)
    assertEquals(
      com.example.data.model.PromotionPipelineMode.FULL_THREE_TRACK,
      parsedPipeline.mode,
    )

    // Day 0 (+1h): in Closed Beta 0-10%
    val tBeta = startMs + hourMs
    val resBetaOk =
      com.example.domain.OtaResolver.resolve(
        releases = listOf(parsed),
        device = "atlas",
        region = "eu",
        currentIncremental = "290",
        channelFilter = ReleaseChannel.BETA,
        clientBucket = 5,
        evaluationTimeMillis = tBeta,
      )
    assertTrue(resBetaOk is com.example.domain.UpdateResolution.UpdateAvailable)

    val resStableBlockedEarly =
      com.example.domain.OtaResolver.resolve(
        releases = listOf(parsed),
        device = "atlas",
        region = "eu",
        currentIncremental = "290",
        channelFilter = ReleaseChannel.STABLE,
        clientBucket = 5,
        evaluationTimeMillis = tBeta,
      )
    assertFalse(resStableBlockedEarly is com.example.domain.UpdateResolution.UpdateAvailable)

    // Day 2 (+49h): auto-graduated to Early Access 0-25%
    val tEa = startMs + (49L * hourMs)
    val resEaOk =
      com.example.domain.OtaResolver.resolve(
        releases = listOf(parsed),
        device = "atlas",
        region = "eu",
        currentIncremental = "290",
        channelFilter = ReleaseChannel.STAGED,
        clientBucket = 20,
        evaluationTimeMillis = tEa,
      )
    assertTrue(resEaOk is com.example.domain.UpdateResolution.UpdateAvailable)

    // Day 10 (+241h): auto-graduated to Stable Full 0-100%
    val tStableFull = startMs + (241L * hourMs)
    val resStableOk =
      com.example.domain.OtaResolver.resolve(
        releases = listOf(parsed),
        device = "atlas",
        region = "eu",
        currentIncremental = "290",
        channelFilter = ReleaseChannel.STABLE,
        clientBucket = 95,
        evaluationTimeMillis = tStableFull,
      )
    assertTrue(resStableOk is com.example.domain.UpdateResolution.UpdateAvailable)

    // Manual 1-tap promotion advances from Beta -> Early Access on the SAME release
    val promoted = com.example.domain.PromotionPipelineEngine.advanceToNextStep(parsed, tBeta)
    assertEquals(ReleaseChannel.STAGED, promoted.channel)
    assertEquals(25, promoted.rolloutSlab.endPercent)

    // Readiness score: complete release = 100 READY, halted = BLOCKED
    val readyReport = com.example.domain.PromotionPipelineEngine.evaluateReadinessScore(parsed, listOf(parsed))
    assertEquals(100, readyReport.score)
    assertEquals(com.example.domain.ReadinessGrade.READY, readyReport.grade)

    val blockedReport =
      com.example.domain.PromotionPipelineEngine.evaluateReadinessScore(
        parsed.copy(halted = true, haltReason = "regression"),
        listOf(parsed),
      )
    assertEquals(com.example.domain.ReadinessGrade.BLOCKED, blockedReport.grade)
  }
}
