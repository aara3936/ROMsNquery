package com.example.ui.admin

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.PackageType
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.ui.OtaForgeUiState
import com.example.ui.ReleaseBuilderState
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeTextField
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusEmerald

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminReleaseBuilderTab(
  uiState: OtaForgeUiState,
  onSelectDevice: (String) -> Unit = {},
  onToggleRegion: (String) -> Unit = {},
  onUpdateBuilder: ((ReleaseBuilderState) -> ReleaseBuilderState) -> Unit = {},
  onStageManifests: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val admin = uiState.admin
  val builder = admin.builder
  val devices: List<DeviceRegistryEntry> = admin.devices
  val regions: List<RegionRegistryEntry> = admin.regions

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item(key = "legacy_builder_target") {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Release Builder",
          subtitle = "Target device, regions, build metadata, and artifact URL",
          trailing = {
            StatusBadge(
              text = builder.channel.label,
              color = StatusEmerald,
            )
          },
        ) {
          Text(
            text = "Device Codename",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(6.dp))
          if (devices.isEmpty()) {
            ForgeTextField(
              value = builder.device,
              onValueChange = { code: String ->
                onUpdateBuilder { prev -> prev.copy(device = code) }
              },
              label = { Text("Device Codename") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.fillMaxWidth().testTag("legacy_builder_device_input"),
            )
          } else {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              devices.forEach { entry: DeviceRegistryEntry ->
                ForgeFilterChip(
                  selected = builder.device.equals(entry.codename, ignoreCase = true),
                  onClick = { onSelectDevice(entry.codename) },
                  label = { Text(entry.codename) },
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          Text(
            text = "Regions (${builder.selectedRegions.size} selected)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            regions.filter { it.isActive }.forEach { reg: RegionRegistryEntry ->
              ForgeFilterChip(
                selected = builder.selectedRegions.contains(reg.code),
                onClick = { onToggleRegion(reg.code) },
                label = { Text(reg.code.uppercase()) },
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ReleaseChannel.ADMIN_CHANNELS.forEach { ch: ReleaseChannel ->
              ForgeFilterChip(
                selected = builder.channel == ch,
                onClick = { onUpdateBuilder { prev -> prev.copy(channel = ch) } },
                label = { Text(ch.label) },
              )
            }
            PackageType.entries.forEach { pkgType: PackageType ->
              ForgeFilterChip(
                selected = builder.packageType == pkgType,
                onClick = { onUpdateBuilder { prev -> prev.copy(packageType = pkgType) } },
                label = { Text(pkgType.badgeLabel) },
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeTextField(
              value = builder.fromIncremental,
              onValueChange = { value: String ->
                onUpdateBuilder { prev -> prev.copy(fromIncremental = value) }
              },
              label = { Text("From Incremental") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.weight(1f),
            )
            ForgeTextField(
              value = builder.toIncremental,
              onValueChange = { value: String ->
                onUpdateBuilder { prev -> prev.copy(toIncremental = value) }
              },
              label = { Text("To Incremental") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.weight(1f),
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          ForgeTextField(
            value = builder.romVersion,
            onValueChange = { value: String ->
              onUpdateBuilder { prev -> prev.copy(romVersion = value) }
            },
            label = { Text("External Version / ROM Label") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )

          Spacer(modifier = Modifier.height(10.dp))

          ForgeTextField(
            value = builder.url,
            onValueChange = { value: String ->
              onUpdateBuilder { prev -> prev.copy(url = value) }
            },
            label = { Text("Download Package URL") },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
            modifier = Modifier.fillMaxWidth(),
          )

          Spacer(modifier = Modifier.height(10.dp))

          ForgeTextField(
            value = builder.sha256,
            onValueChange = { value: String ->
              onUpdateBuilder { prev -> prev.copy(sha256 = value) }
            },
            label = { Text("SHA-256 Digest") },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
            modifier = Modifier.fillMaxWidth(),
          )

          Spacer(modifier = Modifier.height(14.dp))

          ForgeButton(
            onClick = onStageManifests,
            enabled = builder.device.isNotBlank() && builder.selectedRegions.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().testTag("legacy_stage_manifest_button"),
          ) {
            Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Stage Manifest")
          }
        }
      }
    }
  }
}
