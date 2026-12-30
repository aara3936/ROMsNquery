package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.util.Consumer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.BetaApplicationStatus
import com.example.data.model.ReleaseChannel
import com.example.domain.BetaProgramManager
import com.example.ui.DeveloperSection
import com.example.ui.NextOsViewModel
import com.example.ui.PortalRoute
import com.example.ui.components.FloatingGlassBarSurface
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.OtaDiagnosticsSheet
import com.example.ui.components.NextOsAboutDialog
import com.example.ui.components.NextOsBrandMark
import com.example.ui.components.OtaGuideDialog
import com.example.ui.components.WhatsNewDialog
import com.example.ui.components.WhatsNewSideButton
import com.example.ui.developer_portal.DeveloperPortalShell
import com.example.ui.entry.PortalEntryScreen
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.NextOsTheme
import com.example.ui.theme.forgeScreenTransition
import com.example.ui.user_portal.UserPortalScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val appViewModel: NextOsViewModel = viewModel()
      LaunchedEffect(intent?.data) {
        appViewModel.handleIncomingDeepLink(intent?.data)
      }
      DisposableEffect(Unit) {
        val listener =
          Consumer<Intent> { newIntent ->
            appViewModel.handleIncomingDeepLink(newIntent.data)
          }
        addOnNewIntentListener(listener)
        onDispose { removeOnNewIntentListener(listener) }
      }
      val uiState by appViewModel.uiState.collectAsStateWithLifecycle()
      val activeLocale = com.example.ui.i18n.AppLocale.fromCode(uiState.userLocaleCode)
      val activeStrings = com.example.ui.i18n.OtaLocalization.forLocale(activeLocale)
      val activeDirection =
        if (activeLocale.isRtl && uiState.portalRoute == PortalRoute.USER) {
          androidx.compose.ui.unit.LayoutDirection.Rtl
        } else {
          androidx.compose.ui.unit.LayoutDirection.Ltr
        }
      NextOsTheme(
        darkTheme = uiState.isDarkTheme,
        uiStyle = uiState.uiStyle,
        appLocale = activeLocale,
      ) {
        androidx.compose.runtime.CompositionLocalProvider(
          com.example.ui.i18n.LocalAppLocale provides activeLocale,
          com.example.ui.i18n.LocalOtaStrings provides activeStrings,
          androidx.compose.ui.platform.LocalLayoutDirection provides activeDirection,
          com.example.ui.components.LocalAmbientLightEnabled provides uiState.ambientLightEnabled,
        ) {
          NextOsRootScreen(viewModel = appViewModel)
        }
      }
    }
  }
}

