package com.example.ui.developer_portal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.example.data.ai.AiAssistantUiState
import com.example.data.ai.AiChatMessage
import com.example.data.ai.AiChatRole
import com.example.data.ai.AiConfirmationImpact
import com.example.data.ai.AiKeyStatus
import com.example.data.ai.AiMemoryCategory
import com.example.data.ai.AiPendingConfirmation
import com.example.ui.OtaForgeUiState
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.GlowingRippleOrb
import com.example.ui.components.KeyValueChip
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusViolet
import com.example.ui.theme.forgePressScale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperAiAssistantScreen(
  uiState: OtaForgeUiState,
  onApiKeyChange: (String) -> Unit,
  onToggleShowApiKey: () -> Unit,
  onSelectModel: (String) -> Unit,
  onSaveAndTestKey: () -> Unit,
  onClearKey: () -> Unit,
  onSendMessage: (String) -> Unit,
  onRefreshAudit: () -> Unit,
  onConfirmAction: (String) -> Unit,
  onCancelAction: (String) -> Unit,
  onAddMemory: (AiMemoryCategory, String, String, String) -> Unit,
  onDeleteMemory: (String) -> Unit,
  onClearChat: () -> Unit,
  onOpenExternalUrl: (String) -> Unit,
  onCopied: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val clipboard = LocalClipboardManager.current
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
        Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
          LiquidGlassSurface(
            shape = RoundedCornerShape(18.dp),
            glowColor = statusColor,
            accentHighlighted = true,
            contentPadding = 16.dp,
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
                    text = "OTA Forge AI Agent",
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
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = "How to get & connect your Gemini API key:",
                      style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                      text =
                        "1. Open Google AI Studio (aistudio.google.com) and tap 'Get API key' -> 'Create API key'.\n" +
                          "2. Paste your key below and tap 'Save & Test' (stored encrypted locally via Android Keystore).\n" +
                          "3. Without a key or while offline, local status audits, memory, and all manual Developer tabs still work.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      OutlinedButton(
                        onClick = { onOpenExternalUrl("https://aistudio.google.com/apikey") },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.weight(1f).height(44.dp).testTag("ai_open_aistudio_button"),
                      ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Get Key in AI Studio", maxLines = 1, overflow = TextOverflow.Ellipsis)
                      }
                      OutlinedButton(
                        onClick = {
                          clipboard.setText(AnnotatedString("https://aistudio.google.com/apikey"))
                          onCopied("Copied Google AI Studio URL")
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.height(44.dp).testTag("ai_copy_aistudio_url"),
                      ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy AI Studio URL", modifier = Modifier.size(16.dp))
                      }
                    }
                  }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                  value = ai.apiKeyInput,
                  onValueChange = onApiKeyChange,
                  label = { Text("Gemini API Key") },
                  placeholder = { Text("Paste AIza... key here") },
                  singleLine = true,
                  leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
                  visualTransformation =
                    if (ai.showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                  trailingIcon = {
                    IconButton(
                      onClick = onToggleShowApiKey,
                      modifier = Modifier.size(48.dp).testTag("ai_toggle_show_key"),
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

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text = "Model (Active Default: models/${AiAssistantUiState.DEFAULT_GEMINI_MODEL})",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val normalizedModel = AiAssistantUiState.normalizeModelId(ai.selectedModel)
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  AiAssistantUiState.SUPPORTED_MODELS.forEach { modelId ->
                    FilterChip(
                      selected = normalizedModel == modelId,
                      onClick = { onSelectModel(modelId) },
                      label = { Text(modelId, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily)) },
                    )
                  }
                }

                Spacer(modifier = Modifier.height(8.dp))
                val saveInteraction = remember { MutableInteractionSource() }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Button(
                    onClick = onSaveAndTestKey,
                    enabled = !ai.isTestingKey,
                    shape = RoundedCornerShape(10.dp),
                    interactionSource = saveInteraction,
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier =
                      Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .forgePressScale(saveInteraction, enabled = !ai.isTestingKey)
                        .testTag("ai_save_test_key_button"),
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
                  OutlinedButton(
                    onClick = onClearKey,
                    enabled = !ai.isTestingKey && (ai.hasSavedApiKey || ai.apiKeyInput.isNotBlank()),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.weight(0.8f).height(48.dp).testTag("ai_clear_key_button"),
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
        Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
          SectionCard(
            title = "Proactive Readiness Audit & Gaps",
            subtitle = "Live check of devices, regions, missing fields, delta fallbacks & repo sync",
            trailing = {
              IconButton(
                onClick = onRefreshAudit,
                modifier = Modifier.size(48.dp).testTag("ai_refresh_audit_button"),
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
        Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
          var selectedCategory by remember { mutableStateOf(AiMemoryCategory.SCHEDULE) }
          var memTitle by remember { mutableStateOf("") }
          var memContent by remember { mutableStateOf("") }
          var memDue by remember { mutableStateOf("") }

          SectionCard(
            title = "Team Memory, Release Plans & Reminders",
            subtitle = "Persisted locally across sessions and shared automatically with your AI Agent",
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
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                AiMemoryCategory.entries.forEach { cat ->
                  FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat.label) },
                  )
                }
              }
              Spacer(modifier = Modifier.height(6.dp))
              OutlinedTextField(
                value = memTitle,
                onValueChange = { memTitle = it },
                label = { Text("Title (e.g. EU Canary Wave)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("ai_memory_title_input"),
              )
              Spacer(modifier = Modifier.height(6.dp))
              OutlinedTextField(
                value = memContent,
                onValueChange = { memContent = it },
                label = { Text("Plan / Instruction / Reminder Details") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("ai_memory_content_input"),
              )
              Spacer(modifier = Modifier.height(6.dp))
              OutlinedTextField(
                value = memDue,
                onValueChange = { memDue = it },
                label = { Text("Target Date/Time (Optional, e.g. 2026-12-20)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                modifier = Modifier.fillMaxWidth().testTag("ai_memory_due_input"),
              )
              Spacer(modifier = Modifier.height(8.dp))
              Button(
                onClick = {
                  onAddMemory(selectedCategory, memTitle, memContent, memDue)
                  memTitle = ""
                  memContent = ""
                  memDue = ""
                },
                enabled = memTitle.isNotBlank() || memContent.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_add_memory_button"),
              ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save to Persistent Memory")
              }

              if (ai.memories.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  ai.memories.forEach { mem ->
                    Surface(
                      shape = RoundedCornerShape(12.dp),
                      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Row(
                        modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Icon(
                          imageVector = Icons.Filled.Bookmark,
                          contentDescription = null,
                          tint = StatusViolet,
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
                              color = StatusAmber,
                            )
                          }
                          Text(
                            text = mem.content,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        }
                        IconButton(
                          onClick = { onDeleteMemory(mem.id) },
                          modifier = Modifier.size(48.dp),
                        ) {
                          Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete memory",
                            tint = StatusCoral,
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
        Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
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
              OutlinedButton(
                onClick = onClearChat,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.height(34.dp).testTag("ai_clear_chat_button"),
              ) {
                Text("Clear Chat", style = MaterialTheme.typography.labelSmall)
              }
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            quickPrompts.forEach { suggestion ->
              AssistChip(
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
          Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
            LiquidGlassSurface(
              shape = RoundedCornerShape(16.dp),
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
        items(ai.messages, key = { it.id }) { message ->
          Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
            AiChatBubbleRow(
              message = message,
              onConfirm = onConfirmAction,
              onCancel = onCancelAction,
            )
          }
        }
      }

      item {
        AnimatedVisibility(visible = ai.isThinking) {
          Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
            LiquidGlassSurface(
              shape = RoundedCornerShape(14.dp),
              glowColor = MaterialTheme.colorScheme.primary,
              contentPadding = 12.dp,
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
      shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
      glowColor = MaterialTheme.colorScheme.primary,
      contentPadding = 12.dp,
      modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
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
        Button(
          onClick = {
            val text = promptInput.trim()
            if (text.isNotEmpty()) {
              promptInput = ""
              onSendMessage(text)
            }
          },
          enabled = promptInput.isNotBlank() && !ai.isThinking,
          shape = RoundedCornerShape(14.dp),
          interactionSource = sendInteraction,
          contentPadding = PaddingValues(0.dp),
          modifier =
            Modifier
              .size(52.dp)
              .forgePressScale(sendInteraction, enabled = promptInput.isNotBlank() && !ai.isThinking)
              .testTag("ai_send_button"),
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
      shape = RoundedCornerShape(16.dp),
      glowColor = glow,
      accentHighlighted = isUser,
      contentPadding = 12.dp,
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
                else -> "OTA Forge AI Agent"
              },
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = glow,
          )
          if (message.timestampLabel.isNotBlank()) {
            Text(
              text = message.timestampLabel,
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
  val accent =
    when (confirmation.impact) {
      AiConfirmationImpact.KILL_SWITCH -> StatusCoral
      AiConfirmationImpact.DESTRUCTIVE -> StatusCoral
      AiConfirmationImpact.LIVE_COMMIT -> StatusAmber
    }
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = accent.copy(alpha = 0.12f),
    border = BorderStroke(1.2.dp, accent.copy(alpha = 0.55f)),
    modifier = Modifier.fillMaxWidth().testTag("ai_confirm_card_${confirmation.id}"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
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
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = StatusEmerald.copy(alpha = 0.15f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StatusEmerald, modifier = Modifier.size(16.dp))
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
          Button(
            onClick = onConfirm,
            colors = ButtonDefaults.buttonColors(containerColor = accent),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("ai_confirm_execute_${confirmation.id}"),
          ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Confirm & Execute", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          OutlinedButton(
            onClick = onCancel,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.weight(0.75f).height(48.dp).testTag("ai_confirm_cancel_${confirmation.id}"),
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
