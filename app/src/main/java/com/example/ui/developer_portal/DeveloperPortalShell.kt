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
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.DeveloperSection
import com.example.ui.OtaForgeUiState
import com.example.ui.OtaForgeViewModel
import com.example.ui.PortalRoute
import com.example.ui.components.OtaForgeBrandMark
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import kotlinx.coroutines.delay

private data class DevNavItem(
  val section: DeveloperSection,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
)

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

  if (!admin.isDeveloperUnlocked) {
    DeveloperLockScreen(
      admin = admin,
      onPinChange = viewModel::updatePinInput,
      onToggleShowPin = viewModel::toggleShowPin,
      onUnlockClick = viewModel::attemptUnlockDeveloperPortal,
      onOpenUserPortal = { viewModel.navigateToPortal(PortalRoute.USER) },
      onBackToSwitcher = { viewModel.navigateToPortal(PortalRoute.ENTRY) },
      snackbarHostState = snackbarHostState,
    )
    return
  }

  LaunchedEffect(admin.isDeveloperUnlocked, admin.autoLockMinutes, admin.lastActivityMillis) {
    while (admin.isDeveloperUnlocked && admin.autoLockMinutes > 0) {
      delay(15_000L)
      viewModel.checkAutoLockTimeout()
    }
  }

  val config = uiState.gitHubConfig
  var sidebarExpanded by remember { mutableStateOf(true) }

  val unsavedCount = admin.stagedManifests.values.count { it.hasUnsavedChanges }
  val isConnected =
    admin.connectionStatus?.ok == true || (config.isValidRepoConfig() && admin.hasSavedToken)

  val navItems =
    listOf(
      DevNavItem(DeveloperSection.SETUP, Icons.Filled.Settings, Icons.Outlined.Settings),
      DevNavItem(DeveloperSection.DEVICES, Icons.Filled.Devices, Icons.Outlined.Devices),
      DevNavItem(DeveloperSection.AUTHORING, Icons.Filled.Build, Icons.Outlined.Build),
      DevNavItem(DeveloperSection.ROLLOUT, Icons.Filled.RocketLaunch, Icons.Outlined.RocketLaunch),
    )

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isWide = maxWidth >= 720.dp

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      topBar = {
        TopAppBar(
          navigationIcon = {
            if (isWide) {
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
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              if (!isWide) {
                OtaForgeBrandMark(size = 34.dp)
              }
              Column {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                      if (config.isValidRepoConfig()) "${config.owner}/${config.repo}"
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
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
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
                Text("Push ($unsavedCount)", style = MaterialTheme.typography.labelMedium)
              }
            }
            IconButton(
              onClick = { viewModel.lockDeveloperPortal("Developer Portal locked manually") },
              modifier = Modifier.size(48.dp).testTag("dev_lock_portal_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = "Lock Developer Portal",
              )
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
            TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.68f),
            ),
        )
      },
      bottomBar = {
        if (!isWide) {
          NavigationBar(
            windowInsets = WindowInsets.navigationBars,
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.74f),
            tonalElevation = 0.dp,
          ) {
            navItems.forEach { item ->
              val selected = admin.section == item.section
              NavigationBarItem(
                selected = selected,
                onClick = { viewModel.setDeveloperSection(item.section) },
                icon = {
                  Icon(
                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = item.section.label,
                  )
                },
                label = {
                  Text(
                    text = item.section.navLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                modifier = Modifier.testTag("bottom_nav_${item.section.name.lowercase()}"),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (isWide) {
          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.64f),
            border =
              BorderStroke(
                width = 1.dp,
                brush =
                  Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.24f), MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                  ),
              ),
            modifier = Modifier.fillMaxHeight().width(if (sidebarExpanded) 232.dp else 72.dp),
          ) {
            Column(
              modifier = Modifier.fillMaxSize().padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              AnimatedVisibility(visible = sidebarExpanded) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  OtaForgeBrandMark(size = 32.dp)
                  Column {
                    Text(
                      text = "OTA Forge",
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    if (unsavedCount > 0) {
                      StatusBadge("$unsavedCount Unsaved", StatusAmber)
                    } else {
                      Text(
                        text = "${config.branch} • ${config.dataRoot}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
              }
              HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
              navItems.forEach { item ->
                val selected = admin.section == item.section
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color =
                    if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f)
                    else Color.Transparent,
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .height(48.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .clickable { viewModel.setDeveloperSection(item.section) }
                      .testTag("sidebar_${item.section.name.lowercase()}"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    Icon(
                      imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                      contentDescription = item.section.label,
                      tint =
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (sidebarExpanded) {
                      Text(
                        text = item.section.label,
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
              Spacer(modifier = Modifier.weight(1f))
              HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { viewModel.lockDeveloperPortal("Developer Portal locked manually") }
                    .testTag("sidebar_lock_portal"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Lock Portal",
                    tint = MaterialTheme.colorScheme.primary,
                  )
                  if (sidebarExpanded) {
                    Text(
                      text = "Lock Portal",
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                  }
                }
              }
            }
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
          when (admin.section) {
            DeveloperSection.SETUP -> {
              DeveloperSetupScreen(
                uiState = uiState,
                onUpdateConfig = viewModel::updateGitHubConfig,
                onTokenChange = viewModel::updateTokenInput,
                onToggleShowToken = viewModel::toggleShowToken,
                onSaveToken = viewModel::saveToken,
                onClearToken = viewModel::clearToken,
                onTestConnection = viewModel::testGitHubConnection,
                onSetAutoLockMinutes = viewModel::setAutoLockTimeout,
                onSetHideDeveloperEntry = viewModel::setHideDeveloperEntry,
                onRotatePin = viewModel::rotateCustomDeveloperPin,
                onResetPin = viewModel::resetCustomPinToDefault,
                onLockPortalNow = {
                  viewModel.lockDeveloperPortal("Developer Portal locked manually")
                },
                onQuickPullRegion = { dev, reg ->
                  viewModel.fetchManifestIntoAdmin(dev, reg)
                  viewModel.setDeveloperSection(DeveloperSection.ROLLOUT)
                },
              )
            }
            DeveloperSection.DEVICES -> {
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
            DeveloperSection.AUTHORING -> {
              DeveloperAuthoringScreen(
                uiState = uiState,
                pathMatrices = viewModel.upgradePathMatrices(),
                chainValidations = viewModel.validateDeltaChains(),
                onUpdateBuilder = viewModel::updateBuilder,
                onToggleBuilderRegion = viewModel::toggleBuilderRegion,
                onCloneRelease = viewModel::cloneReleaseIntoBuilder,
                onProbeRemoteDigest = viewModel::probeRemoteArtifactDigest,
                onProbeLocalFileDigest = viewModel::probeLocalFileDigest,
                onContinueToRollout = { viewModel.setDeveloperSection(DeveloperSection.ROLLOUT) },
                onStageAndOpenRollout = { viewModel.stageBuilderReleasesAndInspect(DeveloperSection.ROLLOUT) },
              )
            }
            DeveloperSection.ROLLOUT -> {
              DeveloperRolloutAndPublishScreen(
                uiState = uiState,
                onUpdateBuilder = viewModel::updateBuilder,
                onApplySlabPreset = viewModel::applySlabPreset,
                onStageRelease = viewModel::stageBuilderReleasesAndInspect,
                onPromoteSlab = viewModel::promoteReleaseSlab,
                onPromoteAllWaves = viewModel::promoteAllStagedSlabsNextWave,
                onSetReleaseStatus = viewModel::setReleaseStatus,
                onToggleKillSwitch = viewModel::toggleGlobalKillSwitch,
                onActivateKillSwitchAllActive = viewModel::activateGlobalKillSwitchAllActive,
                onFetchManifest = viewModel::fetchManifestIntoAdmin,
                onPullAllActiveRegions = viewModel::pullAllActiveRegionsForDevice,
                onSelectActivePath = viewModel::setActiveManifestPath,
                onUpdateJson = viewModel::updateEditableJson,
                onUpdateCommitMessage = viewModel::updateCommitMessage,
                onCommitManifest = viewModel::commitManifest,
                onCommitAll = viewModel::commitAllStagedManifests,
                onRefreshSha = viewModel::refreshShaForManifest,
                onEditRelease = viewModel::loadReleaseIntoBuilder,
                onCloneRelease = viewModel::cloneReleaseIntoBuilder,
                onDeleteRelease = viewModel::removeReleaseFromStaged,
                onUpdateFilters = viewModel::updateFilters,
                onUpdateInspector = viewModel::updateInspector,
                onRunSimulator = viewModel::runSimulator,
                onFetchCommits = viewModel::fetchCommitHistory,
                onInspectCommit = viewModel::inspectManifestAtCommit,
                onClearInspectedSnapshot = viewModel::clearInspectedCommitSnapshot,
                onStageRevertFromSnapshot = viewModel::stageRevertFromInspectedCommit,
                currentUtcIso = viewModel::currentUtcIso,
              )
            }
          }
        }
      }
    }
  }
}
