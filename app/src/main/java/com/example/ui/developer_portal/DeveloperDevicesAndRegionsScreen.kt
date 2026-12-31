package com.example.ui.developer_portal

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BootloaderRequirement
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.UpgradePolicyTier
import com.example.domain.RegionalRomSchedulePlanner
import com.example.domain.RomSeason
import com.example.domain.ScheduleQueryFilter
import com.example.ui.DeveloperSection
import com.example.ui.NextOsUiState
import com.example.ui.RegionBatchOverride
import com.example.ui.ReleaseBuilderState
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeGlassAlertDialog
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeSwitch
import com.example.ui.components.ForgeTextButton
import com.example.ui.components.ForgeTextField
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.NextStepActionBar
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
import com.example.ui.theme.forgeItemMotion

private enum class DevicesViewMode(val label: String, val tag: String) {
  SCHEDULE("Schedule", "devices_tab_schedule"),
  DEVICES("Devices", "devices_tab_devices"),
  REGIONS("Regions", "devices_tab_regions"),
  FILES("Sync & Files", "devices_tab_files"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperDevicesAndRegionsScreen(
  uiState: NextOsUiState,
  onUpsertDevice: (DeviceRegistryEntry) -> Unit,
  onRemoveDevice: (String) -> Unit,
  onPermanentlyDeleteDevice: (String, Boolean) -> Unit = { code, _ -> onRemoveDevice(code) },
  onPermanentlyDeleteManifest: (String) -> Unit = {},
  onRestoreTombstone: (String) -> Unit = {},
  onUpsertRegion: (RegionRegistryEntry) -> Unit,
  onToggleRegionActive: (String) -> Unit,
  onRemoveRegion: (String) -> Unit,
  onPullRegistry: () -> Unit,
  onPushRegistry: () -> Unit,
  onSelectBuilderDevice: (String) -> Unit = {},
  onUpdateBuilder: ((ReleaseBuilderState) -> ReleaseBuilderState) -> Unit,
  onToggleBuilderRegion: (String) -> Unit,
  onSelectAllActiveRegions: () -> Unit,
  onClearRegions: () -> Unit,
  onUpdateRegionOverride: (String, (RegionBatchOverride) -> RegionBatchOverride) -> Unit,
  onBulkCloneStage: (DeveloperSection) -> Unit,
  onScanRepoTree: () -> Unit = {},
  onSyncUnlistedDevices: () -> Unit = {},
  onPullDiscoveredDevice: (String) -> Unit = {},
  onNavigateSection: (DeveloperSection) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val admin = uiState.admin
  val config = uiState.gitHubConfig
  val b = admin.builder
  val reducedMotion = LocalPrefersReducedMotion.current
  val isConnected =
    admin.connectionStatus?.ok == true || (config.isValidRepoConfig() && admin.hasSavedToken)

  var activeView by remember { mutableStateOf(DevicesViewMode.SCHEDULE) }
  var scheduleFilter by remember { mutableStateOf(ScheduleQueryFilter()) }
  var isDeviceFormExpanded by remember { mutableStateOf(admin.devices.isEmpty()) }
  var isEditingDevice by remember { mutableStateOf(false) }
  var showOnboardingWizard by remember { mutableStateOf(admin.devices.isEmpty() || admin.regions.isEmpty()) }

  val scheduleReport =
    remember(admin.devices, admin.regions, admin.stagedManifests, admin.trackControls, scheduleFilter.season) {
      RegionalRomSchedulePlanner.buildReport(
        devices = admin.devices,
        regions = admin.regions,
        manifests = admin.stagedManifests.values,
        season = scheduleFilter.season,
        trackControls = admin.trackControls,
      )
    }
  val filteredSummaries =
    remember(scheduleReport, scheduleFilter) {
      scheduleReport.filterSummaries(scheduleFilter)
    }
  val filteredActionQueue =
    remember(scheduleReport, scheduleFilter) {
      scheduleReport.filterActionQueue(scheduleFilter)
    }
  val summaryByCodename =
    remember(scheduleReport) {
      scheduleReport.deviceSummaries.associateBy { it.device.codename.lowercase() }
    }

  var devCodename by remember { mutableStateOf("") }
  var devName by remember { mutableStateOf("") }
  var devAliasesInput by remember { mutableStateOf("") }
  var devSoc by remember { mutableStateOf("Snapdragon 7s Gen 3") }
  var devPartition by remember { mutableStateOf("A/B Virtual") }
  var devDynamic by remember { mutableStateOf(true) }
  var devBuildTags by remember { mutableStateOf("release-keys") }
  var devProps by remember { mutableStateOf("") }
  var devFallbackFull by remember { mutableStateOf(true) }
  var devDefaultCarrierSku by remember { mutableStateOf("") }
  var devDefaultHwRev by remember { mutableStateOf("") }
  var devDefaultNvId by remember { mutableStateOf("") }
  var devDefaultBootloader by remember { mutableStateOf(BootloaderRequirement.ANY) }
  var devPolicyTier by remember { mutableStateOf(UpgradePolicyTier.MONTHLY_30) }
  var devCadenceDays by remember { mutableStateOf("30") }
  var devMajorOsCount by remember { mutableStateOf("3") }
  var devSecurityYears by remember { mutableStateOf("4") }
  var devEolDate by remember { mutableStateOf("") }
  var devSoakDays by remember { mutableStateOf("2") }
  var devCbLeadDays by remember { mutableStateOf("21") }
  var devEaLeadDays by remember { mutableStateOf("10") }
  var devPrepLeadDays by remember { mutableStateOf("14") }

  var regCode by remember { mutableStateOf("") }
  var regCarrier by remember { mutableStateOf("Open Market") }
  var regNotes by remember { mutableStateOf("") }
  var regPropOverrides by remember { mutableStateOf("") }
  var regOffsetDays by remember { mutableStateOf("0") }
  var regRequiresCert by remember { mutableStateOf(false) }
  var regCertBufferDays by remember { mutableStateOf("0") }
  var isRegionFormExpanded by remember { mutableStateOf(admin.regions.isEmpty()) }
  var isEditingRegion by remember { mutableStateOf(false) }
  var pendingDeleteDevice by remember { mutableStateOf<String?>(null) }
  var pendingDeleteManifest by remember { mutableStateOf<String?>(null) }

  pendingDeleteDevice?.let { codename ->
    ForgeGlassAlertDialog(
      onDismissRequest = { pendingDeleteDevice = null },
      title = "Permanently Delete '$codename'?",
      message =
        "This removes '$codename' from active devices, records a persistent tombstone so refreshes will not bring it back, and deletes matching manifest files when connected. You can review or restore it later under Deleted / Restore.",
      confirmLabel = "Delete Permanently",
      onConfirm = {
        pendingDeleteDevice = null
        onPermanentlyDeleteDevice(codename, true)
      },
      dismissLabel = "Cancel",
      accentColor = StatusCoral,
      confirmTestTag = "confirm_permanent_delete_device_button",
    )
  }

  pendingDeleteManifest?.let { path ->
    ForgeGlassAlertDialog(
      onDismissRequest = { pendingDeleteManifest = null },
      title = "Permanently Delete File?",
      message =
        "Delete '$path' locally and remotely (if connected) and store a tombstone so background refreshes do not resurrect it.",
      confirmLabel = "Delete Permanently",
      onConfirm = {
        pendingDeleteManifest = null
        onPermanentlyDeleteManifest(path)
      },
      dismissLabel = "Cancel",
      accentColor = StatusCoral,
      confirmTestTag = "confirm_permanent_delete_manifest_button",
    )
  }

  fun resetDeviceForm() {
    isEditingDevice = false
    devCodename = ""
    devName = ""
    devAliasesInput = ""
    devSoc = "Snapdragon 7s Gen 3"
    devPartition = "A/B Virtual"
    devDynamic = true
    devBuildTags = "release-keys"
    devProps = ""
    devFallbackFull = true
    devDefaultCarrierSku = ""
    devDefaultHwRev = ""
    devDefaultNvId = ""
    devDefaultBootloader = BootloaderRequirement.ANY
    devPolicyTier = UpgradePolicyTier.MONTHLY_30
    devCadenceDays = "30"
    devMajorOsCount = "3"
    devSecurityYears = "4"
    devEolDate = ""
    devSoakDays = "2"
    devCbLeadDays = "21"
    devEaLeadDays = "10"
    devPrepLeadDays = "14"
  }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item(key = "devices_banner") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        WorkflowStepBanner(
          currentSection = DeveloperSection.DEVICES,
          isConnected = isConnected,
          hasDevicesAndRegions = admin.devices.isNotEmpty() && admin.regions.isNotEmpty(),
          hasStagedManifests = admin.stagedManifests.isNotEmpty(),
          onSelectSection = onNavigateSection,
        )
      }
    }

