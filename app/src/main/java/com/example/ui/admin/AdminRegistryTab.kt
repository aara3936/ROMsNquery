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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.RegionRegistryEntry
import com.example.ui.OtaForgeUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeSwitch
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminRegistryTab(
  uiState: OtaForgeUiState,
  onPullRegistry: () -> Unit = {},
  onPushRegistry: () -> Unit = {},
  onRemoveDevice: (String) -> Unit = {},
  onToggleRegionActive: (String) -> Unit = {},
  onRemoveRegion: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val admin = uiState.admin
  val devices: List<DeviceRegistryEntry> = admin.devices
  val regions: List<RegionRegistryEntry> = admin.regions

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item(key = "registry_sync_controls") {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Device & Region Registry",
          subtitle = "${devices.size} devices • ${regions.count { it.isActive }}/${regions.size} active regions",
          trailing = {
            StatusBadge(
              text = if (admin.hasLocalRegistryEdits) "Unpushed" else "Synced",
              color = if (admin.hasLocalRegistryEdits) StatusAmber else StatusEmerald,
            )
          },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeOutlinedButton(
              onClick = onPullRegistry,
              enabled = !admin.isSyncingGitHub,
              modifier = Modifier.weight(1f).testTag("legacy_pull_registry_button"),
            ) {
              Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Pull Registry")
            }
            ForgeButton(
              onClick = onPushRegistry,
              enabled = !admin.isSyncingGitHub && admin.hasSavedToken,
              modifier = Modifier.weight(1f).testTag("legacy_push_registry_button"),
            ) {
              Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Push Registry")
            }
          }
        }
      }
    }

    if (devices.isEmpty()) {
      item(key = "registry_devices_empty") {
        Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
          EmptyStatePanel(
            icon = Icons.Filled.Devices,
            title = "No Registered Devices",
            message = "Pull registry.json from GitHub or add a device codename in Devices.",
            actionLabel = "Pull Registry",
            onAction = onPullRegistry,
          )
        }
      }
    } else {
      itemsIndexed(
        items = devices,
        key = { idx: Int, dev: DeviceRegistryEntry -> "dev_${idx}_${dev.codename.trim().lowercase()}" },
      ) { _: Int, device: DeviceRegistryEntry ->
        Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
          LiquidGlassSurface(
            shape = ForgeShapeTokens.Small,
            cornerRadius = ForgeCornerRadius.Small,
            glowColor = MaterialTheme.colorScheme.primary,
            contentPadding = 14.dp,
            modifier = Modifier.fillMaxWidth().testTag("legacy_device_row_${device.codename}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = device.displayName.ifBlank { device.codename },
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "${device.codename} • ${device.partitionNotes} • ${device.buildTags}",
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (device.defaultFallbackToFull) {
                  StatusBadge(text = "Full ROM Fallback", color = StatusEmerald)
                }
              }
              ForgeIconButton(
                onClick = { onRemoveDevice(device.codename) },
                glowColor = StatusCoral,
                modifier = Modifier.testTag("legacy_remove_device_${device.codename}"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Delete,
                  contentDescription = "Remove ${device.codename}",
                  tint = StatusCoral,
                )
              }
            }
          }
        }
      }
    }

    item(key = "registry_regions_section") {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Target Regions",
          subtitle = "Toggle active regional distribution channels",
        ) {
          if (regions.isEmpty()) {
            Text(
              text = "No regions configured.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              regions.forEach { region: RegionRegistryEntry ->
                LiquidGlassSurface(
                  shape = ForgeShapeTokens.Small,
                  cornerRadius = ForgeCornerRadius.Small,
                  glowColor = if (region.isActive) StatusEmerald else MaterialTheme.colorScheme.outline,
                  contentPadding = 12.dp,
                  modifier = Modifier.fillMaxWidth().testTag("legacy_region_row_${region.code}"),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.Center,
                      ) {
                        Text(
                          text = region.code.uppercase(),
                          style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                          ),
                          color = MaterialTheme.colorScheme.onSurface,
                        )
                        StatusBadge(
                          text = region.carrierTag,
                          color = if (region.isActive) StatusEmerald else StatusAmber,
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      ForgeSwitch(
                        checked = region.isActive,
                        onCheckedChange = { _: Boolean -> onToggleRegionActive(region.code) },
                      )
                      ForgeIconButton(
                        onClick = { onRemoveRegion(region.code) },
                        glowColor = StatusCoral,
                      ) {
                        Icon(
                          imageVector = Icons.Filled.Delete,
                          contentDescription = "Remove ${region.code}",
                          tint = StatusCoral,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
          Spacer(modifier = Modifier.height(4.dp))
        }
      }
    }
  }
}
