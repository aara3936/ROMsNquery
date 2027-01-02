package com.example.ui.user_portal

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import com.example.data.model.OtaRelease
import com.example.domain.PromotionPipelineEngine
import com.example.domain.UpdateResolution
import com.example.ui.NextOsUiState
import com.example.ui.components.ChannelBadge
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.GlowingRippleOrb
import com.example.ui.components.KeyValueChip
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import java.util.Locale
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusSlate
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.forgeSnappySpring
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SystemUpdateHeroCard(
  uiState: NextOsUiState,
  onCheckUpdates: () -> Unit,
  onToggleSettings: () -> Unit,
  isSettingsOpen: Boolean,
) {
  val s = com.example.ui.i18n.LocalOtaStrings.current
  val updater = uiState.updater
  val reducedMotion = LocalPrefersReducedMotion.current
  val deviceInfo =
    uiState.admin.devices.firstOrNull {
      it.codename.equals(updater.device.trim(), ignoreCase = true) ||
        it.aliases.any { alias -> alias.equals(updater.device.trim(), ignoreCase = true) }
    }

  val (heroTitle, heroBadge, heroAccent) =
    when (val res = updater.resolution) {
      is UpdateResolution.UpdateAvailable ->
        Triple(
          "${res.primaryRelease.romVersion.ifBlank { s.appTitle }} • ${res.primaryRelease.toIncremental}",
          if (res.primaryRelease.mandatoryUpdate) s.heroMandatoryBadge else s.heroUpdateBadge,
          if (res.primaryRelease.mandatoryUpdate) StatusCoral else StatusEmerald,
        )
      is UpdateResolution.ScheduledComingSoon ->
        Triple(s.heroScheduled, s.heroScheduledBadge, StatusAmber)
      is UpdateResolution.StagedNotInSlab ->
        Triple(s.heroStaged, s.heroStagedBadge, StatusAmber)
      is UpdateResolution.BuildHalted ->
        Triple(s.resHaltedTitle, res.statusLabel, StatusCoral)
      is UpdateResolution.UpToDate ->
        Triple(s.heroUpToDate, s.heroUpToDateBadge, StatusEmerald)
      is UpdateResolution.NoUpdateAvailable ->
        Triple(s.heroNoUpdate, s.heroNoMatchBadge, StatusSlate)
      null -> Triple(s.heroReady, s.appTitle.uppercase(), MaterialTheme.colorScheme.primary)
    }

  val animatedAccent by
    animateColorAsState(
      targetValue = heroAccent,
      animationSpec = forgeSnappySpring(reducedMotion),
      label = "hero_accent_color",
    )

  val secondaryPrism = MaterialTheme.colorScheme.secondary
  LiquidGlassSurface(
    shape = ForgeShapeTokens.Large,
    cornerRadius = ForgeCornerRadius.Large,
    glowColor = animatedAccent,
    accentHighlighted = true,
    contentPadding = 18.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      Canvas(modifier = Modifier.matchParentSize()) {
        val w = size.width
        val h = size.height
        if (w > 1f && h > 1f) {
          drawCircle(
            brush =
              Brush.radialGradient(
                colors = listOf(animatedAccent.copy(alpha = 0.14f), Color.Transparent),
                center = Offset(w * 0.88f, h * 0.18f),
                radius = w * 0.52f,
              ),
            radius = w * 0.52f,
            center = Offset(w * 0.88f, h * 0.18f),
          )
          drawCircle(
            color = secondaryPrism.copy(alpha = 0.10f),
            radius = w * 0.34f,
            center = Offset(w * 0.94f, h * 0.10f),
            style = Stroke(width = 1.25.dp.toPx()),
          )
          drawCircle(
            color = Color.White.copy(alpha = 0.12f),
            radius = w * 0.22f,
            center = Offset(w * 0.94f, h * 0.10f),
            style = Stroke(width = 1.dp.toPx()),
          )
        }
      }
      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        StatusBadge(text = heroBadge, color = animatedAccent)
        StatusBadge(
          text = if (uiState.gitHubConfig.isValidRepoConfig()) s.otaCloudBadge else s.feedReadyBadge,
          color = animatedAccent,
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        GlowingRippleOrb(
          glowColor = animatedAccent,
          isActivePulse =
            updater.isChecking ||
              updater.resolution is UpdateResolution.UpdateAvailable ||
              updater.resolution == null,
        ) {
          Icon(
            imageVector = Icons.Filled.SystemUpdate,
            contentDescription = null,
            tint = animatedAccent,
            modifier = Modifier.size(28.dp),
          )
        }
        AnimatedContent(
          targetState = heroTitle,
          transitionSpec = {
            fadeIn(forgeSnappySpring(reducedMotion)) togetherWith
              fadeOut(forgeSnappySpring(reducedMotion))
          },
          modifier = Modifier.weight(1f),
          label = "hero_title_transition",
        ) { titleText ->
          Column {
            Text(
              text = titleText,
              style =
                MaterialTheme.typography.titleLarge.copy(
                  fontWeight = FontWeight.Bold,
                  fontFeatureSettings = TABULAR_NUMBERS,
                ),
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
              text =
                "${deviceInfo?.displayName ?: updater.device.ifBlank { s.selectDevice }} • ${updater.region.uppercase()}",
              style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      val availableRes = updater.resolution as? UpdateResolution.UpdateAvailable
      if (availableRes != null) {
        val currentBuildLabel = updater.currentIncremental.ifBlank { "—" }
        val targetBuildLabel = availableRes.primaryRelease.toIncremental.ifBlank { availableRes.primaryRelease.romVersion }
        FlowRow(
          modifier = Modifier.fillMaxWidth().testTag("hero_upgrade_diff_strip"),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          StatusBadge(
            text = String.format(Locale.ROOT, s.heroFromToLabel, currentBuildLabel, targetBuildLabel),
            color = animatedAccent,
          )
          if (availableRes.primaryRelease.sizeBytes > 0L) {
            StatusBadge(
              text =
                String.format(
                  Locale.ROOT,
                  s.heroPackageSizeLabel,
                  com.example.util.Formatters.formatBytes(availableRes.primaryRelease.sizeBytes),
                ),
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        ForgeButton(
          onClick = onCheckUpdates,
          enabled = !updater.isChecking,
          glowColor = animatedAccent,
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier = Modifier.weight(1f).testTag("updater_check_button"),
        ) {
          if (updater.isChecking) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(s.checking, maxLines = 1, softWrap = false)
          } else {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(s.checkForUpdateBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }

        ForgeOutlinedButton(
          onClick = onToggleSettings,
          glowColor = animatedAccent,
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier = Modifier.testTag("toggle_user_settings_button"),
        ) {
          Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (isSettingsOpen) s.doneBtn else s.deviceSettingsBtn, maxLines = 1, softWrap = false)
          Icon(
            imageVector = if (isSettingsOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        }
      }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UserResolutionCard(
  resolution: UpdateResolution,
  clientBucket: Int? = null,
) {
  val s = com.example.ui.i18n.LocalOtaStrings.current
  when (resolution) {
    is UpdateResolution.UpdateAvailable -> {
      val rel = resolution.primaryRelease
      SectionCard(
        title =
          if (rel.mandatoryUpdate) s.resMandatoryTitle
          else s.resUpdateTitle,
        subtitle = resolution.matchReason,
        accentColor = if (rel.mandatoryUpdate) StatusCoral else StatusEmerald,
        badges = {
          if (rel.mandatoryUpdate) StatusBadge(s.heroMandatoryBadge, StatusCoral)
          ChannelBadge(rel.channel)
        },
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          KeyValueChip("Android", rel.androidVersion.ifBlank { "15" }, Modifier.weight(0.8f))
          KeyValueChip("Min Battery", "${rel.batteryMinPercent}%", Modifier.weight(0.95f))
          KeyValueChip("Network", rel.networkPolicy.label, Modifier.weight(1.25f))
        }
        val categories = rel.changelogSections.nonEmptyCategories(rel.region)
        if (categories.isNotEmpty()) {
          Spacer(modifier = Modifier.height(12.dp))
          categories.forEach { (cat, body) ->
            Text(
              text = cat,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = body,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))
          }
        } else if (rel.changelog.isNotBlank()) {
          Spacer(modifier = Modifier.height(10.dp))
          Text(text = rel.changelog, style = MaterialTheme.typography.bodySmall)
        }
        val showBatchDetails =
          rel.rolloutSlab.endPercent < 100 || rel.rolloutSlab.startPercent > 0 ||
            rel.promotionPipeline?.enabled == true
        if (showBatchDetails) {
          Spacer(modifier = Modifier.height(10.dp))
          StagedRolloutBatchPanel(
            release = rel,
            clientBucket = clientBucket,
            accentColor = StatusEmerald,
          )
        }
      }
    }
    is UpdateResolution.ScheduledComingSoon -> {
      var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
      LaunchedEffect(resolution.publishAtMillis) {
        while (true) {
          nowMillis = System.currentTimeMillis()
          delay(1000L)
        }
      }
      val remainingSec =
        ((resolution.publishAtMillis ?: nowMillis) - nowMillis).coerceAtLeast(0L) / 1000L
      val hours = remainingSec / 3600
      val mins = (remainingSec % 3600) / 60
      val secs = remainingSec % 60
      SectionCard(
        title = s.resScheduledTitle,
        subtitle = s.resScheduledSub,
        accentColor = StatusAmber,
        trailing = { Icon(Icons.Filled.Schedule, contentDescription = null, tint = StatusAmber) },
      ) {
        Text(
          text = String.format(Locale.US, "%02dh : %02dm : %02ds", hours, mins, secs),
          style =
            MaterialTheme.typography.titleMedium.copy(
              fontFeatureSettings = TABULAR_NUMBERS,
            ),
          color = StatusAmber,
        )
        if (resolution.publishAtIso.isNotBlank()) {
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "${s.openingSoon} (${resolution.publishAtIso})",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
    is UpdateResolution.StagedNotInSlab -> {
      val primaryHeld = resolution.heldReleases.firstOrNull()
      SectionCard(
        title = s.resStagedTitle,
        subtitle = s.rollingOutGroups,
        accentColor = StatusAmber,
      ) {
        Text(
          text = s.resStagedBody,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (primaryHeld != null) {
          Spacer(modifier = Modifier.height(10.dp))
          StagedRolloutBatchPanel(
            release = primaryHeld,
            clientBucket = resolution.clientBucket,
            accentColor = StatusAmber,
          )
        }
      }
    }
    is UpdateResolution.BuildHalted -> {
      SectionCard(
        title = s.resHaltedTitle,
        subtitle = s.resHaltedSub,
        accentColor = StatusCoral,
        trailing = { Icon(Icons.Filled.Block, contentDescription = null, tint = StatusCoral) },
      ) {
        Text(
          text = s.resHaltedBody,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    is UpdateResolution.UpToDate -> {
      SectionCard(
        title = s.resUpToDateTitle,
        subtitle = s.resUpToDateSub,
        accentColor = StatusEmerald,
        trailing = { Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StatusEmerald) },
      ) {}
    }
    is UpdateResolution.NoUpdateAvailable -> {
      SectionCard(
        title = s.resUnavailableTitle,
        subtitle = resolution.reason.ifBlank { s.noReleasesYet },
        accentColor = StatusSlate,
      ) {}
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StagedRolloutBatchPanel(
  release: OtaRelease,
  clientBucket: Int?,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  var nowMillis by remember(release.releaseId) { mutableLongStateOf(System.currentTimeMillis()) }
  val pipelineState =
    remember(release, nowMillis) {
      PromotionPipelineEngine.resolveEffectiveState(release, nowMillis)
    }
  LaunchedEffect(release.releaseId, pipelineState.nextStep?.activatesAtMillis) {
    if (pipelineState.nextStep?.activatesAtMillis != null) {
      while (true) {
        delay(30_000L)
        nowMillis = System.currentTimeMillis()
      }
    }
  }

  val activeSlab = pipelineState.effectiveSlab
  val activeStart = activeSlab.startPercent.coerceIn(0, 100)
  val activeEnd = activeSlab.endPercent.coerceIn(0, 100)
  val activeShare = (activeEnd - activeStart).coerceAtLeast(0)
  val isBucketIncluded = clientBucket != null && activeSlab.containsBucket(clientBucket)
  val nextStep = pipelineState.nextStep
  val nextBatchLabel =
    when {
      nextStep != null -> {
        val eta = pipelineState.countdownLabel?.let { " in $it" }.orEmpty()
        val timeNote = nextStep.activatesAtIso.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        "Next batch: ${nextStep.step.displayLabel()}$eta$timeNote"
      }
      activeEnd < 100 ->
        "Next planned wave: ${activeSlab.nextPromotedSlab().formattedWindow()} (schedule time not set yet)"
      else -> "Full rollout (0–100%) is active."
    }

  LiquidGlassSurface(
    shape = ForgeShapeTokens.Small,
    cornerRadius = ForgeCornerRadius.Small,
    glowColor = accentColor,
    contentPadding = 12.dp,
    modifier = modifier.fillMaxWidth().testTag("staged_rollout_batch_panel"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        StatusBadge(
          text = "Batch ${activeSlab.formattedWindow()} ($activeShare%)",
          color = accentColor,
        )
        if (clientBucket != null) {
          StatusBadge(
            text =
              if (isBucketIncluded) "Device #${clientBucket.coerceIn(0, 99)} • Included"
              else "Device #${clientBucket.coerceIn(0, 99)} • Waiting",
            color = if (isBucketIncluded) StatusEmerald else StatusAmber,
          )
        }
      }
      LinearProgressIndicator(
        progress = { (activeEnd / 100f).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(ForgeShapeTokens.ExtraSmall),
        color = accentColor,
        trackColor = accentColor.copy(alpha = 0.2f),
      )
      Text(
        text = "Current stage: ${pipelineState.effectiveChannel.label} • Build ${release.toIncremental.ifBlank { release.romVersion }}",
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = nextBatchLabel,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
