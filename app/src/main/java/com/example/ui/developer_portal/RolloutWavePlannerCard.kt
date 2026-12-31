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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.OtaRelease
import com.example.data.model.RolloutSlab
import com.example.domain.RolloutWavePlan
import com.example.domain.RolloutWavePlanner
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.TABULAR_NUMBERS

/**
 * Clean Phase 3 Rollout Wave Planner & Template Cloning card for Developer Studio Releases tab.
 * Wired strictly to existing real callbacks (no dummy actions).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RolloutWavePlannerCard(
  stagedEntries: List<Pair<String, OtaRelease>>,
  onApplySlabPreset: (RolloutSlab) -> Unit,
  onPromoteSlab: (String, String) -> Unit,
  onPromoteAllWaves: () -> Unit,
  onCloneRelease: (OtaRelease) -> Unit,
  modifier: Modifier = Modifier,
) {
  val clipboard = LocalClipboardManager.current
  var selectedPlan by remember { mutableStateOf(RolloutWavePlan.CANARY) }
  var selectedIndex by remember(stagedEntries.size) { mutableIntStateOf(0) }
  var scheduleCopied by remember { mutableStateOf(false) }

  SectionCard(
    title = "Rollout Wave Planner & Templates",
    subtitle = "Plan staged percentage waves, jump straight to the next wave, or clone a release template",
    trailing = {
      Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    },
    modifier = modifier.testTag("rollout_wave_planner_card"),
  ) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      RolloutWavePlan.entries.forEach { plan ->
        ForgeFilterChip(
          selected = selectedPlan == plan,
          onClick = {
            selectedPlan = plan
            scheduleCopied = false
          },
          label = { Text(plan.label) },
        )
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    if (stagedEntries.isEmpty()) {
      Text(
        text = "Selected wave cadence: ${selectedPlan.subtitle}. Stage or pull a release to track live wave progress and clone templates.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(8.dp))
      val targetEnd = selectedPlan.endPercents.firstOrNull() ?: 100
      ForgeOutlinedButton(
        onClick = { onApplySlabPreset(RolloutSlab(0, targetEnd)) },
        modifier = Modifier.fillMaxWidth().testTag("wave_apply_draft_preset_button"),
      ) {
        Text("Apply ${selectedPlan.label} Start ($targetEnd%) to Draft")
      }
      return@SectionCard
    }

    val safeIndex = selectedIndex.coerceIn(0, stagedEntries.lastIndex)
    val (manifestPath, release) = stagedEntries[safeIndex]
    val nextSlab = RolloutWavePlanner.nextWaveSlab(selectedPlan, release.rolloutSlab)
    val progress = RolloutWavePlanner.waveProgressFraction(release.rolloutSlab)
    val statusLabel = RolloutWavePlanner.activeWaveStepLabel(selectedPlan, release.rolloutSlab)

    if (stagedEntries.size > 1) {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        stagedEntries.take(12).forEachIndexed { idx, (_, rel) ->
          ForgeFilterChip(
            selected = idx == safeIndex,
            onClick = {
              selectedIndex = idx
              scheduleCopied = false
            },
            label = { Text("${rel.device}/${rel.region.uppercase()} (${rel.toIncremental})", maxLines = 1) },
          )
        }
      }
      Spacer(modifier = Modifier.height(8.dp))
    }

    Surface(
      shape = ForgeShapeTokens.Small,
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.44f),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${release.device}/${release.region.uppercase()} • ${release.fromIncremental} → ${release.toIncremental}",
            style = MaterialTheme.typography.labelLarge.copy(
              fontFamily = MonoFontFamily,
              fontWeight = FontWeight.SemiBold,
            ),
            modifier = Modifier.weight(1f).padding(end = 8.dp),
          )
          StatusBadge(
            text = statusLabel,
            color = if (progress >= 1f) StatusEmerald else if (progress == 0f) StatusAmber else MaterialTheme.colorScheme.primary,
          )
        }
        LinearProgressIndicator(
          progress = { progress },
          color = if (progress >= 1f) StatusEmerald else MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
          modifier = Modifier.fillMaxWidth().height(8.dp).clip(ForgeShapeTokens.Small),
        )
        Text(
          text = "Plan: ${selectedPlan.subtitle} • Current slab: ${release.rolloutSlab.startPercent}%–${release.rolloutSlab.endPercent}%",
          style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ForgeButton(
        onClick = { onPromoteSlab(manifestPath, release.releaseId) },
        enabled = release.rolloutSlab.endPercent < 100,
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.testTag("wave_promote_selected_button"),
      ) {
        Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(if (nextSlab != null && selectedPlan != RolloutWavePlan.HOLD) "Next Wave" else "Promote Wave")
      }
      ForgeOutlinedButton(
        onClick = { onCloneRelease(release) },
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.testTag("wave_clone_template_button"),
      ) {
        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Clone Template")
      }
      ForgeOutlinedButton(
        onClick = onPromoteAllWaves,
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.testTag("wave_promote_all_button"),
      ) {
        Text("Advance All")
      }
      ForgeOutlinedButton(
        onClick = {
          val text =
            RolloutWavePlanner.formatWaveSchedule(
              plan = selectedPlan,
              releaseLabel = "${release.device}/${release.region.uppercase()} (${release.releaseId})",
              currentSlab = release.rolloutSlab,
            )
          clipboard.setText(AnnotatedString(text))
          scheduleCopied = true
        },
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.testTag("wave_copy_schedule_button"),
      ) {
        Text(if (scheduleCopied) "Copied Plan" else "Copy Plan")
      }
    }
  }
}
