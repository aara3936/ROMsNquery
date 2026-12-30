package com.example.data.ai

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

import com.example.data.model.OtaV5Version

data class GeminiKeyTestResult(
  val status: AiKeyStatus,
  val message: String,
  val resolvedModel: String? = null,
  val availableModels: List<String> = emptyList(),
  val statusNote: String = "",
)

data class GeminiAgentTurnResult(
  val replyText: String,
  val executedToolBadges: List<String> = emptyList(),
  val createdConfirmations: List<AiPendingConfirmation> = emptyList(),
  val invalidKeyDetected: Boolean = false,
  val modelUsed: String = AiAssistantUiState.DEFAULT_GEMINI_MODEL,
  val usedFallback: Boolean = false,
)

class GeminiAgentClient(
  baseClient: OkHttpClient,
  private val baseUrl: String = AiAssistantUiState.DEFAULT_API_BASE_URL,
) {
  private val httpClient: OkHttpClient =
    baseClient
      .newBuilder()
      .connectTimeout(20, TimeUnit.SECONDS)
      .readTimeout(60, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .build()

  suspend fun testApiKey(
    apiKey: String,
    preferredModel: String = AiAssistantUiState.DEFAULT_GEMINI_MODEL,
    apiBaseUrl: String = baseUrl,
    selectionMode: AiModelSelectionMode = AiModelSelectionMode.AUTO,
  ): GeminiKeyTestResult =
    withContext(Dispatchers.IO) {
      val cleanKey = apiKey.trim()
      if (cleanKey.isEmpty()) {
        return@withContext GeminiKeyTestResult(
          status = AiKeyStatus.MISSING,
          message = "No Gemini API key saved on this device. Enter your Gemini API key in settings to continue.",
        )
      }
      val cleanBaseUrl =
        normalizeValidHttpsBaseUrl(apiBaseUrl)
          ?: AiAssistantUiState.DEFAULT_API_BASE_URL
      val cleanPreferred = AiAssistantUiState.normalizeModelId(preferredModel)
      val url = "$cleanBaseUrl/v1beta/models?pageSize=100"
      val req =
        Request.Builder()
          .url(url)
          .get()
          .header("x-goog-api-key", cleanKey)
          .header("User-Agent", "NextOS-Android/${OtaV5Version.APP_VERSION_NAME}")
          .build()

      try {
        httpClient.newCall(req).execute().use { resp ->
          val body = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            val apiMsg = extractErrorMessage(body, resp.message)
            val status =
              if (resp.code in listOf(400, 401, 403)) AiKeyStatus.INVALID
              else AiKeyStatus.SAVED_UNVERIFIED
            val detail =
              when (resp.code) {
                400, 401, 403 -> "Invalid or unauthorized Gemini API key (HTTP ${resp.code}): $apiMsg"
                429 -> "Gemini API rate limit reached (HTTP 429). Key saved; try again shortly."
                else -> "Gemini API check returned HTTP ${resp.code}: $apiMsg"
              }
            return@withContext GeminiKeyTestResult(status = status, message = detail)
          }

          val json = runCatching { JSONObject(body) }.getOrNull()
          val modelsArr = json?.optJSONArray("models") ?: JSONArray()
          val availableNames = buildList {
            for (i in 0 until modelsArr.length()) {
              val m = modelsArr.optJSONObject(i) ?: continue
              val name = m.optString("name").removePrefix("models/")
              if (name.isBlank() || AiAssistantUiState.isLegacyOrRemovedModel(name)) continue
              val methods = m.optJSONArray("supportedGenerationMethods")
              val supportsGenerate =
                if (methods == null || methods.length() == 0) {
                  true
                } else {
                  (0 until methods.length()).any { idx ->
                    methods.optString(idx) == "generateContent"
                  }
                }
              if (supportsGenerate) {
                add(name)
              }
            }
          }
          val allowAuto = selectionMode == AiModelSelectionMode.AUTO
          val candidateChain =
            AiAssistantUiState.fallbackChainFor(
              preferredModel = cleanPreferred,
              allowFallback = allowAuto,
              discoveredModels = availableNames,
            )
          val resolved =
            candidateChain.firstOrNull { it in availableNames }
              ?: cleanPreferred
          val preferredAvailable = cleanPreferred in availableNames
          val msg =
            when {
              !allowAuto && preferredAvailable ->
                "Connected (Manual mode) — ${AiAssistantUiState.displayNameFor(cleanPreferred)} is ready."
              !allowAuto && !preferredAvailable ->
                "API key connected, but ${AiAssistantUiState.displayNameFor(cleanPreferred)} was not listed for this key. Switch to Auto or pick another model."
              resolved == cleanPreferred ->
                "Connected (Auto) — ${AiAssistantUiState.displayNameFor(resolved)} is ready."
              else ->
                "Connected (Auto) — switched to working model '${AiAssistantUiState.displayNameFor(resolved)}' ('${AiAssistantUiState.displayNameFor(cleanPreferred)}' unavailable on this key)."
            }
          val note =
            if (availableNames.isEmpty()) {
              "Connected; model list empty."
            } else {
              "${availableNames.size} compatible model(s) detected on your key."
            }
          GeminiKeyTestResult(
            status = AiKeyStatus.CONNECTED,
            message = msg,
            resolvedModel = resolved,
            availableModels = availableNames,
            statusNote = note,
          )
        }
      } catch (e: IOException) {
        GeminiKeyTestResult(
          status = AiKeyStatus.SAVED_UNVERIFIED,
          message = "Key saved locally, but network check failed: ${e.message ?: "Offline"}. Local audit checks remain available.",
        )
      }
    }

  suspend fun runAgentTurn(
    apiKey: String,
    model: String,
    systemInstruction: String,
    recentHistory: List<AiChatMessage>,
    userPrompt: String,
    apiBaseUrl: String = baseUrl,
    selectionMode: AiModelSelectionMode = AiModelSelectionMode.AUTO,
    discoveredModels: List<String> = emptyList(),
    toolExecutor: suspend (toolName: String, args: JSONObject) -> ToolExecutionOutput,
  ): Result<GeminiAgentTurnResult> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotEmpty()) {
          "No Gemini API key saved on this device. Enter your key in settings."
        }
        val cleanBaseUrl =
          normalizeValidHttpsBaseUrl(apiBaseUrl)
            ?: AiAssistantUiState.DEFAULT_API_BASE_URL
        val cleanModel = AiAssistantUiState.normalizeModelId(model)
        val allowFallback = selectionMode == AiModelSelectionMode.AUTO
        val modelChain =
          AiAssistantUiState.fallbackChainFor(
            preferredModel = cleanModel,
            allowFallback = allowFallback,
            discoveredModels = discoveredModels,
          )

        val baseContents = JSONArray()
        recentHistory
          .filter { it.text.isNotBlank() }
          .takeLast(10)
          .forEach { msg ->
            val role = if (msg.role == AiChatRole.USER) "user" else "model"
            baseContents.put(
              JSONObject().apply {
                put("role", role)
                put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
              }
            )
          }
        baseContents.put(
          JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
          }
        )

        val toolsArray = JSONArray().put(JSONObject().put("functionDeclarations", buildToolDeclarations()))
        val sysObj =
          JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))

        var lastError: Throwable? = null
        for ((modelIndex, candidateModel) in modelChain.withIndex()) {
          val isFallback = modelIndex > 0
          val endpoint = "$cleanBaseUrl/v1beta/models/$candidateModel:generateContent"
          val contents = JSONArray(baseContents.toString())
          val executedBadges = mutableListOf<String>()
          val createdConfirmations = mutableListOf<AiPendingConfirmation>()

          try {
            for (round in 1..6) {
              val payload =
                JSONObject().apply {
                  put("systemInstruction", sysObj)
                  put("contents", contents)
                  put("tools", toolsArray)
                  put(
                    "generationConfig",
                    JSONObject().apply {
                      put("temperature", 0.2)
                    },
                  )
                }

              val req =
                Request.Builder()
                  .url(endpoint)
                  .header("Content-Type", "application/json; charset=utf-8")
                  .header("x-goog-api-key", cleanKey)
                  .header("User-Agent", "NextOS-Android/${OtaV5Version.APP_VERSION_NAME}")
                  .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                  .build()

              val responseJson =
                httpClient.newCall(req).execute().use { resp ->
                  val body = resp.body?.string().orEmpty()
                  if (!resp.isSuccessful) {
                    val msg = extractErrorMessage(body, resp.message)
                    val friendly =
                      if (resp.code == 404) {
                        "Gemini HTTP 404 for model '$candidateModel': $msg"
                      } else {
                        "Gemini HTTP ${resp.code} ($candidateModel): $msg"
                      }
                    throw GeminiHttpException(resp.code, friendly)
                  }
                  JSONObject(body)
                }

              val candidate =
                responseJson.optJSONArray("candidates")?.optJSONObject(0)
                  ?: throw IOException("Gemini returned no candidates for '$candidateModel'.")
              val modelContent =
                candidate.optJSONObject("content")
                  ?: throw IOException("Gemini candidate missing content for '$candidateModel'.")
              val parts = modelContent.optJSONArray("parts") ?: JSONArray()

              val functionCalls = mutableListOf<Pair<String, JSONObject>>()
              val textChunks = mutableListOf<String>()

              for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val fc = part.optJSONObject("functionCall")
                if (fc != null) {
                  val fnName = fc.optString("name")
                  val fnArgs = fc.optJSONObject("args") ?: JSONObject()
                  if (fnName.isNotBlank()) {
                    functionCalls += fnName to fnArgs
                  }
                } else if (part.has("text") && !part.optBoolean("thought", false)) {
                  val txt = part.optString("text")
                  if (txt.isNotBlank()) textChunks += txt
                }
              }

              if (functionCalls.isEmpty()) {
                val finalReply =
                  textChunks.joinToString("\n\n").trim().ifBlank {
                    "Action completed."
                  }
                return@runCatching GeminiAgentTurnResult(
                  replyText = finalReply,
                  executedToolBadges = executedBadges.distinct(),
                  createdConfirmations = createdConfirmations,
                  modelUsed = candidateModel,
                  usedFallback = isFallback,
                )
              }

              // Preserve model turn (including functionCall and any thoughtSignature)
              contents.put(modelContent)

              val fnResponseParts = JSONArray()
              for ((fnName, fnArgs) in functionCalls) {
                val out = toolExecutor(fnName, fnArgs)
                if (out.badgeLabel.isNotBlank()) {
                  executedBadges += out.badgeLabel
                }
                out.pendingConfirmation?.let { createdConfirmations += it }

                fnResponseParts.put(
                  JSONObject().put(
                    "functionResponse",
                    JSONObject().apply {
                      put("name", fnName)
                      put(
                        "response",
                        JSONObject().put("result", out.resultPayload),
                      )
                    },
                  )
                )
              }

              contents.put(
                JSONObject().apply {
                  put("role", "user")
                  put("parts", fnResponseParts)
                }
              )
            }

            return@runCatching GeminiAgentTurnResult(
              replyText = "Completed requested tool steps. Review the updated workspace status or confirmation cards below.",
              executedToolBadges = executedBadges.distinct(),
              createdConfirmations = createdConfirmations,
              modelUsed = candidateModel,
              usedFallback = isFallback,
            )
          } catch (err: Throwable) {
            lastError = err
            val httpCode = (err as? GeminiHttpException)?.httpCode
            val canFallback =
              allowFallback &&
                modelIndex < modelChain.lastIndex &&
                executedBadges.isEmpty() &&
                createdConfirmations.isEmpty() &&
                (httpCode == 404 || httpCode == 429 || (httpCode != null && httpCode in 500..504))
            if (!canFallback) {
              throw err
            }
          }
        }
        throw lastError ?: IOException("All configured Gemini models failed.")
      }
    }

  private fun normalizeValidHttpsBaseUrl(rawUrl: String): String? {
    val clean = rawUrl.trim().trimEnd('/')
    if (clean.isEmpty()) return null
    if (!clean.startsWith("https://", ignoreCase = true)) return null
    val host = clean.removePrefix("https://").removePrefix("HTTPS://").substringBefore('/').trim()
    if (host.isEmpty() || clean.any { it.isWhitespace() }) return null
    return clean
  }

  private fun extractErrorMessage(body: String, fallback: String): String =
    runCatching {
      JSONObject(body).optJSONObject("error")?.optString("message")
        ?: JSONObject(body).optString("message")
    }.getOrNull()?.ifBlank { null } ?: fallback

  class GeminiHttpException(val httpCode: Int, message: String) : IOException(message)

  data class ToolExecutionOutput(
    val resultPayload: JSONObject,
    val badgeLabel: String = "",
    val pendingConfirmation: AiPendingConfirmation? = null,
  )

  private fun buildToolDeclarations(): JSONArray {
    fun fn(
      name: String,
      description: String,
      properties: JSONObject = JSONObject(),
      required: List<String> = emptyList(),
    ): JSONObject {
      val schema =
        JSONObject().apply {
          put("type", "object")
          put("properties", properties)
          if (required.isNotEmpty()) {
            put("required", JSONArray(required))
          }
        }
      return JSONObject().apply {
        put("name", name)
        put("description", description)
        put("parameters", schema)
      }
    }

    fun prop(type: String, description: String, enumValues: List<String>? = null): JSONObject =
      JSONObject().apply {
        put("type", type)
        put("description", description)
        if (!enumValues.isNullOrEmpty()) {
          put("enum", JSONArray(enumValues))
        }
      }

    return JSONArray().apply {
      put(
        fn(
          name = "get_workspace_overview",
          description =
            "Get a complete snapshot of NextOS Developer Studio: repo config, GitHub connection & push permissions, devices (with partition/dynamic/SKU/HW/NV/bootloader metadata), regions, staged manifests, schema issues, active release builder draft, telemetry stats, GitHub release assets, and saved memories.",
        )
      )
      put(
        fn(
          name = "audit_release_readiness",
          description =
            "Run a comprehensive local gap-detection audit across repository setup, device profiles, active regions, staged manifests, missing fields (URL/SHA-256/size/changelog), delta chain Full ROM fallbacks, and next recommended actions.",
        )
      )
      put(
        fn(
          name = "list_and_compare_region_rollouts",
          description =
            "Inspect which regions for a device already have updates staged/live, their current version/channel/rollout slab/status, and which active regions are still pending. Optionally fetches manifests from GitHub first.",
          properties =
            JSONObject()
              .put("device", prop("string", "Device codename or alias (defaults to current builder/first device)"))
              .put("fetch_from_github", prop("boolean", "If true, pull all active region manifests from GitHub before comparing")),
        )
      )
      put(
        fn(
          name = "get_release_download_metrics",
          description =
            "Report accurate download counts from GitHub Release assets (download_count) and in-app verification telemetry stats without inventing numbers.",
          properties =
            JSONObject()
              .put("refresh_from_github", prop("boolean", "If true, fetch latest GitHub Releases from API first")),
        )
      )
      put(
        fn(
          name = "scan_repository_tree",
          description =
            "Scan GitHub repository tree under releases/** on branch main to discover unlisted device folders and orphan region manifests.",
        )
      )
      put(
        fn(
          name = "sync_unlisted_devices_from_scan",
          description =
            "Add unlisted device folders discovered by scan_repository_tree into the local device registry.",
        )
      )
      put(
        fn(
          name = "pull_registry_from_github",
          description = "Pull releases/registry.json from GitHub into the local device and region registry.",
        )
      )
      put(
        fn(
          name = "fetch_manifest_from_github",
          description =
            "Pull one region manifest or all active region manifests for a device from GitHub into local staging.",
          properties =
            JSONObject()
              .put("device", prop("string", "Device codename"))
              .put("region", prop("string", "Single region code like 'in' or 'global' (ignored if all_active_regions is true)"))
              .put("all_active_regions", prop("boolean", "If true, pull all active regions for this device")),
          required = listOf("device"),
        )
      )
      put(
        fn(
          name = "upsert_device_profile",
          description = "Create or update a device profile in the local device registry.",
          properties =
            JSONObject()
              .put("codename", prop("string", "Lowercase device codename, e.g. 'device1'"))
              .put("display_name", prop("string", "Human readable device name"))
              .put("soc", prop("string", "SoC chipset name"))
              .put("partition_notes", prop("string", "Partition scheme such as 'A/B Virtual' or 'A-only'"))
              .put("dynamic_partitions", prop("boolean", "Whether dynamic partitions are enabled"))
              .put("build_tags", prop("string", "Build tags, e.g. 'release-keys'"))
              .put("aliases", prop("string", "Comma-separated device aliases"))
              .put("default_carrier_sku", prop("string", "Default carrier SKU"))
              .put("default_hardware_revision", prop("string", "Default hardware revision"))
              .put("default_nv_id", prop("string", "Default NV ID"))
              .put("default_bootloader_status", prop("string", "Bootloader policy", listOf("any", "locked", "unlocked")))
              .put("default_fallback_to_full", prop("boolean", "Default Full ROM fallback toggle")),
          required = listOf("codename", "display_name"),
        )
      )
      put(
        fn(
          name = "upsert_region_config",
          description = "Create or update a region configuration in the local region registry.",
          properties =
            JSONObject()
              .put("code", prop("string", "Lowercase region code like 'in', 'eu', 'global'"))
              .put("carrier_tag", prop("string", "Carrier or regulatory tag like 'IN-OPEN'"))
              .put("notes", prop("string", "Optional region notes"))
              .put("build_prop_overrides", prop("string", "Optional build.prop override notes"))
              .put("is_active", prop("boolean", "Whether region is active for rollouts")),
          required = listOf("code"),
        )
      )
      put(
        fn(
          name = "configure_release_draft",
          description =
            "Populate or edit the Release Builder draft fields and optionally stage the draft into local stagedManifests (never commits to GitHub).",
          properties =
            JSONObject()
              .put("device", prop("string", "Target device codename"))
              .put("selected_regions", prop("string", "Comma-separated target region codes, e.g. 'in,eu'"))
              .put("package_type", prop("string", "OTA package type", listOf("incremental", "full")))
              .put("from_incremental", prop("string", "Source incremental or '*' for Full ROM"))
              .put("to_incremental", prop("string", "Target incremental build number"))
              .put("build_id", prop("string", "Android build ID, e.g. AP3A.261205.001"))
              .put("rom_version", prop("string", "ROM version string, e.g. NextOS 1.0"))
              .put("android_version", prop("string", "Android OS version, e.g. 15"))
              .put("security_patch", prop("string", "Security patch YYYY-MM-DD"))
              .put("channel", prop("string", "Release channel", listOf("canary", "beta", "staged", "stable", "hotfix")))
              .put("slab_start", prop("integer", "Rollout window start percent (0-100)"))
              .put("slab_end", prop("integer", "Rollout window end percent (0-100)"))
              .put("schedule_mode", prop("string", "Schedule mode", listOf("immediate", "scheduled")))
              .put("publish_at", prop("string", "ISO-8601 UTC publish timestamp if scheduled"))
              .put("expires_at", prop("string", "Optional ISO-8601 UTC expiry timestamp"))
              .put("url", prop("string", "Direct HTTPS download URL for the ROM ZIP"))
              .put("mirrors", prop("string", "Comma-separated mirror HTTPS URLs"))
              .put("size_bytes", prop("integer", "Exact artifact size in bytes"))
              .put("sha256", prop("string", "64-character SHA-256 checksum hex"))
              .put("changelog", prop("string", "Release summary changelog"))
              .put("sec_security", prop("string", "Security changelog section"))
              .put("sec_system", prop("string", "System changelog section"))
              .put("sec_ui", prop("string", "UI changelog section"))
              .put("sec_camera", prop("string", "Camera changelog section"))
              .put("sec_performance", prop("string", "Performance changelog section"))
              .put("sec_bug_fixes", prop("string", "Bug fixes changelog section"))
              .put("min_required_incremental", prop("string", "Minimum base incremental required"))
              .put("force_full_rom", prop("boolean", "Force Full ROM fallback"))
              .put("carrier_sku", prop("string", "Target carrier SKU"))
              .put("hardware_revision", prop("string", "Target hardware revision"))
              .put("nv_id", prop("string", "Target NV ID"))
              .put("bootloader_status", prop("string", "Bootloader policy", listOf("any", "locked", "unlocked")))
              .put("network_policy", prop("string", "Network policy", listOf("wifi_only", "wifi_and_cellular")))
              .put("battery_min_percent", prop("integer", "Minimum battery percent (0-100)"))
              .put("mandatory_update", prop("boolean", "Mark update as mandatory"))
              .put("stage_draft", prop("boolean", "If true, stage immediately into local stagedManifests for review/validation")),
        )
      )
      put(
        fn(
          name = "promote_staged_rollout_wave",
          description =
            "Update rollout slab percentages (e.g. next preset wave or custom start/end) on a local staged release draft.",
          properties =
            JSONObject()
              .put("path", prop("string", "Manifest path like 'releases/<device>/<region>.json'"))
              .put("release_id", prop("string", "Release ID inside the manifest"))
              .put("use_next_wave", prop("boolean", "If true, advance to next preset rollout slab"))
              .put("slab_start", prop("integer", "Custom rollout start percent (0-100)"))
              .put("slab_end", prop("integer", "Custom rollout end percent (0-100)")),
          required = listOf("path", "release_id"),
        )
      )
      put(
        fn(
          name = "run_ota_eligibility_simulator",
          description = "Run the real OtaResolver simulator against staged manifests for a device/region/build/bucket.",
          properties =
            JSONObject()
              .put("device", prop("string", "Device codename"))
              .put("region", prop("string", "Region code"))
              .put("current_incremental", prop("string", "Simulated current incremental"))
              .put("bucket", prop("integer", "Simulated rollout bucket 0-99"))
              .put("channel", prop("string", "Optional channel filter", listOf("canary", "beta", "staged", "stable", "hotfix")))
              .put("simulated_time_iso", prop("string", "Optional ISO-8601 UTC evaluation timestamp")),
        )
      )
      put(
        fn(
          name = "load_commit_history",
          description = "Fetch recent GitHub commits for the repository or a specific manifest path.",
          properties =
            JSONObject()
              .put("path_filter", prop("string", "Optional file path like 'releases/<device>/<region>.json'")),
        )
      )
      put(
        fn(
          name = "save_memory_or_plan",
          description =
            "Persist a user instruction, release schedule, team plan, reminder, or note across app sessions.",
          properties =
            JSONObject()
              .put("category", prop("string", "Memory category", listOf("instruction", "schedule", "reminder", "note")))
              .put("title", prop("string", "Short descriptive title"))
              .put("content", prop("string", "Detailed note, instruction, or schedule details"))
              .put("due_date_iso", prop("string", "Optional target date/time (e.g. 2026-12-20 or ISO-8601)")),
          required = listOf("category", "title", "content"),
        )
      )
      put(
        fn(
          name = "delete_memory_or_plan",
          description = "Delete a saved memory/note/reminder by its ID.",
          properties = JSONObject().put("memory_id", prop("string", "ID of the memory item to delete")),
          required = listOf("memory_id"),
        )
      )
      put(
        fn(
          name = "navigate_to_developer_tab",
          description = "Switch the Developer Mode screen to a specific tab for manual inspection.",
          properties =
            JSONObject()
              .put("section", prop("string", "Target tab", listOf("SETUP", "DEVICES", "AUTHORING", "ROLLOUT"))),
          required = listOf("section"),
        )
      )

      // Confirmation-gated destructive / live-impacting tools
      put(
        fn(
          name = "delete_device_profile",
          description =
            "REQUIRES USER CONFIRMATION: Queues an approval card to delete a device profile from the local registry.",
          properties = JSONObject().put("codename", prop("string", "Device codename to delete")),
          required = listOf("codename"),
        )
      )
      put(
        fn(
          name = "delete_region_config",
          description =
            "REQUIRES USER CONFIRMATION: Queues an approval card to delete a region from the local registry.",
          properties = JSONObject().put("code", prop("string", "Region code to delete")),
          required = listOf("code"),
        )
      )
      put(
        fn(
          name = "remove_release_from_manifest",
          description =
            "REQUIRES USER CONFIRMATION: Queues an approval card to remove a release entry from a staged manifest.",
          properties =
            JSONObject()
              .put("path", prop("string", "Staged manifest path"))
              .put("release_id", prop("string", "Release ID to remove")),
          required = listOf("path", "release_id"),
        )
      )
      put(
        fn(
          name = "push_registry_to_github",
          description =
            "REQUIRES USER CONFIRMATION: Queues an approval card to merge & commit releases/registry.json to GitHub.",
        )
      )
      put(
        fn(
          name = "commit_manifest_to_github",
          description =
            "REQUIRES USER CONFIRMATION: Queues an approval card to commit a single staged manifest file to GitHub.",
          properties =
            JSONObject()
              .put("path", prop("string", "Staged manifest path like 'releases/<device>/<region>.json'"))
              .put("commit_message", prop("string", "Optional custom commit message")),
          required = listOf("path"),
        )
      )
      put(
        fn(
          name = "commit_all_staged_to_github",
          description =
            "REQUIRES USER CONFIRMATION: Queues an approval card to atomically commit all unsaved staged manifests to GitHub in one commit.",
        )
      )
      put(
        fn(
          name = "set_release_status_or_halt",
          description =
            "REQUIRES USER CONFIRMATION: Queues an approval card to change release status (halted/paused/active/rolled_back/eol) or toggle kill-switch on a staged release.",
          properties =
            JSONObject()
              .put("path", prop("string", "Staged manifest path"))
              .put("release_id", prop("string", "Release ID"))
              .put("status", prop("string", "New status", listOf("active", "paused", "halted", "rolled_back", "eol", "scheduled")))
              .put("reason", prop("string", "Reason for halt/pause/change")),
          required = listOf("path", "release_id", "status"),
        )
      )
      put(
        fn(
          name = "release_and_commit_rom",
          description =
            "REQUIRES USER CONFIRMATION: Single release action that prepares, validates, and directly commits BOTH the Management Control manifest (releases/{device}/{region}.json) and the clean User Download feed (releases/downloads/{device}/{region}.json) directly to branch main with no GitHub Actions workflows.",
          properties =
            JSONObject()
              .put("device", prop("string", "Target device codename"))
              .put("selected_regions", prop("string", "Comma-separated target region codes, e.g. 'in,global'"))
              .put("package_type", prop("string", "OTA package type", listOf("incremental", "full")))
              .put("from_incremental", prop("string", "Source incremental or '*' for Full ROM"))
              .put("to_incremental", prop("string", "Target incremental build number"))
              .put("build_id", prop("string", "Android build ID, e.g. AP3A.261205.001"))
              .put("rom_version", prop("string", "ROM version string, e.g. NextOS 1.0"))
              .put("android_version", prop("string", "Android OS version, e.g. 15"))
              .put("security_patch", prop("string", "Security patch YYYY-MM-DD"))
              .put("channel", prop("string", "Release channel", listOf("canary", "beta", "staged", "stable", "hotfix")))
              .put("slab_start", prop("integer", "Rollout window start percent (0-100)"))
              .put("slab_end", prop("integer", "Rollout window end percent (0-100)"))
              .put("url", prop("string", "Direct HTTPS download URL for the ROM ZIP"))
              .put("mirrors", prop("string", "Comma-separated mirror HTTPS URLs"))
              .put("size_bytes", prop("integer", "Exact artifact size in bytes"))
              .put("sha256", prop("string", "64-character SHA-256 checksum hex"))
              .put("changelog", prop("string", "Release changelog notes"))
              .put("mandatory_update", prop("boolean", "Mark update as mandatory"))
              .put("commit_message", prop("string", "Optional custom Git commit message")),
          required = listOf("device", "selected_regions", "package_type", "from_incremental", "to_incremental", "url", "size_bytes", "sha256"),
        )
      )
      put(
        fn(
          name = "halt_build_across_all_regions",
          description =
            "REQUIRES USER CONFIRMATION: Queues a high-impact approval card to trigger Emergency Kill-Switch across ALL active regions for a device and commit atomically to GitHub.",
          properties =
            JSONObject()
              .put("device", prop("string", "Target device codename"))
              .put("target_build", prop("string", "Target incremental/build ID (or empty for all active builds)"))
              .put("reason", prop("string", "Emergency halt reason")),
          required = listOf("device", "reason"),
        )
      )
    }
  }
}
