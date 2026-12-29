package com.example

import com.example.data.ai.AiAssistantUiState
import com.example.data.ai.AiMemoryCategory
import com.example.data.ai.AiMemoryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.GitHubReleaseAssetInfo
import com.example.data.model.GitHubReleaseSummary
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.model.RolloutTelemetryStats
import com.example.domain.OtaAuditEngine
import com.example.ui.ReleaseBuilderState
import com.example.ui.StagedManifest
import org.junit.Assert.assertTrue
import org.junit.Test

class OtaAuditEngineTest {

  @Test
  fun auditReport_detectsMissingPatMissingFieldsAndPendingRegions() {
    val cfg = GitHubConfig(owner = "aara3936", repo = "ROMsNquery", branch = "main", dataRoot = "releases")
    val devices = listOf(DeviceRegistryEntry(codename = "lava", displayName = "Lava", partitionNotes = "A/B Virtual"))
    val regions =
      listOf(
        RegionRegistryEntry(code = "in", isActive = true),
        RegionRegistryEntry(code = "eu", isActive = true),
      )
    val incompleteRelease =
      OtaRelease(
        releaseId = "lava-in-inc-100-to-105",
        device = "lava",
        region = "in",
        fromIncremental = "100",
        toIncremental = "105",
        packageType = PackageType.INCREMENTAL,
        rolloutSlab = RolloutSlab(0, 25),
        url = "",
        sizeBytes = 0L,
        sha256 = "",
      )
    val staged =
      mapOf(
        "releases/lava/in.json" to
          StagedManifest(
            path = "releases/lava/in.json",
            device = "lava",
            region = "in",
            remoteSha = null,
            existedOnGitHub = false,
            originalJson = "[]\n",
            originalReleases = emptyList(),
            releases = listOf(incompleteRelease),
            editableJson = "[]\n",
            commitMessage = "Test",
          )
      )

    val report =
      OtaAuditEngine.buildAuditReport(
        config = cfg,
        hasSavedPat = false,
        connectionStatus = null,
        devices = devices,
        regions = regions,
        stagedManifests = staged,
        treeScanResult = null,
        builder = ReleaseBuilderState(device = "lava"),
        memories = listOf(AiMemoryItem("m1", AiMemoryCategory.SCHEDULE, "EU Rollout", "Ship Friday")),
        generatedAtIso = "2026-12-13T12:00:00Z",
      )

    assertTrue(report.pendingOrMissingItems.any { it.contains("GitHub PAT not saved") })
    assertTrue(report.pendingOrMissingItems.any { it.contains("64-char sha256") })
    assertTrue(report.pendingOrMissingItems.any { it.contains("Full ROM (*) fallback") })
    assertTrue(report.regionCoverageSummary.any { it.startsWith("IN:") })
    assertTrue(report.regionCoverageSummary.any { it.startsWith("EU: Pending") })
  }

  @Test
  fun downloadMetrics_reportsExactGitHubAssetCountsWithoutFabrication() {
    val releases =
      listOf(
        GitHubReleaseSummary(
          id = 1L,
          tagName = "v3.2-lava-105",
          name = "Lava 105",
          assets =
            listOf(
              GitHubReleaseAssetInfo(
                id = 10L,
                name = "ota-lava-105.zip",
                sizeBytes = 1024L * 1024L,
                downloadUrl = "https://example.com/ota.zip",
                downloadCount = 427L,
              )
            ),
        )
      )
    val summary =
      OtaAuditEngine.summarizeDownloadMetrics(
        gitHubReleases = releases,
        telemetryStats = RolloutTelemetryStats(downloadsSucceeded = 3, shaMismatches = 1),
        stagedReleases = listOf(),
      )

    assertTrue(summary.contains("427 download(s)"))
    assertTrue(summary.contains("Verified Downloads Succeeded: 3"))
    assertTrue(summary.contains("SHA-256 Mismatches Blocked: 1"))
  }

