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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.ui.DeveloperSection
import com.example.ui.OtaForgeViewModel
import com.example.ui.PortalRoute
import com.example.ui.developer_portal.DeveloperPortalShell
import com.example.ui.entry.PortalEntryScreen
import com.example.ui.theme.OtaForgeTheme
import com.example.ui.user_portal.UserPortalScreen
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

  BackHandler(enabled = uiState.portalRoute != PortalRoute.ENTRY) {
    if (uiState.portalRoute == PortalRoute.DEVELOPER &&
        uiState.admin.section != DeveloperSection.OVERVIEW) {
      viewModel.setDeveloperSection(DeveloperSection.OVERVIEW)
    } else {
      viewModel.navigateToPortal(PortalRoute.ENTRY)
    }
  }

  val bgBrush =
    Brush.verticalGradient(
      colors =
        listOf(
          MaterialTheme.colorScheme.background,
          MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f),
          MaterialTheme.colorScheme.background,
        )
    )

  Box(modifier = Modifier.fillMaxSize().background(bgBrush)) {
    when (uiState.portalRoute) {
      PortalRoute.ENTRY -> {
        Scaffold(
          modifier = Modifier.fillMaxSize(),
          contentWindowInsets = WindowInsets.safeDrawing,
          containerColor = androidx.compose.ui.graphics.Color.Transparent,
          snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        ) { innerPadding ->
          PortalEntryScreen(
            config = uiState.gitHubConfig,
            deviceCount = uiState.admin.devices.size,
            regionCount = uiState.admin.regions.size,
            isDarkTheme = isDarkTheme,
            onToggleTheme = onToggleTheme,
            onSelectPortal = viewModel::navigateToPortal,
            modifier = Modifier.padding(innerPadding),
          )
        }
      }

      PortalRoute.USER -> {
        Scaffold(
          modifier = Modifier.fillMaxSize(),
          contentWindowInsets = WindowInsets.safeDrawing,
          containerColor = androidx.compose.ui.graphics.Color.Transparent,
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
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                      )
                    }
                  }
                  Column {
                    Text(
                      text = "System Update",
                      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                      text = "/user • Consumer OTA Portal",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              },
              actions = {
                IconButton(
                  onClick = onToggleTheme,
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
              },
              colors =
                TopAppBarDefaults.topAppBarColors(
                  containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                ),
            )
          },
        ) { innerPadding ->
          UserPortalScreen(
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
            modifier = Modifier.padding(innerPadding),
          )
        }
      }

      PortalRoute.DEVELOPER -> {
        DeveloperPortalShell(
          uiState = uiState,
          viewModel = viewModel,
          isDarkTheme = isDarkTheme,
          onToggleTheme = onToggleTheme,
          snackbarHostState = snackbarHostState,
        )
      }
    }
  }
}
