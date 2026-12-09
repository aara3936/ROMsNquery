package com.example.ui.developer_portal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.OtaRelease
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.domain.TraceStep
import com.example.domain.UpdateResolution
import com.example.ui.InspectorSimulatorState
import com.example.ui.OtaForgeUiState
import com.example.ui.ReleaseFilterState
import com.example.ui.components.ChannelBadge
import com.example.ui.components.PackageTypeBadge
import com.example.ui.components.ReleaseStatusBadge
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.TraceStepRow
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusSlate
import com.example.util.Formatters
import kotlin.math.roundToInt

@Composable
fun DeveloperInspectorAndSyncScreen(
  uiState: OtaForgeUiState,
  onFetchManifest: (String, String) -> Unit,
  onSelectActivePath: (String) -> Unit,
  onUpdateJson: (String, String) -> Unit,
  onUpdateCommitMessage: (String, String) -> Unit,
  onCommitManifest: (String) -> Unit,
  onCommitAll: () -> Unit,
  onRefreshSha: (String) -> Unit,
  onEditRelease: (OtaRelease) -> Unit,
  onDeleteRelease: (String, String) -> Unit,
  onUpdateFilters: ((ReleaseFilterState) -> ReleaseFilterState) -> Unit,
  onUpdateInspector: ((InspectorSimulatorState) -> InspectorSimulatorState) -> Unit,
  onRunSimulator: () -> Unit,
  currentUtcIso: (Long) -> String,
  modifier: Modifier = Modifier,
) {
  val admin = uiState.admin
  var fetchDevice by remember { mutableStateOf(admin.builder.device) }
  var fetchRegion by remember {
    mutableStateOf(admin.builder.selectedRegions.firstOrNull() ?: "in")
  }

  val stagedList = admin.stagedManifests.values.toList()
  val activeManifest =
    admin.activeManifestPath?.let { admin.stagedManifests[it] } ?: stagedList.firstOrNull()

  val allStagedReleases =
    stagedList.flatMap { manifest -> manifest.releases.map { manifest.path to it } }

  val filteredReleases =
    allStagedReleases.filter { (_, r) ->
      (admin.filters.deviceFilter == "ALL" ||
        r.device.equals(admin.filters.deviceFilter, ignoreCase = true)) &&
        (admin.filters.regionFilter == "ALL" ||
          r.region.equals(admin.filters.regionFilter, ignoreCase = true)) &&
        (admin.filters.channelFilter == null || r.channel == admin.filters.channelFilter) &&
        (admin.filters.statusFilter == null || r.status == admin.filters.statusFilter) &&
        (admin.filters.slabQuery.isBlank() ||
          r.rolloutSlab.formattedWindow().contains(admin.filters.slabQuery, ignoreCase = true))
    }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item {
      Column(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
        SectionCard(
          title = "GitHub Contents API Sync",
          subtitle = "Pull remote {folder}/{device}/{region}.json, preview JSON diff, and commit updates",
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = fetchDevice,
              onValueChange = { fetchDevice = it },
              label = { Text("Device") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("sync_fetch_device"),
            )
            OutlinedTextField(
              value = fetchRegion,
              onValueChange = { fetchRegion = it },
              label = { Text("Region") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("sync_fetch_region"),
            )
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { onFetchManifest(fetchDevice, fetchRegion) },
              enabled = !admin.isSyncingGitHub,
              modifier = Modifier.weight(1f).height(48.dp).testTag("fetch_remote_manifest_button"),
            ) {
              Icon(Icons.Filled.CloudDownload, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Pull JSON")
            }
            if (stagedList.size > 1) {
              Button(
                onClick = onCommitAll,
                enabled = !admin.isSyncingGitHub,
                modifier = Modifier.weight(1f).height(48.dp).testTag("commit_all_button"),
              ) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Commit All (${stagedList.size})")
              }
            }
          }

          if (admin.isSyncingGitHub) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              Text("Syncing with GitHub Contents API...", style = MaterialTheme.typography.bodySmall)
            }
          }

          if (admin.syncBannerMessage != null) {
            Spacer(modifier = Modifier.height(10.dp))
            StatusMessageBanner(message = admin.syncBannerMessage, hint = null, isError = false)
          }
          if (admin.syncErrorMessage != null) {
            Spacer(modifier = Modifier.height(10.dp))
            StatusMessageBanner(
              message = admin.syncErrorMessage,
              hint = admin.syncErrorHint,
              isError = true,
            )
          }
        }
      }
    }

    if (activeManifest != null) {
      item {
        Column(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
          SectionCard(
            title = "Live JSON Preview & Commit",
            subtitle = activeManifest.path,
            trailing = {
              StatusBadge(
                text =
                  if (activeManifest.hasShaConflict) "409 CONFLICT"
                  else if (activeManifest.remoteSha != null) "SHA ${activeManifest.remoteSha.take(7)}"
                  else "NEW FILE",
                color =
                  if (activeManifest.hasShaConflict) StatusCoral
                  else if (activeManifest.remoteSha != null) StatusEmerald
                  else MaterialTheme.colorScheme.primary,
              )
            },
          ) {
            if (stagedList.size > 1) {
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                stagedList.forEach { m ->
                  FilterChip(
                    selected = m.path == activeManifest.path,
                    onClick = { onSelectActivePath(m.path) },
                    label = { Text("${m.device}/${m.region}") },
                  )
                }
              }
              Spacer(modifier = Modifier.height(8.dp))
            }

            var showDiffCompare by remember { mutableStateOf(false) }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text =
                  "Diff: ${activeManifest.originalReleases.size} remote -> ${activeManifest.releases.size} staged" +
                    (activeManifest.lastSyncStatus?.let { " • $it" } ?: ""),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              FilterChip(
                selected = showDiffCompare,
                onClick = { showDiffCompare = !showDiffCompare },
                label = { Text(if (showDiffCompare) "Hide Diff" else "Side-by-Side Diff") },
              )
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (showDiffCompare) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                  modifier = Modifier.weight(1f),
                ) {
                  Column(modifier = Modifier.padding(10.dp)) {
                    Text("REMOTE JSON", style = MaterialTheme.typography.labelSmall, color = StatusAmber)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = activeManifest.originalJson,
                      style = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp, lineHeight = 15.sp),
                    )
                  }
                }
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = StatusEmerald.copy(alpha = 0.08f),
                  modifier = Modifier.weight(1f),
                ) {
                  Column(modifier = Modifier.padding(10.dp)) {
                    Text("STAGED JSON", style = MaterialTheme.typography.labelSmall, color = StatusEmerald)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = activeManifest.editableJson,
                      style = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp, lineHeight = 15.sp),
                    )
                  }
                }
              }
              Spacer(modifier = Modifier.height(8.dp))
            }

            OutlinedTextField(
              value = activeManifest.editableJson,
              onValueChange = { onUpdateJson(activeManifest.path, it) },
              label = { Text("Editable JSON Array") },
              textStyle = TextStyle(fontFamily = MonoFontFamily, fontSize = 12.sp, lineHeight = 17.sp),
              minLines = 8,
              maxLines = 16,
              isError = activeManifest.jsonParseError != null,
              modifier = Modifier.fillMaxWidth().testTag("editable_json_preview"),
            )
            if (activeManifest.jsonParseError != null) {
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "JSON Error: ${activeManifest.jsonParseError}",
                style = MaterialTheme.typography.bodySmall,
                color = StatusCoral,
              )
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
              value = activeManifest.commitMessage,
              onValueChange = { onUpdateCommitMessage(activeManifest.path, it) },
              label = { Text("Git Commit Message") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("commit_message_input"),
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (activeManifest.hasShaConflict) {
                OutlinedButton(
                  onClick = { onRefreshSha(activeManifest.path) },
                  enabled = !admin.isSyncingGitHub,
                  modifier = Modifier.weight(1f).height(48.dp).testTag("refresh_sha_button"),
                ) {
                  Icon(Icons.Filled.Refresh, contentDescription = null)
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Refresh SHA")
                }
              }
              Button(
                onClick = { onCommitManifest(activeManifest.path) },
                enabled = !admin.isSyncingGitHub && activeManifest.jsonParseError == null,
                modifier = Modifier.weight(1f).height(48.dp).testTag("commit_manifest_button"),
              ) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Commit to GitHub")
              }
            }
          }
        }
      }
    }

    item {
      val sim = admin.inspector
      Column(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
        SectionCard(
          title = "Release Query & Slab Inspector",
          subtitle = "Simulate schedule gates, halt checks, rollout bucket, and incremental/full fallback priority",
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = sim.device,
              onValueChange = { v -> onUpdateInspector { it.copy(device = v) } },
              label = { Text("Device") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("sim_device_input"),
            )
            OutlinedTextField(
              value = sim.region,
              onValueChange = { v -> onUpdateInspector { it.copy(region = v) } },
              label = { Text("Region") },
              singleLine = true,
              modifier = Modifier.weight(0.75f).testTag("sim_region_input"),
            )
            OutlinedTextField(
              value = sim.currentIncremental,
              onValueChange = { v -> onUpdateInspector { it.copy(currentIncremental = v) } },
              label = { Text("Build ID") },
              singleLine = true,
              modifier = Modifier.weight(0.85f).testTag("sim_incremental_input"),
            )
          }

          Spacer(modifier = Modifier.height(8.dp))
          Text(text = "Simulated Rollout Bucket: ${sim.bucket}", style = MaterialTheme.typography.titleSmall)
          Slider(
            value = sim.bucket.toFloat(),
            onValueChange = { v -> onUpdateInspector { it.copy(bucket = v.roundToInt()) } },
            valueRange = 0f..99f,
            modifier = Modifier.testTag("sim_bucket_slider"),
          )

          OutlinedTextField(
            value = sim.simulatedTimeIso,
            onValueChange = { v -> onUpdateInspector { it.copy(simulatedTimeIso = v) } },
            label = { Text("Simulated Time (UTC ISO-8601)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { onUpdateInspector { it.copy(simulatedTimeIso = currentUtcIso(0L)) } },
            ) { Text("Now") }
            OutlinedButton(
              onClick = { onUpdateInspector { it.copy(simulatedTimeIso = currentUtcIso(24L)) } },
            ) { Text("+24h") }
            OutlinedButton(
              onClick = { onUpdateInspector { it.copy(simulatedTimeIso = currentUtcIso(168L)) } },
            ) { Text("+7d") }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Button(
            onClick = onRunSimulator,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_simulator_button"),
          ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Run Query Simulation (${allStagedReleases.size} Staged Releases)")
          }

          if (sim.result != null) {
            Spacer(modifier = Modifier.height(10.dp))
            SimulatorOutcomeBox(sim.result)
          }
        }
      }
    }

    item {
      Column(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
        SectionCard(
          title = "Staged & Loaded Releases (${filteredReleases.size})",
          subtitle = "Filter by channel, status, or slab window and tap Edit to modify in Builds & Chains",
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            FilterChip(
              selected = admin.filters.channelFilter == null,
              onClick = { onUpdateFilters { it.copy(channelFilter = null) } },
              label = { Text("All Cycles") },
            )
            ReleaseChannel.entries.forEach { ch ->
              FilterChip(
                selected = admin.filters.channelFilter == ch,
                onClick = { onUpdateFilters { it.copy(channelFilter = ch) } },
                label = { Text(ch.label) },
              )
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            FilterChip(
              selected = admin.filters.statusFilter == null,
              onClick = { onUpdateFilters { it.copy(statusFilter = null) } },
              label = { Text("All Statuses") },
            )
            ReleaseStatus.entries.forEach { st ->
              FilterChip(
                selected = admin.filters.statusFilter == st,
                onClick = { onUpdateFilters { it.copy(statusFilter = st) } },
                label = { Text(st.label) },
              )
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = admin.filters.slabQuery,
            onValueChange = { q -> onUpdateFilters { it.copy(slabQuery = q) } },
            label = { Text("Filter by Slab (e.g. 0–25)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }

    items(filteredReleases, key = { (path, rel) -> "$path-${rel.releaseId}" }) { (path, release) ->
      Surface(
        modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
      ) {
        Column(modifier = Modifier.padding(12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              PackageTypeBadge(release.packageType)
              ChannelBadge(release.channel)
              ReleaseStatusBadge(release.status)
            }
            Row {
              IconButton(onClick = { onEditRelease(release) }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit release ${release.releaseId}")
              }
              IconButton(
                onClick = { onDeleteRelease(path, release.releaseId) },
                modifier = Modifier.size(48.dp),
              ) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete release ${release.releaseId}")
              }
            }
          }
          Text(
            text = "${release.device}/${release.region}: ${release.fromIncremental} -> ${release.toIncremental}",
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
          )
          Text(
            text = "Slab ${release.rolloutSlab.formattedWindow()} • ${Formatters.formatBytes(release.sizeBytes)} • ${release.scheduleMode.label} ${release.publishAt}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun StatusMessageBanner(message: String, hint: String?, isError: Boolean) {
  val color = if (isError) StatusCoral else StatusEmerald
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = color.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (isError) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = color)
      }
      Column {
        Text(text = message, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        if (!hint.isNullOrBlank()) {
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

private data class OutcomeDisplay(
  val label: String,
  val color: androidx.compose.ui.graphics.Color,
  val summary: String,
  val trace: List<TraceStep>,
)

@Composable
private fun SimulatorOutcomeBox(resolution: UpdateResolution) {
  val outcome =
    when (resolution) {
      is UpdateResolution.UpdateAvailable ->
        OutcomeDisplay(
          label = "MATCH: ${resolution.primaryRelease.toIncremental}",
          color = StatusEmerald,
          summary = resolution.matchReason,
          trace = resolution.trace,
        )
      is UpdateResolution.ScheduledComingSoon ->
        OutcomeDisplay(
          label = "SCHEDULED",
          color = StatusAmber,
          summary = resolution.reasonSummary,
          trace = resolution.trace,
        )
      is UpdateResolution.StagedNotInSlab ->
        OutcomeDisplay(
          label = "HELD IN SLAB",
          color = StatusAmber,
          summary = resolution.reasonSummary,
          trace = resolution.trace,
        )
      is UpdateResolution.BuildHalted ->
        OutcomeDisplay(
          label = resolution.statusLabel,
          color = StatusCoral,
          summary = resolution.reasonSummary,
          trace = resolution.trace,
        )
      is UpdateResolution.UpToDate ->
        OutcomeDisplay(
          label = "UP TO DATE",
          color = StatusEmerald,
          summary = "Already on ${resolution.currentIncremental}.",
          trace = resolution.trace,
        )
      is UpdateResolution.NoUpdateAvailable ->
        OutcomeDisplay(
          label = "NO MATCH",
          color = StatusSlate,
          summary = resolution.reason,
          trace = resolution.trace,
        )
    }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = outcome.color.copy(alpha = 0.1f),
    border = BorderStroke(1.dp, outcome.color.copy(alpha = 0.4f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      StatusBadge(text = outcome.label, color = outcome.color)
      Text(text = outcome.summary, style = MaterialTheme.typography.bodySmall)
      outcome.trace.forEach { step -> TraceStepRow(step) }
    }
  }
}
