package com.example.domain

import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.ScheduleMode
import com.example.data.model.TrackControlState
import com.example.data.model.UpgradePolicyTier
import com.example.ui.StagedManifest
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

enum class GrandModelStatus(val label: String, val shortCode: String) {
  UP_TO_DATE("Up to Date", "LIVE"),
  ROLLING_OUT("Rolling Out", "WAVE"),
  SCHEDULED("Scheduled", "SCHED"),
  ACTION_NEEDED("Build Needed", "DUE"),
  HALTED("Halted", "HALT"),
  NO_BUILD("No Build", "NONE"),
}

enum class RomSeason(val shortLabel: String, val displayLabel: String, val months: Set<Int>) {
  ALL("All", "All Seasons", emptySet()),
  Q1("Q1", "Q1 (Jan–Mar)", setOf(1, 2, 3)),
  Q2("Q2", "Q2 (Apr–Jun)", setOf(4, 5, 6)),
  Q3("Q3", "Q3 (Jul–Sep)", setOf(7, 8, 9)),
  Q4("Q4", "Q4 (Oct–Dec)", setOf(10, 11, 12));

  fun matchesMonth(month1Based: Int): Boolean =
    this == ALL || month1Based in months

  companion object {
    fun forMillis(epochMillis: Long): RomSeason {
      val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = epochMillis }
      val month = cal.get(Calendar.MONTH) + 1
      return entries.firstOrNull { it != ALL && month in it.months } ?: Q1
    }
  }
}

enum class ScheduleSavedView(val label: String) {
  ALL("All"),
  OVERDUE("Overdue"),
  READY_TO_EXPAND("Ready to Expand"),
  ACTIVE_BETA("Active Beta/EA"),
  MISSING_FALLBACK("Missing Fallback"),
  HALTED("Halted"),
}

enum class ScheduleQueueCategory(val label: String, val sortOrder: Int) {
  HALTED_BLOCKED("Halted / Blocked", 0),
  BUILD_NEEDED("Build Needed", 1),
  OPEN_BETA_EA("Open Beta / Early Access", 2),
  READY_TO_RELEASE("Ready to Release", 3),
  READY_TO_EXPAND("Ready to Expand", 4),
}

enum class FunnelTone {
  VIOLET,
  PRIMARY,
  AMBER,
  EMERALD,
  CORAL,
  SLATE,
}

data class WaveDistributionBucket(
  val label: String,
  val count: Int,
)

data class ChannelFunnelStage(
  val label: String,
  val count: Int,
  val tone: FunnelTone,
)

data class RegionFleetAggregate(
  val regionCode: String,
  val carrierTag: String,
  val isActive: Boolean,
  val effectiveOffsetDays: Int,
  val requiresCarrierCert: Boolean,
  val deviceCount: Int,
  val totalBuilds: Int,
  val liveDevices: Int,
  val rollingDevices: Int,
  val scheduledDevices: Int,
  val haltedDevices: Int,
  val overdueDevices: Int,
  val latestBuild: String,
  val latestPatch: String,
)

data class LifecyclePhaseSpan(
  val label: String,
  val shortLabel: String,
  val dateLabel: String,
  val startFraction: Float,
  val endFraction: Float,
  val state: PhaseState,
)

enum class PhaseState {
  COMPLETED,
  ACTIVE,
  UPCOMING,
  BLOCKED,
}

data class TrackLifecyclePlan(
  val deviceCodename: String,
  val regionCode: String,
  val buildPrepDate: String,
  val closedBetaDate: String,
  val earlyAccessDate: String,
  val stableTargetDate: String,
  val nextWaveExpandDate: String,
  val todayFraction: Float,
  val soakDaysElapsed: Int,
  val soakDaysRequired: Int,
  val readyToExpand: Boolean,
  val nextWaveLabel: String,
  val phases: List<LifecyclePhaseSpan>,
)

data class ScheduleActionItem(
  val id: String,
  val category: ScheduleQueueCategory,
  val deviceCodename: String,
  val regionCode: String,
  val title: String,
  val detail: String,
  val recommendedDate: String,
  val ctaLabel: String,
)

data class ScheduleQueryFilter(
  val season: RomSeason = RomSeason.ALL,
  val regionCode: String? = null,
  val channel: ReleaseChannel? = null,
  val policyTier: UpgradePolicyTier? = null,
  val savedView: ScheduleSavedView = ScheduleSavedView.ALL,
  val searchQuery: String = "",
)

data class RegionRomScheduleRow(
  val regionCode: String,
  val carrierTag: String,
  val isRegionActive: Boolean,
  val grandStatus: GrandModelStatus,
  val latestBuild: String,
  val latestPatch: String,
  val latestRolloutPercent: Int,
  val nextBuildDueLabel: String,
  val nextBuildUrgent: Boolean,
  val ongoingCount: Int,
  val ongoingSummary: String,
  val shippedCount: Int,
  val shippedSummary: String,
  val haltedCount: Int,
  val hasFullFallback: Boolean,
  val latestRelease: OtaRelease?,
  // Policy & Lifecycle intelligence
  val policyTier: UpgradePolicyTier = UpgradePolicyTier.MONTHLY_30,
  val cadenceDays: Int = 30,
  val effectiveOffsetDays: Int = 0,
  val requiresCarrierCert: Boolean = false,
  val totalBuilds: Int = 0,
  val daysToStableTarget: Int? = null,
  val closedBetaOpen: Boolean = false,
  val earlyAccessOpen: Boolean = false,
  val soakDaysElapsed: Int = 0,
  val readyToExpand: Boolean = false,
  val hasValidArtifact: Boolean = false,
  val channelsPresent: Set<ReleaseChannel> = emptySet(),
  val eolDaysRemaining: Int? = null,
  val lifecyclePlan: TrackLifecyclePlan? = null,
)

