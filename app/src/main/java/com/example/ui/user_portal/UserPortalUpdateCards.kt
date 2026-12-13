package com.example.ui.user_portal

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.TraceStep
import com.example.domain.UpdateResolution
import com.example.ui.OtaForgeUiState
import com.example.ui.components.ChannelBadge
import com.example.ui.components.GlowingRippleOrb
import com.example.ui.components.KeyValueChip
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.TraceStepRow
import com.example.ui.theme.ForgeMotionTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusSlate
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.forgePressScale
import com.example.ui.theme.forgeSnappySpring
import com.example.ui.theme.forgeSpatialSpring
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SystemUpdateHeroCard(
  uiState: OtaForgeUiState,
  onCheckUpdates: () -> Unit,
  onToggleSettings: () -> Unit,
  isSettingsOpen: Boolean,
) {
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
          "${res.primaryRelease.romVersion.ifBlank { "System Update" }} • ${res.primaryRelease.toIncremental}",
          if (res.primaryRelease.mandatoryUpdate) "MANDATORY SECURITY UPDATE" else "UPDATE AVAILABLE",
          if (res.primaryRelease.mandatoryUpdate) StatusCoral else StatusEmerald,
        )
      is UpdateResolution.ScheduledComingSoon ->
        Triple("Scheduled Update Coming Soon", "SCHEDULED", StatusAmber)
      is UpdateResolution.StagedNotInSlab ->
        Triple("Staged Rollout In Progress", "STAGED ROLLOUT", StatusAmber)
      is UpdateResolution.BuildHalted ->
        Triple("Release ${res.statusLabel}", res.statusLabel, StatusCoral)
      is UpdateResolution.UpToDate ->
        Triple("Your System Is Up to Date", "UP TO DATE", StatusEmerald)
      is UpdateResolution.NoUpdateAvailable ->
        Triple("No Update Found", "NO MATCH", StatusSlate)
      null -> Triple("Ready to Check for Updates", "SYSTEM UPDATE", MaterialTheme.colorScheme.primary)
    }

  val animatedAccent by
    animateColorAsState(
      targetValue = heroAccent,
      animationSpec = forgeSnappySpring(reducedMotion),
      label = "hero_accent_color",
    )
  val checkInteraction = remember { MutableInteractionSource() }

  LiquidGlassSurface(
    shape = RoundedCornerShape(18.dp),
    cornerRadius = 18.dp,
    glowColor = animatedAccent,
    accentHighlighted = true,
    contentPadding = 18.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        StatusBadge(text = heroBadge, color = animatedAccent)
        StatusBadge(
          text = if (uiState.gitHubConfig.isValidRepoConfig()) "OTA Cloud" else "Feed Ready",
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
                "${deviceInfo?.displayName ?: updater.device.ifBlank { "Device" }} • ${updater.region.uppercase()} • Build ${updater.currentIncremental}",
              style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onCheckUpdates,
          enabled = !updater.isChecking,
          shape = RoundedCornerShape(10.dp),
          interactionSource = checkInteraction,
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier =
            Modifier
              .weight(1f)
              .height(50.dp)
              .forgePressScale(checkInteraction, enabled = !updater.isChecking)
              .testTag("updater_check_button"),
        ) {
          if (updater.isChecking) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Checking...", maxLines = 1)
          } else {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Check for Update", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }

        OutlinedButton(
          onClick = onToggleSettings,
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier = Modifier.height(50.dp).testTag("toggle_user_settings_button"),
        ) {
          Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (isSettingsOpen) "Done" else "Device", maxLines = 1)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UserResolutionCard(resolution: UpdateResolution) {
  when (resolution) {
    is UpdateResolution.UpdateAvailable -> {
      val rel = resolution.primaryRelease
      SectionCard(
        title =
          if (rel.mandatoryUpdate) "Critical Security Update & Notes"
          else "Release Notes & Compatibility",
        subtitle = resolution.matchReason,
        accentColor = if (rel.mandatoryUpdate) StatusCoral else StatusEmerald,
        badges = {
          if (rel.mandatoryUpdate) StatusBadge("MANDATORY", StatusCoral)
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
        if (resolution.oemDiagnostics.isNotEmpty()) {
          Spacer(modifier = Modifier.height(10.dp))
          OemChecksBox(checks = resolution.oemDiagnostics)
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
        ExpandableEvaluationTrace(trace = resolution.trace)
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
        title = "Scheduled Release Countdown",
        subtitle = resolution.reasonSummary,
        accentColor = StatusAmber,
        trailing = { Icon(Icons.Filled.Schedule, contentDescription = null, tint = StatusAmber) },
      ) {
        Text(
          text = String.format("%02dh : %02dm : %02ds until rollout opens", hours, mins, secs),
          style =
            MaterialTheme.typography.titleMedium.copy(
              fontFamily = MonoFontFamily,
              fontFeatureSettings = TABULAR_NUMBERS,
            ),
          color = StatusAmber,
        )
        if (resolution.publishAtIso.isNotBlank()) {
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "Scheduled publication: ${resolution.publishAtIso}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        ExpandableEvaluationTrace(trace = resolution.trace)
      }
    }
    is UpdateResolution.StagedNotInSlab -> {
      SectionCard(
        title = "Staged Rollout Active",
        subtitle = resolution.reasonSummary,
        accentColor = StatusAmber,
        badges = { StatusBadge("Bucket ${resolution.clientBucket}", StatusAmber) },
      ) {
        Text(
          text =
            "This update is rolling out in staged percentage waves. Your device bucket is outside the active window right now.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (resolution.heldReleases.isNotEmpty()) {
          Spacer(modifier = Modifier.height(6.dp))
          resolution.heldReleases.forEach { held ->
            Text(
              text =
                "${held.fromIncremental} -> ${held.toIncremental} • Slab ${held.rolloutSlab.formattedWindow()}",
              style =
                MaterialTheme.typography.bodySmall.copy(
                  fontFamily = MonoFontFamily,
                  fontFeatureSettings = TABULAR_NUMBERS,
                ),
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
        ExpandableEvaluationTrace(trace = resolution.trace)
      }
    }
    is UpdateResolution.BuildHalted -> {
      SectionCard(
        title = "Update Temporarily ${resolution.statusLabel}",
        subtitle = resolution.reasonSummary,
        accentColor = StatusCoral,
        trailing = { Icon(Icons.Filled.Block, contentDescription = null, tint = StatusCoral) },
      ) {
        Text(
          text = "Downloads and installations for this build have been disabled by release engineering.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (resolution.haltedReleases.isNotEmpty()) {
          Spacer(modifier = Modifier.height(6.dp))
          resolution.haltedReleases.forEach { halted ->
            Text(
              text =
                "${halted.fromIncremental} -> ${halted.toIncremental}" +
                  if (halted.haltReason.isNotBlank()) " • ${halted.haltReason}" else "",
              style =
                MaterialTheme.typography.bodySmall.copy(
                  fontFamily = MonoFontFamily,
                  fontFeatureSettings = TABULAR_NUMBERS,
                ),
              color = StatusCoral,
            )
          }
        }
        ExpandableEvaluationTrace(trace = resolution.trace)
      }
    }
    is UpdateResolution.UpToDate -> {
      SectionCard(
        title = "System Up to Date",
        subtitle = "Build ${resolution.currentIncremental} is the latest eligible release for your region.",
        accentColor = StatusEmerald,
        trailing = { Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StatusEmerald) },
      ) {
        ExpandableEvaluationTrace(trace = resolution.trace)
      }
    }
    is UpdateResolution.NoUpdateAvailable -> {
      SectionCard(
        title = "No Eligible Package",
        subtitle = resolution.reason,
        accentColor = StatusSlate,
      ) {
        ExpandableEvaluationTrace(trace = resolution.trace)
      }
    }
  }
}

@Composable
private fun OemChecksBox(checks: List<String>) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text(
        text = "OEM Compatibility Diagnostics",
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary,
      )
      checks.forEach { check ->
        val color =
          if (check.startsWith("Pass", ignoreCase = true)) StatusEmerald
          else StatusCoral
        Text(
          text = "• $check",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = color,
        )
      }
    }
  }
}

@Composable
private fun ExpandableEvaluationTrace(trace: List<TraceStep>) {
  if (trace.isEmpty()) return
  val reducedMotion = LocalPrefersReducedMotion.current
  var expanded by remember { mutableStateOf(false) }
  Spacer(modifier = Modifier.height(6.dp))
  TextButton(
    onClick = { expanded = !expanded },
    modifier = Modifier.testTag("toggle_user_diagnostics_trace"),
  ) {
    Text(if (expanded) "Hide Diagnostics" else "Show Pass / Blocked Diagnostics (${trace.size})")
    Icon(
      imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
      contentDescription = null,
    )
  }
  AnimatedVisibility(
    visible = expanded,
    enter =
      fadeIn(forgeSnappySpring(reducedMotion)) +
        expandVertically(forgeSpatialSpring(reducedMotion)),
    exit =
      fadeOut(forgeSnappySpring(reducedMotion)) +
        shrinkVertically(forgeSpatialSpring(reducedMotion)),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      trace.forEach { step -> TraceStepRow(step) }
    }
  }
}
