package com.example.ui.updater

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.download.DownloadHistoryItem
import com.example.data.download.DownloadSlotState
import com.example.data.download.DownloadStatus
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.domain.TraceStep
import com.example.domain.UpdateResolution
import com.example.ui.OtaForgeUiState
import com.example.ui.components.ChannelBadge
import com.example.ui.components.CopyableShaRow
import com.example.ui.components.KeyValueChip
import com.example.ui.components.PackageTypeBadge
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusSlate
import com.example.util.Formatters
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UpdaterScreen(
  uiState: OtaForgeUiState,
  onUpdateConfig: (String, String, String, String) -> Unit,
  onUpdateContext: (String, String, String, ReleaseChannel?, Int, Boolean) -> Unit,
  onRandomizeBucket: () -> Unit,
  onCheckUpdates: () -> Unit,
  onStartDownload: (OtaRelease) -> Unit,
  onPauseDownload: (PackageType) -> Unit,
  onCancelDownload: (PackageType) -> Unit,
  onVerifyDownloaded: (PackageType) -> Unit,
  onVerifyLocalFile: (PackageType, Uri, OtaRelease) -> Unit,
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val updater = uiState.updater
  val config = uiState.gitHubConfig
  var showTrace by remember { mutableStateOf(false) }
  var pendingVerifyRelease by remember { mutableStateOf<OtaRelease?>(null) }

  val openDocumentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      val target = pendingVerifyRelease
      if (uri != null && target != null) {
        onVerifyLocalFile(target.packageType, uri, target)
      }
      pendingVerifyRelease = null
    }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item {
      Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
        SectionCard(
          title = "ROM Client Updater",
          subtitle = "Read-only public OTA check via raw.githubusercontent.com",
          trailing = { StatusBadge(text = "Public Mode", color = MaterialTheme.colorScheme.primary) },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = config.owner,
              onValueChange = { onUpdateConfig(it, config.repo, config.branch, config.dataRoot) },
              label = { Text("GitHub Owner") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("updater_owner_input"),
            )
            OutlinedTextField(
              value = config.repo,
              onValueChange = { onUpdateConfig(config.owner, it, config.branch, config.dataRoot) },
              label = { Text("Repository") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("updater_repo_input"),
            )
          }

          Spacer(modifier = Modifier.height(8.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = config.branch,
              onValueChange = { onUpdateConfig(config.owner, config.repo, it, config.dataRoot) },
              label = { Text("Branch") },
              singleLine = true,
              modifier = Modifier.weight(0.9f).testTag("updater_branch_input"),
            )
            OutlinedTextField(
              value = config.dataRoot,
              onValueChange = { onUpdateConfig(config.owner, config.repo, config.branch, it) },
              label = { Text("Data Folder") },
              singleLine = true,
              modifier = Modifier.weight(1.1f).testTag("updater_folder_input"),
            )
          }

          Spacer(modifier = Modifier.height(6.dp))

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ota-data", "releases").forEach { preset ->
              FilterChip(
                selected = config.dataRoot.equals(preset, ignoreCase = true),
                onClick = { onUpdateConfig(config.owner, config.repo, config.branch, preset) },
                label = { Text(preset, style = MaterialTheme.typography.labelMedium) },
              )
            }
          }

          HorizontalDivider(
            modifier = Modifier.padding(vertical = 10.dp),
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
          )

          DeviceAndRegionInputs(
            devices = uiState.admin.devices,
            regions = uiState.admin.regions,
            selectedDevice = updater.device,
            selectedRegion = updater.region,
            currentIncremental = updater.currentIncremental,
            onDeviceChange = {
              onUpdateContext(
                it,
                updater.region,
                updater.currentIncremental,
                updater.channelFilter,
                updater.clientBucket,
                updater.cacheBust,
              )
            },
            onRegionChange = {
              onUpdateContext(
                updater.device,
                it,
                updater.currentIncremental,
                updater.channelFilter,
                updater.clientBucket,
                updater.cacheBust,
              )
            },
            onIncrementalChange = {
              onUpdateContext(
                updater.device,
                updater.region,
                it,
                updater.channelFilter,
                updater.clientBucket,
                updater.cacheBust,
              )
            },
          )

          Spacer(modifier = Modifier.height(10.dp))

          Text(
            text = "Channel Preference",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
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
              label = { Text("Any Channel") },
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

          // Client rollout bucket tester
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column {
                  Text(
                    text = "Client Rollout Bucket: ${updater.clientBucket}",
                    style = MaterialTheme.typography.titleSmall,
                  )
                  Text(
                    text = "Used to evaluate staged rollout slabs (0–99)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                IconButton(
                  onClick = onRandomizeBucket,
                  modifier = Modifier.size(48.dp).testTag("randomize_bucket_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Shuffle,
                    contentDescription = "Randomize rollout bucket",
                    tint = MaterialTheme.colorScheme.primary,
                  )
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
                  text = "Cache-bust raw GitHub CDN (?t=...)",
                  style = MaterialTheme.typography.bodySmall,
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
          }

          Spacer(modifier = Modifier.height(10.dp))

          if (config.isValidRepoConfig() && updater.device.isNotBlank() && updater.region.isNotBlank()) {
            Text(
              text = "Feed: ${config.rawUrl(updater.device, updater.region)}",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(10.dp))
          }

          Button(
            onClick = onCheckUpdates,
            enabled = !updater.isChecking,
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("updater_check_button"),
          ) {
            if (updater.isChecking) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Checking GitHub Feed...")
            } else {
              Icon(Icons.Filled.SystemUpdate, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Check for Updates")
            }
          }
        }
      }
    }

    if (updater.errorMessage != null) {
      item {
        Surface(
          modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          color = StatusCoral.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, StatusCoral.copy(alpha = 0.5f)),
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

    if (updater.resolution != null) {
      item {
        Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
          ResolutionSummaryCard(
            resolution = updater.resolution,
            showTrace = showTrace,
            onToggleTrace = { showTrace = !showTrace },
            onCopied = onShowMessage,
            onOpenUrl = { url -> openExternalUrl(context, url, onShowMessage) },
          )
        }
      }
    }

    item {
      Column(
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "Independent ROM Download Manager",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text =
            "Incremental delta and Full ROM packages run in isolated slots with independent pause/resume, cancellation, and SHA-256 verification.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        IndependentSlotCard(
          slot = uiState.downloads.incrementalSlot,
          history = uiState.downloads.incrementalHistory,
          onStartOrResume = onStartDownload,
          onPause = { onPauseDownload(PackageType.INCREMENTAL) },
          onCancel = { onCancelDownload(PackageType.INCREMENTAL) },
          onVerifyDownloaded = { onVerifyDownloaded(PackageType.INCREMENTAL) },
          onPickLocalVerify = { rel ->
            pendingVerifyRelease = rel
            openDocumentLauncher.launch(arrayOf("*/*"))
          },
          onOpenExternal = { url -> openExternalUrl(context, url, onShowMessage) },
          onCopied = onShowMessage,
        )

        IndependentSlotCard(
          slot = uiState.downloads.fullSlot,
          history = uiState.downloads.fullHistory,
          onStartOrResume = onStartDownload,
          onPause = { onPauseDownload(PackageType.FULL) },
          onCancel = { onCancelDownload(PackageType.FULL) },
          onVerifyDownloaded = { onVerifyDownloaded(PackageType.FULL) },
          onPickLocalVerify = { rel ->
            pendingVerifyRelease = rel
            openDocumentLauncher.launch(arrayOf("*/*"))
          },
          onOpenExternal = { url -> openExternalUrl(context, url, onShowMessage) },
          onCopied = onShowMessage,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceAndRegionInputs(
  devices: List<DeviceRegistryEntry>,
  regions: List<RegionRegistryEntry>,
  selectedDevice: String,
  selectedRegion: String,
  currentIncremental: String,
  onDeviceChange: (String) -> Unit,
  onRegionChange: (String) -> Unit,
  onIncrementalChange: (String) -> Unit,
) {
  Text(
    text = "Device Codename",
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
  Spacer(modifier = Modifier.height(6.dp))
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    devices.forEach { dev ->
      FilterChip(
        selected = selectedDevice.equals(dev.codename, ignoreCase = true),
        onClick = { onDeviceChange(dev.codename) },
        label = { Text(dev.codename, style = MaterialTheme.typography.labelMedium) },
      )
    }
  }
  Spacer(modifier = Modifier.height(6.dp))
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    OutlinedTextField(
      value = selectedDevice,
      onValueChange = onDeviceChange,
      label = { Text("Device") },
      singleLine = true,
      modifier = Modifier.weight(1f).testTag("updater_device_input"),
    )
    OutlinedTextField(
      value = selectedRegion,
      onValueChange = onRegionChange,
      label = { Text("Region") },
      singleLine = true,
      modifier = Modifier.weight(0.75f).testTag("updater_region_input"),
    )
    OutlinedTextField(
      value = currentIncremental,
      onValueChange = onIncrementalChange,
      label = { Text("Build ID") },
      singleLine = true,
      modifier = Modifier.weight(0.85f).testTag("updater_incremental_input"),
    )
  }

  Spacer(modifier = Modifier.height(8.dp))
  Text(
    text = "Region Presets",
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
  Spacer(modifier = Modifier.height(6.dp))
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    regions.forEach { reg ->
      FilterChip(
        selected = selectedRegion.equals(reg.code, ignoreCase = true),
        onClick = { onRegionChange(reg.code) },
        label = { Text(reg.code, style = MaterialTheme.typography.labelMedium) },
      )
    }
  }
}

@Composable
private fun ResolutionSummaryCard(
  resolution: UpdateResolution,
  showTrace: Boolean,
  onToggleTrace: () -> Unit,
  onCopied: (String) -> Unit,
  onOpenUrl: (String) -> Unit,
) {
  val (title, badgeText, badgeColor, subtitle) =
    when (resolution) {
      is UpdateResolution.UpdateAvailable ->
        listOf(
          "Update Available: ${resolution.primaryRelease.toIncremental}",
          "UPDATE AVAILABLE",
          StatusEmerald,
          resolution.matchReason,
        )
      is UpdateResolution.HeldBack ->
        listOf(
          "Update Held Back",
          "HELD IN SLAB / SCHEDULED",
          StatusAmber,
          resolution.reasonSummary,
        )
      is UpdateResolution.UpToDate ->
        listOf(
          "System Up to Date",
          "UP TO DATE",
          StatusEmerald,
          "Current incremental build '${resolution.currentIncremental}' matches the latest eligible release.",
        )
      is UpdateResolution.NoUpdateAvailable ->
        listOf(
          "No Update Available",
          "NO MATCH",
          StatusSlate,
          resolution.reason,
        )
    }

  val resolvedColor = badgeColor as androidx.compose.ui.graphics.Color
  val traceSteps =
    when (resolution) {
      is UpdateResolution.UpdateAvailable -> resolution.trace
      is UpdateResolution.HeldBack -> resolution.trace
      is UpdateResolution.UpToDate -> resolution.trace
      is UpdateResolution.NoUpdateAvailable -> resolution.trace
    }

  SectionCard(
    title = title as String,
    subtitle = subtitle as String,
    trailing = { StatusBadge(text = badgeText as String, color = resolvedColor) },
  ) {
    if (resolution is UpdateResolution.UpdateAvailable) {
      val rel = resolution.primaryRelease
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PackageTypeBadge(rel.packageType)
        ChannelBadge(rel.channel)
        StatusBadge(text = "Slab ${rel.rolloutSlab.formattedWindow()}", color = MaterialTheme.colorScheme.secondary)
      }
      Spacer(modifier = Modifier.height(10.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        KeyValueChip("From", rel.fromIncremental, Modifier.weight(1f))
        KeyValueChip("To", rel.toIncremental, Modifier.weight(1f))
        KeyValueChip("Size", Formatters.formatBytes(rel.sizeBytes), Modifier.weight(1f))
      }
      Spacer(modifier = Modifier.height(8.dp))
      CopyableShaRow(label = "Manifest SHA-256", sha256 = rel.sha256, onCopied = onCopied)
      if (rel.changelog.isNotBlank()) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = "Changelog: ${rel.changelog}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
      OutlinedButton(
        onClick = { onOpenUrl(rel.url) },
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("direct_download_link_button"),
      ) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Direct Download Link")
      }
    }

    if (resolution is UpdateResolution.HeldBack) {
      resolution.heldReleases.forEach { held ->
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = StatusAmber.copy(alpha = 0.1f),
          border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        ) {
          Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Filled.Schedule, contentDescription = null, tint = StatusAmber)
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${held.fromIncremental} -> ${held.toIncremental} (${held.packageType.badgeLabel})",
                style = MaterialTheme.typography.titleSmall,
              )
              Text(
                text =
                  "Slab ${held.rolloutSlab.formattedWindow()} • ${held.scheduleMode.label} ${held.publishAt}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }

    if (traceSteps.isNotEmpty()) {
      Spacer(modifier = Modifier.height(8.dp))
      TextButton(
        onClick = onToggleTrace,
        modifier = Modifier.testTag("toggle_resolution_trace"),
      ) {
        Text(if (showTrace) "Hide Evaluation Trace (${traceSteps.size})" else "Show Evaluation Trace (${traceSteps.size})")
      }
      AnimatedVisibility(visible = showTrace) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          traceSteps.forEach { step -> TraceStepRow(step) }
        }
      }
    }
  }
}

