package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.RegionRegistryEntry
import com.example.ui.OtaForgeUiState
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald

@Composable
fun AdminRegistryTab(
  uiState: OtaForgeUiState,
  onUpsertDevice: (DeviceRegistryEntry) -> Unit,
  onRemoveDevice: (String) -> Unit,
  onUpsertRegion: (RegionRegistryEntry) -> Unit,
  onToggleRegionActive: (String) -> Unit,
  onRemoveRegion: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val devices = uiState.admin.devices
  val regions = uiState.admin.regions

  var devCodename by remember { mutableStateOf("") }
  var devName by remember { mutableStateOf("") }
  var devPartition by remember { mutableStateOf("A/B Dynamic • VAB") }
  var devBuildTags by remember { mutableStateOf("release-keys") }
  var devFallbackFull by remember { mutableStateOf(true) }

  var regCode by remember { mutableStateOf("") }
  var regCarrier by remember { mutableStateOf("Open Market") }
  var regNotes by remember { mutableStateOf("") }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item {
      Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
        SectionCard(
          title = "Device Registry (${devices.size})",
          subtitle = "Configure device codenames, partition/slot notes, and fallback defaults",
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = devCodename,
              onValueChange = { devCodename = it },
              label = { Text("Codename (e.g. serenity)") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("registry_device_codename"),
            )
            OutlinedTextField(
              value = devName,
              onValueChange = { devName = it },
              label = { Text("Display Name") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("registry_device_name"),
            )
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = devPartition,
              onValueChange = { devPartition = it },
              label = { Text("Partition / Slot Notes") },
              singleLine = true,
              modifier = Modifier.weight(1.1f),
            )
            OutlinedTextField(
              value = devBuildTags,
              onValueChange = { devBuildTags = it },
              label = { Text("Build Tags") },
              singleLine = true,
              modifier = Modifier.weight(0.9f),
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("Default fallback to Full ROM (*)", style = MaterialTheme.typography.bodySmall)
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
                    partitionNotes = devPartition,
                    buildTags = devBuildTags,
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
            Text("Add / Update Device")
          }
        }
      }
    }

    items(devices, key = { "dev-${it.codename}" }) { device ->
      Surface(
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = device.codename,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.primary,
              )
              Text(text = device.displayName, style = MaterialTheme.typography.titleSmall)
            }
            Text(
              text = "${device.partitionNotes} • ${device.buildTags} • Full fallback: ${if (device.defaultFallbackToFull) "ON" else "OFF"}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = {
              devCodename = device.codename
              devName = device.displayName
              devPartition = device.partitionNotes
              devBuildTags = device.buildTags
              devFallbackFull = device.defaultFallbackToFull
            },
            modifier = Modifier.size(48.dp),
          ) {
            Icon(Icons.Filled.Edit, contentDescription = "Edit device ${device.codename}")
          }
          IconButton(
            onClick = { onRemoveDevice(device.codename) },
            modifier = Modifier.size(48.dp),
          ) {
            Icon(Icons.Filled.Delete, contentDescription = "Delete device ${device.codename}")
          }
        }
      }
    }

    item {
      Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
        SectionCard(
          title = "Region & SKU Registry (${regions.size})",
          subtitle = "Manage 13–40+ regional ROM variants, carrier tags, and active/paused toggles",
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = regCode,
              onValueChange = { regCode = it },
              label = { Text("Region Code (e.g. eea, jp)") },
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
            value = regNotes,
            onValueChange = { regNotes = it },
            label = { Text("Region Notes (optional)") },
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
                    isActive = true,
                  )
                )
                regCode = ""
                regNotes = ""
              }
            },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_region_button"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Add / Update Region")
          }
        }
      }
    }

    items(regions, key = { "reg-${it.code}" }) { region ->
      Surface(
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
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
                text = if (region.isActive) "Active" else "Paused",
                color = if (region.isActive) StatusEmerald else StatusAmber,
              )
              Text(
                text = region.carrierTag,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (region.notes.isNotBlank()) {
              Text(
                text = region.notes,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Switch(
            checked = region.isActive,
            onCheckedChange = { onToggleRegionActive(region.code) },
          )
          IconButton(
            onClick = { onRemoveRegion(region.code) },
            modifier = Modifier.size(48.dp),
          ) {
            Icon(Icons.Filled.Delete, contentDescription = "Remove region ${region.code}")
          }
        }
      }
    }
  }
}
