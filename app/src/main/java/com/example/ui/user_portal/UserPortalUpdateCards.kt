package com.example.ui.user_portal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.UpdateResolution
import com.example.ui.OtaForgeUiState
import com.example.ui.components.ChannelBadge
import com.example.ui.components.KeyValueChip
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusSlate
import kotlinx.coroutines.delay

@Composable
internal fun SystemUpdateHeroCard(
  uiState: OtaForgeUiState,
  onCheckUpdates: () -> Unit,
  onToggleSettings: () -> Unit,
  isSettingsOpen: Boolean,
) {
  val updater = uiState.updater
  val deviceInfo =
    uiState.admin.devices.firstOrNull { it.codename.equals(updater.device, ignoreCase = true) }

  val (heroTitle, heroBadge, heroAccent) =
    when (val res = updater.resolution) {
      is UpdateResolution.UpdateAvailable ->
        Triple(
          "${res.primaryRelease.romVersion.ifBlank { "System Update" }} • ${res.primaryRelease.toIncremental}",
          "UPDATE AVAILABLE",
          StatusEmerald,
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
        Triple("No Update Found", "NO UPDATE", StatusSlate)
      null -> Triple("Ready to Check for Updates", "SYSTEM UPDATE", MaterialTheme.colorScheme.primary)
    }

  val shape = RoundedCornerShape(24.dp)
  Surface(
    shape = shape,
    color = Color.Transparent,
    border = BorderStroke(1.2.dp, heroAccent.copy(alpha = 0.55f)),
    tonalElevation = 4.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier =
        Modifier
          .background(
            Brush.verticalGradient(
              colors =
                listOf(
                  heroAccent.copy(alpha = 0.16f),
                  MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                )
            )
          )
          .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        StatusBadge(text = heroBadge, color = heroAccent)
        TextButton(
          onClick = onToggleSettings,
          modifier = Modifier.testTag("toggle_user_settings_button"),
        ) {
          Text(if (isSettingsOpen) "Hide Settings" else "Device & Feed")
          Icon(
            imageVector = if (isSettingsOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = null,
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = heroAccent.copy(alpha = 0.18f),
          modifier = Modifier.size(54.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Filled.SystemUpdate,
              contentDescription = null,
              tint = heroAccent,
              modifier = Modifier.size(30.dp),
            )
          }
        }
        Column {
          Text(
            text = heroTitle,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
          )
          Text(
            text =
              "${deviceInfo?.displayName ?: updater.device} (${updater.device}) • ${updater.region.uppercase()} • Build ${updater.currentIncremental}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Button(
        onClick = onCheckUpdates,
        enabled = !updater.isChecking,
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("updater_check_button"),
      ) {
        if (updater.isChecking) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("Checking for OTA...")
        } else {
          Text("Check for Update")
        }
      }
    }
  }
}

@Composable
internal fun UserResolutionCard(resolution: UpdateResolution) {
  when (resolution) {
    is UpdateResolution.UpdateAvailable -> {
      val rel = resolution.primaryRelease
      SectionCard(
        title = "Release Notes & Build Info",
        subtitle = resolution.matchReason,
        accentColor = StatusEmerald,
        trailing = { ChannelBadge(rel.channel) },
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          KeyValueChip("Android", rel.androidVersion.ifBlank { "15" }, Modifier.weight(1f))
          KeyValueChip("Security Patch", rel.securityPatch.ifBlank { "Latest" }, Modifier.weight(1f))
          KeyValueChip("Target Build", rel.toIncremental, Modifier.weight(1f))
        }
        val categories = rel.changelogSections.nonEmptyCategories(rel.region)
        if (categories.isNotEmpty()) {
          Spacer(modifier = Modifier.height(10.dp))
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
          style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
          color = StatusAmber,
        )
      }
    }
    is UpdateResolution.StagedNotInSlab -> {
      SectionCard(
        title = "Staged Rollout Active",
        subtitle = resolution.reasonSummary,
        accentColor = StatusAmber,
        trailing = { StatusBadge("Bucket ${resolution.clientBucket}", StatusAmber) },
      ) {
        Text(
          text =
            "This update is rolling out in staged percentage waves. Your device bucket is outside the active window right now.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
          text = "Installations for this build have been paused or rolled back by the ROM maintainer.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    is UpdateResolution.UpToDate -> {
      SectionCard(
        title = "System Up to Date",
        subtitle = "Build ${resolution.currentIncremental} is the latest eligible release for your region.",
        accentColor = StatusEmerald,
        trailing = { Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StatusEmerald) },
      ) {}
    }
    is UpdateResolution.NoUpdateAvailable -> {
      SectionCard(
        title = "No Eligible Package",
        subtitle = resolution.reason,
        accentColor = StatusSlate,
      ) {}
    }
  }
}