data class DeviceModelScheduleSummary(
  val device: DeviceRegistryEntry,
  val grandStatus: GrandModelStatus,
  val regionRows: List<RegionRomScheduleRow>,
  val liveRegionCount: Int,
  val rollingOutRegionCount: Int,
  val scheduledRegionCount: Int,
  val actionNeededRegionCount: Int,
  val haltedRegionCount: Int,
  val missingRegionCount: Int,
  val ongoingReleases: List<OtaRelease>,
  val shippedReleases: List<OtaRelease>,
  val nextBuildDueSummary: String,
  val latestBuildSummary: String,
  val suggestions: List<String>,
  val policyTier: UpgradePolicyTier = device.policyTier,
  val cadenceDays: Int = device.cadenceDays,
  val totalBuilds: Int = 0,
  val eolDaysRemaining: Int? = null,
  val readyToExpandCount: Int = 0,
  val openBetaRegionCount: Int = 0,
) {
  val totalRegions: Int get() = regionRows.size
  val coverageFraction: Float
    get() = if (totalRegions == 0) 0f else (liveRegionCount + rollingOutRegionCount).toFloat() / totalRegions.toFloat()
}

data class FleetRomScheduleReport(
  val season: RomSeason,
  val currentSeason: RomSeason,
  val deviceSummaries: List<DeviceModelScheduleSummary>,
  val waveBuckets: List<WaveDistributionBucket>,
  val totalReleases: Int,
  val totalLiveCount: Int,
  val totalRollingCount: Int,
  val totalScheduledCount: Int,
  val totalHaltedCount: Int,
  val totalActionNeededCount: Int,
  val totalDraftCount: Int,
  val totalOngoing: Int,
  val totalShipped: Int,
  val totalBuildNeeded: Int,
  val topSuggestions: List<String>,
  val totalDevices: Int = deviceSummaries.size,
  val totalActiveRegions: Int = 0,
  val regionAggregates: List<RegionFleetAggregate> = emptyList(),
  val channelFunnel: List<ChannelFunnelStage> = emptyList(),
  val actionQueue: List<ScheduleActionItem> = emptyList(),
) {
  /** Applies interactive query, channel, policy tier, region, and saved view filters. */
  fun filterSummaries(filter: ScheduleQueryFilter): List<DeviceModelScheduleSummary> {
    val q = filter.searchQuery.trim().lowercase(Locale.US)
    val regionFilter = filter.regionCode?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }

    return deviceSummaries.mapNotNull { summary ->
      if (filter.policyTier != null && summary.policyTier != filter.policyTier) return@mapNotNull null

      val matchingRows =
        summary.regionRows.filter { row ->
          val regionOk = regionFilter == null || row.regionCode.equals(regionFilter, ignoreCase = true)
          val channelOk =
            filter.channel == null ||
              row.channelsPresent.contains(filter.channel) ||
              (filter.channel == ReleaseChannel.BETA && row.closedBetaOpen) ||
              (filter.channel == ReleaseChannel.STAGED && row.earlyAccessOpen)
          val viewOk =
            when (filter.savedView) {
              ScheduleSavedView.ALL -> true
              ScheduleSavedView.OVERDUE -> row.nextBuildUrgent
              ScheduleSavedView.READY_TO_EXPAND -> row.readyToExpand
              ScheduleSavedView.ACTIVE_BETA -> row.closedBetaOpen || row.earlyAccessOpen
              ScheduleSavedView.MISSING_FALLBACK -> !row.hasFullFallback
              ScheduleSavedView.HALTED -> row.haltedCount > 0 || row.grandStatus == GrandModelStatus.HALTED
            }
          val queryOk =
            q.isEmpty() ||
              summary.device.codename.lowercase(Locale.US).contains(q) ||
              summary.device.displayName.lowercase(Locale.US).contains(q) ||
              summary.device.soc.lowercase(Locale.US).contains(q) ||
              row.regionCode.lowercase(Locale.US).contains(q) ||
              row.carrierTag.lowercase(Locale.US).contains(q) ||
              row.latestBuild.lowercase(Locale.US).contains(q) ||
              row.latestPatch.lowercase(Locale.US).contains(q)
          regionOk && channelOk && viewOk && queryOk
        }

      if (matchingRows.isEmpty() && (regionFilter != null || filter.channel != null || filter.savedView != ScheduleSavedView.ALL || q.isNotEmpty())) {
        return@mapNotNull null
      }
      summary
    }
  }

  /** Keeps the prioritized Weekly Action Queue synchronized with active filters. */
  fun filterActionQueue(filter: ScheduleQueryFilter): List<ScheduleActionItem> {
    val q = filter.searchQuery.trim().lowercase(Locale.US)
    val regionFilter = filter.regionCode?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }
    val tierDevices =
      if (filter.policyTier != null) {
        deviceSummaries.filter { it.policyTier == filter.policyTier }.map { it.device.codename.lowercase(Locale.US) }.toSet()
      } else null

    return actionQueue.filter { item ->
      val devOk = tierDevices == null || item.deviceCodename.lowercase(Locale.US) in tierDevices
      val regOk = regionFilter == null || item.regionCode.equals(regionFilter, ignoreCase = true)
      val viewOk =
        when (filter.savedView) {
          ScheduleSavedView.ALL -> true
          ScheduleSavedView.OVERDUE -> item.category == ScheduleQueueCategory.BUILD_NEEDED
          ScheduleSavedView.READY_TO_EXPAND -> item.category == ScheduleQueueCategory.READY_TO_EXPAND
          ScheduleSavedView.ACTIVE_BETA -> item.category == ScheduleQueueCategory.OPEN_BETA_EA
          ScheduleSavedView.MISSING_FALLBACK -> item.id.startsWith("init-") || item.detail.contains("Full", ignoreCase = true)
          ScheduleSavedView.HALTED -> item.category == ScheduleQueueCategory.HALTED_BLOCKED
        }
      val queryOk =
        q.isEmpty() ||
          item.deviceCodename.lowercase(Locale.US).contains(q) ||
          item.regionCode.lowercase(Locale.US).contains(q) ||
          item.title.lowercase(Locale.US).contains(q) ||
          item.detail.lowercase(Locale.US).contains(q)
      devOk && regOk && viewOk && queryOk
    }
  }
}

/**
 * Policy-aware planner computing regional ROM schedule structure, upgrade policy timelines,
 * Beta/Early Access triggers, wave soak readiness, fleet-to-region aggregates, channel funnel,
 * weekly action queue, and personalized engineering suggestions.
 */
object RegionalRomSchedulePlanner {

  private const val DAY_MS = 86_400_000L

