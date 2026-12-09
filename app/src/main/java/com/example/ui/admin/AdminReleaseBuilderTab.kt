package com.example.ui.admin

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.model.ScheduleMode
import com.example.ui.OtaForgeUiState
import com.example.ui.ReleaseBuilderState
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.util.Formatters
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminReleaseBuilderTab(
  uiState: OtaForgeUiState,
  onUpdateBuilder: ((ReleaseBuilderState) -> ReleaseBuilderState) -> Unit,
  onToggleRegion: (String) -> Unit,
  onSelectAllActiveRegions: () -> Unit,
  onClearRegions: () -> Unit,
  onApplySlabPreset: (RolloutSlab) -> Unit,
  onStageAndInspect: () -> Unit,
  currentUtcIso: (Long) -> String,
  modifier: Modifier = Modifier,
) {
  val admin = uiState.admin
  val b = admin.builder

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item {
      Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
        SectionCard(
          title = "Release Authoring & Multi-Region Batch",
          subtitle = "Author one release template and apply across selected or all active regions",
          trailing = {
            StatusBadge(
              text = "${b.selectedRegions.size} Region(s)",
              color = MaterialTheme.colorScheme.primary,
            )
          },
        ) {
          Text(
            text = "Target Device",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            admin.devices.forEach { dev ->
              FilterChip(
                selected = b.device.equals(dev.codename, ignoreCase = true),
                onClick = { onUpdateBuilder { it.copy(device = dev.codename) } },
                label = { Text(dev.codename, style = MaterialTheme.typography.labelMedium) },
              )
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
          OutlinedTextField(
            value = b.device,
            onValueChange = { v -> onUpdateBuilder { it.copy(device = v) } },
            label = { Text("Device Codename") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("builder_device_input"),
          )

          Spacer(modifier = Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Target Regions (Multi-Select Batch)",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row {
              TextButton(onClick = onSelectAllActiveRegions) { Text("All Active") }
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
                onClick = { onToggleRegion(reg.code) },
                label = {
                  Text(
                    if (reg.isActive) reg.code else "${reg.code} (paused)",
                    style = MaterialTheme.typography.labelMedium,
                  )
                },
              )
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = b.customRegionInput,
              onValueChange = { v -> onUpdateBuilder { it.copy(customRegionInput = v) } },
              label = { Text("Add Custom Region Code") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = {
                val custom = b.customRegionInput.trim().lowercase()
                if (custom.isNotEmpty()) {
                  onToggleRegion(custom)
                  onUpdateBuilder { it.copy(customRegionInput = "") }
                }
              },
              modifier = Modifier.size(48.dp),
            ) {
              Icon(Icons.Filled.Add, contentDescription = "Add custom region")
            }
          }
        }
      }
    }

    item {
      Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
        SectionCard(
          title = "Build Chain, Cycle & Rollout Slab",
          subtitle = "Configure incremental/full delta, release cycle, and staged rollout percentage",
        ) {
          Text(
            text = "Package Type",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PackageType.entries.forEach { type ->
              FilterChip(
                selected = b.packageType == type,
                onClick = {
                  onUpdateBuilder {
                    it.copy(
                      packageType = type,
                      fromIncremental =
                        if (type == PackageType.FULL) "*"
                        else if (it.fromIncremental == "*") "100"
                        else it.fromIncremental,
                    )
                  }
                },
                label = { Text(type.badgeLabel) },
              )
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = b.fromIncremental,
              onValueChange = { v -> onUpdateBuilder { it.copy(fromIncremental = v) } },
              label = { Text("from_incremental (* for full)") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("builder_from_input"),
            )
            OutlinedTextField(
              value = b.toIncremental,
              onValueChange = { v -> onUpdateBuilder { it.copy(toIncremental = v) } },
              label = { Text("to_incremental") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("builder_to_input"),
            )
          }

          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = "Release Cycle / Channel",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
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
          Text(
            text = "Release Status",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ReleaseStatus.entries.forEach { st ->
              FilterChip(
                selected = b.status == st,
                onClick = { onUpdateBuilder { it.copy(status = st) } },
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
          Text(
            text = "Schedule Mode",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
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
              OutlinedButton(
                onClick = { onUpdateBuilder { it.copy(publishAt = currentUtcIso(0L)) } },
              ) { Text("Now") }
              OutlinedButton(
                onClick = { onUpdateBuilder { it.copy(publishAt = currentUtcIso(1L)) } },
              ) {
                Icon(Icons.Filled.Schedule, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("+1h")
              }
              OutlinedButton(
                onClick = { onUpdateBuilder { it.copy(publishAt = currentUtcIso(24L)) } },
              ) { Text("+24h") }
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = b.expiresAt,
            onValueChange = { v -> onUpdateBuilder { it.copy(expiresAt = v) } },
            label = { Text("expires_at (optional UTC ISO-8601)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }

    item {
      Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
        SectionCard(
          title = "Package Artifact & Checksum",
          subtitle = "Download URL, exact byte size, SHA-256 digest, mirrors, and changelog",
        ) {
          OutlinedTextField(
            value = b.url,
            onValueChange = { v -> onUpdateBuilder { it.copy(url = v) } },
            label = { Text("Download URL (https://...)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("builder_url_input"),
          )
          Spacer(modifier = Modifier.height(8.dp))
          val parsedBytes = b.sizeBytesInput.trim().toLongOrNull() ?: 0L
          OutlinedTextField(
            value = b.sizeBytesInput,
            onValueChange = { v -> onUpdateBuilder { it.copy(sizeBytesInput = v) } },
            label = {
              Text(
                if (parsedBytes > 0L) "Size in Bytes (${Formatters.formatBytes(parsedBytes)})"
                else "Size in Bytes"
              )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("builder_size_input"),
          )
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = b.sha256,
            onValueChange = { v -> onUpdateBuilder { it.copy(sha256 = v) } },
            label = { Text("SHA-256 Checksum (64 hex chars)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("builder_sha_input"),
          )
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = b.mirrorsInput,
            onValueChange = { v -> onUpdateBuilder { it.copy(mirrorsInput = v) } },
            label = { Text("Mirror URLs (optional, comma-separated)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = b.changelog,
            onValueChange = { v -> onUpdateBuilder { it.copy(changelog = v) } },
            label = { Text("Release Notes / Changelog") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
          )

          Spacer(modifier = Modifier.height(14.dp))
          Button(
            onClick = onStageAndInspect,
            enabled = !admin.isSyncingGitHub,
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("stage_release_button"),
          ) {
            if (admin.isSyncingGitHub) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Fetching & Staging Manifests...")
            } else {
              Icon(Icons.Filled.Publish, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Stage & Preview JSON (${b.selectedRegions.size} Region)")
            }
          }
        }
      }
    }
  }
}
