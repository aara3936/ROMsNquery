package com.example.data.ai

enum class AiKeyStatus(val label: String) {
  MISSING("Missing"),
  SAVED_UNVERIFIED("Saved (Not Tested)"),
  CONNECTED("Connected"),
  INVALID("Invalid Key"),
}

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
  val apiBaseUrlInput: String = "",
  val hasSavedApiKey: Boolean = false,
  val hasSavedBaseUrl: Boolean = false,
  val showApiKey: Boolean = false,
  val keyStatus: AiKeyStatus = AiKeyStatus.MISSING,
  val keyStatusMessage: String =
    "No Gemini API key saved on this device. Enter your API key and endpoint URL in settings to enable AI.",
  val isTestingKey: Boolean = false,
  val selectedModel: String = DEFAULT_GEMINI_MODEL,
  val isThinking: Boolean = false,
  val activeToolStatus: String? = null,
  val messages: List<AiChatMessage> = emptyList(),
  val memories: List<AiMemoryItem> = emptyList(),
  val auditReport: AiAuditGapReport? = null,
) {
  companion object {
    const val DEFAULT_GEMINI_MODEL = "hydrogen-4-gemini"
    const val FALLBACK_GEMINI_MODEL = "gemini-3.5-flash-lite"
    val MODEL_FALLBACK_CHAIN = listOf(DEFAULT_GEMINI_MODEL, FALLBACK_GEMINI_MODEL)
    val SUPPORTED_MODELS = MODEL_FALLBACK_CHAIN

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
      return if (clean.isEmpty() || isLegacyOrRemovedModel(clean) || clean !in SUPPORTED_MODELS) {
        DEFAULT_GEMINI_MODEL
      } else {
        clean
      }
    }

    fun fallbackChainFor(preferredModel: String?): List<String> {
      val primary = normalizeModelId(preferredModel)
      return (listOf(primary) + MODEL_FALLBACK_CHAIN).distinct()
    }
  }
}
