package com.example.ui.user_portal

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.download.DownloadStatus
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.domain.UpdateResolution
import com.example.ui.OtaForgeUiState
import com.example.ui.components.ChannelBadge
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.ReleaseStatusBadge
import com.example.ui.components.SectionCard
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.forgeSnappySpring
import com.example.ui.theme.forgeSpatialSpring
import com.example.util.Formatters
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserPortalScreen(
  uiState: OtaForgeUiState,
  onUpdateContext: (String, String, String, ReleaseChannel?, Int, Boolean) -> Unit,
  onUpdateOemContext: (String, String, String, String, Boolean, Int, Boolean) -> Unit,
  onToggleManualOverride: (Boolean) -> Unit,
  onSyncLiveTelemetry: () -> Unit,
  onToggleBackgroundAlerts: (Boolean) -> Unit,
  onTestNotification: () -> Unit,
  onRandomizeBucket: () -> Unit,
  onCheckUpdates: () -> Unit,
  onStartDownload: (OtaRelease) -> Unit,
  onPauseDownload: (PackageType) -> Unit,
  onCancelDownload: (PackageType) -> Unit,
  onVerifyDownloaded: (PackageType) -> Unit,
  onVerifyLocalFile: (PackageType, Uri, OtaRelease) -> Unit,
  onExportPackage: (PackageType) -> Unit,
  onDismissMismatchExport: () -> Unit = {},
  onConfirmMismatchExport: () -> Unit = {},
  onRefreshLocalPackages: () -> Unit = {},
  onDeleteLocalPackage: (String) -> Unit = {},
  onClearLocalPackages: (Boolean) -> Unit = {},
  onImportShareConfig: (String) -> Boolean = { false },
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val updater = uiState.updater
  val config = uiState.gitHubConfig
  val reducedMotion = LocalPrefersReducedMotion.current
  var showFeedConfig by remember { mutableStateOf(!config.isValidRepoConfig() || updater.device.isBlank()) }
  var pendingVerifyRelease by remember { mutableStateOf<OtaRelease?>(null) }

  updater.pendingMismatchExportType?.let { mismatchType ->
    AlertDialog(
      onDismissRequest = onDismissMismatchExport,
      title = { Text("SHA-256 Verification Mismatch") },
      text = {
        Text(
          "The downloaded ${mismatchType.badgeLabel} ZIP failed its SHA-256 checksum check. Flashing a corrupted package can fail or brick a partition. Do you still want to export it?",
        )
      },
      confirmButton = {
        Button(
          onClick = onConfirmMismatchExport,
          colors = ButtonDefaults.buttonColors(containerColor = StatusCoral),
          modifier = Modifier.testTag("confirm_mismatch_export_button"),
        ) {
          Text("Export Anyway")
        }
      },
      dismissButton = {
        TextButton(
          onClick = onDismissMismatchExport,
          modifier = Modifier.testTag("cancel_mismatch_export_button"),
        ) {
          Text("Cancel")
        }
      },
    )
  }

  val openDocumentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      val target = pendingVerifyRelease
      if (uri != null && target != null) {
        onVerifyLocalFile(target.packageType, uri, target)
      }
      pendingVerifyRelease = null
    }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        onToggleBackgroundAlerts(true)
      } else {
        onToggleBackgroundAlerts(false)
        onShowMessage("Notification permission denied. Enable it in Settings for OTA alerts.")
      }
    }

  val handleToggleAlerts: (Boolean) -> Unit = { wantEnabled ->
    if (!wantEnabled) {
      onToggleBackgroundAlerts(false)
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (granted) {
        onToggleBackgroundAlerts(true)
      } else {
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    } else {
      onToggleBackgroundAlerts(true)
    }
  }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // 1. Primary System Update Hero Card
    item {
      Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
        SystemUpdateHeroCard(
          uiState = uiState,
          onCheckUpdates = onCheckUpdates,
          onToggleSettings = { showFeedConfig = !showFeedConfig },
          isSettingsOpen = showFeedConfig,
        )
      }
    }

    // 2. Clean Device & Feed Selector (with collapsible Compatibility & Feed Source)
    item {
      AnimatedVisibility(
        visible = showFeedConfig,
        enter =
          fadeIn(forgeSnappySpring(reducedMotion)) +
            expandVertically(forgeSpatialSpring(reducedMotion)),
        exit =
          fadeOut(forgeSnappySpring(reducedMotion)) +
            shrinkVertically(forgeSpatialSpring(reducedMotion)),
      ) {
        Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
          UserFeedAndDeviceSettingsCard(
            uiState = uiState,
            onUpdateContext = onUpdateContext,
            onUpdateOemContext = onUpdateOemContext,
            onToggleManualOverride = onToggleManualOverride,
            onSyncLiveTelemetry = onSyncLiveTelemetry,
            onToggleBackgroundAlerts = handleToggleAlerts,
            onTestNotification = onTestNotification,
            onRandomizeBucket = onRandomizeBucket,
            onImportShareConfig = onImportShareConfig,
          )
        }
      }
    }

    if (updater.errorMessage != null) {
      item {
        Surface(
          modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          color = StatusCoral.copy(alpha = 0.12f),
          border = BorderStroke(1.dp, StatusCoral.copy(alpha = 0.45f)),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = StatusCoral)
            Text(text = updater.errorMessage, style = MaterialTheme.typography.bodyMedium)
          }
        }
      }
    }

    // 3. Resolution Outcome, OEM Diagnostics & Categorized Changelog
    if (updater.resolution != null) {
      item {
        Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
          UserResolutionCard(resolution = updater.resolution)
        }
      }
    }

    // 4. Separate Incremental OTA & Full ROM Downloaders
    item {
      Column(
        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Text(
          text = "Update Packages",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )

        if (updater.userDownloadPackages.isNotEmpty()) {
          val isHaltedResolution = updater.resolution is UpdateResolution.BuildHalted
          SectionCard(
            title = "Direct User Downloads",
            subtitle =
              "Verified package links from ${config.dataRoot}/downloads/${updater.device.ifBlank { "device" }}/${updater.region}.json",
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              if (isHaltedResolution) {
                Text(
                  text = "Downloads are paused while this release is halted by the maintainer.",
                  style = MaterialTheme.typography.bodySmall,
                  color = StatusCoral,
                )
              }
              updater.userDownloadPackages.forEach { pkg ->
                Surface(
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                  shape = RoundedCornerShape(12.dp),
                  border =
                    BorderStroke(
                      1.dp,
                      MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    ),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                          text = pkg.title,
                          style = MaterialTheme.typography.titleSmall,
                          fontWeight = FontWeight.SemiBold,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                          text = pkg.fileName,
                          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      ChannelBadge(channel = pkg.channel)
                    }
                    Text(
                      text =
                        "${pkg.packageType.badgeLabel} • ${Formatters.formatBytes(pkg.sizeBytes)} • SHA-256 ${pkg.sha256.take(12)}...",
                      style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (pkg.changelog.isNotBlank()) {
                      Text(
                        text = pkg.changelog,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Button(
                        onClick = { onStartDownload(pkg.toOtaRelease()) },
                        enabled = !isHaltedResolution,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier =
                          Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("user_direct_download_${pkg.releaseId}"),
                      ) {
                        Icon(
                          Icons.Filled.Download,
                          contentDescription = null,
                          modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                          text = if (isHaltedResolution) "Halted" else "Download ROM",
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      OutlinedButton(
                        onClick = { openExternalUrl(context, pkg.downloadUrl, onShowMessage) },
                        enabled = !isHaltedResolution,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.height(48.dp),
                      ) {
                        Icon(
                          Icons.Filled.OpenInBrowser,
                          contentDescription = "Open download in browser",
                          modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Browser", maxLines = 1)
                      }
                    }
                  }
                }
              }
            }
          }
        }

        IndependentRomDownloadCard(
          slot = uiState.downloads.incrementalSlot,
          history = uiState.downloads.incrementalHistory,
          onStartOrResume = onStartDownload,
          onPause = { onPauseDownload(PackageType.INCREMENTAL) },
          onCancel = { onCancelDownload(PackageType.INCREMENTAL) },
          onVerifyDownloaded = { onVerifyDownloaded(PackageType.INCREMENTAL) },
          onExportToDownloads = { onExportPackage(PackageType.INCREMENTAL) },
          onPickLocalVerify = { rel ->
            pendingVerifyRelease = rel
            openDocumentLauncher.launch(arrayOf("*/*"))
          },
          onOpenExternal = { url -> openExternalUrl(context, url, onShowMessage) },
          onCopied = onShowMessage,
        )

        IndependentRomDownloadCard(
          slot = uiState.downloads.fullSlot,
          history = uiState.downloads.fullHistory,
          onStartOrResume = onStartDownload,
          onPause = { onPauseDownload(PackageType.FULL) },
          onCancel = { onCancelDownload(PackageType.FULL) },
          onVerifyDownloaded = { onVerifyDownloaded(PackageType.FULL) },
          onExportToDownloads = { onExportPackage(PackageType.FULL) },
          onPickLocalVerify = { rel ->
            pendingVerifyRelease = rel
            openDocumentLauncher.launch(arrayOf("*/*"))
          },
          onOpenExternal = { url -> openExternalUrl(context, url, onShowMessage) },
          onCopied = onShowMessage,
        )

        val readyRelease =
          listOf(uiState.downloads.incrementalSlot, uiState.downloads.fullSlot)
            .firstOrNull {
              it.release != null &&
                (it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.VERIFIED_OK)
            }
            ?.release
        if (readyRelease != null) {
          val devEntry =
            uiState.admin.devices.firstOrNull {
              it.codename.equals(readyRelease.device.trim(), ignoreCase = true) ||
                it.aliases.any { a -> a.equals(readyRelease.device.trim(), ignoreCase = true) }
            }
          DeviceFlashingGuideCard(
            deviceEntry = devEntry,
            readyRelease = readyRelease,
          )
        }

        if (updater.fetchedReleases.isNotEmpty()) {
          CollapsibleSection(
            title = "Regional Release Archive (${updater.fetchedReleases.size})",
            subtitle = "All builds listed in ${updater.device.ifBlank { "device" }}/${updater.region}.json",
            initiallyExpanded = false,
            testTag = "user_release_archive_toggle",
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              updater.fetchedReleases.forEach { rel ->
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    FlowRow(
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                      verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      ChannelBadge(rel.channel)
                      ReleaseStatusBadge(rel.status)
                    }
                    Text(
                      text = "${rel.fromIncremental} -> ${rel.toIncremental} (${Formatters.formatBytes(rel.sizeBytes)})",
                      style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontFeatureSettings = TABULAR_NUMBERS,
                      ),
                    )
                    if (rel.changelog.isNotBlank()) {
                      Text(
                        text = rel.changelog,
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

        DownloadedPackagesStorageCard(
          packages = updater.localPackages,
          onRefresh = onRefreshLocalPackages,
          onDeleteFile = onDeleteLocalPackage,
          onClearPackages = onClearLocalPackages,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserFeedAndDeviceSettingsCard(
  uiState: OtaForgeUiState,
  onUpdateContext: (String, String, String, ReleaseChannel?, Int, Boolean) -> Unit,
  onUpdateOemContext: (String, String, String, String, Boolean, Int, Boolean) -> Unit,
  onToggleManualOverride: (Boolean) -> Unit,
  onSyncLiveTelemetry: () -> Unit,
  onToggleBackgroundAlerts: (Boolean) -> Unit,
  onTestNotification: () -> Unit,
  onRandomizeBucket: () -> Unit,
  onImportShareConfig: (String) -> Boolean,
) {
  val updater = uiState.updater

  SectionCard(
    title = "Device, Region & Update Channel",
    subtitle = "Select your phone model, region, and current build to check for updates",
    trailing = { Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
        Text("Device Profile", style = MaterialTheme.typography.labelLarge)
        if (updater.hardwareLabel.isNotBlank()) {
          Text(
            text = "Hardware: ${updater.hardwareLabel}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      OutlinedButton(
        onClick = onSyncLiveTelemetry,
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.height(48.dp).testTag("sync_live_hardware_button"),
      ) {
        Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Auto-Detect", style = MaterialTheme.typography.labelMedium, maxLines = 1)
      }
    }
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      uiState.admin.devices.forEach { dev ->
        val isMatch =
          updater.device.equals(dev.codename, ignoreCase = true) ||
            dev.aliases.any { it.equals(updater.device.trim(), ignoreCase = true) }
        FilterChip(
          selected = isMatch,
          onClick = {
            onUpdateContext(
              dev.codename,
              updater.region,
              updater.currentIncremental,
              updater.channelFilter,
              updater.clientBucket,
              updater.cacheBust,
            )
          },
          label = { Text("${dev.displayName} (${dev.codename})") },
        )
      }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = updater.device,
        onValueChange = {
          onUpdateContext(
            it,
            updater.region,
            updater.currentIncremental,
            updater.channelFilter,
            updater.clientBucket,
            updater.cacheBust,
          )
        },
        label = { Text("Device") },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
        modifier = Modifier.weight(1f).testTag("updater_device_input"),
      )
      OutlinedTextField(
        value = updater.region,
        onValueChange = {
          onUpdateContext(
            updater.device,
            it,
            updater.currentIncremental,
            updater.channelFilter,
            updater.clientBucket,
            updater.cacheBust,
          )
        },
        label = { Text("Region") },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
        modifier = Modifier.weight(0.75f).testTag("updater_region_input"),
      )
      OutlinedTextField(
        value = updater.currentIncremental,
        onValueChange = {
          onUpdateContext(
            updater.device,
            updater.region,
            it,
            updater.channelFilter,
            updater.clientBucket,
            updater.cacheBust,
          )
        },
        label = { Text("Build ID") },
        singleLine = true,
        textStyle =
          MaterialTheme.typography.bodyMedium.copy(
            fontFamily = MonoFontFamily,
            fontFeatureSettings = TABULAR_NUMBERS,
          ),
        modifier = Modifier.weight(0.85f).testTag("updater_incremental_input"),
      )
    }

    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      uiState.admin.regions.forEach { reg ->
        FilterChip(
          selected = updater.region.equals(reg.code, ignoreCase = true),
          onClick = {
            onUpdateContext(
              updater.device,
              reg.code,
              updater.currentIncremental,
              updater.channelFilter,
              updater.clientBucket,
              updater.cacheBust,
            )
          },
          label = { Text(reg.code.uppercase(), style = MaterialTheme.typography.labelMedium) },
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))
    Text("Preferred Channel", style = MaterialTheme.typography.labelLarge)
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      FilterChip(
        selected = updater.channelFilter == null,
        onClick = {
          onUpdateContext(
            updater.device,
            updater.region,
            updater.currentIncremental,
            null,
            updater.clientBucket,
            updater.cacheBust,
          )
        },
        label = { Text("Any") },
      )
      ReleaseChannel.entries.forEach { ch ->
        FilterChip(
          selected = updater.channelFilter == ch,
          onClick = {
            onUpdateContext(
              updater.device,
              updater.region,
              updater.currentIncremental,
              ch,
              updater.clientBucket,
              updater.cacheBust,
            )
          },
          label = { Text(ch.label) },
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
        Text("Background OTA Update Alerts", style = MaterialTheme.typography.bodyMedium)
        Text(
          text = "Check for system updates on Wi-Fi every 6h & notify",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Switch(
        checked = updater.backgroundAlertsEnabled,
        onCheckedChange = onToggleBackgroundAlerts,
        modifier = Modifier.testTag("background_ota_alerts_switch"),
      )
    }
    if (updater.backgroundAlertsEnabled) {
      Spacer(modifier = Modifier.height(8.dp))
      OutlinedButton(
        onClick = onTestNotification,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("test_ota_notification_button"),
      ) {
        Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Preview Update Notification", maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }

    Spacer(modifier = Modifier.height(12.dp))
    CollapsibleSection(
      title = "Advanced Telemetry & Rollout Group",
      subtitle = "Android ${updater.currentOsVersion} • Battery ${updater.batteryPercent}% • Group ${updater.clientBucket}",
      initiallyExpanded = false,
      testTag = "user_advanced_telemetry_toggle",
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
          Text("Test Custom Device Values", style = MaterialTheme.typography.bodySmall)
          Text(
            text =
              if (updater.manualTelemetryOverride) "Using custom OS, battery & network settings below"
              else "Reading live device hardware & battery telemetry",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = updater.manualTelemetryOverride,
          onCheckedChange = onToggleManualOverride,
          modifier = Modifier.testTag("manual_telemetry_override_switch"),
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = updater.currentOsVersion,
          onValueChange = {
            onUpdateOemContext(
              it,
              updater.carrierSku,
              updater.hardwareRevision,
              updater.nvId,
              updater.isBootloaderLocked,
              updater.batteryPercent,
              updater.isWifiConnected,
            )
          },
          label = { Text("Android OS") },
          singleLine = true,
          modifier = Modifier.weight(0.8f).testTag("updater_os_input"),
        )
        OutlinedTextField(
          value = updater.carrierSku,
          onValueChange = {
            onUpdateOemContext(
              updater.currentOsVersion,
              it,
              updater.hardwareRevision,
              updater.nvId,
              updater.isBootloaderLocked,
              updater.batteryPercent,
              updater.isWifiConnected,
            )
          },
          label = { Text("Carrier SKU") },
          singleLine = true,
          modifier = Modifier.weight(1f).testTag("updater_carrier_input"),
        )
        OutlinedTextField(
          value = updater.batteryPercent.toString(),
          onValueChange = { v ->
            val parsed = v.toIntOrNull()?.coerceIn(0, 100) ?: 0
            onUpdateOemContext(
              updater.currentOsVersion,
              updater.carrierSku,
              updater.hardwareRevision,
              updater.nvId,
              updater.isBootloaderLocked,
              parsed,
              updater.isWifiConnected,
            )
          },
          label = { Text("Battery %") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          textStyle =
            MaterialTheme.typography.bodyMedium.copy(
              fontFamily = MonoFontFamily,
              fontFeatureSettings = TABULAR_NUMBERS,
            ),
          modifier = Modifier.weight(0.8f).testTag("updater_battery_input"),
        )
      }

      Spacer(modifier = Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = updater.hardwareRevision,
          onValueChange = {
            onUpdateOemContext(
              updater.currentOsVersion,
              updater.carrierSku,
              it,
              updater.nvId,
              updater.isBootloaderLocked,
              updater.batteryPercent,
              updater.isWifiConnected,
            )
          },
          label = { Text("HW Revision") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
          value = updater.nvId,
          onValueChange = {
            onUpdateOemContext(
              updater.currentOsVersion,
              updater.carrierSku,
              updater.hardwareRevision,
              it,
              updater.isBootloaderLocked,
              updater.batteryPercent,
              updater.isWifiConnected,
            )
          },
          label = { Text("NV ID") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
      }

      Spacer(modifier = Modifier.height(8.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        FilterChip(
          selected = updater.isBootloaderLocked,
          onClick = {
            onUpdateOemContext(
              updater.currentOsVersion,
              updater.carrierSku,
              updater.hardwareRevision,
              updater.nvId,
              !updater.isBootloaderLocked,
              updater.batteryPercent,
              updater.isWifiConnected,
            )
          },
          label = {
            Text(if (updater.isBootloaderLocked) "Bootloader: Locked" else "Bootloader: Unlocked")
          },
        )
        FilterChip(
          selected = updater.isWifiConnected,
          onClick = {
            onUpdateOemContext(
              updater.currentOsVersion,
              updater.carrierSku,
              updater.hardwareRevision,
              updater.nvId,
              updater.isBootloaderLocked,
              updater.batteryPercent,
              !updater.isWifiConnected,
            )
          },
          label = { Text(if (updater.isWifiConnected) "Network: Wi-Fi" else "Network: Mobile Data") },
        )
      }

      Spacer(modifier = Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text(
            text = "Rollout Group: Bucket ${updater.clientBucket} (0–99)",
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
          )
          Text(
            text = "Determines which percentage wave receives staged rollouts first",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = onRandomizeBucket,
          modifier = Modifier.size(48.dp).testTag("randomize_bucket_button"),
        ) {
          Icon(Icons.Filled.Shuffle, contentDescription = "Randomize rollout bucket")
        }
      }
      Slider(
        value = updater.clientBucket.toFloat(),
        onValueChange = {
          onUpdateContext(
            updater.device,
            updater.region,
            updater.currentIncremental,
            updater.channelFilter,
            it.roundToInt(),
            updater.cacheBust,
          )
        },
        valueRange = 0f..99f,
        modifier = Modifier.testTag("client_bucket_slider"),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Always fetch latest live feed (bypass cache)",
          style = MaterialTheme.typography.bodySmall,
          modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Switch(
          checked = updater.cacheBust,
          onCheckedChange = {
            onUpdateContext(
              updater.device,
              updater.region,
              updater.currentIncremental,
              updater.channelFilter,
              updater.clientBucket,
              it,
            )
          },
          modifier = Modifier.testTag("cache_bust_switch"),
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))
    var shareConfigDraft by remember { mutableStateOf("") }
    CollapsibleSection(
      title = "Import Shared Feed Link or JSON",
      subtitle = "Paste an otaforge://config?... deep link or shared JSON snippet",
      initiallyExpanded = false,
      testTag = "user_import_share_toggle",
    ) {
      OutlinedTextField(
        value = shareConfigDraft,
        onValueChange = { shareConfigDraft = it },
        label = { Text("Shared Feed JSON or otaforge:// Link") },
        minLines = 2,
        maxLines = 4,
        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
        modifier = Modifier.fillMaxWidth().testTag("user_import_share_input"),
      )
      Spacer(modifier = Modifier.height(8.dp))
      Button(
        onClick = {
          if (onImportShareConfig(shareConfigDraft)) {
            shareConfigDraft = ""
          }
        },
        enabled = shareConfigDraft.isNotBlank(),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("user_import_share_button"),
      ) {
        Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Apply Shared Feed Config")
      }
    }
  }
}
