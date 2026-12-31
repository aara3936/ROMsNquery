package com.example.ui.developer_portal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.diagnostics.DiagnosticClassification
import com.example.data.diagnostics.DiagnosticLogEntry
import com.example.data.diagnostics.DiagnosticSeverity
import com.example.data.diagnostics.RootCauseVerdict
import com.example.data.model.OtaV5Version
import com.example.data.model.PackageType
import com.example.ui.AdminSection
import com.example.ui.DeveloperSection
import com.example.ui.NextOsUiState
import com.example.ui.NextOsViewModel
import com.example.ui.PortalRoute
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.NextOsBrandMark
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusSlate
import com.example.ui.theme.adaptiveSemanticInk
import com.example.ui.i18n.LocalOtaStrings
import com.example.ui.theme.forgeScreenTransition
import com.example.ui.theme.forgeSpring
import com.example.ui.theme.forgeTabTransition
import com.example.ui.user_portal.openExternalUrl
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun AdminSection.icon(): ImageVector =
  when (this) {
    AdminSection.DEVICES -> Icons.Outlined.Devices
    AdminSection.RELEASES -> Icons.Outlined.RocketLaunch
    AdminSection.SYNC_JSON -> Icons.Outlined.Sync
  }

private fun AdminSection.selectedIcon(): ImageVector =
  when (this) {
    AdminSection.DEVICES -> Icons.Filled.Devices
    AdminSection.RELEASES -> Icons.Filled.RocketLaunch
    AdminSection.SYNC_JSON -> Icons.Filled.Sync
  }

private fun AdminSection.testTag(): String =
  when (this) {
    AdminSection.DEVICES -> "ws_nav_profiles"
    AdminSection.RELEASES -> "ws_nav_release_queue"
    AdminSection.SYNC_JSON -> "ws_nav_hub"
  }

/**
 * Dedicated full-width Developer Mode shell with 3 deterministic Admin sections
 * (Devices, Releases, Sync / JSON) driven solely by ViewModel AdminUiState.
 */
