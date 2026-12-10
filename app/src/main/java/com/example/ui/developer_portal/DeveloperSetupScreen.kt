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
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.ReleaseStatus
import com.example.data.security.DeveloperAccessConfig
import com.example.ui.OtaForgeUiState
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.KpiMetricTile
import com.example.ui.components.ReleaseStatusBadge
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

@Composable
fun DeveloperSetupScreen(
  uiState: OtaForgeUiState,
  onUpdateConfig: (String, String, String, String) -> Unit,
  onTokenChange: (String) -> Unit,
  onToggleShowToken: () -> Unit,
  onSaveToken: () -> Unit,
  onClearToken: () -> Unit,
  onTestConnection: () -> Unit,
  onSetAutoLockMinutes: (Int) -> Unit,
  onSetHideDeveloperEntry: (Boolean) -> Unit,
  onRotatePin: (String, String, String) -> Boolean,
  onResetPin: (String) -> Boolean,
  onLockPortalNow: () -> Unit,
  onQuickPullRegion: (String, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val admin = uiState.admin
  val config = uiState.gitHubConfig
  val allReleases = admin.stagedManifests.values.flatMap { it.releases }

  val activeDevicesCount = admin.devices.size
  val activeRegionsCount = admin.regions.count { it.isActive }
  val activeRolloutsCount = allReleases.count { it.status == ReleaseStatus.ACTIVE && !it.halted }
  val haltedCount =
    allReleases.count {
      it.halted ||
        it.status == ReleaseStatus.PAUSED ||
        it.status == ReleaseStatus.HALTED ||
        it.status == ReleaseStatus.ROLLED_BACK
    }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // 1. Setup & Connection (GitHub Repo + Fine-Grained PAT)
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Setup & GitHub Connection",
          subtitle = "Single backend repository for releases JSON and registry.json",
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

          Spacer(modifier = Modifier.height(12.dp))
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
              color = color.copy(alpha = 0.12f),
              border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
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

    // 2. Developer Session Security & Auto-Lock
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Portal Security & Auto-Lock",
          subtitle = "SHA-256 PIN gate & inactivity timeout for the Developer Portal",
          trailing = {
            StatusBadge(
              text =
                if (admin.autoLockMinutes > 0) "Auto-Lock ${admin.autoLockMinutes}m"
                else "Auto-Lock Off",
              color = StatusEmerald,
            )
          },
        ) {
          Text(
            text = "Inactivity Auto-Lock Timeout",
            style = MaterialTheme.typography.labelLarge,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            DeveloperAccessConfig.AUTO_LOCK_TIMEOUT_OPTIONS_MINUTES.forEach { minutes ->
              FilterChip(
                selected = admin.autoLockMinutes == minutes,
                onClick = { onSetAutoLockMinutes(minutes) },
                label = { Text(DeveloperAccessConfig.formatTimeoutLabel(minutes)) },
                modifier = Modifier.testTag("autolock_chip_$minutes"),
              )
            }
          }
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Consumer Mode (Hide /developer Card)",
                style = MaterialTheme.typography.bodyMedium,
              )
              Text(
                text = "Hide Developer card on Home screen; long-press OTA Forge logo to access PIN gate.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = admin.hideDeveloperEntry,
              onCheckedChange = onSetHideDeveloperEntry,
              modifier = Modifier.testTag("hide_dev_entry_switch"),
            )
          }

          Spacer(modifier = Modifier.height(10.dp))
          var currentPinInput by remember { mutableStateOf("") }
          var newPinInput by remember { mutableStateOf("") }
          var confirmPinInput by remember { mutableStateOf("") }

          CollapsibleSection(
            title = "Custom PIN Rotation",
            subtitle =
              if (admin.hasCustomPin) "Custom Keystore-encrypted SHA-256 PIN active"
              else "Using build default PIN hash (rotate in-app anytime)",
            badgeText = if (admin.hasCustomPin) "CUSTOM PIN" else "DEFAULT PIN",
            initiallyExpanded = false,
            testTag = "setup_pin_rotation_toggle",
          ) {
            OutlinedTextField(
              value = currentPinInput,
              onValueChange = { currentPinInput = it },
              label = { Text("Current Developer PIN") },
              singleLine = true,
              visualTransformation = PasswordVisualTransformation(),
              modifier = Modifier.fillMaxWidth().testTag("rotate_current_pin_input"),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = newPinInput,
                onValueChange = { newPinInput = it },
                label = { Text("New PIN (4+ chars)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.weight(1f).testTag("rotate_new_pin_input"),
              )
              OutlinedTextField(
                value = confirmPinInput,
                onValueChange = { confirmPinInput = it },
                label = { Text("Confirm New PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.weight(1f).testTag("rotate_confirm_pin_input"),
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = {
                  if (onRotatePin(currentPinInput, newPinInput, confirmPinInput)) {
                    currentPinInput = ""
                    newPinInput = ""
                    confirmPinInput = ""
                  }
                },
                modifier = Modifier.weight(1f).height(48.dp).testTag("rotate_pin_submit_button"),
              ) {
                Text("Save Custom PIN")
              }
              if (admin.hasCustomPin) {
                OutlinedButton(
                  onClick = {
                    if (onResetPin(currentPinInput)) {
                      currentPinInput = ""
                      newPinInput = ""
                      confirmPinInput = ""
                    }
                  },
                  modifier = Modifier.weight(1f).height(48.dp).testTag("reset_pin_default_button"),
                ) {
                  Text("Reset Default")
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          OutlinedButton(
            onClick = onLockPortalNow,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("overview_lock_portal_button"),
          ) {
            Icon(Icons.Filled.Lock, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Lock Developer Portal Now")
          }
        }
      }
    }

    // 3. Fleet Overview & Quick Manifest Loader
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Fleet Summary & Quick Load",
          subtitle = "Registered profiles and currently staged manifests",
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            KpiMetricTile("Devices", "$activeDevicesCount", MaterialTheme.colorScheme.primary)
            KpiMetricTile("Active Regions", "$activeRegionsCount/${admin.regions.size}", MaterialTheme.colorScheme.secondary)
            KpiMetricTile("Active Rollouts", "$activeRolloutsCount", StatusEmerald)
            KpiMetricTile("Halted", "$haltedCount", StatusCoral)
          }

          Spacer(modifier = Modifier.height(14.dp))
          if (allReleases.isEmpty()) {
            EmptyStatePanel(
              icon = Icons.Filled.CloudDownload,
              title = "No Staged Manifests Loaded",
              message = "Pull a device/region manifest from GitHub or author a new build in the Author tab.",
            )
            if (admin.devices.isNotEmpty()) {
              Spacer(modifier = Modifier.height(10.dp))
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                val defaultRegion = admin.regions.firstOrNull()?.code ?: "in"
                admin.devices.take(3).forEach { dev ->
                  OutlinedButton(
                    onClick = { onQuickPullRegion(dev.codename, defaultRegion) },
                  ) {
                    Text("Pull ${dev.codename}/$defaultRegion")
                  }
                }
              }
            }
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              allReleases.forEach { rel ->
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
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
                        text =
                          "${rel.fromIncremental} -> ${rel.toIncremental} • Slab ${rel.rolloutSlab.formattedWindow()}" +
                            (if (rel.mandatoryUpdate) " • MANDATORY" else "") +
                            (if (rel.halted) " • KILL-SWITCH" else ""),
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
  }
}
