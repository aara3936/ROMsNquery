package com.example.ui.developer_portal

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.BetaApplicationStatus
import com.example.data.model.BetaFormSchema
import com.example.data.model.OtaRelease
import com.example.data.model.TrackControlState
import com.example.domain.BulkAdminAction
import com.example.domain.OtaAdminOperations
import com.example.domain.ScheduleWatchCategory
import com.example.ui.DeveloperSection
import com.example.ui.NextOsUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeGlassAlertDialog
import com.example.ui.components.ForgeGlassBanner
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.SystemFontCaption
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.adaptiveSemanticInk
import com.example.ui.theme.forgeItemMotion

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperAdminHealthScreen(
  uiState: NextOsUiState,
  isStaleFallbackActive: Boolean,
  onRunBulkAction: (BulkAdminAction) -> Unit,
  onCaptureSnapshot: (String) -> Unit,
  onRestoreSnapshot: (String) -> Unit,
  onClearActivityLog: () -> Unit,
  onEditRelease: (OtaRelease) -> Unit = {},
  onInspectDevice: (String) -> Unit = {},
  onReviewApplication: (String, BetaApplicationStatus, String) -> Unit = { _, _, _ -> },
  onDeleteApplication: (String) -> Unit = {},
  onUpdateBetaFormSchema: ((BetaFormSchema) -> BetaFormSchema) -> Unit = {},
  onSyncApplications: (Boolean) -> Unit = {},
  onUpdateTrackControl: (String, String, (TrackControlState) -> TrackControlState) -> Unit = { _, _, _ -> },
  onAddAllowlistEntry: (String, String, String) -> Unit = { _, _, _ -> },
  onRemoveAllowlistEntry: (String, String, String) -> Unit = { _, _, _ -> },
  onNavigateSection: (DeveloperSection) -> Unit,
  modifier: Modifier = Modifier,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  val admin = uiState.admin
  val isConnected =
    admin.connectionStatus?.ok == true ||
      (uiState.gitHubConfig.isValidRepoConfig() && admin.hasSavedToken)

  val allReleases =
    remember(admin.stagedManifests) {
      admin.stagedManifests.values.flatMap { it.releases }
    }
  val readiness =
    remember(allReleases, admin.devices, admin.regions, isConnected, isStaleFallbackActive) {
      OtaAdminOperations.computeReadinessReport(
        releases = allReleases,
        devices = admin.devices,
        regions = admin.regions,
        isRepoConnected = isConnected,
        isStaleFallbackActive = isStaleFallbackActive,
      )
    }
  val scheduleWatch =
    remember(allReleases) {
      OtaAdminOperations.evaluateScheduleAndExpiryWatch(allReleases)
    }
  val deviceSummaries =
    remember(admin.devices, admin.regions, allReleases) {
      OtaAdminOperations.computeAllDeviceSummaries(admin.devices, admin.regions, allReleases)
    }
  val conflicts =
    remember(allReleases) {
      OtaAdminOperations.detectDuplicateConflicts(allReleases)
    }

  var pendingBulkAction by remember { mutableStateOf<BulkAdminAction?>(null) }

  pendingBulkAction?.let { action ->
    ForgeGlassAlertDialog(
      onDismissRequest = { pendingBulkAction = null },
      title = "Confirm: ${action.label}",
      message =
        "This runs across all loaded update files. A backup copy is saved automatically first. " +
          "Any update that fails safety checks (missing HTTPS link, zero size, bad or empty SHA-256) stays strictly blocked.",
      confirmLabel = "Run Safely",
      confirmTestTag = "bulk_action_confirm_button",
      onConfirm = {
        pendingBulkAction = null
        onRunBulkAction(action)
      },
      accentColor =
        if (action == BulkAdminAction.PAUSE_ACTIVE) StatusAmber else MaterialTheme.colorScheme.primary,
    )
  }

  val scoreColor =
    when {
      readiness.scorePercent >= 80 -> StatusEmerald
      readiness.scorePercent >= 50 -> StatusAmber
      else -> StatusCoral
    }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    if (isStaleFallbackActive) {
      item(key = "health_stale_banner") {
        ForgeGlassBanner(
          accentColor = StatusAmber,
          modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Filled.CloudOff, contentDescription = null, tint = StatusAmber)
            Text(
              text = "Offline fallback is active: showing the last saved verified update list until the network responds.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }

    item(key = "health_readiness_card") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Live Readiness Score",
          subtitle = "How healthy and safe your updates look right now",
          trailing = {
            StatusBadge(
              text = "${readiness.scorePercent}%",
              color = scoreColor,
            )
          },
        ) {
          LinearProgressIndicator(
            progress = { (readiness.scorePercent / 100f).coerceIn(0f, 1f) },
            color = scoreColor,
            trackColor = scoreColor.copy(alpha = 0.16f),
            modifier =
              Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(ForgeShapeTokens.Small)
                .testTag("health_readiness_progress"),
          )
          Spacer(modifier = Modifier.height(12.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            StatusBadge("${readiness.readyCount} Ready", StatusEmerald)
            StatusBadge("${readiness.haltedOrBlockedCount} Blocked / Halted", StatusCoral)
            StatusBadge("${readiness.pausedCount} Paused", StatusAmber)
            StatusBadge("${readiness.scheduledCount} Scheduled", MaterialTheme.colorScheme.secondary)
            StatusBadge(
              "${readiness.coveredRegions}/${readiness.totalActiveRegions} Regions Ready",
              MaterialTheme.colorScheme.primary,
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            readiness.insights.forEach { tip ->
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

    item(key = "health_beta_applications") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        DeveloperBetaApplicationsCard(
          applications = admin.applications,
          trackControls = admin.trackControls,
          availableReleases = allReleases,
          devices = admin.devices,
          regions = admin.regions,
          betaFormSchema = admin.betaFormSchema,
          defaultDevice = uiState.updater.device.ifBlank { admin.devices.firstOrNull()?.codename.orEmpty() },
          defaultRegion = uiState.updater.region.ifBlank { admin.regions.firstOrNull { it.isActive }?.code ?: "gl" },
          applicationsFilePath = uiState.gitHubConfig.applicationsPath(),
          isSyncingApplications = admin.isSyncingApplications,
          onReviewApplication = onReviewApplication,
          onDeleteApplication = onDeleteApplication,
          onUpdateBetaFormSchema = onUpdateBetaFormSchema,
          onSyncApplications = onSyncApplications,
          onUpdateTrackControl = onUpdateTrackControl,
          onAddAllowlistEntry = onAddAllowlistEntry,
          onRemoveAllowlistEntry = onRemoveAllowlistEntry,
        )
      }
    }

    item(key = "health_bulk_actions") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Bulk Rollout Controls",
          subtitle = "Update multiple releases at once. Unverified or empty-SHA files are always blocked automatically.",
          trailing = {
            Icon(Icons.Filled.HealthAndSafety, contentDescription = null, tint = StatusEmerald)
          },
        ) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeOutlinedButton(
              onClick = { pendingBulkAction = BulkAdminAction.PAUSE_ACTIVE },
              enabled = allReleases.isNotEmpty(),
              modifier = Modifier.testTag("bulk_pause_active"),
            ) {
              Icon(Icons.Filled.PauseCircle, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Pause Active")
            }
            ForgeOutlinedButton(
              onClick = { pendingBulkAction = BulkAdminAction.RESUME_VERIFIED },
              enabled = allReleases.isNotEmpty(),
              modifier = Modifier.testTag("bulk_resume_safe"),
            ) {
              Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Resume Safe")
            }
            ForgeOutlinedButton(
              onClick = { pendingBulkAction = BulkAdminAction.PROMOTE_NEXT_WAVE },
              enabled = allReleases.isNotEmpty(),
              modifier = Modifier.testTag("bulk_promote_wave"),
            ) {
              Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Next Group (+25%)")
            }
            ForgeButton(
              onClick = { pendingBulkAction = BulkAdminAction.ROLLOUT_100 },
              enabled = allReleases.isNotEmpty(),
              modifier = Modifier.testTag("bulk_rollout_100"),
            ) {
              Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Open to 100%")
            }
          }
          admin.lastBulkActionSummary?.let { summary ->
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = summary,
              style = SystemFontCaption,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }

    if (conflicts.isNotEmpty()) {
      item(key = "health_conflicts_card") {
        val isDarkConflict = MaterialTheme.colorScheme.background.red < 0.2f
        val coralInk = adaptiveSemanticInk(StatusCoral, isDarkConflict)
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          SectionCard(
            title = "Problems to Fix (${conflicts.size})",
            subtitle = "Overlapping updates or reused download links found across your loaded files",
            trailing = {
              Icon(Icons.Filled.Warning, contentDescription = null, tint = coralInk)
            },
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              conflicts.forEach { conflict ->
                Surface(
                  shape = ForgeShapeTokens.Small,
                  color = StatusCoral.copy(alpha = 0.08f),
                  border = BorderStroke(1.dp, coralInk.copy(alpha = 0.35f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = conflict.title,
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                      color = coralInk,
                    )
                    Text(
                      text = conflict.detail,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    FlowRow(
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                      verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      conflict.releases.take(3).forEach { rel ->
                        ForgeOutlinedButton(
                          onClick = { onEditRelease(rel) },
                          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                          Text("Edit ${rel.device}/${rel.region.uppercase()} (${rel.toIncremental})")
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
    }

    if (deviceSummaries.isNotEmpty()) {
      item(key = "health_all_devices") {
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          SectionCard(
            title = "All Phones Overview",
            subtitle = "Tap any phone to view, sort, and manage its updates",
            trailing = {
              Icon(Icons.Filled.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            },
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              deviceSummaries.forEach { dev ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                      text = "${dev.displayName} (${dev.deviceCodename})",
                      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                      text = "${dev.readyCount} ready • ${dev.blockedCount} blocked • ${dev.coveredRegions}/${dev.totalActiveRegions} regions ready",
                      style = SystemFontCaption,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  ForgeOutlinedButton(
                    onClick = { onInspectDevice(dev.deviceCodename) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                  ) {
                    Text("View")
                  }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
              }
            }
          }
        }
      }
    }

    item(key = "health_schedule_watch") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Schedule & Expiry Watch",
          subtitle = "Keep an eye on upcoming launches and updates ending soon",
          trailing = {
            Icon(Icons.Filled.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          },
        ) {
          if (scheduleWatch.isEmpty()) {
            Text(
              text = "No upcoming launch times or expiring updates right now.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              scheduleWatch.forEach { item ->
                val badgeColor =
                  when (item.category) {
                    ScheduleWatchCategory.SCHEDULED -> MaterialTheme.colorScheme.primary
                    ScheduleWatchCategory.EXPIRING_SOON -> StatusAmber
                    ScheduleWatchCategory.EXPIRED -> StatusCoral
                  }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                      text = "${item.release.device}/${item.release.region.uppercase()} • ${item.release.fromIncremental} -> ${item.release.toIncremental}",
                      style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = TABULAR_NUMBERS,
                      ),
                    )
                    Text(
                      text = item.note,
                      style = SystemFontCaption,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  StatusBadge(item.category.label, badgeColor)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
              }
            }
          }
        }
      }
    }

    item(key = "health_snapshots_restore") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Past-Version Backups",
          subtitle = "Save a local copy before big edits or restore a previous draft safely",
          trailing = {
            Icon(Icons.Filled.Restore, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          },
        ) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeOutlinedButton(
              onClick = { onCaptureSnapshot("Manual backup") },
              enabled = admin.stagedManifests.isNotEmpty(),
              modifier = Modifier.testTag("health_save_snapshot_button"),
            ) {
              Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Save Backup Now")
            }
            ForgeOutlinedButton(
              onClick = { onNavigateSection(DeveloperSection.ROLLOUT) },
              modifier = Modifier.testTag("health_open_git_history_button"),
            ) {
              Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("View Online History")
            }
          }
          Spacer(modifier = Modifier.height(10.dp))
          if (admin.localSnapshots.isEmpty()) {
            Text(
              text = "No backups saved in this session yet. Backups are also created automatically before any bulk change.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              admin.localSnapshots.forEach { snap ->
                Surface(
                  shape = ForgeShapeTokens.Small,
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(10.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                      Text(
                        text = snap.label,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                      )
                      Text(
                        text = "${snap.timestampLabel} • ${snap.manifestsJsonByPath.size} file(s)",
                        style = SystemFontCaption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    ForgeOutlinedButton(
                      onClick = { onRestoreSnapshot(snap.id) },
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                      Text("Restore")
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    item(key = "health_activity_log") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        if (admin.activityLog.isEmpty()) {
          EmptyStatePanel(
            icon = Icons.Filled.History,
            title = "Activity log is quiet",
            message = "Bulk changes, exports, backups, and compatibility checks from this session appear here.",
          )
        } else {
          SectionCard(
            title = "Session Activity Log (${admin.activityLog.size})",
            subtitle = "Recent actions taken while you have Admin mode open",
            trailing = {
              ForgeOutlinedButton(
                onClick = onClearActivityLog,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.testTag("health_clear_log_button"),
              ) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Clear")
              }
            },
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              admin.activityLog.take(25).forEach { entry ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.Top,
                ) {
                  Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                      text = entry.action,
                      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                      color = if (entry.isWarning) StatusAmber else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = entry.detail,
                      style = SystemFontCaption,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Text(
                    text = entry.timestampLabel,
                    style = SystemFontCaption.copy(fontFeatureSettings = TABULAR_NUMBERS),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
              }
            }
          }
        }
      }
    }
  }
}
