package com.example.ui.user_portal

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.example.data.json.OtaJsonCodec
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.domain.BetaProgramManager
import com.example.domain.UpdateResolution
import com.example.ui.NextOsUiState
import com.example.ui.components.ChannelBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeGlassAlertDialog
import com.example.ui.components.ForgeGlassBanner
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeSwitch
import com.example.ui.components.ForgeTextField
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.PackageTypeBadge
import com.example.ui.components.ReleaseStatusBadge
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.forgeCollapseExit
import com.example.ui.theme.forgeExpandEnter
import com.example.ui.theme.forgeItemMotion
import com.example.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserPortalScreen(
  uiState: NextOsUiState,
  onUpdateContext: (String, String, ReleaseChannel?, Boolean) -> Unit,
  onSyncLiveTelemetry: () -> Unit,
  onToggleBackgroundAlerts: (Boolean) -> Unit,
  onTestNotification: () -> Unit,
  onCheckUpdates: () -> Unit,
  onOpenApplicationForm: (ReleaseChannel) -> Unit = {},
  onDismissApplicationForm: () -> Unit = {},
  onSubmitApplication: (ReleaseChannel, String, String, String, String, String, String, String) -> Unit = { _, _, _, _, _, _, _, _ -> },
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
  onSelectLocale: (String) -> Unit = {},
  onToggleAmbientLight: (Boolean) -> Unit = {},
  onToggleWifiOnlyDownloads: (Boolean) -> Unit = {},
  onToggleOpenDirectToUser: (Boolean) -> Unit = {},
  onSelectCheckIntervalHours: (Int) -> Unit = {},
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val s = com.example.ui.i18n.LocalOtaStrings.current
  val activeLocale = com.example.ui.i18n.LocalAppLocale.current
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
    ForgeGlassAlertDialog(
      onDismissRequest = onDismissMismatchExport,
      title = s.mismatchTitle,
      message = String.format(java.util.Locale.ROOT, s.mismatchBody, mismatchType.badgeLabel),
      confirmLabel = s.exportAnywayBtn,
      onConfirm = onConfirmMismatchExport,
      dismissLabel = s.cancelBtn,
      accentColor = StatusCoral,
      confirmTestTag = "confirm_mismatch_export_button",
      dismissTestTag = "cancel_mismatch_export_button",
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

  val matchedDevice =
    remember(uiState.admin.devices, updater.device) {
      val clean = updater.device.trim()
      uiState.admin.devices.firstOrNull { entry ->
        entry.codename.equals(clean, ignoreCase = true) ||
          entry.displayName.equals(clean, ignoreCase = true) ||
          entry.aliases.any { it.equals(clean, ignoreCase = true) }
      }
    }
  val effectiveDevice = matchedDevice?.codename?.trim()?.lowercase()?.ifBlank { updater.device.trim().lowercase() }
    ?: updater.device.trim().lowercase()
  val deviceAliases =
    remember(matchedDevice, updater.device) {
      buildList {
        if (updater.device.isNotBlank()) add(updater.device.trim())
        matchedDevice?.let { entry ->
          if (entry.codename.isNotBlank()) add(entry.codename)
          if (entry.displayName.isNotBlank()) add(entry.displayName)
          entry.aliases.filter { it.isNotBlank() }.forEach { add(it.trim()) }
        }
      }
    }

  val trackAvailability =
    remember(
      updater.fetchedReleases,
      effectiveDevice,
      updater.region,
      deviceAliases,
      updater.trackControls,
    ) {
      BetaProgramManager.computeTrackAvailability(
        releases = updater.fetchedReleases,
        device = effectiveDevice,
        region = updater.region,
        aliases = deviceAliases,
        trackControls = updater.trackControls,
      )
    }

  val betaApplication =
    remember(
      updater.applications,
      effectiveDevice,
      updater.region,
      updater.applicantEmail,
      updater.applicantHandle,
      deviceAliases,
    ) {
      BetaProgramManager.findMatchingApplication(
        applications = updater.applications,
        track = ReleaseChannel.BETA,
        device = effectiveDevice,
        region = updater.region,
        applicantEmail = updater.applicantEmail,
        aliases = deviceAliases,
        userHandle = updater.applicantHandle,
      )
    }

  val betaAllowlisted =
    remember(
      updater.trackControls,
      effectiveDevice,
      updater.region,
      updater.applicantEmail,
      updater.applicantHandle,
      deviceAliases,
    ) {
      BetaProgramManager.isUserAllowlisted(
        trackControls = updater.trackControls,
        device = effectiveDevice,
        region = updater.region,
        applicantEmail = updater.applicantEmail,
        userHandle = updater.applicantHandle,
        aliases = deviceAliases,
      )
    }

  val matchedTrackControl =
    remember(updater.trackControls, effectiveDevice, updater.region, deviceAliases) {
      BetaProgramManager.findTrackControl(
        trackControls = updater.trackControls,
        device = effectiveDevice,
        region = updater.region,
        aliases = deviceAliases,
      )
    }
  val isOpenCb =
    matchedTrackControl?.closedBetaOpenMode == true &&
      matchedTrackControl.closedBetaEnabled &&
      !matchedTrackControl.closedBetaLocked

  if (updater.showBetaApplicationDialog) {
    BetaApplicationFormDialog(
      track = updater.pendingApplicationTrack,
      initialDevice = updater.device.ifBlank { effectiveDevice },
      initialRegion = updater.region,
      initialBuild = updater.currentIncremental,
      initialName = updater.applicantName,
      initialEmail = updater.applicantEmail,
      initialHandle = updater.applicantHandle,
      formSchema = updater.betaFormSchema,
      onDismiss = onDismissApplicationForm,
      onSubmit = onSubmitApplication,
    )
  }

  val fullReleaseById =
    remember(updater.fetchedReleases) {
      updater.fetchedReleases.associateBy { it.releaseId }
    }
  val activeTrack =
    when (updater.channelFilter) {
      ReleaseChannel.STAGED, ReleaseChannel.BETA -> updater.channelFilter
      else -> ReleaseChannel.STABLE
    }
  val visibleReleases =
    remember(
      updater.fetchedReleases,
      activeTrack,
      effectiveDevice,
      updater.region,
      updater.applicantEmail,
      updater.applicantHandle,
      updater.applications,
      updater.trackControls,
      deviceAliases,
    ) {
      BetaProgramManager.filterPublicOrApprovedReleases(
        releases = updater.fetchedReleases,
        selectedTrack = activeTrack,
        device = effectiveDevice,
        region = updater.region,
        applicantEmail = updater.applicantEmail,
        applications = updater.applications,
        aliases = deviceAliases,
        trackControls = updater.trackControls,
        userHandle = updater.applicantHandle,
      )
    }
  val visibleDownloadPackages =
    remember(
      updater.userDownloadPackages,
      activeTrack,
      effectiveDevice,
      updater.region,
      updater.applicantEmail,
      updater.applicantHandle,
      updater.applications,
      updater.trackControls,
      deviceAliases,
      trackAvailability,
    ) {
      updater.userDownloadPackages.filter { pkg ->
        when (pkg.channel) {
          ReleaseChannel.BETA ->
            activeTrack == ReleaseChannel.BETA &&
              trackAvailability.betaOpen &&
              (isOpenCb ||
                BetaProgramManager.isUserApprovedForTrack(
                  applications = updater.applications,
                  track = ReleaseChannel.BETA,
                  device = effectiveDevice,
                  region = updater.region,
                  applicantEmail = updater.applicantEmail,
                  aliases = deviceAliases,
                  trackControls = updater.trackControls,
                  userHandle = updater.applicantHandle,
                ))
          ReleaseChannel.STAGED ->
            activeTrack == ReleaseChannel.STAGED && trackAvailability.earlyAccessOpen
          ReleaseChannel.STABLE -> activeTrack == ReleaseChannel.STABLE
          else -> false
        }
      }
    }
  val portalDownloadEligible = updater.resolution is UpdateResolution.UpdateAvailable
  val portalGatedReason =
    when (val res = updater.resolution) {
      is UpdateResolution.BuildHalted -> s.pausedForSafety
      is UpdateResolution.ScheduledComingSoon -> s.openingSoon
      is UpdateResolution.StagedNotInSlab -> s.rollingOutGroups
      is UpdateResolution.UpToDate -> s.phoneUpToDate
      is UpdateResolution.NoUpdateAvailable ->
        com.example.data.security.SecretAndPathLeakGuard.sanitizeForUserPortal(
          raw = res.reason,
          fallback = s.noReleasesYet,
        )
      else -> null
    }
  val userSafeErrorMessage =
    updater.errorMessage?.let { raw ->
      com.example.data.security.SecretAndPathLeakGuard.sanitizeForUserPortal(
        raw = raw,
        fallback = s.fallbackBannerBody,
      )
    }
  val hasValidChecksumAvailable =
    visibleReleases.any { Formatters.isValidSha256(it.sha256) } ||
      visibleDownloadPackages.any { Formatters.isValidSha256(it.sha256) }

  // Track mismatch detection: when the active track has 0 visible builds, highlight an alternate open track that does.
  val alternateActiveTrack: ReleaseChannel? =
    remember(
      activeTrack,
      visibleReleases,
      visibleDownloadPackages,
      updater.fetchedReleases,
      trackAvailability,
    ) {
      if (visibleReleases.isNotEmpty() || visibleDownloadPackages.isNotEmpty()) {
        null
      } else {
        val candidates =
          listOf(ReleaseChannel.STABLE, ReleaseChannel.STAGED, ReleaseChannel.BETA)
            .filter { it != activeTrack }
        candidates.firstOrNull { ch ->
          val hasBuildOnTrack = updater.fetchedReleases.any { it.channel == ch }
          when (ch) {
            ReleaseChannel.BETA -> hasBuildOnTrack || trackAvailability.betaOpen
            ReleaseChannel.STAGED -> hasBuildOnTrack || trackAvailability.earlyAccessOpen
            ReleaseChannel.STABLE -> hasBuildOnTrack
            else -> false
          }
        }
      }
    }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // Block 1: Status / Track (Hero, single EN/UR/ZH selector, inline status/error, active track)
    item(key = "user_block_status_track") {
      Column(
        modifier = forgeItemMotion(reducedMotion).widthIn(max = 680.dp).fillMaxWidth().testTag("user_block_status_track"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        SystemUpdateHeroCard(
          uiState = uiState,
          onCheckUpdates = onCheckUpdates,
          onToggleSettings = { showFeedConfig = !showFeedConfig },
          isSettingsOpen = showFeedConfig,
        )
        LiquidGlassSurface(
          shape = ForgeShapeTokens.Medium,
          cornerRadius = ForgeCornerRadius.Medium,
          glowColor = MaterialTheme.colorScheme.primary,
          contentPadding = 10.dp,
          modifier = Modifier.fillMaxWidth().testTag("user_quick_locale_bar"),
        ) {
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = s.languageLabel,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.align(Alignment.CenterVertically).padding(horizontal = 6.dp),
              maxLines = 1,
              softWrap = false,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              com.example.ui.i18n.AppLocale.entries.forEach { loc ->
                ForgeFilterChip(
                  selected = activeLocale == loc,
                  onClick = { onSelectLocale(loc.code) },
                  label = { Text(loc.nativeLabel, maxLines = 1, softWrap = false) },
                  modifier = Modifier.testTag("user_quick_locale_${loc.code}"),
                )
              }
            }
          }
        }
        if (userSafeErrorMessage != null) {
          ForgeGlassBanner(
            accentColor = StatusAmber,
            modifier = Modifier.fillMaxWidth().testTag("user_error_banner"),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(Icons.Filled.Warning, contentDescription = null, tint = StatusAmber)
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = s.fallbackBannerTitle,
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = userSafeErrorMessage,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
        if (updater.resolution != null) {
          UserResolutionCard(
            resolution = updater.resolution,
            clientBucket = updater.clientBucket,
          )
        }
        if (activeTrack == ReleaseChannel.STAGED || activeTrack == ReleaseChannel.BETA) {
          ActiveTrackIndicatorBanner(
            activeTrack = activeTrack,
            onSwitchToStable = {
              onUpdateContext(
                updater.device,
                updater.region,
                ReleaseChannel.STABLE,
                updater.cacheBust,
              )
            },
          )
          if (activeTrack == ReleaseChannel.STAGED) {
            EarlyAccessStatusBannerCard(
              isUnlocked = trackAvailability.earlyAccessOpen,
              gateStatus = trackAvailability.earlyAccessStatus,
              device = updater.device.ifBlank { effectiveDevice },
              region = updater.region,
              onRefresh = onCheckUpdates,
              onSwitchToStable = {
                onUpdateContext(
                  updater.device,
                  updater.region,
                  ReleaseChannel.STABLE,
                  updater.cacheBust,
                )
              },
            )
          }
          if (activeTrack == ReleaseChannel.BETA && trackAvailability.betaOpen) {
            BetaEnrollmentBannerCard(
              track = ReleaseChannel.BETA,
              device = updater.device.ifBlank { effectiveDevice },
              region = updater.region,
              application = betaApplication,
              isAllowlisted = betaAllowlisted,
              isOpenCb = isOpenCb,
              acceptingApplications = matchedTrackControl?.acceptingApplications ?: true,
              onOpenApplicationForm = onOpenApplicationForm,
              onRefreshStatus = onCheckUpdates,
              onSwitchToStable = {
                onUpdateContext(
                  updater.device,
                  updater.region,
                  ReleaseChannel.STABLE,
                  updater.cacheBust,
                )
              },
              onCopied = onShowMessage,
            )
          }
        }
      }
    }

    // Block 2: Device / Region (Collapsible settings with right-aligned toggle column)
    item(key = "user_block_device_region") {
      AnimatedVisibility(
        visible = showFeedConfig,
        enter = forgeExpandEnter(reducedMotion),
        exit = forgeCollapseExit(reducedMotion),
        modifier = forgeItemMotion(reducedMotion),
      ) {
        Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().testTag("user_block_device_region")) {
          UserFeedAndDeviceSettingsCard(
            uiState = uiState,
            onToggleAmbientLight = onToggleAmbientLight,
            onToggleWifiOnlyDownloads = onToggleWifiOnlyDownloads,
            onToggleOpenDirectToUser = onToggleOpenDirectToUser,
            onSelectCheckIntervalHours = onSelectCheckIntervalHours,
            onUpdateContext = onUpdateContext,
            onSyncLiveTelemetry = onSyncLiveTelemetry,
            onToggleBackgroundAlerts = handleToggleAlerts,
            onTestNotification = onTestNotification,
          )
        }
      }
    }

    // Block 3: Unified 30% Battery + SHA-256 + Free Storage + Safe Report
    item(key = "user_block_safety_integrity") {
      val batteryOk = updater.batteryPercent >= 30
      val gateColor = if (batteryOk) StatusEmerald else StatusAmber
      val integrityColor = if (hasValidChecksumAvailable) StatusEmerald else MaterialTheme.colorScheme.primary
      val freeBytes =
        remember(context.filesDir.absolutePath, updater.isChecking) {
          runCatching { android.os.StatFs(context.filesDir.absolutePath).availableBytes }.getOrDefault(0L)
        }
      val freeLabel = remember(freeBytes) { Formatters.formatBytes(freeBytes) }
      val requiredMinBytes =
        (updater.resolution as? UpdateResolution.UpdateAvailable)?.primaryRelease?.sizeBytes
          ?.takeIf { it > 0L }?.let { (it * 1.25).toLong() } ?: (2L * 1024L * 1024L * 1024L)
      val storageOk = freeBytes <= 0L || freeBytes >= requiredMinBytes
      val storageColor = if (storageOk) StatusEmerald else StatusAmber
      LiquidGlassSurface(
        shape = ForgeShapeTokens.Medium,
        cornerRadius = ForgeCornerRadius.Medium,
        glowColor = if (batteryOk && hasValidChecksumAvailable && storageOk) StatusEmerald else gateColor,
        contentPadding = 16.dp,
        modifier =
          forgeItemMotion(reducedMotion)
            .widthIn(max = 680.dp)
            .fillMaxWidth()
            .testTag("user_block_safety_integrity"),
      ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val sideBySide = maxWidth >= 420.dp
            if (sideBySide) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top,
              ) {
                Row(
                  modifier = Modifier.weight(1f).testTag("user_battery_gate_banner"),
                  verticalAlignment = Alignment.Top,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(Icons.Filled.BatteryAlert, contentDescription = null, tint = gateColor)
                  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      text = "${s.sectionBatteryGate} • ${updater.batteryPercent}%",
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = if (batteryOk) s.batteryReadyTitle else s.batteryLowTitle,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                Row(
                  modifier = Modifier.weight(1f).testTag("user_integrity_card"),
                  verticalAlignment = Alignment.Top,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = integrityColor)
                  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      text = s.sectionIntegrity,
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = if (hasValidChecksumAvailable) s.integrityReadyTitle else s.integrityMissingHint,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            } else {
              Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().testTag("user_battery_gate_banner"),
                  verticalAlignment = Alignment.Top,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(Icons.Filled.BatteryAlert, contentDescription = null, tint = gateColor)
                  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      text = "${s.sectionBatteryGate} • ${updater.batteryPercent}%",
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = if (batteryOk) s.batteryReadyTitle else s.batteryLowTitle,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                Row(
                  modifier = Modifier.fillMaxWidth().testTag("user_integrity_card"),
                  verticalAlignment = Alignment.Top,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = integrityColor)
                  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      text = s.sectionIntegrity,
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = if (hasValidChecksumAvailable) s.integrityReadyTitle else s.integrityMissingHint,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }

          if (freeBytes > 0L) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            Row(
              modifier = Modifier.fillMaxWidth().testTag("user_storage_check_row"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(Icons.Filled.Inventory2, contentDescription = null, tint = storageColor)
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = s.storageCheckTitle,
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text =
                    String.format(
                      java.util.Locale.ROOT,
                      if (storageOk) s.storageReadySub else s.storageLowSub,
                      freeLabel,
                    ),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "${s.appSignatureTitle} • ${com.example.data.model.OtaV5Version.RELEASE_LABEL}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              androidx.compose.foundation.text.selection.SelectionContainer {
                Text(
                  text = com.example.data.model.OtaV5Version.OFFICIAL_RELEASE_SHA256,
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
            ForgeOutlinedButton(
              onClick = {
                val trackLabel = activeTrack?.label ?: ReleaseChannel.STABLE.label
                val resolutionName =
                  when (val res = updater.resolution) {
                    is UpdateResolution.UpdateAvailable -> "Update Available (${res.primaryRelease.toIncremental})"
                    is UpdateResolution.UpToDate -> "Up to Date"
                    is UpdateResolution.ScheduledComingSoon -> "Scheduled"
                    is UpdateResolution.StagedNotInSlab -> "Staged Rollout"
                    is UpdateResolution.BuildHalted -> "Halted"
                    is UpdateResolution.NoUpdateAvailable -> "No Match"
                    null -> "Not checked yet"
                  }
                val summary =
                  buildString {
                    appendLine("NextOS Status Summary (${com.example.data.model.OtaV5Version.RELEASE_LABEL})")
                    appendLine("Device: ${updater.device.ifBlank { "unset" }} | Region: ${updater.region.ifBlank { "unset" }.uppercase()}")
                    appendLine("Current Build: ${updater.currentIncremental.ifBlank { "unknown" }}")
                    appendLine("Track: $trackLabel | Result: $resolutionName")
                    appendLine("Battery: ${updater.batteryPercent}% | Free Storage: ${if (freeBytes > 0L) freeLabel else "unknown"}")
                    append("Checksum Ready: ${if (hasValidChecksumAvailable) "Yes" else "No"}")
                  }
                val cb =
                  context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                cb?.setPrimaryClip(android.content.ClipData.newPlainText("OTA Status Summary", summary))
                onShowMessage(s.statusSummaryCopiedMsg)
              },
              modifier = Modifier.fillMaxWidth().testTag("user_copy_status_summary_button"),
            ) {
              Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(s.copyStatusSummaryBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }

    // Block 4: Download / History (Verified downloads, slots, flashing guide, releases, local storage)
    item(key = "user_block_downloads_history") {
      Column(
        modifier = forgeItemMotion(reducedMotion).widthIn(max = 680.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Text(
          text = s.sectionOfflineHistory,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )

        if (visibleDownloadPackages.isNotEmpty()) {
          SectionCard(
            title = s.safeDownloads,
            subtitle =
              "${updater.device.ifBlank { s.selectDevice }} (${updater.region.uppercase()})",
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
              visibleDownloadPackages.forEach { pkg ->
                val backedRelease = fullReleaseById[pkg.releaseId] ?: pkg.toOtaRelease()
                val packageValid = OtaJsonCodec.isUserDownloadAvailable(backedRelease)
                val canDownload = portalDownloadEligible && packageValid
                val disabledLabel =
                  when {
                    updater.resolution is UpdateResolution.BuildHalted || backedRelease.halted -> "Halted"
                    updater.resolution is UpdateResolution.ScheduledComingSoon -> "Scheduled"
                    updater.resolution is UpdateResolution.StagedNotInSlab -> "Staged"
                    updater.resolution is UpdateResolution.UpToDate -> "Up to Date"
                    backedRelease.url.isBlank() -> "Missing URL"
                    !Formatters.isValidHttpUrl(backedRelease.url) -> "Invalid URL"
                    backedRelease.sizeBytes <= 0L -> "Size Missing"
                    !Formatters.isValidSha256(backedRelease.sha256) -> "SHA-256 Missing"
                    else -> "Unavailable"
                  }

                LiquidGlassSurface(
                  shape = ForgeShapeTokens.Medium,
                  cornerRadius = ForgeCornerRadius.Medium,
                  glowColor =
                    if (canDownload) MaterialTheme.colorScheme.primary
                    else StatusAmber,
                  accentHighlighted = canDownload,
                  contentPadding = 14.dp,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                      ForgeButton(
                        onClick = { onStartDownload(backedRelease) },
                        enabled = canDownload,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier =
                          Modifier
                            .weight(1f)
                            .testTag("user_direct_download_${pkg.releaseId}"),
                      ) {
                        Icon(
                          Icons.Filled.Download,
                          contentDescription = null,
                          modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                          text = if (canDownload) s.downloadRom else disabledLabel,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      ForgeOutlinedButton(
                        onClick = { openExternalUrl(context, backedRelease.url, onShowMessage) },
                        enabled = canDownload,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                      ) {
                        Icon(
                          Icons.Filled.OpenInBrowser,
                          contentDescription = s.browser,
                          modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(s.browser, maxLines = 1, softWrap = false)
                      }
                    }
                  }
                }
              }
            }
          }
        } else if (alternateActiveTrack != null) {
          val altLabel =
            when (alternateActiveTrack) {
              ReleaseChannel.BETA -> s.closedBetaTrack
              ReleaseChannel.STAGED -> s.earlyAccessTrack
              else -> s.stableTrack
            }
          ForgeGlassBanner(
            accentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth().testTag("user_alternate_track_banner"),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = s.alternateTrackActiveTitle.replace("%s", altLabel),
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = s.alternateTrackActiveSub.replace("%s", altLabel),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              ForgeButton(
                onClick = {
                  onUpdateContext(
                    updater.device,
                    updater.region,
                    alternateActiveTrack,
                    updater.cacheBust,
                  )
                },
                modifier = Modifier.fillMaxWidth().testTag("user_switch_to_alternate_track_button"),
              ) {
                Text(
                  text = s.switchTrackBtn.replace("%s", altLabel),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        } else if (visibleReleases.isEmpty() &&
            !updater.isChecking &&
            updater.errorMessage == null &&
            updater.resolution != null) {
          EmptyStatePanel(
            icon = Icons.Filled.Inventory2,
            title = s.noReleasesYet,
            message =
              "${updater.device.ifBlank { s.selectDevice }} (${updater.region.uppercase()})",
            actionLabel = s.checkAgain,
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

        if (visibleReleases.isNotEmpty()) {
          val hasIncompleteOnly = visibleReleases.none { OtaJsonCodec.isUserDownloadAvailable(it) }
          SectionCard(
            title = "${s.availableReleases} (${visibleReleases.size})",
            subtitle =
              if (hasIncompleteOnly) {
                s.integrityMissingHint
              } else {
                "${updater.device.ifBlank { s.selectDevice }} (${updater.region.uppercase()})"
              },
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              visibleReleases.forEach { rel ->
                val packageComplete = OtaJsonCodec.isUserDownloadAvailable(rel)
                val releaseActive = packageComplete && portalDownloadEligible
                LiquidGlassSurface(
                  shape = ForgeShapeTokens.Medium,
                  cornerRadius = ForgeCornerRadius.Medium,
                  glowColor =
                    when {
                      releaseActive -> MaterialTheme.colorScheme.primary
                      !packageComplete -> StatusAmber
                      else -> StatusCoral
                    },
                  contentPadding = 14.dp,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                      verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      PackageTypeBadge(rel.packageType)
                      ChannelBadge(rel.channel)
                      ReleaseStatusBadge(rel.status)
                      if (rel.rolloutSlab.endPercent < 100 || rel.rolloutSlab.startPercent > 0) {
                        StatusBadge(
                          text = "Batch ${rel.rolloutSlab.formattedWindow()}",
                          color = StatusAmber,
                        )
                      }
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
                      ForgeButton(
                        onClick = { onStartDownload(rel) },
                        enabled = releaseActive,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier =
                          Modifier
                            .weight(1f)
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
                              releaseActive -> s.downloadRom
                              rel.halted || rel.status == ReleaseStatus.HALTED -> "Halted"
                              rel.status != ReleaseStatus.ACTIVE -> rel.status.label
                              rel.url.isBlank() -> "Missing URL"
                              !Formatters.isValidHttpUrl(rel.url) -> "Invalid URL"
                              rel.sizeBytes <= 0L -> "Size Missing"
                              !Formatters.isValidSha256(rel.sha256) -> "SHA-256 Missing"
                              else -> s.unavailable
                            },
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      ForgeOutlinedButton(
                        onClick = { openExternalUrl(context, rel.url, onShowMessage) },
                        enabled = releaseActive,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                      ) {
                        Icon(
                          Icons.Filled.OpenInBrowser,
                          contentDescription = s.browser,
                          modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(s.browser, maxLines = 1, softWrap = false)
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
  uiState: NextOsUiState,
  onToggleAmbientLight: (Boolean) -> Unit,
  onToggleWifiOnlyDownloads: (Boolean) -> Unit,
  onToggleOpenDirectToUser: (Boolean) -> Unit,
  onSelectCheckIntervalHours: (Int) -> Unit,
  onUpdateContext: (String, String, ReleaseChannel?, Boolean) -> Unit,
  onSyncLiveTelemetry: () -> Unit,
  onToggleBackgroundAlerts: (Boolean) -> Unit,
  onTestNotification: () -> Unit,
) {
  val s = com.example.ui.i18n.LocalOtaStrings.current
  val updater = uiState.updater

  SectionCard(
    title = s.sectionDeviceRegion,
    subtitle = s.sectionDeviceRegionSub,
    trailing = { Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = s.ambientLightLabel,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = s.ambientLightSub,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Box(
        modifier = Modifier.widthIn(min = 56.dp),
        contentAlignment = Alignment.CenterEnd,
      ) {
        ForgeSwitch(
          checked = uiState.ambientLightEnabled,
          onCheckedChange = onToggleAmbientLight,
          modifier = Modifier.testTag("user_ambient_light_switch"),
        )
      }
    }
    Spacer(modifier = Modifier.height(12.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
        Text(
          text = s.phoneModelLabel,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        if (updater.hardwareLabel.isNotBlank()) {
          Text(
            text = "${s.hardwarePrefix}: ${updater.hardwareLabel}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      ForgeOutlinedButton(
        onClick = onSyncLiveTelemetry,
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.testTag("sync_live_hardware_button"),
      ) {
        Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(s.autoDetect, style = MaterialTheme.typography.labelMedium, maxLines = 1)
      }
    }
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      uiState.admin.devices.forEach { dev ->
        val isMatch =
          updater.device.equals(dev.codename, ignoreCase = true) ||
            dev.aliases.any { it.equals(updater.device.trim(), ignoreCase = true) }
        ForgeFilterChip(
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

    Spacer(modifier = Modifier.height(10.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ForgeTextField(
        value = updater.device,
        onValueChange = {
          onUpdateContext(
            it,
            updater.region,
            updater.channelFilter,
            updater.cacheBust,
          )
        },
        label = { Text(s.deviceLabel) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
        modifier = Modifier.weight(1f).testTag("updater_device_input"),
      )
      ForgeTextField(
        value = updater.region,
        onValueChange = {
          onUpdateContext(
            updater.device,
            it,
            updater.channelFilter,
            updater.cacheBust,
          )
        },
        label = { Text(s.regionLabel) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
        modifier = Modifier.weight(0.75f).testTag("updater_region_input"),
      )
    }

    Spacer(modifier = Modifier.height(10.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      uiState.admin.regions.forEach { reg ->
        ForgeFilterChip(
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

    Spacer(modifier = Modifier.height(12.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = s.backgroundAlerts,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = s.backgroundAlertsSub,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Box(
        modifier = Modifier.widthIn(min = 56.dp),
        contentAlignment = Alignment.CenterEnd,
      ) {
        ForgeSwitch(
          checked = updater.backgroundAlertsEnabled,
          onCheckedChange = onToggleBackgroundAlerts,
          modifier = Modifier.testTag("background_ota_alerts_switch"),
        )
      }
    }
    if (updater.backgroundAlertsEnabled) {
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = s.checkIntervalLabel,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(6.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        com.example.data.background.OtaJobScheduler.ALLOWED_INTERVALS_HOURS.forEach { hrs ->
          ForgeFilterChip(
            selected = uiState.backgroundCheckIntervalHours == hrs,
            onClick = { onSelectCheckIntervalHours(hrs) },
            label = { Text("${hrs}h", maxLines = 1, softWrap = false) },
            modifier = Modifier.testTag("user_check_interval_${hrs}h"),
          )
        }
      }
      Spacer(modifier = Modifier.height(8.dp))
      ForgeOutlinedButton(
        onClick = onTestNotification,
        modifier = Modifier.fillMaxWidth().testTag("test_ota_notification_button"),
      ) {
        Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(s.previewNotification, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }

    Spacer(modifier = Modifier.height(12.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = s.wifiOnlyDownloadsLabel,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = s.wifiOnlyDownloadsSub,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Box(
        modifier = Modifier.widthIn(min = 56.dp),
        contentAlignment = Alignment.CenterEnd,
      ) {
        ForgeSwitch(
          checked = uiState.wifiOnlyDownloads,
          onCheckedChange = onToggleWifiOnlyDownloads,
          modifier = Modifier.testTag("user_wifi_only_downloads_switch"),
        )
      }
    }

    Spacer(modifier = Modifier.height(12.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = s.openDirectToUserLabel,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = s.openDirectToUserSub,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Box(
        modifier = Modifier.widthIn(min = 56.dp),
        contentAlignment = Alignment.CenterEnd,
      ) {
        ForgeSwitch(
          checked = uiState.openDirectToUser,
          onCheckedChange = onToggleOpenDirectToUser,
          modifier = Modifier.testTag("user_open_direct_switch"),
        )
      }
    }
  }
}
