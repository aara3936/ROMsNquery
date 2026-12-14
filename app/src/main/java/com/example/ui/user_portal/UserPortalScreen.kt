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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.download.DownloadStatus
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.domain.UpdateResolution
import com.example.ui.OtaForgeUiState
import com.example.ui.components.ChannelBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PackageTypeBadge
import com.example.ui.components.ReleaseStatusBadge
import com.example.ui.components.SectionCard
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.forgeSnappySpring
import com.example.ui.theme.forgeSpatialSpring
import com.example.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserPortalScreen(
  uiState: OtaForgeUiState,
  onUpdateContext: (String, String, ReleaseChannel?, Boolean) -> Unit,
  onSyncLiveTelemetry: () -> Unit,
  onToggleBackgroundAlerts: (Boolean) -> Unit,
  onTestNotification: () -> Unit,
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
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val updater = uiState.updater
  val config = uiState.gitHubConfig
  val reducedMotion = LocalPrefersReducedMotion.current
  var showFeedConfig by remember { mutableStateOf(!config.isValidRepoConfig() || updater.device.isBlank()) }
  var pendingVerifyRelease by remember { mutableStateOf<OtaRelease?>(null) }

  LaunchedEffect(config.owner, config.repo, config.branch, config.dataRoot, updater.device, updater.region) {
    if (config.isValidRepoConfig() &&
        updater.device.isNotBlank() &&
        updater.region.isNotBlank() &&
        !updater.isChecking &&
        updater.resolution == null &&
        updater.errorMessage == null) {
      onCheckUpdates()
    }
  }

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

  val fullReleaseById =
    remember(updater.fetchedReleases) {
      updater.fetchedReleases.associateBy { it.releaseId }
    }
  val portalDownloadEligible = updater.resolution is UpdateResolution.UpdateAvailable
  val portalGatedReason =
    when (val res = updater.resolution) {
      is UpdateResolution.BuildHalted ->
        "Downloads paused: ${res.reasonSummary}"
      is UpdateResolution.ScheduledComingSoon ->
        "Downloads locked until scheduled rollout opens (${res.publishAtIso.ifBlank { "pending" }})."
      is UpdateResolution.StagedNotInSlab ->
        "Downloads gated: your device group is outside the current staged rollout window."
      is UpdateResolution.UpToDate ->
        "Your device is already up to date with the latest eligible build."
      is UpdateResolution.NoUpdateAvailable ->
        res.reason
      else -> null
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

    // 2. Clean Device & Region Selector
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
            onSyncLiveTelemetry = onSyncLiveTelemetry,
            onToggleBackgroundAlerts = handleToggleAlerts,
            onTestNotification = onTestNotification,
          )
        }
      }
    }

    if (updater.errorMessage != null) {
      item {
        Surface(
          modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          color = StatusCoral.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, StatusCoral.copy(alpha = 0.50f)),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = StatusCoral)
            Text(
              text = updater.errorMessage,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }

    // 3. Resolution Outcome & Changelog
    if (updater.resolution != null) {
      item {
        Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
          UserResolutionCard(resolution = updater.resolution)
        }
      }
    }

    // 4. Direct User Downloads, Download Manager Slots, Released Builds & Local Storage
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
          SectionCard(
            title = "Direct User Downloads",
            subtitle =
              "Official package feeds for ${updater.device.ifBlank { "device" }} (${updater.region.uppercase()})",
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              if (!portalDownloadEligible && !portalGatedReason.isNullOrBlank()) {
                Text(
                  text = portalGatedReason,
                  style = MaterialTheme.typography.bodySmall,
                  color =
                    if (updater.resolution is UpdateResolution.BuildHalted) StatusCoral
                    else StatusAmber,
                )
              }
              updater.userDownloadPackages.forEach { pkg ->
                val backedRelease = fullReleaseById[pkg.releaseId] ?: pkg.toOtaRelease()
                val packageValid =
                  !backedRelease.halted &&
                    backedRelease.status == ReleaseStatus.ACTIVE &&
                    Formatters.isValidHttpUrl(backedRelease.url)
                val canDownload = portalDownloadEligible && packageValid
                val disabledLabel =
                  when {
                    updater.resolution is UpdateResolution.BuildHalted || backedRelease.halted -> "Halted"
                    updater.resolution is UpdateResolution.ScheduledComingSoon -> "Scheduled"
                    updater.resolution is UpdateResolution.StagedNotInSlab -> "Staged"
                    updater.resolution is UpdateResolution.UpToDate -> "Up to Date"
                    !Formatters.isValidHttpUrl(backedRelease.url) -> "Invalid URL"
                    else -> "Unavailable"
                  }

                Surface(
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                  shape = RoundedCornerShape(12.dp),
                  border =
                    BorderStroke(
                      1.dp,
                      MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f),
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
                          text = pkg.title.ifBlank { backedRelease.romVersion.ifBlank { backedRelease.toIncremental } },
                          style = MaterialTheme.typography.titleSmall,
                          fontWeight = FontWeight.SemiBold,
                          color = MaterialTheme.colorScheme.onSurface,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        if (pkg.fileName.isNotBlank()) {
                          Text(
                            text = pkg.fileName,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                      }
                      ChannelBadge(channel = backedRelease.channel)
                    }
                    Text(
                      text =
                        buildString {
                          append(backedRelease.packageType.badgeLabel)
                          if (backedRelease.sizeBytes > 0L) {
                            append(" • ${Formatters.formatBytes(backedRelease.sizeBytes)}")
                          }
                          if (backedRelease.sha256.isNotBlank()) {
                            append(" • SHA-256 ${backedRelease.sha256.take(12)}...")
                          }
                        },
                      style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (backedRelease.changelog.isNotBlank()) {
                      Text(
                        text = backedRelease.changelog,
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
                        onClick = { onStartDownload(backedRelease) },
                        enabled = canDownload,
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
                          text = if (canDownload) "Download ROM" else disabledLabel,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      OutlinedButton(
                        onClick = { openExternalUrl(context, backedRelease.url, onShowMessage) },
                        enabled = canDownload,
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
        } else if (updater.fetchedReleases.isEmpty() &&
            !updater.isChecking &&
            updater.errorMessage == null &&
            updater.resolution != null) {
          EmptyStatePanel(
            icon = Icons.Filled.Inventory2,
            title = "No Releases Published Yet",
            message =
              "No downloadable ROM packages are available yet for ${updater.device.ifBlank { "this device" }} (${updater.region.uppercase()}). Tap Check for Update after publishing a release.",
            actionLabel = "Check Again",
            onAction = onCheckUpdates,
          )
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
          SectionCard(
            title = "Available Releases (${updater.fetchedReleases.size})",
            subtitle = "All builds published for ${updater.device.ifBlank { "device" }} (${updater.region.uppercase()})",
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              updater.fetchedReleases.forEach { rel ->
                val releaseActive =
                  !rel.halted &&
                    rel.status == ReleaseStatus.ACTIVE &&
                    Formatters.isValidHttpUrl(rel.url) &&
                    portalDownloadEligible
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    FlowRow(
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                      verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      PackageTypeBadge(rel.packageType)
                      ChannelBadge(rel.channel)
                      ReleaseStatusBadge(rel.status)
                    }
                    Text(
                      text =
                        buildString {
                          if (rel.romVersion.isNotBlank()) append("${rel.romVersion} • ")
                          append("${rel.fromIncremental} -> ${rel.toIncremental}")
                          if (rel.sizeBytes > 0L) append(" (${Formatters.formatBytes(rel.sizeBytes)})")
                        },
                      style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontFeatureSettings = TABULAR_NUMBERS,
                      ),
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (rel.sha256.isNotBlank()) {
                      Text(
                        text = "SHA-256: ${rel.sha256.take(16)}...",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    if (rel.halted && rel.haltReason.isNotBlank()) {
                      Text(
                        text = rel.haltReason,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusCoral,
                      )
                    } else if (rel.changelog.isNotBlank()) {
                      Text(
                        text = rel.changelog,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Button(
                        onClick = { onStartDownload(rel) },
                        enabled = releaseActive,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier =
                          Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("user_release_download_${rel.releaseId}"),
                      ) {
                        Icon(
                          Icons.Filled.Download,
                          contentDescription = null,
                          modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                          text =
                            when {
                              releaseActive -> "Download ROM"
                              rel.halted || rel.status == ReleaseStatus.HALTED -> "Halted"
                              rel.status != ReleaseStatus.ACTIVE -> rel.status.label
                              !Formatters.isValidHttpUrl(rel.url) -> "Invalid URL"
                              else -> "Not Eligible"
                            },
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      OutlinedButton(
                        onClick = { openExternalUrl(context, rel.url, onShowMessage) },
                        enabled = releaseActive,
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
  onUpdateContext: (String, String, ReleaseChannel?, Boolean) -> Unit,
  onSyncLiveTelemetry: () -> Unit,
  onToggleBackgroundAlerts: (Boolean) -> Unit,
  onTestNotification: () -> Unit,
) {
  val updater = uiState.updater

  SectionCard(
    title = "Device, Region & Update Channel",
    subtitle = "Select your device model, region, and update channel",
    trailing = { Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
        Text(
          text = "Device Profile",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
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
              updater.channelFilter,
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
            updater.channelFilter,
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
            updater.channelFilter,
            updater.cacheBust,
          )
        },
        label = { Text("Region") },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
        modifier = Modifier.weight(0.75f).testTag("updater_region_input"),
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
              updater.channelFilter,
              updater.cacheBust,
            )
          },
          label = { Text(reg.code.uppercase(), style = MaterialTheme.typography.labelMedium) },
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = "Preferred Channel",
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSurface,
    )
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
            null,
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
              ch,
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
        Text(
          text = "Background OTA Update Alerts",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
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
  }
}
