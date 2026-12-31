package com.example.ui.developer_portal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.domain.DeviceModelScheduleSummary
import com.example.domain.FleetRomScheduleReport
import com.example.domain.GrandModelStatus
import com.example.domain.RegionRomScheduleRow
import com.example.domain.RomSeason
import com.example.domain.WaveDistributionBucket
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.ForgeOutlinedButton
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
fun grandStatusColor(status: GrandModelStatus): Color =
  when (status) {
    GrandModelStatus.UP_TO_DATE -> StatusEmerald
    GrandModelStatus.ROLLING_OUT -> MaterialTheme.colorScheme.primary
    GrandModelStatus.SCHEDULED -> StatusViolet
    GrandModelStatus.ACTION_NEEDED -> StatusAmber
    GrandModelStatus.HALTED -> StatusCoral
    GrandModelStatus.NO_BUILD -> StatusSlate
  }

/**
 * Fleet-wide Regional ROM Health Graph, Season Filter, Wave Distribution Chart,
 * and proactive engineering suggestions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FleetStatusGraphCard(
  report: FleetRomScheduleReport,
  selectedSeason: RomSeason,
  onSelectSeason: (RomSeason) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val segments =
    listOf(
      StatusSegment("Up to Date", report.totalLiveCount, StatusEmerald),
      StatusSegment("Rolling", report.totalRollingCount, MaterialTheme.colorScheme.primary),
      StatusSegment("Scheduled", report.totalScheduledCount, StatusViolet),
      StatusSegment("Build Needed", report.totalActionNeededCount, StatusAmber),
      StatusSegment("Halted", report.totalHaltedCount, StatusCoral),
    )

  SectionCard(
    title = "NextOS Release Atlas",
    subtitle = "Season ${report.season.displayLabel} • Current cycle: ${report.currentSeason.shortLabel}",
    trailing = {
      StatusBadge(
        text = "${report.totalReleases} builds",
        color = MaterialTheme.colorScheme.primary,
      )
    },
    modifier = modifier.fillMaxWidth().testTag("fleet_schedule_graph_card"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
      // Season / Cycle switcher
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        RomSeason.entries.forEach { season ->
          ForgeFilterChip(
            selected = selectedSeason == season,
            onClick = { onSelectSeason(season) },
            label = {
              Text(
                text = if (season == report.currentSeason) "${season.shortLabel} (Now)" else season.shortLabel,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                softWrap = false,
              )
            },
            modifier = Modifier.testTag("season_chip_${season.name.lowercase()}"),
          )
        }
      }

      // 2x2 Summary strip with clean non-wrapping labels
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ScheduleMetricPill("Ongoing", report.totalOngoing.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
          ScheduleMetricPill("Shipped", report.totalShipped.toString(), StatusEmerald, Modifier.weight(1f))
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ScheduleMetricPill("Build Needed", report.totalBuildNeeded.toString(), StatusAmber, Modifier.weight(1f))
          ScheduleMetricPill("Halted", report.totalHaltedCount.toString(), StatusCoral, Modifier.weight(1f))
        }
      }

      // Stacked horizontal coverage bar
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Regional Coverage Breakdown",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        StackedStatusBar(
          segments = segments,
          modifier = Modifier.fillMaxWidth().height(14.dp),
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          segments.forEach { seg ->
            val ink = adaptiveSemanticInk(seg.color, isDark)
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Box(
                modifier = Modifier.size(8.dp).clip(CircleShape).background(seg.color),
              )
              Text(
                text = "${seg.label} (${seg.count})",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
                color = if (seg.count > 0) ink else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
              )
            }
          }
        }
      }

      // Rollout Wave Distribution Bar Chart
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Rollout Wave Distribution",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        WaveDistributionBarChart(
          buckets = report.waveBuckets,
          modifier = Modifier.fillMaxWidth(),
        )
      }

      // Smart proactive suggestions
      if (report.topSuggestions.isNotEmpty()) {
        LiquidGlassSurface(
          shape = ForgeShapeTokens.Small,
          cornerRadius = ForgeCornerRadius.Small,
          glowColor = MaterialTheme.colorScheme.primary,
          contentPadding = 12.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Lightbulb,
                contentDescription = null,
                tint = StatusAmber,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = "Suggested Next Actions",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            report.topSuggestions.forEach { tip ->
              Text(
                text = "• $tip",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Per-model schedule overview showing Next Build Needed, Ongoing (Season),
 * Already Shipped, Latest Grand Status, regional coverage graph, and expandable region matrix.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceScheduleOverviewCard(
  summary: DeviceModelScheduleSummary,
  onPlanBuild: (String, String?) -> Unit,
  onOpenRollout: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val accent = grandStatusColor(summary.grandStatus)
  val dev = summary.device
  val segments =
    listOf(
      StatusSegment("Live", summary.liveRegionCount, StatusEmerald),
      StatusSegment("Rolling", summary.rollingOutRegionCount, MaterialTheme.colorScheme.primary),
      StatusSegment("Scheduled", summary.scheduledRegionCount, StatusViolet),
      StatusSegment("Needed", summary.actionNeededRegionCount + summary.missingRegionCount, StatusAmber),
      StatusSegment("Halted", summary.haltedRegionCount, StatusCoral),
    )

  SectionCard(
    title = dev.displayName,
    subtitle = "${dev.codename} • ${dev.policyTier.label} • ${summary.totalBuilds} build(s) • ${summary.totalRegions} region(s)",
    trailing = {
      StatusBadge(
        text = summary.grandStatus.label,
        color = accent,
      )
    },
    badges = {
      StatusBadge("${dev.majorOsSupportCount} OS / ${dev.securitySupportYears}y sec", MaterialTheme.colorScheme.secondary)
      if (summary.readyToExpandCount > 0) {
        StatusBadge("${summary.readyToExpandCount} Ready to Expand", StatusEmerald)
      }
      if (summary.openBetaRegionCount > 0) {
        StatusBadge("${summary.openBetaRegionCount} Beta/EA Open", StatusViolet)
      }
      summary.eolDaysRemaining?.let { days ->
        if (days <= 90) {
          StatusBadge(
            text = if (days < 0) "EOL Passed" else "EOL in ${days}d",
            color = if (days < 0) StatusCoral else StatusAmber,
          )
        }
      }
    },
    accentColor = accent,
    modifier = modifier.fillMaxWidth().testTag("device_schedule_card_${dev.codename}"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      StackedStatusBar(
        segments = segments,
        modifier = Modifier.fillMaxWidth().height(10.dp),
      )

      // 2x2 structured schedule grid (clean separation, zero overlapping text)
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ScheduleDetailTile(
            label = "NEXT BUILD NEEDED",
            value = summary.nextBuildDueSummary,
            accent = if (summary.actionNeededRegionCount + summary.missingRegionCount > 0) StatusAmber else StatusEmerald,
            modifier = Modifier.weight(1f),
          )
          ScheduleDetailTile(
            label = "ONGOING (SEASON)",
            value =
              if (summary.ongoingReleases.isEmpty()) "No active wave"
              else "${summary.ongoingReleases.size} build(s) active",
            accent = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ScheduleDetailTile(
            label = "ALREADY SHIPPED",
            value =
              if (summary.shippedReleases.isEmpty()) "0 completed"
              else "${summary.shippedReleases.size} completed",
            accent = StatusEmerald,
            modifier = Modifier.weight(1f),
          )
          ScheduleDetailTile(
            label = "LATEST BUILD",
            value = summary.latestBuildSummary,
            accent = accent,
            modifier = Modifier.weight(1f),
          )
        }
      }

      // Quick Actions
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ForgeOutlinedButton(
          onClick = { onPlanBuild(dev.codename, null) },
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier.testTag("schedule_build_${dev.codename}"),
        ) {
          Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Build Update", maxLines = 1, softWrap = false)
        }
        ForgeOutlinedButton(
          onClick = { onOpenRollout(dev.codename) },
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier.testTag("schedule_rollout_${dev.codename}"),
        ) {
          Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("View Rollouts", maxLines = 1, softWrap = false)
        }
      }

      if (summary.suggestions.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
          summary.suggestions.take(2).forEach { tip ->
            Text(
              text = "• $tip",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      if (summary.regionRows.isNotEmpty()) {
        CollapsibleSection(
          title = "Regional Schedule Details (${summary.regionRows.size})",
          subtitle = "Patch level, ongoing wave, shipped history & due window per region",
          badgeText = "${summary.liveRegionCount}/${summary.totalRegions} LIVE",
          badgeColor = accent,
          initiallyExpanded = false,
          testTag = "schedule_regions_toggle_${dev.codename}",
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            summary.regionRows.forEachIndexed { idx, row ->
              RegionScheduleRowView(
                row = row,
                onBuildRegion = { onPlanBuild(dev.codename, row.regionCode) },
              )
              if (idx < summary.regionRows.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
              }
            }
          }
        }
      }
    }
  }
}

/**
 * Clean, spacious Device Profile Card for the Devices management tab.
 * Eliminates cramped text collisions while exposing hardware details and Grand Status.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceModelDetailCard(
  summary: DeviceModelScheduleSummary,
  onEdit: () -> Unit,
  onPlanBuild: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val dev = summary.device
  val accent = grandStatusColor(summary.grandStatus)
  val segments =
    listOf(
      StatusSegment("Live", summary.liveRegionCount, StatusEmerald),
      StatusSegment("Rolling", summary.rollingOutRegionCount, MaterialTheme.colorScheme.primary),
      StatusSegment("Scheduled", summary.scheduledRegionCount, StatusViolet),
      StatusSegment("Needed", summary.actionNeededRegionCount + summary.missingRegionCount, StatusAmber),
      StatusSegment("Halted", summary.haltedRegionCount, StatusCoral),
    )

  LiquidGlassSurface(
    modifier = modifier.fillMaxWidth().testTag("device_detail_card_${dev.codename}"),
    shape = ForgeShapeTokens.Medium,
    cornerRadius = ForgeCornerRadius.Medium,
    glowColor = accent,
    contentPadding = 14.dp,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = dev.displayName,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${dev.codename} • ${dev.soc}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        StatusBadge(text = summary.grandStatus.label, color = accent)
      }

      StackedStatusBar(
        segments = segments,
        modifier = Modifier.fillMaxWidth().height(7.dp),
      )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        StatusBadge(dev.policyTier.label, StatusViolet)
        StatusBadge("${summary.totalBuilds} builds", MaterialTheme.colorScheme.secondary)
        StatusBadge(dev.partitionNotes.ifBlank { "A/B" }, MaterialTheme.colorScheme.primary)
        StatusBadge(
          text = if (dev.dynamicPartitions) "Dynamic" else "Static",
          color = if (dev.dynamicPartitions) StatusEmerald else StatusSlate,
        )
        StatusBadge(
          text = "${summary.liveRegionCount}/${summary.totalRegions} Live",
          color = if (summary.totalRegions > 0 && summary.liveRegionCount == summary.totalRegions) StatusEmerald else StatusAmber,
        )
        summary.eolDaysRemaining?.let { days ->
          if (days <= 90) {
            StatusBadge(if (days < 0) "EOL" else "EOL ${days}d", if (days < 0) StatusCoral else StatusAmber)
          }
        }
        dev.aliases.take(2).forEach { alias ->
          StatusBadge("Alias: $alias", MaterialTheme.colorScheme.secondary)
        }
        if (dev.defaultCarrierSku.isNotBlank()) {
          StatusBadge("SKU: ${dev.defaultCarrierSku}", MaterialTheme.colorScheme.secondary)
        }
      }

      Text(
        text = "Next: ${summary.nextBuildDueSummary} • Latest: ${summary.latestBuildSummary}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        ForgeOutlinedButton(
          onClick = onPlanBuild,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier.testTag("build_device_${dev.codename}"),
        ) {
          Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Build ROM", maxLines = 1, softWrap = false)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
          ForgeIconButton(
            onClick = onEdit,
            modifier = Modifier.testTag("edit_device_${dev.codename}"),
          ) {
            Icon(Icons.Filled.Edit, contentDescription = "Edit ${dev.codename}", modifier = Modifier.size(20.dp))
          }
          ForgeIconButton(
            onClick = onDelete,
            glowColor = StatusCoral,
            modifier = Modifier.testTag("delete_device_${dev.codename}"),
          ) {
            Icon(
              Icons.Filled.Delete,
              contentDescription = "Permanently delete ${dev.codename}",
              tint = StatusCoral,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun RegionScheduleRowView(
  row: RegionRomScheduleRow,
  onBuildRegion: () -> Unit,
) {
  val accent = grandStatusColor(row.grandStatus)
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val dueInk = if (row.nextBuildUrgent) adaptiveSemanticInk(StatusAmber, isDark) else MaterialTheme.colorScheme.onSurfaceVariant

  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
        Text(
          text = "${row.regionCode.uppercase()} • ${row.carrierTag}",
          style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "Build: ${row.latestBuild} • Patch: ${row.latestPatch}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      StatusBadge(text = row.grandStatus.label, color = accent)
    }

    Text(
      text = "Schedule: ${row.nextBuildDueLabel} • ${row.totalBuilds} build(s)${if (row.effectiveOffsetDays > 0) " • +${row.effectiveOffsetDays}d offset" else ""}",
      style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (row.nextBuildUrgent) FontWeight.SemiBold else FontWeight.Normal),
      color = dueInk,
    )
    Text(
      text = "Ongoing: ${row.ongoingSummary} • Shipped: ${row.shippedSummary}",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (row.readyToExpand || row.closedBetaOpen || row.earlyAccessOpen || row.requiresCarrierCert) {
      val tags = buildList {
        if (row.readyToExpand) add("Ready to expand (${row.soakDaysElapsed}d soak)")
        if (row.closedBetaOpen) add("Closed Beta OPEN")
        if (row.earlyAccessOpen) add("Early Access OPEN")
        if (row.requiresCarrierCert) add("Carrier cert required")
      }
      Text(
        text = tags.joinToString(" • "),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
        color = adaptiveSemanticInk(if (row.readyToExpand) StatusEmerald else StatusViolet, isDark),
      )
    }
    if (row.nextBuildUrgent || !row.hasFullFallback) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        ForgeOutlinedButton(
          onClick = onBuildRegion,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        ) {
          Text("Build ${row.regionCode.uppercase()}", maxLines = 1, softWrap = false)
        }
      }
    }
  }
}

private data class StatusSegment(
  val label: String,
  val count: Int,
  val color: Color,
)

@Composable
private fun StackedStatusBar(
  segments: List<StatusSegment>,
  modifier: Modifier = Modifier,
) {
  val total = segments.sumOf { it.count }.coerceAtLeast(1)
  val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
  val hasData = segments.any { it.count > 0 }

  Canvas(modifier = modifier.clip(RoundedCornerShape(8.dp))) {
    val w = size.width
    val h = size.height
    drawRoundRect(
      color = trackColor,
      topLeft = Offset.Zero,
      size = Size(w, h),
      cornerRadius = CornerRadius(h / 2f, h / 2f),
    )
    if (!hasData) return@Canvas
    val gap = 2.dp.toPx()
    var x = 0f
    segments.filter { it.count > 0 }.forEach { seg ->
      val segWidth = (seg.count.toFloat() / total.toFloat()) * w
      val drawW = (segWidth - gap).coerceAtLeast(4f).coerceAtMost(w - x)
      if (drawW > 0f) {
        drawRoundRect(
          color = seg.color,
          topLeft = Offset(x, 0f),
          size = Size(drawW, h),
          cornerRadius = CornerRadius(h / 3f, h / 3f),
        )
      }
      x += segWidth
    }
  }
}

@Composable
private fun WaveDistributionBarChart(
  buckets: List<WaveDistributionBucket>,
  modifier: Modifier = Modifier,
) {
  val maxVal = buckets.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val primary = MaterialTheme.colorScheme.primary

  Row(
    modifier = modifier.fillMaxWidth().padding(top = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.Bottom,
  ) {
    buckets.forEach { bucket ->
      val barColor =
        when (bucket.label) {
          "100%" -> StatusEmerald
          "Halted" -> StatusCoral
          "0–5%", "6–25%" -> StatusAmber
          else -> primary
        }
      val fraction = (bucket.count.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
      val ink = adaptiveSemanticInk(barColor, isDark)
      Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = bucket.count.toString(),
          style =
            MaterialTheme.typography.labelSmall.copy(
              fontWeight = FontWeight.Bold,
              fontFeatureSettings = TABULAR_NUMBERS,
            ),
          color = if (bucket.count > 0) ink else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(64.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
          contentAlignment = Alignment.BottomCenter,
        ) {
          val barHeight = (64f * fraction).coerceAtLeast(if (bucket.count > 0) 6f else 0f)
          if (barHeight > 0f) {
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .height(barHeight.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(barColor.copy(alpha = 0.88f)),
            )
          }
        }
        Text(
          text = bucket.label,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun ScheduleMetricPill(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val ink = adaptiveSemanticInk(accent, isDark)
  LiquidGlassSurface(
    modifier = modifier,
    shape = ForgeShapeTokens.Small,
    cornerRadius = ForgeCornerRadius.Small,
    glowColor = accent,
    contentPadding = 10.dp,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = value,
        style =
          MaterialTheme.typography.titleLarge.copy(
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = TABULAR_NUMBERS,
          ),
        color = ink,
        maxLines = 1,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun ScheduleDetailTile(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val ink = adaptiveSemanticInk(accent, isDark)
  LiquidGlassSurface(
    modifier = modifier,
    shape = ForgeShapeTokens.Small,
    cornerRadius = ForgeCornerRadius.Small,
    glowColor = accent,
    contentPadding = 10.dp,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