  fun buildReport(
    devices: List<DeviceRegistryEntry>,
    regions: List<RegionRegistryEntry>,
    manifests: Collection<StagedManifest>,
    season: RomSeason = RomSeason.ALL,
    nowMillis: Long = System.currentTimeMillis(),
    cadenceDays: Int = 30,
    trackControls: List<TrackControlState> = emptyList(),
  ): FleetRomScheduleReport {
    val activeSeason = RomSeason.forMillis(nowMillis)
    val allReleases = manifests.flatMap { it.releases }
    val seasonReleases = allReleases.filter { matchesSeason(it, season) }
    val trackMap = trackControls.associateBy { it.key() }

    val deviceSummaries =
      devices.map { dev ->
        buildDeviceSummary(
          device = dev,
          regions = regions,
          allDeviceReleases =
            allReleases.filter { rel ->
              rel.device.equals(dev.codename, ignoreCase = true) ||
                dev.aliases.any { alias -> alias.equals(rel.device, ignoreCase = true) }
            },
          season = season,
          nowMillis = nowMillis,
          fallbackCadenceDays = cadenceDays,
          trackMap = trackMap,
        )
      }

    var wave0to5 = 0
    var wave5to25 = 0
    var wave25to50 = 0
    var wave50to99 = 0
    var wave100 = 0
    var haltedOrPaused = 0
    var draftCount = 0
    var scheduledCount = 0

    for (rel in seasonReleases) {
      val end = rel.rolloutSlab.endPercent.coerceIn(0, 100)
      val isHalted = rel.halted || rel.status == ReleaseStatus.HALTED || rel.status == ReleaseStatus.PAUSED
      val isScheduled =
        rel.status == ReleaseStatus.SCHEDULED ||
          (rel.scheduleMode == ScheduleMode.SCHEDULED && isFuture(rel.publishAt, nowMillis))
      when {
        isHalted -> haltedOrPaused++
        rel.status == ReleaseStatus.DRAFT -> draftCount++
        isScheduled -> scheduledCount++
        rel.status.isPublished && end >= 100 -> wave100++
        rel.status.isPublished && end > 50 -> wave50to99++
        rel.status.isPublished && end > 25 -> wave25to50++
        rel.status.isPublished && end > 5 -> wave5to25++
        rel.status.isPublished -> wave0to5++
        else -> wave100++
      }
    }

    val waveBuckets =
      listOf(
        WaveDistributionBucket("0–5%", wave0to5),
        WaveDistributionBucket("6–25%", wave5to25),
        WaveDistributionBucket("26–50%", wave25to50),
        WaveDistributionBucket("51–99%", wave50to99),
        WaveDistributionBucket("100%", wave100),
        WaveDistributionBucket("Halted", haltedOrPaused),
      )

    val allRows = deviceSummaries.flatMap { it.regionRows }
    val totalLive = deviceSummaries.sumOf { it.liveRegionCount }
    val totalRolling = deviceSummaries.sumOf { it.rollingOutRegionCount }
    val totalScheduled = deviceSummaries.sumOf { it.scheduledRegionCount }
    val totalHalted = deviceSummaries.sumOf { it.haltedRegionCount }
    val totalActionNeeded = deviceSummaries.sumOf { it.actionNeededRegionCount + it.missingRegionCount }
    val totalOngoing = deviceSummaries.sumOf { it.ongoingReleases.size }
    val totalShipped = deviceSummaries.sumOf { it.shippedReleases.size }
    val totalBuildNeeded = allRows.count { it.nextBuildUrgent }

    val channelFunnel =
      listOf(
        ChannelFunnelStage(
          label = "Closed Beta Open",
          count = allRows.count { it.closedBetaOpen },
          tone = FunnelTone.VIOLET,
        ),
        ChannelFunnelStage(
          label = "Early Access Open",
          count = allRows.count { it.earlyAccessOpen },
          tone = FunnelTone.PRIMARY,
        ),
        ChannelFunnelStage(
          label = "Canary (0–5%)",
          count = allRows.count { it.grandStatus == GrandModelStatus.ROLLING_OUT && it.latestRolloutPercent <= 5 },
          tone = FunnelTone.AMBER,
        ),
        ChannelFunnelStage(
          label = "Rolling (6–99%)",
          count = allRows.count { it.grandStatus == GrandModelStatus.ROLLING_OUT && it.latestRolloutPercent > 5 },
          tone = FunnelTone.PRIMARY,
        ),
        ChannelFunnelStage(
          label = "Shipped (100%)",
          count = allRows.count { it.grandStatus == GrandModelStatus.UP_TO_DATE },
          tone = FunnelTone.EMERALD,
        ),
        ChannelFunnelStage(
          label = "Build Needed / Due",
          count = allRows.count { it.nextBuildUrgent },
          tone = FunnelTone.AMBER,
        ),
        ChannelFunnelStage(
          label = "Halted / Blocked",
          count = allRows.count { it.grandStatus == GrandModelStatus.HALTED },
          tone = FunnelTone.CORAL,
        ),
      )

    val regionAggregates =
      regions.map { reg ->
        val code = reg.code.trim().lowercase(Locale.US)
        val rows = allRows.filter { it.regionCode.equals(code, ignoreCase = true) }
        val regReleases =
          seasonReleases.filter { it.region.trim().equals(code, ignoreCase = true) }
        val latestRegRel = regReleases.maxByOrNull { parseDateMillis(it.securityPatch) ?: 0L }
        val offset = reg.releaseOffsetDays.coerceAtLeast(0) + (if (reg.requiresCarrierCert) reg.certBufferDays.coerceAtLeast(0) else 0)
        RegionFleetAggregate(
          regionCode = code,
          carrierTag = reg.carrierTag.ifBlank { code.uppercase(Locale.US) },
          isActive = reg.isActive,
          effectiveOffsetDays = offset,
          requiresCarrierCert = reg.requiresCarrierCert,
          deviceCount = rows.size,
          totalBuilds = regReleases.size,
          liveDevices = rows.count { it.grandStatus == GrandModelStatus.UP_TO_DATE },
          rollingDevices = rows.count { it.grandStatus == GrandModelStatus.ROLLING_OUT },
          scheduledDevices = rows.count { it.grandStatus == GrandModelStatus.SCHEDULED },
          haltedDevices = rows.count { it.grandStatus == GrandModelStatus.HALTED },
          overdueDevices = rows.count { it.nextBuildUrgent },
          latestBuild = latestRegRel?.toIncremental ?: "—",
          latestPatch = latestRegRel?.securityPatch?.ifBlank { "Unset" } ?: "None",
        )
      }.sortedWith(compareByDescending<RegionFleetAggregate> { it.isActive }.thenByDescending { it.totalBuilds }.thenBy { it.regionCode })

    val actionQueue = buildActionQueue(deviceSummaries)

    val topSuggestions = buildPersonalizedSuggestions(
      devices = devices,
      regions = regions,
      summaries = deviceSummaries,
      actionQueue = actionQueue,
      season = season,
    )

    return FleetRomScheduleReport(
      season = season,
      currentSeason = activeSeason,
      deviceSummaries = deviceSummaries,
      waveBuckets = waveBuckets,
      totalReleases = seasonReleases.size,
      totalLiveCount = totalLive,
      totalRollingCount = totalRolling,
      totalScheduledCount = totalScheduled,
      totalHaltedCount = totalHalted,
      totalActionNeededCount = totalActionNeeded,
      totalDraftCount = draftCount,
      totalOngoing = totalOngoing,
      totalShipped = totalShipped,
      totalBuildNeeded = totalBuildNeeded,
      topSuggestions = topSuggestions,
      totalDevices = devices.size,
      totalActiveRegions = regions.count { it.isActive },
      regionAggregates = regionAggregates,
      channelFunnel = channelFunnel,
      actionQueue = actionQueue,
    )
  }

