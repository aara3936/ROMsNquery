package com.example.ui.user_portal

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import android.net.Uri
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.ui.OtaForgeUiState
import com.example.ui.components.SectionCard
import com.example.ui.theme.StatusCoral
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserPortalScreen(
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
  var showFeedConfig by remember { mutableStateOf(!config.isValidRepoConfig()) }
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
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // 1. Flagship System Update Hero Card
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

    // 2. Collapsible Device & Feed Settings (Public Read-Only Feed)
    item {
      AnimatedVisibility(visible = showFeedConfig) {
        Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
          UserFeedAndDeviceSettingsCard(
            uiState = uiState,
            onUpdateConfig = onUpdateConfig,
            onUpdateContext = onUpdateContext,
            onRandomizeBucket = onRandomizeBucket,
          )
        }
      }
    }

    if (updater.errorMessage != null) {
      item {
        Surface(
          modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
          shape = RoundedCornerShape(16.dp),
          color = StatusCoral.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, StatusCoral.copy(alpha = 0.5f)),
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

    // 3. Resolution Outcome & Categorized Changelog
    if (updater.resolution != null) {
      item {
        Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
          UserResolutionCard(resolution = updater.resolution)
        }
      }
    }

    // 4. Two Completely Separate Download Cards (Incremental OTA & Full ROM)
    item {
      Column(
        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Text(
          text = "Independent ROM Packages",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground,
        )

        IndependentRomDownloadCard(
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

        IndependentRomDownloadCard(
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
private fun UserFeedAndDeviceSettingsCard(
  uiState: OtaForgeUiState,
  onUpdateConfig: (String, String, String, String) -> Unit,
  onUpdateContext: (String, String, String, ReleaseChannel?, Int, Boolean) -> Unit,
  onRandomizeBucket: () -> Unit,
) {
  val updater = uiState.updater
  val config = uiState.gitHubConfig

  SectionCard(
    title = "Device & Update Feed Settings",
    subtitle = "Public raw.githubusercontent.com feed (zero admin controls)",
    trailing = { Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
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
        label = { Text("Data Root") },
        singleLine = true,
        modifier = Modifier.weight(1.1f).testTag("updater_folder_input"),
      )
    }

    Spacer(modifier = Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf("releases", "ota-data").forEach { preset ->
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

    Text("Device Profile", style = MaterialTheme.typography.labelLarge)
    Spacer(modifier = Modifier.height(6.dp))
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      uiState.admin.devices.forEach { dev ->
        FilterChip(
          selected = updater.device.equals(dev.codename, ignoreCase = true),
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
    Spacer(modifier = Modifier.height(6.dp))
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

    Spacer(modifier = Modifier.height(8.dp))
    Text("Preferred Channel", style = MaterialTheme.typography.labelLarge)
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

    Spacer(modifier = Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "Test Rollout Bucket: ${updater.clientBucket} (0–99)",
        style = MaterialTheme.typography.titleSmall,
      )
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
      Text("Force fresh check (cache-bust)", style = MaterialTheme.typography.bodySmall)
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