@Composable
fun NextOsRootScreen(
  viewModel: NextOsViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val diagnosticLogs by viewModel.diagnosticLogs.collectAsStateWithLifecycle()
  val diagnosticClassification by viewModel.diagnosticClassification.collectAsStateWithLifecycle()
  val isDarkTheme = uiState.isDarkTheme
  val reducedMotion = LocalPrefersReducedMotion.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  var showGuideDialog by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    viewModel.snackbarEvents.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  LaunchedEffect(uiState.portalRoute, uiState.admin.isDeveloperUnlocked) {
    if (uiState.portalRoute != PortalRoute.DEVELOPER || !uiState.admin.isDeveloperUnlocked) {
      showGuideDialog = false
      if (uiState.showDiagnosticsSheet) {
        viewModel.dismissDiagnostics()
      }
    }
  }

  BackHandler(enabled = uiState.portalRoute != PortalRoute.ENTRY) {
    if (uiState.portalRoute == PortalRoute.DEVELOPER &&
        uiState.admin.isDeveloperUnlocked &&
        uiState.admin.section != DeveloperSection.DEVICES) {
      viewModel.setDeveloperSection(DeveloperSection.DEVICES)
    } else {
      viewModel.navigateToPortal(PortalRoute.ENTRY)
    }
  }

  if (showGuideDialog &&
      uiState.portalRoute == PortalRoute.DEVELOPER &&
      uiState.admin.isDeveloperUnlocked) {
    OtaGuideDialog(
      isDeveloperContext = true,
      onDismiss = { showGuideDialog = false },
      onJumpToDeveloperSection = { section: DeveloperSection ->
        viewModel.setDeveloperSection(section)
        viewModel.navigateToPortal(PortalRoute.DEVELOPER)
      },
      onCheckAppUpdate = {
        viewModel.checkSelfAppUpdate()
      },
      onCopied = { msg: String -> scope.launch { snackbarHostState.showSnackbar(msg) } },
    )
  }

  if (uiState.showDiagnosticsSheet &&
      uiState.portalRoute == PortalRoute.DEVELOPER &&
      uiState.admin.isDeveloperUnlocked) {
    OtaDiagnosticsSheet(
      classification = diagnosticClassification,
      logs = diagnosticLogs,
      onBuildReport = viewModel::buildDiagnosticReport,
      onClearLogs = viewModel::clearDiagnostics,
      onDismiss = viewModel::dismissDiagnostics,
      onMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
    )
  }

  var showAboutDialog by remember { mutableStateOf(false) }

  if (uiState.showWhatsNewDialog) {
    WhatsNewDialog(
      initiallyDontShowAgain =
        uiState.whatsNewDismissedVersion == com.example.ui.NextOsUiState.CURRENT_APP_UPDATE_VERSION,
      onDismiss = viewModel::dismissWhatsNew,
    )
  }

  if (showAboutDialog) {
    NextOsAboutDialog(
      deviceCount = uiState.admin.devices.size,
      regionCount = uiState.admin.regions.size,
      onOpenChangelogs = viewModel::openWhatsNew,
      onCheckAppUpdate = viewModel::checkSelfAppUpdate,
      onDismiss = { showAboutDialog = false },
    )
  }

  LiquidGlassBackdrop(isDarkTheme = isDarkTheme, modifier = Modifier.fillMaxSize()) {
    AnimatedContent(
      targetState = uiState.portalRoute,
      transitionSpec = {
        val forward = targetState.ordinal >= initialState.ordinal
        forgeScreenTransition(forward = forward, reducedMotion = reducedMotion)
      },
      label = "portal_route_transition",
    ) { route ->
      when (route) {
        PortalRoute.ENTRY -> {
          Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
          ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
              PortalEntryScreen(
                config = uiState.gitHubConfig,
                deviceCount = uiState.admin.devices.size,
                regionCount = uiState.admin.regions.size,
                hideDeveloperEntry = uiState.admin.hideDeveloperEntry,
                isDarkTheme = isDarkTheme,
                uiStyle = uiState.uiStyle,
                onSelectUiStyle = viewModel::selectUiStyle,
                onToggleTheme = viewModel::toggleDarkTheme,
                onOpenAbout = { showAboutDialog = true },
                onSelectPortal = viewModel::navigateToPortal,
                modifier = Modifier.fillMaxSize(),
              )
              WhatsNewSideButton(
                onClick = viewModel::openWhatsNew,
                modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 22.dp),
              )
            }
          }
        }

        PortalRoute.USER -> {
          val updaterState = uiState.updater
          val matchedTopDevice =
            remember(uiState.admin.devices, updaterState.device) {
              val clean = updaterState.device.trim()
              uiState.admin.devices.firstOrNull { entry ->
                entry.codename.equals(clean, ignoreCase = true) ||
                  entry.displayName.equals(clean, ignoreCase = true) ||
                  entry.aliases.any { it.equals(clean, ignoreCase = true) }
              }
            }
          val topEffectiveDevice =
            matchedTopDevice?.codename?.trim()?.lowercase()?.ifBlank { updaterState.device.trim().lowercase() }
              ?: updaterState.device.trim().lowercase()
          val topAliases =
            remember(matchedTopDevice, updaterState.device) {
              buildList {
                if (updaterState.device.isNotBlank()) add(updaterState.device.trim())
                matchedTopDevice?.let { entry ->
                  if (entry.codename.isNotBlank()) add(entry.codename)
                  if (entry.displayName.isNotBlank()) add(entry.displayName)
                  entry.aliases.filter { it.isNotBlank() }.forEach { add(it.trim()) }
                }
              }
            }
          val topTrackAvailability =
            remember(
              updaterState.fetchedReleases,
              topEffectiveDevice,
              updaterState.region,
              topAliases,
              updaterState.trackControls,
            ) {
              BetaProgramManager.computeTrackAvailability(
                releases = updaterState.fetchedReleases,
                device = topEffectiveDevice,
                region = updaterState.region,
                aliases = topAliases,
                trackControls = updaterState.trackControls,
              )
            }
          val topBetaApplication =
            remember(
              updaterState.applications,
              topEffectiveDevice,
              updaterState.region,
              updaterState.applicantEmail,
              updaterState.applicantHandle,
              topAliases,
            ) {
              BetaProgramManager.findMatchingApplication(
                applications = updaterState.applications,
                track = ReleaseChannel.BETA,
                device = topEffectiveDevice,
                region = updaterState.region,
                applicantEmail = updaterState.applicantEmail,
                aliases = topAliases,
                userHandle = updaterState.applicantHandle,
              )
            }
          val topBetaAllowlisted =
            remember(
              updaterState.trackControls,
              topEffectiveDevice,
              updaterState.region,
              updaterState.applicantEmail,
              updaterState.applicantHandle,
              topAliases,
            ) {
              BetaProgramManager.isUserAllowlisted(
                trackControls = updaterState.trackControls,
                device = topEffectiveDevice,
                region = updaterState.region,
                applicantEmail = updaterState.applicantEmail,
                userHandle = updaterState.applicantHandle,
                aliases = topAliases,
              )
            }
          val topTrackControl =
            remember(updaterState.trackControls, topEffectiveDevice, updaterState.region, topAliases) {
              BetaProgramManager.findTrackControl(
                trackControls = updaterState.trackControls,
                device = topEffectiveDevice,
                region = updaterState.region,
                aliases = topAliases,
              )
            }
          val topOpenCb =
            topTrackControl?.closedBetaOpenMode == true &&
              topTrackControl.closedBetaEnabled &&
              !topTrackControl.closedBetaLocked
          var showUserOverflowMenu by remember { mutableStateOf(false) }

          Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
              Box(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
              ) {
                FloatingGlassBarSurface(
                  shape = ForgeShapeTokens.Medium,
                  glowColor = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                      modifier = Modifier.weight(1f),
                    ) {
                      NextOsBrandMark(size = 34.dp)
                      Column(
                        modifier = Modifier.weight(1f).padding(vertical = 2.dp),
                      ) {
                        val s = com.example.ui.i18n.LocalOtaStrings.current
                        Text(
                          text = s.appTitle,
                          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        val activeTrackLabel =
                          when (updaterState.channelFilter) {
                            ReleaseChannel.STAGED -> s.earlyAccessTrack
                            ReleaseChannel.BETA -> s.closedBetaTrack
                            else -> s.stableTrack
                          }
                        Text(
                          text = activeTrackLabel,
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      val s = com.example.ui.i18n.LocalOtaStrings.current
                      ForgeIconButton(
                        onClick = viewModel::toggleDarkTheme,
                        glowColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("user_toggle_theme"),
                      ) {
                        Icon(
                          imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                          contentDescription = s.toggleTheme,
                        )
                      }
                      ForgeIconButton(
                        onClick = { viewModel.navigateToPortal(PortalRoute.ENTRY) },
                        glowColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("user_switch_portal_button"),
                      ) {
                        Icon(
                          imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                          contentDescription = s.switchPortal,
                        )
                      }
                      Box {
                        ForgeIconButton(
                          onClick = { showUserOverflowMenu = true },
                          glowColor = MaterialTheme.colorScheme.primary,
                          modifier = Modifier.testTag("user_overflow_menu_button"),
                        ) {
                          Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = s.moreOptions,
                          )
                        }
                        val menuContainerColor = MaterialTheme.colorScheme.surface
                        val menuBorderColor = MaterialTheme.colorScheme.outlineVariant
                        DropdownMenu(
                          expanded = showUserOverflowMenu,
                          onDismissRequest = { showUserOverflowMenu = false },
                          containerColor = menuContainerColor,
                          tonalElevation = 8.dp,
                          shadowElevation = 14.dp,
                          shape = ForgeShapeTokens.Medium,
                          border = BorderStroke(1.dp, menuBorderColor),
                          modifier = Modifier.testTag("user_overflow_menu"),
                        ) {
                          val menuStrings = com.example.ui.i18n.LocalOtaStrings.current
                          DropdownMenuItem(
                            text = {
                              Column {
                                Text(menuStrings.checkForUpdates, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                  text =
                                    if (updaterState.channelFilter == ReleaseChannel.STABLE || updaterState.channelFilter == null) {
                                      menuStrings.stableDefaultSub
                                    } else {
                                      menuStrings.switchToStableAndCheck
                                    },
                                  style = MaterialTheme.typography.labelSmall,
                                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                              }
                            },
                            leadingIcon = {
                              Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                              )
                            },
                            onClick = {
                              showUserOverflowMenu = false
                              if (updaterState.channelFilter != ReleaseChannel.STABLE) {
                                viewModel.updateUpdaterContext(channelFilter = ReleaseChannel.STABLE)
                              } else {
                                viewModel.checkForUpdates()
                              }
                            },
                            modifier = Modifier.testTag("user_menu_check_updates"),
                          )
                          HorizontalDivider()
                          val earlySelected = updaterState.channelFilter == ReleaseChannel.STAGED
                          val earlyEnabled = topTrackAvailability.earlyAccessOpen
                          DropdownMenuItem(
                            enabled = earlyEnabled,
                            text = {
                              Column {
                                Text(
                                  text =
                                    if (earlyEnabled) menuStrings.earlyAccessTrack
                                    else menuStrings.earlyAccessUnavailableTitle,
                                  style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                  text =
                                    when {
                                      earlySelected -> menuStrings.activeNow
                                      earlyEnabled -> menuStrings.earlyAccessReadySub
                                      else -> menuStrings.earlyAccessUnavailableSub
                                    },
                                  style = MaterialTheme.typography.labelSmall,
                                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                              }
                            },
                            leadingIcon = {
                              Icon(
                                imageVector = if (earlySelected) Icons.Filled.Check else Icons.Filled.Science,
                                contentDescription = null,
                              )
                            },
                            onClick = {
                              showUserOverflowMenu = false
                              viewModel.updateUpdaterContext(channelFilter = ReleaseChannel.STAGED)
                            },
                            modifier = Modifier.testTag("user_menu_early_access"),
                          )
                          val betaSelected = updaterState.channelFilter == ReleaseChannel.BETA
                          val betaEnabled = topTrackAvailability.betaOpen
                          DropdownMenuItem(
                            enabled = betaEnabled,
                            text = {
                              Column {
                                Text(
                                  text =
                                    when {
                                      !betaEnabled -> menuStrings.closedBetaLockedTitle
                                      topOpenCb -> menuStrings.closedBetaOpenTitle
                                      topBetaApplication?.status == BetaApplicationStatus.APPROVED ||
                                        (topBetaApplication == null && topBetaAllowlisted) -> menuStrings.closedBetaApprovedTitle
                                      topBetaApplication?.status == BetaApplicationStatus.PENDING -> menuStrings.closedBetaPendingTitle
                                      topBetaApplication?.status == BetaApplicationStatus.REVOKED -> menuStrings.closedBetaRevokedTitle
                                      topBetaApplication?.status == BetaApplicationStatus.DECLINED -> menuStrings.closedBetaRejectedTitle
                                      else -> menuStrings.closedBetaTrack
                                    },
                                  style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                  text =
                                    when {
                                      !betaEnabled -> menuStrings.closedBetaNotOpenSub
                                      betaSelected -> menuStrings.activeNow
                                      topOpenCb -> menuStrings.closedBetaDirectSub
                                      topBetaApplication?.status == BetaApplicationStatus.APPROVED ||
                                        (topBetaApplication == null && topBetaAllowlisted) -> menuStrings.closedBetaApprovedSub
                                      topBetaApplication?.status == BetaApplicationStatus.PENDING -> menuStrings.closedBetaPendingSub
                                      topBetaApplication?.status == BetaApplicationStatus.REVOKED -> menuStrings.closedBetaRevokedSub
                                      topBetaApplication?.status == BetaApplicationStatus.DECLINED -> menuStrings.closedBetaDeclinedSub
                                      else -> menuStrings.closedBetaRequiredSub
                                    },
                                  style = MaterialTheme.typography.labelSmall,
                                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                              }
                            },
                            leadingIcon = {
                              Icon(
                                imageVector =
                                  when {
                                    betaSelected -> Icons.Filled.Check
                                    betaEnabled -> Icons.Filled.PersonAdd
                                    else -> Icons.Filled.Lock
                                  },
                                contentDescription = null,
                              )
                            },
                            onClick = {
                              showUserOverflowMenu = false
                              viewModel.updateUpdaterContext(channelFilter = ReleaseChannel.BETA)
                              if (!topOpenCb && topBetaApplication == null && !topBetaAllowlisted) {
                                viewModel.openBetaApplicationForm(ReleaseChannel.BETA)
                              }
                            },
                            modifier = Modifier.testTag("user_menu_beta"),
                          )
                          HorizontalDivider()
                          DropdownMenuItem(
                            text = {
                              Text(
                                text = "${menuStrings.whatsNew} (v${com.example.ui.NextOsUiState.CURRENT_APP_UPDATE_VERSION})",
                                style = MaterialTheme.typography.bodyMedium,
                              )
                            },
                            leadingIcon = {
                              Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                              )
                            },
                            onClick = {
                              showUserOverflowMenu = false
                              viewModel.openWhatsNew()
                            },
                            modifier = Modifier.testTag("user_whats_new_button"),
                          )
                          DropdownMenuItem(
                            text = {
                              Text(
                                text = "About NextOS",
                                style = MaterialTheme.typography.bodyMedium,
                              )
                            },
                            leadingIcon = {
                              Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                              )
                            },
                            onClick = {
                              showUserOverflowMenu = false
                              showAboutDialog = true
                            },
                            modifier = Modifier.testTag("user_about_nextos_button"),
                          )
                        }
                      }
                    }
                  }
                }
              }
            },
          ) { innerPadding ->
            UserPortalScreen(
              uiState = uiState,
              onUpdateContext = { dev, reg, channel, bust ->
                viewModel.updateUpdaterContext(
                  device = dev,
                  region = reg,
                  channelFilter = channel,
                  cacheBust = bust,
                )
              },
              onSyncLiveTelemetry = viewModel::applyAutoDetectedTelemetry,
              onToggleBackgroundAlerts = viewModel::setBackgroundAlertsEnabled,
              onTestNotification = viewModel::testUpdateNotificationNow,
              onCheckUpdates = viewModel::checkForUpdates,
              onOpenApplicationForm = viewModel::openBetaApplicationForm,
              onDismissApplicationForm = viewModel::dismissBetaApplicationForm,
              onSubmitApplication = { track, name, email, handle, dev, reg, build, note ->
                viewModel.submitBetaApplication(track, name, email, handle, dev, reg, build, note)
              },
              onStartDownload = viewModel::startOrResumeDownload,
              onPauseDownload = viewModel::pauseDownload,
              onCancelDownload = viewModel::cancelDownload,
              onVerifyDownloaded = viewModel::verifyDownloaded,
              onVerifyLocalFile = viewModel::verifyLocalFile,
              onExportPackage = { type -> viewModel.exportDownloadedPackage(type) },
              onDismissMismatchExport = viewModel::dismissMismatchExportPrompt,
              onConfirmMismatchExport = viewModel::confirmMismatchExport,
              onRefreshLocalPackages = viewModel::refreshLocalPackages,
              onDeleteLocalPackage = viewModel::deleteLocalPackage,
              onClearLocalPackages = viewModel::clearDownloadedPackages,
              onSelectLocale = viewModel::setUserLocaleCode,
              onToggleAmbientLight = viewModel::setAmbientLightEnabled,
              onToggleWifiOnlyDownloads = viewModel::setWifiOnlyDownloads,
              onToggleOpenDirectToUser = viewModel::setOpenDirectToUser,
              onSelectCheckIntervalHours = viewModel::setBackgroundCheckIntervalHours,
              onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
              modifier = Modifier.padding(innerPadding),
            )
          }
        }

        PortalRoute.DEVELOPER -> {
          DeveloperPortalShell(
            uiState = uiState,
            viewModel = viewModel,
            isDarkTheme = isDarkTheme,
            onToggleTheme = viewModel::toggleDarkTheme,
            onOpenGuide = { showGuideDialog = true },
            snackbarHostState = snackbarHostState,
          )
        }
      }
    }
  }
}
