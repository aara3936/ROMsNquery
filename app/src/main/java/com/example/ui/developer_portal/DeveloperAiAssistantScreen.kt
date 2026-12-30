package com.example.ui.developer_portal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ai.AiAssistantUiState
import com.example.data.ai.AiChatMessage
import com.example.data.ai.AiChatRole
import com.example.data.ai.AiConfirmationImpact
import com.example.data.ai.AiKeyStatus
import com.example.data.ai.AiMemoryCategory
import com.example.data.ai.AiModelSelectionMode
import com.example.data.ai.AiPendingConfirmation
import com.example.ui.NextOsUiState
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.ForgeAssistChip
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeTextField
import com.example.ui.components.GlowingRippleOrb
import com.example.ui.components.KeyValueChip
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusViolet
import com.example.ui.theme.adaptiveSemanticInk
import com.example.ui.theme.forgeCollapseExit
import com.example.ui.theme.forgeExpandEnter
import com.example.ui.theme.forgeItemMotion

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperAiAssistantScreen(
  uiState: NextOsUiState,
  onApiKeyChange: (String) -> Unit,
  onApiBaseUrlChange: (String) -> Unit,
  onToggleShowApiKey: () -> Unit,
  onSelectModel: (String) -> Unit,
  onSelectModelMode: (AiModelSelectionMode) -> Unit,
  onSaveAndTestKey: () -> Unit,
  onClearKey: () -> Unit,
  onSendMessage: (String) -> Unit,
  onRefreshAudit: () -> Unit,
  onConfirmAction: (String) -> Unit,
  onCancelAction: (String) -> Unit,
  onAddMemory: (AiMemoryCategory, String, String, String) -> Unit,
  onDeleteMemory: (String) -> Unit,
  onClearChat: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  val ai = uiState.admin.aiAssistant
  val config = uiState.gitHubConfig
  var promptInput by remember { mutableStateOf("") }

  val statusColor =
    when (ai.keyStatus) {
      AiKeyStatus.CONNECTED -> StatusEmerald
      AiKeyStatus.SAVED_UNVERIFIED -> StatusAmber
      AiKeyStatus.MISSING, AiKeyStatus.INVALID -> StatusCoral
    }

  val quickPrompts =
    listOf(
      "Audit gaps & missing fields",
      "Which regions are updated vs pending?",
      "Scan repo tree & check drift",
      "Report release download counts",
      "Check staged drafts & rollout waves",
      "Show saved team plans & reminders",
    )

  Column(
    modifier = modifier.fillMaxSize(),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    LazyColumn(
      modifier = Modifier.weight(1f).fillMaxWidth(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // 1. Hero Header + API Key Setup
      item {
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          LiquidGlassSurface(
            shape = ForgeShapeTokens.Large,
            cornerRadius = ForgeCornerRadius.Large,
            glowColor = statusColor,
            accentHighlighted = true,
            contentPadding = 18.dp,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                GlowingRippleOrb(
                  glowColor = statusColor,
                  isActivePulse = ai.isThinking || ai.keyStatus == AiKeyStatus.CONNECTED,
                  size = 54.dp,
                ) {
                  Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = "Developer AI Agent",
                    tint = statusColor,
                    modifier = Modifier.size(22.dp),
                  )
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "NextOS AI Studio",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "Full developer workflow, gap detection, release planning & memory (${config.owner}/${config.repo})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                StatusBadge(text = ai.keyStatus.label, color = statusColor)
              }

              CollapsibleSection(
                title = "Gemini API Key Setup & Instructions",
                subtitle = ai.keyStatusMessage,
                badgeText = ai.keyStatus.label.uppercase(),
                badgeColor = statusColor,
                initiallyExpanded = ai.keyStatus != AiKeyStatus.CONNECTED,
                testTag = "ai_key_setup_toggle",
              ) {
                LiquidGlassSurface(
                  shape = ForgeShapeTokens.Medium,
                  cornerRadius = ForgeCornerRadius.Medium,
                  glowColor = MaterialTheme.colorScheme.primary,
                  contentPadding = 14.dp,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Filled.Language,
                        contentDescription = null,
                        tint = StatusEmerald,
                        modifier = Modifier.size(16.dp),
                      )
                      Text(
                        text = "Official Gemini API Endpoint (Built-In Default)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                      )
                    }
                    Text(
                      text =
                        "1. Paste your AI Studio Gemini API key below — no backend URL needed.\n" +
                          "2. Tap 'Save & Test' to encrypt the key via Android Keystore and detect which models work.\n" +
                          "3. Choose Auto (picks a working model automatically) or Manual (locks to your exact choice).",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }

                Spacer(modifier = Modifier.height(10.dp))
                ForgeTextField(
                  value = ai.apiKeyInput,
                  onValueChange = onApiKeyChange,
                  label = { Text("Gemini API Key (Encrypted Locally)") },
                  placeholder = { Text("Paste your AI Studio Gemini API key") },
                  singleLine = true,
                  leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
                  visualTransformation =
                    if (ai.showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                  trailingIcon = {
                    ForgeIconButton(
                      onClick = onToggleShowApiKey,
                      modifier = Modifier.testTag("ai_toggle_show_key"),
                    ) {
                      Icon(
                        imageVector =
                          if (ai.showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (ai.showApiKey) "Hide API key" else "Show API key",
                      )
                    }
                  },
                  textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                  modifier = Modifier.fillMaxWidth().testTag("ai_api_key_input"),
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = "Routing Mode",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                  )
                  FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AiModelSelectionMode.entries.forEach { mode ->
                      ForgeFilterChip(
                        selected = ai.modelSelectionMode == mode,
                        onClick = { onSelectModelMode(mode) },
                        label = { Text(mode.label, maxLines = 1) },
                        modifier = Modifier.testTag("ai_mode_${mode.wireValue}"),
                      )
                    }
                  }
                }
                Text(
                  text =
                    if (ai.modelSelectionMode == AiModelSelectionMode.AUTO) {
                      "Auto mode checks working models on your key and falls back safely if one is unavailable."
                    } else {
                      "Manual mode strictly sends every prompt to your selected model without switching."
                    },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text = "Select Model",
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
                val normalizedModel = AiAssistantUiState.normalizeModelId(ai.selectedModel)
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  AiAssistantUiState.MODEL_OPTIONS.forEach { opt ->
                    val discovered = ai.availableModels.isNotEmpty()
                    val isAvailableOnKey = opt.id in ai.availableModels
                    val isVerified = ai.verifiedWorkingModel == opt.id
                    val dotLabel =
                      when {
                        isVerified -> "✓ "
                        discovered && isAvailableOnKey -> "• "
                        discovered && !isAvailableOnKey -> "! "
                        else -> ""
                      }
                    ForgeFilterChip(
                      selected = normalizedModel == opt.id,
                      onClick = { onSelectModel(opt.id) },
                      glowColor =
                        when {
                          isVerified -> StatusEmerald
                          discovered && !isAvailableOnKey -> StatusAmber
                          else -> MaterialTheme.colorScheme.primary
                        },
                      label = {
                        Text(
                          "$dotLabel${opt.displayName}",
                          style = MaterialTheme.typography.labelSmall,
                          maxLines = 1,
                        )
                      },
                      modifier = Modifier.testTag("ai_model_${opt.id}"),
                    )
                  }
                }

                if (ai.lastModelStatusNote.isNotBlank() || ai.verifiedWorkingModel.isNotBlank()) {
                  Spacer(modifier = Modifier.height(6.dp))
                  val noteText =
                    listOfNotNull(
                      ai.verifiedWorkingModel.takeIf { it.isNotBlank() }?.let {
                        "Working: ${AiAssistantUiState.displayNameFor(it)}"
                      },
                      ai.lastModelStatusNote.takeIf { it.isNotBlank() },
                    ).joinToString(" • ")
                  StatusBadge(
                    text = noteText,
                    color = if (ai.verifiedWorkingModel.isNotBlank()) StatusEmerald else StatusAmber,
                  )
                }

                Spacer(modifier = Modifier.height(10.dp))
                val saveInteraction = remember { MutableInteractionSource() }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  ForgeButton(
                    onClick = onSaveAndTestKey,
                    enabled = !ai.isTestingKey,
                    interactionSource = saveInteraction,
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.weight(1.2f).testTag("ai_save_test_key_button"),
                  ) {
                    if (ai.isTestingKey) {
                      CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("Testing...", maxLines = 1)
                    } else {
                      Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("Save & Test", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                  }
                  ForgeOutlinedButton(
                    onClick = onClearKey,
                    enabled =
                      !ai.isTestingKey &&
                        (ai.hasSavedApiKey || ai.apiKeyInput.isNotBlank()),
                    glowColor = StatusCoral,
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.weight(0.8f).testTag("ai_clear_key_button"),
                  ) {
                    Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Clear", maxLines = 1)
                  }
                }
              }
            }
          }
        }
      }

      // 2. Proactive Audit & Gap Detection
      item {
        val report = ai.auditReport
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          SectionCard(
            title = "Proactive Readiness Audit & Gaps",
            subtitle = "Live check of devices, regions, missing fields, delta fallbacks & repo sync",
            trailing = {
              ForgeIconButton(
                onClick = onRefreshAudit,
                modifier = Modifier.testTag("ai_refresh_audit_button"),
              ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh Workspace Audit")
              }
            },
          ) {
            if (report != null) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                KeyValueChip("Ready", "${report.completedItems.size}", Modifier.weight(1f))
                KeyValueChip("Pending/Gaps", "${report.pendingOrMissingItems.size}", Modifier.weight(1f))
                KeyValueChip("Memories", "${ai.memories.size}", Modifier.weight(1f))
              }
              Spacer(modifier = Modifier.height(10.dp))
              CollapsibleSection(
                title = "Inspect Audit Details & Region Coverage",
                subtitle =
                  report.recommendedNextActions.firstOrNull() ?: "Tap to inspect completed vs missing items",
                badgeText =
                  if (report.pendingOrMissingItems.isEmpty()) "ALL CLEAR"
                  else "${report.pendingOrMissingItems.size} GAP(S)",
                badgeColor = if (report.pendingOrMissingItems.isEmpty()) StatusEmerald else StatusAmber,
                initiallyExpanded = false,
                testTag = "ai_audit_details_toggle",
              ) {
                if (report.pendingOrMissingItems.isNotEmpty()) {
                  Text(
                    text = "Pending / Missing:",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = StatusAmber,
                  )
                  report.pendingOrMissingItems.forEach { item ->
                    Text(
                      text = "• $item",
                      style = MaterialTheme.typography.bodySmall,
                      modifier = Modifier.padding(vertical = 2.dp),
                    )
                  }
                  Spacer(modifier = Modifier.height(8.dp))
                }
                if (report.regionCoverageSummary.isNotEmpty()) {
                  Text(
                    text = "Regional Rollout Status:",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                  )
                  report.regionCoverageSummary.forEach { item ->
                    Text(
                      text = "• $item",
                      style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                      modifier = Modifier.padding(vertical = 2.dp),
                    )
                  }
                  Spacer(modifier = Modifier.height(8.dp))
                }
                if (report.completedItems.isNotEmpty()) {
                  Text(
                    text = "Completed:",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = StatusEmerald,
                  )
                  report.completedItems.forEach { item ->
                    Text(
                      text = "✓ $item",
                      style = MaterialTheme.typography.bodySmall,
                      modifier = Modifier.padding(vertical = 2.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }

      // 3. Persistent Team Memory, Release Plans & Reminders
      item {
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          var selectedCategory by rememberSaveable { mutableStateOf(AiMemoryCategory.SCHEDULE) }
          var memTitle by rememberSaveable { mutableStateOf("") }
          var memContent by rememberSaveable { mutableStateOf("") }
          var memDue by rememberSaveable { mutableStateOf("") }

          SectionCard(
            title = "Team Memory, Release Plans & Reminders",
            subtitle = "Persisted locally across sessions and shared automatically with your AI Agent",
            accentColor = StatusViolet,
            trailing = {
              StatusBadge(text = "${ai.memories.size} Saved", color = StatusViolet)
            },
          ) {
            CollapsibleSection(
              title = "Manage Notes, Schedules & Standing Instructions",
              subtitle =
                if (ai.memories.isEmpty()) "Save a release schedule, instruction, or reminder"
                else "Latest: ${ai.memories.first().title}",
              initiallyExpanded = false,
              testTag = "ai_memory_toggle",
            ) {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                AiMemoryCategory.entries.forEach { cat ->
                  ForgeFilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    glowColor = StatusViolet,
                    label = { Text(cat.label) },
                  )
                }
              }
              Spacer(modifier = Modifier.height(6.dp))
              ForgeTextField(
                value = memTitle,
                onValueChange = { memTitle = it },
                label = { Text("Title (e.g. EU Canary Wave)") },
                singleLine = true,
                glowColor = StatusViolet,
                modifier = Modifier.fillMaxWidth().testTag("ai_memory_title_input"),
              )
              Spacer(modifier = Modifier.height(6.dp))
              ForgeTextField(
                value = memContent,
                onValueChange = { memContent = it },
                label = { Text("Plan / Instruction / Reminder Details") },
                minLines = 2,
                maxLines = 4,
                glowColor = StatusViolet,
                modifier = Modifier.fillMaxWidth().testTag("ai_memory_content_input"),
              )
              Spacer(modifier = Modifier.height(6.dp))
              ForgeTextField(
                value = memDue,
                onValueChange = { memDue = it },
                label = { Text("Target Date/Time (Optional, e.g. 2026-12-20)") },
                singleLine = true,
                glowColor = StatusViolet,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                modifier = Modifier.fillMaxWidth().testTag("ai_memory_due_input"),
              )
              Spacer(modifier = Modifier.height(8.dp))
              ForgeButton(
                onClick = {
                  onAddMemory(selectedCategory, memTitle, memContent, memDue)
                  memTitle = ""
                  memContent = ""
                  memDue = ""
                },
                enabled = memTitle.isNotBlank() || memContent.isNotBlank(),
                glowColor = StatusViolet,
                modifier = Modifier.fillMaxWidth().testTag("ai_add_memory_button"),
              ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save to Persistent Memory")
              }

              if (ai.memories.isNotEmpty()) {
                val isDarkTheme = MaterialTheme.colorScheme.background.red < 0.2f
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  ai.memories.forEach { mem ->
                    LiquidGlassSurface(
                      shape = ForgeShapeTokens.Small,
                      cornerRadius = ForgeCornerRadius.Small,
                      glowColor = StatusViolet,
                      contentPadding = 10.dp,
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                          imageVector = Icons.Filled.Bookmark,
                          contentDescription = null,
                          tint = adaptiveSemanticInk(StatusViolet, isDarkTheme),
                          modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                          Text(
                            text = "[${mem.category.label}] ${mem.title}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                          )
                          if (mem.dueDateIso.isNotBlank()) {
                            Text(
                              text = "Target: ${mem.dueDateIso}",
                              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                              color = adaptiveSemanticInk(StatusAmber, isDarkTheme),
                            )
                          }
                          Text(
                            text = mem.content,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        }
                        ForgeIconButton(
                          onClick = { onDeleteMemory(mem.id) },
                          glowColor = StatusCoral,
                        ) {
                          Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete memory",
                            tint = adaptiveSemanticInk(StatusCoral, isDarkTheme),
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

      // 4. Quick Prompt Suggestions
      item {
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Quick Agent Commands",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            )
            if (ai.messages.isNotEmpty()) {
              ForgeOutlinedButton(
                onClick = onClearChat,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("ai_clear_chat_button"),
              ) {
                Text("Clear Chat", style = MaterialTheme.typography.labelSmall)
              }
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            quickPrompts.forEach { suggestion ->
              ForgeAssistChip(
                onClick = { onSendMessage(suggestion) },
                enabled = !ai.isThinking,
                label = { Text(suggestion, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }
        }
      }

      // 5. Chat Conversation & Confirmation Cards
      if (ai.messages.isEmpty()) {
        item {
          Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
            LiquidGlassSurface(
              shape = ForgeShapeTokens.Medium,
              cornerRadius = ForgeCornerRadius.Medium,
              glowColor = MaterialTheme.colorScheme.primary,
              contentPadding = 16.dp,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.FactCheck,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(28.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(
                    text = "Ready to manage devices, drafts, rollouts & GitHub",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  )
                  Text(
                    text =
                      "Ask me to create/edit devices, pull or compare regions, draft OTA manifests, report download counts, scan releases/**, remember release plans, or prepare commits/kill-switches (always asking your confirmation before live writes).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      } else {
        itemsIndexed(ai.messages, key = { index, message -> "ai-msg-$index-${message.id}" }) { _, message ->
          Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
            AiChatBubbleRow(
              message = message,
              onConfirm = onConfirmAction,
              onCancel = onCancelAction,
            )
          }
        }
      }

      item {
        AnimatedVisibility(
          visible = ai.isThinking,
          enter = forgeExpandEnter(reducedMotion),
          exit = forgeCollapseExit(reducedMotion),
          modifier = forgeItemMotion(reducedMotion),
        ) {
          Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
            LiquidGlassSurface(
              shape = ForgeShapeTokens.Medium,
              cornerRadius = ForgeCornerRadius.Medium,
              glowColor = MaterialTheme.colorScheme.primary,
              accentHighlighted = true,
              contentPadding = 14.dp,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                  text = ai.activeToolStatus ?: "Thinking...",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }
    }

    // Bottom Prompt Input Bar
    LiquidGlassSurface(
      shape = ForgeShapeTokens.SheetTop,
      cornerRadius = ForgeCornerRadius.Large,
      glowColor = MaterialTheme.colorScheme.primary,
      accentHighlighted = true,
      contentPadding = 14.dp,
      modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ForgeTextField(
          value = promptInput,
          onValueChange = { promptInput = it },
          placeholder = {
            Text(
              if (ai.hasSavedApiKey) "Ask AI Agent to audit, draft, scan, or schedule..."
              else "Ask for local audit, region status, downloads, or memory...",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          minLines = 1,
          maxLines = 3,
          modifier = Modifier.weight(1f).testTag("ai_prompt_input"),
        )
        val sendInteraction = remember { MutableInteractionSource() }
        ForgeButton(
          onClick = {
            val text = promptInput.trim()
            if (text.isNotEmpty()) {
              promptInput = ""
              onSendMessage(text)
            }
          },
          enabled = promptInput.isNotBlank() && !ai.isThinking,
          shape = ForgeShapeTokens.Small,
          cornerRadius = ForgeCornerRadius.Small,
          interactionSource = sendInteraction,
          contentPadding = PaddingValues(0.dp),
          modifier = Modifier.size(52.dp).testTag("ai_send_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Send,
            contentDescription = "Send prompt to AI Agent",
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiChatBubbleRow(
  message: AiChatMessage,
  onConfirm: (String) -> Unit,
  onCancel: (String) -> Unit,
) {
  val isUser = message.role == AiChatRole.USER
  Box(
    modifier = Modifier.fillMaxWidth(),
    contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart,
  ) {
    val glow =
      when {
        isUser -> MaterialTheme.colorScheme.primary
        message.isLocalFallback -> StatusAmber
        else -> StatusEmerald
      }
    LiquidGlassSurface(
      shape = ForgeShapeTokens.Medium,
      cornerRadius = ForgeCornerRadius.Medium,
      glowColor = glow,
      accentHighlighted = isUser,
      contentPadding = 14.dp,
      modifier = Modifier.fillMaxWidth(if (isUser) 0.88f else 0.96f),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text =
              when {
                isUser -> "Developer"
                message.isLocalFallback -> "Local Audit Fallback"
                else -> "NextOS AI Studio"
              },
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = glow,
          )
          if (message.timestampLabel.isNotBlank() || message.modelUsed.isNotBlank()) {
            Text(
              text =
                listOf(message.modelUsed, message.timestampLabel)
                  .filter { it.isNotBlank() }
                  .joinToString(" • "),
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        if (message.toolBadges.isNotEmpty()) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            message.toolBadges.forEach { badge ->
              StatusBadge(text = badge, color = MaterialTheme.colorScheme.secondary)
            }
          }
        }

        Text(
          text = message.text,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )

        message.pendingConfirmation?.let { conf ->
          AiConfirmationCard(
            confirmation = conf,
            onConfirm = { onConfirm(conf.id) },
            onCancel = { onCancel(conf.id) },
          )
        }
      }
    }
  }
}

@Composable
private fun AiConfirmationCard(
  confirmation: AiPendingConfirmation,
  onConfirm: () -> Unit,
  onCancel: () -> Unit,
) {
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val accent =
    when (confirmation.impact) {
      AiConfirmationImpact.KILL_SWITCH -> StatusCoral
      AiConfirmationImpact.DESTRUCTIVE -> StatusCoral
      AiConfirmationImpact.LIVE_COMMIT -> StatusAmber
    }
  val inkAccent = adaptiveSemanticInk(accent, isDark)
  LiquidGlassSurface(
    shape = ForgeShapeTokens.Medium,
    cornerRadius = ForgeCornerRadius.Medium,
    glowColor = accent,
    accentHighlighted = true,
    contentPadding = 14.dp,
    modifier = Modifier.fillMaxWidth().testTag("ai_confirm_card_${confirmation.id}"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = inkAccent, modifier = Modifier.size(18.dp))
        Text(
          text = confirmation.title,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
        StatusBadge(text = confirmation.impact.label, color = accent)
      }
      Text(
        text = confirmation.targetScope,
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = confirmation.summary,
        style = MaterialTheme.typography.bodySmall,
      )

      if (confirmation.isResolved) {
        LiquidGlassSurface(
          shape = ForgeShapeTokens.ExtraSmall,
          cornerRadius = ForgeCornerRadius.ExtraSmall,
          glowColor = StatusEmerald,
          contentPadding = 10.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              Icons.Filled.CheckCircle,
              contentDescription = null,
              tint = adaptiveSemanticInk(StatusEmerald, isDark),
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = confirmation.resolvedOutcome ?: "Resolved",
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ForgeButton(
            onClick = onConfirm,
            glowColor = accent,
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.weight(1f).testTag("ai_confirm_execute_${confirmation.id}"),
          ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Confirm & Execute", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          ForgeOutlinedButton(
            onClick = onCancel,
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.weight(0.75f).testTag("ai_confirm_cancel_${confirmation.id}"),
          ) {
            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Cancel", maxLines = 1)
          }
        }
      }
    }
  }
}