  private fun buildActionQueue(summaries: List<DeviceModelScheduleSummary>): List<ScheduleActionItem> =
    buildList {
      summaries.forEach { summary ->
        val dev = summary.device
        summary.regionRows.forEach { row ->
          val upperReg = row.regionCode.uppercase(Locale.US)
          val plan = row.lifecyclePlan

          if (row.grandStatus == GrandModelStatus.HALTED || row.haltedCount > 0) {
            add(
              ScheduleActionItem(
                id = "halt-${dev.codename}-${row.regionCode}",
                category = ScheduleQueueCategory.HALTED_BLOCKED,
                deviceCodename = dev.codename,
                regionCode = row.regionCode,
                title = "${dev.codename} / $upperReg — Halted build triage",
                detail = "${row.haltedCount} halted/paused feed(s). Verify crash cause & Full fallback before resuming.",
                recommendedDate = "Immediate",
                ctaLabel = "View Rollouts",
              )
            )
          }

          if (row.readyToExpand && plan != null) {
            add(
              ScheduleActionItem(
                id = "expand-${dev.codename}-${row.regionCode}",
                category = ScheduleQueueCategory.READY_TO_EXPAND,
                deviceCodename = dev.codename,
                regionCode = row.regionCode,
                title = "${dev.codename} / $upperReg — Expand to ${plan.nextWaveLabel}",
                detail = "Soaked ${row.soakDaysElapsed}d / ${plan.soakDaysRequired}d min • Valid artifact & Full fallback OK.",
                recommendedDate = plan.nextWaveExpandDate,
                ctaLabel = "Expand Wave",
              )
            )
          }

          if (row.latestRelease == null) {
            add(
              ScheduleActionItem(
                id = "init-${dev.codename}-${row.regionCode}",
                category = ScheduleQueueCategory.BUILD_NEEDED,
                deviceCodename = dev.codename,
                regionCode = row.regionCode,
                title = "${dev.codename} / $upperReg — Initial Full ROM missing",
                detail = "Policy ${dev.policyTier.label}. Create a baseline Full ROM (*) manifest.",
                recommendedDate = "ASAP",
                ctaLabel = "Build ROM",
              )
            )
          } else if (row.nextBuildUrgent && row.grandStatus != GrandModelStatus.HALTED) {
            add(
              ScheduleActionItem(
                id = "build-${dev.codename}-${row.regionCode}",
                category = ScheduleQueueCategory.BUILD_NEEDED,
                deviceCodename = dev.codename,
                regionCode = row.regionCode,
                title = "${dev.codename} / $upperReg — ${row.nextBuildDueLabel}",
                detail = "Last patch ${row.latestPatch} (${dev.policyTier.label}${if (row.effectiveOffsetDays > 0) ", +${row.effectiveOffsetDays}d offset" else ""}).",
                recommendedDate = plan?.buildPrepDate ?: "This week",
                ctaLabel = "Build Update",
              )
            )
          }

          val daysToStable = row.daysToStableTarget
          if (daysToStable != null && daysToStable in -7..dev.closedBetaLeadDays && !row.closedBetaOpen && !row.earlyAccessOpen && row.eolDaysRemaining?.let { it > 30 } != false) {
            val openEa = daysToStable <= dev.earlyAccessLeadDays
            add(
              ScheduleActionItem(
                id = "beta-${dev.codename}-${row.regionCode}",
                category = ScheduleQueueCategory.OPEN_BETA_EA,
                deviceCodename = dev.codename,
                regionCode = row.regionCode,
                title = "${dev.codename} / $upperReg — Open ${if (openEa) "Early Access" else "Closed Beta"}",
                detail = "Target Stable is in ${daysToStable.coerceAtLeast(0)}d (${plan?.stableTargetDate ?: "soon"}). Open pre-release track now.",
                recommendedDate = if (openEa) plan?.earlyAccessDate.orEmpty() else plan?.closedBetaDate.orEmpty(),
                ctaLabel = "Beta Gate",
              )
            )
          }

          if (row.grandStatus == GrandModelStatus.SCHEDULED) {
            add(
              ScheduleActionItem(
                id = "rel-${dev.codename}-${row.regionCode}",
                category = ScheduleQueueCategory.READY_TO_RELEASE,
                deviceCodename = dev.codename,
                regionCode = row.regionCode,
                title = "${dev.codename} / $upperReg — Scheduled release (${row.latestBuild})",
                detail = "Verify SHA-256 & Full fallback before go-live date.",
                recommendedDate = plan?.stableTargetDate ?: "Scheduled",
                ctaLabel = "View Rollouts",
              )
            )
          }
        }
      }
    }.sortedBy { it.category.sortOrder }

