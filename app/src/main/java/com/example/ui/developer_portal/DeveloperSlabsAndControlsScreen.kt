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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.model.ScheduleMode
import com.example.ui.DeveloperSection
import com.example.ui.OtaForgeUiState
import com.example.ui.ReleaseBuilderState
import com.example.ui.components.ChannelBadge
import com.example.ui.components.PackageTypeBadge
import com.example.ui.components.ReleaseStatusBadge
import com.example.ui.components.SectionCard
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import kotlin.math.roundToInt

@Composable
fun DeveloperSlabsAndControlsScreen(
  uiState: OtaForgeUiState,
  onUpdateBuilder: ((ReleaseBuilderState) -> ReleaseBuilderState) -> Unit,
  onApplySlabPreset: (RolloutSlab) -> Unit,
  onStageRelease: (DeveloperSection) -> Unit,
  onPromoteSlab: (String, String) -> Unit,
  onSetReleaseStatus: (String, String, ReleaseStatus) -> Unit,
  currentUtcIso: (Long) -> String,
  modifier: Modifier = Modifier,
) {
  val admin = uiState.admin
  val b = admin.builder
  val stagedEntries =
    admin.stagedManifests.values.flatMap { manifest -> manifest.releases.map { manifest.path to it } }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item {
      Column(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
        SectionCard(
          title = "Release Cycles, Rollout Slabs & Upgrade Rules",
          subtitle = "Configure train channel, percentage rollout window, UTC schedule, and delta gates",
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
          Text("Release Scheduler", style = MaterialTheme.typography.labelLarge)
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
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = b.expiresAt,
            onValueChange = { v -> onUpdateBuilder { it.copy(expiresAt = v) } },
            label = { Text("expires_at (optional UTC ISO-8601)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )

          Spacer(modifier = Modifier.height(10.dp))
          Text("Minimum Version & Upgrade Rules", style = MaterialTheme.typography.labelLarge)
          Spacer(modifier = Modifier.height(6.dp))
          OutlinedTextField(
            value = b.minRequiredIncremental,
            onValueChange = { v -> onUpdateBuilder { it.copy(minRequiredIncremental = v) } },
            label = { Text("min_required_incremental (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("builder_min_required_input"),
          )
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

          Spacer(modifier = Modifier.height(10.dp))
          Button(
            onClick = { onStageRelease(DeveloperSection.CYCLES_CONTROLS) },
            modifier = Modifier.fillMaxWidth().height(48.dp),
          ) {
            Icon(Icons.Filled.Publish, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Apply Rules & Stage (${b.selectedRegions.size} Region)")
          }
        }
      }
    }

    item {
      Column(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
        SectionCard(
          title = "Active Slab Controls & Emergency Actions",
          subtitle = "One-click Promote Slab, Pause, Emergency Halt, or Rollback on staged releases",
        ) {
          if (stagedEntries.isEmpty()) {
            Text(
              text = "Pull or stage a release manifest to promote slabs or trigger emergency halts.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    items(stagedEntries, key = { (path, rel) -> "ctrl-$path-${rel.releaseId}" }) { (path, rel) ->
      Surface(
        modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            PackageTypeBadge(rel.packageType)
            ChannelBadge(rel.channel)
            ReleaseStatusBadge(rel.status)
          }
          Text(
            text = "${rel.device.uppercase()} / ${rel.region.uppercase()}: ${rel.fromIncremental} -> ${rel.toIncremental}",
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
          )
          Text(
            text =
              "Slab ${rel.rolloutSlab.formattedWindow()}" +
                (if (rel.minRequiredIncremental.isNotBlank()) " • Min ${rel.minRequiredIncremental}" else "") +
                (if (rel.forceFullRom) " • FORCE FULL" else ""),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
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
              Text("Promote Slab -> ${rel.rolloutSlab.nextPromotedSlab().formattedWindow()}")
            }
            OutlinedButton(
              onClick = { onSetReleaseStatus(path, rel.releaseId, ReleaseStatus.PAUSED) },
              modifier = Modifier.height(48.dp),
            ) {
              Text("Pause", color = StatusAmber)
            }
            OutlinedButton(
              onClick = { onSetReleaseStatus(path, rel.releaseId, ReleaseStatus.HALTED) },
              modifier = Modifier.height(48.dp).testTag("halt_${rel.releaseId}"),
            ) {
              Icon(Icons.Filled.Block, contentDescription = null, tint = StatusCoral)
              Spacer(modifier = Modifier.width(4.dp))
              Text("Halt", color = StatusCoral)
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
  }
}
