package com.example.domain

import com.example.data.ai.AiAuditGapReport
import com.example.data.ai.AiMemoryItem
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.GitHubReleaseSummary
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseStatus
import com.example.data.model.RepoTreeScanResult
import com.example.data.model.RolloutTelemetryStats
import com.example.data.model.ScheduleMode
import com.example.data.network.RepoConnectionStatus
import com.example.ui.ReleaseBuilderState
import com.example.ui.StagedManifest
import com.example.util.Formatters

object OtaAuditEngine {

  fun buildAuditReport(
    config: GitHubConfig,
    hasSavedPat: Boolean,
    connectionStatus: RepoConnectionStatus?,
    devices: List<DeviceRegistryEntry>,
    regions: List<RegionRegistryEntry>,
    stagedManifests: Map<String, StagedManifest>,
    treeScanResult: RepoTreeScanResult?,
    builder: ReleaseBuilderState,
    memories: List<AiMemoryItem>,
    generatedAtIso: String,
  ): AiAuditGapReport {
    val completed = mutableListOf<String>()
    val pending = mutableListOf<String>()
    val regionCoverage = mutableListOf<String>()
    val nextActions = mutableListOf<String>()

    // 1. Repository & PAT
    if (config.isValidRepoConfig()) {
      completed += "Repository target configured: ${config.owner}/${config.repo} (${config.branch}, root: ${config.dataRoot})."
    } else {
      pending += "GitHub Owner, Repository, or Branch is blank."
      nextActions += "Configure repository owner/repo/branch in Setup & Security."
    }

    if (hasSavedPat) {
      if (connectionStatus?.ok == true && connectionStatus.canPush) {
        completed += "GitHub PAT saved & verified with push rights."
      } else if (connectionStatus?.ok == true) {
        pending += "GitHub PAT connected as read-only — push permission not verified."
        nextActions += "Verify Contents: Read & Write permission on your GitHub PAT."
      } else {
        completed += "GitHub PAT saved locally (tap Test Connection to verify push scope)."
      }
    } else {
      pending += "GitHub PAT not saved — live commits, registry push, and asset uploads are locked."
      nextActions += "Save a Fine-Grained GitHub PAT in Setup & Security."
    }

    // 2. Devices & Regions
    if (devices.isNotEmpty()) {
      completed += "${devices.size} device profile(s) registered: ${devices.joinToString(", ") { it.codename }}."
      devices.forEach { dev ->
        if (dev.partitionNotes.isBlank()) {
          pending += "Device '${dev.codename}' is missing partition notes (e.g. A/B Virtual or A-only)."
        }
      }
    } else {
      pending += "No devices registered in local registry."
      nextActions += "Pull registry.json, Scan Repository, or add a device profile in Devices & Regions."
    }

    val activeRegions = regions.filter { it.isActive }
    if (activeRegions.isNotEmpty()) {
      completed += "${activeRegions.size} active region(s): ${activeRegions.joinToString(", ") { it.code.uppercase() }}."
    } else {
      pending += "No active regions enabled."
      nextActions += "Enable at least one target region in Devices & Regions."
    }

    // 3. Repo Tree Drift
    if (treeScanResult != null) {
      if (treeScanResult.unlistedDevices.isEmpty() && treeScanResult.orphanManifests.isEmpty()) {
        completed += "Repository tree scan (${treeScanResult.totalManifestFiles} manifest(s)) is aligned with local registry."
      } else {
        if (treeScanResult.unlistedDevices.isNotEmpty()) {
          pending += "Unlisted device folder(s) on GitHub: ${treeScanResult.unlistedDevices.joinToString(", ")}."
          nextActions += "Sync unlisted devices from the repo tree scan into registry.json."
        }
        if (treeScanResult.orphanManifests.isNotEmpty()) {
          pending += "${treeScanResult.orphanManifests.size} orphan manifest(s) detected outside registered devices."
        }
      }
    } else {
      pending += "Repository tree has not been scanned this session."
      nextActions += "Run Scan Repository (releases/**) to detect unlisted devices or orphan files."
    }

    // 4. Staged Manifests, Schema Validation & Regional Coverage
    val allStagedReleases = stagedManifests.values.flatMap { it.releases }
    if (stagedManifests.isNotEmpty()) {
      val unsaved = stagedManifests.values.count { it.hasUnsavedChanges }
      val invalidCount =
        stagedManifests.values.count { it.jsonParseError != null || it.schemaValidation?.isValid == false }
      completed += "${stagedManifests.size} regional manifest(s) loaded/staged (${allStagedReleases.size} release entries)."
      if (unsaved > 0) {
        pending += "$unsaved staged manifest(s) have uncommitted local changes."
        nextActions += "Review Diff Preview and commit the $unsaved unsaved manifest(s) to GitHub."
      }
      if (invalidCount > 0) {
        pending += "$invalidCount staged manifest(s) currently fail JSON schema validation."
        nextActions += "Fix schema validation errors before committing."
      }

      // Check per-release completeness
      allStagedReleases.forEach { rel ->
        val missingFields = mutableListOf<String>()
        if (!Formatters.isValidHttpUrl(rel.url)) missingFields += "valid HTTPS url"
        if (rel.sizeBytes <= 0L) missingFields += "size > 0"
        if (!Formatters.isValidSha256(rel.sha256)) missingFields += "64-char sha256"
        if (rel.changelog.isBlank() && !rel.changelogSections.hasStructuredEntries()) {
          missingFields += "changelog"
        }
        if (rel.scheduleMode == ScheduleMode.SCHEDULED && rel.publishAt.isBlank()) {
          missingFields += "publish_at UTC timestamp"
        }
        if (missingFields.isNotEmpty()) {
          pending += "${rel.device}/${rel.region} (${rel.releaseId}): missing ${missingFields.joinToString(", ")}."
        }
        if (rel.packageType == PackageType.INCREMENTAL) {
          val hasFallback =
            allStagedReleases.any {
              it.device.equals(rel.device, ignoreCase = true) &&
                it.region.equals(rel.region, ignoreCase = true) &&
                it.packageType == PackageType.FULL &&
                it.fromIncremental == "*" &&
                it.toIncremental == rel.toIncremental
            }
          if (!hasFallback) {
            pending += "${rel.device}/${rel.region}: incremental -> ${rel.toIncremental} has no Full ROM (*) fallback staged."
          }
        }
      }
    } else {
      pending += "No manifests currently pulled or staged locally."
      nextActions += "Pull active region manifests or stage a draft in Author Releases."
    }

    // 5. Region-by-region rollout summary for target or registered devices
    val focusDevice =
      builder.device.trim().lowercase().ifBlank {
        devices.firstOrNull()?.codename.orEmpty()
      }
    if (focusDevice.isNotBlank() && activeRegions.isNotEmpty()) {
      val treeRegionsForFocus =
        treeScanResult?.deviceRegionsMap?.get(focusDevice)?.map { it.lowercase() }?.toSet() ?: emptySet()
      val missingInStaging = mutableListOf<String>()
      activeRegions.forEach { reg ->
        val path = config.manifestPath(focusDevice, reg.code)
        val staged = stagedManifests[path]
        if (staged != null && staged.releases.isNotEmpty()) {
          val latest = staged.releases.maxByOrNull { it.toIncremental.toIntOrNull() ?: 0 } ?: return@forEach
          val statusTag =
            when {
              latest.halted || latest.status == ReleaseStatus.HALTED -> "HALTED"
              staged.hasUnsavedChanges -> "STAGED DRAFT (${latest.status.label})"
              else -> "LIVE/PULLED (${latest.status.label})"
            }
          regionCoverage +=
            "${reg.code.uppercase()}: $statusTag • ${latest.fromIncremental} -> ${latest.toIncremental} (${latest.rolloutSlab.formattedWindow()}, ${latest.channel.label})"
        } else if (reg.code.lowercase() in treeRegionsForFocus) {
          regionCoverage += "${reg.code.uppercase()}: Exists on GitHub (not pulled into staging yet)"
          missingInStaging += reg.code.uppercase()
        } else {
          regionCoverage += "${reg.code.uppercase()}: Pending — no manifest found yet"
          missingInStaging += reg.code.uppercase()
        }
      }
      if (missingInStaging.isNotEmpty()) {
        pending += "For '$focusDevice', regions not yet staged/updated: ${missingInStaging.joinToString(", ")}."
      }
    }

    // 6. Active Release Builder Draft Check
    if (builder.device.isNotBlank()) {
      val missingDraft = mutableListOf<String>()
      if (builder.selectedRegions.isEmpty()) missingDraft += "target regions"
      if (builder.toIncremental.isBlank()) missingDraft += "target incremental"
      if (!Formatters.isValidHttpUrl(builder.url)) missingDraft += "HTTPS ROM URL"
      if ((builder.sizeBytesInput.toLongOrNull() ?: 0L) <= 0L) missingDraft += "byte size"
      if (!Formatters.isValidSha256(builder.sha256)) missingDraft += "64-char SHA-256"
      if (missingDraft.isNotEmpty()) {
        pending += "Current Author draft for '${builder.device}' is missing: ${missingDraft.joinToString(", ")}."
      } else {
        completed += "Author draft for '${builder.device}' -> ${builder.toIncremental} has valid URL, size, and SHA-256."
      }
    }

    // 7. Persistent Team Memories / Reminders
    if (memories.isNotEmpty()) {
      completed += "${memories.size} saved team note(s)/schedule(s) in persistent memory."
    }

    if (nextActions.isEmpty()) {
      nextActions += "Workspace looks healthy! Run Simulator in Rollout & Publish or stage your next release wave."
    }

    return AiAuditGapReport(
      completedItems = completed,
      pendingOrMissingItems = pending,
      regionCoverageSummary = regionCoverage,
      recommendedNextActions = nextActions.distinct(),
      generatedAtIso = generatedAtIso,
    )
  }

