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
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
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
import com.example.data.json.OtaJsonSchemaValidator
import com.example.data.model.OtaRelease
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.model.ScheduleMode
import com.example.ui.DeveloperSection
import com.example.ui.InspectorSimulatorState
import com.example.ui.OtaForgeUiState
import com.example.ui.ReleaseBuilderState
import com.example.ui.ReleaseFilterState
import com.example.ui.components.ChannelBadge
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PackageTypeBadge
import com.example.ui.components.ReleaseStatusBadge
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.util.Formatters
import kotlin.math.roundToInt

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
  currentUtcIso: (Long) -> String,
  modifier: Modifier = Modifier,
) {
  val admin = uiState.admin
  val b = admin.builder
  var fetchDevice by remember { mutableStateOf(b.device) }
  var fetchRegion by remember { mutableStateOf(b.selectedRegions.firstOrNull() ?: "in") }
  var globalHaltReason by remember {
    mutableStateOf("Emergency engineering halt: regression triage in progress")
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
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // 1. Channel, Status, Rollout Slab & Staging
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "1. Channel, Rollout Slab & Stage",
          subtitle = "Configure train channel, percentage window, UTC schedule, and stage to manifest",
        ) {
          Text("Release Channel", style = MaterialTheme.typography.labelLarge)
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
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
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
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
            text = "Rollout Slab Window: ${b.slabStart}% – ${b.slabEnd}%",
            style = MaterialTheme.typography.titleSmall,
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
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            RolloutSlab.PRESETS.forEach { (label, preset) ->
              FilterChip(
                selected = b.slabStart == preset.startPercent && b.slabEnd == preset.endPercent,
                onClick = { onApplySlabPreset(preset) },
                label = { Text(label) },
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Text("Release Schedule", style = MaterialTheme.typography.labelLarge)
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ScheduleMode.entries.forEach { mode ->
              FilterChip(
                selected = b.scheduleMode == mode,
                onClick = {
                  onUpdateBuilder {
                    it.copy(
                      scheduleMode = mode,
                      publishAt =
                        if (mode == ScheduleMode.SCHEDULED && it.publishAt.isBlank())
                          currentUtcIso(1L)
                        else it.publishAt,
                    )
                  }
                },
                label = { Text(mode.label) },
              )
            }
          }
          if (b.scheduleMode == ScheduleMode.SCHEDULED) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
              value = b.publishAt,
              onValueChange = { v -> onUpdateBuilder { it.copy(publishAt = v) } },
              label = { Text("publish_at (UTC ISO-8601)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("builder_publish_at_input"),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(onClick = { onUpdateBuilder { it.copy(publishAt = currentUtcIso(0L)) } }) {
                Text("Now")
              }
              OutlinedButton(onClick = { onUpdateBuilder { it.copy(publishAt = currentUtcIso(1L)) } }) {
                Icon(Icons.Filled.Schedule, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("+1h")
              }
              OutlinedButton(onClick = { onUpdateBuilder { it.copy(publishAt = currentUtcIso(24L)) } }) {
                Text("+24h")
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          CollapsibleSection(
            title = "Minimum Incremental, Expiry & Force Full Gates",
            subtitle = "Optional min_required_incremental, expires_at, and force_full_rom",
            initiallyExpanded = false,
            testTag = "rollout_advanced_gates_toggle",
          ) {
            OutlinedTextField(
              value = b.minRequiredIncremental,
              onValueChange = { v -> onUpdateBuilder { it.copy(minRequiredIncremental = v) } },
              label = { Text("min_required_incremental (optional)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("builder_min_required_input"),
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
              value = b.expiresAt,
              onValueChange = { v -> onUpdateBuilder { it.copy(expiresAt = v) } },
              label = { Text("expires_at (optional UTC ISO-8601)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("force_full_rom (block incremental delta)", style = MaterialTheme.typography.bodySmall)
              Switch(
                checked = b.forceFullRom,
                onCheckedChange = { checked -> onUpdateBuilder { it.copy(forceFullRom = checked) } },
                modifier = Modifier.testTag("builder_force_full_switch"),
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          Button(
            onClick = { onStageRelease(DeveloperSection.ROLLOUT) },
            enabled = !admin.isSyncingGitHub,
            modifier = Modifier.fillMaxWidth().height(50.dp),
          ) {
            Icon(Icons.Filled.Publish, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Stage Release to Manifest (${b.selectedRegions.size} Region)")
          }
        }
      }
    }

    // 2. GitHub Pull, Schema Validation, Diff Preview & Commit
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "2. GitHub Pull, Schema Gate & Commit",
          subtitle = "Pull remote JSON, inspect diff & schema validation, and push updates to GitHub",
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
            OutlinedButton(
              onClick = { onPullAllActiveRegions(fetchDevice) },
              enabled = !admin.isSyncingGitHub,
              modifier = Modifier.weight(1f).height(48.dp).testTag("pull_all_active_regions_button"),
            ) {
              Icon(Icons.Filled.CloudDownload, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Pull All Active")
            }
          }
          if (stagedList.size > 1) {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
              onClick = onCommitAll,
              enabled = !admin.isSyncingGitHub,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("commit_all_button"),
            ) {
              Icon(Icons.Filled.CloudUpload, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Commit All Staged (${stagedList.size})")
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
            RolloutStatusBanner(message = admin.syncBannerMessage, hint = null, isError = false)
          }
          if (admin.syncErrorMessage != null) {
            Spacer(modifier = Modifier.height(10.dp))
            RolloutStatusBanner(
              message = admin.syncErrorMessage,
              hint = admin.syncErrorHint,
              isError = true,
            )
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

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = activeManifest.path,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                modifier = Modifier.weight(1f),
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
                      if (schemaValidation.isValid) "JSON Schema Valid (Ready to Commit)"
                      else "Schema Blocked (${schemaValidation.errors.size} Error(s))",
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
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                  modifier = Modifier.weight(1f),
                ) {
                  Column(modifier = Modifier.padding(10.dp)) {
                    Text("REMOTE", style = MaterialTheme.typography.labelSmall, color = StatusAmber)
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
                  border = BorderStroke(1.dp, StatusEmerald.copy(alpha = 0.35f)),
                  modifier = Modifier.weight(1f),
                ) {
                  Column(modifier = Modifier.padding(10.dp)) {
                    Text("STAGED", style = MaterialTheme.typography.labelSmall, color = StatusEmerald)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = activeManifest.editableJson,
                      style = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp, lineHeight = 15.sp),
                    )
                  }
                }
              }
              Spacer(modifier = Modifier.height(8.dp))
              OutlinedTextField(
                value = activeManifest.editableJson,
                onValueChange = { onUpdateJson(activeManifest.path, it) },
                label = { Text("Editable JSON Array") },
                textStyle = TextStyle(fontFamily = MonoFontFamily, fontSize = 12.sp, lineHeight = 17.sp),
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
                  modifier = Modifier.weight(1f).height(48.dp).testTag("refresh_sha_button"),
                ) {
                  Icon(Icons.Filled.Refresh, contentDescription = null)
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Refresh SHA")
                }
              }
              Button(
                onClick = { onCommitManifest(activeManifest.path) },
                enabled =
                  !admin.isSyncingGitHub &&
                    activeManifest.jsonParseError == null &&
                    schemaValidation.isValid,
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

    // 3. Emergency Kill-Switch & Live Release Controls
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "3. Rollout Controls & Global Kill-Switch",
          subtitle = "Promote waves, pause/rollback releases, or halt User Portal downloads immediately",
          accentColor = StatusCoral,
        ) {
          OutlinedTextField(
            value = globalHaltReason,
            onValueChange = { globalHaltReason = it },
            label = { Text("halt_reason (shown when Kill-Switch is active)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("global_halt_reason_input"),
          )
          Spacer(modifier = Modifier.height(10.dp))
          if (allStagedReleases.isEmpty()) {
            EmptyStatePanel(
              icon = Icons.Filled.CloudDownload,
              title = "No Staged Releases",
              message = "Pull a regional JSON above or stage a new build to promote slabs or trigger Kill-Switch.",
            )
          } else {
            Button(
              onClick = onPromoteAllWaves,
              colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald),
              modifier =
                Modifier.fillMaxWidth().height(48.dp).testTag("promote_all_waves_button"),
            ) {
              Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Promote All Active Releases Next Wave")
            }

            Spacer(modifier = Modifier.height(8.dp))
            Button(
              onClick = { onActivateKillSwitchAllActive(globalHaltReason) },
              colors = ButtonDefaults.buttonColors(containerColor = StatusCoral),
              modifier =
                Modifier.fillMaxWidth().height(48.dp).testTag("global_kill_switch_all_button"),
            ) {
              Icon(Icons.Filled.Dangerous, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Global Kill-Switch ALL Active Releases")
            }

            Spacer(modifier = Modifier.height(10.dp))
            CollapsibleSection(
              title = "Filter Staged Releases (${filteredReleases.size})",
              subtitle = "Filter by channel, status, or rollout slab",
              initiallyExpanded = false,
              testTag = "rollout_filters_toggle",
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
      }
    }

    items(filteredReleases, key = { (path, rel) -> "roll-$path-${rel.releaseId}" }) { (path, rel) ->
      val isHalted = rel.halted || rel.status == ReleaseStatus.HALTED
      Surface(
        modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
        border =
          BorderStroke(
            width = 1.dp,
            color =
              if (isHalted) StatusCoral.copy(alpha = 0.6f)
              else MaterialTheme.colorScheme.primary.copy(alpha = 0.26f),
          ),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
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
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
          )
          Text(
            text =
              "Slab ${rel.rolloutSlab.formattedWindow()} • ${Formatters.formatBytes(rel.sizeBytes)} • MinBat ${rel.batteryMinPercent}% • ${rel.networkPolicy.label}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (isHalted && rel.haltReason.isNotBlank()) {
            Text(
              text = "Halt Reason: ${rel.haltReason}",
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
              color = StatusCoral,
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = { onPromoteSlab(path, rel.releaseId) },
              colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald),
              modifier = Modifier.height(48.dp).testTag("promote_slab_${rel.releaseId}"),
            ) {
              Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Promote -> ${rel.rolloutSlab.nextPromotedSlab().formattedWindow()}")
            }
            Button(
              onClick = { onToggleKillSwitch(path, rel.releaseId, globalHaltReason) },
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = if (isHalted) StatusEmerald else StatusCoral
                ),
              modifier = Modifier.height(48.dp).testTag("kill_switch_${rel.releaseId}"),
            ) {
              Icon(
                imageVector = if (isHalted) Icons.Filled.CheckCircle else Icons.Filled.Dangerous,
                contentDescription = null,
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (isHalted) "Resume" else "Kill-Switch")
            }
            OutlinedButton(
              onClick = { onSetReleaseStatus(path, rel.releaseId, ReleaseStatus.PAUSED) },
              modifier = Modifier.height(48.dp),
            ) {
              Text("Pause", color = StatusAmber)
            }
            OutlinedButton(
              onClick = { onSetReleaseStatus(path, rel.releaseId, ReleaseStatus.ROLLED_BACK) },
              modifier = Modifier.height(48.dp).testTag("rollback_${rel.releaseId}"),
            ) {
              Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = StatusCoral)
              Spacer(modifier = Modifier.width(4.dp))
              Text("Rollback", color = StatusCoral)
            }
          }
        }
      }
    }

    // 4. Collapsible Enterprise OEM Query Simulator
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        CollapsibleSection(
          title = "4. Enterprise OEM Query Simulator",
          subtitle = "Test OS, SKU, HW rev, NV ID, battery, bootloader, bucket & UTC time diagnostics",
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

    // 5. Collapsible Release Audit & Commit History
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        CollapsibleSection(
          title = "5. Release Audit & Commit History",
          subtitle = "Inspect GitHub commit log & stage rollback snapshots",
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
}

@Composable
private fun RolloutStatusBanner(message: String, hint: String?, isError: Boolean) {
  val color = if (isError) StatusCoral else StatusEmerald
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = color.copy(alpha = 0.12f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.42f)),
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
