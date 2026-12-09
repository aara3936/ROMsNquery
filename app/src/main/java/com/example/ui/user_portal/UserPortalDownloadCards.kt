package com.example.ui.user_portal

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.download.DownloadHistoryItem
import com.example.data.download.DownloadSlotState
import com.example.data.download.DownloadStatus
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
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

@Composable
internal fun IndependentRomDownloadCard(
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
  val accent =
    if (slot.packageType == PackageType.INCREMENTAL) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.secondary

  val slotColor =
    when (slot.status) {
      DownloadStatus.VERIFIED_OK, DownloadStatus.COMPLETED -> StatusEmerald
      DownloadStatus.VERIFIED_MISMATCH, DownloadStatus.FAILED -> StatusCoral
      DownloadStatus.DOWNLOADING, DownloadStatus.VERIFYING -> accent
      DownloadStatus.PAUSED -> StatusAmber
      else -> StatusSlate
    }

  SectionCard(
    title =
      if (slot.packageType == PackageType.INCREMENTAL) "Incremental OTA Package"
      else "Full ROM Package",
    subtitle =
      if (release != null)
        "${release.device.uppercase()} • ${release.region.uppercase()} • ${release.fromIncremental} -> ${release.toIncremental}"
      else "No ${slot.packageType.wireValue} package matched yet",
    accentColor = accent,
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
          "Check for updates above. Eligible ${slot.packageType.badgeLabel} packages appear in this isolated downloader.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        KeyValueChip("Route", "${release.fromIncremental} -> ${release.toIncremental}", Modifier.weight(1f))
        KeyValueChip("Size", Formatters.formatBytes(release.sizeBytes), Modifier.weight(0.9f))
        KeyValueChip("Slab", release.rolloutSlab.formattedWindow(), Modifier.weight(0.75f))
      }

      if (release.changelog.isNotBlank()) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = release.changelog,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Spacer(modifier = Modifier.height(8.dp))
      CopyableShaRow(
        label = "Package SHA-256",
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
          color = accent,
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
          Text("Verify Local File")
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
      Spacer(modifier = Modifier.height(6.dp))
      history.take(2).forEach { item ->
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${item.routeLabel} • ${item.timestampLabel}",
            style = MaterialTheme.typography.bodySmall,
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
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url.trim()))
    context.startActivity(intent)
  }.onFailure {
    onError("No browser available to open URL")
  }
}
