package com.example.ui.user_portal

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.ui.OtaForgeUiState
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.SectionCard
import com.example.ui.theme.StatusCoral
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
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val updater = uiState.updater
  val config = uiState.gitHubConfig
  var showFeedConfig by remember { mutableStateOf(!config.isValidRepoConfig() || updater.device.isBlank()) }
  var pendingVerifyRelease by remember { mutableStateOf<OtaRelease?>(null) }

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
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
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

    // 2. Clean Device & Feed Selector (with collapsible GitHub Source & Advanced OEM Telemetry)
    item {
      AnimatedVisibility(visible = showFeedConfig) {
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
          )
        }
      }
    }

    if (updater.errorMessage != null) {
      item {
        Surface(
          modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
          shape = RoundedCornerShape(16.dp),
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
) {
  val updater = uiState.updater

  SectionCard(
    title = "Device, Region & Feed",
    subtitle = "Select your device, region, and build to check for official OTA updates",
    trailing = { Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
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
        modifier = Modifier.height(40.dp).testTag("sync_live_hardware_button"),
      ) {
        Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Auto-Detect", style = MaterialTheme.typography.labelMedium)
      }
    }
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

    Spacer(modifier = Modifier.height(10.dp))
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

    Spacer(modifier = Modifier.height(10.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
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
      Spacer(modifier = Modifier.height(6.dp))
      OutlinedButton(
        onClick = onTestNotification,
        modifier = Modifier.fillMaxWidth().height(44.dp).testTag("test_ota_notification_button"),
      ) {
        Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Preview Update Notification")
      }
    }

    Spacer(modifier = Modifier.height(12.dp))
    CollapsibleSection(
      title = "Advanced Telemetry & Rollout Bucket",
      subtitle = "Android OS ${updater.currentOsVersion} • Battery ${updater.batteryPercent}% • Bucket ${updater.clientBucket}",
      initiallyExpanded = false,
      testTag = "user_advanced_telemetry_toggle",
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Manual Test Override", style = MaterialTheme.typography.bodySmall)
          Text(
            text =
              if (updater.manualTelemetryOverride) "Simulating custom OS, battery & network"
              else "Using live device hardware & battery telemetry",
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
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
        Text(
          text = "Rollout Bucket: ${updater.clientBucket} (0–99)",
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
}
