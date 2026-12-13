package com.example.ui.user_portal

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.download.DownloadHistoryItem
import com.example.data.download.DownloadSlotState
import com.example.data.download.DownloadStatus
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.LocalPackageFileInfo
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseStatus
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.CopyableShaRow
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.KeyValueChip
import com.example.ui.components.PackageTypeBadge
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusSlate
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.forgePressScale
import com.example.util.Formatters
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IndependentRomDownloadCard(
  slot: DownloadSlotState,
  history: List<DownloadHistoryItem>,
  onStartOrResume: (OtaRelease) -> Unit,
  onPause: () -> Unit,
  onCancel: () -> Unit,
  onVerifyDownloaded: () -> Unit,
  onExportToDownloads: () -> Unit,
  onPickLocalVerify: (OtaRelease) -> Unit,
  onOpenExternal: (String) -> Unit,
  onCopied: (String) -> Unit,
) {
  val release = slot.release
  val isDownloadHalted =
    release != null &&
      (release.halted ||
        release.status == ReleaseStatus.HALTED ||
        release.status == ReleaseStatus.PAUSED ||
        release.status == ReleaseStatus.ROLLED_BACK)

  val accent =
    if (isDownloadHalted) StatusCoral
    else if (slot.packageType == PackageType.INCREMENTAL) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.secondary

  val slotColor =
    when {
      isDownloadHalted -> StatusCoral
      slot.status == DownloadStatus.VERIFIED_OK || slot.status == DownloadStatus.COMPLETED -> StatusEmerald
      slot.status == DownloadStatus.VERIFIED_MISMATCH || slot.status == DownloadStatus.FAILED -> StatusCoral
      slot.status == DownloadStatus.DOWNLOADING || slot.status == DownloadStatus.VERIFYING -> accent
      slot.status == DownloadStatus.PAUSED -> StatusAmber
      else -> StatusSlate
    }

  SectionCard(
    title =
      if (slot.packageType == PackageType.INCREMENTAL) "Incremental OTA Package"
      else "Full ROM Package",
    subtitle =
      if (release != null)
        "${release.device.uppercase()} • ${release.region.uppercase()} • ${release.fromIncremental} -> ${release.toIncremental}"
      else "Isolated ${slot.packageType.wireValue} downloader slot",
    accentColor = if (isDownloadHalted) StatusCoral else MaterialTheme.colorScheme.outline,
    badges = {
      if (release?.mandatoryUpdate == true) {
        StatusBadge("MANDATORY", StatusCoral)
      }
      PackageTypeBadge(slot.packageType)
      if (release != null) {
        StatusBadge(
          text = if (isDownloadHalted) "HALTED" else slot.status.name.replace('_', ' '),
          color = slotColor,
        )
      }
    },
  ) {
    if (release == null) {
      EmptyStatePanel(
        icon = Icons.Filled.SystemUpdateAlt,
        title = "No ${slot.packageType.badgeLabel} Matched",
        message =
          "Tap 'Check for Update' above. Any eligible ${slot.packageType.wireValue} ROM package will appear here ready for download & SHA-256 verification.",
      )
    } else {
      if (isDownloadHalted) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = StatusCoral.copy(alpha = 0.12f),
          border = BorderStroke(1.dp, StatusCoral.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Filled.Block, contentDescription = null, tint = StatusCoral)
            Text(
              text =
                release.haltReason.ifBlank {
                  "Emergency Kill-Switch active: download blocked by release engineering."
                },
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
              color = StatusCoral,
            )
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
      }

      val hasValidUrl = Formatters.isValidHttpUrl(release.url)
      if (!hasValidUrl) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = StatusAmber.copy(alpha = 0.12f),
          border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "Direct download URL is missing or invalid in this manifest. Update package URL in Developer Portal.",
            style = MaterialTheme.typography.bodySmall,
            color = StatusAmber,
            modifier = Modifier.padding(12.dp),
          )
        }
        Spacer(modifier = Modifier.height(10.dp))
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        KeyValueChip("Route", "${release.fromIncremental} -> ${release.toIncremental}", Modifier.weight(1.1f))
        KeyValueChip("Size", Formatters.formatBytes(release.sizeBytes), Modifier.weight(0.95f))
        KeyValueChip("Min Battery", ">=${release.batteryMinPercent}%", Modifier.weight(0.85f))
      }

      if (release.changelog.isNotBlank()) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = release.changelog,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Spacer(modifier = Modifier.height(10.dp))
      CopyableShaRow(
        label = "Package SHA-256",
        sha256 = release.sha256,
        onCopied = onCopied,
        testTag = "copy_sha_${slot.packageType.wireValue}",
      )

      if (slot.status == DownloadStatus.DOWNLOADING ||
          slot.status == DownloadStatus.PAUSED ||
          slot.downloadedBytes > 0L) {
        Spacer(modifier = Modifier.height(12.dp))
        LinearProgressIndicator(
          progress = { slot.progressFraction },
          modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
          color = accent,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "${(slot.progressFraction * 100).roundToInt()}% • ${Formatters.formatBytes(slot.downloadedBytes)}",
            style =
              MaterialTheme.typography.labelMedium.copy(
                fontFamily = MonoFontFamily,
                fontFeatureSettings = TABULAR_NUMBERS,
              ),
          )
          if (slot.speedBytesPerSec > 0L) {
            Text(
              text = Formatters.formatSpeed(slot.speedBytesPerSec),
              style =
                MaterialTheme.typography.labelMedium.copy(
                  fontFamily = MonoFontFamily,
                  fontFeatureSettings = TABULAR_NUMBERS,
                ),
              color = accent,
            )
          }
        }
      }

      if (slot.statusMessage.isNotBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = slot.statusMessage, style = MaterialTheme.typography.bodySmall, color = slotColor)
      }

      if (!slot.computedSha256.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "Verified SHA-256: ${slot.computedSha256}",
          style =
            MaterialTheme.typography.labelSmall.copy(
              fontFamily = MonoFontFamily,
              fontFeatureSettings = TABULAR_NUMBERS,
            ),
          color = slotColor,
        )
      }

      Spacer(modifier = Modifier.height(12.dp))
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val primaryInteraction = remember { MutableInteractionSource() }
        if (slot.status == DownloadStatus.DOWNLOADING) {
          Button(
            onClick = onPause,
            shape = RoundedCornerShape(10.dp),
            interactionSource = primaryInteraction,
            contentPadding = PaddingValues(horizontal = 14.dp),
            modifier =
              Modifier
                .height(48.dp)
                .forgePressScale(primaryInteraction)
                .testTag("pause_${slot.packageType.wireValue}"),
          ) {
            Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Pause", maxLines = 1)
          }
        } else {
          Button(
            onClick = { onStartOrResume(release) },
            enabled = !isDownloadHalted,
            shape = RoundedCornerShape(10.dp),
            interactionSource = primaryInteraction,
            contentPadding = PaddingValues(horizontal = 14.dp),
            modifier =
              Modifier
                .height(48.dp)
                .forgePressScale(primaryInteraction, enabled = !isDownloadHalted)
                .testTag("start_${slot.packageType.wireValue}"),
          ) {
            Icon(
              imageVector =
                if (slot.status == DownloadStatus.PAUSED) Icons.Filled.PlayArrow
                else Icons.Filled.CloudDownload,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              when {
                isDownloadHalted -> "Halted"
                slot.status == DownloadStatus.PAUSED -> "Resume"
                slot.status == DownloadStatus.COMPLETED || slot.status == DownloadStatus.VERIFIED_OK -> "Re-Download"
                else -> "Download"
              },
              maxLines = 1,
            )
          }
        }

        if (slot.status == DownloadStatus.DOWNLOADING ||
            slot.status == DownloadStatus.PAUSED ||
            slot.localFilePath != null) {
          OutlinedButton(
            onClick = onCancel,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.height(48.dp).testTag("cancel_${slot.packageType.wireValue}"),
          ) {
            Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Cancel", maxLines = 1)
          }
        }

        if (slot.localFilePath != null &&
            (slot.status == DownloadStatus.COMPLETED ||
                slot.status == DownloadStatus.VERIFIED_OK ||
                slot.status == DownloadStatus.VERIFIED_MISMATCH)) {
          OutlinedButton(
            onClick = onVerifyDownloaded,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.height(48.dp).testTag("verify_dl_${slot.packageType.wireValue}"),
          ) {
            Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Verify SHA-256", maxLines = 1)
          }
          OutlinedButton(
            onClick = onExportToDownloads,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.height(48.dp).testTag("export_dl_${slot.packageType.wireValue}"),
          ) {
            Icon(Icons.Filled.DownloadDone, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Export ZIP", maxLines = 1)
          }
        }

        OutlinedButton(
          onClick = { onPickLocalVerify(release) },
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier = Modifier.height(48.dp).testTag("verify_local_${slot.packageType.wireValue}"),
        ) {
          Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Verify Local File", maxLines = 1)
        }

        OutlinedButton(
          onClick = { onOpenExternal(release.url) },
          enabled = !isDownloadHalted,
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier = Modifier.height(48.dp).testTag("browser_${slot.packageType.wireValue}"),
        ) {
          Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Browser", maxLines = 1)
        }
      }
    }

    if (history.isNotEmpty()) {
      Spacer(modifier = Modifier.height(10.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
      Spacer(modifier = Modifier.height(6.dp))
      history.take(2).forEach { item ->
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${item.routeLabel} • ${item.timestampLabel}",
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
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
  context: Context,
  url: String,
  onError: (String) -> Unit,
) {
  if (!Formatters.isValidHttpUrl(url)) {
    onError("Invalid download URL (must begin with https:// or http://)")
    return
  }
  runCatching {
    val intent =
      Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    context.startActivity(intent)
  }.onFailure {
    onError("No browser available to open URL")
  }
}

@Composable
internal fun DeviceFlashingGuideCard(
  deviceEntry: DeviceRegistryEntry?,
  readyRelease: OtaRelease,
) {
  val partitionScheme = deviceEntry?.partitionNotes?.ifBlank { "A/B Virtual" } ?: "A/B Virtual"
  val dynamicNote =
    if (deviceEntry?.dynamicPartitions != false) "Dynamic Partitions enabled (super partition)."
    else "Standard static partitions."
  val isIncremental = readyRelease.packageType == PackageType.INCREMENTAL

  CollapsibleSection(
    title = "Installation & Flashing Guide",
    subtitle = "${deviceEntry?.displayName ?: readyRelease.device.uppercase()} • $partitionScheme",
    badgeText = if (isIncremental) "DELTA OTA" else "FULL ROM",
    badgeColor = StatusEmerald,
    initiallyExpanded = false,
    testTag = "user_flashing_guide_toggle",
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        text = "1. Export the verified ZIP to your device Downloads folder and keep battery above ${readyRelease.batteryMinPercent}%.",
        style = MaterialTheme.typography.bodySmall,
      )
      Text(
        text =
          if (isIncremental)
            "2. Confirm you are currently running exact base build '${readyRelease.fromIncremental}' before applying incremental OTA."
          else
            "2. Full ROM package ('*') can upgrade from any compatible prior build cleanly.",
        style = MaterialTheme.typography.bodySmall,
      )
      Text(
        text = "3. Partition layout: $partitionScheme • $dynamicNote Use Local Update in Settings -> System Update or `adb sideload` in recovery.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (!deviceEntry?.defaultRomProps.isNullOrBlank()) {
        Text(
          text = "Device build props: ${deviceEntry?.defaultRomProps}",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DownloadedPackagesStorageCard(
  packages: List<LocalPackageFileInfo>,
  onRefresh: () -> Unit,
  onDeleteFile: (String) -> Unit,
  onClearPackages: (Boolean) -> Unit,
) {
  val totalBytes = packages.sumOf { it.sizeBytes }
  CollapsibleSection(
    title = "Downloaded Packages Storage (${packages.size})",
    subtitle =
      if (packages.isEmpty()) "App cache folder ota_packages/ is clean"
      else "Using ${Formatters.formatBytes(totalBytes)} in ota_packages/",
    badgeText = if (packages.isEmpty()) "EMPTY" else Formatters.formatBytes(totalBytes),
    badgeColor = if (packages.isEmpty()) StatusSlate else MaterialTheme.colorScheme.primary,
    initiallyExpanded = false,
    testTag = "user_local_storage_toggle",
  ) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      OutlinedButton(
        onClick = onRefresh,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.height(48.dp).testTag("refresh_local_packages_button"),
      ) {
        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Refresh")
      }
      if (packages.any { !it.isPartial }) {
        OutlinedButton(
          onClick = { onClearPackages(false) },
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.height(48.dp).testTag("clear_completed_packages_button"),
        ) {
          Text("Clear Completed")
        }
      }
      if (packages.isNotEmpty()) {
        OutlinedButton(
          onClick = { onClearPackages(true) },
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.height(48.dp).testTag("clear_all_packages_button"),
        ) {
          Text("Clear All (+Partial)", color = StatusCoral)
        }
      }
    }

    if (packages.isNotEmpty()) {
      Spacer(modifier = Modifier.height(10.dp))
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        packages.forEach { pkg ->
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Filled.Storage,
                contentDescription = null,
                tint = if (pkg.isPartial) StatusAmber else StatusEmerald,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = pkg.fileName,
                  style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text =
                    "${Formatters.formatBytes(pkg.sizeBytes)} • " +
                      if (pkg.isPartial) "Partial (.part)" else "Complete ZIP",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              IconButton(
                onClick = { onDeleteFile(pkg.fileName) },
                modifier = Modifier.size(48.dp).testTag("delete_pkg_${pkg.fileName}"),
              ) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete ${pkg.fileName}", tint = StatusCoral)
              }
            }
          }
        }
      }
    }
  }
}
