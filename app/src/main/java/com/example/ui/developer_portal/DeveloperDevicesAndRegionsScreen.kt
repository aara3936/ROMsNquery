package com.example.ui.developer_portal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BootloaderRequirement
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.RegionRegistryEntry
import com.example.ui.DeveloperSection
import com.example.ui.OtaForgeUiState
import com.example.ui.RegionBatchOverride
import com.example.ui.ReleaseBuilderState
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.NextStepActionBar
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.WorkflowStepBanner
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.forgePressScale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperDevicesAndRegionsScreen(
  uiState: OtaForgeUiState,
  onUpsertDevice: (DeviceRegistryEntry) -> Unit,
  onRemoveDevice: (String) -> Unit,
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
  val isConnected =
    admin.connectionStatus?.ok == true || (config.isValidRepoConfig() && admin.hasSavedToken)

  var isDeviceFormExpanded by remember { mutableStateOf(admin.devices.isEmpty()) }
  var isEditingDevice by remember { mutableStateOf(false) }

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

  var regCode by remember { mutableStateOf("") }
  var regCarrier by remember { mutableStateOf("Open Market") }
  var regNotes by remember { mutableStateOf("") }
  var regPropOverrides by remember { mutableStateOf("") }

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
          currentSection = DeveloperSection.DEVICES,
          isConnected = isConnected,
          hasDevicesAndRegions = admin.devices.isNotEmpty() && admin.regions.isNotEmpty(),
          hasStagedManifests = admin.stagedManifests.isNotEmpty(),
          onSelectSection = onNavigateSection,
        )
      }
    }

    // 1. GitHub registry.json Sync & Tree Drift Discovery
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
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
            OutlinedButton(
              onClick = onPullRegistry,
              enabled = !admin.isSyncingGitHub,
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("pull_registry_button"),
            ) {
              Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Pull Registry", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Button(
              onClick = onPushRegistry,
              enabled = !admin.isSyncingGitHub,
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("push_registry_button"),
            ) {
              Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Push Registry", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedButton(
            onClick = onScanRepoTree,
            enabled = !admin.isScanningTree && !admin.isSyncingGitHub,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("scan_repo_tree_button"),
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
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = scanColor.copy(alpha = 0.10f),
              border = BorderStroke(1.dp, scanColor.copy(alpha = 0.38f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                  Button(
                    onClick = onSyncUnlistedDevices,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sync_unlisted_devices_button"),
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    scan.discoveredDevices.forEach { dev ->
                      val regions = scan.deviceRegionsMap[dev].orEmpty()
                      OutlinedButton(
                        onClick = { onPullDiscoveredDevice(dev) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.height(44.dp).testTag("pull_discovered_$dev"),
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

    // 2. Device Profiles (with Aliases & Default OEM Rules)
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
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
              OutlinedTextField(
                value = devCodename,
                onValueChange = { devCodename = it },
                label = { Text("Codename") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                modifier = Modifier.weight(1f).testTag("registry_device_codename"),
              )
              OutlinedTextField(
                value = devName,
                onValueChange = { devName = it },
                label = { Text("Marketing Name") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("registry_device_name"),
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
              value = devAliasesInput,
              onValueChange = { devAliasesInput = it },
              label = { Text("Device Aliases (comma-separated, e.g. OP5D0BL1, CPH2653)") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.fillMaxWidth().testTag("registry_device_aliases"),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = devSoc,
                onValueChange = { devSoc = it },
                label = { Text("SoC") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              OutlinedTextField(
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
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              listOf("A/B Virtual", "A-only").forEach { scheme ->
                FilterChip(
                  selected = devPartition.equals(scheme, ignoreCase = true),
                  onClick = { devPartition = scheme },
                  label = { Text(scheme) },
                )
              }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = devBuildTags,
                onValueChange = { devBuildTags = it },
                label = { Text("Build Tags") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              OutlinedTextField(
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
                OutlinedTextField(
                  value = devDefaultCarrierSku,
                  onValueChange = { devDefaultCarrierSku = it },
                  label = { Text("Default Carrier SKU") },
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("registry_device_default_sku"),
                )
                OutlinedTextField(
                  value = devDefaultHwRev,
                  onValueChange = { devDefaultHwRev = it },
                  label = { Text("Default HW Rev") },
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("registry_device_default_hw"),
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              OutlinedTextField(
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
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                BootloaderRequirement.entries.forEach { req ->
                  FilterChip(
                    selected = devDefaultBootloader == req,
                    onClick = { devDefaultBootloader = req },
                    label = { Text(req.label) },
                  )
                }
              }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("Dynamic Partitions Support", style = MaterialTheme.typography.bodySmall)
              Switch(checked = devDynamic, onCheckedChange = { devDynamic = it })
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("Allow Full ROM (*) Fallback", style = MaterialTheme.typography.bodySmall)
              Switch(checked = devFallbackFull, onCheckedChange = { devFallbackFull = it })
            }
            Spacer(modifier = Modifier.height(8.dp))
            val saveDeviceInteraction = remember { MutableInteractionSource() }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (isEditingDevice) {
                OutlinedButton(
                  onClick = {
                    resetDeviceForm()
                    isDeviceFormExpanded = false
                  },
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.weight(0.9f).height(48.dp).testTag("cancel_edit_device_button"),
                ) {
                  Text("Cancel Edit", maxLines = 1)
                }
              }
              Button(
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
                      )
                    )
                    resetDeviceForm()
                    if (isEditingDevice) isDeviceFormExpanded = false
                  }
                },
                shape = RoundedCornerShape(10.dp),
                interactionSource = saveDeviceInteraction,
                modifier =
                  Modifier
                    .weight(1f)
                    .height(48.dp)
                    .forgePressScale(saveDeviceInteraction)
                    .testTag("add_device_button"),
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

    items(admin.devices, key = { "dev-${it.codename}" }) { device ->
      Surface(
        modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.70f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
      ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
              text = "${device.displayName} (${device.codename})",
              style = MaterialTheme.typography.titleSmall,
            )
            Text(
              text = "${device.soc} • ${device.partitionNotes} • Dynamic=${device.dynamicPartitions}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (device.aliases.isNotEmpty() || device.defaultCarrierSku.isNotBlank() || device.defaultHardwareRevision.isNotBlank()) {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                device.aliases.forEach { alias ->
                  StatusBadge("Alias: $alias", MaterialTheme.colorScheme.primary)
                }
                if (device.defaultCarrierSku.isNotBlank()) {
                  StatusBadge("SKU: ${device.defaultCarrierSku}", MaterialTheme.colorScheme.secondary)
                }
                if (device.defaultHardwareRevision.isNotBlank()) {
                  StatusBadge("HW: ${device.defaultHardwareRevision}", MaterialTheme.colorScheme.secondary)
                }
              }
            }
          }
          IconButton(
            onClick = {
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
              isEditingDevice = true
              isDeviceFormExpanded = true
            },
            modifier = Modifier.size(48.dp).testTag("edit_device_${device.codename}"),
          ) {
            Icon(Icons.Filled.Edit, contentDescription = "Edit ${device.codename}")
          }
          IconButton(onClick = { onRemoveDevice(device.codename) }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Delete, contentDescription = "Remove ${device.codename}")
          }
        }
      }
    }

    // 3. Region & SKU Registry
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "3. Region & Carrier Variants (${admin.regions.size})",
          subtitle = "Manage country/carrier codes, regional notes, and active release feeds",
        ) {
          CollapsibleSection(
            title = "Add Region Variant",
            subtitle = "Add region codes such as PK, IN, EU, GLOBAL",
            initiallyExpanded = admin.regions.isEmpty(),
            testTag = "toggle_region_form",
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = regCode,
                onValueChange = { regCode = it },
                label = { Text("Region Code (e.g. eea)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                modifier = Modifier.weight(1f).testTag("registry_region_code"),
              )
              OutlinedTextField(
                value = regCarrier,
                onValueChange = { regCarrier = it },
                label = { Text("Carrier / SKU Tag") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
              value = regPropOverrides,
              onValueChange = { regPropOverrides = it },
              label = { Text("Regional build.prop Overrides") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
              value = regNotes,
              onValueChange = { regNotes = it },
              label = { Text("Regional Notes") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
              onClick = {
                if (regCode.isNotBlank()) {
                  onUpsertRegion(
                    RegionRegistryEntry(
                      code = regCode.trim().lowercase(),
                      carrierTag = regCarrier.ifBlank { regCode.trim().uppercase() },
                      notes = regNotes.trim(),
                      buildPropOverrides = regPropOverrides.trim(),
                      isActive = true,
                    )
                  )
                  regCode = ""
                  regNotes = ""
                  regPropOverrides = ""
                }
              },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_region_button"),
            ) {
              Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Save Region Variant", maxLines = 1)
            }
          }
        }
      }
    }

    items(admin.regions, key = { "reg-${it.code}" }) { region ->
      Surface(
        modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.70f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
      ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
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
            }
            if (region.buildPropOverrides.isNotBlank()) {
              Text(
                text = region.buildPropOverrides,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Switch(checked = region.isActive, onCheckedChange = { onToggleRegionActive(region.code) })
          IconButton(onClick = { onRemoveRegion(region.code) }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Delete, contentDescription = "Delete region ${region.code}")
          }
        }
      }
    }

    // 4. Multi-Region Selection & Batch Clone
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        val batchCloneInteraction = remember { MutableInteractionSource() }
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
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            admin.devices.forEach { dev ->
              FilterChip(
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
              TextButton(onClick = onSelectAllActiveRegions) { Text("Select All Active") }
              TextButton(onClick = onClearRegions) { Text("Clear") }
            }
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            admin.regions.forEach { reg ->
              FilterChip(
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
            Switch(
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
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text(
                      text = "Override for ${regionCode.uppercase()}",
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    OutlinedTextField(
                      value = ov.url,
                      onValueChange = { v -> onUpdateRegionOverride(regionCode) { it.copy(url = v) } },
                      label = { Text("Region URL (blank = shared)") },
                      singleLine = true,
                      modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      OutlinedTextField(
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
                      OutlinedTextField(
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
                    OutlinedTextField(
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
          Button(
            onClick = { onBulkCloneStage(DeveloperSection.ROLLOUT) },
            enabled = !admin.isSyncingGitHub && b.selectedRegions.isNotEmpty(),
            shape = RoundedCornerShape(10.dp),
            interactionSource = batchCloneInteraction,
            modifier =
              Modifier
                .fillMaxWidth()
                .height(48.dp)
                .forgePressScale(batchCloneInteraction, enabled = !admin.isSyncingGitHub && b.selectedRegions.isNotEmpty())
                .testTag("bulk_clone_stage_button"),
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

    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        NextStepActionBar(
          stepHint = "Ready to build release metadata, package URL, SHA-256 digest & changelog?",
          buttonLabel = "Continue to Author Releases",
          onClick = { onNavigateSection(DeveloperSection.AUTHORING) },
          testTag = "devices_next_author_button",
        )
      }
    }
  }
}
