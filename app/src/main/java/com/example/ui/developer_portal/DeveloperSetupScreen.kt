package com.example.ui.developer_portal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ai.AiKeyStatus
import com.example.data.security.DeveloperAccessConfig
import com.example.ui.DeveloperSection
import com.example.ui.OtaForgeUiState
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.KeyValueChip
import com.example.ui.components.NextStepActionBar
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.WorkflowStepBanner
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.forgePressScale
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalLayoutApi::class)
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
  onSaveReadOnlyToken: (String) -> Unit = {},
  onCheckSelfUpdate: () -> Unit = {},
  onOpenExternalUrl: (String) -> Unit = {},
  onExportShareJson: () -> String = { "" },
  onExportShareLink: () -> String = { "" },
  onImportShareConfig: (String) -> Boolean = { false },
  onCopied: (String) -> Unit = {},
  onNavigateSection: (DeveloperSection) -> Unit = {},
  onAiApiKeyChange: (String) -> Unit = {},
  onToggleShowAiApiKey: () -> Unit = {},
  onSaveAndTestAiApiKey: () -> Unit = {},
  onClearAiApiKey: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val clipboard = LocalClipboardManager.current
  val admin = uiState.admin
  val config = uiState.gitHubConfig
  val isConnected =
    admin.connectionStatus?.ok == true || (config.isValidRepoConfig() && admin.hasSavedToken)
  val savePatInteraction = remember { MutableInteractionSource() }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        WorkflowStepBanner(
          currentSection = DeveloperSection.SETUP,
          isConnected = isConnected,
          hasDevicesAndRegions = admin.devices.isNotEmpty() && admin.regions.isNotEmpty(),
          hasStagedManifests = admin.stagedManifests.isNotEmpty(),
          onSelectSection = onNavigateSection,
        )
      }
    }

    // 1. GitHub Repository, Tokens & Live Rate-Limit Diagnostics
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "1. GitHub Connection & Access Token",
          subtitle = "Configure OTA repository (${config.owner}/${config.repo}) and Keystore-encrypted PAT",
          trailing = {
            StatusBadge(
              text = if (admin.hasSavedToken) "Token Saved" else "Read-Only",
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
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.weight(1f).testTag("admin_owner_input"),
            )
            OutlinedTextField(
              value = config.repo,
              onValueChange = { onUpdateConfig(config.owner, it, config.branch, config.dataRoot) },
              label = { Text("Repository Name") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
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
              label = { Text("Branch (e.g. main)") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.weight(0.9f).testTag("admin_branch_input"),
            )
            OutlinedTextField(
              value = config.dataRoot,
              onValueChange = { onUpdateConfig(config.owner, config.repo, config.branch, it) },
              label = { Text("OTA Data Folder") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.weight(1.1f).testTag("admin_folder_input"),
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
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
            label = { Text("GitHub Personal Access Token (PAT)") },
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
              shape = RoundedCornerShape(10.dp),
              interactionSource = savePatInteraction,
              contentPadding = PaddingValues(horizontal = 12.dp),
              modifier =
                Modifier
                  .weight(1f)
                  .height(48.dp)
                  .forgePressScale(savePatInteraction)
                  .testTag("save_token_button"),
            ) {
              Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Save Token", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
              onClick = onClearToken,
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 12.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("clear_token_button"),
            ) {
              Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Clear Token", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedButton(
            onClick = onTestConnection,
            enabled = !admin.isTestingConnection,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("test_connection_button"),
          ) {
            if (admin.isTestingConnection) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Testing GitHub API...", maxLines = 1)
            } else {
              Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Test Repository Connection & Rate Limit", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }

          AnimatedVisibility(visible = admin.connectionStatus != null) {
            admin.connectionStatus?.let { status ->
              val color = if (status.ok) StatusEmerald else StatusCoral
              Column {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = color.copy(alpha = 0.12f),
                  border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
                  modifier = Modifier.fillMaxWidth().testTag("connection_health_banner"),
                ) {
                  Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Row(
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
                    if (status.rateLimitLimit != null || status.ok) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        if (status.rateLimitRemaining != null && status.rateLimitLimit != null) {
                          KeyValueChip(
                            label = "API Quota",
                            value = "${status.rateLimitRemaining}/${status.rateLimitLimit}",
                            modifier = Modifier.weight(1f),
                          )
                        }
                        if (status.rateLimitResetEpochSec != null && status.rateLimitResetEpochSec > 0L) {
                          KeyValueChip(
                            label = "Quota Reset",
                            value = formatResetTimeUtc(status.rateLimitResetEpochSec),
                            modifier = Modifier.weight(1f),
                          )
                        }
                        if (status.ok) {
                          KeyValueChip(
                            label = "Write Access",
                            value = if (status.canPush) "Push Ready" else "Read-Only",
                            modifier = Modifier.weight(0.95f),
                          )
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          var roTokenDraft by remember(admin.readOnlyTokenInput) {
            mutableStateOf(admin.readOnlyTokenInput)
          }
          var showRoToken by remember { mutableStateOf(false) }
          CollapsibleSection(
            title = "Optional Read-Only Feed Token (Private Repos)",
            subtitle =
              if (admin.hasSavedReadOnlyToken) "Encrypted read-only token active for User Portal & Background Checks"
              else "Public repos use fast raw.githubusercontent.com CDN with zero token",
            badgeText = if (admin.hasSavedReadOnlyToken) "PRIVATE FEED" else "PUBLIC CDN",
            badgeColor = if (admin.hasSavedReadOnlyToken) StatusEmerald else MaterialTheme.colorScheme.primary,
            initiallyExpanded = false,
            testTag = "setup_readonly_token_toggle",
          ) {
            OutlinedTextField(
              value = roTokenDraft,
              onValueChange = { roTokenDraft = it },
              label = { Text("Read-Only Contents Token (Optional)") },
              singleLine = true,
              visualTransformation =
                if (showRoToken) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(
                  onClick = { showRoToken = !showRoToken },
                  modifier = Modifier.size(48.dp),
                ) {
                  Icon(
                    imageVector =
                      if (showRoToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (showRoToken) "Hide token" else "Show token",
                  )
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("readonly_token_input"),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = { onSaveReadOnlyToken(roTokenDraft) },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("save_readonly_token_button"),
              ) {
                Text("Save Read-Only", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              OutlinedButton(
                onClick = {
                  roTokenDraft = ""
                  onSaveReadOnlyToken("")
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(0.8f).height(48.dp).testTag("clear_readonly_token_button"),
              ) {
                Text("Clear", maxLines = 1)
              }
            }
          }
        }
      }
    }

    // 2. Developer Mode PIN, Auto-Lock & Visibility
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "2. Developer PIN & Auto-Lock",
          subtitle = "Rotate Developer Mode PIN, configure inactivity auto-lock, or hide the entry card",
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
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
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
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
              Text(
                text = "Hide Developer Mode Card on Home Screen",
                style = MaterialTheme.typography.bodyMedium,
              )
              Text(
                text = "Hides the Developer Mode card on launch; long-press the OTA Forge emblem to unlock.",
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
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("rotate_pin_submit_button"),
              ) {
                Text("Save Custom PIN", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 12.dp),
                  modifier = Modifier.weight(1f).height(48.dp).testTag("reset_pin_default_button"),
                ) {
                  Text("Reset Default", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          OutlinedButton(
            onClick = onLockPortalNow,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("overview_lock_portal_button"),
          ) {
            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Lock Developer Mode Now", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }

    // 3. App Self-Update & Config Portability
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "3. App Updates & Config Sharing",
          subtitle = "Check OTA Forge self-updates (latest-apk) and export or import sanitized feed links",
        ) {
          CollapsibleSection(
            title = "OTA Forge App Updates (latest-apk)",
            subtitle =
              admin.selfUpdateInfo?.statusSummary
                ?: "Checks GitHub Releases for a newer OTA Forge APK without hidden installers",
            badgeText =
              if (admin.selfUpdateInfo?.hasNewerBuild == true) "UPDATE READY" else "PLAY SAFE",
            badgeColor =
              if (admin.selfUpdateInfo?.hasNewerBuild == true) StatusEmerald
              else MaterialTheme.colorScheme.primary,
            initiallyExpanded = false,
            testTag = "setup_app_update_toggle",
          ) {
            OutlinedButton(
              onClick = onCheckSelfUpdate,
              enabled = !admin.isCheckingSelfUpdate,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("check_self_update_button"),
            ) {
              if (admin.isCheckingSelfUpdate) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Checking GitHub Releases...")
              } else {
                Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Check for App Update")
              }
            }
            admin.selfUpdateInfo?.let { info ->
              Spacer(modifier = Modifier.height(10.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                KeyValueChip("Installed", "${info.currentVersionName} (${info.currentVersionCode})", Modifier.weight(1f))
                KeyValueChip("Latest Tag", info.remoteTagName, Modifier.weight(1f))
                if (info.apkSizeBytes > 0L) {
                  KeyValueChip("APK Size", Formatters.formatBytes(info.apkSizeBytes), Modifier.weight(0.9f))
                }
              }
              if (info.releaseNotes.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text = info.releaseNotes,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              val targetUrl = info.apkDownloadUrl.ifBlank { info.releaseHtmlUrl }
              if (targetUrl.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                  onClick = { onOpenExternalUrl(targetUrl) },
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_self_update_browser_button"),
                ) {
                  Text("Open Release / APK in Browser")
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          var shareImportInput by remember { mutableStateOf("") }
          CollapsibleSection(
            title = "Share Feed Config (Export / Import)",
            subtitle = "Zero-secret JSON snippet or otaforge:// deep link (never includes PAT or PIN)",
            initiallyExpanded = false,
            testTag = "setup_share_config_toggle",
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = {
                  clipboard.setText(AnnotatedString(onExportShareJson()))
                  onCopied("Sanitized feed JSON copied")
                },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("copy_share_json_button"),
              ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              OutlinedButton(
                onClick = {
                  clipboard.setText(AnnotatedString(onExportShareLink()))
                  onCopied("Copied otaforge:// deep link")
                },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("copy_share_link_button"),
              ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy Link", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
              value = shareImportInput,
              onValueChange = { shareImportInput = it },
              label = { Text("Paste Shared JSON or otaforge://config?... Link") },
              minLines = 2,
              maxLines = 4,
              textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.fillMaxWidth().testTag("import_share_config_input"),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
              onClick = {
                if (onImportShareConfig(shareImportInput)) {
                  shareImportInput = ""
                }
              },
              enabled = shareImportInput.isNotBlank(),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("import_share_config_button"),
            ) {
              Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Import Shared Feed Config")
            }
          }
        }
      }
    }

    // 4. Developer AI Assistant & Gemini API Key
    item {
      val ai = admin.aiAssistant
      val aiStatusColor =
        when (ai.keyStatus) {
          AiKeyStatus.CONNECTED -> StatusEmerald
          AiKeyStatus.SAVED_UNVERIFIED -> StatusAmber
          AiKeyStatus.MISSING, AiKeyStatus.INVALID -> StatusCoral
        }
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "4. AI Assistant & Gemini API Key",
          subtitle = "Get a free key at aistudio.google.com -> Get API key, paste here, and tap Save & Test",
          trailing = {
            StatusBadge(text = ai.keyStatus.label, color = aiStatusColor)
          },
        ) {
          Text(
            text = ai.keyStatusMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = ai.apiKeyInput,
            onValueChange = onAiApiKeyChange,
            label = { Text("Gemini API Key (Encrypted Locally)") },
            placeholder = { Text("Paste AIza... key from Google AI Studio") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
            visualTransformation =
              if (ai.showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              IconButton(
                onClick = onToggleShowAiApiKey,
                modifier = Modifier.size(48.dp).testTag("setup_ai_toggle_key"),
              ) {
                Icon(
                  imageVector =
                    if (ai.showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                  contentDescription = if (ai.showApiKey) "Hide Gemini key" else "Show Gemini key",
                )
              }
            },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
            modifier = Modifier.fillMaxWidth().testTag("setup_ai_key_input"),
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = onSaveAndTestAiApiKey,
              enabled = !ai.isTestingKey,
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(1.1f).height(48.dp).testTag("setup_ai_save_test_button"),
            ) {
              Text(if (ai.isTestingKey) "Testing..." else "Save & Test", maxLines = 1)
            }
            OutlinedButton(
              onClick = onClearAiApiKey,
              enabled = !ai.isTestingKey && (ai.hasSavedApiKey || ai.apiKeyInput.isNotBlank()),
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(0.75f).height(48.dp).testTag("setup_ai_clear_button"),
            ) {
              Text("Clear", maxLines = 1)
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { onOpenExternalUrl("https://aistudio.google.com/apikey") },
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(1f).height(44.dp).testTag("setup_open_aistudio_button"),
            ) {
              Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Google AI Studio", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
              onClick = { onNavigateSection(DeveloperSection.ASSISTANT) },
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(1f).height(44.dp).testTag("setup_open_ai_tab_button"),
            ) {
              Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Open AI Assistant", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }

    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        NextStepActionBar(
          stepHint = "Next step: Sync registry.json and select target devices & regions.",
          buttonLabel = "Continue to Devices & Regions",
          onClick = { onNavigateSection(DeveloperSection.DEVICES) },
          testTag = "setup_next_devices_button",
        )
      }
    }
  }
}

private fun formatResetTimeUtc(epochSec: Long): String =
  runCatching {
    val sdf = SimpleDateFormat("HH:mm 'UTC'", Locale.US)
    sdf.timeZone = TimeZone.getTimeZone("UTC")
    sdf.format(Date(epochSec * 1000L))
  }.getOrDefault("Soon")
