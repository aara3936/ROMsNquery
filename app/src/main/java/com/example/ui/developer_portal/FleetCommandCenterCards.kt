package com.example.ui.developer_portal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ReleaseChannel
import com.example.data.model.UpgradePolicyTier
import com.example.domain.ChannelFunnelStage
import com.example.domain.DeviceModelScheduleSummary
import com.example.domain.FleetRomScheduleReport
import com.example.domain.FunnelTone
import com.example.domain.GrandModelStatus
import com.example.domain.PhaseState
import com.example.domain.RegionFleetAggregate
import com.example.domain.RegionRomScheduleRow
import com.example.domain.ScheduleActionItem
import com.example.domain.ScheduleQueryFilter
import com.example.domain.ScheduleQueueCategory
import com.example.domain.ScheduleSavedView
import com.example.domain.TrackLifecyclePlan
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeTextField
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusSlate
import com.example.ui.theme.StatusViolet
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.adaptiveSemanticInk

@Composable
private fun funnelToneColor(tone: FunnelTone): Color =
  when (tone) {
    FunnelTone.VIOLET -> StatusViolet
    FunnelTone.PRIMARY -> MaterialTheme.colorScheme.primary
    FunnelTone.AMBER -> StatusAmber
    FunnelTone.EMERALD -> StatusEmerald
    FunnelTone.CORAL -> StatusCoral
    FunnelTone.SLATE -> StatusSlate
  }

@Composable
private fun queueCategoryColor(category: ScheduleQueueCategory): Color =
  when (category) {
    ScheduleQueueCategory.HALTED_BLOCKED -> StatusCoral
    ScheduleQueueCategory.BUILD_NEEDED -> StatusAmber
    ScheduleQueueCategory.OPEN_BETA_EA -> StatusViolet
    ScheduleQueueCategory.READY_TO_RELEASE -> MaterialTheme.colorScheme.primary
    ScheduleQueueCategory.READY_TO_EXPAND -> StatusEmerald
  }