  private fun buildPersonalizedSuggestions(
    devices: List<DeviceRegistryEntry>,
    regions: List<RegionRegistryEntry>,
    summaries: List<DeviceModelScheduleSummary>,
    actionQueue: List<ScheduleActionItem>,
    season: RomSeason,
  ): List<String> = buildList {
    if (devices.isEmpty()) {
      add("Add your first device model under Devices to unlock policy-driven regional ROM scheduling.")
      return@buildList
    }
    if (regions.isEmpty()) {
      add("Add active regions (e.g., global, eu, pk) under Regions to populate the Fleet × Region matrix.")
      return@buildList
    }

    val haltedItems = actionQueue.filter { it.category == ScheduleQueueCategory.HALTED_BLOCKED }
    if (haltedItems.isNotEmpty()) {
      val sample = haltedItems.first()
      add("Priority: ${sample.deviceCodename}/${sample.regionCode.uppercase(Locale.US)} is halted (${haltedItems.size} total) — resolve before promoting any waves.")
    }

    val expandItems = actionQueue.filter { it.category == ScheduleQueueCategory.READY_TO_EXPAND }
    if (expandItems.isNotEmpty()) {
      val sample = expandItems.first()
      add("${sample.title} (${expandItems.size} wave(s) past soak window and passing safety checks).")
    }

    val betaItems = actionQueue.filter { it.category == ScheduleQueueCategory.OPEN_BETA_EA }
    if (betaItems.isNotEmpty()) {
      val sample = betaItems.first()
      add("Pre-release window: ${sample.title} (${betaItems.size} track(s) due to open before Stable).")
    }

    val eolSoon = summaries.filter { it.eolDaysRemaining != null && it.eolDaysRemaining in 0..90 }
    if (eolSoon.isNotEmpty()) {
      val s = eolSoon.first()
      add("${s.device.codename} reaches EOL in ${s.eolDaysRemaining}d — consider shifting to security-only builds and closing Beta tracks.")
    }

    val missingFallback =
      summaries.flatMap { s -> s.regionRows.filter { it.latestRelease != null && !it.hasFullFallback }.map { "${s.device.codename}/${it.regionCode.uppercase(Locale.US)}" } }
    if (missingFallback.isNotEmpty()) {
      add("Safety gap: add Full ROM (*) fallback for ${missingFallback.take(3).joinToString(", ")}.")
    }

    val certRegions = regions.filter { it.requiresCarrierCert && it.certBufferDays > 0 }
    if (certRegions.isNotEmpty()) {
      val r = certRegions.first()
      add("Region ${r.code.uppercase(Locale.US)} carries a +${r.certBufferDays}d carrier cert buffer — start build prep earlier than Open Market feeds.")
    }

    val overdueBuilds = summaries.flatMap { s -> s.regionRows.filter { it.nextBuildUrgent && it.latestRelease != null }.map { s.device.codename to it } }
    if (overdueBuilds.isNotEmpty()) {
      val (code, row) = overdueBuilds.first()
      add("$code/${row.regionCode.uppercase(Locale.US)} (${row.policyTier.label}): ${row.nextBuildDueLabel} — last patch ${row.latestPatch}.")
    }

    if (isEmpty()) {
      add("All ${devices.size} model(s) across ${regions.count { it.isActive }} active region(s) are on schedule for ${season.displayLabel}.")
    }
  }.take(6)

