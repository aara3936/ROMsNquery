package com.example.ui

import com.example.data.ai.AiAssistantUiState
import com.example.data.ai.AiAuditGapReport
import com.example.data.ai.AiChatMessage
import com.example.data.ai.AiChatRole
import com.example.data.ai.AiConfirmationImpact
import com.example.data.ai.AiKeyStatus
import com.example.data.ai.AiMemoryCategory
import com.example.data.ai.AiMemoryItem
import com.example.data.ai.AiModelSelectionMode
import com.example.data.ai.AiPendingConfirmation
import com.example.data.ai.GeminiAgentClient
import com.example.data.json.OtaJsonCodec
import com.example.data.json.OtaJsonSchemaValidator
import com.example.data.model.BootloaderRequirement
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.NetworkPolicy
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.model.ScheduleMode
import com.example.data.network.GitHubOtaClient
import com.example.data.security.SecureConfigStore
import com.example.domain.OtaAuditEngine
import com.example.domain.OtaResolver
import com.example.domain.UpdateResolution
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

interface AiViewModelBridge {
  fun currentState(): NextOsUiState
  fun updateAdminState(transform: (AdminUiState) -> AdminUiState)
  fun updateAiState(transform: (AiAssistantUiState) -> AiAssistantUiState)
  fun upsertDevice(entry: DeviceRegistryEntry)
  fun removeDevice(codename: String)
  fun upsertRegion(entry: RegionRegistryEntry)
  fun removeRegion(code: String)
  fun updateBuilder(transform: (ReleaseBuilderState) -> ReleaseBuilderState)
  fun removeReleaseFromStaged(path: String, releaseId: String)
  fun setReleaseStatus(path: String, releaseId: String, status: ReleaseStatus)
  fun pushRegistryToGitHub()
  fun commitManifest(path: String)
  fun commitAllStagedManifests()
  fun releaseAndCommitFromBuilder(customCommitMessage: String? = null)
  fun haltBuildAcrossAllRegions(targetIncrementalOrBuild: String, reason: String)
  fun setDeveloperSection(section: DeveloperSection)
  fun resolveDeviceCodename(input: String): String
  fun runSimulator()
  fun persistStagedDrafts()
  fun currentUtcIso(offsetHours: Long = 0L): String
  fun emitMessage(msg: String)
  fun touchDeveloperActivity()
}

