package com.example.domain

import com.example.data.model.BootloaderRequirement
import com.example.data.model.DeviceQueryContext
import com.example.data.model.NetworkPolicy
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.ScheduleMode
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class TraceStep(
  val releaseId: String,
  val packageType: PackageType,
  val routeLabel: String,
  val passed: Boolean,
  val reason: String,
  val oemChecks: List<String> = emptyList(),
)

data class UpgradeHopNode(
  val releaseId: String,
  val fromBuild: String,
  val toBuild: String,
  val packageType: PackageType,
  val status: ReleaseStatus,
  val halted: Boolean,
  val mandatoryUpdate: Boolean,
  val slabLabel: String,
  val isChainHealthy: Boolean,
  val issueNote: String? = null,
)

data class DeviceRegionPathMatrix(
  val device: String,
  val region: String,
  val orderedChainStrings: List<String>,
  val hops: List<UpgradeHopNode>,
  val fullFallbackTargets: List<String>,
  val brokenReasons: List<String>,
) {
  val hasBrokenChains: Boolean
    get() = brokenReasons.isNotEmpty()
}

sealed class UpdateResolution {
  data class UpdateAvailable(
    val primaryRelease: OtaRelease,
    val alternateFullRelease: OtaRelease? = null,
    val matchReason: String,
    val oemDiagnostics: List<String> = emptyList(),
    val trace: List<TraceStep>,
  ) : UpdateResolution()

  data class ScheduledComingSoon(
    val scheduledReleases: List<OtaRelease>,
    val publishAtIso: String,
    val publishAtMillis: Long?,
    val reasonSummary: String,
    val trace: List<TraceStep>,
  ) : UpdateResolution()

  data class StagedNotInSlab(
    val heldReleases: List<OtaRelease>,
    val clientBucket: Int,
    val reasonSummary: String,
    val trace: List<TraceStep>,
  ) : UpdateResolution()

  data class BuildHalted(
    val haltedReleases: List<OtaRelease>,
    val statusLabel: String,
    val reasonSummary: String,
    val trace: List<TraceStep>,
  ) : UpdateResolution()

  data class UpToDate(
    val currentIncremental: String,
    val trace: List<TraceStep>,
  ) : UpdateResolution()

  data class NoUpdateAvailable(
    val reason: String,
    val trace: List<TraceStep>,
  ) : UpdateResolution()
}

object OtaResolver {

