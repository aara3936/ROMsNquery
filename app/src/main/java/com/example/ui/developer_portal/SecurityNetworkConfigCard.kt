package com.example.ui.developer_portal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ai.AiAssistantUiState
import com.example.data.model.NextOsConfig
import com.example.data.security.NextOsAppInspector
import com.example.ui.NextOsUiState
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald

/**
 * Unified read-only inspector card in Developer Studio Hub summarizing real Keystore status,
 * backup exclusions, download/publish guards, network transport, and API endpoints.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecurityNetworkConfigCard(
  uiState: NextOsUiState,
  onCopied: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current
  var refreshNonce by remember { mutableIntStateOf(0) }

  val apk = remember(context, refreshNonce) { NextOsAppInspector.inspectApkIntegrity(context) }
  val keystore = remember(refreshNonce) { NextOsAppInspector.inspectKeystoreStatus() }
  val network = remember(context, refreshNonce) { NextOsAppInspector.inspectNetworkTransport(context) }

  val config = uiState.gitHubConfig
  val admin = uiState.admin
  val ai = admin.aiAssistant
  val repoLabel =
    if (config.isValidRepoConfig()) "${config.owner}/${config.repo}" else "Not configured"

  SectionCard(
    title = "Security, Backup & Network Profile",
    subtitle = "Live read-only view of encryption, backup exclusions, transport, and API endpoints",
    trailing = {
      Icon(Icons.Filled.Security, contentDescription = null, tint = StatusEmerald)
    },
    modifier = modifier.testTag("security_network_config_card"),
  ) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      StatusBadge(
        text = if (apk.matchesExpectedBuild) "Build ${NextOsConfig.VERSION_CODE}" else "Build Diff",
        color = if (apk.matchesExpectedBuild) StatusEmerald else StatusAmber,
      )
      StatusBadge(
        text = if (keystore.aliasPresent) "Keystore Active" else "Keystore Standby",
        color = if (keystore.aliasPresent) StatusEmerald else MaterialTheme.colorScheme.primary,
      )
      StatusBadge(
        text = network.label,
        color = if (network.isConnected) StatusEmerald else StatusAmber,
      )
      StatusBadge(
        text = "allowBackup=false",
        color = StatusEmerald,
      )
    }

    Spacer(modifier = Modifier.height(10.dp))

    Surface(
      shape = ForgeShapeTokens.Small,
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ProfileRow("Encryption Alias", keystore.alias, mono = true)
        ProfileRow("Backup Exclusions", "nextos_prefs, nextos_secure_prefs, DataStore")
        ProfileRow(
          "Download Guards",
          "HTTPS-only • SHA-256 • 30% battery • Wi-Fi-only=${if (uiState.wifiOnlyDownloads) "ON" else "OFF"}",
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
        ProfileRow("GitHub Target", "$repoLabel @ ${config.branch.ifBlank { "main" }}", mono = true)
        ProfileRow("Write Access (PAT)", if (admin.hasSavedToken) "Encrypted token saved" else "Read-only (no PAT saved)")
        ProfileRow("Gemini Endpoint", NextOsConfig.DEFAULT_GEMINI_ENDPOINT, mono = true)
        ProfileRow("AI Model & Routing", "${AiAssistantUiState.displayNameFor(ai.selectedModel)} • ${ai.modelSelectionMode.label}")
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ForgeOutlinedButton(
        onClick = { refreshNonce += 1 },
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.weight(0.85f).testTag("security_card_refresh_button"),
      ) {
        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Refresh", maxLines = 1)
      }
      ForgeOutlinedButton(
        onClick = {
          val snapshot =
            NextOsAppInspector.buildRedactedSecuritySnapshot(
              context = context,
              repoLabel = repoLabel,
              branch = config.branch.ifBlank { "main" },
              hasSavedPat = admin.hasSavedToken,
              wifiOnlyEnabled = uiState.wifiOnlyDownloads,
              aiModelLabel = AiAssistantUiState.displayNameFor(ai.selectedModel),
              aiModeLabel = ai.modelSelectionMode.label,
            )
          clipboard.setText(AnnotatedString(snapshot))
          onCopied("Redacted security & network snapshot copied.")
        },
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.weight(1.15f).testTag("security_card_copy_button"),
      ) {
        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Copy Snapshot", maxLines = 1)
      }
    }
  }
}

@Composable
private fun ProfileRow(
  label: String,
  value: String,
  mono: Boolean = false,
) {
  Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style =
        if (mono) MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily)
        else MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}