  @Test
  fun localFallback_providesGuidanceWhenApiKeyMissing() {
    val cfg = GitHubConfig()
    val report =
      OtaAuditEngine.buildAuditReport(
        config = cfg,
        hasSavedPat = false,
        connectionStatus = null,
        devices = emptyList(),
        regions = emptyList(),
        stagedManifests = emptyMap(),
        treeScanResult = null,
        builder = ReleaseBuilderState(),
        memories = emptyList(),
        generatedAtIso = "2026-12-13T12:00:00Z",
      )

    val reply =
      OtaAuditEngine.buildLocalFallbackReply(
        userPrompt = "audit workspace",
        report = report,
        devices = emptyList(),
        regions = emptyList(),
        gitHubReleases = emptyList(),
        telemetryStats = RolloutTelemetryStats(),
        stagedManifests = emptyMap(),
        memories = emptyList(),
        hasApiKey = false,
      )

    assertTrue(reply.contains("Local Workspace Audit Summary"))
    assertTrue(reply.contains("Enter your Gemini API key"))
    assertFalse(reply.contains("aistudio.google.com"))
    assertFalse(reply.contains("generativelanguage.googleapis.com"))
  }

  @Test
  fun geminiModelConfig_defaultsToFlashLiteWithThreeModelsAndSmartModes() {
    assertEquals(
      "https://generativelanguage.googleapis.com",
      AiAssistantUiState.DEFAULT_API_BASE_URL,
    )
    assertEquals("gemini-3.5-flash-lite", AiAssistantUiState.DEFAULT_GEMINI_MODEL)
    assertEquals("gemini-4-hydrogen", AiAssistantUiState.FALLBACK_GEMINI_MODEL)
    assertEquals(
      listOf("gemini-3.5-flash-lite", "gemini-4-hydrogen", "gemini-4-helium"),
      AiAssistantUiState.SUPPORTED_MODELS,
    )
    assertEquals(
      listOf("Gemini 3.5 Flashlight", "Gemini 4 Hydrogen", "Gemini 4 Helium"),
      AiAssistantUiState.MODEL_OPTIONS.map { it.displayName },
    )
    assertFalse(AiAssistantUiState.SUPPORTED_MODELS.any { it.contains("2.5") })

    assertEquals("gemini-3.5-flash-lite", AiAssistantUiState.normalizeModelId(null))
    assertEquals("gemini-3.5-flash-lite", AiAssistantUiState.normalizeModelId(""))
    assertEquals("gemini-3.5-flash-lite", AiAssistantUiState.normalizeModelId("gemini-2.5-flash"))
    assertEquals("gemini-3.5-flash-lite", AiAssistantUiState.normalizeModelId("gemini-2.5-flash-lite"))
    assertEquals("gemini-3.5-flash-lite", AiAssistantUiState.normalizeModelId("gemini-3.5-flash"))
    assertEquals("gemini-3.5-flash-lite", AiAssistantUiState.normalizeModelId("models/gemini-3.5-flash-lite"))
    assertEquals("gemini-4-hydrogen", AiAssistantUiState.normalizeModelId("hydrogen-4-gemini"))
    assertEquals("gemini-4-hydrogen", AiAssistantUiState.normalizeModelId("models/gemini-4-hydrogen"))
    assertEquals("gemini-4-helium", AiAssistantUiState.normalizeModelId("gemini-4-helium"))
    assertEquals("gemini-4-helium", AiAssistantUiState.normalizeModelId("gemini-helium"))

    // Auto mode builds fallback chain with discovered live models
    assertEquals(
      listOf("gemini-3.5-flash-lite", "gemini-4-hydrogen", "gemini-4-helium"),
      AiAssistantUiState.fallbackChainFor("gemini-3.5-flash-lite", allowFallback = true),
    )
    assertEquals(
      listOf("gemini-4-helium", "gemini-3.5-flash-lite", "gemini-4-hydrogen"),
      AiAssistantUiState.fallbackChainFor("gemini-4-helium", allowFallback = true),
    )
    // Manual mode strictly sends only the selected model
    assertEquals(
      listOf("gemini-3.5-flash-lite"),
      AiAssistantUiState.fallbackChainFor("gemini-3.5-flash-lite", allowFallback = false),
    )
    assertEquals(
      listOf("gemini-4-hydrogen"),
      AiAssistantUiState.fallbackChainFor("gemini-4-hydrogen", allowFallback = false),
    )
  }
}