  fun resolve(
    releases: List<OtaRelease>,
    device: String,
    region: String,
    currentIncremental: String,
    channelFilter: ReleaseChannel? = null,
    clientBucket: Int = 0,
    evaluationTimeMillis: Long = System.currentTimeMillis(),
    deviceContext: DeviceQueryContext = DeviceQueryContext(),
    deviceAliases: Set<String> = emptySet(),
  ): UpdateResolution {
    val cleanDevice = device.trim()
    val cleanRegion = region.trim()
    val cleanCurrent = currentIncremental.trim()
    val trace = mutableListOf<TraceStep>()

    if (releases.isEmpty()) {
      return UpdateResolution.NoUpdateAvailable(
        reason = "Manifest for '$cleanDevice' (${cleanRegion.uppercase(Locale.US)}) contains 0 published releases.",
        trace = trace,
      )
    }

    val normalizedTargets =
      (deviceAliases + cleanDevice)
        .map { normalizeIdentifier(it) }
        .filter { it.isNotEmpty() }
        .toSet()

    val scoped =
      releases.filter { rel ->
        val relDevNorm = normalizeIdentifier(rel.device)
        val deviceMatches =
          rel.device.trim().equals(cleanDevice, ignoreCase = true) ||
            relDevNorm in normalizedTargets
        val regionMatches = rel.region.trim().equals(cleanRegion, ignoreCase = true)
        deviceMatches && regionMatches
      }

    if (scoped.isEmpty()) {
      val availableScopes =
        releases.map { "${it.device}/${it.region}" }.distinct().joinToString()
      return UpdateResolution.NoUpdateAvailable(
        reason =
          "No manifest entries match device '$cleanDevice' and region '$cleanRegion' (manifest contains: $availableScopes).",
        trace = trace,
      )
    }

    val eligible = mutableListOf<Pair<OtaRelease, List<String>>>()
    val scheduledHeld = mutableListOf<OtaRelease>()
    val slabHeld = mutableListOf<OtaRelease>()
    val haltedHeld = mutableListOf<OtaRelease>()
    val oemBlockedMessages = mutableListOf<String>()
    var sawAlreadyAtTarget = false

    for (release in scoped) {
      val pipelineState = PromotionPipelineEngine.resolveEffectiveState(release, evaluationTimeMillis)
      val effectiveChannel = pipelineState.effectiveChannel
      val effectiveSlab = pipelineState.effectiveSlab
      val routeLabel =
        "${release.fromIncremental} -> ${release.toIncremental} (${release.packageType.badgeLabel})"

      if (channelFilter != null &&
          !PromotionPipelineEngine.isChannelCompatible(
            releaseChannel = effectiveChannel,
            deviceChannel = channelFilter,
            pipelineEnabled = pipelineState.isPipelineActive,
          )) {
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = false,
            reason =
              if (pipelineState.isPipelineActive)
                "Skipped: auto-pipeline is at '${effectiveChannel.label}' (device requires '${channelFilter.label}')"
              else "Skipped: channel '${release.channel.label}' != '${channelFilter.label}'",
          )
        continue
      }

      val cleanFrom = release.fromIncremental.trim()
      val cleanTo = release.toIncremental.trim()
      val cleanBuildId = release.buildId.trim()

      val alreadyAtTarget =
        (cleanTo.isNotEmpty() && cleanTo.equals(cleanCurrent, ignoreCase = true)) ||
          (cleanBuildId.isNotEmpty() && cleanBuildId.equals(cleanCurrent, ignoreCase = true))

      val fromMatchesCurrent =
        cleanFrom.isNotEmpty() && cleanFrom.equals(cleanCurrent, ignoreCase = true)

      val isFullWildcard =
        release.packageType == PackageType.FULL &&
          (cleanFrom == "*" || cleanFrom.equals("full", ignoreCase = true) || cleanFrom.isEmpty())

      val isMatchesTargetPath =
        !alreadyAtTarget &&
          ((release.packageType == PackageType.INCREMENTAL && fromMatchesCurrent) || isFullWildcard)

      if (alreadyAtTarget &&
          release.status != ReleaseStatus.DRAFT &&
          release.status != ReleaseStatus.ROLLED_BACK &&
          !release.halted) {
        sawAlreadyAtTarget = true
      }

      // 1. Draft / EOL / Superseded filtering
      if (release.status == ReleaseStatus.DRAFT ||
          release.status == ReleaseStatus.SUPERSEDED ||
          release.status == ReleaseStatus.EOL) {
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = false,
            reason = "Filtered: release status is ${release.status.label}",
          )
        continue
      }