    item(key = "devices_view_switcher") {
      Row(
        modifier =
          forgeItemMotion(reducedMotion)
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        DevicesViewMode.entries.forEach { mode ->
          val countSuffix =
            when (mode) {
              DevicesViewMode.DEVICES -> " (${admin.devices.size})"
              DevicesViewMode.REGIONS -> " (${admin.regions.size})"
              DevicesViewMode.FILES -> " (${admin.stagedManifests.size})"
              DevicesViewMode.SCHEDULE -> ""
            }
          ForgeFilterChip(
            selected = activeView == mode,
            onClick = { activeView = mode },
            label = {
              Text(
                text = "${mode.label}$countSuffix",
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                softWrap = false,
              )
            },
            modifier = Modifier.testTag(mode.tag),
          )
        }
      }
    }

    if (activeView == DevicesViewMode.SCHEDULE) {
      item(key = "devices_schedule_graph") {
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          FleetStatusGraphCard(
            report = scheduleReport,
            selectedSeason = scheduleFilter.season,
            onSelectSeason = { scheduleFilter = scheduleFilter.copy(season = it) },
          )
        }
      }

      item(key = "devices_schedule_filter") {
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          ScheduleQueryFilterBar(
            filter = scheduleFilter,
            availableRegions = admin.regions.map { it.code },
            onUpdateFilter = { scheduleFilter = it },
          )
        }
      }

      item(key = "devices_schedule_region_breakdown") {
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          FleetRegionBreakdownCard(
            report = scheduleReport,
            onSelectRegion = { code ->
              scheduleFilter =
                scheduleFilter.copy(
                  regionCode = if (scheduleFilter.regionCode.equals(code, ignoreCase = true)) null else code
                )
            },
          )
        }
      }

      item(key = "devices_schedule_funnel") {
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          ChannelFunnelCard(stages = scheduleReport.channelFunnel)
        }
      }

      item(key = "devices_schedule_matrix") {
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          DeviceRegionMatrixCard(
            summaries = filteredSummaries,
            onPlanBuild = { devCode, regionCode ->
              onSelectBuilderDevice(devCode)
              if (regionCode !in b.selectedRegions) onToggleBuilderRegion(regionCode)
              onNavigateSection(DeveloperSection.AUTHORING)
            },
            onOpenRollout = { devCode ->
              onSelectBuilderDevice(devCode)
              onNavigateSection(DeveloperSection.ROLLOUT)
            },
            onOpenBetaGate = { onNavigateSection(DeveloperSection.HEALTH) },
          )
        }
      }

      item(key = "devices_schedule_queue") {
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          WeeklyReleaseQueueCard(
            items = filteredActionQueue,
            totalUnfilteredCount = scheduleReport.actionQueue.size,
            onPlanBuild = { devCode, regionCode ->
              onSelectBuilderDevice(devCode)
              if (regionCode !in b.selectedRegions) onToggleBuilderRegion(regionCode)
              onNavigateSection(DeveloperSection.AUTHORING)
            },
            onOpenRollout = { devCode ->
              onSelectBuilderDevice(devCode)
              onNavigateSection(DeveloperSection.ROLLOUT)
            },
            onOpenBetaGate = { onNavigateSection(DeveloperSection.HEALTH) },
          )
        }
      }

      if (filteredSummaries.isEmpty()) {
        item(key = "devices_schedule_empty") {
          Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
            EmptyStatePanel(
              icon = Icons.Filled.Devices,
              title = if (scheduleReport.deviceSummaries.isEmpty()) "No Models Tracked Yet" else "No Matching Schedules",
              message =
                if (scheduleReport.deviceSummaries.isEmpty()) {
                  "Add your device models and regions to see regional ROM graphs, upgrade policies, Beta/EA windows, and next build deadlines."
                } else {
                  "No device or region matched your active filter. Reset filters to view the full fleet."
                },
              actionLabel = if (scheduleReport.deviceSummaries.isEmpty()) "Add Device Model" else "Reset Filters",
              onAction = {
                if (scheduleReport.deviceSummaries.isEmpty()) {
                  activeView = DevicesViewMode.DEVICES
                  isDeviceFormExpanded = true
                } else {
                  scheduleFilter = ScheduleQueryFilter(season = scheduleFilter.season)
                }
              },
            )
          }
        }
      } else {
        itemsIndexed(
          items = filteredSummaries,
          key = { index, s -> "sched-$index-${s.device.codename}" },
        ) { _, summary ->
          Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
            DeviceScheduleOverviewCard(
              summary = summary,
              onPlanBuild = { devCode, regionCode ->
                onSelectBuilderDevice(devCode)
                if (!regionCode.isNullOrBlank() && regionCode !in b.selectedRegions) {
                  onToggleBuilderRegion(regionCode)
                }
                onNavigateSection(DeveloperSection.AUTHORING)
              },
              onOpenRollout = { devCode ->
                onSelectBuilderDevice(devCode)
                onNavigateSection(DeveloperSection.ROLLOUT)
              },
            )
          }
        }
      }
    }

    if (activeView == DevicesViewMode.DEVICES) {
      item(key = "devices_onboarding_wizard") {
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          if (showOnboardingWizard) {
            DeviceOnboardingWizardCard(
              existingDeviceCount = admin.devices.size,
              existingRegionCount = admin.regions.size,
              isSyncing = admin.isSyncingGitHub,
              onSaveDevice = onUpsertDevice,
              onSaveRegion = onUpsertRegion,
              onSelectBuilderDevice = onSelectBuilderDevice,
              onSelectBuilderRegion = { regCodeToAdd ->
                if (regCodeToAdd !in b.selectedRegions) onToggleBuilderRegion(regCodeToAdd)
              },
              onPushRegistry = onPushRegistry,
              onNavigateSection = onNavigateSection,
              onDismiss = { showOnboardingWizard = false },
            )
          } else {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.End,
            ) {
              ForgeOutlinedButton(
                onClick = { showOnboardingWizard = true },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("open_onboarding_wizard_button"),
              ) {
                Icon(Icons.Filled.Devices, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Onboarding Wizard", maxLines = 1, softWrap = false)
              }
            }
          }
        }
      }
    }

    // 1. GitHub registry.json Sync & Tree Drift Discovery
    if (activeView == DevicesViewMode.FILES) {
    item(key = "devices_registry_sync") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "1. Sync Device & Region Catalog",
          subtitle = "Pull or push ${config.registryPath()} and scan repository folders for drift",
          trailing = {
            StatusBadge(
              text = if (admin.registryRemoteSha != null) "Synced" else "Local",
              color = if (admin.registryRemoteSha != null) StatusEmerald else MaterialTheme.colorScheme.primary,
            )
          },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            ForgeOutlinedButton(
              onClick = onPullRegistry,
              enabled = !admin.isSyncingGitHub,
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(1f).testTag("pull_registry_button"),
            ) {
              Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Pull Registry", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            ForgeButton(
              onClick = onPushRegistry,
              enabled = !admin.isSyncingGitHub,
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(1f).testTag("push_registry_button"),
            ) {
              Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Push Registry", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          ForgeOutlinedButton(
            onClick = onScanRepoTree,
            enabled = !admin.isScanningTree && !admin.isSyncingGitHub,
            modifier = Modifier.fillMaxWidth().testTag("scan_repo_tree_button"),
          ) {
            if (admin.isScanningTree) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Scanning Repository Tree...")
            } else {
              Icon(Icons.Filled.TravelExplore, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Scan Repository (${config.dataRoot}/)", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          admin.treeScanResult?.let { scan ->
            Spacer(modifier = Modifier.height(10.dp))
            val hasDrift = scan.unlistedDevices.isNotEmpty() || scan.orphanManifests.isNotEmpty()
            val scanColor = if (hasDrift) StatusAmber else StatusEmerald
            LiquidGlassSurface(
              shape = ForgeShapeTokens.Medium,
              cornerRadius = ForgeCornerRadius.Medium,
              glowColor = scanColor,
              accentHighlighted = true,
              contentPadding = 12.dp,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                  text =
                    "Branch '${scan.scannedBranch}': ${scan.totalManifestFiles} manifest(s) across ${scan.discoveredDevices.size} device folder(s)",
                  style = MaterialTheme.typography.labelLarge,
                )
                if (scan.unlistedDevices.isNotEmpty()) {
                  Text(
                    text = "Unlisted devices missing from registry: ${scan.unlistedDevices.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusAmber,
                  )
                  ForgeButton(
                    onClick = onSyncUnlistedDevices,
                    glowColor = StatusAmber,
                    modifier = Modifier.fillMaxWidth().testTag("sync_unlisted_devices_button"),
                  ) {
                    Text("Add All Unlisted to Registry (${scan.unlistedDevices.size})")
                  }
                }
                if (scan.orphanManifests.isNotEmpty()) {
                  Text(
                    text = "Orphan manifests: ${scan.orphanManifests.take(5).joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = StatusAmber,
                  )
                }
                if (scan.discoveredDevices.isNotEmpty()) {
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    scan.discoveredDevices.forEach { dev ->
                      val regions = scan.deviceRegionsMap[dev].orEmpty()
                      ForgeOutlinedButton(
                        onClick = { onPullDiscoveredDevice(dev) },
                        glowColor = scanColor,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.testTag("pull_discovered_$dev"),
                      ) {
                        Text("Pull $dev (${regions.size})")
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
    }

    // 2. Device Profiles (with Aliases & Default OEM Rules)
    if (activeView == DevicesViewMode.DEVICES) {
    item(key = "devices_profile_form") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "2. Device Profiles (${admin.devices.size})",
          subtitle = "Hardware codenames, build aliases, partition specs, and default OEM targeting rules",
        ) {
          CollapsibleSection(
            title = if (isEditingDevice && devCodename.isNotBlank()) "Editing: $devCodename" else "Add or Edit Device Profile",
            subtitle = "Codename, aliases, SoC, partition flags & default OEM rules",
            badgeText = if (isEditingDevice) "EDITING" else null,
            badgeColor = StatusAmber,
            initiallyExpanded = admin.devices.isEmpty(),
            expandedOverride = isDeviceFormExpanded,
            onExpandedChange = { isDeviceFormExpanded = it },
            testTag = "toggle_device_form",
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              ForgeTextField(
                value = devCodename,
                onValueChange = { devCodename = it },
                label = { Text("Codename") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                modifier = Modifier.weight(1f).testTag("registry_device_codename"),
              )
              ForgeTextField(
                value = devName,
                onValueChange = { devName = it },
                label = { Text("Marketing Name") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("registry_device_name"),
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            ForgeTextField(
              value = devAliasesInput,
              onValueChange = { devAliasesInput = it },
              label = { Text("Device Aliases (comma-separated, e.g. OP5D0BL1, CPH2653)") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.fillMaxWidth().testTag("registry_device_aliases"),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              ForgeTextField(
                value = devSoc,
                onValueChange = { devSoc = it },
                label = { Text("SoC") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              ForgeTextField(
                value = devPartition,
                onValueChange = { devPartition = it },
                label = { Text("Partition Scheme") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
            }
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              listOf("A/B Virtual", "A-only").forEach { scheme ->
                ForgeFilterChip(
                  selected = devPartition.equals(scheme, ignoreCase = true),
                  onClick = { devPartition = scheme },
                  label = { Text(scheme) },
                )
              }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              ForgeTextField(
                value = devBuildTags,
                onValueChange = { devBuildTags = it },
                label = { Text("Build Tags") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              ForgeTextField(
                value = devProps,
                onValueChange = { devProps = it },
                label = { Text("Default ROM Props") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            CollapsibleSection(
              title = "Default OEM Rules (Pre-filled in Authoring)",
              subtitle = "Optional carrier SKU, HW revision, NV ID & bootloader policy",
              initiallyExpanded = false,
              testTag = "device_default_oem_toggle",
            ) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ForgeTextField(
                  value = devDefaultCarrierSku,
                  onValueChange = { devDefaultCarrierSku = it },
                  label = { Text("Default Carrier SKU") },
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("registry_device_default_sku"),
                )
                ForgeTextField(
                  value = devDefaultHwRev,
                  onValueChange = { devDefaultHwRev = it },
                  label = { Text("Default HW Rev") },
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("registry_device_default_hw"),
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              ForgeTextField(
                value = devDefaultNvId,
                onValueChange = { devDefaultNvId = it },
                label = { Text("Default Modem / NV ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("registry_device_default_nvid"),
              )
              Spacer(modifier = Modifier.height(8.dp))
              Text("Default Bootloader Requirement", style = MaterialTheme.typography.labelLarge)
              Spacer(modifier = Modifier.height(4.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                BootloaderRequirement.entries.forEach { req ->
                  ForgeFilterChip(
                    selected = devDefaultBootloader == req,
                    onClick = { devDefaultBootloader = req },
                    label = { Text(req.label) },
                  )
                }
              }
            }
            Spacer(modifier = Modifier.height(8.dp))
            CollapsibleSection(
              title = "Upgrade Policy & Release Timing",
              subtitle = "Cadence tier, OS/security promise, EOL date, soak & Beta/EA lead days",
              badgeText = devPolicyTier.label,
              initiallyExpanded = false,
              testTag = "device_upgrade_policy_toggle",
            ) {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                UpgradePolicyTier.entries.forEach { tier ->
                  ForgeFilterChip(
                    selected = devPolicyTier == tier,
                    onClick = {
                      devPolicyTier = tier
                      if (tier != UpgradePolicyTier.CUSTOM) {
                        devCadenceDays = tier.defaultCadenceDays.toString()
                        devSoakDays = tier.defaultSoakDays.toString()
                      }
                    },
                    label = { Text(tier.label, maxLines = 1, softWrap = false) },
                  )
                }
              }
              Spacer(modifier = Modifier.height(8.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ForgeTextField(
                  value = devCadenceDays,
                  onValueChange = { devCadenceDays = it.filter(Char::isDigit) },
                  label = { Text("Cadence (days)") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  modifier = Modifier.weight(1f).testTag("policy_cadence_days_input"),
                )
                ForgeTextField(
                  value = devSoakDays,
                  onValueChange = { devSoakDays = it.filter(Char::isDigit) },
                  label = { Text("Soak / wave (d)") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  modifier = Modifier.weight(1f).testTag("policy_soak_days_input"),
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ForgeTextField(
                  value = devMajorOsCount,
                  onValueChange = { devMajorOsCount = it.filter(Char::isDigit) },
                  label = { Text("Major OS upgrades") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  modifier = Modifier.weight(1f),
                )
                ForgeTextField(
                  value = devSecurityYears,
                  onValueChange = { devSecurityYears = it.filter(Char::isDigit) },
                  label = { Text("Security yrs") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  modifier = Modifier.weight(1f),
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ForgeTextField(
                  value = devCbLeadDays,
                  onValueChange = { devCbLeadDays = it.filter(Char::isDigit) },
                  label = { Text("CB lead (d)") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  modifier = Modifier.weight(1f),
                )
                ForgeTextField(
                  value = devEaLeadDays,
                  onValueChange = { devEaLeadDays = it.filter(Char::isDigit) },
                  label = { Text("EA lead (d)") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  modifier = Modifier.weight(1f),
                )
                ForgeTextField(
                  value = devPrepLeadDays,
                  onValueChange = { devPrepLeadDays = it.filter(Char::isDigit) },
                  label = { Text("Prep (d)") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  modifier = Modifier.weight(1f),
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              ForgeTextField(
                value = devEolDate,
                onValueChange = { devEolDate = it },
                label = { Text("End-of-Support Date (optional, yyyy-MM-dd)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                modifier = Modifier.fillMaxWidth().testTag("policy_eol_date_input"),
              )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("Dynamic Partitions Support", style = MaterialTheme.typography.bodySmall)
              ForgeSwitch(checked = devDynamic, onCheckedChange = { devDynamic = it })
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("Allow Full ROM (*) Fallback", style = MaterialTheme.typography.bodySmall)
              ForgeSwitch(checked = devFallbackFull, onCheckedChange = { devFallbackFull = it })
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (isEditingDevice) {
                ForgeOutlinedButton(
                  onClick = {
                    resetDeviceForm()
                    isDeviceFormExpanded = false
                  },
                  glowColor = StatusCoral,
                  modifier = Modifier.weight(0.9f).testTag("cancel_edit_device_button"),
                ) {
                  Text("Cancel Edit", maxLines = 1)
                }
              }
              ForgeButton(
                onClick = {
                  if (devCodename.isNotBlank()) {
                    val parsedAliases =
                      devAliasesInput
                        .split(',')
                        .map { it.trim() }
                        .filter { it.isNotBlank() && !it.equals(devCodename.trim(), ignoreCase = true) }
                        .distinct()
                    onUpsertDevice(
                      DeviceRegistryEntry(
                        codename = devCodename.trim().lowercase(),
                        displayName = devName.ifBlank { devCodename.trim() },
                        aliases = parsedAliases,
                        soc = devSoc.trim(),
                        partitionNotes = devPartition.trim(),
                        dynamicPartitions = devDynamic,
                        buildTags = devBuildTags.trim(),
                        defaultRomProps = devProps.trim(),
                        defaultFallbackToFull = devFallbackFull,
                        defaultCarrierSku = devDefaultCarrierSku.trim(),
                        defaultHardwareRevision = devDefaultHwRev.trim(),
                        defaultNvId = devDefaultNvId.trim(),
                        defaultBootloaderStatus = devDefaultBootloader,
                        policyTier = devPolicyTier,
                        cadenceDays = devCadenceDays.toIntOrNull()?.coerceIn(7, 365) ?: devPolicyTier.defaultCadenceDays,
                        majorOsSupportCount = devMajorOsCount.toIntOrNull()?.coerceIn(0, 10) ?: 3,
                        securitySupportYears = devSecurityYears.toIntOrNull()?.coerceIn(0, 10) ?: 4,
                        eolDate = devEolDate.trim(),
                        soakDaysPerWave = devSoakDays.toIntOrNull()?.coerceIn(0, 30) ?: devPolicyTier.defaultSoakDays,
                        closedBetaLeadDays = devCbLeadDays.toIntOrNull()?.coerceIn(0, 90) ?: 21,
                        earlyAccessLeadDays = devEaLeadDays.toIntOrNull()?.coerceIn(0, 60) ?: 10,
                        buildPrepLeadDays = devPrepLeadDays.toIntOrNull()?.coerceIn(0, 90) ?: 14,
                      )
                    )
                    resetDeviceForm()
                    if (isEditingDevice) isDeviceFormExpanded = false
                  }
                },
                modifier = Modifier.weight(1f).testTag("add_device_button"),
              ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save Device Profile", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
          }

          if (admin.devices.isEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            EmptyStatePanel(
              icon = Icons.Filled.Devices,
              title = "No Device Profiles",
              message = "Add a device profile above or pull registry.json from GitHub.",
            )
          }
        }
      }
    }

    itemsIndexed(admin.devices, key = { index, device -> "dev-$index-${device.codename}" }) { _, device ->
      val summary =
        summaryByCodename[device.codename.lowercase()]
          ?: RegionalRomSchedulePlanner.buildReport(
            devices = listOf(device),
            regions = admin.regions,
            manifests = admin.stagedManifests.values,
            season = scheduleFilter.season,
            trackControls = admin.trackControls,
          ).deviceSummaries.first()
      DeviceModelDetailCard(
        summary = summary,
        onEdit = {
          devCodename = device.codename
          devName = device.displayName
          devAliasesInput = device.aliases.joinToString(", ")
          devSoc = device.soc
          devPartition = device.partitionNotes
          devDynamic = device.dynamicPartitions
          devBuildTags = device.buildTags
          devProps = device.defaultRomProps
          devFallbackFull = device.defaultFallbackToFull
          devDefaultCarrierSku = device.defaultCarrierSku
          devDefaultHwRev = device.defaultHardwareRevision
          devDefaultNvId = device.defaultNvId
          devDefaultBootloader = device.defaultBootloaderStatus
          devPolicyTier = device.policyTier
          devCadenceDays = device.cadenceDays.toString()
          devMajorOsCount = device.majorOsSupportCount.toString()
          devSecurityYears = device.securitySupportYears.toString()
          devEolDate = device.eolDate
          devSoakDays = device.soakDaysPerWave.toString()
          devCbLeadDays = device.closedBetaLeadDays.toString()
          devEaLeadDays = device.earlyAccessLeadDays.toString()
          devPrepLeadDays = device.buildPrepLeadDays.toString()
          isEditingDevice = true
          isDeviceFormExpanded = true
        },
        onPlanBuild = {
          onSelectBuilderDevice(device.codename)
          onNavigateSection(DeveloperSection.AUTHORING)
        },
        onDelete = { pendingDeleteDevice = device.codename },
        modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp),
      )
    }
    }

    // 3. Region & SKU Registry
    if (activeView == DevicesViewMode.REGIONS) {
    item(key = "devices_region_form") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "3. Region & Carrier Variants (${admin.regions.size})",
          subtitle = "Manage country/carrier codes, regional notes, and active release feeds",
        ) {
          CollapsibleSection(
            title = if (isEditingRegion) "Edit Region Variant (${regCode.uppercase()})" else "Add Region Variant",
            subtitle = "Add or update region codes such as PK, IN, EU, GLOBAL",
            initiallyExpanded = admin.regions.isEmpty(),
            expandedOverride = isRegionFormExpanded,
            onExpandedChange = { isRegionFormExpanded = it },
            testTag = "toggle_region_form",
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              ForgeTextField(
                value = regCode,
                onValueChange = { regCode = it },
                label = { Text("Region Code (e.g. eea)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                modifier = Modifier.weight(1f).testTag("registry_region_code"),
              )
              ForgeTextField(
                value = regCarrier,
                onValueChange = { regCarrier = it },
                label = { Text("Carrier / SKU Tag") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            ForgeTextField(
              value = regPropOverrides,
              onValueChange = { regPropOverrides = it },
              label = { Text("Regional build.prop Overrides") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            ForgeTextField(
              value = regNotes,
              onValueChange = { regNotes = it },
              label = { Text("Regional Notes") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              ForgeTextField(
                value = regOffsetDays,
                onValueChange = { regOffsetDays = it.filter(Char::isDigit) },
                label = { Text("Release Offset (days)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f).testTag("region_offset_days_input"),
              )
              ForgeTextField(
                value = regCertBufferDays,
                onValueChange = { regCertBufferDays = it.filter(Char::isDigit) },
                label = { Text("Cert Buffer (days)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f).testTag("region_cert_buffer_input"),
              )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("Requires Carrier Certification", style = MaterialTheme.typography.bodySmall)
              ForgeSwitch(checked = regRequiresCert, onCheckedChange = { regRequiresCert = it })
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (isEditingRegion) {
                ForgeOutlinedButton(
                  onClick = {
                    regCode = ""
                    regCarrier = "Open Market"
                    regNotes = ""
                    regPropOverrides = ""
                    regOffsetDays = "0"
                    regRequiresCert = false
                    regCertBufferDays = "0"
                    isEditingRegion = false
                  },
                  modifier = Modifier.weight(1f).testTag("cancel_edit_region_button"),
                ) {
                  Text("Cancel Edit", maxLines = 1)
                }
              }
              ForgeButton(
                onClick = {
                  if (regCode.isNotBlank()) {
                    val existingActive =
                      admin.regions.firstOrNull { it.code.equals(regCode.trim(), ignoreCase = true) }?.isActive ?: true
                    onUpsertRegion(
                      RegionRegistryEntry(
                        code = regCode.trim().lowercase(),
                        carrierTag = regCarrier.ifBlank { regCode.trim().uppercase() },
                        notes = regNotes.trim(),
                        buildPropOverrides = regPropOverrides.trim(),
                        isActive = if (isEditingRegion) existingActive else true,
                        releaseOffsetDays = regOffsetDays.toIntOrNull()?.coerceIn(0, 90) ?: 0,
                        requiresCarrierCert = regRequiresCert,
                        certBufferDays = regCertBufferDays.toIntOrNull()?.coerceIn(0, 60) ?: 0,
                      )
                    )
                    regCode = ""
                    regCarrier = "Open Market"
                    regNotes = ""
                    regPropOverrides = ""
                    regOffsetDays = "0"
                    regRequiresCert = false
                    regCertBufferDays = "0"
                    isEditingRegion = false
                  }
                },
                modifier = Modifier.weight(1f).testTag("add_region_button"),
              ) {
                Icon(
                  if (isEditingRegion) Icons.Filled.Edit else Icons.Filled.Add,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isEditingRegion) "Update Region" else "Save Region Variant", maxLines = 1)
              }
            }
          }
        }
      }
    }

    itemsIndexed(admin.regions, key = { index, region -> "reg-$index-${region.code}" }) { _, region ->
      LiquidGlassSurface(
        modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth(),
        shape = ForgeShapeTokens.Medium,
        cornerRadius = ForgeCornerRadius.Medium,
        glowColor = if (region.isActive) StatusEmerald else StatusAmber,
        contentPadding = 12.dp,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = region.code.uppercase(),
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                modifier = Modifier.align(Alignment.CenterVertically),
              )
              StatusBadge(
                text = if (region.isActive) "Active" else "Maintenance",
                color = if (region.isActive) StatusEmerald else StatusAmber,
              )
              Text(
                text = region.carrierTag,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterVertically),
              )
              if (region.releaseOffsetDays > 0) {
                StatusBadge("+${region.releaseOffsetDays}d offset", MaterialTheme.colorScheme.secondary)
              }
              if (region.requiresCarrierCert) {
                StatusBadge(
                  text = if (region.certBufferDays > 0) "Cert +${region.certBufferDays}d" else "Carrier Cert",
                  color = StatusAmber,
                )
              }
            }
            if (region.buildPropOverrides.isNotBlank()) {
              Text(
                text = region.buildPropOverrides,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          ForgeIconButton(
            onClick = {
              regCode = region.code
              regCarrier = region.carrierTag
              regNotes = region.notes
              regPropOverrides = region.buildPropOverrides
              regOffsetDays = region.releaseOffsetDays.toString()
              regRequiresCert = region.requiresCarrierCert
              regCertBufferDays = region.certBufferDays.toString()
              isEditingRegion = true
              isRegionFormExpanded = true
            },
            modifier = Modifier.testTag("edit_region_${region.code.lowercase()}"),
          ) {
            Icon(
              Icons.Filled.Edit,
              contentDescription = "Edit region ${region.code}",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
          ForgeSwitch(
            checked = region.isActive,
            onCheckedChange = { onToggleRegionActive(region.code) },
            glowColor = StatusEmerald,
          )
          ForgeIconButton(
            onClick = { onRemoveRegion(region.code) },
            glowColor = StatusCoral,
          ) {
            Icon(Icons.Filled.Delete, contentDescription = "Delete region ${region.code}", tint = StatusCoral)
          }
        }
      }
    }

    // 4. Multi-Region Selection & Batch Clone
    item(key = "devices_multi_region") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "4. Target Selection & Multi-Region Clone",
          subtitle = "Select active device & regions for release authoring or batch cloning",
          trailing = {
            StatusBadge("${b.selectedRegions.size} Selected", MaterialTheme.colorScheme.primary)
          },
        ) {
          Text("Target Device", style = MaterialTheme.typography.labelLarge)
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            admin.devices.forEach { dev ->
              ForgeFilterChip(
                selected = b.device.equals(dev.codename, ignoreCase = true),
                onClick = { onSelectBuilderDevice(dev.codename) },
                label = { Text("${dev.displayName} (${dev.codename})") },
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "Target Regions (${admin.regions.size} configured)",
              style = MaterialTheme.typography.labelLarge,
              modifier = Modifier.align(Alignment.CenterVertically),
            )
            Row {
              ForgeTextButton(onClick = onSelectAllActiveRegions) { Text("Select All Active") }
              ForgeTextButton(onClick = onClearRegions) { Text("Clear") }
            }
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            admin.regions.forEach { reg ->
              ForgeFilterChip(
                selected = reg.code in b.selectedRegions,
                onClick = { onToggleBuilderRegion(reg.code) },
                label = {
                  Text(
                    if (reg.isActive) reg.code.uppercase() else "${reg.code.uppercase()} (paused)",
                    style = MaterialTheme.typography.labelMedium,
                  )
                },
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Use custom download URL, size, or SHA-256 per region",
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            ForgeSwitch(
              checked = b.usePerRegionOverrides,
              onCheckedChange = { enabled ->
                onUpdateBuilder { it.copy(usePerRegionOverrides = enabled) }
              },
              modifier = Modifier.testTag("toggle_per_region_overrides"),
            )
          }

          if (b.usePerRegionOverrides && b.selectedRegions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              b.selectedRegions.sorted().forEach { regionCode ->
                val ov = b.regionOverrides[regionCode] ?: RegionBatchOverride(regionCode)
                LiquidGlassSurface(
                  shape = ForgeShapeTokens.Medium,
                  cornerRadius = ForgeCornerRadius.Medium,
                  glowColor = MaterialTheme.colorScheme.primary,
                  contentPadding = 12.dp,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                      text = "Override for ${regionCode.uppercase()}",
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    ForgeTextField(
                      value = ov.url,
                      onValueChange = { v -> onUpdateRegionOverride(regionCode) { it.copy(url = v) } },
                      label = { Text("Region URL (blank = shared)") },
                      singleLine = true,
                      modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      ForgeTextField(
                        value = ov.sizeBytesInput,
                        onValueChange = { v ->
                          onUpdateRegionOverride(regionCode) { it.copy(sizeBytesInput = v) }
                        },
                        label = { Text("Size (bytes)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        textStyle =
                          MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = MonoFontFamily,
                            fontFeatureSettings = TABULAR_NUMBERS,
                          ),
                        modifier = Modifier.weight(0.9f),
                      )
                      ForgeTextField(
                        value = ov.sha256,
                        onValueChange = { v ->
                          onUpdateRegionOverride(regionCode) { it.copy(sha256 = v) }
                        },
                        label = { Text("Region SHA-256") },
                        singleLine = true,
                        textStyle =
                          MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = MonoFontFamily,
                            fontFeatureSettings = TABULAR_NUMBERS,
                          ),
                        modifier = Modifier.weight(1.1f),
                      )
                    }
                    ForgeTextField(
                      value = ov.regionalNote,
                      onValueChange = { v ->
                        onUpdateRegionOverride(regionCode) { it.copy(regionalNote = v) }
                      },
                      label = { Text("Regional Changelog Override") },
                      singleLine = true,
                      modifier = Modifier.fillMaxWidth(),
                    )
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          ForgeButton(
            onClick = { onBulkCloneStage(DeveloperSection.ROLLOUT) },
            enabled = !admin.isSyncingGitHub && b.selectedRegions.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().testTag("bulk_clone_stage_button"),
          ) {
            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text =
                "Clone & Stage (${b.selectedRegions.size} ${if (b.selectedRegions.size == 1) "Region" else "Regions"})",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
    }

    // 5. Files & Manifests (Permanent Delete + Sync Status)
    if (activeView == DevicesViewMode.FILES) {
    item(key = "devices_files_list") {
      val manifests = admin.stagedManifests.values.sortedBy { it.path }
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "5. Local Files & Manifests (${manifests.size})",
          subtitle = "Review sync status or permanently delete manifest files with tombstone tracking",
        ) {
          if (manifests.isEmpty()) {
            Text(
              text = "No manifest files loaded yet. Pull a device manifest or scan your repository above.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              manifests.forEach { manifest ->
                val badgeLabel =
                  when {
                    manifest.hasShaConflict -> "CONFLICT"
                    manifest.hasUnsavedChanges -> "UNSAVED"
                    manifest.remoteSha != null -> "SYNCED"
                    else -> "LOCAL ONLY"
                  }
                val badgeColor =
                  when {
                    manifest.hasShaConflict -> StatusCoral
                    manifest.hasUnsavedChanges -> StatusAmber
                    manifest.remoteSha != null -> StatusEmerald
                    else -> MaterialTheme.colorScheme.primary
                  }
                LiquidGlassSurface(
                  shape = ForgeShapeTokens.Small,
                  cornerRadius = ForgeCornerRadius.Small,
                  glowColor = badgeColor,
                  contentPadding = 12.dp,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                      Text(
                        text = manifest.path,
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        StatusBadge(badgeLabel, badgeColor)
                        StatusBadge("${manifest.releases.size} build(s)", MaterialTheme.colorScheme.secondary)
                      }
                    }
                    ForgeIconButton(
                      onClick = { pendingDeleteManifest = manifest.path },
                      glowColor = StatusCoral,
                      modifier = Modifier.testTag("delete_manifest_${manifest.device}_${manifest.region}"),
                    ) {
                      Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Permanently delete ${manifest.path}",
                        tint = StatusCoral,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    // 6. Admin-Only Deleted / Restore (Persistent Tombstones)
    item(key = "devices_deleted_restore") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        CollapsibleSection(
          title = "Deleted / Restore (${admin.tombstones.size})",
          subtitle = "Persistent tombstones & redacted purge receipts (epoch #${admin.purgeEpoch})",
          badgeText = if (admin.tombstones.isNotEmpty()) "${admin.tombstones.size}" else "EMPTY",
          badgeColor = if (admin.tombstones.isNotEmpty()) StatusAmber else StatusEmerald,
          initiallyExpanded = false,
          testTag = "admin_deleted_restore_toggle",
        ) {
          if (admin.tombstones.isEmpty()) {
            Text(
              text = "No deleted items recorded. Permanently deleted devices, regions, manifests, and beta applications will appear here.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              admin.tombstones.sortedByDescending { it.deletedAt }.forEach { tombstone ->
                LiquidGlassSurface(
                  shape = ForgeShapeTokens.Small,
                  cornerRadius = ForgeCornerRadius.Small,
                  glowColor = if (tombstone.syncedToRepo) StatusEmerald else StatusAmber,
                  contentPadding = 12.dp,
                  modifier = Modifier.fillMaxWidth().testTag("tombstone_row_${tombstone.normalizedId()}"),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                      Text(
                        text = tombstone.label.ifBlank { tombstone.id },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        StatusBadge(tombstone.entityType.label, MaterialTheme.colorScheme.primary)
                        StatusBadge(
                          text = if (tombstone.syncedToRepo) "Synced" else "Pending Sync",
                          color = if (tombstone.syncedToRepo) StatusEmerald else StatusAmber,
                        )
                      }
                      if (tombstone.deletedAt.isNotBlank()) {
                        Text(
                          text = "Deleted ${tombstone.deletedAt.take(19).replace('T', ' ')}",
                          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                    ForgeOutlinedButton(
                      onClick = { onRestoreTombstone(tombstone.id) },
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                      modifier = Modifier.testTag("restore_tombstone_${tombstone.normalizedId()}"),
                    ) {
                      Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("Restore", maxLines = 1)
                    }
                  }
                }
              }
            }
          }
          if (admin.purgeReceipts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "Recent Purge Receipts (Redacted)",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              admin.purgeReceipts.take(5).forEach { receipt ->
                LiquidGlassSurface(
                  shape = ForgeShapeTokens.Small,
                  cornerRadius = ForgeCornerRadius.Small,
                  glowColor = StatusEmerald,
                  contentPadding = 10.dp,
                  modifier = Modifier.fillMaxWidth().testTag("purge_receipt_${receipt.receiptId}"),
                ) {
                  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    FlowRow(
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                      verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      StatusBadge(receipt.entityKind, MaterialTheme.colorScheme.primary)
                      StatusBadge("Epoch #${receipt.purgeEpoch}", StatusEmerald)
                    }
                    Text(
                      text = "${receipt.targetLabel} • ${receipt.remotePurgeStatus}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurface,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                    if (receipt.clearedLocalSlices.isNotEmpty()) {
                      Text(
                        text = "Cleared: ${receipt.clearedLocalSlices.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
    }

    item(key = "devices_next") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        NextStepActionBar(
          stepHint = "Ready to build release metadata, package URL, SHA-256 digest & changelog?",
          buttonLabel = "Continue to Create Release",
          onClick = { onNavigateSection(DeveloperSection.AUTHORING) },
          testTag = "devices_next_author_button",
        )
      }
    }
  }
}
