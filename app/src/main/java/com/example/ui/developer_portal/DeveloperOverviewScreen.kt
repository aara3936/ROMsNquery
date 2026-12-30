package com.example.ui.developer_portal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.BetaApplicationStatus
import com.example.ui.DeveloperSection
import com.example.ui.OtaForgeUiState
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.KeyValueChip
import com.example.ui.components.KpiMetricTile
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperOverviewScreen(
  uiState: OtaForgeUiState,
  onNavigateSection: (DeveloperSection) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val admin = uiState.admin
  val config = uiState.gitHubConfig
  val pendingBetaCount =
    admin.applications.count { it.status == BetaApplicationStatus.PENDING }
  val stagedCount = admin.stagedManifests.size
  val isConnected =
    admin.connectionStatus?.ok == true || (config.isValidRepoConfig() && admin.hasSavedToken)

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item(key = "overview_hero") {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "NextOS Developer Overview",
          subtitle = "${config.owner}/${config.repo} • ${config.branch}",
          trailing = {
            StatusBadge(
              text = if (isConnected) "Connected" else "Local",
              color = if (isConnected) StatusEmerald else StatusAmber,
            )
          },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            KpiMetricTile(
              label = "Devices",
              value = admin.devices.size.toString(),
              accent = MaterialTheme.colorScheme.primary,
              modifier = Modifier.weight(1f),
            )
            KpiMetricTile(
              label = "Staged",
              value = stagedCount.toString(),
              accent = StatusEmerald,
              modifier = Modifier.weight(1f),
            )
            KpiMetricTile(
              label = "Beta Queue",
              value = pendingBetaCount.toString(),
              accent = if (pendingBetaCount > 0) StatusAmber else StatusEmerald,
              modifier = Modifier.weight(1f),
            )
          }

          Spacer(modifier = Modifier.height(12.dp))

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            KeyValueChip(label = "Data Root", value = config.dataRoot.ifBlank { "/" })
            KeyValueChip(label = "Manifest Releases", value = uiState.releases.size.toString())
            KeyValueChip(label = "Token", value = if (admin.hasSavedToken) "Saved" else "Unset")
          }

          Spacer(modifier = Modifier.height(14.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeOutlinedButton(
              onClick = { onNavigateSection(DeveloperSection.DEVICES) },
              modifier = Modifier.weight(1f).testTag("legacy_overview_devices_button"),
            ) {
              Text("Manage Devices")
            }
            ForgeButton(
              onClick = { onNavigateSection(DeveloperSection.ROLLOUT) },
              modifier = Modifier.weight(1f).testTag("legacy_overview_rollout_button"),
            ) {
              Text("Releases & Sync")
            }
          }
        }
      }
    }
  }
}