      // 2. Global Kill-Switch / Halt / Pause / Rollback check
      if (release.halted ||
          release.status == ReleaseStatus.PAUSED ||
          release.status == ReleaseStatus.HALTED ||
          release.status == ReleaseStatus.ROLLED_BACK) {
        if (isMatchesTargetPath) haltedHeld += release
        val haltDetail =
          when {
            release.halted && release.haltReason.isNotBlank() ->
              "Blocked: Kill-Switch Halted (${release.haltReason})"
            release.halted -> "Blocked: Emergency Kill-Switch active"
            else -> "Blocked: release is ${release.status.label}"
          }
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = false,
            reason = haltDetail,
          )
        continue
      }

      // 3. Expiration check
      val expiresMillis = parseIsoMillis(release.expiresAt)
      if (expiresMillis != null && evaluationTimeMillis >= expiresMillis) {
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = false,
            reason = "Filtered: expired at ${release.expiresAt}",
          )
        continue
      }

      // 4. Schedule check (including Auto-Promotion Pipeline start gate)
      if (pipelineState.isWaitingForFirstStep) {
        val firstStep = pipelineState.nextStep
        if (isMatchesTargetPath) {
          scheduledHeld += release.copy(publishAt = firstStep?.activatesAtIso ?: release.publishAt)
        }
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = false,
            reason = "Auto-Pipeline scheduled: opens at ${firstStep?.activatesAtIso ?: release.publishAt}",
          )
        continue
      }
      if (release.scheduleMode == ScheduleMode.SCHEDULED || release.status == ReleaseStatus.SCHEDULED) {
        val publishMillis = parseIsoMillis(release.publishAt)
        if (publishMillis != null && evaluationTimeMillis < publishMillis) {
          if (isMatchesTargetPath) scheduledHeld += release
          trace +=
            TraceStep(
              releaseId = release.releaseId,
              packageType = release.packageType,
              routeLabel = routeLabel,
              passed = false,
              reason = "Scheduled: gated until ${release.publishAt}",
            )
          continue
        }
      }

      // 4b. Artifact completeness check (valid http/https url AND valid 64-char sha256 or size > 0)
      val hasValidUrl = Formatters.isValidHttpUrl(release.url)
      val trimmedSha = release.sha256.trim()
      val hasValidSha = Formatters.isValidSha256(trimmedSha)
      val hasValidSize = release.sizeBytes > 0L
      val hasMalformedSha = trimmedSha.isNotEmpty() && !hasValidSha
      if (!hasValidUrl || hasMalformedSha || (!hasValidSha && !hasValidSize)) {
        val reason =
          when {
            !hasValidUrl -> "Skipped: incomplete manifest (missing/invalid http/https url)"
            hasMalformedSha ->
              "Skipped: incomplete manifest (malformed sha256 '${trimmedSha.take(12)}...', expected 64 hex chars)"
            else -> "Skipped: incomplete manifest (missing 64-char sha256 and artifact size)"
          }
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = false,
            reason = reason,
          )
        continue
      }

      // 5. Minimum required incremental & Force Full ROM check for incremental deltas
      if (release.packageType == PackageType.INCREMENTAL) {
        if (release.forceFullRom) {
          trace +=
            TraceStep(
              releaseId = release.releaseId,
              packageType = release.packageType,
              routeLabel = routeLabel,
              passed = false,
              reason = "Skipped incremental: force_full_rom is enabled",
            )
          continue
        }
        val minReq = release.minRequiredIncremental.trim()
        if (minReq.isNotEmpty() && isVersionBelowMin(cleanCurrent, minReq)) {
          val reason = "Blocked: Requires min build $minReq (current '$cleanCurrent')"
          if (isMatchesTargetPath) oemBlockedMessages += reason
          trace +=
            TraceStep(
              releaseId = release.releaseId,
              packageType = release.packageType,
              routeLabel = routeLabel,
              passed = false,
              reason = reason,
            )
          continue
        }
      }

      // 6. Advanced OEM Targeting & Compatibility Rules
      val oemEval = evaluateOemCompatibility(release, cleanRegion, deviceContext)
      if (oemEval.blockerReason != null) {
        if (isMatchesTargetPath) oemBlockedMessages += oemEval.blockerReason
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = false,
            reason = oemEval.blockerReason,
            oemChecks = oemEval.checks,
          )
        continue
      }

      // 7. Rollout slab gate (pipeline-aware)
      if (!effectiveSlab.containsBucket(clientBucket)) {
        val effectiveRel =
          if (pipelineState.isPipelineActive) release.copy(channel = effectiveChannel, rolloutSlab = effectiveSlab)
          else release
        if (isMatchesTargetPath) slabHeld += effectiveRel
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = false,
            reason =
              "Blocked: Rollout Bucket $clientBucket outside ${effectiveSlab.formattedWindow()} slab${if (pipelineState.isPipelineActive) " (${pipelineState.summary})" else ""}",
            oemChecks = oemEval.checks,
          )
        continue
      }

      if (isMatchesTargetPath) {
        val effectiveRel =
          if (pipelineState.isPipelineActive) release.copy(channel = effectiveChannel, rolloutSlab = effectiveSlab)
          else release
        eligible += (effectiveRel to oemEval.checks)
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = true,
            reason =
              "Pass: ${release.packageType.badgeLabel}, ${effectiveChannel.label} slab ${effectiveSlab.formattedWindow()}${if (pipelineState.isPipelineActive) " [Auto-Pipeline]" else ""}${if (release.mandatoryUpdate) ", MANDATORY" else ""}",
            oemChecks = oemEval.checks,
          )
      } else {
        val msg =
          if (alreadyAtTarget) {
            "Current build '$cleanCurrent' already matches target '${release.toIncremental}'"
          } else {
            "Blocked: Requires from_incremental '${release.fromIncremental}', device is '$cleanCurrent'"
          }
        trace +=
          TraceStep(
            releaseId = release.releaseId,
            packageType = release.packageType,
            routeLabel = routeLabel,
            passed = false,
            reason = msg,
            oemChecks = oemEval.checks,
          )
      }
    }

    val forceFullRequired = eligible.any { it.first.forceFullRom }
    val incrementalPair =
      if (forceFullRequired) null
      else
        eligible.firstOrNull {
          it.first.packageType == PackageType.INCREMENTAL &&
            it.first.fromIncremental.trim().equals(cleanCurrent, ignoreCase = true)
        }
    val fullPair =
      eligible.firstOrNull {
        val cleanFrom = it.first.fromIncremental.trim()
        it.first.packageType == PackageType.FULL &&
          (cleanFrom == "*" || cleanFrom.equals("full", ignoreCase = true) || cleanFrom.isEmpty())
      }

    if (incrementalPair != null) {
      val (incrementalMatch, checks) = incrementalPair
      return UpdateResolution.UpdateAvailable(
        primaryRelease = incrementalMatch,
        alternateFullRelease = fullPair?.first,
        matchReason =
          "Pass: Exact incremental delta ($cleanCurrent -> ${incrementalMatch.toIncremental}) in slab ${incrementalMatch.rolloutSlab.formattedWindow()}${if (incrementalMatch.mandatoryUpdate) " [MANDATORY]" else ""}.",
        oemDiagnostics = checks,
        trace = trace,
      )
    }

    if (fullPair != null) {
      val (fullFallback, checks) = fullPair
      return UpdateResolution.UpdateAvailable(
        primaryRelease = fullFallback,
        alternateFullRelease = null,
        matchReason =
          if (forceFullRequired)
            "Pass: Full ROM required by release rule (* -> ${fullFallback.toIncremental})."
          else
            "Pass: Matched Full ROM fallback (* -> ${fullFallback.toIncremental}) in slab ${fullFallback.rolloutSlab.formattedWindow()}.",
        oemDiagnostics = checks,
        trace = trace,
      )
    }

    if (haltedHeld.isNotEmpty()) {
      val first = haltedHeld.first()
      val detail =
        if (first.halted && first.haltReason.isNotBlank()) {
          "Emergency Kill-Switch active for ${first.toIncremental}: ${first.haltReason}"
        } else if (first.halted) {
          "Build ${first.toIncremental} halted by Emergency Kill-Switch."
        } else {
          "Build ${first.toIncremental} is currently ${first.status.label.lowercase()} by release engineering."
        }
      return UpdateResolution.BuildHalted(
        haltedReleases = haltedHeld,
        statusLabel = if (first.halted) "KILL-SWITCH HALTED" else first.status.label.uppercase(),
        reasonSummary = detail,
        trace = trace,
      )
    }

    if (scheduledHeld.isNotEmpty()) {
      val first = scheduledHeld.first()
      return UpdateResolution.ScheduledComingSoon(
        scheduledReleases = scheduledHeld,
        publishAtIso = first.publishAt,
        publishAtMillis = parseIsoMillis(first.publishAt),
        reasonSummary =
          "Build ${first.toIncremental} is scheduled for release at ${first.publishAt}.",
        trace = trace,
      )
    }

    if (slabHeld.isNotEmpty()) {
      val first = slabHeld.first()
      return UpdateResolution.StagedNotInSlab(
        heldReleases = slabHeld,
        clientBucket = clientBucket,
        reasonSummary =
          "Blocked: Rollout Bucket $clientBucket outside ${first.rolloutSlab.formattedWindow()} slab for build ${first.toIncremental}.",
        trace = trace,
      )
    }

    if (oemBlockedMessages.isNotEmpty()) {
      return UpdateResolution.NoUpdateAvailable(
        reason = oemBlockedMessages.first(),
        trace = trace,
      )
    }

    if (sawAlreadyAtTarget) {
      return UpdateResolution.UpToDate(
        currentIncremental = cleanCurrent,
        trace = trace,
      )
    }

    return UpdateResolution.NoUpdateAvailable(
      reason = "No active incremental chain or full ROM fallback found for build '$cleanCurrent'.",
      trace = trace,
    )
  }

  internal data class OemEvalOutcome(
    val blockerReason: String? = null,
    val checks: List<String> = emptyList(),
  )

  internal fun evaluateOemCompatibility(
    release: OtaRelease,
    region: String,
    ctx: DeviceQueryContext,
  ): OemEvalOutcome {
    val checks = mutableListOf<String>()

    // 1. Region Lock (e.g., PK, IN, EU, GLOBAL, MEA)
    val lockRaw = release.regionLock.trim()
    if (lockRaw.isNotEmpty()) {
      val allowedRegions =
        lockRaw.split(",", ";").map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }
      val regionMatches =
        "global" in allowedRegions || region.lowercase(Locale.US) in allowedRegions
      if (!regionMatches) {
        val blocker =
          "Blocked: Region lock requires [${allowedRegions.joinToString { it.uppercase(Locale.US) }}], device is ${region.uppercase(Locale.US)}"
        checks += blocker
        return OemEvalOutcome(blocker, checks)
      }
      checks += "Pass: Region lock '${lockRaw.uppercase(Locale.US)}' matches ${region.uppercase(Locale.US)}"
    }

    // 2. Target Android Versions + Min/Max OS Version
    val devOs = ctx.currentOsVersion.trim()
    if (release.targetAndroidVersions.isNotEmpty()) {
      if (devOs.isEmpty()) {
        val blocker =
          "Blocked: Requires Android OS in [${release.targetAndroidVersions.joinToString()}] (device OS missing)"
        checks += blocker
        return OemEvalOutcome(blocker, checks)
      }
      val matched =
        release.targetAndroidVersions.any { it.trim().equals(devOs, ignoreCase = true) }
      if (!matched) {
        val blocker =
          "Blocked: Android OS $devOs not in target [${release.targetAndroidVersions.joinToString()}]"
        checks += blocker
        return OemEvalOutcome(blocker, checks)
      }
      checks += "Pass: Android OS $devOs in target list"
    }

    val minOs = release.minOsVersion.trim()
    if (minOs.isNotEmpty()) {
      if (devOs.isEmpty()) {
        val blocker = "Blocked: Requires min_os_version $minOs (device OS missing)"
        checks += blocker
        return OemEvalOutcome(blocker, checks)
      }
      if (compareVersionTuples(devOs, minOs) < 0) {
        val blocker = "Blocked: Android OS $devOs below min_os_version $minOs"
        checks += blocker
        return OemEvalOutcome(blocker, checks)
      }
      checks += "Pass: Android OS $devOs >= min $minOs"
    }

    val maxOs = release.maxOsVersion.trim()
    if (maxOs.isNotEmpty()) {
      if (devOs.isEmpty()) {
        val blocker = "Blocked: Requires max_os_version $maxOs (device OS missing)"
        checks += blocker
        return OemEvalOutcome(blocker, checks)
      }
      if (compareVersionTuples(devOs, maxOs) > 0) {
        val blocker = "Blocked: Android OS $devOs exceeds max_os_version $maxOs"
        checks += blocker
        return OemEvalOutcome(blocker, checks)
      }
      checks += "Pass: Android OS $devOs <= max $maxOs"
    }

    // 3. Carrier SKU
    val reqCarrier = release.carrierSku.trim()
    if (reqCarrier.isNotEmpty()) {
      val devCarrier = ctx.carrierSku.trim()
      if (!reqCarrier.equals(devCarrier, ignoreCase = true)) {
        val blocker =
          "Blocked: Requires carrier_sku '$reqCarrier' (device: '${devCarrier.ifEmpty { "unset" }}')"
        checks += blocker
        return OemEvalOutcome(blocker, checks)
      }
      checks += "Pass: Carrier SKU matches '$reqCarrier'"
    }

    // 4. Hardware Revision
    val reqHw = release.hardwareRevision.trim()
    if (reqHw.isNotEmpty()) {
      val devHw = ctx.hardwareRevision.trim()
      if (!reqHw.equals(devHw, ignoreCase = true)) {
        val blocker =
          "Blocked: Requires hardware_revision '$reqHw' (device: '${devHw.ifEmpty { "unset" }}')"
        checks += blocker
        return OemEvalOutcome(blocker, checks)
      }
      checks += "Pass: Hardware revision '$reqHw'"
    }

    // 5. NV ID
    val reqNv = release.nvId.trim()
    if (reqNv.isNotEmpty()) {
      val devNv = ctx.nvId.trim()
      if (!reqNv.equals(devNv, ignoreCase = true)) {
        val blocker =
          "Blocked: Requires nv_id '$reqNv' (device: '${devNv.ifEmpty { "unset" }}')"
        checks += blocker
        return OemEvalOutcome(blocker, checks)
      }
      checks += "Pass: NV ID '$reqNv'"
    }

    // 6. Bootloader Status Gate
    when (release.bootloaderStatus) {
      BootloaderRequirement.LOCKED -> {
        if (ctx.isBootloaderLocked != true) {
          val actual = if (ctx.isBootloaderLocked == false) "Unlocked" else "Unknown"
          val blocker = "Blocked: Requires Locked Bootloader (device: $actual)"
          checks += blocker
          return OemEvalOutcome(blocker, checks)
        }
        checks += "Pass: Bootloader Locked verified"
      }
      BootloaderRequirement.UNLOCKED -> {
        if (ctx.isBootloaderLocked != false) {
          val actual = if (ctx.isBootloaderLocked == true) "Locked" else "Unknown"
          val blocker = "Blocked: Requires Unlocked Bootloader (device: $actual)"
          checks += blocker
          return OemEvalOutcome(blocker, checks)
        }
        checks += "Pass: Bootloader Unlocked verified"
      }
      BootloaderRequirement.ANY -> {
        if (ctx.isBootloaderLocked != null) {
          checks += "Pass: Bootloader policy Any"
        }
      }
    }

    // 7. Battery Minimum Percent Gate
    if (ctx.batteryPercent != null && release.batteryMinPercent > 0) {
      if (ctx.batteryPercent < release.batteryMinPercent) {
        val blocker =
          "Blocked: Battery ${ctx.batteryPercent}% below required ${release.batteryMinPercent}%"
        checks += blocker
        return OemEvalOutcome(blocker, checks)
      }
      checks += "Pass: Battery ${ctx.batteryPercent}% >= ${release.batteryMinPercent}%"
    }

    // 8. Network Policy Gate
    if (release.networkPolicy == NetworkPolicy.WIFI_ONLY && ctx.isWifiConnected == false) {
      val blocker = "Blocked: Network policy is Wi-Fi Only (currently on Mobile Data)"
      checks += blocker
      return OemEvalOutcome(blocker, checks)
    } else if (ctx.isWifiConnected != null) {
      checks +=
        if (release.networkPolicy == NetworkPolicy.WIFI_ONLY) "Pass: Wi-Fi Only satisfied"
        else "Pass: Wi-Fi + Mobile Data allowed"
    }

    return OemEvalOutcome(blockerReason = null, checks = checks)
  }

  fun analyzeUpgradePaths(releases: List<OtaRelease>): List<DeviceRegionPathMatrix> {
    if (releases.isEmpty()) return emptyList()

    val grouped =
      releases.groupBy {
        it.device.trim().lowercase(Locale.US) to it.region.trim().lowercase(Locale.US)
      }

    return grouped.entries
      .sortedWith(compareBy({ it.key.first }, { it.key.second }))
      .map { (key, list) ->
        val (device, region) = key
        val fullReleases =
          list.filter { it.packageType == PackageType.FULL || it.fromIncremental == "*" }
        val fullTargets = fullReleases.map { it.toIncremental }.distinct()
        val incrementalReleases =
          list.filter { it.packageType == PackageType.INCREMENTAL && it.fromIncremental != "*" }

        val brokenReasons = mutableListOf<String>()

        // Detect halted releases
        list.filter { it.halted || it.status == ReleaseStatus.HALTED }.forEach { haltedRel ->
          brokenReasons +=
            "Halted node ${haltedRel.fromIncremental} -> ${haltedRel.toIncremental}${if (haltedRel.haltReason.isNotBlank()) " (${haltedRel.haltReason})" else ""}"
        }

        // Build adjacency map for multi-stage chains (e.g., 100 -> 102 -> 105)
        val outgoing = incrementalReleases.groupBy { it.fromIncremental }
        val allToNodes = incrementalReleases.map { it.toIncremental }.toSet()
        val roots =
          incrementalReleases
            .map { it.fromIncremental }
            .distinct()
            .filter { it !in allToNodes }
            .ifEmpty { incrementalReleases.map { it.fromIncremental }.distinct() }

        val chainStrings = mutableListOf<String>()
        val visitedGlobal = mutableSetOf<String>()
        for (root in roots) {
          if (root in visitedGlobal) continue
          val chainNodes = mutableListOf(root)
          var cur = root
          val localVisited = mutableSetOf(root)
          while (true) {
            visitedGlobal += cur
            val nextHop = outgoing[cur]?.firstOrNull() ?: break
            val nextNode = nextHop.toIncremental
            if (nextNode == cur) {
              brokenReasons += "Self-loop detected on build $cur"
              break
            }
            if (!localVisited.add(nextNode)) {
              chainNodes += nextNode
              brokenReasons += "Cyclic delta path detected: ${chainNodes.joinToString(" -> ")}"
              break
            }
            chainNodes += nextNode
            cur = nextNode
          }
          if (chainNodes.size >= 2) {
            chainStrings += chainNodes.joinToString(" -> ")
          }
        }

        // Check disconnected islands when >1 chain exists without shared nodes
        if (chainStrings.size > 1) {
          brokenReasons +=
            "Disconnected delta chains detected (${chainStrings.joinToString(" | ")}): intermediate bridge delta or Full ROM fallback required"
        }

        val hops =
          list
            .sortedWith(compareBy<OtaRelease>({ it.packageType == PackageType.FULL }, { it.fromIncremental }, { it.toIncremental }))
            .map { rel ->
              val isSelfLoop =
                rel.packageType == PackageType.INCREMENTAL &&
                  (rel.fromIncremental.isBlank() || rel.fromIncremental == rel.toIncremental)
              val hasFullFallback =
                rel.packageType == PackageType.FULL ||
                  fullReleases.any { it.toIncremental == rel.toIncremental && !it.halted }
              val issue =
                when {
                  rel.halted || rel.status == ReleaseStatus.HALTED ->
                    "Kill-switch halted${if (rel.haltReason.isNotBlank()) ": ${rel.haltReason}" else ""}"
                  isSelfLoop -> "Invalid self-loop (${rel.fromIncremental} -> ${rel.toIncremental})"
                  rel.packageType == PackageType.INCREMENTAL && !hasFullFallback ->
                    "No Full ROM (*) fallback for target ${rel.toIncremental}"
                  else -> null
                }
              if (issue != null && issue !in brokenReasons && !rel.halted) {
                brokenReasons += "${rel.fromIncremental} -> ${rel.toIncremental}: $issue"
              }
              UpgradeHopNode(
                releaseId = rel.releaseId,
                fromBuild = rel.fromIncremental,
                toBuild = rel.toIncremental,
                packageType = rel.packageType,
                status = rel.status,
                halted = rel.halted || rel.status == ReleaseStatus.HALTED,
                mandatoryUpdate = rel.mandatoryUpdate,
                slabLabel = rel.rolloutSlab.formattedWindow(),
                isChainHealthy = issue == null,
                issueNote = issue,
              )
            }

        DeviceRegionPathMatrix(
          device = device,
          region = region,
          orderedChainStrings =
            chainStrings.ifEmpty {
              fullTargets.map { "* -> $it (Full ROM)" }
            },
          hops = hops,
          fullFallbackTargets = fullTargets,
          brokenReasons = brokenReasons.distinct(),
        )
      }
  }

  private fun normalizeIdentifier(raw: String): String =
    raw.trim().lowercase(Locale.US).replace(Regex("[\\s-]+"), "_")

  private fun isVersionBelowMin(current: String, minRequired: String): Boolean {
    val curNum = current.trim().toLongOrNull()
    val minNum = minRequired.trim().toLongOrNull()
    return if (curNum != null && minNum != null) {
      curNum < minNum
    } else {
      compareVersionTuples(current.trim(), minRequired.trim()) < 0
    }
  }

  private fun compareVersionTuples(left: String, right: String): Int {
    val lParts =
      left.split(".", "-", "_").mapNotNull { it.toIntOrNull() }.ifEmpty {
        Regex("\\d+").findAll(left).map { it.value.toInt() }.toList()
      }
    val rParts =
      right.split(".", "-", "_").mapNotNull { it.toIntOrNull() }.ifEmpty {
        Regex("\\d+").findAll(right).map { it.value.toInt() }.toList()
      }
    if (lParts.isEmpty() || rParts.isEmpty()) {
      return left.compareTo(right, ignoreCase = true)
    }
    val maxLen = maxOf(lParts.size, rParts.size)
    for (i in 0 until maxLen) {
      val lv = lParts.getOrElse(i) { 0 }
      val rv = rParts.getOrElse(i) { 0 }
      if (lv != rv) return lv.compareTo(rv)
    }
    return 0
  }

  fun parseIsoMillis(isoString: String): Long? {
    val clean = isoString.trim()
    if (clean.isEmpty()) return null
    val patterns =
      listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm'Z'",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd HH:mm:ss",
      )
    for (pattern in patterns) {
      try {
        val sdf = SimpleDateFormat(pattern, Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        sdf.isLenient = false
        val parsed = sdf.parse(clean)
        if (parsed != null) return parsed.time
      } catch (_: Exception) {
        // Try next format
      }
    }
    return null
  }
}
