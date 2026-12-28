package com.example.ui.developer_portal

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.example.data.model.PackageType
import com.example.ui.DeveloperSection
import com.example.ui.OtaForgeUiState
import com.example.ui.OtaForgeViewModel
import com.example.ui.PortalRoute
import com.example.ui.components.FloatingGlassBarSurface
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.OtaForgeBrandMark
import com.example.ui.components.StatusBadge
import com.example.ui.components.glowyInteractive
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.forgeCollapseExit
import com.example.ui.theme.forgeExpandEnter
import com.example.ui.theme.forgeScreenTransition
import com.example.ui.theme.forgeSnappySpring
import com.example.ui.theme.forgeSpring
import com.example.ui.theme.forgeTabTransition
import com.example.ui.user_portal.openExternalUrl
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class DevNavItem(
  val section: DeveloperSection,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
)

@Composable
fun DeveloperPortalShell(
  uiState: OtaForgeUiState,
  viewModel: OtaForgeViewModel,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  onOpenGuide: () -> Unit = {},
  snackbarHostState: SnackbarHostState,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val admin = uiState.admin
  val reducedMotion = LocalPrefersReducedMotion.current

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

      val config = uiState.gitHubConfig
      var sidebarExpanded by remember { mutableStateOf(true) }

      val unsavedCount = admin.stagedManifests.values.count { it.hasUnsavedChanges }
      val isConnected =
        admin.connectionStatus?.ok == true || (config.isValidRepoConfig() && admin.hasSavedToken)

      val navItems =
        listOf(
          DevNavItem(DeveloperSection.DEVICES, Icons.Filled.Devices, Icons.Outlined.Devices),
          DevNavItem(DeveloperSection.HEALTH, Icons.Filled.HealthAndSafety, Icons.Outlined.HealthAndSafety),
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
            FloatingGlassBarSurface(
              shape = ForgeShapeTokens.Medium,
              glowColor = MaterialTheme.colorScheme.primary,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .windowInsetsPadding(WindowInsets.statusBars)
                  .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                if (isWide) {
                  ForgeIconButton(
                    onClick = { sidebarExpanded = !sidebarExpanded },
                    modifier = Modifier.testTag("dev_collapse_sidebar_button"),
                  ) {
                    Icon(
                      imageVector =
                        if (sidebarExpanded) Icons.Filled.ChevronLeft else Icons.Filled.ChevronRight,
                      contentDescription = "Toggle Sidebar",
                    )
                  }
                } else {
                  OtaForgeBrandMark(size = 34.dp)
                }

                Column(modifier = Modifier.weight(1f).padding(start = 2.dp)) {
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
                      style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
                      color = MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Text(
                    text = "Developer • ${admin.section.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    )
                  }
                }

                ForgeIconButton(
                  onClick = viewModel::openDiagnostics,
                  modifier = Modifier.testTag("dev_open_diagnostics_topbar_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.BugReport,
                    contentDescription = "Open Live Logs & Root Cause",
                  )
                }
                ForgeIconButton(
                  onClick = { viewModel.setDeveloperSection(DeveloperSection.SETUP) },
                  modifier = Modifier.testTag("dev_open_setup_topbar_button"),
                ) {
                  Icon(
                    imageVector =
                      if (admin.section == DeveloperSection.SETUP) Icons.Filled.Settings
                      else Icons.Outlined.Settings,
                    contentDescription = "Open Setup & Repository Settings",
                    tint =
                      if (admin.section == DeveloperSection.SETUP) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.onSurface,
                  )
                }
                ForgeIconButton(
                  onClick = onOpenGuide,
                  modifier = Modifier.testTag("dev_open_guide_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = "Open Developer Guide",
                  )
                }
                ForgeIconButton(
                  onClick = { viewModel.lockDeveloperPortal("Developer Mode locked manually") },
                  modifier = Modifier.testTag("dev_lock_portal_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Lock Developer Mode",
                  )
                }
                ForgeIconButton(
                  onClick = onToggleTheme,
                  modifier = Modifier.testTag("dev_toggle_theme"),
                ) {
                  Icon(
                    imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                    contentDescription = "Toggle theme",
                  )
                }
                ForgeIconButton(
                  onClick = { viewModel.navigateToPortal(PortalRoute.ENTRY) },
                  modifier = Modifier.testTag("dev_switch_portal_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = "Switch Portal",
                  )
                }
              }
            }
          },
          bottomBar = {
            if (!isWide) {
              FloatingGlassBarSurface(
                shape = ForgeShapeTokens.Medium,
                glowColor = MaterialTheme.colorScheme.primary,
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
              ) {
                Row(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .padding(horizontal = 8.dp, vertical = 6.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  navItems.forEach { item ->
                    val selected = admin.section == item.section
                    val pillBg by
                      animateColorAsState(
                        targetValue =
                          if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                          else Color.Transparent,
                        animationSpec = forgeSnappySpring(reducedMotion),
                        label = "bottom_nav_bg_${item.section.name}",
                      )
                    val interaction = remember { MutableInteractionSource() }
                    Surface(
                      shape = ForgeShapeTokens.Small,
                      color = pillBg,
                      border =
                        if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.48f))
                        else null,
                      modifier =
                        Modifier
                          .weight(1f)
                          .height(56.dp)
                          .glowyInteractive(
                            interactionSource = interaction,
                            shape = ForgeShapeTokens.Small,
                            cornerRadius = ForgeCornerRadius.Small,
                            glowColor = MaterialTheme.colorScheme.primary,
                            isSelected = selected,
                          )
                          .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = { viewModel.setDeveloperSection(item.section) },
                          )
                          .testTag("bottom_nav_${item.section.name.lowercase()}"),
                    ) {
                      Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                      ) {
                        val iconScale by
                          androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (selected && !reducedMotion) 1.12f else 1f,
                            animationSpec = forgeSpring(reducedMotion = reducedMotion),
                            label = "bottom_nav_icon_scale_${item.section.name}",
                          )
                        Icon(
                          imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                          contentDescription = item.section.label,
                          tint =
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                          modifier =
                            Modifier
                              .size(20.dp)
                              .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                              },
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                          text = item.section.navLabel,
                          style =
                            MaterialTheme.typography.labelSmall.copy(
                              fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                          color =
                            if (selected) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 1,
                          softWrap = false,
                        )
                      }
                    }
                  }
                }
              }
            }
          },
        ) { innerPadding ->
          Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (isWide) {
              val sidebarWidth by
                animateDpAsState(
                  targetValue = if (sidebarExpanded) 240.dp else 76.dp,
                  animationSpec = forgeSpring(reducedMotion = reducedMotion),
                  label = "dev_sidebar_width",
                )
              FloatingGlassBarSurface(
                shape = ForgeShapeTokens.Medium,
                glowColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxHeight().padding(start = 12.dp, bottom = 12.dp).width(sidebarWidth),
              ) {
                Column(
                  modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  AnimatedVisibility(
                    visible = sidebarExpanded,
                    enter = forgeExpandEnter(reducedMotion),
                    exit = forgeCollapseExit(reducedMotion),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      OtaForgeBrandMark(size = 32.dp)
                      Column {
                        Text(
                          text = "Developer Mode",
                          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                          color = MaterialTheme.colorScheme.onSurface,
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
                  HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                  navItems.forEach { item ->
                    val selected = admin.section == item.section
                    val itemBg by
                      animateColorAsState(
                        targetValue =
                          if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                          else Color.Transparent,
                        animationSpec = forgeSnappySpring(reducedMotion),
                        label = "sidebar_bg_${item.section.name}",
                      )
                    val navInteraction = remember { MutableInteractionSource() }
                    Surface(
                      shape = ForgeShapeTokens.Small,
                      color = itemBg,
                      border =
                        if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.48f))
                        else null,
                      modifier =
                        Modifier
                          .fillMaxWidth()
                          .height(48.dp)
                          .glowyInteractive(
                            interactionSource = navInteraction,
                            shape = ForgeShapeTokens.Small,
                            cornerRadius = ForgeCornerRadius.Small,
                            glowColor = MaterialTheme.colorScheme.primary,
                            isSelected = selected,
                          )
                          .clickable(
                            interactionSource = navInteraction,
                            indication = null,
                            onClick = { viewModel.setDeveloperSection(item.section) },
                          )
                          .testTag("sidebar_${item.section.name.lowercase()}"),
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                      ) {
                        if (selected) {
                          Box(
                            modifier =
                              Modifier
                                .width(3.dp)
                                .height(20.dp)
                                .clip(ForgeShapeTokens.ExtraSmall)
                                .background(MaterialTheme.colorScheme.primary),
                          )
                        }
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
                              if (selected) MaterialTheme.colorScheme.primary
                              else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                      }
                    }
                  }
                  Spacer(modifier = Modifier.weight(1f))
                  HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                  val lockInteraction = remember { MutableInteractionSource() }
                  Surface(
                    shape = ForgeShapeTokens.Small,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .glowyInteractive(
                          interactionSource = lockInteraction,
                          shape = ForgeShapeTokens.Small,
                          cornerRadius = ForgeCornerRadius.Small,
                          glowColor = MaterialTheme.colorScheme.primary,
                        )
                        .clickable(
                          interactionSource = lockInteraction,
                          indication = null,
                          onClick = { viewModel.lockDeveloperPortal("Developer Mode locked manually") },
                        )
                        .testTag("sidebar_lock_portal"),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Lock Developer Mode",
                        tint = MaterialTheme.colorScheme.primary,
                      )
                      if (sidebarExpanded) {
                        Text(
                          text = "Lock Mode",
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
              AnimatedContent(
                targetState = admin.section,
                transitionSpec = {
                  val forward = targetState.ordinal >= initialState.ordinal
                  forgeTabTransition(forward = forward, reducedMotion = reducedMotion)
                },
                label = "developer_section_transition",
              ) { section ->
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
                      diagnosticClassification = viewModel.diagnosticClassification.collectAsStateWithLifecycle().value,
                      diagnosticLogCount = viewModel.diagnosticLogs.collectAsStateWithLifecycle().value.size,
                      onOpenDiagnostics = viewModel::openDiagnostics,
                      onBuildDiagnosticReport = viewModel::buildDiagnosticReport,
                      onBuildDiagnosticBundle = viewModel::buildRedactedDiagnosticBundle,
                      onClearDiagnostics = viewModel::clearDiagnostics,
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
                      onOpenDiagnostics = viewModel::openDiagnostics,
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
                      onImportApplicationRequest = viewModel::importBetaApplicationRequest,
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
