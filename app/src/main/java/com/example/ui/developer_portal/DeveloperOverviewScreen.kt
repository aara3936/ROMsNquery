package com.example.ui.developer_portal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.ReleaseStatus
import com.example.ui.OtaForgeUiState
import com.example.ui.components.KpiMetricTile
import com.example.ui.components.ReleaseStatusBadge
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

@Composable
fun DeveloperOverviewScreen(
  uiState: OtaForgeUiState,
  onUpdateConfig: (String, String, String, String) -> Unit,
  onTokenChange: (String) -> Unit,
  onToggleShowToken: () -> Unit,
  onSaveToken: () -> Unit,
  onClearToken: () -> Unit,
  onTestConnection: () -> Unit,
  onQuickPullRegion: (String, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val admin = uiState.admin
  val config = uiState.gitHubConfig
  val allReleases = admin.stagedManifests.values.flatMap { it.releases }

  val activeDevicesCount = admin.devices.size
  val activeRegionsCount = admin.regions.count { it.isActive }
  val activeRolloutsCount = allReleases.count { it.status == ReleaseStatus.ACTIVE }
  val scheduledCount = allReleases.count { it.status == ReleaseStatus.SCHEDULED }
  val haltedCount =
    allReleases.count {
      it.status == ReleaseStatus.PAUSED ||
        it.status == ReleaseStatus.HALTED ||
        it.status == ReleaseStatus.ROLLED_BACK
    }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item {
      Column(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
        SectionCard(
          title = "Rollout Telemetry Overview",
          subtitle = "Live fleet snapshot across registered devices, regions, and staged manifests",
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            KpiMetricTile("Active Devices", "$activeDevicesCount", MaterialTheme.colorScheme.primary)
            KpiMetricTile("Active Regions", "$activeRegionsCount/${admin.regions.size}", MaterialTheme.colorScheme.secondary)
            KpiMetricTile("Active Rollouts", "$activeRolloutsCount", StatusEmerald)
            KpiMetricTile("Scheduled", "$scheduledCount", StatusAmber)
            KpiMetricTile("Paused / Halted", "$haltedCount", StatusCoral)
          }
        }
      }
    }

    item {
      Column(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
        SectionCard(
          title = "Live Release Matrix",
          subtitle = "Regional build versions, rollout slab %, and live status per device",
        ) {
          if (allReleases.isEmpty()) {
            Text(
              text =
                "No regional manifests loaded yet. Pull any device/region below or stage a release in Builds & Chains.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              admin.devices.take(3).forEach { dev ->
                OutlinedButton(
                  onClick = { onQuickPullRegion(dev.codename, admin.regions.firstOrNull()?.code ?: "in") },
                ) {
                  Text("Pull ${dev.codename}/in")
                }
              }
            }
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              allReleases.forEach { rel ->
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = "${rel.device.uppercase()} • ${rel.region.uppercase()} (${rel.channel.label})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                      )
                      Text(
                        text = "${rel.fromIncremental} -> ${rel.toIncremental} • Slab ${rel.rolloutSlab.formattedWindow()}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    ReleaseStatusBadge(rel.status)
                  }
                }
              }
            }
          }
        }
      }
    }

    item {
      Column(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
        SectionCard(
          title = "GitHub Repository & Fine-Grained PAT",
          subtitle = "Single backend repository for releases JSON & registry.json",
          trailing = {
            StatusBadge(
              text = if (admin.hasSavedToken) "PAT Saved" else "Read-Only",
              color = if (admin.hasSavedToken) StatusEmerald else StatusAmber,
            )
          },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = config.owner,
              onValueChange = { onUpdateConfig(it, config.repo, config.branch, config.dataRoot) },
              label = { Text("GitHub Owner") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("admin_owner_input"),
            )
            OutlinedTextField(
              value = config.repo,
              onValueChange = { onUpdateConfig(config.owner, it, config.branch, config.dataRoot) },
              label = { Text("Repository") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("admin_repo_input"),
            )
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = config.branch,
              onValueChange = { onUpdateConfig(config.owner, config.repo, it, config.dataRoot) },
              label = { Text("Branch") },
              singleLine = true,
              modifier = Modifier.weight(0.9f).testTag("admin_branch_input"),
            )
            OutlinedTextField(
              value = config.dataRoot,
              onValueChange = { onUpdateConfig(config.owner, config.repo, config.branch, it) },
              label = { Text("Data Root") },
              singleLine = true,
              modifier = Modifier.weight(1.1f).testTag("admin_folder_input"),
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("releases", "ota-data").forEach { folder ->
              FilterChip(
                selected = config.dataRoot.equals(folder, ignoreCase = true),
                onClick = { onUpdateConfig(config.owner, config.repo, config.branch, folder) },
                label = { Text(folder, style = MaterialTheme.typography.labelMedium) },
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          OutlinedTextField(
            value = admin.tokenInput,
            onValueChange = onTokenChange,
            label = { Text("Fine-Grained PAT (encrypted via Android Keystore)") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
            visualTransformation =
              if (admin.showToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              IconButton(
                onClick = onToggleShowToken,
                modifier = Modifier.size(48.dp).testTag("toggle_token_visibility"),
              ) {
                Icon(
                  imageVector =
                    if (admin.showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                  contentDescription = if (admin.showToken) "Hide token" else "Show token",
                )
              }
            },
            modifier = Modifier.fillMaxWidth().testTag("admin_token_input"),
          )

          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = onSaveToken,
              modifier = Modifier.weight(1f).height(48.dp).testTag("save_token_button"),
            ) {
              Icon(Icons.Filled.Save, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Save PAT")
            }
            OutlinedButton(
              onClick = onClearToken,
              modifier = Modifier.weight(1f).height(48.dp).testTag("clear_token_button"),
            ) {
              Icon(Icons.Filled.DeleteForever, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Clear PAT")
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedButton(
            onClick = onTestConnection,
            enabled = !admin.isTestingConnection,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("test_connection_button"),
          ) {
            if (admin.isTestingConnection) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Testing GitHub API...")
            } else {
              Icon(Icons.Filled.NetworkCheck, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Test Repository Connection")
            }
          }

          if (admin.connectionStatus != null) {
            Spacer(modifier = Modifier.height(10.dp))
            val status = admin.connectionStatus
            val color = if (status.ok) StatusEmerald else StatusCoral
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = color.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = if (status.ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                  contentDescription = null,
                  tint = color,
                )
                Text(text = status.message, style = MaterialTheme.typography.bodySmall)
              }
            }
          }
        }
      }
    }
  }
}