@Composable
fun TraceStepRow(step: TraceStep) {
  val color = if (step.passed) StatusEmerald else MaterialTheme.colorScheme.onSurfaceVariant
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = if (step.passed) Icons.Filled.CheckCircle else Icons.Filled.Schedule,
        contentDescription = null,
        tint = color,
        modifier = Modifier.size(16.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = step.routeLabel,
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        )
        Text(
          text = step.reason,
          style = MaterialTheme.typography.bodySmall,
          color = color,
        )
      }
    }
  }
}

@Composable
private fun IndependentSlotCard(
  slot: DownloadSlotState,
  history: List<DownloadHistoryItem>,
  onStartOrResume: (OtaRelease) -> Unit,
  onPause: () -> Unit,
  onCancel: () -> Unit,
  onVerifyDownloaded: () -> Unit,
  onPickLocalVerify: (OtaRelease) -> Unit,
  onOpenExternal: (String) -> Unit,
  onCopied: (String) -> Unit,
) {
  val release = slot.release
  val slotColor =
    when (slot.status) {
      DownloadStatus.VERIFIED_OK -> StatusEmerald
      DownloadStatus.VERIFIED_MISMATCH, DownloadStatus.FAILED -> StatusCoral
      DownloadStatus.DOWNLOADING, DownloadStatus.VERIFYING -> MaterialTheme.colorScheme.primary
      DownloadStatus.PAUSED -> StatusAmber
      DownloadStatus.COMPLETED -> StatusEmerald
      else -> StatusSlate
    }

  SectionCard(
    title = "${slot.packageType.badgeLabel} Download Queue",
    subtitle =
      if (release != null) "${release.device} • ${release.region} • ${release.fromIncremental} -> ${release.toIncremental}"
      else "No active ${slot.packageType.wireValue} candidate queued",
    trailing = {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PackageTypeBadge(slot.packageType)
        StatusBadge(text = slot.status.name.replace('_', ' '), color = slotColor)
      }
    },
  ) {
    if (release == null) {
      Text(
        text =
          "Run 'Check for Updates' above. Matching ${slot.packageType.wireValue} packages appear here independently.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        KeyValueChip("From -> To", "${release.fromIncremental} -> ${release.toIncremental}", Modifier.weight(1f))
        KeyValueChip("Slab", release.rolloutSlab.formattedWindow(), Modifier.weight(0.75f))
        KeyValueChip("Size", Formatters.formatBytes(release.sizeBytes), Modifier.weight(0.85f))
      }

      Spacer(modifier = Modifier.height(8.dp))
      CopyableShaRow(
        label = "${slot.packageType.badgeLabel} SHA-256",
        sha256 = release.sha256,
        onCopied = onCopied,
        testTag = "copy_sha_${slot.packageType.wireValue}",
      )

      if (slot.status == DownloadStatus.DOWNLOADING ||
          slot.status == DownloadStatus.PAUSED ||
          slot.downloadedBytes > 0L) {
        Spacer(modifier = Modifier.height(10.dp))
        LinearProgressIndicator(
          progress = { slot.progressFraction },
          modifier = Modifier.fillMaxWidth().height(8.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "${(slot.progressFraction * 100).roundToInt()}% • ${Formatters.formatBytes(slot.downloadedBytes)}",
            style = MaterialTheme.typography.labelMedium,
          )
          if (slot.speedBytesPerSec > 0L) {
            Text(
              text = Formatters.formatSpeed(slot.speedBytesPerSec),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      if (slot.statusMessage.isNotBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = slot.statusMessage,
          style = MaterialTheme.typography.bodySmall,
          color = slotColor,
        )
      }

      if (!slot.computedSha256.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "Computed: ${slot.computedSha256}",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = slotColor,
        )
      }

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (slot.status == DownloadStatus.DOWNLOADING) {
          Button(
            onClick = onPause,
            modifier = Modifier.height(48.dp).testTag("pause_${slot.packageType.wireValue}"),
          ) {
            Icon(Icons.Filled.Pause, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Pause")
          }
        } else {
          Button(
            onClick = { onStartOrResume(release) },
            modifier = Modifier.height(48.dp).testTag("start_${slot.packageType.wireValue}"),
          ) {
            Icon(
              imageVector =
                if (slot.status == DownloadStatus.PAUSED) Icons.Filled.PlayArrow
                else Icons.Filled.CloudDownload,
              contentDescription = null,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              when (slot.status) {
                DownloadStatus.PAUSED -> "Resume"
                DownloadStatus.COMPLETED, DownloadStatus.VERIFIED_OK -> "Re-Download"
                else -> "Download"
              }
            )
          }
        }

        if (slot.status == DownloadStatus.DOWNLOADING ||
            slot.status == DownloadStatus.PAUSED ||
            slot.localFilePath != null) {
          OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.height(48.dp).testTag("cancel_${slot.packageType.wireValue}"),
          ) {
            Icon(Icons.Filled.Cancel, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Cancel")
          }
        }

        if (slot.localFilePath != null &&
            (slot.status == DownloadStatus.COMPLETED ||
                slot.status == DownloadStatus.VERIFIED_OK ||
                slot.status == DownloadStatus.VERIFIED_MISMATCH)) {
          OutlinedButton(
            onClick = onVerifyDownloaded,
            modifier = Modifier.height(48.dp).testTag("verify_dl_${slot.packageType.wireValue}"),
          ) {
            Icon(Icons.Filled.VerifiedUser, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Verify SHA-256")
          }
        }

        OutlinedButton(
          onClick = { onPickLocalVerify(release) },
          modifier = Modifier.height(48.dp).testTag("verify_local_${slot.packageType.wireValue}"),
        ) {
          Icon(Icons.Filled.FolderOpen, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text("Verify Local ZIP")
        }

        OutlinedButton(
          onClick = { onOpenExternal(release.url) },
          modifier = Modifier.height(48.dp).testTag("browser_${slot.packageType.wireValue}"),
        ) {
          Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text("Browser")
        }
      }
    }

    if (history.isNotEmpty()) {
      Spacer(modifier = Modifier.height(10.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = "Recent ${slot.packageType.badgeLabel} Activity",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(4.dp))
      history.take(3).forEach { item ->
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${item.routeLabel} • ${item.fileName}",
              style = MaterialTheme.typography.bodySmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${item.timestampLabel} • ${Formatters.formatBytes(item.sizeBytes)}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          StatusBadge(
            text = item.status.name.replace('_', ' '),
            color =
              when (item.status) {
                DownloadStatus.VERIFIED_OK, DownloadStatus.COMPLETED -> StatusEmerald
                DownloadStatus.VERIFIED_MISMATCH, DownloadStatus.FAILED -> StatusCoral
                else -> StatusSlate
              },
          )
        }
      }
    }
  }
}

fun openExternalUrl(
  context: android.content.Context,
  url: String,
  onError: (String) -> Unit,
) {
  if (!Formatters.isValidHttpUrl(url)) {
    onError("Invalid download URL (must begin with https:// or http://)")
    return
  }
  runCatching {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url.trim()))
    context.startActivity(intent)
  }.onFailure {
    onError("No browser available to open URL")
  }
}
