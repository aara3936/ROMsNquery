package com.example.ui.developer_portal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.example.data.model.TrackControlState
import com.example.domain.BetaProgramManager
import com.example.domain.OtaEligibilityEvaluator
import com.example.domain.RegionalRomSchedulePlanner
import com.example.domain.RomSeason
import com.example.domain.UpdateResolution
import com.example.ui.DeveloperSection
import com.example.ui.InspectorSimulatorState
import com.example.ui.NextOsUiState
import com.example.ui.ReleaseBuilderState
import com.example.ui.ReleaseFilterState
import com.example.ui.components.ChannelBadge
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeGlassAlertDialog
import com.example.ui.components.ForgeGlassBanner
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeSwitch
import com.example.ui.components.ForgeTextButton
import com.example.ui.components.ForgeTextField
import com.example.ui.components.KpiMetricTile
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.PackageTypeBadge
import com.example.ui.components.ReleaseStatusBadge
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.WorkflowStepBanner
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.adaptiveSemanticInk
import com.example.ui.theme.forgeCollapseExit
import com.example.ui.theme.forgeExpandEnter
import com.example.ui.theme.forgeItemMotion
import com.example.util.Formatters
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperRolloutAndPublishScreen(
  uiState: NextOsUiState,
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
  onUpdateTrackControl: (String, String, (TrackControlState) -> TrackControlState) -> Unit = { _, _, _ -> },
  livePreviewResolution: UpdateResolution? = null,
  currentUtcIso: (Long) -> String,
  onNavigateSection: (DeveloperSection) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  val admin = uiState.admin
  val config = uiState.gitHubConfig
  val b = admin.builder
  var fetchDevice by remember(b.device) { mutableStateOf(b.device) }
  val fallbackActiveRegion = admin.regions.firstOrNull { it.isActive }?.code.orEmpty()
  var fetchRegion by remember(b.selectedRegions, fallbackActiveRegion) {
    mutableStateOf(b.selectedRegions.firstOrNull().orEmpty().ifBlank { fallbackActiveRegion })
  }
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
  val activeManifestSchema =
    activeManifest?.let {
      it.schemaValidation ?: OtaJsonSchemaValidator.validateManifest(it.editableJson)
    }
  val hasDeltaWithoutFullFallback =
    activeManifest?.releases?.let { rels ->
      rels.any { it.packageType == com.example.data.model.PackageType.INCREMENTAL } &&
        rels.none { it.packageType == com.example.data.model.PackageType.FULL || it.fromIncremental.trim() == "*" }
    } == true
  val hasActiveDeltaWithoutFullFallback =
    hasDeltaWithoutFullFallback &&
      activeManifest?.releases?.any {
        it.packageType == com.example.data.model.PackageType.INCREMENTAL &&
          it.status == ReleaseStatus.ACTIVE &&
          !it.halted
      } == true
  val publishBlockerReason: String? =
    when {
      !admin.hasSavedToken -> "Read-Only mode: save a GitHub write token in Setup to commit or expand live releases."
      activeManifest?.jsonParseError != null -> "Fix JSON syntax error in ${activeManifest.path} before publishing."
      activeManifestSchema != null && !activeManifestSchema.isValid ->
        activeManifestSchema.errors.firstOrNull() ?: "Schema validation failed. Fix errors above before publishing."
      hasActiveDeltaWithoutFullFallback -> "Missing Full ROM (*) fallback for this active delta manifest. Add a Full ROM or halt the delta first."
      else -> null
    }
  val anyManifestInvalid =
    stagedList.any { m ->
      m.jsonParseError != null ||
        !(m.schemaValidation ?: OtaJsonSchemaValidator.validateManifest(m.editableJson)).isValid
    }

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
      Column(
        modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        WorkflowStepBanner(
          currentSection = DeveloperSection.ROLLOUT,
          isConnected = isConnected,
          hasDevicesAndRegions = admin.devices.isNotEmpty() && admin.regions.isNotEmpty(),
          hasStagedManifests = admin.stagedManifests.isNotEmpty(),
          onSelectSection = onNavigateSection,
        )

        PrePublishReadinessChecklist(
          releases = flatReleases,
          stagedManifests = stagedList,
          hasRegisteredDevicesAndRegions = admin.devices.isNotEmpty() && admin.regions.isNotEmpty(),
          hasDeltaWithoutFullFallback = hasDeltaWithoutFullFallback,
          anyManifestInvalid = anyManifestInvalid,
        )

        StagedChangesSummaryCard(stagedManifests = stagedList)

        val previewRelease = activeManifest?.releases?.firstOrNull() ?: flatReleases.firstOrNull()
        if (previewRelease != null) {
          val insp = admin.inspector
          val evalDevice = insp.device.ifBlank { previewRelease.device }
          val evalRegion = insp.region.ifBlank { previewRelease.region }
          val report =
            remember(previewRelease, evalDevice, evalRegion, insp.currentIncremental, insp.bucket, insp.channelFilter, insp) {
              OtaEligibilityEvaluator.evaluate(
                release = previewRelease,
                device = evalDevice,
                region = evalRegion,
                currentIncremental = insp.currentIncremental,
                clientBucket = insp.bucket,
                channelFilter = insp.channelFilter,
                deviceContext = insp.toDeviceQueryContext(),
              )
            }
          OtaEligibilityCard(
            releaseLabel = "${previewRelease.fromIncremental} -> ${previewRelease.toIncremental} (${previewRelease.packageType.badgeLabel})",
            targetLabel = "$evalDevice/${evalRegion.uppercase()} • bucket ${insp.bucket}%",
            report = report,
          )
        }

        val ctrlDevice = fetchDevice.ifBlank { admin.devices.firstOrNull()?.codename.orEmpty() }.trim().lowercase()
        val ctrlRegion = fetchRegion.ifBlank { admin.regions.firstOrNull { it.isActive }?.code.orEmpty() }.trim().lowercase()
        val ctrl =
          BetaProgramManager.findTrackControl(admin.trackControls, ctrlDevice, ctrlRegion)
            ?: TrackControlState(device = ctrlDevice, region = ctrlRegion)
        val stableMatches =
          allStagedReleases.filter { (_, rel) ->
            rel.channel == ReleaseChannel.STABLE &&
              rel.device.equals(ctrlDevice, ignoreCase = true) &&
              rel.region.equals(ctrlRegion, ignoreCase = true)
          }
        val anyStableActive = stableMatches.any { (_, rel) -> rel.status == ReleaseStatus.ACTIVE && !rel.halted }

        SectionCard(
          title = "Channel Publish Controls",
          subtitle = "Separate publish / unpublish switches for $ctrlDevice (${ctrlRegion.uppercase()})",
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                  text = "Stable Channel",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text =
                    when {
                      stableMatches.isEmpty() -> "No staged Stable build for this target"
                      anyStableActive -> "Published (${stableMatches.count { !it.second.halted && it.second.status == ReleaseStatus.ACTIVE }} active)"
                      else -> "Paused / unpublished"
                    },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              ForgeOutlinedButton(
                onClick = {
                  val targetStatus = if (anyStableActive) ReleaseStatus.PAUSED else ReleaseStatus.ACTIVE
                  stableMatches.forEach { (path, rel) ->
                    onSetReleaseStatus(path, rel.releaseId, targetStatus)
                  }
                },
                enabled = stableMatches.isNotEmpty(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("releases_stable_publish_toggle"),
              ) {
                Text(if (anyStableActive) "Unpublish" else "Publish")
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                  text = "Early Access Channel",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = if (ctrl.earlyAccessPublished && !ctrl.earlyAccessLocked) "Published (open opt-in)" else "Unpublished / locked",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              ForgeOutlinedButton(
                onClick = {
                  onUpdateTrackControl(ctrlDevice, ctrlRegion) { curr ->
                    val next = !(curr.earlyAccessPublished && !curr.earlyAccessLocked)
                    curr.copy(
                      earlyAccessPublished = next,
                      earlyAccessEnabled = next,
                      earlyAccessLocked = !next,
                    )
                  }
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("releases_early_access_publish_toggle"),
              ) {
                Text(if (ctrl.earlyAccessPublished && !ctrl.earlyAccessLocked) "Unpublish" else "Publish")
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                  text = "Closed Beta Channel",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                val cbMode = if (ctrl.closedBetaOpenMode) "Open CB" else "Application-gated"
                Text(
                  text = if (ctrl.closedBetaPublished && !ctrl.closedBetaLocked) "Published ($cbMode)" else "Unpublished / locked",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              ForgeOutlinedButton(
                onClick = {
                  onUpdateTrackControl(ctrlDevice, ctrlRegion) { curr ->
                    val next = !(curr.closedBetaPublished && !curr.closedBetaLocked)
                    curr.copy(
                      closedBetaPublished = next,
                      closedBetaEnabled = next,
                      closedBetaLocked = !next,
                    )
                  }
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("releases_closed_beta_publish_toggle"),
              ) {
                Text(if (ctrl.closedBetaPublished && !ctrl.closedBetaLocked) "Unpublish" else "Publish")
              }
            }

            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ForgeFilterChip(
                selected = false,
                onClick = { onNavigateSection(DeveloperSection.AUTHORING) },
                label = { Text("Create Release") },
                modifier = Modifier.testTag("releases_quick_create_button"),
              )
              ForgeFilterChip(
                selected = false,
                onClick = { onNavigateSection(DeveloperSection.QUERIES) },
                label = { Text("Search Updates") },
                modifier = Modifier.testTag("releases_quick_search_button"),
              )
              ForgeFilterChip(
                selected = false,
                onClick = { onNavigateSection(DeveloperSection.SETUP) },
                label = { Text("Setup & Logs") },
                modifier = Modifier.testTag("releases_quick_setup_button"),
              )
            }
          }
        }
      }
    }

    // 1. Fleet Summary & Opt-In Telemetry
    item {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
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

          Spacer(modifier = Modifier.height(12.dp))
          var rolloutSeason by remember { mutableStateOf(RomSeason.ALL) }
          val fleetReport =
            remember(admin.devices, admin.regions, admin.stagedManifests, admin.trackControls, rolloutSeason) {
              RegionalRomSchedulePlanner.buildReport(
                devices = admin.devices,
                regions = admin.regions,
                manifests = admin.stagedManifests.values,
                season = rolloutSeason,
                trackControls = admin.trackControls,
              )
            }
          FleetStatusGraphCard(
            report = fleetReport,
            selectedSeason = rolloutSeason,
            onSelectSeason = { rolloutSeason = it },
          )

          val defaultRegion = admin.regions.firstOrNull { it.isActive }?.code
          if (flatReleases.isEmpty() && admin.devices.isNotEmpty() && !defaultRegion.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              admin.devices.take(3).forEach { dev ->
                ForgeOutlinedButton(
                  onClick = { onQuickPullRegion(dev.codename, defaultRegion) },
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
              Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Enable Opt-In Rollout Telemetry", style = MaterialTheme.typography.bodyMedium)
                Text(
                  text = "Sends anonymous build/status verification counts only when enabled.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Box(
                modifier = Modifier.widthIn(min = 56.dp),
                contentAlignment = Alignment.CenterEnd,
              ) {
                ForgeSwitch(
                  checked = telemetryOptIn,
                  onCheckedChange = { telemetryOptIn = it },
                  modifier = Modifier.testTag("telemetry_optin_switch"),
                )
              }
            }
            Spacer(modifier = Modifier.height(8.dp))
            ForgeTextField(
              value = telemetryWebhookInput,
              onValueChange = { telemetryWebhookInput = it },
              label = { Text("Webhook Endpoint (https://...)") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.fillMaxWidth().testTag("telemetry_webhook_input"),
            )
            Spacer(modifier = Modifier.height(8.dp))
            ForgeButton(
              onClick = { onSaveTelemetrySettings(telemetryOptIn, telemetryWebhookInput) },
              modifier = Modifier.fillMaxWidth().testTag("save_telemetry_button"),
            ) {
              Text("Save Telemetry Settings")
            }
          }
        }
      }
    }

    // 2. Channel, Status, Rollout Wave & Staging
    item {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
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
          Text("Update Stage", style = MaterialTheme.typography.labelLarge)
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ReleaseChannel.ADMIN_CHANNELS.forEach { ch ->
              ForgeFilterChip(
                selected = b.channel == ch,
                onClick = { onUpdateBuilder { it.copy(channel = ch) } },
                label = { Text(ch.label) },
                modifier = Modifier.testTag("admin_channel_${ch.wireValue}"),
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Text("Initial Release Status", style = MaterialTheme.typography.labelLarge)
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ReleaseStatus.entries.forEach { st ->
              ForgeFilterChip(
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
          val safeSlabStart = b.slabStart.coerceIn(0, 100)
          val safeSlabEnd = b.slabEnd.coerceIn(safeSlabStart, 100)
          RangeSlider(
            value = safeSlabStart.toFloat()..safeSlabEnd.toFloat(),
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
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            RolloutSlab.PRESETS.forEach { (label, preset) ->
              ForgeFilterChip(
                selected = b.slabStart == preset.startPercent && b.slabEnd == preset.endPercent,
                onClick = { onApplySlabPreset(preset) },
                label = { Text(label) },
              )
            }
          }

          if (b.scheduleMode == ScheduleMode.SCHEDULED || b.expiresAt.isNotBlank() || b.forceFullRom) {
            Spacer(modifier = Modifier.height(8.dp))
            LiquidGlassSurface(
              shape = ForgeShapeTokens.Medium,
              cornerRadius = ForgeCornerRadius.Medium,
              glowColor = StatusAmber,
              contentPadding = 12.dp,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                  verticalAlignment = Alignment.Top,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Icon(
                    Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = StatusAmber,
                    modifier = Modifier.size(16.dp).padding(top = 2.dp),
                  )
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
                    modifier = Modifier.weight(1f),
                  )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                  ForgeTextButton(onClick = { onNavigateSection(DeveloperSection.AUTHORING) }) {
                    Text("Edit Rules", maxLines = 1, softWrap = false)
                  }
                }
              }
            }
          }

          if (livePreviewResolution != null) {
            Spacer(modifier = Modifier.height(10.dp))
            BuilderLiveEligibilityBanner(resolution = livePreviewResolution)
          }

          Spacer(modifier = Modifier.height(12.dp))
          ForgeButton(
            onClick = { onStageRelease(DeveloperSection.ROLLOUT) },
            enabled = !admin.isSyncingGitHub,
            interactionSource = stageInteraction,
            modifier = Modifier.fillMaxWidth().height(50.dp),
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
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "3. GitHub Sync, Safety Check & Publish",
          subtitle = "Pull live JSON, inspect diff & schema validation, and publish commits to GitHub",
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeTextField(
              value = fetchDevice,
              onValueChange = { fetchDevice = it },
              label = { Text("Device") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.weight(1f).testTag("sync_fetch_device"),
            )
            ForgeTextField(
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
            ForgeOutlinedButton(
              onClick = { onFetchManifest(fetchDevice, fetchRegion) },
              enabled = !admin.isSyncingGitHub,
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(1f).testTag("fetch_remote_manifest_button"),
            ) {
              Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Pull JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            ForgeOutlinedButton(
              onClick = { onPullAllActiveRegions(fetchDevice) },
              enabled = !admin.isSyncingGitHub,
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(1f).testTag("pull_all_active_regions_button"),
            ) {
              Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Pull All Active", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          if (stagedList.size > 1) {
            Spacer(modifier = Modifier.height(8.dp))
            ForgeButton(
              onClick = onCommitAll,
              enabled = !admin.isSyncingGitHub && admin.hasSavedToken && !anyManifestInvalid,
              modifier = Modifier.fillMaxWidth().testTag("commit_all_button"),
            ) {
              Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text =
                  if (!admin.hasSavedToken) "Read-Only (Token Required)"
                  else "Commit All Staged (${stagedList.size})",
                maxLines = 2,
              )
            }
            if (!admin.hasSavedToken || anyManifestInvalid) {
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text =
                  if (!admin.hasSavedToken) "Save a GitHub write token in Setup to enable batch commits."
                  else "One or more staged manifests have validation errors.",
                style = MaterialTheme.typography.labelSmall,
                color = StatusAmber,
              )
            }
          }

          AnimatedVisibility(
            visible = admin.isSyncingGitHub,
            enter = forgeExpandEnter(reducedMotion),
            exit = forgeCollapseExit(reducedMotion),
          ) {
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

          AnimatedVisibility(
            visible = admin.syncBannerMessage != null,
            enter = forgeExpandEnter(reducedMotion),
            exit = forgeCollapseExit(reducedMotion),
          ) {
            admin.syncBannerMessage?.let { msg ->
              Column {
                Spacer(modifier = Modifier.height(10.dp))
                RolloutStatusBanner(message = msg, hint = null, isError = false)
              }
            }
          }
          AnimatedVisibility(
            visible = admin.syncErrorMessage != null,
            enter = forgeExpandEnter(reducedMotion),
            exit = forgeCollapseExit(reducedMotion),
          ) {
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                stagedList.forEach { m ->
                  ForgeFilterChip(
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
            LiquidGlassSurface(
              shape = ForgeShapeTokens.Medium,
              cornerRadius = ForgeCornerRadius.Medium,
              glowColor = schemaColor,
              accentHighlighted = !schemaValidation.isValid,
              contentPadding = 12.dp,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                      when {
                        schemaValidation.isValid && !hasDeltaWithoutFullFallback && admin.hasSavedToken ->
                          "Ready to Publish"
                        !schemaValidation.isValid ->
                          "Action Needed (${schemaValidation.errors.size})"
                        hasDeltaWithoutFullFallback -> "Fallback Missing"
                        else -> "Read-Only (Token Required)"
                      },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (publishBlockerReason == null) StatusEmerald else StatusAmber,
                    maxLines = 2,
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
                ForgeOutlinedButton(
                  onClick = { onFormatStagedJson(activeManifest.path) },
                  contentPadding = PaddingValues(horizontal = 10.dp),
                  modifier = Modifier.weight(1f).testTag("format_staged_json_button"),
                ) {
                  Text("Format JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                ForgeOutlinedButton(
                  onClick = { onDiscardStagedJson(activeManifest.path) },
                  enabled = activeManifest.hasUnsavedChanges,
                  contentPadding = PaddingValues(horizontal = 10.dp),
                  modifier = Modifier.weight(1f).testTag("discard_staged_json_button"),
                ) {
                  Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Discard Changes", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
              Spacer(modifier = Modifier.height(8.dp))
              ForgeTextField(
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
            val dryRunDiff =
              remember(activeManifest.path, activeManifest.originalReleases, activeManifest.releases) {
                com.example.domain.ManifestSyncMerger.computeDiffPreview(
                  path = activeManifest.path,
                  beforeReleases = activeManifest.originalReleases,
                  afterReleases = activeManifest.releases,
                )
              }
            val leakCheck =
              remember(activeManifest.editableJson) {
                com.example.data.security.SecretAndPathLeakGuard.scanAndSanitize(
                  input = activeManifest.editableJson,
                  redactInternalPaths = false,
                  redactRepoUrls = false,
                )
              }
            Surface(
              shape = ForgeShapeTokens.Small,
              color = (if (leakCheck.isClean) StatusEmerald else StatusAmber).copy(alpha = 0.09f),
              border =
                BorderStroke(
                  1.dp,
                  (if (leakCheck.isClean) StatusEmerald else StatusAmber).copy(alpha = 0.35f),
                ),
              modifier = Modifier.fillMaxWidth().testTag("dry_run_diff_preview_card"),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Text(
                  text = "Dry-Run Diff Preview: ${dryRunDiff.formatOneLine()}",
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text =
                    if (leakCheck.isClean) "Secret check: Clean (no tokens, API keys, or emails found)."
                    else "Secret check warning: ${leakCheck.summaryLine}",
                  style = MaterialTheme.typography.bodySmall,
                  color = if (leakCheck.isClean) StatusEmerald else StatusAmber,
                )
              }
            }

            Spacer(modifier = Modifier.height(10.dp))
            ForgeTextField(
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
                ForgeOutlinedButton(
                  onClick = { onRefreshSha(activeManifest.path) },
                  enabled = !admin.isSyncingGitHub,
                  contentPadding = PaddingValues(horizontal = 10.dp),
                  modifier = Modifier.weight(1f).testTag("refresh_sha_button"),
                ) {
                  Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Refresh SHA", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
              val commitInteraction = remember { MutableInteractionSource() }
              val canCommit = !admin.isSyncingGitHub && publishBlockerReason == null
              ForgeButton(
                onClick = { onCommitManifest(activeManifest.path) },
                enabled = canCommit,
                interactionSource = commitInteraction,
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.weight(1f).testTag("commit_manifest_button"),
              ) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = if (!admin.hasSavedToken) "Read-Only" else "Commit to GitHub",
                  maxLines = 1,
                  softWrap = false,
                )
              }
            }
            if (publishBlockerReason != null) {
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = "Blocked: $publishBlockerReason",
                style = MaterialTheme.typography.bodySmall,
                color = StatusAmber,
                modifier = Modifier.testTag("commit_blocker_reason"),
              )
            }
          }
        }
      }
    }

    // 4. Emergency Kill-Switch & Live Release Controls
    item {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "4. Rollout Controls & Emergency Stop",
          subtitle = "Expand waves, pause/rollback builds, or stop User Portal downloads immediately",
          accentColor = StatusCoral,
        ) {
          ForgeTextField(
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
            ForgeButton(
              onClick = onPromoteAllWaves,
              enabled = publishBlockerReason == null && !admin.isSyncingGitHub,
              glowColor = StatusEmerald,
              modifier = Modifier.fillMaxWidth().testTag("promote_all_waves_button"),
            ) {
              Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Expand All Waves", maxLines = 2)
            }

            Spacer(modifier = Modifier.height(8.dp))
            ForgeButton(
              onClick = { onActivateKillSwitchAllActive(globalHaltReason) },
              glowColor = StatusCoral,
              modifier = Modifier.fillMaxWidth().testTag("global_kill_switch_all_button"),
            ) {
              Icon(Icons.Filled.Dangerous, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Stop All Staged", maxLines = 2)
            }

            Spacer(modifier = Modifier.height(10.dp))
            ForgeTextField(
              value = targetBuildHaltInput,
              onValueChange = { targetBuildHaltInput = it },
              label = { Text("Target Build / Incremental to Halt Across GitHub Regions") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.fillMaxWidth().testTag("halt_all_regions_build_input"),
            )
            Spacer(modifier = Modifier.height(6.dp))
            val coralInk = adaptiveSemanticInk(StatusCoral, MaterialTheme.colorScheme.background.red < 0.2f)
            ForgeOutlinedButton(
              onClick = { showHaltAllConfirmDialog = true },
              enabled = !admin.isSyncingGitHub && admin.hasSavedToken && b.device.isNotBlank(),
              glowColor = StatusCoral,
              modifier = Modifier.fillMaxWidth().testTag("halt_build_all_regions_button"),
            ) {
              Icon(Icons.Filled.Dangerous, contentDescription = null, tint = coralInk, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Halt Across All Regions (${admin.regions.count { it.isActive }})",
                color = coralInk,
                maxLines = 2,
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                ForgeFilterChip(
                  selected = admin.filters.channelFilter == null,
                  onClick = { onUpdateFilters { it.copy(channelFilter = null) } },
                  label = { Text("All Stages") },
                )
                ReleaseChannel.ADMIN_CHANNELS.forEach { ch ->
                  ForgeFilterChip(
                    selected = admin.filters.channelFilter == ch,
                    onClick = { onUpdateFilters { it.copy(channelFilter = ch) } },
                    label = { Text(ch.label) },
                    modifier = Modifier.testTag("rollout_filter_channel_${ch.wireValue}"),
                  )
                }
              }
              Spacer(modifier = Modifier.height(6.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                ForgeFilterChip(
                  selected = admin.filters.statusFilter == null,
                  onClick = { onUpdateFilters { it.copy(statusFilter = null) } },
                  label = { Text("All Statuses") },
                )
                ReleaseStatus.entries.forEach { st ->
                  ForgeFilterChip(
                    selected = admin.filters.statusFilter == st,
                    onClick = { onUpdateFilters { it.copy(statusFilter = st) } },
                    label = { Text(st.label) },
                  )
                }
              }
              Spacer(modifier = Modifier.height(8.dp))
              ForgeTextField(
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

    itemsIndexed(filteredReleases, key = { index, (path, rel) -> "roll-$index-$path-${rel.releaseId}" }) { _, (path, rel) ->
      val isHalted = rel.halted || rel.status == ReleaseStatus.HALTED
      LiquidGlassSurface(
        shape = ForgeShapeTokens.Medium,
        cornerRadius = ForgeCornerRadius.Medium,
        glowColor = if (isHalted) StatusCoral else MaterialTheme.colorScheme.primary,
        accentHighlighted = isHalted,
        contentPadding = 16.dp,
        modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth(),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
              if (admin.stagedManifests[path]?.hasUnsavedChanges == true) {
                StatusBadge("UNPUBLISHED", StatusAmber)
              }
            }
            Row {
              ForgeIconButton(
                onClick = { onCloneRelease(rel) },
                modifier = Modifier.testTag("clone_rel_${rel.releaseId}"),
              ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Clone ${rel.releaseId}")
              }
              ForgeIconButton(onClick = { onEditRelease(rel) }) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit ${rel.releaseId}")
              }
              ForgeIconButton(
                onClick = { onDeleteRelease(path, rel.releaseId) },
                glowColor = StatusCoral,
              ) {
                Icon(
                  Icons.Filled.Delete,
                  contentDescription = "Delete ${rel.releaseId}",
                  tint = adaptiveSemanticInk(StatusCoral, MaterialTheme.colorScheme.background.red < 0.2f),
                )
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
          val isDarkThemeItem = MaterialTheme.colorScheme.background.red < 0.2f
          if (isHalted && rel.haltReason.isNotBlank()) {
            Text(
              text = "Halt Reason: ${rel.haltReason}",
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
              color = adaptiveSemanticInk(StatusCoral, isDarkThemeItem),
            )
          }
          val pipelineState =
            remember(rel) {
              com.example.domain.PromotionPipelineEngine.resolveEffectiveState(rel)
            }
          val promoteLabel =
            if (pipelineState.isPipelineActive && pipelineState.nextStep != null) {
              val next = pipelineState.nextStep.step
              "Promote -> ${next.channel.label} ${next.slab.endPercent}%"
            } else {
              "Expand -> ${rel.rolloutSlab.nextPromotedSlab().formattedWindow()}"
            }
          PromotionPipelineStatusStrip(
            release = rel,
            allReleasesInManifest = admin.stagedManifests[path]?.releases.orEmpty(),
          )
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeButton(
              onClick = { onPromoteSlab(path, rel.releaseId) },
              enabled =
                publishBlockerReason == null &&
                  !admin.isSyncingGitHub &&
                  (!pipelineState.isPipelineActive || pipelineState.nextStep != null),
              glowColor = StatusEmerald,
              contentPadding = PaddingValues(horizontal = 12.dp),
              modifier = Modifier.testTag("promote_slab_${rel.releaseId}"),
            ) {
              Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(promoteLabel, maxLines = 1, softWrap = false)
            }
            val switchColor = if (isHalted) StatusEmerald else StatusCoral
            ForgeButton(
              onClick = { onToggleKillSwitch(path, rel.releaseId, globalHaltReason) },
              glowColor = switchColor,
              contentPadding = PaddingValues(horizontal = 12.dp),
              modifier = Modifier.testTag("kill_switch_${rel.releaseId}"),
            ) {
              Icon(
                imageVector = if (isHalted) Icons.Filled.CheckCircle else Icons.Filled.Dangerous,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (isHalted) "Resume" else "Stop", maxLines = 1)
            }
            ForgeOutlinedButton(
              onClick = { onSetReleaseStatus(path, rel.releaseId, ReleaseStatus.PAUSED) },
              glowColor = StatusAmber,
              contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
              Text("Pause", color = adaptiveSemanticInk(StatusAmber, isDarkThemeItem), maxLines = 1)
            }
            ForgeOutlinedButton(
              onClick = { onSetReleaseStatus(path, rel.releaseId, ReleaseStatus.ROLLED_BACK) },
              glowColor = StatusCoral,
              contentPadding = PaddingValues(horizontal = 12.dp),
              modifier = Modifier.testTag("rollback_${rel.releaseId}"),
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
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        CollapsibleSection(
          title = "5. Test Phone Check",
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
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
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

    // 7. Rollout Wave Planner & Template Cloning
    item {
      val stagedPairs =
        remember(admin.stagedManifests) {
          admin.stagedManifests.entries.flatMap { (path, manifest) ->
            manifest.releases.map { rel -> path to rel }
          }
        }
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        RolloutWavePlannerCard(
          stagedEntries = stagedPairs,
          onApplySlabPreset = onApplySlabPreset,
          onPromoteSlab = onPromoteSlab,
          onPromoteAllWaves = onPromoteAllWaves,
          onCloneRelease = onCloneRelease,
        )
      }
    }
  }

  if (showHaltAllConfirmDialog) {
    val activeRegionCount = admin.regions.count { it.isActive }
    val targetBuildLabel = targetBuildHaltInput.trim().ifBlank { "ALL active builds" }
    ForgeGlassAlertDialog(
      onDismissRequest = { showHaltAllConfirmDialog = false },
      title = "Halt Build Across All Regions?",
      message =
        "This will fetch all $activeRegionCount active regional manifests for '${b.device}', set matching releases ($targetBuildLabel) to HALTED with reason '$globalHaltReason', and commit them atomically to GitHub.",
      confirmLabel = "Halt & Commit",
      onConfirm = {
        showHaltAllConfirmDialog = false
        onHaltBuildAllRegions(targetBuildHaltInput, globalHaltReason)
      },
      accentColor = StatusCoral,
      confirmTestTag = "confirm_halt_all_regions_button",
    )
  }
}

@Composable
private fun DiffJsonPane(
  title: String,
  jsonText: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  LiquidGlassSurface(
    shape = ForgeShapeTokens.Small,
    cornerRadius = ForgeCornerRadius.Small,
    glowColor = accent,
    contentPadding = 12.dp,
    modifier = modifier,
  ) {
    Column {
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
  ForgeGlassBanner(accentColor = color) {
    Row(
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
