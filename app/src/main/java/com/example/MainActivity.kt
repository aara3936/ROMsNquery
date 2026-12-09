package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AdminSubTab
import com.example.ui.AppMode
import com.example.ui.OtaForgeViewModel
import com.example.ui.admin.AdminConnectionTab
import com.example.ui.admin.AdminInspectorSyncTab
import com.example.ui.admin.AdminRegistryTab
import com.example.ui.admin.AdminReleaseBuilderTab
import com.example.ui.theme.OtaForgeTheme
import com.example.ui.updater.UpdaterScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val systemDark = isSystemInDarkTheme()
      var useDarkTheme by remember(systemDark) { mutableStateOf(true) }
      OtaForgeTheme(darkTheme = useDarkTheme) {
        OtaForgeRootScreen(
          isDarkTheme = useDarkTheme,
          onToggleTheme = { useDarkTheme = !useDarkTheme },
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OtaForgeRootScreen(
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  viewModel: OtaForgeViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  LaunchedEffect(Unit) {
    viewModel.snackbarEvents.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  BackHandler(enabled = uiState.appMode == AppMode.ADMIN) {
    if (uiState.admin.subTab != AdminSubTab.CONNECTION) {
      viewModel.setAdminSubTab(AdminSubTab.CONNECTION)
    } else {
      viewModel.setAppMode(AppMode.UPDATER)
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 720.dp

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      topBar = {
        TopAppBar(
          title = {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(34.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector =
                      if (uiState.appMode == AppMode.UPDATER) Icons.Filled.SystemUpdate
                      else Icons.Filled.AdminPanelSettings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
              Column {
                Text(
                  text = "OTA Forge",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                  text =
                    if (uiState.appMode == AppMode.UPDATER) "ROM Client Updater"
                    else "Release Engineering Console",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          },
          actions = {
            IconButton(
              onClick = onToggleTheme,
              modifier = Modifier.size(48.dp).testTag("toggle_theme_button"),
            ) {
              Icon(
                imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                contentDescription = "Toggle light or dark theme",
              )
            }
          },
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.surface,
            ),
        )
      },
      bottomBar = {
        if (!useRail) {
          NavigationBar {
            NavigationBarItem(
              selected = uiState.appMode == AppMode.UPDATER,
              onClick = { viewModel.setAppMode(AppMode.UPDATER) },
              icon = {
                Icon(
                  imageVector =
                    if (uiState.appMode == AppMode.UPDATER) Icons.Filled.SystemUpdate
                    else Icons.Outlined.SystemUpdate,
                  contentDescription = "Updater Mode",
                )
              },
              label = { Text("Updater") },
              modifier = Modifier.testTag("nav_updater_mode"),
            )
            NavigationBarItem(
              selected = uiState.appMode == AppMode.ADMIN,
              onClick = { viewModel.setAppMode(AppMode.ADMIN) },
              icon = {
                Icon(
                  imageVector =
                    if (uiState.appMode == AppMode.ADMIN) Icons.Filled.AdminPanelSettings
                    else Icons.Outlined.AdminPanelSettings,
                  contentDescription = "Releaser Admin Mode",
                )
              },
              label = { Text("Releaser Console") },
              modifier = Modifier.testTag("nav_admin_mode"),
            )
          }
        }
      },
    ) { innerPadding ->
      val bgBrush =
        Brush.verticalGradient(
          colors =
            listOf(
              MaterialTheme.colorScheme.background,
              MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f),
              MaterialTheme.colorScheme.background,
            )
        )

      Row(
        modifier =
          Modifier
            .fillMaxSize()
            .background(bgBrush)
            .padding(innerPadding)
      ) {
        if (useRail) {
          NavigationRail(modifier = Modifier.fillMaxHeight()) {
            Spacer(modifier = Modifier.size(12.dp))
            NavigationRailItem(
              selected = uiState.appMode == AppMode.UPDATER,
              onClick = { viewModel.setAppMode(AppMode.UPDATER) },
              icon = {
                Icon(
                  imageVector =
                    if (uiState.appMode == AppMode.UPDATER) Icons.Filled.SystemUpdate
                    else Icons.Outlined.SystemUpdate,
                  contentDescription = "Updater Mode",
                )
              },
              label = { Text("Updater") },
              modifier = Modifier.testTag("rail_updater_mode"),
            )
            NavigationRailItem(
              selected = uiState.appMode == AppMode.ADMIN,
              onClick = { viewModel.setAppMode(AppMode.ADMIN) },
              icon = {
                Icon(
                  imageVector =
                    if (uiState.appMode == AppMode.ADMIN) Icons.Filled.AdminPanelSettings
                    else Icons.Outlined.AdminPanelSettings,
                  contentDescription = "Releaser Admin Mode",
                )
              },
              label = { Text("Releaser") },
              modifier = Modifier.testTag("rail_admin_mode"),
            )
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
          when (uiState.appMode) {
            AppMode.UPDATER -> {
              UpdaterScreen(
                uiState = uiState,
                onUpdateConfig = viewModel::updateGitHubConfig,
                onUpdateContext = viewModel::updateUpdaterContext,
                onRandomizeBucket = viewModel::randomizeClientBucket,
                onCheckUpdates = viewModel::checkForUpdates,
                onStartDownload = viewModel::startOrResumeDownload,
                onPauseDownload = viewModel::pauseDownload,
                onCancelDownload = viewModel::cancelDownload,
                onVerifyDownloaded = viewModel::verifyDownloaded,
                onVerifyLocalFile = viewModel::verifyLocalFile,
                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
              )
            }
            AppMode.ADMIN -> {
              Column(modifier = Modifier.fillMaxSize()) {
                ScrollableTabRow(
                  selectedTabIndex = uiState.admin.subTab.ordinal,
                  edgePadding = 12.dp,
                  containerColor = MaterialTheme.colorScheme.surface,
                ) {
                  AdminSubTab.entries.forEach { tab ->
                    Tab(
                      selected = uiState.admin.subTab == tab,
                      onClick = { viewModel.setAdminSubTab(tab) },
                      text = { Text(tab.label) },
                      modifier = Modifier.testTag("admin_subtab_${tab.name.lowercase()}"),
                    )
                  }
                }

                when (uiState.admin.subTab) {
                  AdminSubTab.CONNECTION -> {
                    AdminConnectionTab(
                      uiState = uiState,
                      onUpdateConfig = viewModel::updateGitHubConfig,
                      onTokenChange = viewModel::updateTokenInput,
                      onToggleShowToken = viewModel::toggleShowToken,
                      onSaveToken = viewModel::saveToken,
                      onClearToken = viewModel::clearToken,
                      onTestConnection = viewModel::testGitHubConnection,
                    )
                  }
                  AdminSubTab.REGISTRY -> {
                    AdminRegistryTab(
                      uiState = uiState,
                      onUpsertDevice = viewModel::upsertDevice,
                      onRemoveDevice = viewModel::removeDevice,
                      onUpsertRegion = viewModel::upsertRegion,
                      onToggleRegionActive = viewModel::toggleRegionActive,
                      onRemoveRegion = viewModel::removeRegion,
                    )
                  }
                  AdminSubTab.BUILDER -> {
                    AdminReleaseBuilderTab(
                      uiState = uiState,
                      onUpdateBuilder = viewModel::updateBuilder,
                      onToggleRegion = viewModel::toggleBuilderRegion,
                      onSelectAllActiveRegions = viewModel::selectAllActiveBuilderRegions,
                      onClearRegions = viewModel::clearBuilderRegions,
                      onApplySlabPreset = viewModel::applySlabPreset,
                      onStageAndInspect = viewModel::stageBuilderReleasesAndInspect,
                      currentUtcIso = viewModel::currentUtcIso,
                    )
                  }
                  AdminSubTab.INSPECTOR_SYNC -> {
                    AdminInspectorSyncTab(
                      uiState = uiState,
                      onFetchManifest = viewModel::fetchManifestIntoAdmin,
                      onSelectActivePath = viewModel::setActiveManifestPath,
                      onUpdateJson = viewModel::updateEditableJson,
                      onUpdateCommitMessage = viewModel::updateCommitMessage,
                      onCommitManifest = viewModel::commitManifest,
                      onCommitAll = viewModel::commitAllStagedManifests,
                      onRefreshSha = viewModel::refreshShaForManifest,
                      onEditRelease = viewModel::loadReleaseIntoBuilder,
                      onDeleteRelease = viewModel::removeReleaseFromStaged,
                      onUpdateFilters = viewModel::updateFilters,
                      onUpdateInspector = viewModel::updateInspector,
                      onRunSimulator = viewModel::runSimulator,
                      currentUtcIso = viewModel::currentUtcIso,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
