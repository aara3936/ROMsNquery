package com.example.ui.developer_portal

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Button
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
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.RegionRegistryEntry
import com.example.ui.DeveloperSection
import com.example.ui.OtaForgeUiState
import com.example.ui.RegionBatchOverride
import com.example.ui.ReleaseBuilderState
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald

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
  onUpdateBuilder: ((ReleaseBuilderState) -> ReleaseBuilderState) -> Unit,
  onToggleBuilderRegion: (String) -> Unit,
  onSelectAllActiveRegions: () -> Unit,
  onClearRegions: () -> Unit,
  onUpdateRegionOverride: (String, (RegionBatchOverride) -> RegionBatchOverride) -> Unit,
  onBulkCloneStage: (DeveloperSection) -> Unit,
  modifier: Modifier = Modifier,
) {
  val admin = uiState.admin
  val b = admin.builder

  var devCodename by remember { mutableStateOf("") }
  var devName by remember { mutableStateOf("") }
  var devSoc by remember { mutableStateOf("Snapdragon 7s Gen 3") }
  var devPartition by remember { mutableStateOf("A/B Virtual") }
  var devDynamic by remember { mutableStateOf(true) }
  var devBuildTags by remember { mutableStateOf("release-keys") }
  var devProps by remember { mutableStateOf("") }
  var devFallbackFull by remember { mutableStateOf(true) }

  var regCode by remember { mutableStateOf("") }
  var regCarrier by remember { mutableStateOf("Open Market") }
  var regNotes by remember { mutableStateOf("") }
  var regPropOverrides by remember { mutableStateOf("") }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // 1. GitHub registry.json Sync
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "GitHub registry.json Sync",
          subtitle = "Sync device profiles & regional variants with ${uiState.gitHubConfig.registryPath()}",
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
              modifier = Modifier.weight(1f).height(48.dp).testTag("pull_registry_button"),
            ) {
              Icon(Icons.Filled.CloudDownload, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Pull registry.json")
            }
            Button(
              onClick = onPushRegistry,
              enabled = !admin.isSyncingGitHub,
              modifier = Modifier.weight(1f).height(48.dp).testTag("push_registry_button"),
            ) {
              Icon(Icons.Filled.CloudUpload, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Push registry.json")
            }
          }
        }
      }
    }

    // 2. Multi-Region Cloning & Batch Overrides
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Multi-Region Cloning",
          subtitle = "Select target device & regions to clone and stage the active build in one step",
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
                onClick = { onUpdateBuilder { it.copy(device = dev.codename) } },
                label = { Text("${dev.displayName} (${dev.codename})") },
              )
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              "Target Regions (${admin.regions.size} configured)",
              style = MaterialTheme.typography.labelLarge,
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
              "Per-region URL / Size / SHA-256 overrides",
              style = MaterialTheme.typography.bodySmall,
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
                        modifier = Modifier.weight(0.9f),
                      )
                      OutlinedTextField(
                        value = ov.sha256,
                        onValueChange = { v ->
                          onUpdateRegionOverride(regionCode) { it.copy(sha256 = v) }
                        },
                        label = { Text("Region SHA-256") },
                        singleLine = true,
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
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("bulk_clone_stage_button"),
          ) {
            Icon(Icons.Filled.ContentCopy, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Clone & Stage Across ${b.selectedRegions.size} Region(s)")
          }
        }
      }
    }

    // 3. Device Profiles (Collapsible Form + Clean List)
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Device Profiles (${admin.devices.size})",
          subtitle = "Hardware codenames, SoC metadata, and partition specs",
        ) {
          CollapsibleSection(
            title = if (devCodename.isNotBlank()) "Editing: $devCodename" else "Add or Edit Device Profile",
            subtitle = "Codename, marketing name, SoC, partition flags",
            initiallyExpanded = admin.devices.isEmpty(),
            testTag = "toggle_device_form",
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = devCodename,
                onValueChange = { devCodename = it },
                label = { Text("Codename") },
                singleLine = true,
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
                label = { Text("Partition (A/B Virtual / A-only)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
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
            Spacer(modifier = Modifier.height(6.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("Dynamic Partitions", style = MaterialTheme.typography.bodySmall)
              Switch(checked = devDynamic, onCheckedChange = { devDynamic = it })
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("Default Full ROM (*) Fallback", style = MaterialTheme.typography.bodySmall)
              Switch(checked = devFallbackFull, onCheckedChange = { devFallbackFull = it })
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
              onClick = {
                if (devCodename.isNotBlank()) {
                  onUpsertDevice(
                    DeviceRegistryEntry(
                      codename = devCodename.trim().lowercase(),
                      displayName = devName.ifBlank { devCodename.trim() },
                      soc = devSoc.trim(),
                      partitionNotes = devPartition.trim(),
                      dynamicPartitions = devDynamic,
                      buildTags = devBuildTags.trim(),
                      defaultRomProps = devProps.trim(),
                      defaultFallbackToFull = devFallbackFull,
                    )
                  )
                  devCodename = ""
                  devName = ""
                }
              },
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_device_button"),
            ) {
              Icon(Icons.Filled.Add, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Save Device Profile")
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
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
      ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${device.displayName} (${device.codename})",
              style = MaterialTheme.typography.titleSmall,
            )
            Text(
              text = "${device.soc} • ${device.partitionNotes} • Dynamic=${device.dynamicPartitions}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = {
              devCodename = device.codename
              devName = device.displayName
              devSoc = device.soc
              devPartition = device.partitionNotes
              devDynamic = device.dynamicPartitions
              devBuildTags = device.buildTags
              devProps = device.defaultRomProps
              devFallbackFull = device.defaultFallbackToFull
            },
            modifier = Modifier.size(48.dp),
          ) {
            Icon(Icons.Filled.Edit, contentDescription = "Edit ${device.codename}")
          }
          IconButton(onClick = { onRemoveDevice(device.codename) }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Delete, contentDescription = "Remove ${device.codename}")
          }
        }
      }
    }

    // 4. Region & SKU Registry
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Region & SKU Registry (${admin.regions.size})",
          subtitle = "Regional build variants, SKU/carrier tags, and active toggles",
        ) {
          CollapsibleSection(
            title = "Add Region Variant",
            subtitle = "Register regional codes such as PK, IN, EU, GLOBAL",
            initiallyExpanded = admin.regions.isEmpty(),
            testTag = "toggle_region_form",
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = regCode,
                onValueChange = { regCode = it },
                label = { Text("Region Code (e.g. eea)") },
                singleLine = true,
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
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_region_button"),
            ) {
              Icon(Icons.Filled.Add, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Save Region Variant")
            }
          }
        }
      }
    }

    items(admin.regions, key = { "reg-${it.code}" }) { region ->
      Surface(
        modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
      ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = region.code.uppercase(),
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
              )
              StatusBadge(
                text = if (region.isActive) "Active" else "Maintenance",
                color = if (region.isActive) StatusEmerald else StatusAmber,
              )
              Text(
                text = region.carrierTag,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
  }
}