@Composable
fun DeveloperPortalShell(
  uiState: NextOsUiState,
  viewModel: NextOsViewModel,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  onOpenGuide: () -> Unit = {},
  snackbarHostState: SnackbarHostState,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val admin = uiState.admin
  val reducedMotion = LocalPrefersReducedMotion.current
  val palette = DevWorkspaceTokens.palette(isDarkTheme)

  AnimatedContent(
    targetState = admin.isDeveloperUnlocked,
    transitionSpec = {
      forgeScreenTransition(forward = targetState, reducedMotion = reducedMotion)
    },
    label = "developer_lock_transition",
  ) { unlocked ->
    if (!unlocked) {
      DeveloperLockScreen(
        admin = admin,
        onPinChange = viewModel::updatePinInput,
        onToggleShowPin = viewModel::toggleShowPin,
        onUnlockClick = viewModel::attemptUnlockDeveloperPortal,
        onCreateInitialPin = viewModel::setInitialDeveloperPin,
        onRecoverWithOwnerPasscode = viewModel::recoverDeveloperAccessWithOwnerPasscode,
        onRecoverAfterDeviceCredential = viewModel::recoverDeveloperAccessAfterDeviceCredential,
        onOpenUserPortal = { viewModel.navigateToPortal(PortalRoute.USER) },
        onBackToSwitcher = { viewModel.navigateToPortal(PortalRoute.ENTRY) },
        snackbarHostState = snackbarHostState,
      )
    } else {
      LaunchedEffect(admin.isDeveloperUnlocked, admin.autoLockMinutes, admin.lastActivityMillis) {
        while (admin.isDeveloperUnlocked && admin.autoLockMinutes > 0) {
          delay(15_000L)
          viewModel.checkAutoLockTimeout()
        }
      }

      val strings = LocalOtaStrings.current
      val config = uiState.gitHubConfig
      var railExpanded by remember { mutableStateOf(true) }
      var showOverflowMenu by remember { mutableStateOf(false) }

      val unsavedCount = admin.stagedManifests.values.count { it.hasUnsavedChanges }
      val pendingBetaCount =
        admin.applications.count { it.status == com.example.data.model.BetaApplicationStatus.PENDING }
      val openTracksCount =
        admin.trackControls.count {
          (it.earlyAccessEnabled && !it.earlyAccessLocked) ||
            (it.closedBetaEnabled && !it.closedBetaLocked)
        }
      val lastCommitLabel =
        admin.commitHistory.firstOrNull()?.shortSha?.takeIf { it.isNotBlank() }
      val isConnected =
        admin.connectionStatus?.ok == true || (config.isValidRepoConfig() && admin.hasSavedToken)
      val diagnosticLogs by viewModel.diagnosticLogs.collectAsStateWithLifecycle()
      val diagnosticClassification by viewModel.diagnosticClassification.collectAsStateWithLifecycle()

      val showLogsPane = admin.showLogsPane
      val activeTab: AdminSection =
        if (showLogsPane) AdminSection.SYNC_JSON else admin.activeAdminTab

      fun tabLabel(tab: AdminSection): String = tab.label

      fun tabBadge(tab: AdminSection): Int? =
        when (tab) {
          AdminSection.DEVICES -> pendingBetaCount.takeIf { it > 0 }
          AdminSection.RELEASES -> unsavedCount.takeIf { it > 0 }
          AdminSection.SYNC_JSON -> diagnosticLogs.size.takeIf { it > 0 }
        }

      val selectTab: (AdminSection) -> Unit = { tab ->
        viewModel.selectAdminSection(tab)
      }

      val openLogs: () -> Unit = { viewModel.setShowLogsPane(true) }
      val openSync: () -> Unit = { viewModel.setDeveloperSection(DeveloperSection.SETUP) }

      val navItems =
        AdminSection.entries.map { tab ->
          DevNavItemSpec(
            key = tab.name,
            label = tabLabel(tab),
            icon = tab.icon(),
            selectedIcon = tab.selectedIcon(),
            selected = activeTab == tab,
            badgeCount = tabBadge(tab),
            testTag = tab.testTag(),
            onClick = { selectTab(tab) },
          )
        }

      val subTabItems: List<DevNavItemSpec> =
        when (activeTab) {
          AdminSection.DEVICES ->
            listOf(
              DevNavItemSpec(
                key = "devices",
                label = strings.devTabDevices,
                icon = Icons.Outlined.Devices,
                selectedIcon = Icons.Filled.Devices,
                selected = !showLogsPane && admin.section == DeveloperSection.DEVICES,
                testTag = "ws_sub_devices",
                onClick = { viewModel.setDeveloperSection(DeveloperSection.DEVICES) },
              ),
              DevNavItemSpec(
                key = "beta",
                label = strings.devTabBeta,
                icon = Icons.Outlined.HealthAndSafety,
                selectedIcon = Icons.Filled.HealthAndSafety,
                selected = !showLogsPane && admin.section == DeveloperSection.HEALTH,
                badgeCount = pendingBetaCount.takeIf { it > 0 },
                testTag = "ws_nav_beta_gate",
                onClick = { viewModel.setDeveloperSection(DeveloperSection.HEALTH) },
              ),
            )
          AdminSection.RELEASES ->
            listOf(
              DevNavItemSpec(
                key = "build",
                label = strings.devSubBuild,
                icon = Icons.Outlined.Build,
                selectedIcon = Icons.Filled.Build,
                selected = !showLogsPane && admin.section == DeveloperSection.AUTHORING,
                testTag = "ws_nav_build",
                onClick = { viewModel.setDeveloperSection(DeveloperSection.AUTHORING) },
              ),
              DevNavItemSpec(
                key = "rollout",
                label = strings.devSubRollout,
                icon = Icons.Outlined.RocketLaunch,
                selectedIcon = Icons.Filled.RocketLaunch,
                selected = !showLogsPane && admin.section == DeveloperSection.ROLLOUT,
                badgeCount = unsavedCount.takeIf { it > 0 },
                testTag = "ws_sub_rollout",
                onClick = { viewModel.setDeveloperSection(DeveloperSection.ROLLOUT) },
              ),
              DevNavItemSpec(
                key = "check",
                label = strings.devTabCheck,
                icon = Icons.Outlined.Search,
                selectedIcon = Icons.Filled.Search,
                selected = !showLogsPane && admin.section == DeveloperSection.QUERIES,
                testTag = "ws_nav_search",
                onClick = { viewModel.setDeveloperSection(DeveloperSection.QUERIES) },
              ),
            )
          AdminSection.SYNC_JSON ->
            listOf(
              DevNavItemSpec(
                key = "sync",
                label = "Sync",
                icon = Icons.Outlined.Sync,
                selectedIcon = Icons.Filled.Sync,
                selected = !showLogsPane && admin.section == DeveloperSection.SETUP,
                testTag = "ws_nav_sync",
                onClick = openSync,
              ),
              DevNavItemSpec(
                key = "logs",
                label = strings.devSubLogs,
                icon = Icons.Outlined.Terminal,
                selectedIcon = Icons.Filled.Terminal,
                selected = showLogsPane,
                badgeCount = diagnosticLogs.size.takeIf { it > 0 },
                testTag = "ws_nav_logs",
                onClick = openLogs,
              ),
              DevNavItemSpec(
                key = "ai",
                label = strings.devSubAi,
                icon = Icons.Outlined.AutoAwesome,
                selectedIcon = Icons.Filled.AutoAwesome,
                selected = !showLogsPane && admin.section == DeveloperSection.ASSISTANT,
                testTag = "ws_nav_ai",
                onClick = { viewModel.setDeveloperSection(DeveloperSection.ASSISTANT) },
              ),
            )
        }

      BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(palette.canvas),
      ) {
        val isWide = maxWidth >= 720.dp

        Scaffold(
          modifier = Modifier.fillMaxSize(),
          containerColor = palette.canvas,
          contentWindowInsets = WindowInsets.safeDrawing,
          snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
          bottomBar = {
            if (!isWide) {
              DevWorkspaceBottomNavBar(
                items = navItems,
                palette = palette,
              )
            }
          },
          topBar = {
            Column(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .background(palette.topBar)
                  .statusBarsPadding(),
            ) {
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                if (isWide) {
                  ForgeIconButton(
                    onClick = { railExpanded = !railExpanded },
                    modifier = Modifier.testTag("dev_collapse_sidebar_button"),
                  ) {
                    Icon(
                      imageVector =
                        if (railExpanded) Icons.Filled.ChevronLeft else Icons.Filled.ChevronRight,
                      contentDescription = "Toggle navigation rail",
                      tint = palette.onSurface,
                    )
                  }
                } else {
                  NextOsBrandMark(size = 32.dp)
                }

                Column(modifier = Modifier.weight(1f)) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Box(
                      modifier =
                        Modifier
                          .size(8.dp)
                          .clip(CircleShape)
                          .background(if (isConnected) StatusEmerald else StatusAmber),
                    )
                    Text(
                      text =
                        if (config.isValidRepoConfig()) "${config.owner}/${config.repo}"
                        else "Developer Workspace",
                      style =
                        MaterialTheme.typography.titleSmall.copy(
                          fontFamily = MonoFontFamily,
                          fontWeight = FontWeight.SemiBold,
                        ),
                      color = palette.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Text(
                    text =
                      buildString {
                        append(OtaV5Version.RELEASE_LABEL)
                        append(" • ")
                        append(tabLabel(activeTab))
                        if (!admin.hasSavedToken) append(" • Read-Only")
                      },
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.onSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }

                if (unsavedCount > 0) {
                  val canPushDirect = admin.hasSavedToken
                  ForgeButton(
                    onClick = {
                      if (canPushDirect) {
                        viewModel.commitAllStagedManifests()
                      } else {
                        val combinedPatch =
                          admin.stagedManifests.values
                            .filter { it.hasUnsavedChanges }
                            .joinToString(separator = "\n\n") { m ->
                              "// ${m.path}\n${m.editableJson}"
                            }
                        val cb =
                          context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cb?.setPrimaryClip(ClipData.newPlainText("OTA Staged Patch", combinedPatch))
                        scope.launch {
                          snackbarHostState.showSnackbar(
                            "Read-Only mode (no token): copied patch JSON for $unsavedCount staged file(s)."
                          )
                        }
                      }
                    },
                    enabled = !admin.isSyncingGitHub,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("topbar_quick_commit"),
                  ) {
                    Icon(
                      imageVector = if (canPushDirect) Icons.Filled.CloudUpload else Icons.Filled.ContentCopy,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                      text = if (canPushDirect) "Push ($unsavedCount)" else "Export ($unsavedCount)",
                      style = MaterialTheme.typography.labelMedium,
                      maxLines = 1,
                      softWrap = false,
                    )
                  }
                }

                if (isWide) {
                  ForgeIconButton(
                    onClick = openLogs,
                    modifier = Modifier.testTag("dev_open_diagnostics_topbar_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Terminal,
                      contentDescription = strings.devSubLogs,
                      tint = if (showLogsPane) palette.accent else palette.onSurface,
                    )
                  }
                  ForgeIconButton(
                    onClick = openSync,
                    modifier = Modifier.testTag("dev_open_setup_topbar_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Sync,
                      contentDescription = strings.devSubSync,
                      tint = if (!showLogsPane && admin.section == DeveloperSection.SETUP) palette.accent else palette.onSurface,
                    )
                  }
                  ForgeIconButton(
                    onClick = onOpenGuide,
                    modifier = Modifier.testTag("dev_open_guide_button"),
                  ) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Filled.MenuBook,
                      contentDescription = strings.devRequiredReading,
                      tint = palette.onSurface,
                    )
                  }
                  ForgeIconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.testTag("dev_toggle_theme"),
                  ) {
                    Icon(
                      imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                      contentDescription = strings.toggleTheme,
                      tint = palette.onSurface,
                    )
                  }
                  ForgeIconButton(
                    onClick = { viewModel.lockDeveloperPortal("Developer Mode locked manually") },
                    modifier = Modifier.testTag("dev_lock_portal_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Lock,
                      contentDescription = strings.devLockMode,
                      tint = palette.onSurface,
                    )
                  }
                  ForgeIconButton(
                    onClick = { viewModel.navigateToPortal(PortalRoute.ENTRY) },
                    modifier = Modifier.testTag("dev_switch_portal_button"),
                  ) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                      contentDescription = strings.switchPortal,
                      tint = palette.onSurface,
                    )
                  }
                } else {
                  Box {
                    ForgeIconButton(
                      onClick = { showOverflowMenu = true },
                      modifier = Modifier.testTag("dev_overflow_menu_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = strings.moreOptions,
                        tint = palette.onSurface,
                      )
                    }
                    DropdownMenu(
                      expanded = showOverflowMenu,
                      onDismissRequest = { showOverflowMenu = false },
                    ) {
                      DropdownMenuItem(
                        text = { Text(strings.devRequiredReading) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null) },
                        onClick = {
                          showOverflowMenu = false
                          onOpenGuide()
                        },
                      )
                      DropdownMenuItem(
                        text = { Text(strings.toggleTheme) },
                        leadingIcon = {
                          Icon(
                            if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = null,
                          )
                        },
                        onClick = {
                          showOverflowMenu = false
                          onToggleTheme()
                        },
                      )
                      DropdownMenuItem(
                        text = { Text(strings.devSubLogs) },
                        leadingIcon = { Icon(Icons.Filled.Terminal, contentDescription = null) },
                        onClick = {
                          showOverflowMenu = false
                          openLogs()
                        },
                      )
                      DropdownMenuItem(
                        text = { Text(strings.devSubSync) },
                        leadingIcon = { Icon(Icons.Filled.Sync, contentDescription = null) },
                        onClick = {
                          showOverflowMenu = false
                          openSync()
                        },
                      )
                      HorizontalDivider()
                      DropdownMenuItem(
                        text = { Text(strings.devLockMode) },
                        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                        onClick = {
                          showOverflowMenu = false
                          viewModel.lockDeveloperPortal("Developer Mode locked manually")
                        },
                      )
                      DropdownMenuItem(
                        text = { Text(strings.switchPortal) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null) },
                        onClick = {
                          showOverflowMenu = false
                          viewModel.navigateToPortal(PortalRoute.ENTRY)
                        },
                      )
                    }
                  }
                }
              }

              // Compact segmented sub-tabs only for grouped tabs (Releases & Hub)
              if (subTabItems.isNotEmpty()) {
                HorizontalDivider(color = palette.hairline)
                DevWorkspaceSubTabBar(
                  items = subTabItems,
                  palette = palette,
                )
              }

              // Show KPI status strip on wide screens or inside Releases & Hub to preserve vertical room on phones
              if (isWide || activeTab == AdminSection.RELEASES || activeTab == AdminSection.SYNC_JSON) {
                HorizontalDivider(color = palette.hairline)
                DevWorkspaceStatusStrip(
                  palette = palette,
                  devicesCount = admin.devices.size,
                  openTracksCount = openTracksCount,
                  pendingBetaCount = pendingBetaCount,
                  unsavedManifestsCount = unsavedCount,
                  hasSavedToken = admin.hasSavedToken,
                  isConnected = isConnected,
                  lastCommitLabel = lastCommitLabel,
                )
              }
              HorizontalDivider(color = palette.hairline)
            }
          },
        ) { innerPadding ->
          Row(
            modifier =
              Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(palette.canvas),
          ) {
            // Fixed Left Navigation Rail on wide displays
            if (isWide) {
              val railWidth by
                animateDpAsState(
                  targetValue =
                    if (railExpanded) DevWorkspaceTokens.RailExpandedWidth
                    else DevWorkspaceTokens.RailCollapsedWidth,
                  animationSpec = forgeSpring(reducedMotion = reducedMotion),
                  label = "ws_rail_width",
                )
              Row(modifier = Modifier.fillMaxHeight()) {
                Column(
                  modifier =
                    Modifier
                      .width(railWidth)
                      .fillMaxHeight()
                      .background(palette.rail)
                      .verticalScroll(rememberScrollState())
                      .padding(10.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  if (railExpanded) {
                    Row(
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      NextOsBrandMark(size = 30.dp)
                      Column {
                        Text(
                          text = "DEV WORKSPACE",
                          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                          color = palette.onSurface,
                          maxLines = 1,
                        )
                        Text(
                          text = "${OtaV5Version.RELEASE_LABEL} • ${config.branch}",
                          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                          color = palette.onSurfaceMuted,
                          maxLines = 1,
                        )
                      }
                    }
                    HorizontalDivider(
                      color = palette.hairline,
                      modifier = Modifier.padding(vertical = 6.dp),
                    )
                    Text(
                      text = "SECTIONS",
                      style = MaterialTheme.typography.labelSmall,
                      color = palette.onSurfaceMuted,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                  }

                  navItems.forEach { item ->
                    DevWorkspaceRailItem(
                      label = item.label,
                      icon = if (item.selected) item.selectedIcon else item.icon,
                      selected = item.selected,
                      expanded = railExpanded,
                      palette = palette,
                      badgeCount = item.badgeCount,
                      onClick = item.onClick,
                      testTag = item.testTag,
                    )
                  }

                  Spacer(modifier = Modifier.weight(1f))
                  HorizontalDivider(
                    color = palette.hairline,
                    modifier = Modifier.padding(vertical = 8.dp),
                  )
                  DevWorkspaceRailItem(
                    label = strings.devRequiredReading,
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    selected = false,
                    expanded = railExpanded,
                    palette = palette,
                    onClick = onOpenGuide,
                    testTag = "sidebar_required_reading",
                  )
                  DevWorkspaceRailItem(
                    label = strings.devLockMode,
                    icon = Icons.Filled.Lock,
                    selected = false,
                    expanded = railExpanded,
                    palette = palette,
                    onClick = { viewModel.lockDeveloperPortal("Developer Mode locked manually") },
                    testTag = "sidebar_lock_portal",
                  )
                }
                Box(
                  modifier =
                    Modifier
                      .width(1.dp)
                      .fillMaxHeight()
                      .background(palette.hairline),
                )
              }
            }

            // Full-width active workspace pane (zero legacy card wrappers)
            Box(
              modifier =
                Modifier
                  .weight(1f)
                  .fillMaxHeight()
                  .then(if (isWide) Modifier.navigationBarsPadding() else Modifier),
            ) {
              val contentKey = if (showLogsPane) "LOGS" else admin.section.name
              AnimatedContent(
                targetState = contentKey,
                transitionSpec = {
                  forgeTabTransition(forward = true, reducedMotion = reducedMotion)
                },
                label = "ws_content_transition",
              ) { key ->
                if (key == "LOGS") {
                  EmbeddedWorkspaceLogsPane(
                    palette = palette,
                    classification = diagnosticClassification,
                    logs = diagnosticLogs,
                    onBuildReport = viewModel::buildDiagnosticReport,
                    onClearLogs = viewModel::clearDiagnostics,
                    onMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                  )
                } else {
                  val section =
                    DeveloperSection.entries.firstOrNull { it.name == key } ?: DeveloperSection.DEVICES
                  val livePreview =
                    remember(admin.builder, admin.inspector, admin.stagedManifests) {
                      viewModel.computeBuilderLivePreview()
                    }
                  when (section) {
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
                          viewModel.lockDeveloperPortal("Developer Mode locked manually")
                        },
                        onSaveReadOnlyToken = viewModel::saveReadOnlyFeedToken,
                        onCheckSelfUpdate = viewModel::checkSelfAppUpdate,
                        onOpenExternalUrl = { url ->
                          openExternalUrl(context, url) { err ->
                            scope.launch { snackbarHostState.showSnackbar(err) }
                          }
                        },
                        onExportShareJson = viewModel::exportShareConfigJson,
                        onExportShareLink = viewModel::exportShareConfigDeepLink,
                        onImportShareConfig = viewModel::importShareConfig,
                        onCopied = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        onNavigateSection = viewModel::setDeveloperSection,
                        onAiApiKeyChange = viewModel::updateAiApiKeyInput,
                        onAiBaseUrlChange = viewModel::updateAiBaseUrlInput,
                        onToggleShowAiApiKey = viewModel::toggleShowAiApiKey,
                        onSaveAndTestAiApiKey = viewModel::saveAndTestAiApiKey,
                        onClearAiApiKey = viewModel::clearAiApiKey,
                        diagnosticClassification = diagnosticClassification,
                        diagnosticLogCount = diagnosticLogs.size,
                        onOpenDiagnostics = openLogs,
                        onBuildDiagnosticReport = viewModel::buildDiagnosticReport,
                        onBuildDiagnosticBundle = viewModel::buildRedactedDiagnosticBundle,
                        onClearDiagnostics = viewModel::clearDiagnostics,
                        manifestSyncCard = {
                          SyncAndJsonSectionCard(
                            stagedManifests = admin.stagedManifests.values.toList(),
                            activeManifestPath = admin.activeManifestPath,
                            hasSavedToken = admin.hasSavedToken,
                            isSyncing = admin.isSyncingGitHub,
                            onSelectActivePath = viewModel::setActiveManifestPath,
                            onUpdateJson = viewModel::updateEditableJson,
                            onUpdateCommitMessage = viewModel::updateCommitMessage,
                            onFormatJson = viewModel::formatStagedJson,
                            onDiscardJson = viewModel::discardStagedJsonChanges,
                            onRefreshSha = viewModel::refreshShaForManifest,
                            onCommitManifest = viewModel::commitManifest,
                          )
                        },
                      )
                    }
                    DeveloperSection.DEVICES -> {
                      DeveloperDevicesAndRegionsScreen(
                        uiState = uiState,
                        onUpsertDevice = viewModel::upsertDevice,
                        onRemoveDevice = viewModel::removeDevice,
                        onPermanentlyDeleteDevice = viewModel::permanentlyDeleteDevice,
                        onPermanentlyDeleteManifest = viewModel::permanentlyDeleteManifest,
                        onRestoreTombstone = viewModel::restoreTombstone,
                        onUpsertRegion = viewModel::upsertRegion,
                        onToggleRegionActive = viewModel::toggleRegionActive,
                        onRemoveRegion = viewModel::removeRegion,
                        onPullRegistry = viewModel::pullRegistryFromGitHub,
                        onPushRegistry = viewModel::pushRegistryToGitHub,
                        onSelectBuilderDevice = viewModel::selectBuilderDevice,
                        onUpdateBuilder = viewModel::updateBuilder,
                        onToggleBuilderRegion = viewModel::toggleBuilderRegion,
                        onSelectAllActiveRegions = viewModel::selectAllActiveBuilderRegions,
                        onClearRegions = viewModel::clearBuilderRegions,
                        onUpdateRegionOverride = viewModel::updateRegionOverride,
                        onBulkCloneStage = viewModel::stageBuilderReleasesAndInspect,
                        onScanRepoTree = viewModel::scanRepositoryTree,
                        onSyncUnlistedDevices = viewModel::syncUnlistedDevicesFromScan,
                        onPullDiscoveredDevice = viewModel::pullDiscoveredManifestsForDevice,
                        onNavigateSection = viewModel::setDeveloperSection,
                      )
                    }
                    DeveloperSection.AUTHORING -> {
                      DeveloperAuthoringScreen(
                        uiState = uiState,
                        pathMatrices = viewModel.upgradePathMatrices(),
                        chainValidations = viewModel.validateDeltaChains(),
                        onSelectBuilderDevice = viewModel::selectBuilderDevice,
                        onUpdateBuilder = viewModel::updateBuilder,
                        onToggleBuilderRegion = viewModel::toggleBuilderRegion,
                        onCloneRelease = viewModel::cloneReleaseIntoBuilder,
                        onProbeRemoteDigest = viewModel::probeRemoteArtifactDigest,
                        onCancelRemoteDigestProbe = viewModel::cancelRemoteDigestProbe,
                        onProbeLocalFileDigest = viewModel::probeLocalFileDigest,
                        onLoadGitHubReleases = viewModel::loadGitHubReleases,
                        onSelectReleaseTag = viewModel::selectGitHubReleaseTag,
                        onCreateGitHubRelease = viewModel::createGitHubRelease,
                        onUploadReleaseAsset = viewModel::uploadFileToGitHubRelease,
                        livePreviewResolution = livePreview,
                        currentUtcIso = viewModel::currentUtcIso,
                        onSaveLocalDraft = { viewModel.stageBuilderReleasesAndInspect(DeveloperSection.AUTHORING) },
                        onContinueToRollout = { viewModel.setDeveloperSection(DeveloperSection.ROLLOUT) },
                        onStageAndOpenRollout = { viewModel.stageBuilderReleasesAndInspect(DeveloperSection.ROLLOUT) },
                        onReleaseAndCommitNow = { viewModel.releaseAndCommitFromBuilder() },
                        onAddFullRomFallback = { dev, reg ->
                          viewModel.updateBuilder { curr ->
                            curr.copy(
                              device = dev.trim().lowercase(),
                              selectedRegions = setOf(reg.trim().lowercase()),
                              packageType = PackageType.FULL,
                              fromIncremental = "*",
                            )
                          }
                          viewModel.setDeveloperSection(DeveloperSection.AUTHORING)
                          scope.launch {
                            snackbarHostState.showSnackbar(
                              "Prefilled Full ROM (*) fallback for ${dev.uppercase()} / ${reg.uppercase()}"
                            )
                          }
                        },
                        onNavigateSection = viewModel::setDeveloperSection,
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
                        onQuickPullRegion = { dev, reg -> viewModel.fetchManifestIntoAdmin(dev, reg) },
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
                        onFormatStagedJson = viewModel::formatStagedJson,
                        onDiscardStagedJson = viewModel::discardStagedJsonChanges,
                        onHaltBuildAllRegions = viewModel::haltBuildAcrossAllRegions,
                        onSaveTelemetrySettings = viewModel::saveTelemetrySettings,
                        onUpdateTrackControl = viewModel::updateTrackControl,
                        livePreviewResolution = livePreview,
                        currentUtcIso = viewModel::currentUtcIso,
                        onNavigateSection = viewModel::setDeveloperSection,
                      )
                    }
                    DeveloperSection.QUERIES -> {
                      DeveloperUpdateQueriesScreen(
                        uiState = uiState,
                        onUpdateQueryFilter = viewModel::updateQueryFilter,
                        onEditRelease = viewModel::loadReleaseIntoBuilder,
                        onCloneRelease = viewModel::cloneReleaseIntoBuilder,
                        onSetReleaseStatus = viewModel::setReleaseStatus,
                        onPromoteSlab = viewModel::promoteReleaseSlab,
                        onToggleStop = viewModel::toggleGlobalKillSwitch,
                        onLogActivity = viewModel::logAdminActivity,
                        onRunPhoneTestDiagnostics = viewModel::runAdminPhoneTestDiagnostics,
                        onOpenDiagnostics = openLogs,
                        onNavigateSection = viewModel::setDeveloperSection,
                        onMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                      )
                    }
                    DeveloperSection.HEALTH -> {
                      DeveloperAdminHealthScreen(
                        uiState = uiState,
                        isStaleFallbackActive = viewModel.isStaleFallbackActiveForCurrentFeed(),
                        onRunBulkAction = { action -> viewModel.runBulkAdminAction(action) },
                        onCaptureSnapshot = viewModel::captureLocalSnapshot,
                        onRestoreSnapshot = viewModel::restoreLocalSnapshot,
                        onClearActivityLog = viewModel::clearActivityLog,
                        onEditRelease = viewModel::loadReleaseIntoBuilder,
                        onInspectDevice = { devCode ->
                          viewModel.updateQueryFilter { it.copy(deviceFilter = devCode) }
                          viewModel.setDeveloperSection(DeveloperSection.QUERIES)
                        },
                        onReviewApplication = viewModel::reviewBetaApplication,
                        onDeleteApplication = viewModel::deleteBetaApplication,
                        onUpdateBetaFormSchema = viewModel::updateBetaFormSchema,
                        onSyncApplications = viewModel::syncApplicationsWithGitHub,
                        onUpdateTrackControl = viewModel::updateTrackControl,
                        onAddAllowlistEntry = viewModel::addClosedBetaAllowlistEntry,
                        onRemoveAllowlistEntry = viewModel::removeClosedBetaAllowlistEntry,
                        onNavigateSection = viewModel::setDeveloperSection,
                      )
                    }
                    DeveloperSection.ASSISTANT -> {
                      DeveloperAiAssistantScreen(
                        uiState = uiState,
                        onApiKeyChange = viewModel::updateAiApiKeyInput,
                        onApiBaseUrlChange = viewModel::updateAiBaseUrlInput,
                        onToggleShowApiKey = viewModel::toggleShowAiApiKey,
                        onSelectModel = viewModel::selectAiModel,
                        onSelectModelMode = viewModel::setAiModelSelectionMode,
                        onSaveAndTestKey = viewModel::saveAndTestAiApiKey,
                        onClearKey = viewModel::clearAiApiKey,
                        onSendMessage = viewModel::sendAiMessage,
                        onRefreshAudit = viewModel::refreshAiAudit,
                        onConfirmAction = viewModel::confirmPendingAiAction,
                        onCancelAction = viewModel::cancelPendingAiAction,
                        onAddMemory = viewModel::addAiMemory,
                        onDeleteMemory = viewModel::deleteAiMemory,
                        onClearChat = viewModel::clearAiChatHistory,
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmbeddedWorkspaceLogsPane(
  palette: DevWorkspacePalette,
  classification: DiagnosticClassification?,
  logs: List<DiagnosticLogEntry>,
  onBuildReport: () -> String,
  onClearLogs: () -> Unit,
  onMessage: (String) -> Unit,
) {
  val context = LocalContext.current
  val verdict = classification?.verdict ?: RootCauseVerdict.UNKNOWN
  val verdictColor =
    when (verdict) {
      RootCauseVerdict.HEALTHY -> StatusEmerald
      RootCauseVerdict.APP_ISSUE -> StatusAmber
      RootCauseVerdict.GITHUB_ISSUE, RootCauseVerdict.BOTH -> StatusCoral
      RootCauseVerdict.UNKNOWN -> StatusSlate
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("workspace_logs_pane"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item(key = "ws_logs_header") {
      DevWorkspaceSurfacePanel(palette = palette) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Text(
                text = "Logs & Root Cause",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = palette.onSurface,
              )
              Text(
                text = "Tokens, PATs, and private keys are masked automatically before display or export.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.onSurfaceMuted,
              )
            }
            val isDark = MaterialTheme.colorScheme.background.red < 0.2f
            val emeraldInk = adaptiveSemanticInk(StatusEmerald, isDark)
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Security,
                contentDescription = null,
                tint = emeraldInk,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = "Masked",
                style = MaterialTheme.typography.labelSmall,
                color = emeraldInk,
              )
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeButton(
              onClick = {
                val report = onBuildReport()
                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cb?.setPrimaryClip(ClipData.newPlainText("Diagnostic Report", report))
                onMessage("Diagnostic report copied (secrets masked).")
              },
              modifier = Modifier.testTag("ws_logs_copy_button"),
            ) {
              Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Copy Report", maxLines = 1, softWrap = false)
            }
            ForgeOutlinedButton(
              onClick = {
                val report = onBuildReport()
                val sendIntent =
                  Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "NextOS Diagnostic Report")
                    putExtra(Intent.EXTRA_TEXT, report)
                  }
                context.startActivity(Intent.createChooser(sendIntent, "Export Diagnostic Report"))
              },
              modifier = Modifier.testTag("ws_logs_export_button"),
            ) {
              Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Export", maxLines = 1, softWrap = false)
            }
            ForgeOutlinedButton(
              onClick = {
                onClearLogs()
                onMessage("Diagnostic logs cleared.")
              },
              modifier = Modifier.testTag("ws_logs_clear_button"),
            ) {
              Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Clear", maxLines = 1, softWrap = false)
            }
          }
        }
      }
    }

    item(key = "ws_logs_verdict") {
      DevWorkspaceSurfacePanel(palette = palette) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          val isDarkLog = MaterialTheme.colorScheme.background.red < 0.2f
          val verdictInk = adaptiveSemanticInk(verdictColor, isDarkLog)
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Root-Cause Verdict",
              style = MaterialTheme.typography.labelLarge,
              color = palette.onSurfaceMuted,
            )
            Surface(
              shape = DevWorkspaceTokens.BadgeCorner,
              color = verdictColor.copy(alpha = 0.16f),
              border = BorderStroke(1.dp, verdictInk.copy(alpha = 0.45f)),
            ) {
              Text(
                text = verdict.name,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = verdictInk,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
          Text(
            text = classification?.verdict?.displayTitle ?: "Waiting for check telemetry",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = palette.onSurface,
          )
          Text(
            text =
              classification?.summaryEn
                ?: "Run a feed pull, sync test, or phone update check to capture ETag headers, HTTP status, and masked root-cause diagnostics.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.onSurfaceMuted,
          )
          classification?.reasons?.take(4)?.forEach { reason ->
            Text(
              text = "• $reason",
              style = MaterialTheme.typography.labelSmall,
              color = palette.onSurface,
            )
          }
        }
      }
    }

    if (logs.isEmpty()) {
      item(key = "ws_logs_empty") {
        DevWorkspaceSurfacePanel(palette = palette) {
          Text(
            text = "No masked log entries recorded in this session yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.onSurfaceMuted,
          )
        }
      }
    } else {
      items(items = logs, key = { it.id }) { entry ->
        val isDarkEntry = MaterialTheme.colorScheme.background.red < 0.2f
        val sevColor =
          when (entry.severity) {
            DiagnosticSeverity.ERROR -> adaptiveSemanticInk(StatusCoral, isDarkEntry)
            DiagnosticSeverity.WARN -> adaptiveSemanticInk(StatusAmber, isDarkEntry)
            DiagnosticSeverity.OK -> adaptiveSemanticInk(StatusEmerald, isDarkEntry)
            DiagnosticSeverity.INFO -> palette.accent
          }
        DevWorkspaceSurfacePanel(palette = palette) {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "${entry.step} • ${entry.severity.label}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = sevColor,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              entry.responseCode?.let { code ->
                Text(
                  text = if (entry.fromEtagCache304) "HTTP $code (304)" else "HTTP $code",
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                  color = palette.onSurfaceMuted,
                )
              }
            }
            if (entry.failureReason.isNotBlank()) {
              SelectionContainer {
                Text(
                  text = entry.failureReason,
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                  color = adaptiveSemanticInk(StatusCoral, isDarkEntry),
                )
              }
            }
            if (entry.snippet.isNotBlank()) {
              SelectionContainer {
                Text(
                  text = entry.snippet,
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                  color = palette.onSurface,
                )
              }
            }
            val metaLine =
              listOfNotNull(
                entry.timestampUtc.takeIf { it.isNotBlank() },
                entry.rateLimitInfo.takeIf { it.isNotBlank() },
                entry.durationMs?.let { "${it}ms" },
              ).joinToString(" • ")
            if (metaLine.isNotBlank()) {
              Text(
                text = metaLine,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = palette.onSurfaceMuted,
              )
            }
          }
        }
      }
    }
  }
}
