package com.example.data.ai

enum class AiKeyStatus(val label: String) {
  MISSING("Missing"),
  SAVED_UNVERIFIED("Saved (Not Tested)"),
  CONNECTED("Connected"),
  INVALID("Invalid Key"),
}

enum class AiModelSelectionMode(val wireValue: String, val label: String) {
  AUTO("auto", "Auto"),
  MANUAL("manual", "Manual");

  companion object {
    fun fromWire(value: String?): AiModelSelectionMode =
      entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: AUTO
  }
}

data class AiModelOption(
  val id: String,
  val displayName: String,
  val subtitle: String,
)

enum class AiChatRole {
  USER,
  ASSISTANT,
}

enum class AiConfirmationImpact(val label: String) {
  DESTRUCTIVE("Destructive Edit"),
  LIVE_COMMIT("Live GitHub Commit"),
  KILL_SWITCH("Emergency Kill-Switch"),
}

enum class AiMemoryCategory(val wireValue: String, val label: String) {
  INSTRUCTION("instruction", "Instruction"),
  SCHEDULE("schedule", "Release Plan"),
  REMINDER("reminder", "Reminder"),
  NOTE("note", "Team Note");

  companion object {
    fun fromWire(value: String?): AiMemoryCategory =
      entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: NOTE
  }
}

data class AiMemoryItem(
  val id: String,
  val category: AiMemoryCategory = AiMemoryCategory.NOTE,
  val title: String,
  val content: String,
  val dueDateIso: String = "",
  val createdAtIso: String = "",
)

data class AiPendingConfirmation(
  val id: String,
  val toolName: String,
  val title: String,
  val summary: String,
  val targetScope: String,
  val impact: AiConfirmationImpact,
  val argumentsJson: String,
  val isResolved: Boolean = false,
  val resolvedOutcome: String? = null,
)

data class AiChatMessage(
  val id: String,
  val role: AiChatRole,
  val text: String,
  val timestampLabel: String,
  val toolBadges: List<String> = emptyList(),
  val pendingConfirmation: AiPendingConfirmation? = null,
  val isLocalFallback: Boolean = false,
  val modelUsed: String = "",
)

data class AiAuditGapReport(
  val completedItems: List<String>,
  val pendingOrMissingItems: List<String>,
  val regionCoverageSummary: List<String>,
  val recommendedNextActions: List<String>,
  val generatedAtIso: String,
)

data class AiAssistantUiState(
  val apiKeyInput: String = "",
  val apiBaseUrlInput: String = DEFAULT_API_BASE_URL,
  val hasSavedApiKey: Boolean = false,
  val hasSavedBaseUrl: Boolean = true,
  val showApiKey: Boolean = false,
  val keyStatus: AiKeyStatus = AiKeyStatus.MISSING,
  val keyStatusMessage: String =
    "No Gemini API key saved on this device. Paste your AI Studio API key to connect automatically.",
  val isTestingKey: Boolean = false,
  val selectedModel: String = DEFAULT_GEMINI_MODEL,
  val modelSelectionMode: AiModelSelectionMode = AiModelSelectionMode.AUTO,
  val availableModels: List<String> = emptyList(),
  val verifiedWorkingModel: String = "",
  val lastModelStatusNote: String = "",
  val isThinking: Boolean = false,
  val activeToolStatus: String? = null,
  val messages: List<AiChatMessage> = emptyList(),
  val memories: List<AiMemoryItem> = emptyList(),
  val auditReport: AiAuditGapReport? = null,
) {
  companion object {
    const val DEFAULT_API_BASE_URL = "https://generativelanguage.googleapis.com"
    const val MODEL_FLASH_LITE = "gemini-3.5-flash-lite"
    const val MODEL_HYDROGEN = "gemini-4-hydrogen"
    const val MODEL_HELIUM = "gemini-4-helium"

    const val DEFAULT_GEMINI_MODEL = MODEL_FLASH_LITE
    const val FALLBACK_GEMINI_MODEL = MODEL_HYDROGEN

    val MODEL_OPTIONS: List<AiModelOption> =
      listOf(
        AiModelOption(
          id = MODEL_FLASH_LITE,
          displayName = "Gemini 3.5 Flashlight",
          subtitle = "Fast & reliable default",
        ),
        AiModelOption(
          id = MODEL_HYDROGEN,
          displayName = "Gemini 4 Hydrogen",
          subtitle = "Balanced reasoning",
        ),
        AiModelOption(
          id = MODEL_HELIUM,
          displayName = "Gemini 4 Helium",
          subtitle = "Deep analysis & agents",
        ),
      )

    val MODEL_FALLBACK_CHAIN = listOf(MODEL_FLASH_LITE, MODEL_HYDROGEN, MODEL_HELIUM)
    val SUPPORTED_MODELS = MODEL_FALLBACK_CHAIN

    fun displayNameFor(modelId: String?): String {
      val clean = modelId.orEmpty().trim().removePrefix("models/")
      return MODEL_OPTIONS.firstOrNull { it.id == clean }?.displayName ?: clean
    }

    fun isLegacyOrRemovedModel(raw: String?): Boolean {
      val clean = raw.orEmpty().trim().removePrefix("models/").lowercase()
      if (clean.isEmpty()) return true
      return clean.contains("2.5") ||
        clean.contains("2.0") ||
        clean.contains("1.5") ||
        clean.contains("1.0")
    }

    fun normalizeModelId(raw: String?): String {
      val clean = raw.orEmpty().trim().removePrefix("models/")
      if (clean.isEmpty() || isLegacyOrRemovedModel(clean)) {
        return DEFAULT_GEMINI_MODEL
      }
      // Migrate legacy reversed ID cleanly to canonical gemini-4-hydrogen
      val mapped =
        when (clean.lowercase()) {
          "hydrogen-4-gemini" -> MODEL_HYDROGEN
          "gemini-3.5-flash", "gemini-3.5-flashlight" -> MODEL_FLASH_LITE
          "gemini-4-hydrogen" -> MODEL_HYDROGEN
          "gemini-4-helium", "gemini-helium" -> MODEL_HELIUM
          else -> clean
        }
      return if (mapped in SUPPORTED_MODELS) mapped else DEFAULT_GEMINI_MODEL
    }

    /**
     * Resolves the ordered list of models to try:
     * - MANUAL mode (allowFallback = false): ONLY the exact model picked by the user.
     * - AUTO mode (allowFallback = true): primary model first, then remaining requested models,
     *   plus any live-discovered compatible models reported by the user's API key.
     */
    fun fallbackChainFor(
      preferredModel: String?,
      allowFallback: Boolean = true,
      discoveredModels: List<String> = emptyList(),
    ): List<String> {
      val primary = normalizeModelId(preferredModel)
      if (!allowFallback) {
        return listOf(primary)
      }
      val liveExtras =
        discoveredModels
          .map { it.trim().removePrefix("models/") }
          .filter { candidate ->
            candidate.isNotBlank() &&
              candidate.lowercase().startsWith("gemini-") &&
              !isLegacyOrRemovedModel(candidate)
          }
          .filterNot { candidate ->
            val low = candidate.lowercase()
            low.contains("embedding") ||
              low.contains("imagen") ||
              low.contains("tts") ||
              low.contains("veo") ||
              low.contains("audio")
          }
          .distinct()
          .take(3)
      val prioritizedDiscovered =
        MODEL_FALLBACK_CHAIN.filter { it in discoveredModels }
      return (listOf(primary) + prioritizedDiscovered + MODEL_FALLBACK_CHAIN + liveExtras).distinct()
    }
  }
}