  fun summarizeDownloadMetrics(
    gitHubReleases: List<GitHubReleaseSummary>,
    telemetryStats: RolloutTelemetryStats,
    stagedReleases: List<OtaRelease>,
  ): String = buildString {
    appendLine("Download & Telemetry Metrics (Grounded Data Only):")
    if (gitHubReleases.isNotEmpty()) {
      val totalAssetDownloads = gitHubReleases.sumOf { rel -> rel.assets.sumOf { it.downloadCount } }
      appendLine("• GitHub Releases loaded: ${gitHubReleases.size} release(s), total asset downloads across loaded releases = $totalAssetDownloads.")
      gitHubReleases.take(6).forEach { rel ->
        val relDownloads = rel.assets.sumOf { it.downloadCount }
        appendLine("  - ${rel.tagName} (${rel.name.ifBlank { rel.tagName }}): $relDownloads total download(s) across ${rel.assets.size} asset(s)")
        rel.assets.take(4).forEach { asset ->
          appendLine("    • ${asset.name}: ${asset.downloadCount} download(s) (${Formatters.formatBytes(asset.sizeBytes)})")
        }
      }
    } else {
      appendLine("• GitHub Release asset download counts: Not loaded yet (tap 'Load GitHub Releases' or ask me to refresh releases).")
    }
    appendLine("• In-App Telemetry Counters (this device):")
    appendLine("  - Verified Downloads Succeeded: ${telemetryStats.downloadsSucceeded}")
    appendLine("  - Download Failures: ${telemetryStats.downloadsFailed}")
    appendLine("  - SHA-256 Mismatches Blocked: ${telemetryStats.shaMismatches}")
    appendLine("  - Webhook Events Sent: ${telemetryStats.webhookEventsSent}")
    if (telemetryStats.lastEventSummary.isNotBlank()) {
      appendLine("  - Last Event: ${telemetryStats.lastEventSummary}")
    }
    if (stagedReleases.isNotEmpty()) {
      val halted = stagedReleases.count { it.halted || it.status == ReleaseStatus.HALTED }
      appendLine("• Staged Release Inventory: ${stagedReleases.size} entry/entries ($halted halted).")
    }
  }.trimEnd()