/**
 * Unified query, saved view, region, channel, and upgrade policy filter bar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleQueryFilterBar(
  filter: ScheduleQueryFilter,
  availableRegions: List<String>,
  onUpdateFilter: (ScheduleQueryFilter) -> Unit,
  modifier: Modifier = Modifier,
) {
  SectionCard(
    title = "Filter & Query Schedule",
    subtitle = "Search models, regions, builds, or tap a saved operational view",
    trailing = {
      val hasFilter =
        filter.searchQuery.isNotBlank() ||
          filter.regionCode != null ||
          filter.channel != null ||
          filter.policyTier != null ||
          filter.savedView != ScheduleSavedView.ALL
      if (hasFilter) {
        ForgeOutlinedButton(
          onClick = {
            onUpdateFilter(ScheduleQueryFilter(season = filter.season))
          },
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
          modifier = Modifier.testTag("schedule_clear_filters_button"),
        ) {
          Icon(Icons.Filled.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Reset", maxLines = 1, softWrap = false)
        }
      }
    },
    modifier = modifier.fillMaxWidth().testTag("schedule_query_filter_bar"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      ForgeTextField(
        value = filter.searchQuery,
        onValueChange = { onUpdateFilter(filter.copy(searchQuery = it)) },
        label = { Text("Search device, region, build, or patch date") },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
        trailingIcon =
          if (filter.searchQuery.isNotBlank()) {
            {
              ForgeIconButton(onClick = { onUpdateFilter(filter.copy(searchQuery = "")) }) {
                Icon(Icons.Filled.Clear, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
              }
            }
          } else null,
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("schedule_search_input"),
      )

      // Saved Views
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ScheduleSavedView.entries.forEach { view ->
          ForgeFilterChip(
            selected = filter.savedView == view,
            onClick = { onUpdateFilter(filter.copy(savedView = view)) },
            label = { Text(view.label, maxLines = 1, softWrap = false) },
            modifier = Modifier.testTag("schedule_saved_view_${view.name.lowercase()}"),
          )
        }
      }

      // Region + Channel + Policy compact rows
      if (availableRegions.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Region:",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          ForgeFilterChip(
            selected = filter.regionCode == null,
            onClick = { onUpdateFilter(filter.copy(regionCode = null)) },
            label = { Text("All", maxLines = 1, softWrap = false) },
          )
          availableRegions.forEach { code ->
            ForgeFilterChip(
              selected = filter.regionCode.equals(code, ignoreCase = true),
              onClick = {
                onUpdateFilter(
                  filter.copy(regionCode = if (filter.regionCode.equals(code, ignoreCase = true)) null else code)
                )
              },
              label = { Text(code.uppercase(), maxLines = 1, softWrap = false) },
            )
          }
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        listOf(ReleaseChannel.STABLE, ReleaseChannel.STAGED, ReleaseChannel.BETA).forEach { ch ->
          ForgeFilterChip(
            selected = filter.channel == ch,
            onClick = { onUpdateFilter(filter.copy(channel = if (filter.channel == ch) null else ch)) },
            label = { Text(ch.label, maxLines = 1, softWrap = false) },
          )
        }
        UpgradePolicyTier.entries.forEach { tier ->
          ForgeFilterChip(
            selected = filter.policyTier == tier,
            onClick = { onUpdateFilter(filter.copy(policyTier = if (filter.policyTier == tier) null else tier)) },
            label = { Text(tier.label, maxLines = 1, softWrap = false) },
          )
        }
      }
    }
  }
}

/**
 * Total Devices × Total Builds × Latest Build breakdown card for every region.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FleetRegionBreakdownCard(
  report: FleetRomScheduleReport,
  onSelectRegion: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val aggregates = report.regionAggregates
  val maxBuilds = aggregates.maxOfOrNull { it.totalBuilds }?.coerceAtLeast(1) ?: 1
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f

  SectionCard(
    title = "Fleet Summary by Region",
    subtitle = "${report.totalDevices} total device(s) • ${report.totalActiveRegions} active region(s) • ${report.totalReleases} build(s)",
    trailing = {
      StatusBadge(
        text = "${aggregates.size} regions",
        color = MaterialTheme.colorScheme.primary,
      )
    },
    modifier = modifier.fillMaxWidth().testTag("fleet_region_breakdown_card"),
  ) {
    if (aggregates.isEmpty()) {
      Text(
        text = "Add regions under the Regions tab to see per-region device and build totals.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      return@SectionCard
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      aggregates.forEachIndexed { idx, agg ->
        RegionAggregateRow(
          agg = agg,
          maxBuilds = maxBuilds,
          isDark = isDark,
          onClick = { onSelectRegion(agg.regionCode) },
        )
        if (idx < aggregates.lastIndex) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RegionAggregateRow(
  agg: RegionFleetAggregate,
  maxBuilds: Int,
  isDark: Boolean,
  onClick: () -> Unit,
) {
  val barFraction = (agg.totalBuilds.toFloat() / maxBuilds.toFloat()).coerceIn(0f, 1f)
  val accent =
    when {
      agg.haltedDevices > 0 -> StatusCoral
      agg.overdueDevices > 0 -> StatusAmber
      agg.rollingDevices > 0 -> MaterialTheme.colorScheme.primary
      agg.isActive -> StatusEmerald
      else -> StatusSlate
    }
  val accentInk = adaptiveSemanticInk(accent, isDark)

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onClick)
        .padding(vertical = 6.dp, horizontal = 4.dp)
        .testTag("region_aggregate_${agg.regionCode}"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
        Text(
          text = "${agg.regionCode.uppercase()} • ${agg.carrierTag}",
          style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "Latest: ${agg.latestBuild} • Patch: ${agg.latestPatch}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = "${agg.deviceCount} devs",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = TABULAR_NUMBERS),
          color = accentInk,
          maxLines = 1,
        )
        Text(
          text = "${agg.totalBuilds} build(s)",
          style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
    }

    // Proportional build count bar
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(8.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
    ) {
      if (agg.totalBuilds > 0) {
        Box(
          modifier =
            Modifier
              .fillMaxWidth(barFraction.coerceAtLeast(0.04f))
              .height(8.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(accent.copy(alpha = 0.9f)),
        )
      }
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (agg.liveDevices > 0) StatusBadge("${agg.liveDevices} Live", StatusEmerald)
      if (agg.rollingDevices > 0) StatusBadge("${agg.rollingDevices} Rolling", MaterialTheme.colorScheme.primary)
      if (agg.overdueDevices > 0) StatusBadge("${agg.overdueDevices} Due", StatusAmber)
      if (agg.haltedDevices > 0) StatusBadge("${agg.haltedDevices} Halted", StatusCoral)
      if (agg.effectiveOffsetDays > 0) StatusBadge("+${agg.effectiveOffsetDays}d offset", StatusViolet)
      if (agg.requiresCarrierCert) StatusBadge("Carrier Cert", StatusAmber)
      if (!agg.isActive) StatusBadge("Paused", StatusSlate)
    }
  }
}

/**
 * Horizontal Channel Funnel Bar Chart showing distribution across Beta, Early Access,
 * Canary, Rolling, Shipped, Build Needed, and Halted states.
 */