  private fun buildDeviceSummary(
    device: DeviceRegistryEntry,
    regions: List<RegionRegistryEntry>,
    allDeviceReleases: List<OtaRelease>,
    season: RomSeason,
    nowMillis: Long,
    fallbackCadenceDays: Int,
    trackMap: Map<String, TrackControlState>,
  ): DeviceModelScheduleSummary {
    val activeRegions = regions.filter { it.isActive }.ifEmpty { regions }
    val effectiveCadence = device.cadenceDays.takeIf { it > 0 } ?: fallbackCadenceDays
    val eolDaysRemaining =
      parseDateMillis(device.eolDate)?.let { ((it - nowMillis) / DAY_MS).toInt() }

    val regionRows =
      activeRegions.map { reg ->
        val regionRels =
          allDeviceReleases.filter { it.region.equals(reg.code, ignoreCase = true) }
        val seasonRels = regionRels.filter { matchesSeason(it, season) }
        val track = trackMap["${device.codename.trim().lowercase(Locale.US)}/${reg.code.trim().lowercase(Locale.US)}"]
        buildRegionRow(
          device = device,
          region = reg,
          allRegionReleases = regionRels,
          seasonReleases = seasonRels,
          nowMillis = nowMillis,
          cadenceDays = effectiveCadence,
          trackControl = track,
          eolDaysRemaining = eolDaysRemaining,
        )
      }

    val ongoingReleases =
      allDeviceReleases
        .filter { matchesSeason(it, season) && isOngoing(it, nowMillis) }
        .sortedByDescending { parseDateMillis(it.securityPatch) ?: 0L }
    val shippedReleases =
      allDeviceReleases
        .filter { matchesSeason(it, season) && isShipped(it, nowMillis) }
        .sortedByDescending { parseDateMillis(it.securityPatch) ?: 0L }

    val liveCount = regionRows.count { it.grandStatus == GrandModelStatus.UP_TO_DATE }
    val rollingCount = regionRows.count { it.grandStatus == GrandModelStatus.ROLLING_OUT }
    val scheduledCount = regionRows.count { it.grandStatus == GrandModelStatus.SCHEDULED }
    val actionCount = regionRows.count { it.grandStatus == GrandModelStatus.ACTION_NEEDED }
    val haltedCount = regionRows.count { it.grandStatus == GrandModelStatus.HALTED }
    val missingCount = regionRows.count { it.grandStatus == GrandModelStatus.NO_BUILD }

    val grandStatus =
      when {
        regionRows.isEmpty() -> GrandModelStatus.NO_BUILD
        haltedCount > 0 -> GrandModelStatus.HALTED
        rollingCount > 0 -> GrandModelStatus.ROLLING_OUT
        scheduledCount > 0 -> GrandModelStatus.SCHEDULED
        actionCount > 0 -> GrandModelStatus.ACTION_NEEDED
        liveCount == regionRows.size -> GrandModelStatus.UP_TO_DATE
        missingCount == regionRows.size -> GrandModelStatus.NO_BUILD
        else -> GrandModelStatus.ACTION_NEEDED
      }

    val urgentRows = regionRows.filter { it.nextBuildUrgent }
    val nextBuildDueSummary =
      when {
        regionRows.isEmpty() -> "Configure regions first"
        urgentRows.size == regionRows.size -> "Build needed for all ${urgentRows.size} region(s)"
        urgentRows.isNotEmpty() ->
          "${urgentRows.size} region(s) due (${urgentRows.take(2).joinToString { it.regionCode.uppercase(Locale.US) }})"
        else -> regionRows.minByOrNull { it.daysToStableTarget ?: Int.MAX_VALUE }?.nextBuildDueLabel ?: "On track"
      }

    val latestRel = allDeviceReleases.maxByOrNull { parseDateMillis(it.securityPatch) ?: 0L }
    val latestBuildSummary =
      if (latestRel != null) {
        "${latestRel.toIncremental} • ${latestRel.securityPatch.ifBlank { "no patch date" }}"
      } else {
        "No builds yet"
      }

    val readyToExpandCount = regionRows.count { it.readyToExpand }
    val openBetaRegionCount = regionRows.count { it.closedBetaOpen || it.earlyAccessOpen }

    val suggestions = buildList {
      val noFallback = regionRows.filter { it.latestRelease != null && !it.hasFullFallback }
      if (noFallback.isNotEmpty()) {
        add("Add Full ROM (*) fallback for ${noFallback.joinToString { it.regionCode.uppercase(Locale.US) }}.")
      }
      if (haltedCount > 0) {
        add("Triage halted feed in ${regionRows.filter { it.grandStatus == GrandModelStatus.HALTED }.joinToString { it.regionCode.uppercase(Locale.US) }}.")
      }
      if (readyToExpandCount > 0) {
        val sample = regionRows.first { it.readyToExpand }
        add("Ready to expand ${sample.regionCode.uppercase(Locale.US)} to ${sample.lifecyclePlan?.nextWaveLabel ?: "next wave"} (soaked ${sample.soakDaysElapsed}d).")
      }
      if (missingCount > 0) {
        add("Create initial Full ROM for ${regionRows.filter { it.grandStatus == GrandModelStatus.NO_BUILD }.take(4).joinToString { it.regionCode.uppercase(Locale.US) }}.")
      }
      if (eolDaysRemaining != null && eolDaysRemaining in 0..90) {
        add("EOL in ${eolDaysRemaining}d — wind down new Beta tracks after final security cycle.")
      }
      if (urgentRows.isNotEmpty() && missingCount == 0 && haltedCount == 0) {
        add("Prepare next ${device.policyTier.label} build for ${urgentRows.take(3).joinToString { it.regionCode.uppercase(Locale.US) }}.")
      }
      if (isEmpty()) {
        add("All regions meet ${device.policyTier.label} cadence with Full ROM fallbacks in place.")
      }
    }

    return DeviceModelScheduleSummary(
      device = device,
      grandStatus = grandStatus,
      regionRows = regionRows,
      liveRegionCount = liveCount,
      rollingOutRegionCount = rollingCount,
      scheduledRegionCount = scheduledCount,
      actionNeededRegionCount = actionCount,
      haltedRegionCount = haltedCount,
      missingRegionCount = missingCount,
      ongoingReleases = ongoingReleases,
      shippedReleases = shippedReleases,
      nextBuildDueSummary = nextBuildDueSummary,
      latestBuildSummary = latestBuildSummary,
      suggestions = suggestions,
      policyTier = device.policyTier,
      cadenceDays = effectiveCadence,
      totalBuilds = allDeviceReleases.size,
      eolDaysRemaining = eolDaysRemaining,
      readyToExpandCount = readyToExpandCount,
      openBetaRegionCount = openBetaRegionCount,
    )
  }

