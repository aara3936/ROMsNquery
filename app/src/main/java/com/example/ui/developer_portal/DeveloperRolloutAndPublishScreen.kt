package com.example.ui.developer_portal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.json.OtaJsonSchemaValidator
import com.example.data.model.OtaRelease
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.model.ScheduleMode
import com.example.domain.UpdateResolution
import com.example.ui.DeveloperSection
import com.example.ui.InspectorSimulatorState
import com.example.ui.OtaForgeUiState
import com.example.ui.ReleaseBuilderState
import com.example.ui.ReleaseFilterState
import com.example.ui.components.ChannelBadge
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.KpiMetricTile
import com.example.ui.components.PackageTypeBadge
import com.example.ui.components.ReleaseStatusBadge
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.WorkflowStepBanner
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.forgePressScale
import com.example.util.Formatters
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperRolloutAndPublishScreen(
  uiState: OtaForgeUiState,
  onUpdateBuilder: ((ReleaseBuilderState) -> ReleaseBuilderState) -> Unit,
  onApplySlabPreset: (RolloutSlab) -> Unit,
  onStageRelease: (DeveloperSection) -> Unit,
  onPromoteSlab: (String, String) -> Unit,
  onPromoteAllWaves: () -> Unit,
  onSetReleaseStatus: (String, String, ReleaseStatus) -> Unit,
  onToggleKillSwitch: (String, String, String) -> Unit,
  onActivateKillSwitchAllActive: (String) -> Unit,
  onFetchManifest: (String, String) -> Unit,
  onPullAllActiveRegions: (String) -> Unit,
  onQuickPullRegion: (String, String) -> Unit = { _, _ -> },
  onSelectActivePath: (String) -> Unit,
  onUpdateJson: (String, String) -> Unit,
  onUpdateCommitMessage: (String, String) -> Unit,
  onCommitManifest: (String) -> Unit,
  onCommitAll: () -> Unit,
  onRefreshSha: (String) -> Unit,
  onEditRelease: (OtaRelease) -> Unit,
  onCloneRelease: (OtaRelease) -> Unit,
  onDeleteRelease: (String, String) -> Unit,
  onUpdateFilters: ((ReleaseFilterState) -> ReleaseFilterState) -> Unit,
  onUpdateInspector: ((InspectorSimulatorState) -> InspectorSimulatorState) -> Unit,
  onRunSimulator: () -> Unit,
  onFetchCommits: (String?) -> Unit,
  onInspectCommit: (String, String) -> Unit,
  onClearInspectedSnapshot: () -> Unit,
  onStageRevertFromSnapshot: () -> Unit,
  onFormatStagedJson: (String) -> Unit = {},
  onDiscardStagedJson: (String) -> Unit = {},
  onHaltBuildAllRegions: (String, String) -> Unit = { _, _ -> },
  onSaveTelemetrySettings: (Boolean, String) -> Unit = { _, _ -> },
  livePreviewResolution: UpdateResolution? = null,
  currentUtcIso: (Long) -> String,
  onNavigateSection: (DeveloperSection) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val admin = uiState.admin
  val config = uiState.gitHubConfig
  val b = admin.builder
  var fetchDevice by remember(b.device) { mutableStateOf(b.device) }
  var fetchRegion by remember(b.selectedRegions) { mutableStateOf(b.selectedRegions.firstOrNull() ?: "in") }
  var globalHaltReason by remember {
    mutableStateOf("Emergency engineering halt: regression triage in progress")
  }
  var targetBuildHaltInput by remember(b.toIncremental) { mutableStateOf(b.toIncremental) }
  var showHaltAllConfirmDialog by remember { mutableStateOf(false) }
  val isConnected =
    admin.connectionStatus?.ok == true || (config.isValidRepoConfig() && admin.hasSavedToken)

  val stagedList = admin.stagedManifests.values.toList()
  val activeManifest =
    admin.activeManifestPath?.let { admin.stagedManifests[it] } ?: stagedList.firstOrNull()
  val allStagedReleases =
    stagedList.flatMap { manifest -> manifest.releases.map { manifest.path to it } }
  val flatReleases = allStagedReleases.map { it.second }

  val activeDevicesCount = admin.devices.size
  val activeRegionsCount = admin.regions.count { it.isActive }
  val activeRolloutsCount = flatReleases.count { it.status == ReleaseStatus.ACTIVE && !it.halted }
  val haltedCount =
    flatReleases.count {
      it.halted ||
        it.status == ReleaseStatus.PAUSED ||
        it.status == ReleaseStatus.HALTED ||
        it.status == ReleaseStatus.ROLLED_BACK
    }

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
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        WorkflowStepBanner(
          currentSection = DeveloperSection.ROLLOUT,
          isConnected = isConnected,
          hasDevicesAndRegions = admin.devices.isNotEmpty() && admin.regions.isNotEmpty(),
          hasStagedManifests = admin.stagedManifests.isNotEmpty(),
          onSelectSection = onNavigateSection,
        )
      }
    }

    // 1. Fleet Summary & Opt-In Telemetry (moved cleanly to Rollout & Publish)
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "1. Fleet Summary & Rollout Telemetry",
          subtitle = "Live rollout counts across staged feeds plus optional zero-PII webhook analytics",
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              KpiMetricTile(
                label = "Devices",
                value = "$activeDevicesCount",
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
              )
              KpiMetricTile(
                label = "Active Regions",
                value = "$activeRegionsCount/${admin.regions.size}",
                accent = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f),
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              KpiMetricTile(
                label = "Active Rollouts",
                value = "$activeRolloutsCount",
                accent = StatusEmerald,
                modifier = Modifier.weight(1f),
              )
              KpiMetricTile(
                label = "Halted / Paused",
                value = "$haltedCount",
                accent = StatusCoral,
                modifier = Modifier.weight(1f),
              )
            }
          }

          if (flatReleases.isEmpty() && admin.devices.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              val defaultRegion = admin.regions.firstOrNull()?.code ?: "in"
              admin.devices.take(3).forEach { dev ->
                OutlinedButton(
                  shape = RoundedCornerShape(10.dp),
                  onClick = { onQuickPullRegion(dev.codename, defaultRegion) },
                  modifier = Modifier.height(44.dp),
                ) {
                  Text("Pull ${dev.codename}/$defaultRegion")
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          var telemetryOptIn by remember(admin.telemetrySettings.optInEnabled) {
            mutableStateOf(admin.telemetrySettings.optInEnabled)
          }
          var telemetryWebhookInput by remember(admin.telemetrySettings.webhookUrl) {
            mutableStateOf(admin.telemetrySettings.webhookUrl)
          }
          CollapsibleSection(
            title = "Opt-In Rollout Telemetry & Stats",
            subtitle = "Zero-PII download verification & failure counters + optional HTTPS webhook",
            badgeText = if (admin.telemetrySettings.optInEnabled) "OPT-IN ON" else "OFF",
            badgeColor =
              if (admin.telemetrySettings.optInEnabled) StatusEmerald
              else MaterialTheme.colorScheme.outline,
            initiallyExpanded = false,
            testTag = "setup_telemetry_toggle",
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              KpiMetricTile(
                label = "Verified OK",
                value = "${admin.telemetryStats.downloadsSucceeded}",
                accent = StatusEmerald,
                modifier = Modifier.weight(1f),
              )
              KpiMetricTile(
                label = "SHA Mismatch",
                value = "${admin.telemetryStats.shaMismatches}",
                accent = StatusCoral,
                modifier = Modifier.weight(1f),
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              KpiMetricTile(
                label = "Failed",
                value = "${admin.telemetryStats.downloadsFailed}",
                accent = StatusAmber,
                modifier = Modifier.weight(1f),
              )
              KpiMetricTile(
                label = "Webhook Sent",
                value = "${admin.telemetryStats.webhookEventsSent}",
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
              )
            }
            if (admin.telemetryStats.lastEventSummary.isNotBlank()) {
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = "Last Event: ${admin.telemetryStats.lastEventSummary}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text("Enable Opt-In Rollout Telemetry", style = MaterialTheme.typography.bodyMedium)
                Text(
                  text = "Sends anonymous build/status verification counts only when enabled.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = telemetryOptIn,
                onCheckedChange = { telemetryOptIn = it },
                modifier = Modifier.testTag("telemetry_optin_switch"),
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
              value = telemetryWebhookInput,
              onValueChange = { telemetryWebhookInput = it },
              label = { Text("Webhook Endpoint (https://...)") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.fillMaxWidth().testTag("telemetry_webhook_input"),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
              onClick = { onSaveTelemetrySettings(telemetryOptIn, telemetryWebhookInput) },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_telemetry_button"),
            ) {
              Text("Save Telemetry Settings")
            }
          }
        }
      }
    }

    // 2. Channel, Status, Rollout Wave & Staging
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        val stageInteraction = remember { MutableInteractionSource() }
        SectionCard(
          title = "2. Channel, Rollout Wave & Stage",
          subtitle = "Configure channel, release status, percentage wave window, and stage updates",
          trailing = {
            if (b.scheduleMode == ScheduleMode.SCHEDULED) {
              StatusBadge("SCHEDULED", StatusAmber)
            }
          },
        ) {
          Text("Release Channel", style = MaterialTheme.typography.labelLarge)
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            ReleaseChannel.entries.forEach { ch ->
              FilterChip(
                selected = b.channel == ch,
                onClick = { onUpdateBuilder { it.copy(channel = ch) } },
                label = { Text(ch.label) },
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Text("Initial Release Status", style = MaterialTheme.typography.labelLarge)
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            ReleaseStatus.entries.forEach { st ->
              FilterChip(
                selected = b.status == st,
                onClick = {
                  onUpdateBuilder { it.copy(status = st, halted = st == ReleaseStatus.HALTED) }
                },
                label = { Text(st.label) },
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          Text(
            text = "Rollout Wave Window: ${b.slabStart}% – ${b.slabEnd}%",
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
          )
          RangeSlider(
            value = b.slabStart.toFloat()..b.slabEnd.toFloat(),
            onValueChange = { range ->
              onUpdateBuilder {
                it.copy(
                  slabStart = range.start.roundToInt().coerceIn(0, 100),
                  slabEnd = range.endInclusive.roundToInt().coerceIn(0, 100),
                )
              }
            },
            valueRange = 0f..100f,
            modifier = Modifier.testTag("builder_slab_slider"),
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            RolloutSlab.PRESETS.forEach { (label, preset) ->
              FilterChip(
                selected = b.slabStart == preset.startPercent && b.slabEnd == preset.endPercent,
                onClick = { onApplySlabPreset(preset) },
                label = { Text(label) },
              )
            }
          }

          if (b.scheduleMode == ScheduleMode.SCHEDULED || b.expiresAt.isNotBlank() || b.forceFullRom) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(Icons.Filled.Schedule, contentDescription = null, tint = StatusAmber, modifier = Modifier.size(16.dp))
                  Text(
                    text =
                      buildString {
                        if (b.scheduleMode == ScheduleMode.SCHEDULED) {
                          append("Scheduled: ${b.publishAt.ifBlank { "Set in Author" }}")
                        }
                        if (b.expiresAt.isNotBlank()) {
                          if (isNotEmpty()) append(" • ")
                          append("Expires: ${b.expiresAt}")
                        }
                        if (b.forceFullRom) {
                          if (isNotEmpty()) append(" • ")
                          append("Full ROM Required")
                        }
                      },
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                  )
                }
                TextButton(onClick = { onNavigateSection(DeveloperSection.AUTHORING) }) {
                  Text("Edit Rules")
                }
              }
            }
          }

          if (livePreviewResolution != null) {
            Spacer(modifier = Modifier.height(10.dp))
            BuilderLiveEligibilityBanner(resolution = livePreviewResolution)
          }

          Spacer(modifier = Modifier.height(12.dp))
          Button(
            onClick = { onStageRelease(DeveloperSection.ROLLOUT) },
            enabled = !admin.isSyncingGitHub,
            shape = RoundedCornerShape(10.dp),
            interactionSource = stageInteraction,
            modifier =
              Modifier
                .fillMaxWidth()
                .height(50.dp)
                .forgePressScale(stageInteraction, enabled = !admin.isSyncingGitHub),
          ) {
            Icon(Icons.Filled.Publish, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text =
                "Stage / Update Rollout (${b.selectedRegions.size} ${if (b.selectedRegions.size == 1) "Region" else "Regions"})",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

    // 3. GitHub Pull, Safety Check, Diff Preview & Commit
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "3. GitHub Sync, Safety Check & Publish",
          subtitle = "Pull live JSON, inspect diff & schema validation, and publish commits to GitHub",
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
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.weight(1f).testTag("sync_fetch_device"),
            )
            OutlinedTextField(
              value = fetchRegion,
              onValueChange = { fetchRegion = it },
              label = { Text("Region") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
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
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("fetch_remote_manifest_button"),
            ) {
              Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Pull JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
              onClick = { onPullAllActiveRegions(fetchDevice) },
              enabled = !admin.isSyncingGitHub,
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("pull_all_active_regions_button"),
            ) {
              Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Pull All Active", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          if (stagedList.size > 1) {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
              onClick = onCommitAll,
              enabled = !admin.isSyncingGitHub,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("commit_all_button"),
            ) {
              Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Commit All Staged (${stagedList.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }

          AnimatedVisibility(visible = admin.isSyncingGitHub) {
            Column {
              Spacer(modifier = Modifier.height(10.dp))
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text("Syncing with GitHub Contents API...", style = MaterialTheme.typography.bodySmall)
              }
            }
          }

          AnimatedVisibility(visible = admin.syncBannerMessage != null) {
            admin.syncBannerMessage?.let { msg ->
              Column {
                Spacer(modifier = Modifier.height(10.dp))
                RolloutStatusBanner(message = msg, hint = null, isError = false)
              }
            }
          }
          AnimatedVisibility(visible = admin.syncErrorMessage != null) {
            admin.syncErrorMessage?.let { errMsg ->
              Column {
                Spacer(modifier = Modifier.height(10.dp))
                RolloutStatusBanner(
                  message = errMsg,
                  hint = admin.syncErrorHint,
                  isError = true,
                )
              }
            }
          }

          if (activeManifest != null) {
            val schemaValidation =
              activeManifest.schemaValidation
                ?: OtaJsonSchemaValidator.validateManifest(activeManifest.editableJson)

            Spacer(modifier = Modifier.height(14.dp))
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

            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = activeManifest.path,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                modifier = Modifier.align(Alignment.CenterVertically),
              )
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
            }

            Spacer(modifier = Modifier.height(8.dp))
            val schemaColor = if (schemaValidation.isValid) StatusEmerald else StatusCoral
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = schemaColor.copy(alpha = 0.12f),
              border = BorderStroke(1.dp, schemaColor.copy(alpha = 0.4f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector =
                      if (schemaValidation.isValid) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = schemaColor,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text =
                      if (schemaValidation.isValid) "Safety Check Passed (Ready to Publish)"
                      else "Action Needed Before Publish (${schemaValidation.errors.size})",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = schemaColor,
                  )
                }
                schemaValidation.errors.forEach { err ->
                  Text(text = "• $err", style = MaterialTheme.typography.bodySmall, color = StatusCoral)
                }
                schemaValidation.warnings.forEach { warn ->
                  Text(text = "• $warn", style = MaterialTheme.typography.bodySmall, color = StatusAmber)
                }
              }
            }

            Spacer(modifier = Modifier.height(8.dp))
            CollapsibleSection(
              title = "Diff Preview & Raw JSON Manifest",
              subtitle =
                "Diff: ${activeManifest.originalReleases.size} remote -> ${activeManifest.releases.size} staged",
              initiallyExpanded = activeManifest.jsonParseError != null || !schemaValidation.isValid,
              testTag = "rollout_diff_json_toggle",
            ) {
              BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val sideBySide = maxWidth >= 520.dp
                if (sideBySide) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    DiffJsonPane("REMOTE", activeManifest.originalJson, StatusAmber, Modifier.weight(1f))
                    DiffJsonPane("STAGED", activeManifest.editableJson, StatusEmerald, Modifier.weight(1f))
                  }
                } else {
                  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DiffJsonPane("REMOTE", activeManifest.originalJson, StatusAmber, Modifier.fillMaxWidth())
                    DiffJsonPane("STAGED", activeManifest.editableJson, StatusEmerald, Modifier.fillMaxWidth())
                  }
                }
              }
              Spacer(modifier = Modifier.height(8.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = { onFormatStagedJson(activeManifest.path) },
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp),
                  modifier = Modifier.weight(1f).height(44.dp).testTag("format_staged_json_button"),
                ) {
                  Text("Format JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                  onClick = { onDiscardStagedJson(activeManifest.path) },
                  enabled = activeManifest.hasUnsavedChanges,
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp),
                  modifier = Modifier.weight(1f).height(44.dp).testTag("discard_staged_json_button"),
                ) {
                  Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Discard Changes", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
              Spacer(modifier = Modifier.height(8.dp))
              OutlinedTextField(
                value = activeManifest.editableJson,
                onValueChange = { onUpdateJson(activeManifest.path, it) },
                label = { Text("Editable JSON Array") },
                textStyle =
                  TextStyle(
                    fontFamily = MonoFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    fontFeatureSettings = TABULAR_NUMBERS,
                  ),
                minLines = 7,
                maxLines = 15,
                isError = activeManifest.jsonParseError != null || !schemaValidation.isValid,
                modifier = Modifier.fillMaxWidth().testTag("editable_json_preview"),
              )
            }

            Spacer(modifier = Modifier.height(10.dp))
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
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp),
                  modifier = Modifier.weight(1f).height(48.dp).testTag("refresh_sha_button"),
                ) {
                  Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Refresh SHA", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
              val commitInteraction = remember { MutableInteractionSource() }
              val canCommit =
                !admin.isSyncingGitHub &&
                  activeManifest.jsonParseError == null &&
                  schemaValidation.isValid
              Button(
                onClick = { onCommitManifest(activeManifest.path) },
                enabled = canCommit,
                shape = RoundedCornerShape(10.dp),
                interactionSource = commitInteraction,
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier =
                  Modifier
                    .weight(1f)
                    .height(48.dp)
                    .forgePressScale(commitInteraction, enabled = canCommit)
                    .testTag("commit_manifest_button"),
              ) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Commit to GitHub", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
          }
        }
      }
    }

    // 4. Emergency Kill-Switch & Live Release Controls
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "4. Rollout Controls & Emergency Stop",
          subtitle = "Expand waves, pause/rollback builds, or stop User Portal downloads immediately",
          accentColor = StatusCoral,
        ) {
          OutlinedTextField(
            value = globalHaltReason,
            onValueChange = { globalHaltReason = it },
            label = { Text("Pause Reason (shown to users when stopped)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("global_halt_reason_input"),
          )
          Spacer(modifier = Modifier.height(10.dp))
          if (allStagedReleases.isEmpty()) {
            EmptyStatePanel(
              icon = Icons.Filled.CloudDownload,
              title = "No Staged Releases",
              message = "Pull a regional JSON above or stage a new build to expand rollouts or stop downloads.",
            )
          } else {
            Button(
              onClick = onPromoteAllWaves,
              shape = RoundedCornerShape(10.dp),
              colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald),
              modifier =
                Modifier.fillMaxWidth().height(48.dp).testTag("promote_all_waves_button"),
            ) {
              Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Expand All Active Releases Next Wave", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Button(
              onClick = { onActivateKillSwitchAllActive(globalHaltReason) },
              shape = RoundedCornerShape(10.dp),
              colors = ButtonDefaults.buttonColors(containerColor = StatusCoral),
              modifier =
                Modifier.fillMaxWidth().height(48.dp).testTag("global_kill_switch_all_button"),
            ) {
              Icon(Icons.Filled.Dangerous, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Emergency Stop ALL Staged Releases", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
              value = targetBuildHaltInput,
              onValueChange = { targetBuildHaltInput = it },
              label = { Text("Target Build / Incremental to Halt Across GitHub Regions") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.fillMaxWidth().testTag("halt_all_regions_build_input"),
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
              onClick = { showHaltAllConfirmDialog = true },
              enabled = !admin.isSyncingGitHub && b.device.isNotBlank(),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("halt_build_all_regions_button"),
            ) {
              Icon(Icons.Filled.Dangerous, contentDescription = null, tint = StatusCoral, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Halt Build Across All Active Regions (${admin.regions.count { it.isActive }})",
                color = StatusCoral,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            Spacer(modifier = Modifier.height(10.dp))
            CollapsibleSection(
              title = "Filter Staged Releases (${filteredReleases.size})",
              subtitle = "Filter by channel, status, or rollout slab",
              initiallyExpanded = false,
              testTag = "rollout_filters_toggle",
            ) {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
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
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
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
      }
    }

    items(filteredReleases, key = { (path, rel) -> "roll-$path-${rel.releaseId}" }) { (path, rel) ->
      val isHalted = rel.halted || rel.status == ReleaseStatus.HALTED
      Surface(
        modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.70f),
        border =
          BorderStroke(
            width = 1.dp,
            color =
              if (isHalted) StatusCoral.copy(alpha = 0.65f)
              else MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
          ),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            FlowRow(
              modifier = Modifier.weight(1f).padding(end = 6.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              PackageTypeBadge(rel.packageType)
              ChannelBadge(rel.channel)
              ReleaseStatusBadge(rel.status)
              if (isHalted) StatusBadge("KILL-SWITCH", StatusCoral)
              if (rel.mandatoryUpdate) StatusBadge("MANDATORY", StatusCoral)
            }
            Row {
              IconButton(
                onClick = { onCloneRelease(rel) },
                modifier = Modifier.size(48.dp).testTag("clone_rel_${rel.releaseId}"),
              ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Clone ${rel.releaseId}")
              }
              IconButton(onClick = { onEditRelease(rel) }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit ${rel.releaseId}")
              }
              IconButton(
                onClick = { onDeleteRelease(path, rel.releaseId) },
                modifier = Modifier.size(48.dp),
              ) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete ${rel.releaseId}")
              }
            }
          }
          Text(
            text = "${rel.device.uppercase()} / ${rel.region.uppercase()}: ${rel.fromIncremental} -> ${rel.toIncremental}",
            style =
              MaterialTheme.typography.titleSmall.copy(
                fontFamily = MonoFontFamily,
                fontFeatureSettings = TABULAR_NUMBERS,
              ),
          )
          Text(
            text =
              "Slab ${rel.rolloutSlab.formattedWindow()} • ${Formatters.formatBytes(rel.sizeBytes)} • MinBat ${rel.batteryMinPercent}% • ${rel.networkPolicy.label}",
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (isHalted && rel.haltReason.isNotBlank()) {
            Text(
              text = "Halt Reason: ${rel.haltReason}",
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
              color = StatusCoral,
            )
          }
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = { onPromoteSlab(path, rel.releaseId) },
              shape = RoundedCornerShape(10.dp),
              colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald),
              contentPadding = PaddingValues(horizontal = 12.dp),
              modifier = Modifier.height(48.dp).testTag("promote_slab_${rel.releaseId}"),
            ) {
              Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Promote -> ${rel.rolloutSlab.nextPromotedSlab().formattedWindow()}", maxLines = 1)
            }
            Button(
              onClick = { onToggleKillSwitch(path, rel.releaseId, globalHaltReason) },
              shape = RoundedCornerShape(10.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = if (isHalted) StatusEmerald else StatusCoral
                ),
              contentPadding = PaddingValues(horizontal = 12.dp),
              modifier = Modifier.height(48.dp).testTag("kill_switch_${rel.releaseId}"),
            ) {
              Icon(
                imageVector = if (isHalted) Icons.Filled.CheckCircle else Icons.Filled.Dangerous,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (isHalted) "Resume" else "Kill-Switch", maxLines = 1)
            }
            OutlinedButton(
              onClick = { onSetReleaseStatus(path, rel.releaseId, ReleaseStatus.PAUSED) },
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 12.dp),
              modifier = Modifier.height(48.dp),
            ) {
              Text("Pause", color = StatusAmber, maxLines = 1)
            }
            OutlinedButton(
              onClick = { onSetReleaseStatus(path, rel.releaseId, ReleaseStatus.ROLLED_BACK) },
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 12.dp),
              modifier = Modifier.height(48.dp).testTag("rollback_${rel.releaseId}"),
            ) {
              Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = StatusCoral, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Rollback", color = StatusCoral, maxLines = 1)
            }
          }
        }
      }
    }

    // 5. Collapsible Enterprise OEM Query Simulator
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        CollapsibleSection(
          title = "5. Update Eligibility Simulator",
          subtitle = "Test how a phone matches your staged updates by OS, carrier, battery & rollout group",
          badgeText = "${allStagedReleases.size} Staged",
          initiallyExpanded = false,
          testTag = "rollout_simulator_toggle",
        ) {
          DeveloperSimulatorContent(
            sim = admin.inspector,
            stagedCount = allStagedReleases.size,
            onUpdateInspector = onUpdateInspector,
            onRunSimulator = onRunSimulator,
            currentUtcIso = currentUtcIso,
          )
        }
      }
    }

    // 6. Collapsible GitHub Commit History & Rollback
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        CollapsibleSection(
          title = "6. GitHub Commit History & Rollback",
          subtitle = "Browse past GitHub commits and restore an earlier manifest snapshot",
          badgeText =
            if (admin.commitHistory.isNotEmpty()) "${admin.commitHistory.size} Commits" else null,
          initiallyExpanded = false,
          testTag = "rollout_audit_history_toggle",
        ) {
          DeveloperAuditHistoryContent(
            admin = admin,
            activeManifestPath = activeManifest?.path,
            onFetchCommits = onFetchCommits,
            onInspectCommit = onInspectCommit,
            onClearInspectedSnapshot = onClearInspectedSnapshot,
            onStageRevertFromSnapshot = onStageRevertFromSnapshot,
          )
        }
      }
    }
  }

  if (showHaltAllConfirmDialog) {
    val activeRegionCount = admin.regions.count { it.isActive }
    val targetBuildLabel = targetBuildHaltInput.trim().ifBlank { "ALL active builds" }
    AlertDialog(
      onDismissRequest = { showHaltAllConfirmDialog = false },
      title = { Text("Halt Build Across All Regions?") },
      text = {
        Text(
          "This will fetch all $activeRegionCount active regional manifests for '${b.device}', set matching releases ($targetBuildLabel) to HALTED with reason '$globalHaltReason', and commit them atomically to GitHub.",
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showHaltAllConfirmDialog = false
            onHaltBuildAllRegions(targetBuildHaltInput, globalHaltReason)
          },
          colors = ButtonDefaults.buttonColors(containerColor = StatusCoral),
          modifier = Modifier.testTag("confirm_halt_all_regions_button"),
        ) {
          Text("Halt & Commit")
        }
      },
      dismissButton = {
        TextButton(onClick = { showHaltAllConfirmDialog = false }) {
          Text("Cancel")
        }
      },
    )
  }
}

@Composable
private fun DiffJsonPane(
  title: String,
  jsonText: String,
  accent: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = accent.copy(alpha = 0.08f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Text(title, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = accent)
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = jsonText,
        style = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp, lineHeight = 15.sp),
      )
    }
  }
}

@Composable
private fun RolloutStatusBanner(message: String, hint: String?, isError: Boolean) {
  val color = if (isError) StatusCoral else StatusEmerald
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = color.copy(alpha = 0.12f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = if (isError) Icons.Filled.Warning else Icons.Filled.CheckCircle,
        contentDescription = null,
        tint = color,
        modifier = Modifier.size(18.dp),
      )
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
