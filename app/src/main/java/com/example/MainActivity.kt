package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.ui.DeveloperSection
import com.example.ui.OtaForgeViewModel
import com.example.ui.PortalRoute
import com.example.ui.components.FloatingGlassBarSurface
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.OtaForgeBrandMark
import com.example.ui.components.OtaGuideDialog
import com.example.ui.developer_portal.DeveloperPortalShell
import com.example.ui.entry.PortalEntryScreen
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.OtaForgeTheme
import com.example.ui.theme.forgeSnappySpring
import com.example.ui.theme.forgeSpring
import com.example.ui.theme.forgeTween
import com.example.ui.user_portal.UserPortalScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val appViewModel: OtaForgeViewModel = viewModel()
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
      OtaForgeTheme(darkTheme = uiState.isDarkTheme) {
        OtaForgeRootScreen(viewModel = appViewModel)
      }
    }
  }
}

@Composable
fun OtaForgeRootScreen(
  viewModel: OtaForgeViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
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
    }
  }

  BackHandler(enabled = uiState.portalRoute != PortalRoute.ENTRY) {
    if (uiState.portalRoute == PortalRoute.DEVELOPER &&
        uiState.admin.isDeveloperUnlocked &&
        uiState.admin.section != DeveloperSection.SETUP) {
      viewModel.setDeveloperSection(DeveloperSection.SETUP)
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
      onJumpToDeveloperSection = { section ->
        viewModel.setDeveloperSection(section)
        viewModel.navigateToPortal(PortalRoute.DEVELOPER)
      },
      onCheckAppUpdate = {
        viewModel.checkSelfAppUpdate()
      },
      onCopied = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
    )
  }

  LiquidGlassBackdrop(isDarkTheme = isDarkTheme, modifier = Modifier.fillMaxSize()) {
    AnimatedContent(
      targetState = uiState.portalRoute,
      transitionSpec = {
        if (reducedMotion) {
          fadeIn(forgeTween(0, true)) togetherWith fadeOut(forgeTween(0, true))
        } else {
          val forward = targetState.ordinal >= initialState.ordinal
          (fadeIn(forgeSnappySpring()) +
            slideInHorizontally(forgeSpring()) { w ->
              if (forward) w / 8 else -w / 8
            }) togetherWith
            (fadeOut(forgeSnappySpring()) +
              slideOutHorizontally(forgeSnappySpring()) { w ->
                if (forward) -w / 10 else w / 10
              })
        }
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
            PortalEntryScreen(
              config = uiState.gitHubConfig,
              deviceCount = uiState.admin.devices.size,
              regionCount = uiState.admin.regions.size,
              hideDeveloperEntry = uiState.admin.hideDeveloperEntry,
              isDarkTheme = isDarkTheme,
              onToggleTheme = viewModel::toggleDarkTheme,
              onSelectPortal = viewModel::navigateToPortal,
              modifier = Modifier.padding(innerPadding),
            )
          }
        }

        PortalRoute.USER -> {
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
                  shape = RoundedCornerShape(18.dp),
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
                      OtaForgeBrandMark(size = 34.dp)
                      Column {
                        Text(
                          text = "System Update",
                          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                          text = "/user • Public OTA Checker",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      IconButton(
                        onClick = viewModel::toggleDarkTheme,
                        modifier = Modifier.size(48.dp).testTag("user_toggle_theme"),
                      ) {
                        Icon(
                          imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                          contentDescription = "Toggle theme",
                        )
                      }
                      IconButton(
                        onClick = { viewModel.navigateToPortal(PortalRoute.ENTRY) },
                        modifier = Modifier.size(48.dp).testTag("user_switch_portal_button"),
                      ) {
                        Icon(
                          imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                          contentDescription = "Switch Portal",
                        )
                      }
                    }
                  }
                }
              }
            },
          ) { innerPadding ->
            UserPortalScreen(
              uiState = uiState,
              onUpdateContext = { dev, reg, inc, ch, bucket, bust ->
                viewModel.updateUpdaterContext(
                  device = dev,
                  region = reg,
                  currentIncremental = inc,
                  channelFilter = ch,
                  clientBucket = bucket,
                  cacheBust = bust,
                )
              },
              onUpdateOemContext = { os, sku, hw, nv, locked, bat, wifi ->
                viewModel.updateUpdaterContext(
                  currentOsVersion = os,
                  carrierSku = sku,
                  hardwareRevision = hw,
                  nvId = nv,
                  isBootloaderLocked = locked,
                  batteryPercent = bat,
                  isWifiConnected = wifi,
                )
              },
              onToggleManualOverride = viewModel::setManualTelemetryOverride,
              onSyncLiveTelemetry = viewModel::applyAutoDetectedTelemetry,
              onToggleBackgroundAlerts = viewModel::setBackgroundAlertsEnabled,
              onTestNotification = viewModel::testUpdateNotificationNow,
              onRandomizeBucket = viewModel::randomizeClientBucket,
              onCheckUpdates = viewModel::checkForUpdates,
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
              onImportShareConfig = viewModel::importShareConfig,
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