@Composable
fun ChannelFunnelCard(
  stages: List<ChannelFunnelStage>,
  modifier: Modifier = Modifier,
) {
  val maxCount = stages.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f

  SectionCard(
    title = "Release Lifecycle Funnel",
    subtitle = "Device-region slots across Beta, Early Access, waves, and shipped tracks",
    modifier = modifier.fillMaxWidth().testTag("channel_funnel_card"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      stages.forEach { stage ->
        val color = funnelToneColor(stage.tone)
        val ink = adaptiveSemanticInk(color, isDark)
        val fraction = (stage.count.toFloat() / maxCount.toFloat()).coerceIn(0f, 1f)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stage.label,
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = stage.count.toString(),
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = TABULAR_NUMBERS),
              color = if (stage.count > 0) ink else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
          ) {
            if (stage.count > 0) {
              Box(
                modifier =
                  Modifier
                    .fillMaxWidth(fraction.coerceAtLeast(0.05f))
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(color.copy(alpha = 0.88f)),
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Interactive Device × Region Heatmap Matrix. Tapping any cell displays its
 * horizontal Lifecycle Timeline (Gantt strip) with recommended dates & quick actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceRegionMatrixCard(
  summaries: List<DeviceModelScheduleSummary>,
  onPlanBuild: (String, String) -> Unit,
  onOpenRollout: (String) -> Unit,
  onOpenBetaGate: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val regionCodes =
    remember(summaries) {
      summaries.flatMap { s -> s.regionRows.map { it.regionCode } }.distinct()
    }
  var selectedKey by remember(summaries) {
    val first = summaries.firstOrNull()?.let { s -> s.regionRows.firstOrNull()?.let { "${s.device.codename}:${it.regionCode}" } }
    mutableStateOf(first)
  }
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f

  val selectedPair =
    remember(selectedKey, summaries) {
      val key = selectedKey ?: return@remember null
      summaries.firstNotNullOfOrNull { s ->
        s.regionRows.firstOrNull { r -> "${s.device.codename}:${r.regionCode}" == key }?.let { s to it }
      }
    }

  SectionCard(
    title = "Device × Region Matrix & Timeline",
    subtitle = "Tap any cell to inspect its lifecycle dates, Beta/EA windows & next wave",
    trailing = {
      StatusBadge("${summaries.size}×${regionCodes.size}", MaterialTheme.colorScheme.primary)
    },
    modifier = modifier.fillMaxWidth().testTag("device_region_matrix_card"),
  ) {
    if (summaries.isEmpty() || regionCodes.isEmpty()) {
      Text(
        text = "No matching device-region cells for the current filter.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      return@SectionCard
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      // Scrollable matrix table
      Column(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        // Header row
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "MODEL",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(108.dp),
          )
          regionCodes.forEach { code ->
            Text(
              text = code.uppercase(),
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
              maxLines = 1,
              modifier = Modifier.width(74.dp),
            )
          }
        }

        // Data rows
        summaries.forEach { summary ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Column(modifier = Modifier.width(108.dp)) {
              Text(
                text = summary.device.codename,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${summary.policyTier.defaultCadenceDays}d • ${summary.totalBuilds} bld",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
              )
            }
            regionCodes.forEach { code ->
              val row = summary.regionRows.firstOrNull { it.regionCode.equals(code, ignoreCase = true) }
              val cellKey = "${summary.device.codename}:$code"
              val isSelected = selectedKey == cellKey
              if (row == null) {
                Box(
                  modifier =
                    Modifier
                      .width(74.dp)
                      .heightIn(min = 48.dp)
                      .clip(RoundedCornerShape(8.dp))
                      .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)),
                  contentAlignment = Alignment.Center,
                ) {
                  Text("—", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
              } else {
                val cellColor = grandStatusColor(row.grandStatus)
                val ink = adaptiveSemanticInk(cellColor, isDark)
                val badgeLine =
                  when {
                    row.grandStatus == GrandModelStatus.HALTED -> "HALT"
                    row.readyToExpand -> "EXP ${row.latestRolloutPercent}%"
                    row.grandStatus == GrandModelStatus.ROLLING_OUT -> "${row.latestRolloutPercent}%"
                    row.closedBetaOpen -> "CB"
                    row.earlyAccessOpen -> "EA"
                    else -> row.grandStatus.shortCode
                  }
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = cellColor.copy(alpha = if (isSelected) 0.30f else if (isDark) 0.16f else 0.13f),
                  border =
                    BorderStroke(
                      width = if (isSelected) 2.dp else 1.dp,
                      color = if (isSelected) cellColor else cellColor.copy(alpha = 0.38f),
                    ),
                  modifier =
                    Modifier
                      .width(74.dp)
                      .heightIn(min = 48.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .clickable { selectedKey = cellKey }
                      .testTag("matrix_cell_${summary.device.codename}_$code"),
                ) {
                  Column(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                  ) {
                    Text(
                      text = badgeLine,
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = TABULAR_NUMBERS),
                      color = ink,
                      maxLines = 1,
                      softWrap = false,
                    )
                    Text(
                      text = row.latestBuild.take(6),
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Selected Cell Inspector + Horizontal Lifecycle Timeline (Gantt)
      selectedPair?.let { (summary, row) ->
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        SelectedCellLifecycleInspector(
          summary = summary,
          row = row,
          onPlanBuild = { onPlanBuild(summary.device.codename, row.regionCode) },
          onOpenRollout = { onOpenRollout(summary.device.codename) },
          onOpenBetaGate = onOpenBetaGate,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedCellLifecycleInspector(
  summary: DeviceModelScheduleSummary,
  row: RegionRomScheduleRow,
  onPlanBuild: () -> Unit,
  onOpenRollout: () -> Unit,
  onOpenBetaGate: () -> Unit,
) {
  val accent = grandStatusColor(row.grandStatus)
  val plan = row.lifecyclePlan
  LiquidGlassSurface(
    shape = ForgeShapeTokens.Small,
    cornerRadius = ForgeCornerRadius.Small,
    glowColor = accent,
    accentHighlighted = true,
    contentPadding = 12.dp,
    modifier = Modifier.fillMaxWidth().testTag("matrix_lifecycle_inspector"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text(
            text = "${summary.device.displayName} • ${row.regionCode.uppercase()}",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${row.policyTier.label} • ${row.totalBuilds} build(s) • Offset +${row.effectiveOffsetDays}d",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        StatusBadge(row.grandStatus.label, accent)
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        StatusBadge(
          text = if (row.closedBetaOpen) "CB Open" else "CB Locked",
          color = if (row.closedBetaOpen) StatusViolet else StatusSlate,
        )
        StatusBadge(
          text = if (row.earlyAccessOpen) "EA Open" else "EA Locked",
          color = if (row.earlyAccessOpen) MaterialTheme.colorScheme.primary else StatusSlate,
        )
        if (row.readyToExpand) {
          StatusBadge("Ready to Expand", StatusEmerald)
        }
        if (!row.hasFullFallback) {
          StatusBadge("No Full Fallback", StatusAmber)
        }
      }

      if (plan != null) {
        LifecycleTimelineGantt(plan = plan)
        Text(
          text =
            "Prep: ${plan.buildPrepDate} • CB: ${plan.closedBetaDate} • EA: ${plan.earlyAccessDate} • Stable: ${plan.stableTargetDate} • Expand: ${plan.nextWaveExpandDate}",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      // Release Safety Gateway checklist
      Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
          text = "Release Safety Gateway",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          GatewayPill("HTTPS / SHA", row.hasValidArtifact)
          GatewayPill("Full (*) Fallback", row.hasFullFallback)
          GatewayPill("No Halt", row.haltedCount == 0 && row.grandStatus != GrandModelStatus.HALTED)
          if (row.grandStatus == GrandModelStatus.ROLLING_OUT && plan != null) {
            GatewayPill("Soak ${row.soakDaysElapsed}/${plan.soakDaysRequired}d", row.soakDaysElapsed >= plan.soakDaysRequired)
          }
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        ForgeOutlinedButton(
          onClick = onPlanBuild,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier.testTag("inspector_build_button"),
        ) {
          Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Build ${row.regionCode.uppercase()}", maxLines = 1, softWrap = false)
        }
        ForgeOutlinedButton(
          onClick = onOpenRollout,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier.testTag("inspector_rollout_button"),
        ) {
          Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Rollouts", maxLines = 1, softWrap = false)
        }
        ForgeOutlinedButton(
          onClick = onOpenBetaGate,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier.testTag("inspector_beta_gate_button"),
        ) {
          Icon(Icons.Filled.HealthAndSafety, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Beta / EA Gate", maxLines = 1, softWrap = false)
        }
      }
    }
  }
}

@Composable
private fun GatewayPill(label: String, passed: Boolean) {
  val color = if (passed) StatusEmerald else StatusAmber
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val ink = adaptiveSemanticInk(color, isDark)
  Surface(
    shape = RoundedCornerShape(6.dp),
    color = color.copy(alpha = if (isDark) 0.14f else 0.12f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = if (passed) Icons.Filled.CheckCircle else Icons.Filled.Warning,
        contentDescription = if (passed) "Passed" else "Attention needed",
        tint = ink,
        modifier = Modifier.size(12.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = ink,
        maxLines = 1,
        softWrap = false,
      )
    }
  }
}

/**
 * Pure Compose Canvas horizontal lifecycle Gantt timeline with a "Today" vertical indicator & legend.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LifecycleTimelineGantt(
  plan: TrackLifecyclePlan,
  modifier: Modifier = Modifier,
) {
  val trackBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
  val todayColor = MaterialTheme.colorScheme.onSurface
  val primary = MaterialTheme.colorScheme.primary
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f

  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      TimelineLegendDot("Done", StatusEmerald)
      TimelineLegendDot("Active", primary)
      TimelineLegendDot("Upcoming", StatusViolet)
      TimelineLegendDot("Blocked", StatusCoral)
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.width(2.dp).height(10.dp).background(todayColor))
        Text("Today", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }

    plan.phases.forEach { phase ->
      val color =
        when (phase.state) {
          PhaseState.COMPLETED -> StatusEmerald
          PhaseState.ACTIVE -> primary
          PhaseState.BLOCKED -> StatusCoral
          PhaseState.UPCOMING -> StatusViolet.copy(alpha = 0.55f)
        }
      val ink = adaptiveSemanticInk(color, isDark)
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = phase.shortLabel,
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
          color = ink,
          modifier = Modifier.width(34.dp),
          maxLines = 1,
        )
        Canvas(modifier = Modifier.weight(1f).height(14.dp)) {
          val w = size.width
          val h = size.height
          val barTop = 2.dp.toPx()
          val barH = (h - 4.dp.toPx()).coerceAtLeast(2f)
          drawRoundRect(
            color = trackBg,
            topLeft = Offset(0f, barTop),
            size = Size(w, barH),
            cornerRadius = CornerRadius(barH / 2f, barH / 2f),
          )
          val startX = phase.startFraction.coerceIn(0f, 1f) * w
          val endX = phase.endFraction.coerceIn(phase.startFraction, 1f) * w
          val barW = (endX - startX).coerceAtLeast(8f).coerceAtMost(w - startX)
          if (barW > 0f) {
            drawRoundRect(
              color = color,
              topLeft = Offset(startX, barTop),
              size = Size(barW, barH),
              cornerRadius = CornerRadius(barH / 2f, barH / 2f),
            )
          }
          val todayX = plan.todayFraction.coerceIn(0f, 1f) * w
          drawLine(
            color = todayColor.copy(alpha = 0.85f),
            start = Offset(todayX, 0f),
            end = Offset(todayX, h),
            strokeWidth = 2.dp.toPx(),
          )
          drawCircle(
            color = todayColor,
            radius = 2.dp.toPx(),
            center = Offset(todayX, 2.dp.toPx()),
          )
        }
        Text(
          text = phase.dateLabel,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.End,
          modifier = Modifier.width(46.dp),
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun TimelineLegendDot(label: String, color: Color) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Box(modifier = Modifier.size(7.dp).clip(RoundedCornerShape(4.dp)).background(color))
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

/**
 * Prioritized "This Week's Release Queue" with one-tap advisory actions.
 */
@Composable
fun WeeklyReleaseQueueCard(
  items: List<ScheduleActionItem>,
  onPlanBuild: (String, String) -> Unit,
  onOpenRollout: (String) -> Unit,
  onOpenBetaGate: () -> Unit,
  totalUnfilteredCount: Int = items.size,
  modifier: Modifier = Modifier,
) {
  val badgeLabel =
    if (totalUnfilteredCount > items.size) "${items.size} of $totalUnfilteredCount"
    else "${items.size} task(s)"
  SectionCard(
    title = "This Week's Action Queue",
    subtitle = "Prioritized build, Beta/EA opening, release & wave expansion tasks",
    trailing = {
      StatusBadge(
        text = badgeLabel,
        color = if (items.any { it.category == ScheduleQueueCategory.HALTED_BLOCKED }) StatusCoral else MaterialTheme.colorScheme.primary,
      )
    },
    modifier = modifier.fillMaxWidth().testTag("weekly_release_queue_card"),
  ) {
    if (items.isEmpty()) {
      Text(
        text = "No urgent actions right now — all tracked devices and regions are healthy.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      return@SectionCard
    }

    val grouped = items.groupBy { it.category }.toSortedMap(compareBy { it.sortOrder })
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      grouped.forEach { (category, catItems) ->
        val color = queueCategoryColor(category)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            StatusBadge("${category.label} (${catItems.size})", color)
          }
          catItems.take(4).forEach { item ->
            LiquidGlassSurface(
              shape = ForgeShapeTokens.Small,
              cornerRadius = ForgeCornerRadius.Small,
              glowColor = color,
              contentPadding = 10.dp,
              modifier = Modifier.fillMaxWidth().testTag("queue_item_${item.id}"),
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = item.title,
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = item.detail,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "Target: ${item.recommendedDate}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  ForgeOutlinedButton(
                    onClick = {
                      when (item.category) {
                        ScheduleQueueCategory.BUILD_NEEDED -> onPlanBuild(item.deviceCodename, item.regionCode)
                        ScheduleQueueCategory.OPEN_BETA_EA -> onOpenBetaGate()
                        ScheduleQueueCategory.HALTED_BLOCKED,
                        ScheduleQueueCategory.READY_TO_RELEASE,
                        ScheduleQueueCategory.READY_TO_EXPAND -> onOpenRollout(item.deviceCodename)
                      }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                  ) {
                    Text(item.ctaLabel, maxLines = 1, softWrap = false)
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