class NextOsAiAgentHandler(
  private val scope: CoroutineScope,
  private val configStore: SecureConfigStore,
  private val gitHubClient: GitHubOtaClient,
  private val geminiClient: GeminiAgentClient,
  private val bridge: AiViewModelBridge,
) {

  private val memoryMutex = Mutex()

  fun restoreInitialAiStateFromSnapshot(snapshot: SecureConfigStore.StartupSnapshot) {
    val savedKey = snapshot.aiGeminiApiKey.trim()
    val hasKey = savedKey.isNotBlank()
    val savedModel = AiAssistantUiState.normalizeModelId(snapshot.aiModel)
    val savedMode = snapshot.aiModelSelectionMode
    val savedMemories = snapshot.aiMemories
    val savedMessages = snapshot.aiChatHistory

    val keyStatus = if (hasKey) AiKeyStatus.SAVED_UNVERIFIED else AiKeyStatus.MISSING
    val keyMsg =
      if (hasKey) {
        "Gemini API key loaded from Android Keystore. Tap Save & Test to verify working models."
      } else {
        "No Gemini API key saved on this device. Paste your AI Studio API key to connect automatically."
      }

    bridge.updateAiState {
      it.copy(
        apiKeyInput = savedKey,
        apiBaseUrlInput = AiAssistantUiState.DEFAULT_API_BASE_URL,
        hasSavedApiKey = hasKey,
        hasSavedBaseUrl = true,
        keyStatus = keyStatus,
        keyStatusMessage = keyMsg,
        selectedModel = savedModel,
        modelSelectionMode = savedMode,
        memories = savedMemories,
        messages = savedMessages,
      )
    }
    refreshAuditReport()
  }

  suspend fun restoreInitialAiState() {
    val savedKey = configStore.loadGeminiApiKey().trim()
    val hasKey = savedKey.isNotBlank()
    val savedModel = AiAssistantUiState.normalizeModelId(configStore.loadAiModel())
    val savedMode = configStore.loadAiModelSelectionMode()
    val savedMemories = configStore.loadAiMemories()
    val savedMessages = configStore.loadAiChatHistory()

    // Always use the official Gemini Developer API endpoint by default
    val keyStatus = if (hasKey) AiKeyStatus.SAVED_UNVERIFIED else AiKeyStatus.MISSING
    val keyMsg =
      if (hasKey) {
        "Gemini API key loaded from Android Keystore. Tap Save & Test to verify working models."
      } else {
        "No Gemini API key saved on this device. Paste your AI Studio API key to connect automatically."
      }

    bridge.updateAiState {
      it.copy(
        apiKeyInput = savedKey,
        apiBaseUrlInput = AiAssistantUiState.DEFAULT_API_BASE_URL,
        hasSavedApiKey = hasKey,
        hasSavedBaseUrl = true,
        keyStatus = keyStatus,
        keyStatusMessage = keyMsg,
        selectedModel = savedModel,
        modelSelectionMode = savedMode,
        memories = savedMemories,
        messages = savedMessages,
      )
    }
    refreshAuditReport()
  }

  fun refreshAuditReport(): AiAuditGapReport {
    val state = bridge.currentState()
    val admin = state.admin
    val report =
      OtaAuditEngine.buildAuditReport(
        config = state.gitHubConfig,
        hasSavedPat = admin.hasSavedToken,
        connectionStatus = admin.connectionStatus,
        devices = admin.devices,
        regions = admin.regions,
        stagedManifests = admin.stagedManifests,
        treeScanResult = admin.treeScanResult,
        builder = admin.builder,
        memories = admin.aiAssistant.memories,
        generatedAtIso = bridge.currentUtcIso(),
      )
    bridge.updateAiState { it.copy(auditReport = report) }
    return report
  }

  fun updateApiKeyInput(input: String) {
    bridge.touchDeveloperActivity()
    bridge.updateAiState { it.copy(apiKeyInput = input) }
  }

  fun updateApiBaseUrlInput(input: String) {
    bridge.touchDeveloperActivity()
    bridge.updateAiState { it.copy(apiBaseUrlInput = input) }
  }

  fun toggleShowApiKey() {
    bridge.touchDeveloperActivity()
    bridge.updateAiState { it.copy(showApiKey = !it.showApiKey) }
  }

  fun selectModel(model: String) {
    bridge.touchDeveloperActivity()
    val clean = AiAssistantUiState.normalizeModelId(model)
    bridge.updateAiState {
      it.copy(
        selectedModel = clean,
        lastModelStatusNote =
          if (it.modelSelectionMode == AiModelSelectionMode.MANUAL) {
            "Manual lock: ${AiAssistantUiState.displayNameFor(clean)}"
          } else {
            "Auto preferred: ${AiAssistantUiState.displayNameFor(clean)}"
          },
      )
    }
    scope.launch { configStore.saveAiModel(clean) }
  }

  fun setModelSelectionMode(mode: AiModelSelectionMode) {
    bridge.touchDeveloperActivity()
    bridge.updateAiState {
      it.copy(
        modelSelectionMode = mode,
        lastModelStatusNote =
          if (mode == AiModelSelectionMode.AUTO) {
            "Auto mode active: selects a working model automatically if needed."
          } else {
            "Manual mode active: strictly sends to ${AiAssistantUiState.displayNameFor(it.selectedModel)}."
          },
      )
    }
    scope.launch { configStore.saveAiModelSelectionMode(mode) }
  }

  fun saveAndTestApiKey() {
    bridge.touchDeveloperActivity()
    val ai = bridge.currentState().admin.aiAssistant
    val rawKey = ai.apiKeyInput.trim()
    val model = AiAssistantUiState.normalizeModelId(ai.selectedModel)
    val mode = ai.modelSelectionMode

    scope.launch {
      try {
        val storedKey = configStore.loadGeminiApiKey().trim()
        val effectiveKey = rawKey.ifEmpty { storedKey }
        if (effectiveKey.isEmpty()) {
          configStore.clearGeminiApiKey()
          bridge.updateAiState {
            it.copy(
              hasSavedApiKey = false,
              keyStatus = AiKeyStatus.MISSING,
              keyStatusMessage = "No Gemini API key saved on this device. Enter your Gemini API key to continue.",
              availableModels = emptyList(),
              verifiedWorkingModel = "",
              lastModelStatusNote = "",
              isTestingKey = false,
            )
          }
          bridge.emitMessage("Enter a Gemini API key first")
          return@launch
        }

        if (rawKey.isNotEmpty()) {
          val saveErr = runCatching { configStore.saveGeminiApiKey(rawKey) }.exceptionOrNull()
          if (saveErr != null) {
            bridge.updateAiState {
              it.copy(
                isTestingKey = false,
                keyStatus = AiKeyStatus.MISSING,
                keyStatusMessage =
                  "Failed encrypting Gemini API key via Android Keystore: ${saveErr.message ?: "Keystore unavailable"}",
              )
            }
            bridge.emitMessage("Failed saving encrypted Gemini API key")
            return@launch
          }
        }

        // Clear any stale custom backend URL and use the official default endpoint
        configStore.saveGeminiBaseUrl(AiAssistantUiState.DEFAULT_API_BASE_URL)

        bridge.updateAiState {
          it.copy(
            apiBaseUrlInput = AiAssistantUiState.DEFAULT_API_BASE_URL,
            hasSavedApiKey = true,
            hasSavedBaseUrl = true,
            isTestingKey = true,
            keyStatusMessage = "Encrypting key locally & verifying available Gemini models...",
          )
        }
        val testResult =
          geminiClient.testApiKey(
            apiKey = effectiveKey,
            preferredModel = model,
            apiBaseUrl = AiAssistantUiState.DEFAULT_API_BASE_URL,
            selectionMode = mode,
          )
        val nextModel =
          if (mode == AiModelSelectionMode.AUTO) {
            AiAssistantUiState.normalizeModelId(testResult.resolvedModel ?: model)
          } else {
            model
          }
        configStore.saveAiModel(nextModel)
        bridge.updateAiState {
          it.copy(
            isTestingKey = false,
            keyStatus = testResult.status,
            keyStatusMessage = testResult.message,
            selectedModel = nextModel,
            availableModels = testResult.availableModels,
            verifiedWorkingModel =
              if (testResult.status == AiKeyStatus.CONNECTED &&
                (mode == AiModelSelectionMode.AUTO || model in testResult.availableModels)
              ) {
                testResult.resolvedModel ?: nextModel
              } else {
                ""
              },
            lastModelStatusNote = testResult.statusNote,
          )
        }
        bridge.emitMessage(
          when (testResult.status) {
            AiKeyStatus.CONNECTED -> "Gemini API connected"
            AiKeyStatus.INVALID -> "Gemini API key rejected — check key"
            else -> "Gemini API key saved locally"
          }
        )
      } finally {
        bridge.updateAiState { it.copy(isTestingKey = false) }
      }
    }
  }

  fun clearApiKey() {
    bridge.touchDeveloperActivity()
    scope.launch {
      configStore.clearGeminiApiKey()
      configStore.clearGeminiBaseUrl()
      bridge.updateAiState {
        it.copy(
          apiKeyInput = "",
          apiBaseUrlInput = AiAssistantUiState.DEFAULT_API_BASE_URL,
          hasSavedApiKey = false,
          hasSavedBaseUrl = true,
          showApiKey = false,
          availableModels = emptyList(),
          verifiedWorkingModel = "",
          lastModelStatusNote = "",
          keyStatus = AiKeyStatus.MISSING,
          keyStatusMessage =
            "Gemini API key cleared from device storage. Local status checks & manual controls remain active.",
        )
      }
      bridge.emitMessage("Gemini API key cleared from device")
    }
  }

  fun addMemoryItem(
    category: AiMemoryCategory,
    title: String,
    content: String,
    dueDateIso: String = "",
  ) {
    bridge.touchDeveloperActivity()
    val cleanTitle = title.trim()
    val cleanContent = content.trim()
    if (cleanTitle.isEmpty() && cleanContent.isEmpty()) return
    val item =
      AiMemoryItem(
        id = UUID.randomUUID().toString().take(8),
        category = category,
        title = cleanTitle.ifEmpty { cleanContent.take(36) },
        content = cleanContent.ifEmpty { cleanTitle },
        dueDateIso = dueDateIso.trim(),
        createdAtIso = bridge.currentUtcIso(),
      )
    val latestRef = AtomicReference<List<AiMemoryItem>>(emptyList())
    bridge.updateAiState { cur ->
      val next = (listOf(item) + cur.memories).distinctBy { it.id }
      latestRef.set(next)
      cur.copy(memories = next)
    }
    scope.launch(Dispatchers.IO) {
      memoryMutex.withLock {
        configStore.saveAiMemories(bridge.currentState().admin.aiAssistant.memories.ifEmpty { latestRef.get() })
      }
    }
    refreshAuditReport()
    bridge.emitMessage("Saved ${category.label}: ${item.title}")
  }

  fun deleteMemoryItem(memoryId: String) {
    bridge.touchDeveloperActivity()
    val cleanId = memoryId.trim()
    if (cleanId.isEmpty()) return
    val latestRef = AtomicReference<List<AiMemoryItem>>(emptyList())
    bridge.updateAiState { cur ->
      val next = cur.memories.filterNot { it.id == cleanId }
      latestRef.set(next)
      cur.copy(memories = next)
    }
    scope.launch(Dispatchers.IO) {
      memoryMutex.withLock {
        configStore.saveAiMemories(bridge.currentState().admin.aiAssistant.memories.ifEmpty { latestRef.get() })
      }
    }
    refreshAuditReport()
    bridge.emitMessage("Removed memory item")
  }

  fun clearChatHistory() {
    bridge.touchDeveloperActivity()
    bridge.updateAiState { it.copy(messages = emptyList()) }
    scope.launch { configStore.saveAiChatHistory(emptyList()) }
    bridge.emitMessage("Cleared AI Assistant chat thread")
  }

  fun sendUserMessage(rawPrompt: String) {
    bridge.touchDeveloperActivity()
    val prompt = rawPrompt.trim()
    if (prompt.isEmpty()) return

    val ai = bridge.currentState().admin.aiAssistant
    if (ai.isThinking) return

    val activeModelForPrompt =
      AiAssistantUiState.normalizeModelId(ai.selectedModel)
    val userMsg =
      AiChatMessage(
        id = UUID.randomUUID().toString().take(10),
        role = AiChatRole.USER,
        text = prompt,
        timestampLabel = currentTimeLabel(),
        modelUsed = activeModelForPrompt,
      )

    val historyBefore = ai.messages
    val withUser = (historyBefore + userMsg).takeLast(30)
    bridge.updateAiState {
      it.copy(
        messages = withUser,
        isThinking = true,
        activeToolStatus = "Analyzing workspace...",
      )
    }

    scope.launch {
      try {
        configStore.saveAiChatHistory(withUser)
        val report = refreshAuditReport()
        val state = bridge.currentState()
        val savedKey = configStore.loadGeminiApiKey().trim()

        if (savedKey.isBlank()) {
          val missingPrompt =
            "No Gemini API key saved on this device. Paste and save your AI Studio API key in Hub → AI or Sync & Setup."
          bridge.updateAiState {
            it.copy(
              hasSavedApiKey = false,
              hasSavedBaseUrl = true,
              keyStatus = AiKeyStatus.MISSING,
              keyStatusMessage = missingPrompt,
            )
          }
          bridge.emitMessage("Enter & save your Gemini API key in settings first")
          val fallbackReply =
            OtaAuditEngine.buildLocalFallbackReply(
              userPrompt = prompt,
              report = report,
              devices = state.admin.devices,
              regions = state.admin.regions,
              gitHubReleases = state.admin.gitHubReleases,
              telemetryStats = state.admin.telemetryStats,
              stagedManifests = state.admin.stagedManifests,
              memories = state.admin.aiAssistant.memories,
              hasApiKey = false,
            )
          appendAssistantMessage(
            text = fallbackReply,
            toolBadges = listOf("Key Required"),
            isLocalFallback = true,
          )
          return@launch
        }

        val activeModel = AiAssistantUiState.normalizeModelId(state.admin.aiAssistant.selectedModel)
        val activeMode = state.admin.aiAssistant.modelSelectionMode
        val discoveredModels = state.admin.aiAssistant.availableModels
        val result =
          geminiClient.runAgentTurn(
            apiKey = savedKey,
            model = activeModel,
            systemInstruction = buildSystemPrompt(state),
            recentHistory = historyBefore,
            userPrompt = prompt,
            apiBaseUrl = AiAssistantUiState.DEFAULT_API_BASE_URL,
            selectionMode = activeMode,
            discoveredModels = discoveredModels,
            toolExecutor = { toolName, args ->
              bridge.updateAiState { it.copy(activeToolStatus = "Running: $toolName") }
              executeTool(toolName, args)
            },
          )

        result.fold(
          onSuccess = { turn ->
            val usedModel = turn.modelUsed.ifBlank { activeModel }
            val statusMsg =
              if (turn.usedFallback) {
                "Auto-routed to '${AiAssistantUiState.displayNameFor(usedModel)}' ('${AiAssistantUiState.displayNameFor(activeModel)}' unavailable)."
              } else {
                "Connected (${activeMode.label}) — ${AiAssistantUiState.displayNameFor(usedModel)}."
              }
            bridge.updateAiState {
              it.copy(
                selectedModel = activeModel,
                verifiedWorkingModel = usedModel,
                keyStatus = AiKeyStatus.CONNECTED,
                keyStatusMessage = statusMsg,
                lastModelStatusNote =
                  if (turn.usedFallback) {
                    "Working fallback: $usedModel"
                  } else {
                    "Verified working: $usedModel"
                  },
              )
            }
            refreshAuditReport()

            val badges =
              if (turn.usedFallback) {
                (turn.executedToolBadges + "Auto: $usedModel").distinct()
              } else {
                turn.executedToolBadges
              }
            val firstConfirmation = turn.createdConfirmations.firstOrNull()
            appendAssistantMessage(
              text = turn.replyText,
              toolBadges = badges,
              pendingConfirmation = firstConfirmation,
              modelUsed = usedModel,
            )
            turn.createdConfirmations.drop(1).forEach { extraConf ->
              appendAssistantMessage(
                text = "Additional confirmation required: ${extraConf.title}",
                pendingConfirmation = extraConf,
                modelUsed = usedModel,
              )
            }
          },
          onFailure = { err ->
            val httpCode = (err as? GeminiAgentClient.GeminiHttpException)?.httpCode
            if (httpCode in listOf(400, 401, 403)) {
              bridge.updateAiState {
                it.copy(
                  keyStatus = AiKeyStatus.INVALID,
                  keyStatusMessage = "Gemini API rejected your key or model (${err.message}). Verify your key and model access.",
                  lastModelStatusNote = "HTTP $httpCode on $activeModel",
                )
              }
            } else if (httpCode == 404) {
              bridge.updateAiState {
                it.copy(
                  keyStatusMessage =
                    if (activeMode == AiModelSelectionMode.MANUAL) {
                      "Manual model '${AiAssistantUiState.displayNameFor(activeModel)}' returned 404. Switch to Auto mode or select another model."
                    } else {
                      "No compatible Gemini model responded (404). Tap Save & Test to re-scan models available on your key."
                    },
                  lastModelStatusNote = "HTTP 404 on $activeModel",
                )
              }
            }
            val latestState = bridge.currentState()
            val fallback =
              OtaAuditEngine.buildLocalFallbackReply(
                userPrompt = prompt,
                report = refreshAuditReport(),
                devices = latestState.admin.devices,
                regions = latestState.admin.regions,
                gitHubReleases = latestState.admin.gitHubReleases,
                telemetryStats = latestState.admin.telemetryStats,
                stagedManifests = latestState.admin.stagedManifests,
                memories = latestState.admin.aiAssistant.memories,
                hasApiKey = true,
              )
            appendAssistantMessage(
              text = "Gemini request error: ${err.message ?: "Network error"}\n\n$fallback",
              toolBadges = listOf("Local Fallback"),
              isLocalFallback = true,
            )
          },
        )
      } finally {
        bridge.updateAiState { it.copy(isThinking = false, activeToolStatus = null) }
      }
    }
  }

  fun confirmPendingAction(confirmationId: String) {
    bridge.touchDeveloperActivity()
    val messages = bridge.currentState().admin.aiAssistant.messages
    val targetConf =
      messages.firstNotNullOfOrNull { msg ->
        msg.pendingConfirmation?.takeIf { it.id == confirmationId && !it.isResolved }
      } ?: return

    val args = runCatching { JSONObject(targetConf.argumentsJson) }.getOrElse { JSONObject() }
    val outcomeText =
      when (targetConf.toolName) {
        "delete_device_profile" -> {
          val codename = args.optString("codename").trim().lowercase()
          bridge.removeDevice(codename)
          "Executed: Deleted device '$codename' from local registry."
        }
        "delete_region_config" -> {
          val code = args.optString("code").trim().lowercase()
          bridge.removeRegion(code)
          "Executed: Deleted region '$code' from local registry."
        }
        "remove_release_from_manifest" -> {
          val path = args.optString("path").trim()
          val relId = args.optString("release_id").trim()
          bridge.removeReleaseFromStaged(path, relId)
          "Executed: Removed release '$relId' from staged manifest '$path'."
        }
        "push_registry_to_github" -> {
          bridge.pushRegistryToGitHub()
          "Started: Merge & commit of registry.json to GitHub."
        }
        "commit_manifest_to_github" -> {
          val path = args.optString("path").trim()
          val msg = args.optString("commit_message").trim()
          if (msg.isNotBlank()) {
            val existing = bridge.currentState().admin.stagedManifests[path]
            if (existing != null) {
              bridge.updateAdminState { admin ->
                admin.copy(
                  stagedManifests = admin.stagedManifests + (path to existing.copy(commitMessage = msg))
                )
              }
            }
          }
          bridge.commitManifest(path)
          "Started: Commit of '$path' to GitHub."
        }
        "commit_all_staged_to_github" -> {
          bridge.commitAllStagedManifests()
          "Started: Atomic multi-file commit of all staged manifests (+ user download feeds) to GitHub."
        }
        "release_and_commit_rom" -> {
          applyBuilderArgsFromJson(args)
          val commitMsg = args.optString("commit_message").trim().ifBlank { null }
          bridge.releaseAndCommitFromBuilder(commitMsg)
          val rawDev = args.optString("device").trim()
          val dev =
            if (rawDev.isNotBlank()) bridge.resolveDeviceCodename(rawDev)
            else bridge.currentState().admin.builder.device
          val toBuild = args.optString("to_incremental").trim().ifBlank { bridge.currentState().admin.builder.toIncremental }
          "Started: Single-action release for '$dev' ($toBuild) writing both management manifest(s) and user download feed(s) directly to branch main."
        }
        "set_release_status_or_halt" -> {
          val path = args.optString("path").trim()
          val relId = args.optString("release_id").trim()
          val status = ReleaseStatus.fromWire(args.optString("status"))
          val reason = args.optString("reason").trim()
          val existing = bridge.currentState().admin.stagedManifests[path]
          if (existing != null) {
            val nextList =
              existing.releases.map { rel ->
                if (rel.releaseId == relId) {
                  rel.copy(
                    status = status,
                    halted = status == ReleaseStatus.HALTED,
                    haltReason =
                      if (status == ReleaseStatus.HALTED || status == ReleaseStatus.PAUSED) {
                        reason.ifBlank { rel.haltReason.ifBlank { "Updated via Developer AI Assistant" } }
                      } else {
                        ""
                      },
                  )
                } else rel
              }
            val nextJson = OtaJsonCodec.serializeReleases(nextList)
            val updatedManifest =
              existing.copy(
                releases = nextList,
                editableJson = nextJson,
                jsonParseError = null,
                schemaValidation = OtaJsonSchemaValidator.validateManifest(nextJson),
              )
            bridge.updateAdminState { admin ->
              admin.copy(stagedManifests = admin.stagedManifests + (path to updatedManifest))
            }
            bridge.persistStagedDrafts()
            bridge.runSimulator()
            "Executed: Updated '$relId' status to ${status.label} in local staged '$path' (review & commit when ready)."
          } else {
            "Skipped: Staged manifest '$path' not found."
          }
        }
        "halt_build_across_all_regions" -> {
          val rawDev = args.optString("device").trim()
          val device = if (rawDev.isNotBlank()) bridge.resolveDeviceCodename(rawDev) else ""
          val targetBuild = args.optString("target_build").trim()
          val reason = args.optString("reason").trim()
          if (device.isNotBlank()) {
            bridge.updateBuilder { it.copy(device = device) }
          }
          bridge.haltBuildAcrossAllRegions(targetBuild, reason)
          "Started: Emergency multi-region halt across active regions for '${device.ifBlank { bridge.currentState().admin.builder.device }}'."
        }
        else -> "Unknown confirmation action."
      }

    resolveConfirmationInMessages(confirmationId, outcomeText)
    refreshAuditReport()
    bridge.emitMessage(outcomeText)
  }

  fun cancelPendingAction(confirmationId: String) {
    bridge.touchDeveloperActivity()
    resolveConfirmationInMessages(confirmationId, "Cancelled by developer — no changes executed.")
    bridge.emitMessage("Action cancelled")
  }

  private fun resolveConfirmationInMessages(confirmationId: String, outcome: String) {
    val updatedMsgs =
      bridge.currentState().admin.aiAssistant.messages.map { msg ->
        val conf = msg.pendingConfirmation
        if (conf != null && conf.id == confirmationId) {
          msg.copy(
            pendingConfirmation = conf.copy(isResolved = true, resolvedOutcome = outcome)
          )
        } else {
          msg
        }
      }
    val ackMsg =
      AiChatMessage(
        id = UUID.randomUUID().toString().take(10),
        role = AiChatRole.ASSISTANT,
        text = outcome,
        timestampLabel = currentTimeLabel(),
        toolBadges = listOf("Confirmed"),
      )
    val finalMsgs = (updatedMsgs + ackMsg).takeLast(30)
    bridge.updateAiState { it.copy(messages = finalMsgs) }
    scope.launch { configStore.saveAiChatHistory(finalMsgs) }
  }

  private suspend fun appendAssistantMessage(
    text: String,
    toolBadges: List<String> = emptyList(),
    pendingConfirmation: AiPendingConfirmation? = null,
    isLocalFallback: Boolean = false,
    modelUsed: String = "",
  ) {
    val msg =
      AiChatMessage(
        id = UUID.randomUUID().toString().take(10),
        role = AiChatRole.ASSISTANT,
        text = text,
        timestampLabel = currentTimeLabel(),
        toolBadges = toolBadges,
        pendingConfirmation = pendingConfirmation,
        isLocalFallback = isLocalFallback,
        modelUsed = modelUsed,
      )
    val finalList = (bridge.currentState().admin.aiAssistant.messages + msg).takeLast(30)
    bridge.updateAiState {
      it.copy(
        messages = finalList,
        isThinking = false,
        activeToolStatus = null,
      )
    }
    configStore.saveAiChatHistory(finalList)
  }

  private suspend fun executeTool(
    toolName: String,
    args: JSONObject,
  ): GeminiAgentClient.ToolExecutionOutput {
    return when (toolName) {
      "get_workspace_overview" -> {
        val s = bridge.currentState()
        val a = s.admin
        val payload =
          JSONObject().apply {
            put(
              "github_config",
              JSONObject()
                .put("owner", s.gitHubConfig.owner)
                .put("repo", s.gitHubConfig.repo)
                .put("branch", s.gitHubConfig.branch)
                .put("data_root", s.gitHubConfig.dataRoot),
            )
            put("has_saved_pat", a.hasSavedToken)
            put("connection_ok", a.connectionStatus?.ok ?: false)
            put("can_push", a.connectionStatus?.canPush ?: false)
            put(
              "devices",
              JSONArray().apply {
                a.devices.forEach { d ->
                  put(
                    JSONObject()
                      .put("codename", d.codename)
                      .put("display_name", d.displayName)
                      .put("soc", d.soc)
                      .put("partition_notes", d.partitionNotes)
                      .put("dynamic_partitions", d.dynamicPartitions)
                      .put("aliases", JSONArray(d.aliases))
                      .put("default_carrier_sku", d.defaultCarrierSku)
                      .put("default_hardware_revision", d.defaultHardwareRevision)
                      .put("default_nv_id", d.defaultNvId)
                      .put("default_bootloader_status", d.defaultBootloaderStatus.wireValue),
                  )
                }
              },
            )
            put(
              "regions",
              JSONArray().apply {
                a.regions.forEach { r ->
                  put(
                    JSONObject()
                      .put("code", r.code)
                      .put("carrier_tag", r.carrierTag)
                      .put("is_active", r.isActive),
                  )
                }
              },
            )
            put(
              "staged_manifests",
              JSONArray().apply {
                a.stagedManifests.values.forEach { m ->
                  put(
                    JSONObject()
                      .put("path", m.path)
                      .put("device", m.device)
                      .put("region", m.region)
                      .put("existed_on_github", m.existedOnGitHub)
                      .put("has_unsaved_changes", m.hasUnsavedChanges)
                      .put("schema_valid", m.schemaValidation?.isValid ?: true)
                      .put("release_count", m.releases.size),
                  )
                }
              },
            )
            put(
              "builder_draft",
              JSONObject()
                .put("device", a.builder.device)
                .put("selected_regions", JSONArray(a.builder.selectedRegions.toList()))
                .put("package_type", a.builder.packageType.wireValue)
                .put("from_incremental", a.builder.fromIncremental)
                .put("to_incremental", a.builder.toIncremental)
                .put("channel", a.builder.channel.wireValue)
                .put("slab", "${a.builder.slabStart}-${a.builder.slabEnd}%")
                .put("has_url", Formatters.isValidHttpUrl(a.builder.url))
                .put("has_sha256", Formatters.isValidSha256(a.builder.sha256)),
            )
            put("memories_count", a.aiAssistant.memories.size)
          }
        GeminiAgentClient.ToolExecutionOutput(payload, badgeLabel = "Workspace Snapshot")
      }

      "audit_release_readiness" -> {
        val report = refreshAuditReport()
        val payload =
          JSONObject().apply {
            put("completed", JSONArray(report.completedItems))
            put("pending_or_missing", JSONArray(report.pendingOrMissingItems))
            put("region_coverage", JSONArray(report.regionCoverageSummary))
            put("recommended_next_actions", JSONArray(report.recommendedNextActions))
          }
        GeminiAgentClient.ToolExecutionOutput(payload, badgeLabel = "Gap Audit")
      }

      "list_and_compare_region_rollouts" -> {
        val rawRequestedDevice = args.optString("device").trim()
        val fetchFirst = args.optBoolean("fetch_from_github", false)
        val stateBefore = bridge.currentState()
        val focusDevice =
          bridge.resolveDeviceCodename(
            rawRequestedDevice.ifBlank {
              stateBefore.admin.builder.device.trim().ifBlank {
                stateBefore.admin.devices.firstOrNull()?.codename.orEmpty()
              }
            }
          )
        if (focusDevice.isNotBlank() && fetchFirst) {
          pullAllActiveRegionsAwait(focusDevice)
        }
        val state = bridge.currentState()
        val activeRegions = state.admin.regions.filter { it.isActive }
        val updatedRegions = JSONArray()
        val pendingRegions = JSONArray()
        val haltedRegions = JSONArray()

        activeRegions.forEach { reg ->
          val path = state.gitHubConfig.manifestPath(focusDevice, reg.code)
          val staged = state.admin.stagedManifests[path]
          if (staged == null || staged.releases.isEmpty()) {
            pendingRegions.put(reg.code)
          } else {
            val latest = staged.releases.maxByOrNull { it.toIncremental.toIntOrNull() ?: 0 } ?: return@forEach
            val item =
              JSONObject()
                .put("region", reg.code)
                .put("path", path)
                .put("release_id", latest.releaseId)
                .put("from_incremental", latest.fromIncremental)
                .put("to_incremental", latest.toIncremental)
                .put("channel", latest.channel.wireValue)
                .put("rollout_window", latest.rolloutSlab.formattedWindow())
                .put("status", latest.status.wireValue)
                .put("halted", latest.halted)
                .put("unsaved_draft", staged.hasUnsavedChanges)
            updatedRegions.put(item)
            if (latest.halted || latest.status == ReleaseStatus.HALTED) {
              haltedRegions.put(reg.code)
            }
          }
        }
        val payload =
          JSONObject()
            .put("device", focusDevice)
            .put("active_regions_count", activeRegions.size)
            .put("regions_with_releases", updatedRegions)
            .put("pending_or_unloaded_regions", pendingRegions)
            .put("halted_regions", haltedRegions)
        GeminiAgentClient.ToolExecutionOutput(payload, badgeLabel = "Region Comparison")
      }

      "get_release_download_metrics" -> {
        val refresh = args.optBoolean("refresh_from_github", false)
        if (refresh) {
          loadGitHubReleasesAwait()
        }
        val s = bridge.currentState()
        val releasesArr = JSONArray()
        s.admin.gitHubReleases.forEach { rel ->
          val assetsArr = JSONArray()
          rel.assets.forEach { a ->
            assetsArr.put(
              JSONObject()
                .put("name", a.name)
                .put("size_bytes", a.sizeBytes)
                .put("download_count", a.downloadCount)
                .put("updated_at", a.updatedAt),
            )
          }
          releasesArr.put(
            JSONObject()
              .put("tag", rel.tagName)
              .put("name", rel.name)
              .put("published_at", rel.publishedAt)
              .put("total_downloads", rel.assets.sumOf { it.downloadCount })
              .put("assets", assetsArr),
          )
        }
        val t = s.admin.telemetryStats
        val payload =
          JSONObject().apply {
            put("github_releases_loaded", s.admin.gitHubReleases.isNotEmpty())
            put("github_releases", releasesArr)
            put(
              "device_telemetry_stats",
              JSONObject()
                .put("verified_downloads_succeeded", t.downloadsSucceeded)
                .put("downloads_failed", t.downloadsFailed)
                .put("sha_mismatches_blocked", t.shaMismatches)
                .put("webhook_events_sent", t.webhookEventsSent)
                .put("last_event_summary", t.lastEventSummary),
            )
          }
        GeminiAgentClient.ToolExecutionOutput(payload, badgeLabel = "Download Metrics")
      }

      "scan_repository_tree" -> {
        val scanResult = scanRepositoryTreeAwait()
        val payload =
          scanResult.fold(
            onSuccess = { scan ->
              JSONObject().apply {
                put("ok", true)
                put("branch", scan.scannedBranch)
                put("total_manifest_files", scan.totalManifestFiles)
                put("discovered_devices", JSONArray(scan.discoveredDevices))
                put("unlisted_devices", JSONArray(scan.unlistedDevices))
                put("orphan_manifests", JSONArray(scan.orphanManifests))
                put("device_regions_map", JSONObject(scan.deviceRegionsMap))
              }
            },
            onFailure = { err ->
              JSONObject().put("ok", false).put("error", err.message ?: "Scan failed")
            },
          )
        GeminiAgentClient.ToolExecutionOutput(payload, badgeLabel = "Tree Scan")
      }

      "sync_unlisted_devices_from_scan" -> {
        val scan = bridge.currentState().admin.treeScanResult
        if (scan == null || scan.unlistedDevices.isEmpty()) {
          GeminiAgentClient.ToolExecutionOutput(
            JSONObject().put("ok", false).put("message", "No unlisted devices in current tree scan. Run scan_repository_tree first."),
          )
        } else {
          val added = mutableListOf<String>()
          scan.unlistedDevices.forEach { codename ->
            bridge.upsertDevice(
              DeviceRegistryEntry(
                codename = codename.lowercase(Locale.US),
                displayName = codename.replace('_', ' ').uppercase(Locale.US),
                soc = "Unspecified",
                partitionNotes = "A/B Virtual",
                dynamicPartitions = true,
                buildTags = "release-keys",
                defaultFallbackToFull = true,
              )
            )
            added += codename
          }
          GeminiAgentClient.ToolExecutionOutput(
            JSONObject().put("ok", true).put("added_devices", JSONArray(added)),
            badgeLabel = "Synced ${added.size} Device(s)",
          )
        }
      }

      "pull_registry_from_github" -> {
        val res = pullRegistryAwait()
        GeminiAgentClient.ToolExecutionOutput(res, badgeLabel = "Pulled Registry")
      }

      "fetch_manifest_from_github" -> {
        val rawDevice = args.optString("device").trim()
        val device = bridge.resolveDeviceCodename(rawDevice)
        val region = args.optString("region").trim().lowercase()
        val allActive = args.optBoolean("all_active_regions", false)
        val res =
          if (allActive || region.isBlank()) {
            pullAllActiveRegionsAwait(device)
          } else {
            fetchManifestAwait(device, region)
          }
        GeminiAgentClient.ToolExecutionOutput(res, badgeLabel = "Fetched Manifest(s)")
      }

      "upsert_device_profile" -> {
        val codename = args.optString("codename").trim().lowercase(Locale.US)
        val displayName = args.optString("display_name").trim().ifEmpty { codename.uppercase(Locale.US) }
        if (codename.isEmpty()) {
          GeminiAgentClient.ToolExecutionOutput(JSONObject().put("ok", false).put("error", "codename is required"))
        } else {
          val existing = bridge.currentState().admin.devices.firstOrNull { it.codename.equals(codename, ignoreCase = true) }
          val aliases =
            if (args.has("aliases")) {
              args.optString("aliases").split(",").map { it.trim() }.filter { it.isNotEmpty() }
            } else {
              existing?.aliases ?: emptyList()
            }
          val entry =
            DeviceRegistryEntry(
              codename = codename,
              displayName = displayName,
              soc = args.optString("soc").ifBlank { existing?.soc ?: "Snapdragon" },
              partitionNotes = args.optString("partition_notes").ifBlank { existing?.partitionNotes ?: "A/B Virtual" },
              dynamicPartitions = if (args.has("dynamic_partitions")) args.optBoolean("dynamic_partitions") else (existing?.dynamicPartitions ?: true),
              buildTags = args.optString("build_tags").ifBlank { existing?.buildTags ?: "release-keys" },
              aliases = aliases,
              defaultCarrierSku = args.optString("default_carrier_sku").ifBlank { existing?.defaultCarrierSku.orEmpty() },
              defaultHardwareRevision = args.optString("default_hardware_revision").ifBlank { existing?.defaultHardwareRevision.orEmpty() },
              defaultNvId = args.optString("default_nv_id").ifBlank { existing?.defaultNvId.orEmpty() },
              defaultBootloaderStatus =
                if (args.has("default_bootloader_status")) BootloaderRequirement.fromWire(args.optString("default_bootloader_status"))
                else (existing?.defaultBootloaderStatus ?: BootloaderRequirement.ANY),
              defaultFallbackToFull =
                if (args.has("default_fallback_to_full")) args.optBoolean("default_fallback_to_full")
                else (existing?.defaultFallbackToFull ?: true),
            )
          bridge.upsertDevice(entry)
          GeminiAgentClient.ToolExecutionOutput(
            JSONObject().put("ok", true).put("device", codename).put("display_name", displayName),
            badgeLabel = "Saved Device: $codename",
          )
        }
      }

      "upsert_region_config" -> {
        val code = args.optString("code").trim().lowercase(Locale.US)
        if (code.isEmpty()) {
          GeminiAgentClient.ToolExecutionOutput(JSONObject().put("ok", false).put("error", "region code is required"))
        } else {
          val existing = bridge.currentState().admin.regions.firstOrNull { it.code.equals(code, ignoreCase = true) }
          val entry =
            RegionRegistryEntry(
              code = code,
              carrierTag = args.optString("carrier_tag").ifBlank { existing?.carrierTag ?: code.uppercase(Locale.US) },
              notes = args.optString("notes").ifBlank { existing?.notes.orEmpty() },
              buildPropOverrides = args.optString("build_prop_overrides").ifBlank { existing?.buildPropOverrides.orEmpty() },
              isActive = if (args.has("is_active")) args.optBoolean("is_active") else (existing?.isActive ?: true),
            )
          bridge.upsertRegion(entry)
          GeminiAgentClient.ToolExecutionOutput(
            JSONObject().put("ok", true).put("region", code).put("is_active", entry.isActive),
            badgeLabel = "Saved Region: ${code.uppercase()}",
          )
        }
      }

      "configure_release_draft" -> {
        applyBuilderArgsFromJson(args)
        val shouldStage = args.optBoolean("stage_draft", false)
        val stageResult = if (shouldStage) stageBuilderDraftAwait() else null
        val payload =
          JSONObject()
            .put("ok", true)
            .put("staged", shouldStage)
        if (stageResult != null) {
          payload.put("stage_summary", stageResult)
        }
        GeminiAgentClient.ToolExecutionOutput(
          payload,
          badgeLabel = if (shouldStage) "Staged Release Draft" else "Updated Draft",
        )
      }

      "promote_staged_rollout_wave" -> {
        val path = args.optString("path").trim()
        val relId = args.optString("release_id").trim()
        val existing = bridge.currentState().admin.stagedManifests[path]
        if (existing == null) {
          GeminiAgentClient.ToolExecutionOutput(JSONObject().put("ok", false).put("error", "Staged manifest '$path' not found"))
        } else {
          val nextReleases =
            existing.releases.map { rel ->
              if (rel.releaseId == relId) {
                val nextSlab =
                  if (args.optBoolean("use_next_wave", true) && !args.has("slab_start") && !args.has("slab_end")) {
                    rel.rolloutSlab.nextPromotedSlab()
                  } else {
                    RolloutSlab(
                      startPercent = args.optInt("slab_start", rel.rolloutSlab.startPercent).coerceIn(0, 100),
                      endPercent = args.optInt("slab_end", rel.rolloutSlab.endPercent).coerceIn(0, 100),
                    )
                  }
                rel.copy(rolloutSlab = nextSlab, status = ReleaseStatus.ACTIVE, halted = false, haltReason = "")
              } else rel
            }
          val json = OtaJsonCodec.serializeReleases(nextReleases)
          val updated =
            existing.copy(
              releases = nextReleases,
              editableJson = json,
              jsonParseError = null,
              schemaValidation = OtaJsonSchemaValidator.validateManifest(json),
            )
          bridge.updateAdminState { it.copy(stagedManifests = it.stagedManifests + (path to updated)) }
          bridge.persistStagedDrafts()
          bridge.runSimulator()
          val promoted = nextReleases.firstOrNull { it.releaseId == relId }
          GeminiAgentClient.ToolExecutionOutput(
            JSONObject()
              .put("ok", true)
              .put("path", path)
              .put("release_id", relId)
              .put("new_slab", promoted?.rolloutSlab?.formattedWindow() ?: ""),
            badgeLabel = "Updated Wave (${promoted?.rolloutSlab?.formattedWindow().orEmpty()})",
          )
        }
      }

      "run_ota_eligibility_simulator" -> {
        val s = bridge.currentState()
        val sim = s.admin.inspector
        val device = args.optString("device").trim().lowercase().ifBlank { sim.device }
        val region = args.optString("region").trim().lowercase().ifBlank { sim.region }
        val inc = args.optString("current_incremental").trim().ifBlank { sim.currentIncremental }
        val bucket = if (args.has("bucket")) args.optInt("bucket").coerceIn(0, 99) else sim.bucket
        val channel = if (args.has("channel") && args.optString("channel").isNotBlank()) ReleaseChannel.fromWire(args.optString("channel")) else sim.channelFilter
        val timeIso = args.optString("simulated_time_iso").ifBlank { sim.simulatedTimeIso }
        val evalMillis = OtaResolver.parseIsoMillis(timeIso) ?: System.currentTimeMillis()
        val allReleases = s.admin.stagedManifests.values.flatMap { it.releases }
        val res =
          OtaResolver.resolve(
            releases = allReleases,
            device = device,
            region = region,
            currentIncremental = inc,
            channelFilter = channel,
            clientBucket = bucket,
            evaluationTimeMillis = evalMillis,
            deviceContext = sim.toDeviceQueryContext(),
          )
        val summary =
          when (res) {
            is UpdateResolution.UpdateAvailable ->
              "UpdateAvailable: ${res.primaryRelease.releaseId} (${res.primaryRelease.packageType.badgeLabel}, ${res.primaryRelease.fromIncremental} -> ${res.primaryRelease.toIncremental}) — ${res.matchReason}"
            is UpdateResolution.UpToDate -> "UpToDate: current build ${res.currentIncremental} is up to date"
            is UpdateResolution.BuildHalted -> "BuildHalted (${res.statusLabel}): ${res.reasonSummary}"
            is UpdateResolution.ScheduledComingSoon -> "ScheduledComingSoon: ${res.publishAtIso} — ${res.reasonSummary}"
            is UpdateResolution.StagedNotInSlab -> "StagedNotInSlab: bucket ${res.clientBucket} — ${res.reasonSummary}"
            is UpdateResolution.NoUpdateAvailable -> "NoUpdateAvailable: ${res.reason}"
          }
        GeminiAgentClient.ToolExecutionOutput(
          JSONObject().put("result", summary),
          badgeLabel = "Simulator Check",
        )
      }

      "load_commit_history" -> {
        val pathFilter = args.optString("path_filter").trim().ifBlank { null }
        val res = loadCommitHistoryAwait(pathFilter)
        GeminiAgentClient.ToolExecutionOutput(res, badgeLabel = "Commit History")
      }

      "save_memory_or_plan" -> {
        val cat = AiMemoryCategory.fromWire(args.optString("category"))
        val title = args.optString("title").trim()
        val content = args.optString("content").trim()
        val due = args.optString("due_date_iso").trim()
        if (title.isEmpty() && content.isEmpty()) {
          GeminiAgentClient.ToolExecutionOutput(
            JSONObject().put("ok", false).put("error", "Title or content is required to save a memory item."),
            badgeLabel = "Invalid Memory",
          )
        } else {
          addMemoryItem(cat, title, content, due)
          GeminiAgentClient.ToolExecutionOutput(
            JSONObject()
              .put("ok", true)
              .put("category", cat.label)
              .put("title", title.ifEmpty { content.take(36) }),
            badgeLabel = "Saved Memory",
          )
        }
      }

      "delete_memory_or_plan" -> {
        val id = args.optString("memory_id").trim()
        if (id.isEmpty()) {
          GeminiAgentClient.ToolExecutionOutput(
            JSONObject().put("ok", false).put("error", "memory_id is required"),
            badgeLabel = "Invalid Memory",
          )
        } else {
          deleteMemoryItem(id)
          GeminiAgentClient.ToolExecutionOutput(JSONObject().put("ok", true).put("deleted_id", id), badgeLabel = "Deleted Memory")
        }
      }

      "navigate_to_developer_tab" -> {
        val target =
          runCatching { DeveloperSection.valueOf(args.optString("section").uppercase()) }
            .getOrDefault(DeveloperSection.SETUP)
        bridge.setDeveloperSection(target)
        GeminiAgentClient.ToolExecutionOutput(
          JSONObject().put("ok", true).put("section", target.label),
          badgeLabel = "Opened ${target.navLabel}",
        )
      }

      // Confirmation-gated tools
      "delete_device_profile" -> {
        val codename = args.optString("codename").trim().lowercase()
        queueConfirmation(
          toolName = toolName,
          title = "Delete Device '$codename'?",
          summary = "Remove '$codename' from the local device registry.",
          targetScope = "Registry • $codename",
          impact = AiConfirmationImpact.DESTRUCTIVE,
          args = args,
        )
      }
      "delete_region_config" -> {
        val code = args.optString("code").trim().lowercase()
        queueConfirmation(
          toolName = toolName,
          title = "Delete Region '${code.uppercase()}'?",
          summary = "Remove region '$code' from the region registry.",
          targetScope = "Region • ${code.uppercase()}",
          impact = AiConfirmationImpact.DESTRUCTIVE,
          args = args,
        )
      }
      "remove_release_from_manifest" -> {
        val path = args.optString("path").trim()
        val relId = args.optString("release_id").trim()
        queueConfirmation(
          toolName = toolName,
          title = "Remove Release '$relId'?",
          summary = "Delete release '$relId' from staged manifest '$path'.",
          targetScope = path,
          impact = AiConfirmationImpact.DESTRUCTIVE,
          args = args,
        )
      }
      "push_registry_to_github" -> {
        val cfg = bridge.currentState().gitHubConfig
        queueConfirmation(
          toolName = toolName,
          title = "Push Registry to GitHub?",
          summary = "Merge and commit ${cfg.registryPath()} to ${cfg.owner}/${cfg.repo} (${cfg.branch}).",
          targetScope = "${cfg.owner}/${cfg.repo} • ${cfg.registryPath()}",
          impact = AiConfirmationImpact.LIVE_COMMIT,
          args = args,
        )
      }
      "commit_manifest_to_github" -> {
        val path = args.optString("path").trim()
        val cfg = bridge.currentState().gitHubConfig
        queueConfirmation(
          toolName = toolName,
          title = "Commit Manifest to GitHub?",
          summary = "Non-destructively merge & commit '$path' to ${cfg.owner}/${cfg.repo} (${cfg.branch}).",
          targetScope = path,
          impact = AiConfirmationImpact.LIVE_COMMIT,
          args = args,
        )
      }
      "commit_all_staged_to_github" -> {
        val cfg = bridge.currentState().gitHubConfig
        val unsavedCount = bridge.currentState().admin.stagedManifests.values.count { it.hasUnsavedChanges }
        queueConfirmation(
          toolName = toolName,
          title = "Atomic Batch Commit ($unsavedCount File(s))?",
          summary = "Commit all $unsavedCount unsaved staged manifest(s) atomically to ${cfg.owner}/${cfg.repo} (${cfg.branch}).",
          targetScope = "${cfg.owner}/${cfg.repo} (${cfg.branch})",
          impact = AiConfirmationImpact.LIVE_COMMIT,
          args = args,
        )
      }
      "set_release_status_or_halt" -> {
        val path = args.optString("path").trim()
        val relId = args.optString("release_id").trim()
        val status = args.optString("status").trim()
        val reason = args.optString("reason").trim()
        queueConfirmation(
          toolName = toolName,
          title = "Set '$relId' -> ${status.uppercase()}?",
          summary = "Update status to '$status' in '$path'${if (reason.isNotBlank()) " ($reason)" else ""}.",
          targetScope = "$path • $relId",
          impact = if (status.equals("halted", true)) AiConfirmationImpact.KILL_SWITCH else AiConfirmationImpact.DESTRUCTIVE,
          args = args,
        )
      }
      "release_and_commit_rom" -> {
        val cfg = bridge.currentState().gitHubConfig
        val rawDev = args.optString("device").trim()
        val dev =
          if (rawDev.isNotBlank()) bridge.resolveDeviceCodename(rawDev)
          else bridge.currentState().admin.builder.device
        val regCsv = args.optString("selected_regions").trim().lowercase(Locale.US)
        val fromInc = args.optString("from_incremental").trim()
        val toInc = args.optString("to_incremental").trim()
        queueConfirmation(
          toolName = toolName,
          title = "Release & Commit $dev ($fromInc -> $toInc)?",
          summary =
            "Single-action release for '$dev' across regions [$regCsv]: directly writes both management control manifests (${cfg.dataRoot}/$dev/{region}.json), user download feeds (${cfg.dataRoot}/downloads/$dev/{region}.json), and auto-registers missing device/region entries in ${cfg.registryPath()} on branch '${cfg.branch}'.",
          targetScope = "$dev • $regCsv • Dual Format",
          impact = AiConfirmationImpact.LIVE_COMMIT,
          args = args,
        )
      }
      "halt_build_across_all_regions" -> {
        val rawDevice = args.optString("device").trim()
        val device =
          if (rawDevice.isNotBlank()) bridge.resolveDeviceCodename(rawDevice)
          else bridge.currentState().admin.builder.device
        val build = args.optString("target_build").trim()
        val reason = args.optString("reason").trim()
        queueConfirmation(
          toolName = toolName,
          title = "EMERGENCY KILL-SWITCH: Halt '$device' Across All Regions?",
          summary = "Immediately set halted=true for ${build.ifBlank { "all active builds" }} on '$device' across all active regions and commit atomically to GitHub ($reason).",
          targetScope = "$device • ALL ACTIVE REGIONS",
          impact = AiConfirmationImpact.KILL_SWITCH,
          args = args,
        )
      }
      else -> {
        GeminiAgentClient.ToolExecutionOutput(
          JSONObject().put("ok", false).put("error", "Unknown tool: $toolName"),
        )
      }
    }
  }

  private fun applyBuilderArgsFromJson(args: JSONObject) {
    bridge.updateBuilder { cur ->
      val nextRegions =
        if (args.has("selected_regions")) {
          args.optString("selected_regions").split(",").map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
            .ifEmpty { cur.selectedRegions }
        } else cur.selectedRegions
      val rawDeviceArg = args.optString("device").trim()
      val resolvedDevice =
        if (rawDeviceArg.isNotBlank()) bridge.resolveDeviceCodename(rawDeviceArg)
        else cur.device
      val parsedSizeBytes =
        if (args.has("size_bytes")) {
          args.optLong("size_bytes", -1L).takeIf { it > 0L }
            ?: args.optString("size_bytes").trim().toLongOrNull()?.takeIf { it > 0L }
        } else null
      val nextHalted = if (args.has("halted")) args.optBoolean("halted") else cur.halted
      val nextStatus =
        if (args.has("status")) ReleaseStatus.fromWire(args.optString("status"))
        else if (nextHalted) ReleaseStatus.HALTED
        else cur.status
      cur.copy(
        device = resolvedDevice,
        selectedRegions = nextRegions,
        packageType = if (args.has("package_type")) PackageType.fromWire(args.optString("package_type")) else cur.packageType,
        fromIncremental = if (args.has("from_incremental")) args.optString("from_incremental").trim() else cur.fromIncremental,
        toIncremental = if (args.has("to_incremental")) args.optString("to_incremental").trim() else cur.toIncremental,
        buildId = if (args.has("build_id")) args.optString("build_id").trim() else cur.buildId,
        romVersion = if (args.has("rom_version")) args.optString("rom_version").trim() else cur.romVersion,
        androidVersion = if (args.has("android_version")) args.optString("android_version").trim() else cur.androidVersion,
        securityPatch = if (args.has("security_patch")) args.optString("security_patch").trim() else cur.securityPatch,
        channel = if (args.has("channel")) ReleaseChannel.fromWire(args.optString("channel")) else cur.channel,
        slabStart = if (args.has("slab_start")) args.optInt("slab_start", cur.slabStart).coerceIn(0, 100) else cur.slabStart,
        slabEnd = if (args.has("slab_end")) args.optInt("slab_end", cur.slabEnd).coerceIn(0, 100) else cur.slabEnd,
        scheduleMode = if (args.has("schedule_mode")) ScheduleMode.fromWire(args.optString("schedule_mode")) else cur.scheduleMode,
        publishAt = if (args.has("publish_at")) args.optString("publish_at").trim() else cur.publishAt,
        expiresAt = if (args.has("expires_at")) args.optString("expires_at").trim() else cur.expiresAt,
        status = nextStatus,
        halted = nextHalted || nextStatus == ReleaseStatus.HALTED,
        haltReason = if (args.has("halt_reason")) args.optString("halt_reason").trim() else cur.haltReason,
        url = if (args.has("url")) args.optString("url").trim() else cur.url,
        mirrorsInput = if (args.has("mirrors")) args.optString("mirrors").trim() else cur.mirrorsInput,
        sizeBytesInput = parsedSizeBytes?.toString() ?: cur.sizeBytesInput,
        sha256 = if (args.has("sha256")) args.optString("sha256").trim().lowercase(Locale.US) else cur.sha256,
        changelog = if (args.has("changelog")) args.optString("changelog").trim() else cur.changelog,
        secSecurity = if (args.has("sec_security")) args.optString("sec_security").trim() else cur.secSecurity,
        secSystem = if (args.has("sec_system")) args.optString("sec_system").trim() else cur.secSystem,
        secUi = if (args.has("sec_ui")) args.optString("sec_ui").trim() else cur.secUi,
        secCamera = if (args.has("sec_camera")) args.optString("sec_camera").trim() else cur.secCamera,
        secPerformance = if (args.has("sec_performance")) args.optString("sec_performance").trim() else cur.secPerformance,
        secBugFixes = if (args.has("sec_bug_fixes")) args.optString("sec_bug_fixes").trim() else cur.secBugFixes,
        minRequiredIncremental = if (args.has("min_required_incremental")) args.optString("min_required_incremental").trim() else cur.minRequiredIncremental,
        forceFullRom = if (args.has("force_full_rom")) args.optBoolean("force_full_rom") else cur.forceFullRom,
        carrierSku = if (args.has("carrier_sku")) args.optString("carrier_sku").trim() else cur.carrierSku,
        hardwareRevision = if (args.has("hardware_revision")) args.optString("hardware_revision").trim() else cur.hardwareRevision,
        nvId = if (args.has("nv_id")) args.optString("nv_id").trim() else cur.nvId,
        bootloaderStatus = if (args.has("bootloader_status")) BootloaderRequirement.fromWire(args.optString("bootloader_status")) else cur.bootloaderStatus,
        networkPolicy = if (args.has("network_policy")) NetworkPolicy.fromWire(args.optString("network_policy")) else cur.networkPolicy,
        batteryMinPercentInput = if (args.has("battery_min_percent")) args.optInt("battery_min_percent", 30).coerceIn(0, 100).toString() else cur.batteryMinPercentInput,
        mandatoryUpdate = if (args.has("mandatory_update")) args.optBoolean("mandatory_update") else cur.mandatoryUpdate,
      )
    }
  }

  private fun queueConfirmation(
    toolName: String,
    title: String,
    summary: String,
    targetScope: String,
    impact: AiConfirmationImpact,
    args: JSONObject,
  ): GeminiAgentClient.ToolExecutionOutput {
    val conf =
      AiPendingConfirmation(
        id = UUID.randomUUID().toString().take(8),
        toolName = toolName,
        title = title,
        summary = summary,
        targetScope = targetScope,
        impact = impact,
        argumentsJson = args.toString(),
      )
    return GeminiAgentClient.ToolExecutionOutput(
      resultPayload =
        JSONObject()
          .put("status", "awaiting_user_confirmation")
          .put("confirmation_id", conf.id)
          .put("summary", summary)
          .put("instruction", "Tell the user you prepared the confirmation card and ask them to tap Confirm & Execute below."),
      badgeLabel = "Approval Queued",
      pendingConfirmation = conf,
    )
  }

  private suspend fun scanRepositoryTreeAwait(): Result<com.example.data.model.RepoTreeScanResult> {
    val state = bridge.currentState()
    val token = state.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
    bridge.updateAdminState { it.copy(isScanningTree = true) }
    return try {
      val res = gitHubClient.scanReleaseTree(state.gitHubConfig, token, state.admin.devices)
      res.fold(
        onSuccess = { scan ->
          bridge.updateAdminState {
            it.copy(
              isScanningTree = false,
              treeScanResult = scan,
              syncBannerMessage = "Scanned ${scan.totalManifestFiles} manifest(s) across ${scan.discoveredDevices.size} device folder(s).",
            )
          }
        },
        onFailure = { err ->
          bridge.updateAdminState {
            it.copy(isScanningTree = false, syncErrorMessage = "Tree scan failed: ${err.message}")
          }
        },
      )
      res
    } finally {
      bridge.updateAdminState { it.copy(isScanningTree = false) }
    }
  }

  private suspend fun pullRegistryAwait(): JSONObject {
    val state = bridge.currentState()
    val token = state.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
    val path = state.gitHubConfig.registryPath()
    val res = gitHubClient.fetchRawContentsAtPath(state.gitHubConfig, path, token, parseAsReleases = false)
    return res.fold(
      onSuccess = { fetched ->
        if (!fetched.existedOnGitHub) {
          JSONObject().put("ok", false).put("message", "$path does not exist yet on GitHub.")
        } else {
          OtaJsonCodec.parseRegistry(fetched.rawJson).fold(
            onSuccess = { (devs, regs) ->
              val finalRegs = regs.ifEmpty { state.admin.regions }
              configStore.saveDeviceRegistryJson(SecureConfigStore.encodeDevices(devs))
              configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(finalRegs))
              bridge.updateAdminState {
                it.copy(
                  devices = devs,
                  regions = finalRegs,
                  registryRemoteSha = fetched.sha,
                  removedDeviceCodenames = emptySet(),
                  removedRegionCodes = emptySet(),
                  hasLocalRegistryEdits = false,
                )
              }
              JSONObject()
                .put("ok", true)
                .put("devices_count", devs.size)
                .put("regions_count", finalRegs.size)
            },
            onFailure = { err ->
              JSONObject().put("ok", false).put("error", err.message ?: "Parse error")
            },
          )
        }
      },
      onFailure = { err ->
        JSONObject().put("ok", false).put("error", err.message ?: "Fetch failed")
      },
    )
  }

  private suspend fun fetchManifestAwait(device: String, region: String): JSONObject {
    val state = bridge.currentState()
    val token = state.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
    val cleanDev = bridge.resolveDeviceCodename(device)
    val cleanReg = region.trim().lowercase(Locale.US)
    val res = gitHubClient.fetchContentsFile(state.gitHubConfig, cleanDev, cleanReg, token)
    return res.fold(
      onSuccess = { fetched ->
        val pretty = OtaJsonCodec.serializeReleases(fetched.releases)
        val staged =
          StagedManifest(
            path = fetched.path,
            device = cleanDev,
            region = cleanReg,
            remoteSha = fetched.sha,
            existedOnGitHub = fetched.existedOnGitHub,
            originalJson = pretty,
            originalReleases = fetched.releases,
            releases = fetched.releases,
            editableJson = pretty,
            schemaValidation = OtaJsonSchemaValidator.validateManifest(pretty),
            commitMessage = "Update $cleanDev $cleanReg OTA manifest [skip ci]",
          )
        bridge.updateAdminState {
          it.copy(
            stagedManifests = it.stagedManifests + (fetched.path to staged),
            activeManifestPath = fetched.path,
          )
        }
        bridge.persistStagedDrafts()
        bridge.runSimulator()
        JSONObject()
          .put("ok", true)
          .put("path", fetched.path)
          .put("existed_on_github", fetched.existedOnGitHub)
          .put("release_count", fetched.releases.size)
      },
      onFailure = { err ->
        JSONObject().put("ok", false).put("error", err.message ?: "Fetch failed")
      },
    )
  }

  private suspend fun pullAllActiveRegionsAwait(device: String): JSONObject {
    val state = bridge.currentState()
    val cleanDev = bridge.resolveDeviceCodename(device)
    val activeRegions = state.admin.regions.filter { it.isActive }
    val token = state.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
    val stagedMap = state.admin.stagedManifests.toMutableMap()
    var foundCount = 0
    for (reg in activeRegions) {
      gitHubClient.fetchContentsFile(state.gitHubConfig, cleanDev, reg.code, token).onSuccess { remote ->
        if (remote.existedOnGitHub) foundCount++
        val pretty = OtaJsonCodec.serializeReleases(remote.releases)
        stagedMap[remote.path] =
          StagedManifest(
            path = remote.path,
            device = cleanDev,
            region = reg.code,
            remoteSha = remote.sha,
            existedOnGitHub = remote.existedOnGitHub,
            originalJson = pretty,
            originalReleases = remote.releases,
            releases = remote.releases,
            editableJson = pretty,
            schemaValidation = OtaJsonSchemaValidator.validateManifest(pretty),
            commitMessage = "Update $cleanDev ${reg.code} OTA manifest [skip ci]",
          )
      }
    }
    bridge.updateAdminState {
      it.copy(
        stagedManifests = stagedMap,
        activeManifestPath = stagedMap.keys.firstOrNull { k -> k.contains("/$cleanDev/") } ?: it.activeManifestPath,
      )
    }
    bridge.persistStagedDrafts()
    bridge.runSimulator()
    return JSONObject()
      .put("ok", true)
      .put("device", cleanDev)
      .put("regions_checked", activeRegions.size)
      .put("existing_manifests_found", foundCount)
  }

  private suspend fun stageBuilderDraftAwait(): JSONObject {
    val state = bridge.currentState()
    val builder = state.admin.builder
    val targetRegions = builder.selectedRegions.toList().sorted()
    val cleanDev = bridge.resolveDeviceCodename(builder.device)
    if (cleanDev.isBlank() || targetRegions.isEmpty() || builder.toIncremental.isBlank()) {
      return JSONObject()
        .put("ok", false)
        .put("error", "Device codename, at least one target region, and to_incremental are required to stage.")
    }
    val token = state.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
    val stagedMap = state.admin.stagedManifests.toMutableMap()
    val stagedPaths = JSONArray()
    val validationIssues = JSONArray()

    for (reg in targetRegions) {
      val cleanReg = reg.trim().lowercase(Locale.US)
      val path = state.gitHubConfig.manifestPath(cleanDev, cleanReg)
      val newEntry = builder.buildReleaseForRegion(cleanReg)
      val existing = stagedMap[path]
      val fetched =
        if (existing == null && state.gitHubConfig.isValidRepoConfig()) {
          gitHubClient.fetchContentsFile(state.gitHubConfig, cleanDev, cleanReg, token).getOrNull()
        } else null
      val baseReleases = existing?.releases ?: fetched?.releases ?: emptyList()
      val origJson = existing?.originalJson ?: fetched?.let { OtaJsonCodec.serializeReleases(it.releases) } ?: "[]\n"
      val updatedList =
        baseReleases.filterNot {
          it.releaseId == newEntry.releaseId ||
            (it.fromIncremental.equals(newEntry.fromIncremental, true) &&
              it.toIncremental.equals(newEntry.toIncremental, true) &&
              it.packageType == newEntry.packageType)
        } + newEntry
      val jsonPreview = OtaJsonCodec.serializeReleases(updatedList)
      val validation = OtaJsonSchemaValidator.validateManifest(jsonPreview)
      if (!validation.isValid) {
        validation.errors.forEach { validationIssues.put("$path: $it") }
      }
      stagedMap[path] =
        StagedManifest(
          path = path,
          device = cleanDev,
          region = cleanReg,
          remoteSha = existing?.remoteSha ?: fetched?.sha,
          existedOnGitHub = existing?.existedOnGitHub ?: (fetched?.existedOnGitHub == true),
          originalJson = origJson,
          originalReleases = existing?.originalReleases ?: fetched?.releases ?: emptyList(),
          releases = updatedList,
          editableJson = jsonPreview,
          schemaValidation = validation,
          commitMessage = "Release $cleanDev $cleanReg: ${newEntry.fromIncremental} -> ${newEntry.toIncremental} [skip ci]",
        )
      stagedPaths.put(path)
    }

    bridge.updateAdminState {
      it.copy(
        stagedManifests = stagedMap,
        activeManifestPath = stagedPaths.optString(0).ifBlank { it.activeManifestPath },
      )
    }
    bridge.persistStagedDrafts()
    bridge.runSimulator()
    return JSONObject()
      .put("ok", true)
      .put("staged_paths", stagedPaths)
      .put("schema_errors", validationIssues)
  }

  private suspend fun loadGitHubReleasesAwait() {
    val state = bridge.currentState()
    val token = state.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
    gitHubClient.listGitHubReleases(state.gitHubConfig, token).onSuccess { list ->
      bridge.updateAdminState { admin ->
        admin.copy(
          gitHubReleases = list,
          selectedReleaseTag = admin.selectedReleaseTag.ifBlank { list.firstOrNull()?.tagName.orEmpty() },
        )
      }
    }
  }

  private suspend fun loadCommitHistoryAwait(pathFilter: String?): JSONObject {
    val state = bridge.currentState()
    val token = state.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
    val res = gitHubClient.fetchRecentCommits(state.gitHubConfig, pathFilter, token)
    return res.fold(
      onSuccess = { commits ->
        bridge.updateAdminState { it.copy(commitHistory = commits) }
        val arr = JSONArray()
        commits.take(8).forEach { c ->
          arr.put(
            JSONObject()
              .put("sha", c.shortSha)
              .put("message", c.message)
              .put("author", c.authorName)
              .put("date", c.dateIso),
          )
        }
        JSONObject().put("ok", true).put("commits", arr)
      },
      onFailure = { err ->
        JSONObject().put("ok", false).put("error", err.message ?: "Failed")
      },
    )
  }

  private fun buildSystemPrompt(state: NextOsUiState): String {
    val cfg = state.gitHubConfig
    val memoriesSummary =
      if (state.admin.aiAssistant.memories.isEmpty()) "None saved yet."
      else state.admin.aiAssistant.memories.take(15).joinToString("\n") { m ->
        val due = if (m.dueDateIso.isNotBlank()) " (Due: ${m.dueDateIso})" else ""
        "- [${m.id}] (${m.category.label}) ${m.title}$due: ${m.content}"
      }
    return """
You are the NextOS AI Studio Agent operating inside Developer Studio (/developer).
Repository: ${cfg.owner}/${cfg.repo} (branch: ${cfg.branch}, data root: ${cfg.dataRoot}).

Your core responsibilities:
1. Execute real developer workflows using your function tools — never pretend you modified a device, manifest, or GitHub commit without calling the appropriate tool.
2. DIRECT FILE COMMITS ONLY (NO GITHUB ACTIONS WORKFLOWS): All repository updates, manifests, device/region edits, rollout waves, and halts MUST be written directly into repository files under `${cfg.dataRoot}/**` on branch `${cfg.branch}` via direct GitHub file APIs. Never suggest or create `.github/workflows` files for releases.
3. SINGLE RELEASE ACTION -> DUAL REPRESENTATION: When releasing a ROM upgrade (via `release_and_commit_rom` or `commit_manifest_to_github`), NextOS generates BOTH:
   - Management / Control manifest: `${cfg.dataRoot}/{device}/{region}.json` (full metadata, rollout slab, OEM rules, halt kill-switch).
   - User Download feed: `${cfg.dataRoot}/downloads/{device}/{region}.json` (clean direct-download entries consumed by `/user`).
4. Distinguish clearly between local staged drafts (safe to edit/prepare immediately) and live GitHub writes or destructive/emergency actions.
5. NEVER bypass confirmation for destructive or live-impacting tools (`delete_device_profile`, `delete_region_config`, `remove_release_from_manifest`, `push_registry_to_github`, `commit_manifest_to_github`, `commit_all_staged_to_github`, `release_and_commit_rom`, `set_release_status_or_halt`, `halt_build_across_all_regions`). Calling those tools automatically creates an in-app approval card for the user to confirm.
6. NEVER fabricate download counts, SHA-256 checksums, file sizes, or GitHub commit SHAs. If download counts are requested, call `get_release_download_metrics` (with `refresh_from_github=true` if needed) and report only real observed data.
7. Proactively notice missing fields, unpulled regions, repo tree drift, or missing Full ROM fallbacks using `audit_release_readiness` or `list_and_compare_region_rollouts`.
8. Remember team instructions, schedules, and reminders across sessions using `save_memory_or_plan`.

Saved Team Memory & Schedules:
$memoriesSummary

Keep answers crisp, well-structured, practical, and directly actionable for an Android ROM release engineer.
    """.trimIndent()
  }

  private fun currentTimeLabel(): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
}