  fun buildLocalFallbackReply(
    userPrompt: String,
    report: AiAuditGapReport,
    devices: List<DeviceRegistryEntry>,
    regions: List<RegionRegistryEntry>,
    gitHubReleases: List<GitHubReleaseSummary>,
    telemetryStats: RolloutTelemetryStats,
    stagedManifests: Map<String, StagedManifest>,
    memories: List<AiMemoryItem>,
    hasApiKey: Boolean,
  ): String {
    val q = userPrompt.trim().lowercase()
    val noKeyHint =
      if (!hasApiKey) {
        "\n\nTip: Paste a Gemini API key from Google AI Studio (aistudio.google.com -> Get API key) in the API Key Setup card above and tap Save & Test to unlock full conversational AI planning and tool execution."
      } else {
        "\n\n(Offline/fallback mode used because Gemini API was unreachable right now.)"
      }

    return when {
      q.contains("download") || q.contains("metric") || q.contains("stat") || q.contains("count") -> {
        summarizeDownloadMetrics(
          gitHubReleases = gitHubReleases,
          telemetryStats = telemetryStats,
          stagedReleases = stagedManifests.values.flatMap { it.releases },
        ) + noKeyHint
      }
      q.contains("region") || q.contains("pending") || q.contains("wave") || q.contains("rollout") -> {
        buildString {
          appendLine("Regional Rollout & Pending Status:")
          if (report.regionCoverageSummary.isEmpty()) {
            appendLine("• No focus device or active regions selected yet. Select a device in Devices & Regions or pull manifests first.")
          } else {
            report.regionCoverageSummary.forEach { appendLine("• $it") }
          }
          if (report.pendingOrMissingItems.isNotEmpty()) {
            appendLine("\nPending / Gaps:")
            report.pendingOrMissingItems.take(6).forEach { appendLine("• $it") }
          }
        }.trimEnd() + noKeyHint
      }
      q.contains("device") -> {
        buildString {
          appendLine("Registered Devices (${devices.size}):")
          if (devices.isEmpty()) {
            appendLine("• None registered yet. Run Scan Repository or add a device in Devices & Regions.")
          } else {
            devices.forEach { d ->
              val dyn = if (d.dynamicPartitions) "Dynamic" else "Static"
              appendLine("• ${d.codename} (${d.displayName}) — ${d.soc}, ${d.partitionNotes}, $dyn, Bootloader: ${d.defaultBootloaderStatus.label}")
            }
          }
          appendLine("\nActive Regions (${regions.count { it.isActive }}/${regions.size}): ${regions.filter { it.isActive }.joinToString(", ") { it.code.uppercase() }}")
        }.trimEnd() + noKeyHint
      }
      q.contains("memory") || q.contains("note") || q.contains("plan") || q.contains("schedule") || q.contains("remind") -> {
        buildString {
          appendLine("Saved Team Memory & Release Plans (${memories.size}):")
          if (memories.isEmpty()) {
            appendLine("• No saved memories or reminders yet. Add a note/plan in the Team Memory & Schedules card below.")
          } else {
            memories.forEach { m ->
              val due = if (m.dueDateIso.isNotBlank()) " [Due: ${m.dueDateIso}]" else ""
              appendLine("• [${m.category.label}] ${m.title}$due: ${m.content}")
            }
          }
        }.trimEnd() + noKeyHint
      }
      else -> {
        buildString {
          appendLine("Local Workspace Audit Summary:")
          appendLine("Completed (${report.completedItems.size}):")
          report.completedItems.take(5).forEach { appendLine("• $it") }
          appendLine("\nMissing / Pending (${report.pendingOrMissingItems.size}):")
          if (report.pendingOrMissingItems.isEmpty()) {
            appendLine("• No missing items detected.")
          } else {
            report.pendingOrMissingItems.take(6).forEach { appendLine("• $it") }
          }
          appendLine("\nRecommended Next Actions:")
          report.recommendedNextActions.take(4).forEach { appendLine("• $it") }
        }.trimEnd() + noKeyHint
      }
    }
  }
}