  private fun buildRegionRow(
    device: DeviceRegistryEntry,
    region: RegionRegistryEntry,
    allRegionReleases: List<OtaRelease>,
    seasonReleases: List<OtaRelease>,
    nowMillis: Long,
    cadenceDays: Int,
    trackControl: TrackControlState?,
    eolDaysRemaining: Int?,
  ): RegionRomScheduleRow {
    val latest =
      allRegionReleases.maxByOrNull { parseDateMillis(it.securityPatch) ?: 0L }
    val ongoing = seasonReleases.filter { isOngoing(it, nowMillis) }
    val shipped = seasonReleases.filter { isShipped(it, nowMillis) }
    val haltedCount =
      allRegionReleases.count { it.halted || it.status == ReleaseStatus.HALTED || it.status == ReleaseStatus.PAUSED }
    val hasFullFallback =
      allRegionReleases.any { it.packageType == PackageType.FULL || it.fromIncremental.trim() == "*" }
    val hasValidArtifact =
      latest != null &&
        Formatters.isValidHttpsUrl(latest.url.trim()) &&
        Formatters.isValidSha256(latest.sha256.trim()) &&
        !Formatters.isEmptyFileSha256(latest.sha256.trim()) &&
        latest.sizeBytes > 0L

    val effectiveOffset =
      region.releaseOffsetDays.coerceAtLeast(0) +
        (if (region.requiresCarrierCert) region.certBufferDays.coerceAtLeast(0) else 0)
    val patchMs = latest?.let { parseDateMillis(it.securityPatch) }
    val nextDueMs = patchMs?.let { it + (cadenceDays + effectiveOffset) * DAY_MS }
    val daysDelta = nextDueMs?.let { ((it - nowMillis) / DAY_MS).toInt() }

    val (dueLabel, dueUrgent) =
      when {
        latest == null -> "Build initial Full ROM" to true
        haltedCount > 0 -> "Fix halted release first" to true
        !region.isActive -> "Region paused" to false
        daysDelta == null -> "Set patch date" to true
        daysDelta < 0 -> "Overdue by ${abs(daysDelta)}d" to true
        daysDelta <= 7 -> "Due in ${daysDelta}d" to true
        else -> "Next build in ${daysDelta}d" to false
      }

    val latestEnd = latest?.rolloutSlab?.endPercent?.coerceIn(0, 100) ?: 0
    val grandStatus =
      when {
        latest == null -> GrandModelStatus.NO_BUILD
        haltedCount > 0 && latest.halted -> GrandModelStatus.HALTED
        latest.status == ReleaseStatus.HALTED || latest.status == ReleaseStatus.PAUSED -> GrandModelStatus.HALTED
        latest.status == ReleaseStatus.SCHEDULED || (latest.scheduleMode == ScheduleMode.SCHEDULED && isFuture(latest.publishAt, nowMillis)) ->
          GrandModelStatus.SCHEDULED
        latest.status.isPublished && latestEnd < 100 -> GrandModelStatus.ROLLING_OUT
        dueUrgent || !hasFullFallback -> GrandModelStatus.ACTION_NEEDED
        latest.status.isPublished && latestEnd >= 100 -> GrandModelStatus.UP_TO_DATE
        else -> GrandModelStatus.ACTION_NEEDED
      }

    val closedBetaOpen = trackControl?.let { it.closedBetaPublished && !it.closedBetaLocked } ?: false
    val earlyAccessOpen = trackControl?.let { it.earlyAccessPublished && !it.earlyAccessLocked } ?: false

    val anchorReleaseMs =
      latest?.let { parseDateMillis(it.publishAt) ?: parseDateMillis(it.securityPatch) }
    val soakDaysElapsed =
      if (anchorReleaseMs != null && latest.status.isPublished && latestEnd < 100) {
        ((nowMillis - anchorReleaseMs) / DAY_MS).toInt().coerceAtLeast(0)
      } else {
        0
      }
    val soakRequired = device.soakDaysPerWave.coerceAtLeast(0)
    val readyToExpand =
      latest != null &&
        !latest.halted &&
        latest.status.isPublished &&
        latestEnd < 100 &&
        soakDaysElapsed >= soakRequired &&
        hasFullFallback &&
        hasValidArtifact

    val lifecyclePlan =
      buildLifecyclePlan(
        device = device,
        region = region,
        latest = latest,
        stableTargetMs = nextDueMs ?: (nowMillis + cadenceDays * DAY_MS),
        nowMillis = nowMillis,
        closedBetaOpen = closedBetaOpen,
        earlyAccessOpen = earlyAccessOpen,
        soakDaysElapsed = soakDaysElapsed,
        readyToExpand = readyToExpand,
      )

    val ongoingSummary =
      if (ongoing.isEmpty()) "None"
      else "${ongoing.size} (${ongoing.first().toIncremental} • ${ongoing.first().rolloutSlab.formattedWindow()})"
    val shippedSummary =
      if (shipped.isEmpty()) "None"
      else "${shipped.size} (latest ${shipped.first().toIncremental})"

    return RegionRomScheduleRow(
      regionCode = region.code,
      carrierTag = region.carrierTag,
      isRegionActive = region.isActive,
      grandStatus = grandStatus,
      latestBuild = latest?.toIncremental ?: "—",
      latestPatch = latest?.securityPatch?.ifBlank { "Unset" } ?: "None",
      latestRolloutPercent = latestEnd,
      nextBuildDueLabel = dueLabel,
      nextBuildUrgent = dueUrgent,
      ongoingCount = ongoing.size,
      ongoingSummary = ongoingSummary,
      shippedCount = shipped.size,
      shippedSummary = shippedSummary,
      haltedCount = haltedCount,
      hasFullFallback = hasFullFallback,
      latestRelease = latest,
      policyTier = device.policyTier,
      cadenceDays = cadenceDays,
      effectiveOffsetDays = effectiveOffset,
      requiresCarrierCert = region.requiresCarrierCert,
      totalBuilds = allRegionReleases.size,
      daysToStableTarget = daysDelta,
      closedBetaOpen = closedBetaOpen,
      earlyAccessOpen = earlyAccessOpen,
      soakDaysElapsed = soakDaysElapsed,
      readyToExpand = readyToExpand,
      hasValidArtifact = hasValidArtifact,
      channelsPresent = allRegionReleases.map { it.channel }.toSet(),
      eolDaysRemaining = eolDaysRemaining,
      lifecyclePlan = lifecyclePlan,
    )
  }

