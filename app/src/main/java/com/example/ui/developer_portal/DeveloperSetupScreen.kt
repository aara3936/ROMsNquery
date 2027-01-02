package com.example.ui.developer_portal

import androidx.compose.animation.AnimatedVisibility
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
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ai.AiKeyStatus
import com.example.data.diagnostics.DiagnosticClassification
import com.example.data.diagnostics.RootCauseVerdict
import com.example.data.security.DeveloperAccessConfig
import com.example.ui.DeveloperSection
import com.example.ui.NextOsUiState
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeSwitch
import com.example.ui.components.ForgeTextField
import com.example.ui.components.KeyValueChip
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.NextStepActionBar
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.forgeCollapseExit
import com.example.ui.theme.forgeExpandEnter
import com.example.ui.theme.forgeItemMotion
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperSetupScreen(
  uiState: NextOsUiState,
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
  onAiBaseUrlChange: (String) -> Unit = {},
  onToggleShowAiApiKey: () -> Unit = {},
  onSaveAndTestAiApiKey: () -> Unit = {},
  onClearAiApiKey: () -> Unit = {},
  diagnosticClassification: DiagnosticClassification? = null,
  diagnosticLogCount: Int = 0,
  onOpenDiagnostics: () -> Unit = {},
  onBuildDiagnosticReport: () -> String = { "" },
  onBuildDiagnosticBundle: () -> String = { "" },
  onClearDiagnostics: () -> Unit = {},
  manifestSyncCard: (@Composable () -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val clipboard = LocalClipboardManager.current
  val context = LocalContext.current
  val admin = uiState.admin
  val config = uiState.gitHubConfig
  val reducedMotion = LocalPrefersReducedMotion.current
  val isConnected =
    admin.connectionStatus?.ok == true || (config.isValidRepoConfig() && admin.hasSavedToken)

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // Compact overview metrics replacing the stacked top status strip on phones
    item(key = "setup_summary") {
      val unsavedCount = admin.stagedManifests.values.count { it.hasUnsavedChanges }
      val pendingBetaCount =
        admin.applications.count {
          it.status == com.example.data.model.BetaApplicationStatus.PENDING
        }
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          StatusBadge(
            text = if (isConnected) "GitHub Ready" else "Setup Needed",
            color = if (isConnected) StatusEmerald else StatusAmber,
          )
          KeyValueChip(label = "Devices", value = admin.devices.size.toString())
          KeyValueChip(label = "Staged", value = admin.stagedManifests.size.toString())
          if (unsavedCount > 0) {
            StatusBadge(text = "$unsavedCount Unpushed", color = StatusAmber)
          }
          if (pendingBetaCount > 0) {
            StatusBadge(text = "$pendingBetaCount Beta Pending", color = StatusAmber)
          }
        }
      }
    }

    // 1. GitHub Repository, Tokens & Live Rate-Limit Diagnostics
    item(key = "setup_github") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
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
          if (admin.isReadOnlyAdminMode) {
            LiquidGlassSurface(
              shape = ForgeShapeTokens.Small,
              cornerRadius = ForgeCornerRadius.Small,
              glowColor = StatusAmber,
              contentPadding = 10.dp,
              modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).testTag("admin_readonly_notice"),
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = StatusAmber, modifier = Modifier.size(16.dp))
                Text(
                  text = "Read-Only until you save a maintainer PAT or publish via GitHub Actions. Public /user checks stay PAT-free.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeTextField(
              value = config.owner,
              onValueChange = { onUpdateConfig(it, config.repo, config.branch, config.dataRoot) },
              label = { Text("GitHub Owner") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.weight(1f).testTag("admin_owner_input"),
            )
            ForgeTextField(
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
            ForgeTextField(
              value = config.branch,
              onValueChange = { onUpdateConfig(config.owner, config.repo, it, config.dataRoot) },
              label = { Text("Branch (e.g. main)") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.weight(0.9f).testTag("admin_branch_input"),
            )
            ForgeTextField(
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
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf("releases").forEach { folder ->
              ForgeFilterChip(
                selected = config.dataRoot.equals(folder, ignoreCase = true),
                onClick = { onUpdateConfig(config.owner, config.repo, config.branch, folder) },
                label = { Text(folder, style = MaterialTheme.typography.labelMedium) },
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          ForgeTextField(
            value = admin.tokenInput,
            onValueChange = onTokenChange,
            label = { Text("GitHub Personal Access Token (PAT)") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
            visualTransformation =
              if (admin.showToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              ForgeIconButton(
                onClick = onToggleShowToken,
                modifier = Modifier.testTag("toggle_token_visibility"),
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
            ForgeButton(
              onClick = onSaveToken,
              contentPadding = PaddingValues(horizontal = 12.dp),
              modifier = Modifier.weight(1f).testTag("save_token_button"),
            ) {
              Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Save Token", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            ForgeOutlinedButton(
              onClick = onClearToken,
              glowColor = StatusCoral,
              contentPadding = PaddingValues(horizontal = 12.dp),
              modifier = Modifier.weight(1f).testTag("clear_token_button"),
            ) {
              Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Clear Token", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          ForgeOutlinedButton(
            onClick = onTestConnection,
            enabled = !admin.isTestingConnection,
            modifier = Modifier.fillMaxWidth().testTag("test_connection_button"),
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

          AnimatedVisibility(
            visible = admin.connectionStatus != null,
            enter = forgeExpandEnter(reducedMotion),
            exit = forgeCollapseExit(reducedMotion),
          ) {
            admin.connectionStatus?.let { status ->
              val color = if (status.ok) StatusEmerald else StatusCoral
              Column {
                Spacer(modifier = Modifier.height(10.dp))
                LiquidGlassSurface(
                  shape = ForgeShapeTokens.Medium,
                  cornerRadius = ForgeCornerRadius.Medium,
                  glowColor = color,
                  accentHighlighted = true,
                  contentPadding = 12.dp,
                  modifier = Modifier.fillMaxWidth().testTag("connection_health_banner"),
                ) {
                  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            ForgeTextField(
              value = roTokenDraft,
              onValueChange = { roTokenDraft = it },
              label = { Text("Read-Only Contents Token (Optional)") },
              singleLine = true,
              visualTransformation =
                if (showRoToken) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                ForgeIconButton(onClick = { showRoToken = !showRoToken }) {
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
              ForgeButton(
                onClick = { onSaveReadOnlyToken(roTokenDraft) },
                modifier = Modifier.weight(1f).testTag("save_readonly_token_button"),
              ) {
                Text("Save Read-Only", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              ForgeOutlinedButton(
                onClick = {
                  roTokenDraft = ""
                  onSaveReadOnlyToken("")
                },
                glowColor = StatusCoral,
                modifier = Modifier.weight(0.8f).testTag("clear_readonly_token_button"),
              ) {
                Text("Clear", maxLines = 1)
              }
            }
          }
        }
      }
    }

    // 2. Developer Mode PIN, Auto-Lock & Visibility
    item(key = "setup_pin") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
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
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            DeveloperAccessConfig.AUTO_LOCK_TIMEOUT_OPTIONS_MINUTES.forEach { minutes ->
              ForgeFilterChip(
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
                text = "Hides the Developer Studio card on launch; long-press the NextOS emblem to unlock.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            ForgeSwitch(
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
              if (admin.hasCustomPin) "Custom Keystore-encrypted PBKDF2-SHA256 PIN active"
              else "Using private build-time secret PIN hash (rotate in-app anytime)",
            badgeText = if (admin.hasCustomPin) "CUSTOM PIN" else "BUILD SECRET",
            initiallyExpanded = false,
            testTag = "setup_pin_rotation_toggle",
          ) {
            ForgeTextField(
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
              ForgeTextField(
                value = newPinInput,
                onValueChange = { newPinInput = it },
                label = { Text("New PIN (6+ chars)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.weight(1f).testTag("rotate_new_pin_input"),
              )
              ForgeTextField(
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
              ForgeButton(
                onClick = {
                  if (onRotatePin(currentPinInput, newPinInput, confirmPinInput)) {
                    currentPinInput = ""
                    newPinInput = ""
                    confirmPinInput = ""
                  }
                },
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.weight(1f).testTag("rotate_pin_submit_button"),
              ) {
                Text("Save Custom PIN", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              if (admin.hasCustomPin && DeveloperAccessConfig.hasBuildDefaultPin()) {
                ForgeOutlinedButton(
                  onClick = {
                    if (onResetPin(currentPinInput)) {
                      currentPinInput = ""
                      newPinInput = ""
                      confirmPinInput = ""
                    }
                  },
                  glowColor = StatusAmber,
                  contentPadding = PaddingValues(horizontal = 12.dp),
                  modifier = Modifier.weight(1f).testTag("reset_pin_default_button"),
                ) {
                  Text("Reset Default", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          ForgeOutlinedButton(
            onClick = onLockPortalNow,
            glowColor = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.fillMaxWidth().testTag("overview_lock_portal_button"),
          ) {
            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Lock Developer Mode Now", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }

    // 3. App Self-Update & Config Portability
    item(key = "setup_app_updates") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "3. App Updates & Config Sharing",
          subtitle = "Check NextOS self-updates (latest-apk) and export or import sanitized feed links",
        ) {
          CollapsibleSection(
            title = "NextOS App Updates (latest-apk)",
            subtitle =
              admin.selfUpdateInfo?.statusSummary
                ?: "Checks GitHub Releases for a newer NextOS APK without hidden installers",
            badgeText =
              if (admin.selfUpdateInfo?.hasNewerBuild == true) "UPDATE READY" else "PLAY SAFE",
            badgeColor =
              if (admin.selfUpdateInfo?.hasNewerBuild == true) StatusEmerald
              else MaterialTheme.colorScheme.primary,
            initiallyExpanded = false,
            testTag = "setup_app_update_toggle",
          ) {
            ForgeOutlinedButton(
              onClick = onCheckSelfUpdate,
              enabled = !admin.isCheckingSelfUpdate,
              modifier = Modifier.fillMaxWidth().testTag("check_self_update_button"),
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
                ForgeButton(
                  onClick = { onOpenExternalUrl(targetUrl) },
                  modifier = Modifier.fillMaxWidth().testTag("open_self_update_browser_button"),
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
            subtitle = "Zero-secret JSON snippet or nextos:// deep link (never includes PAT or PIN)",
            initiallyExpanded = false,
            testTag = "setup_share_config_toggle",
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ForgeOutlinedButton(
                onClick = {
                  clipboard.setText(AnnotatedString(onExportShareJson()))
                  onCopied("Sanitized feed JSON copied")
                },
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.weight(1f).testTag("copy_share_json_button"),
              ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              ForgeOutlinedButton(
                onClick = {
                  clipboard.setText(AnnotatedString(onExportShareLink()))
                  onCopied("Copied nextos:// deep link")
                },
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.weight(1f).testTag("copy_share_link_button"),
              ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy Link", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
            Spacer(modifier = Modifier.height(8.dp))
            ForgeTextField(
              value = shareImportInput,
              onValueChange = { shareImportInput = it },
              label = { Text("Paste Shared JSON or nextos://config?... Link") },
              minLines = 2,
              maxLines = 4,
              textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.fillMaxWidth().testTag("import_share_config_input"),
            )
            Spacer(modifier = Modifier.height(8.dp))
            ForgeButton(
              onClick = {
                if (onImportShareConfig(shareImportInput)) {
                  shareImportInput = ""
                }
              },
              enabled = shareImportInput.isNotBlank(),
              modifier = Modifier.fillMaxWidth().testTag("import_share_config_button"),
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
    item(key = "setup_ai") {
      val ai = admin.aiAssistant
      val aiStatusColor =
        when (ai.keyStatus) {
          AiKeyStatus.CONNECTED -> StatusEmerald
          AiKeyStatus.SAVED_UNVERIFIED -> StatusAmber
          AiKeyStatus.MISSING, AiKeyStatus.INVALID -> StatusCoral
        }
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "4. AI Assistant & Gemini API Key",
          subtitle = "Uses the official Gemini API endpoint by default — just paste your API key (encrypted on-device)",
          accentColor = aiStatusColor,
          trailing = {
            StatusBadge(text = ai.keyStatus.label, color = aiStatusColor)
          },
        ) {
          Text(
            text = ai.keyStatusMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(6.dp))
          StatusBadge(
            text = "Endpoint: Official Gemini API (${ai.modelSelectionMode.label} routing)",
            color = StatusEmerald,
          )
          Spacer(modifier = Modifier.height(8.dp))
          ForgeTextField(
            value = ai.apiKeyInput,
            onValueChange = onAiApiKeyChange,
            label = { Text("Gemini API Key (Encrypted Locally)") },
            placeholder = { Text("Paste your AI Studio Gemini API key") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
            visualTransformation =
              if (ai.showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              ForgeIconButton(
                onClick = onToggleShowAiApiKey,
                glowColor = aiStatusColor,
                modifier = Modifier.testTag("setup_ai_toggle_key"),
              ) {
                Icon(
                  imageVector =
                    if (ai.showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                  contentDescription = if (ai.showApiKey) "Hide Gemini key" else "Show Gemini key",
                )
              }
            },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
            glowColor = aiStatusColor,
            modifier = Modifier.fillMaxWidth().testTag("setup_ai_key_input"),
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeButton(
              onClick = onSaveAndTestAiApiKey,
              enabled = !ai.isTestingKey,
              glowColor = aiStatusColor,
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(1.1f).testTag("setup_ai_save_test_button"),
            ) {
              Text(if (ai.isTestingKey) "Testing..." else "Save & Test", maxLines = 1)
            }
            ForgeOutlinedButton(
              onClick = onClearAiApiKey,
              enabled =
                !ai.isTestingKey &&
                  (ai.hasSavedApiKey || ai.apiKeyInput.isNotBlank()),
              glowColor = StatusCoral,
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(0.75f).testTag("setup_ai_clear_button"),
            ) {
              Text("Clear", maxLines = 1)
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          ForgeOutlinedButton(
            onClick = { onNavigateSection(DeveloperSection.ASSISTANT) },
            glowColor = MaterialTheme.colorScheme.secondary,
            contentPadding = PaddingValues(horizontal = 10.dp),
            modifier = Modifier.fillMaxWidth().testTag("setup_open_ai_tab_button"),
          ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Open AI Assistant", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }

    if (manifestSyncCard != null) {
      item(key = "setup_manifest_sync_json") {
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          manifestSyncCard()
        }
      }
    }

    item(key = "setup_diagnostics") {
      val verdict = diagnosticClassification?.verdict ?: RootCauseVerdict.UNKNOWN
      val diagAccent =
        when (verdict) {
          RootCauseVerdict.HEALTHY -> StatusEmerald
          RootCauseVerdict.GITHUB_ISSUE -> StatusCoral
          RootCauseVerdict.APP_ISSUE, RootCauseVerdict.BOTH -> StatusAmber
          RootCauseVerdict.UNKNOWN -> MaterialTheme.colorScheme.primary
        }
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "6. Live Logs & Root Cause (Admin Only)",
          subtitle = "Inspect ETag, rate-limit headers, HTTP status & verdicts. PATs, keys, emails & private repo URLs are masked as ***.",
          accentColor = diagAccent,
          badges = {
            StatusBadge(text = verdict.code, color = diagAccent)
            StatusBadge(text = "$diagnosticLogCount events", color = MaterialTheme.colorScheme.primary)
          },
          trailing = {
            Icon(Icons.Filled.BugReport, contentDescription = null, tint = diagAccent)
          },
        ) {
          diagnosticClassification?.let { cls ->
            Text(
              text = cls.summaryEn,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeButton(
              onClick = onOpenDiagnostics,
              glowColor = diagAccent,
              modifier = Modifier.testTag("setup_open_diagnostics_button"),
            ) {
              Icon(Icons.Filled.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Open Live Logs")
            }
            ForgeOutlinedButton(
              onClick = {
                val report = onBuildDiagnosticReport()
                clipboard.setText(AnnotatedString(report))
                onCopied("Diagnostic report copied (masked as ***).")
              },
              modifier = Modifier.testTag("setup_copy_diagnostics_button"),
            ) {
              Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Copy Diagnostic Report")
            }
            ForgeOutlinedButton(
              onClick = {
                val report = onBuildDiagnosticReport()
                val sendIntent =
                  Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "NextOS Admin Diagnostic Report")
                    putExtra(Intent.EXTRA_TEXT, report)
                  }
                context.startActivity(Intent.createChooser(sendIntent, "Export Diagnostic Report"))
              },
              modifier = Modifier.testTag("setup_export_diagnostics_button"),
            ) {
              Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Export")
            }
            ForgeOutlinedButton(
              onClick = {
                val bundle = onBuildDiagnosticBundle()
                clipboard.setText(AnnotatedString(bundle))
                onCopied("Redacted Diagnostic Bundle copied.")
              },
              modifier = Modifier.testTag("setup_export_bundle_v5_button"),
            ) {
              Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Diagnostic Bundle")
            }
            ForgeOutlinedButton(
              onClick = {
                onClearDiagnostics()
                onCopied("Admin diagnostic logs cleared.")
              },
              glowColor = StatusCoral,
              modifier = Modifier.testTag("setup_clear_diagnostics_button"),
            ) {
              Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Clear")
            }
          }
        }
      }
    }

    item(key = "setup_security_network_profile") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SecurityNetworkConfigCard(
          uiState = uiState,
          onCopied = onCopied,
        )
      }
    }

    item(key = "setup_next") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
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
