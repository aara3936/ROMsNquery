package com.example.ui.developer_portal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.DeveloperSection
import com.example.ui.OtaForgeUiState
import com.example.ui.OtaForgeViewModel
import com.example.ui.PortalRoute
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperPortalShell(
  uiState: OtaForgeUiState,
  viewModel: OtaForgeViewModel,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  snackbarHostState: SnackbarHostState,
) {
  val admin = uiState.admin
  val config = uiState.gitHubConfig
  val drawerState = rememberDrawerState(DrawerValue.Closed)
  val scope = rememberCoroutineScope()
  var sidebarExpanded by remember { mutableStateOf(true) }

  val unsavedCount = admin.stagedManifests.values.count { it.hasUnsavedChanges }
  val isConnected = admin.connectionStatus?.ok == true || (config.isValidRepoConfig() && admin.hasSavedToken)

  val navItems =
    listOf(
      Triple(DeveloperSection.OVERVIEW, "Overview & Matrix", Icons.Filled.Dashboard),
      Triple(DeveloperSection.BUILDS_CHAINS, "Builds & Chains", Icons.Filled.Build),
      Triple(DeveloperSection.DEVICES_REGIONS, "Devices & Regions", Icons.Filled.Devices),
      Triple(DeveloperSection.CYCLES_CONTROLS, "Slabs & Controls", Icons.Filled.Tune),
      Triple(DeveloperSection.INSPECTOR_SYNC, "Inspector & Sync", Icons.Filled.Sync),
    )

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isWide = maxWidth >= 720.dp

    val scaffoldContent: @Composable () -> Unit = {
      Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
          TopAppBar(
            navigationIcon = {
              if (!isWide) {
                IconButton(
                  onClick = { scope.launch { drawerState.open() } },
                  modifier = Modifier.size(48.dp).testTag("dev_open_sidebar_button"),
                ) {
                  Icon(Icons.Filled.Menu, contentDescription = "Open Developer Sidebar")
                }
              } else {
                IconButton(
                  onClick = { sidebarExpanded = !sidebarExpanded },
                  modifier = Modifier.size(48.dp).testTag("dev_collapse_sidebar_button"),
                ) {
                  Icon(
                    imageVector =
                      if (sidebarExpanded) Icons.Filled.ChevronLeft else Icons.Filled.ChevronRight,
                    contentDescription = "Toggle Sidebar",
                  )
                }
              }
            },
            title = {
              Column {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Box(
                    modifier =
                      Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (isConnected) StatusEmerald else StatusAmber)
                  )
                  Text(
                    text =
                      if (config.isValidRepoConfig()) "${config.owner}/${config.repo}@${config.branch}"
                      else "GitHub Unconfigured",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Text(
                  text = "/developer • ${admin.section.label}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            },
            actions = {
              if (unsavedCount > 0) {
                Button(
                  onClick = { viewModel.commitAllStagedManifests() },
                  enabled = !admin.isSyncingGitHub,
                  modifier = Modifier.padding(end = 4.dp).height(38.dp).testTag("topbar_quick_commit"),
                ) {
                  Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Commit ($unsavedCount)", style = MaterialTheme.typography.labelMedium)
                }
              }
              IconButton(
                onClick = onToggleTheme,
                modifier = Modifier.size(48.dp).testTag("dev_toggle_theme"),
              ) {
                Icon(
                  imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                  contentDescription = "Toggle theme",
                )
              }
              IconButton(
                onClick = { viewModel.navigateToPortal(PortalRoute.ENTRY) },
                modifier = Modifier.size(48.dp).testTag("dev_switch_portal_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                  contentDescription = "Switch Portal",
                )
              }
            },
            colors =
              TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
          )
        },
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          if (isWide) {
            Surface(
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
              modifier = Modifier.fillMaxHeight().width(if (sidebarExpanded) 232.dp else 72.dp),
            ) {
              Column(
                modifier = Modifier.fillMaxSize().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                AnimatedVisibility(visible = sidebarExpanded) {
                  Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Text(
                      text = "RELEASE CONSOLE",
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    if (unsavedCount > 0) {
                      StatusBadge("$unsavedCount Unsaved", StatusAmber)
                    }
                  }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                navItems.forEach { (section, label, icon) ->
                  val selected = admin.section == section
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color =
                      if (selected) MaterialTheme.colorScheme.primaryContainer
                      else MaterialTheme.colorScheme.surface,
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { viewModel.setDeveloperSection(section) }
                        .testTag("sidebar_${section.name.lowercase()}"),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                      Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint =
                          if (selected) MaterialTheme.colorScheme.primary
                          else MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                      if (sidebarExpanded) {
                        Text(
                          text = label,
                          style = MaterialTheme.typography.labelLarge,
                          color =
                            if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
                  }
                }
              }
            }
          }

          Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            when (admin.section) {
              DeveloperSection.OVERVIEW -> {
                DeveloperOverviewScreen(
                  uiState = uiState,
                  onUpdateConfig = viewModel::updateGitHubConfig,
                  onTokenChange = viewModel::updateTokenInput,
                  onToggleShowToken = viewModel::toggleShowToken,
                  onSaveToken = viewModel::saveToken,
                  onClearToken = viewModel::clearToken,
                  onTestConnection = viewModel::testGitHubConnection,
                  onQuickPullRegion = { dev, reg ->
                    viewModel.fetchManifestIntoAdmin(dev, reg)
                    viewModel.setDeveloperSection(DeveloperSection.INSPECTOR_SYNC)
                  },
                )
              }
              DeveloperSection.BUILDS_CHAINS -> {
                DeveloperBuildsAndChainsScreen(
                  uiState = uiState,
                  chainValidations = viewModel.validateDeltaChains(),
                  onUpdateBuilder = viewModel::updateBuilder,
                  onStageAndInspect = viewModel::stageBuilderReleasesAndInspect,
                )
              }
              DeveloperSection.DEVICES_REGIONS -> {
                DeveloperDevicesAndRegionsScreen(
                  uiState = uiState,
                  onUpsertDevice = viewModel::upsertDevice,
                  onRemoveDevice = viewModel::removeDevice,
                  onUpsertRegion = viewModel::upsertRegion,
                  onToggleRegionActive = viewModel::toggleRegionActive,
                  onRemoveRegion = viewModel::removeRegion,
                  onPullRegistry = viewModel::pullRegistryFromGitHub,
                  onPushRegistry = viewModel::pushRegistryToGitHub,
                  onUpdateBuilder = viewModel::updateBuilder,
                  onToggleBuilderRegion = viewModel::toggleBuilderRegion,
                  onSelectAllActiveRegions = viewModel::selectAllActiveBuilderRegions,
                  onClearRegions = viewModel::clearBuilderRegions,
                  onUpdateRegionOverride = viewModel::updateRegionOverride,
                  onBulkCloneStage = viewModel::stageBuilderReleasesAndInspect,
                )
              }
              DeveloperSection.CYCLES_CONTROLS -> {
                DeveloperSlabsAndControlsScreen(
                  uiState = uiState,
                  onUpdateBuilder = viewModel::updateBuilder,
                  onApplySlabPreset = viewModel::applySlabPreset,
                  onStageRelease = viewModel::stageBuilderReleasesAndInspect,
                  onPromoteSlab = viewModel::promoteReleaseSlab,
                  onSetReleaseStatus = viewModel::setReleaseStatus,
                  currentUtcIso = viewModel::currentUtcIso,
                )
              }
              DeveloperSection.INSPECTOR_SYNC -> {
                DeveloperInspectorAndSyncScreen(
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

    if (isWide) {
      scaffoldContent()
    } else {
      ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
          ModalDrawerSheet {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
              text = "Developer Portal",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
            Text(
              text = "${config.dataRoot}/ • $unsavedCount unsaved",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            navItems.forEach { (section, label, icon) ->
              NavigationDrawerItem(
                label = { Text(label) },
                icon = { Icon(icon, contentDescription = null) },
                selected = admin.section == section,
                onClick = {
                  viewModel.setDeveloperSection(section)
                  scope.launch { drawerState.close() }
                },
                modifier = Modifier.padding(horizontal = 12.dp).testTag("drawer_${section.name.lowercase()}"),
              )
            }
          }
        },
        content = scaffoldContent,
      )
    }
  }
}