  private fun buildLifecyclePlan(
    device: DeviceRegistryEntry,
    region: RegionRegistryEntry,
    latest: OtaRelease?,
    stableTargetMs: Long,
    nowMillis: Long,
    closedBetaOpen: Boolean,
    earlyAccessOpen: Boolean,
    soakDaysElapsed: Int,
    readyToExpand: Boolean,
  ): TrackLifecyclePlan {
    val cbLead = device.closedBetaLeadDays.coerceIn(7, 90)
    val eaLead = device.earlyAccessLeadDays.coerceIn(3, cbLead)
    val prepLead = device.buildPrepLeadDays.coerceIn(3, 90)
    val soak = device.soakDaysPerWave.coerceAtLeast(1)

    val cbMs = stableTargetMs - cbLead * DAY_MS
    val eaMs = stableTargetMs - eaLead * DAY_MS
    val prepMs = stableTargetMs - prepLead * DAY_MS
    val wave25Ms = stableTargetMs + soak * DAY_MS
    val wave50Ms = stableTargetMs + (soak * 2L) * DAY_MS
    val wave100Ms = stableTargetMs + (soak * 3L) * DAY_MS

    val timelineStart = minOf(cbMs, prepMs)
    val timelineEnd = maxOf(wave100Ms, timelineStart + 7 * DAY_MS)
    val span = (timelineEnd - timelineStart).coerceAtLeast(1L).toFloat()

    fun frac(ms: Long): Float = ((ms - timelineStart).toFloat() / span).coerceIn(0f, 1f)

    val isHalted = latest?.halted == true || latest?.status == ReleaseStatus.HALTED
    val latestEnd = latest?.rolloutSlab?.endPercent ?: 0
    val nextWaveLabel = latest?.rolloutSlab?.nextPromotedSlab()?.formattedWindow() ?: "0–100%"

    val phases =
      listOf(
        LifecyclePhaseSpan(
          label = "Build Prep",
          shortLabel = "Prep",
          dateLabel = formatShortDate(prepMs),
          startFraction = frac(prepMs),
          endFraction = maxOf(frac(prepMs) + 0.08f, frac(eaMs)),
          state = if (latest != null) PhaseState.COMPLETED else if (nowMillis >= prepMs) PhaseState.ACTIVE else PhaseState.UPCOMING,
        ),
        LifecyclePhaseSpan(
          label = "Closed Beta",
          shortLabel = "CB",
          dateLabel = formatShortDate(cbMs),
          startFraction = frac(cbMs),
          endFraction = maxOf(frac(cbMs) + 0.06f, frac(eaMs)),
          state =
            when {
              closedBetaOpen -> PhaseState.ACTIVE
              nowMillis >= stableTargetMs -> PhaseState.COMPLETED
              else -> PhaseState.UPCOMING
            },
        ),
        LifecyclePhaseSpan(
          label = "Early Access",
          shortLabel = "EA",
          dateLabel = formatShortDate(eaMs),
          startFraction = frac(eaMs),
          endFraction = maxOf(frac(eaMs) + 0.06f, frac(stableTargetMs)),
          state =
            when {
              earlyAccessOpen -> PhaseState.ACTIVE
              nowMillis >= stableTargetMs -> PhaseState.COMPLETED
              else -> PhaseState.UPCOMING
            },
        ),
        LifecyclePhaseSpan(
          label = "Stable 0–5%",
          shortLabel = "5%",
          dateLabel = formatShortDate(stableTargetMs),
          startFraction = frac(stableTargetMs),
          endFraction = maxOf(frac(stableTargetMs) + 0.05f, frac(wave25Ms)),
          state =
            when {
              isHalted -> PhaseState.BLOCKED
              latest != null && latest.status.isPublished && latestEnd >= 25 -> PhaseState.COMPLETED
              latest != null && latest.status.isPublished -> PhaseState.ACTIVE
              else -> PhaseState.UPCOMING
            },
        ),
        LifecyclePhaseSpan(
          label = "Wave 25–50%",
          shortLabel = "50%",
          dateLabel = formatShortDate(wave25Ms),
          startFraction = frac(wave25Ms),
          endFraction = maxOf(frac(wave25Ms) + 0.05f, frac(wave100Ms)),
          state =
            when {
              isHalted -> PhaseState.BLOCKED
              latest != null && latest.status.isPublished && latestEnd >= 100 -> PhaseState.COMPLETED
              latest != null && latest.status.isPublished && latestEnd in 25..99 -> PhaseState.ACTIVE
              else -> PhaseState.UPCOMING
            },
        ),
        LifecyclePhaseSpan(
          label = "Full 100%",
          shortLabel = "100%",
          dateLabel = formatShortDate(wave100Ms),
          startFraction = (frac(wave100Ms) - 0.05f).coerceAtLeast(0f),
          endFraction = 1f,
          state =
            when {
              isHalted -> PhaseState.BLOCKED
              latest != null && latest.status.isPublished && latestEnd >= 100 -> PhaseState.COMPLETED
              else -> PhaseState.UPCOMING
            },
        ),
      )

    val nextExpandMs =
      if (latest != null && latestEnd < 100) {
        val remaining = (soak - soakDaysElapsed).coerceAtLeast(0)
        nowMillis + remaining * DAY_MS
      } else {
        wave50Ms
      }

    return TrackLifecyclePlan(
      deviceCodename = device.codename,
      regionCode = region.code,
      buildPrepDate = formatShortDate(prepMs),
      closedBetaDate = formatShortDate(cbMs),
      earlyAccessDate = formatShortDate(eaMs),
      stableTargetDate = formatShortDate(stableTargetMs),
      nextWaveExpandDate = if (readyToExpand) "Ready now" else formatShortDate(nextExpandMs),
      todayFraction = frac(nowMillis),
      soakDaysElapsed = soakDaysElapsed,
      soakDaysRequired = soak,
      readyToExpand = readyToExpand,
      nextWaveLabel = nextWaveLabel,
      phases = phases,
    )
  }

  private fun isOngoing(rel: OtaRelease, nowMillis: Long): Boolean {
    if (rel.halted || rel.status == ReleaseStatus.HALTED || rel.status == ReleaseStatus.PAUSED) return true
    if (rel.status == ReleaseStatus.DRAFT || rel.status == ReleaseStatus.SCHEDULED) return true
    if (rel.scheduleMode == ScheduleMode.SCHEDULED && isFuture(rel.publishAt, nowMillis)) return true
    return rel.status.isPublished && rel.rolloutSlab.endPercent < 100
  }

  private fun isShipped(rel: OtaRelease, nowMillis: Long): Boolean {
    if (rel.halted) return false
    if (rel.status == ReleaseStatus.SUPERSEDED || rel.status == ReleaseStatus.EOL) return true
    if (rel.status.isPublished && rel.rolloutSlab.endPercent >= 100) {
      return !(rel.scheduleMode == ScheduleMode.SCHEDULED && isFuture(rel.publishAt, nowMillis))
    }
    return false
  }

  private fun matchesSeason(rel: OtaRelease, season: RomSeason): Boolean {
    if (season == RomSeason.ALL) return true
    val ms = parseDateMillis(rel.publishAt) ?: parseDateMillis(rel.securityPatch) ?: return true
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = ms }
    val month = cal.get(Calendar.MONTH) + 1
    return season.matchesMonth(month)
  }

  private fun isFuture(iso: String, nowMillis: Long): Boolean {
    val ms = OtaResolver.parseIsoMillis(iso) ?: return false
    return ms > nowMillis
  }

  private fun formatShortDate(epochMillis: Long): String {
    val sdf = SimpleDateFormat("MMM d", Locale.US)
    sdf.timeZone = TimeZone.getTimeZone("UTC")
    return sdf.format(Date(epochMillis))
  }

  private fun parseDateMillis(raw: String): Long? {
    val clean = raw.trim()
    if (clean.isEmpty()) return null
    OtaResolver.parseIsoMillis(clean)?.let { return it }
    return try {
      val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
      sdf.timeZone = TimeZone.getTimeZone("UTC")
      sdf.isLenient = false
      sdf.parse(clean.take(10))?.time
    } catch (_: Exception) {
      null
    }
  }
}
