package com.example.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.ai.AiAssistantUiState
import com.example.data.ai.AiChatMessage
import com.example.data.ai.AiChatRole
import com.example.data.ai.AiMemoryCategory
import com.example.data.ai.AiMemoryItem
import com.example.data.download.DownloadHistoryItem
import com.example.data.download.DownloadStatus
import com.example.data.json.OtaJsonCodec
import com.example.data.json.OtaJsonSchemaValidator
import com.example.data.model.AccessControlBundle
import com.example.data.model.BetaApplication
import com.example.data.model.BetaFormSchema
import com.example.data.model.TombstoneRecord
import com.example.data.model.TrackControlState
import com.example.data.model.BootloaderRequirement
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.OtaV5RuntimeConfig
import com.example.data.model.PackageType
import com.example.data.model.PurgeReceipt
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.RolloutTelemetrySettings
import com.example.data.model.RolloutTelemetryStats
import com.example.ui.StagedManifest
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Context.otaDataStore: DataStore<Preferences> by preferencesDataStore(name = "nextos_prefs")

class SecureConfigStore(private val context: Context) {

  private object Keys {
    val OWNER = stringPreferencesKey("github_owner")
    val REPO = stringPreferencesKey("github_repo")
    val BRANCH = stringPreferencesKey("github_branch")
    val DATA_ROOT = stringPreferencesKey("github_data_root")
    val ENCRYPTED_TOKEN = stringPreferencesKey("github_encrypted_pat")
    val CLIENT_BUCKET = intPreferencesKey("client_bucket")
    val DEVICE_REGISTRY_JSON = stringPreferencesKey("device_registry_json")
    val REGION_REGISTRY_JSON = stringPreferencesKey("region_registry_json")
    val LAST_DEVICE = stringPreferencesKey("last_device")
    val LAST_REGION = stringPreferencesKey("last_region")
    val LAST_INCREMENTAL = stringPreferencesKey("last_incremental")
    val IS_DARK_THEME = booleanPreferencesKey("is_dark_theme")
    val BACKGROUND_ALERTS_ENABLED = booleanPreferencesKey("background_alerts_enabled")
    val MANUAL_TELEMETRY_OVERRIDE = booleanPreferencesKey("manual_telemetry_override")
    val HIDE_DEVELOPER_ENTRY = booleanPreferencesKey("hide_developer_entry")
    val ENCRYPTED_CUSTOM_PIN_HASH = stringPreferencesKey("encrypted_custom_pin_hash")
    val DOWNLOAD_HISTORY_JSON = stringPreferencesKey("download_history_json")
    val AUTO_LOCK_MINUTES = intPreferencesKey("auto_lock_minutes")
    val ENCRYPTED_READ_ONLY_TOKEN = stringPreferencesKey("github_encrypted_readonly_pat")
    val LAST_CHANNEL_FILTER = stringPreferencesKey("last_channel_filter")
    val LAST_CARRIER_SKU = stringPreferencesKey("last_carrier_sku")
    val LAST_HW_REV = stringPreferencesKey("last_hw_rev")
    val LAST_NV_ID = stringPreferencesKey("last_nv_id")
    val LAST_BOOTLOADER_LOCKED = booleanPreferencesKey("last_bootloader_locked")
    val LAST_CACHE_BUST = booleanPreferencesKey("last_cache_bust")
    val LAST_NOTIFIED_RELEASE_ID = stringPreferencesKey("last_notified_release_id")
    val STAGED_DRAFTS_JSON = stringPreferencesKey("staged_drafts_json")
    val TELEMETRY_OPT_IN = booleanPreferencesKey("telemetry_opt_in")
    val TELEMETRY_WEBHOOK_URL = stringPreferencesKey("telemetry_webhook_url")
    val TELEMETRY_STATS_JSON = stringPreferencesKey("telemetry_stats_json")
    val ENCRYPTED_GEMINI_API_KEY = stringPreferencesKey("gemini_encrypted_api_key")
    val GEMINI_API_BASE_URL = stringPreferencesKey("gemini_api_base_url")
    val AI_SELECTED_MODEL = stringPreferencesKey("ai_selected_model")
    val AI_MODEL_SELECTION_MODE = stringPreferencesKey("ai_model_selection_mode")
    val AI_MEMORIES_JSON = stringPreferencesKey("ai_memories_json")
    val AI_CHAT_HISTORY_JSON = stringPreferencesKey("ai_chat_history_json")
    val BETA_APPLICATIONS_JSON = stringPreferencesKey("beta_applications_json")
    val TRACK_CONTROLS_JSON = stringPreferencesKey("track_controls_json")
    val TOMBSTONES_JSON = stringPreferencesKey("tombstones_json")
    val BETA_FORM_SCHEMA_JSON = stringPreferencesKey("beta_form_schema_json")
    val LAST_APPLICANT_NAME = stringPreferencesKey("last_applicant_name")
    val LAST_APPLICANT_EMAIL = stringPreferencesKey("last_applicant_email")
    val LAST_APPLICANT_HANDLE = stringPreferencesKey("last_applicant_handle")
    val WHATS_NEW_DISMISSED_VERSION = stringPreferencesKey("whats_new_dismissed_version")
    val STORAGE_SCHEMA_VERSION = intPreferencesKey("storage_schema_version")
    val AMBIENT_LIGHT_ENABLED = booleanPreferencesKey("ambient_light_enabled")
    val USER_LOCALE_CODE = stringPreferencesKey("user_locale_code")
    val PURGE_EPOCH = longPreferencesKey("purge_epoch")
    val PURGE_RECEIPTS_JSON = stringPreferencesKey("purge_receipts_json")
    val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
    val OPEN_DIRECT_TO_USER = booleanPreferencesKey("open_direct_to_user")
    val BACKGROUND_CHECK_INTERVAL_HOURS = intPreferencesKey("background_check_interval_hours")
  }

  data class ExtendedUpdaterContext(
    val channelFilter: ReleaseChannel? = ReleaseChannel.STABLE,
    val carrierSku: String = "",
    val hardwareRevision: String = "",
    val nvId: String = "",
    val isBootloaderLocked: Boolean = true,
    val cacheBust: Boolean = true,
  )

  data class StartupSnapshot(
    val gitHubConfig: GitHubConfig,
    val clientBucket: Int,
    val lastDevice: String,
    val lastRegion: String,
    val lastIncremental: String,
    val extendedContext: ExtendedUpdaterContext,
    val savedToken: String,
    val savedReadOnlyToken: String,
    val isDarkTheme: Boolean,
    val ambientLightEnabled: Boolean,
    val wifiOnlyDownloads: Boolean,
    val openDirectToUser: Boolean,
    val backgroundCheckIntervalHours: Int,
    val userLocaleCode: String,
    val backgroundAlertsEnabled: Boolean,
    val manualTelemetryOverride: Boolean,
    val hideDeveloperEntry: Boolean,
    val autoLockMinutes: Int,
    val stagedDrafts: Map<String, StagedManifest>,
    val telemetrySettings: RolloutTelemetrySettings,
    val telemetryStats: RolloutTelemetryStats,
    val betaApplications: List<BetaApplication>,
    val trackControls: List<TrackControlState>,
    val tombstones: List<TombstoneRecord>,
    val purgeEpoch: Long,
    val purgeReceipts: List<PurgeReceipt>,
    val betaFormSchema: BetaFormSchema,
    val applicantName: String,
    val applicantEmail: String,
    val applicantHandle: String,
    val whatsNewDismissedVersion: String,
    val customPinHash: String?,
    val incrementalHistory: List<DownloadHistoryItem>,
    val fullHistory: List<DownloadHistoryItem>,
    val deviceRegistryJson: String?,
    val regionRegistryJson: String?,
    val aiGeminiApiKey: String,
    val aiModel: String,
    val aiModelSelectionMode: com.example.data.ai.AiModelSelectionMode,
    val aiMemories: List<AiMemoryItem>,
    val aiChatHistory: List<AiChatMessage>,
  )

  suspend fun loadStartupSnapshot(defaultAutoLockMinutes: Int): StartupSnapshot =
    withContext(Dispatchers.IO) {
      var prefs = context.otaDataStore.data.first()
      if ((prefs[Keys.STORAGE_SCHEMA_VERSION] ?: 0) < com.example.data.model.OtaV5Version.CACHE_SCHEMA_VERSION) {
        runCatching { runV5MigrationIfNeeded() }
        prefs = context.otaDataStore.data.first()
      }

      val chRaw = prefs[Keys.LAST_CHANNEL_FILTER]
      val channel =
        if (chRaw.isNullOrBlank()) ReleaseChannel.STABLE else ReleaseChannel.fromWire(chRaw)
      val extendedCtx =
        ExtendedUpdaterContext(
          channelFilter = channel,
          carrierSku = prefs[Keys.LAST_CARRIER_SKU] ?: "",
          hardwareRevision = prefs[Keys.LAST_HW_REV] ?: "",
          nvId = prefs[Keys.LAST_NV_ID] ?: "",
          isBootloaderLocked = prefs[Keys.LAST_BOOTLOADER_LOCKED] ?: true,
          cacheBust = prefs[Keys.LAST_CACHE_BUST] ?: true,
        )

      val dlHistory =
        prefs[Keys.DOWNLOAD_HISTORY_JSON]?.let { raw ->
          runCatching { decodeDownloadHistory(raw) }.getOrNull()
        } ?: (emptyList<DownloadHistoryItem>() to emptyList())

      val stats =
        prefs[Keys.TELEMETRY_STATS_JSON]?.let { raw ->
          runCatching {
            val o = JSONObject(raw)
            RolloutTelemetryStats(
              downloadsSucceeded = o.optInt("downloads_succeeded", 0),
              downloadsFailed = o.optInt("downloads_failed", 0),
              shaMismatches = o.optInt("sha_mismatches", 0),
              webhookEventsSent = o.optInt("webhook_events_sent", 0),
              lastEventSummary = o.optString("last_event_summary"),
            )
          }.getOrNull()
        } ?: RolloutTelemetryStats()

      val rawPin = prefs[Keys.ENCRYPTED_CUSTOM_PIN_HASH]
      val decryptedPin =
        if (!rawPin.isNullOrBlank()) {
          decryptToken(rawPin).trim().takeIf { DeveloperAccessConfig.isValidStoredHash(it) }
        } else null

      val storedAiModel = prefs[Keys.AI_SELECTED_MODEL]
      val normalizedAiModel = AiAssistantUiState.normalizeModelId(storedAiModel)

      StartupSnapshot(
        gitHubConfig =
          GitHubConfig(
            owner = prefs[Keys.OWNER] ?: "aara3936",
            repo = prefs[Keys.REPO] ?: "ROMsNquery",
            branch = prefs[Keys.BRANCH] ?: "main",
            dataRoot = prefs[Keys.DATA_ROOT] ?: "releases",
          ),
        clientBucket = prefs[Keys.CLIENT_BUCKET] ?: 12,
        lastDevice = prefs[Keys.LAST_DEVICE] ?: "",
        lastRegion = prefs[Keys.LAST_REGION] ?: "",
        lastIncremental = prefs[Keys.LAST_INCREMENTAL] ?: "100",
        extendedContext = extendedCtx,
        savedToken = prefs[Keys.ENCRYPTED_TOKEN]?.let { decryptToken(it) }.orEmpty(),
        savedReadOnlyToken = prefs[Keys.ENCRYPTED_READ_ONLY_TOKEN]?.let { decryptToken(it) }.orEmpty(),
        isDarkTheme = prefs[Keys.IS_DARK_THEME] ?: true,
        ambientLightEnabled = prefs[Keys.AMBIENT_LIGHT_ENABLED] ?: false,
        wifiOnlyDownloads = prefs[Keys.WIFI_ONLY_DOWNLOADS] ?: false,
        openDirectToUser = prefs[Keys.OPEN_DIRECT_TO_USER] ?: false,
        backgroundCheckIntervalHours =
          com.example.data.background.OtaJobScheduler.normalizeIntervalHours(
            prefs[Keys.BACKGROUND_CHECK_INTERVAL_HOURS] ?: 6
          ),
        userLocaleCode = prefs[Keys.USER_LOCALE_CODE] ?: "en",
        backgroundAlertsEnabled = prefs[Keys.BACKGROUND_ALERTS_ENABLED] ?: false,
        manualTelemetryOverride = prefs[Keys.MANUAL_TELEMETRY_OVERRIDE] ?: false,
        hideDeveloperEntry = prefs[Keys.HIDE_DEVELOPER_ENTRY] ?: false,
        autoLockMinutes = prefs[Keys.AUTO_LOCK_MINUTES] ?: defaultAutoLockMinutes,
        stagedDrafts =
          prefs[Keys.STAGED_DRAFTS_JSON]?.let { raw ->
            runCatching { decodeStagedDrafts(raw) }.getOrNull()
          } ?: emptyMap(),
        telemetrySettings =
          RolloutTelemetrySettings(
            optInEnabled = prefs[Keys.TELEMETRY_OPT_IN] ?: false,
            webhookUrl = prefs[Keys.TELEMETRY_WEBHOOK_URL] ?: "",
          ),
        telemetryStats = stats,
        betaApplications =
          prefs[Keys.BETA_APPLICATIONS_JSON]?.let { raw ->
            OtaJsonCodec.parseBetaApplications(raw).getOrNull()
          } ?: emptyList(),
        trackControls =
          prefs[Keys.TRACK_CONTROLS_JSON]?.let { raw ->
            OtaJsonCodec.parseAccessControlBundle(raw).getOrNull()?.trackControls
          } ?: emptyList(),
        tombstones =
          prefs[Keys.TOMBSTONES_JSON]?.let { raw ->
            runCatching { OtaJsonCodec.parseTombstones(raw) }.getOrNull()
          } ?: emptyList(),
        purgeEpoch = prefs[Keys.PURGE_EPOCH] ?: 0L,
        purgeReceipts =
          prefs[Keys.PURGE_RECEIPTS_JSON]?.let { raw ->
            runCatching { decodePurgeReceipts(raw) }.getOrNull()
          } ?: emptyList(),
        betaFormSchema =
          prefs[Keys.BETA_FORM_SCHEMA_JSON]?.let { raw ->
            runCatching { OtaJsonCodec.parseBetaFormSchema(raw) }.getOrNull()
          } ?: BetaFormSchema(),
        applicantName = prefs[Keys.LAST_APPLICANT_NAME] ?: "",
        applicantEmail = prefs[Keys.LAST_APPLICANT_EMAIL] ?: "",
        applicantHandle = prefs[Keys.LAST_APPLICANT_HANDLE] ?: "",
        whatsNewDismissedVersion = prefs[Keys.WHATS_NEW_DISMISSED_VERSION] ?: "",
        customPinHash = decryptedPin,
        incrementalHistory = dlHistory.first,
        fullHistory = dlHistory.second,
        deviceRegistryJson = prefs[Keys.DEVICE_REGISTRY_JSON],
        regionRegistryJson = prefs[Keys.REGION_REGISTRY_JSON],
        aiGeminiApiKey = prefs[Keys.ENCRYPTED_GEMINI_API_KEY]?.let { decryptToken(it).trim() }.orEmpty(),
        aiModel = normalizedAiModel,
        aiModelSelectionMode =
          com.example.data.ai.AiModelSelectionMode.fromWire(prefs[Keys.AI_MODEL_SELECTION_MODE]),
        aiMemories =
          prefs[Keys.AI_MEMORIES_JSON]?.let { raw ->
            runCatching { decodeAiMemories(raw) }.getOrNull()
          } ?: emptyList(),
        aiChatHistory =
          prefs[Keys.AI_CHAT_HISTORY_JSON]?.let { raw ->
            runCatching { decodeAiChatHistory(raw) }.getOrNull()
          } ?: emptyList(),
      )
    }

  val configFlow: Flow<GitHubConfig> =
    context.otaDataStore.data.map { prefs ->
      GitHubConfig(
        owner = prefs[Keys.OWNER] ?: "aara3936",
        repo = prefs[Keys.REPO] ?: "ROMsNquery",
        branch = prefs[Keys.BRANCH] ?: "main",
        dataRoot = prefs[Keys.DATA_ROOT] ?: "releases",
      )
    }

  val clientBucketFlow: Flow<Int> =
    context.otaDataStore.data.map { prefs -> prefs[Keys.CLIENT_BUCKET] ?: 12 }

  val lastUpdaterDeviceFlow: Flow<Triple<String, String, String>> =
    context.otaDataStore.data.map { prefs ->
      Triple(
        prefs[Keys.LAST_DEVICE] ?: "",
        prefs[Keys.LAST_REGION] ?: "",
        prefs[Keys.LAST_INCREMENTAL] ?: "100",
      )
    }

  suspend fun saveGitHubConfig(config: GitHubConfig) {
    context.otaDataStore.edit { prefs ->
      prefs[Keys.OWNER] = config.owner.trim()
      prefs[Keys.REPO] = config.repo.trim()
      prefs[Keys.BRANCH] = config.branch.trim().ifEmpty { "main" }
      prefs[Keys.DATA_ROOT] = config.dataRoot.trim().ifEmpty { "releases" }
    }
  }

  suspend fun saveUpdaterContext(device: String, region: String, currentIncremental: String) {
    context.otaDataStore.edit { prefs ->
      prefs[Keys.LAST_DEVICE] = device.trim()
      prefs[Keys.LAST_REGION] = region.trim()
      prefs[Keys.LAST_INCREMENTAL] = currentIncremental.trim()
    }
  }

  suspend fun saveClientBucket(bucket: Int) {
    context.otaDataStore.edit { prefs ->
      prefs[Keys.CLIENT_BUCKET] = bucket.coerceIn(0, 99)
    }
  }

  suspend fun saveIsDarkTheme(isDark: Boolean) {
    context.otaDataStore.edit { prefs -> prefs[Keys.IS_DARK_THEME] = isDark }
  }

  suspend fun loadIsDarkTheme(): Boolean =
    context.otaDataStore.data.first()[Keys.IS_DARK_THEME] ?: true

  suspend fun saveBackgroundAlertsEnabled(enabled: Boolean) {
    context.otaDataStore.edit { prefs -> prefs[Keys.BACKGROUND_ALERTS_ENABLED] = enabled }
  }

  suspend fun loadBackgroundAlertsEnabled(): Boolean =
    context.otaDataStore.data.first()[Keys.BACKGROUND_ALERTS_ENABLED] ?: false

  suspend fun saveManualTelemetryOverride(manual: Boolean) {
    context.otaDataStore.edit { prefs -> prefs[Keys.MANUAL_TELEMETRY_OVERRIDE] = manual }
  }

  suspend fun loadManualTelemetryOverride(): Boolean =
    context.otaDataStore.data.first()[Keys.MANUAL_TELEMETRY_OVERRIDE] ?: false

  suspend fun saveHideDeveloperEntry(hidden: Boolean) {
    context.otaDataStore.edit { prefs -> prefs[Keys.HIDE_DEVELOPER_ENTRY] = hidden }
  }

  suspend fun loadHideDeveloperEntry(): Boolean =
    context.otaDataStore.data.first()[Keys.HIDE_DEVELOPER_ENTRY] ?: false

  suspend fun saveCustomPinHash(storedHash: String?) {
    val clean = storedHash?.trim().orEmpty()
    context.otaDataStore.edit { prefs ->
      if (DeveloperAccessConfig.isValidStoredHash(clean)) {
        prefs[Keys.ENCRYPTED_CUSTOM_PIN_HASH] = encryptToken(clean)
      } else {
        prefs.remove(Keys.ENCRYPTED_CUSTOM_PIN_HASH)
      }
    }
  }

  suspend fun loadCustomPinHash(): String? {
    val stored = context.otaDataStore.data.first()[Keys.ENCRYPTED_CUSTOM_PIN_HASH] ?: return null
    val decrypted = decryptToken(stored).trim()
    return decrypted.takeIf { DeveloperAccessConfig.isValidStoredHash(it) }
  }

  suspend fun saveDownloadHistory(
    incremental: List<DownloadHistoryItem>,
    full: List<DownloadHistoryItem>,
  ) {
    context.otaDataStore.edit { prefs ->
      prefs[Keys.DOWNLOAD_HISTORY_JSON] = encodeDownloadHistory(incremental, full)
    }
  }

  suspend fun loadDownloadHistory(): Pair<List<DownloadHistoryItem>, List<DownloadHistoryItem>> {
    val raw = context.otaDataStore.data.first()[Keys.DOWNLOAD_HISTORY_JSON] ?: return emptyList<DownloadHistoryItem>() to emptyList()
    return runCatching { decodeDownloadHistory(raw) }.getOrElse { emptyList<DownloadHistoryItem>() to emptyList() }
  }

  suspend fun saveToken(token: String) {
    val clean = token.trim()
    context.otaDataStore.edit { prefs ->
      if (clean.isEmpty()) {
        prefs.remove(Keys.ENCRYPTED_TOKEN)
      } else {
        prefs[Keys.ENCRYPTED_TOKEN] = encryptToken(clean)
      }
    }
  }

  suspend fun loadToken(): String {
    val encrypted = context.otaDataStore.data.first()[Keys.ENCRYPTED_TOKEN] ?: return ""
    return decryptToken(encrypted)
  }

  suspend fun clearToken() {
    context.otaDataStore.edit { prefs -> prefs.remove(Keys.ENCRYPTED_TOKEN) }
  }

  suspend fun saveDeviceRegistryJson(json: String) {
    context.otaDataStore.edit { prefs -> prefs[Keys.DEVICE_REGISTRY_JSON] = json }
  }

  suspend fun loadDeviceRegistryJson(): String? =
    context.otaDataStore.data.first()[Keys.DEVICE_REGISTRY_JSON]

  suspend fun saveRegionRegistryJson(json: String) {
    context.otaDataStore.edit { prefs -> prefs[Keys.REGION_REGISTRY_JSON] = json }
  }

  suspend fun loadRegionRegistryJson(): String? =
    context.otaDataStore.data.first()[Keys.REGION_REGISTRY_JSON]

  suspend fun saveAutoLockMinutes(minutes: Int) {
    context.otaDataStore.edit { prefs ->
      prefs[Keys.AUTO_LOCK_MINUTES] = minutes.coerceIn(0, 120)
    }
  }

  suspend fun loadAutoLockMinutes(defaultMinutes: Int): Int =
    context.otaDataStore.data.first()[Keys.AUTO_LOCK_MINUTES] ?: defaultMinutes

  suspend fun saveReadOnlyToken(token: String) {
    val clean = token.trim()
    context.otaDataStore.edit { prefs ->
      if (clean.isEmpty()) {
        prefs.remove(Keys.ENCRYPTED_READ_ONLY_TOKEN)
      } else {
        prefs[Keys.ENCRYPTED_READ_ONLY_TOKEN] = encryptToken(clean)
      }
    }
  }

  suspend fun loadReadOnlyToken(): String {
    val encrypted = context.otaDataStore.data.first()[Keys.ENCRYPTED_READ_ONLY_TOKEN] ?: return ""
    return decryptToken(encrypted)
  }

  suspend fun saveExtendedUpdaterContext(ext: ExtendedUpdaterContext) {
    context.otaDataStore.edit { prefs ->
      if (ext.channelFilter != null) {
        prefs[Keys.LAST_CHANNEL_FILTER] = ext.channelFilter.wireValue
      } else {
        prefs.remove(Keys.LAST_CHANNEL_FILTER)
      }
      prefs[Keys.LAST_CARRIER_SKU] = ext.carrierSku.trim()
      prefs[Keys.LAST_HW_REV] = ext.hardwareRevision.trim()
      prefs[Keys.LAST_NV_ID] = ext.nvId.trim()
      prefs[Keys.LAST_BOOTLOADER_LOCKED] = ext.isBootloaderLocked
      prefs[Keys.LAST_CACHE_BUST] = ext.cacheBust
    }
  }

  suspend fun loadExtendedUpdaterContext(): ExtendedUpdaterContext {
    val prefs = context.otaDataStore.data.first()
    val chRaw = prefs[Keys.LAST_CHANNEL_FILTER]
    val channel =
      if (chRaw.isNullOrBlank()) ReleaseChannel.STABLE else ReleaseChannel.fromWire(chRaw)
    return ExtendedUpdaterContext(
      channelFilter = channel,
      carrierSku = prefs[Keys.LAST_CARRIER_SKU] ?: "",
      hardwareRevision = prefs[Keys.LAST_HW_REV] ?: "",
      nvId = prefs[Keys.LAST_NV_ID] ?: "",
      isBootloaderLocked = prefs[Keys.LAST_BOOTLOADER_LOCKED] ?: true,
      cacheBust = prefs[Keys.LAST_CACHE_BUST] ?: true,
    )
  }

  suspend fun saveLastNotifiedReleaseId(releaseId: String) {
    context.otaDataStore.edit { prefs ->
      prefs[Keys.LAST_NOTIFIED_RELEASE_ID] = releaseId.trim()
    }
  }

  suspend fun loadLastNotifiedReleaseId(): String =
    context.otaDataStore.data.first()[Keys.LAST_NOTIFIED_RELEASE_ID] ?: ""

  suspend fun saveStagedDrafts(stagedMap: Map<String, StagedManifest>) {
    val unsavedOnly = stagedMap.filterValues { it.hasUnsavedChanges }
    context.otaDataStore.edit { prefs ->
      if (unsavedOnly.isEmpty()) {
        prefs.remove(Keys.STAGED_DRAFTS_JSON)
      } else {
        prefs[Keys.STAGED_DRAFTS_JSON] = encodeStagedDrafts(unsavedOnly)
      }
    }
  }

  suspend fun loadStagedDrafts(): Map<String, StagedManifest> {
    val raw = context.otaDataStore.data.first()[Keys.STAGED_DRAFTS_JSON] ?: return emptyMap()
    return runCatching { decodeStagedDrafts(raw) }.getOrElse { emptyMap() }
  }

  suspend fun saveTelemetrySettings(settings: RolloutTelemetrySettings) {
    context.otaDataStore.edit { prefs ->
      prefs[Keys.TELEMETRY_OPT_IN] = settings.optInEnabled
      prefs[Keys.TELEMETRY_WEBHOOK_URL] = settings.webhookUrl.trim()
    }
  }

  suspend fun loadTelemetrySettings(): RolloutTelemetrySettings {
    val prefs = context.otaDataStore.data.first()
    return RolloutTelemetrySettings(
      optInEnabled = prefs[Keys.TELEMETRY_OPT_IN] ?: false,
      webhookUrl = prefs[Keys.TELEMETRY_WEBHOOK_URL] ?: "",
    )
  }

  suspend fun saveTelemetryStats(stats: RolloutTelemetryStats) {
    context.otaDataStore.edit { prefs ->
      val obj =
        JSONObject().apply {
          put("downloads_succeeded", stats.downloadsSucceeded)
          put("downloads_failed", stats.downloadsFailed)
          put("sha_mismatches", stats.shaMismatches)
          put("webhook_events_sent", stats.webhookEventsSent)
          put("last_event_summary", stats.lastEventSummary)
        }
      prefs[Keys.TELEMETRY_STATS_JSON] = obj.toString()
    }
  }

  suspend fun loadTelemetryStats(): RolloutTelemetryStats {
    val raw = context.otaDataStore.data.first()[Keys.TELEMETRY_STATS_JSON] ?: return RolloutTelemetryStats()
    return runCatching {
      val o = JSONObject(raw)
      RolloutTelemetryStats(
        downloadsSucceeded = o.optInt("downloads_succeeded", 0),
        downloadsFailed = o.optInt("downloads_failed", 0),
        shaMismatches = o.optInt("sha_mismatches", 0),
        webhookEventsSent = o.optInt("webhook_events_sent", 0),
        lastEventSummary = o.optString("last_event_summary"),
      )
    }.getOrElse { RolloutTelemetryStats() }
  }

  suspend fun saveGeminiApiKey(apiKey: String) {
    val clean = apiKey.trim()
    context.otaDataStore.edit { prefs ->
      if (clean.isEmpty()) {
        prefs.remove(Keys.ENCRYPTED_GEMINI_API_KEY)
      } else {
        prefs[Keys.ENCRYPTED_GEMINI_API_KEY] = encryptToken(clean)
      }
    }
  }

  suspend fun loadGeminiApiKey(): String {
    val encrypted = context.otaDataStore.data.first()[Keys.ENCRYPTED_GEMINI_API_KEY] ?: return ""
    return decryptToken(encrypted).trim()
  }

  suspend fun clearGeminiApiKey() {
    context.otaDataStore.edit { prefs -> prefs.remove(Keys.ENCRYPTED_GEMINI_API_KEY) }
  }

  suspend fun saveGeminiBaseUrl(baseUrl: String) {
    val clean = baseUrl.trim().trimEnd('/')
    context.otaDataStore.edit { prefs ->
      if (clean.isEmpty()) {
        prefs.remove(Keys.GEMINI_API_BASE_URL)
      } else {
        prefs[Keys.GEMINI_API_BASE_URL] = clean
      }
    }
  }

  suspend fun loadGeminiBaseUrl(): String {
    return (context.otaDataStore.data.first()[Keys.GEMINI_API_BASE_URL] ?: "").trim().trimEnd('/')
  }

  suspend fun clearGeminiBaseUrl() {
    context.otaDataStore.edit { prefs -> prefs.remove(Keys.GEMINI_API_BASE_URL) }
  }

  suspend fun saveAiModel(model: String) {
    val clean = AiAssistantUiState.normalizeModelId(model)
    context.otaDataStore.edit { prefs -> prefs[Keys.AI_SELECTED_MODEL] = clean }
  }

  suspend fun loadAiModel(): String {
    val stored = context.otaDataStore.data.first()[Keys.AI_SELECTED_MODEL]
    val normalized = AiAssistantUiState.normalizeModelId(stored)
    if (!stored.isNullOrBlank() && stored.trim() != normalized) {
      context.otaDataStore.edit { prefs -> prefs[Keys.AI_SELECTED_MODEL] = normalized }
    }
    return normalized
  }

  suspend fun saveAiModelSelectionMode(mode: com.example.data.ai.AiModelSelectionMode) {
    context.otaDataStore.edit { prefs -> prefs[Keys.AI_MODEL_SELECTION_MODE] = mode.wireValue }
  }

  suspend fun loadAiModelSelectionMode(): com.example.data.ai.AiModelSelectionMode {
    val raw = context.otaDataStore.data.first()[Keys.AI_MODEL_SELECTION_MODE]
    return com.example.data.ai.AiModelSelectionMode.fromWire(raw)
  }

  suspend fun saveAiMemories(memories: List<AiMemoryItem>) {
    context.otaDataStore.edit { prefs ->
      if (memories.isEmpty()) {
        prefs.remove(Keys.AI_MEMORIES_JSON)
      } else {
        prefs[Keys.AI_MEMORIES_JSON] = encodeAiMemories(memories)
      }
    }
  }

  suspend fun loadAiMemories(): List<AiMemoryItem> {
    val raw = context.otaDataStore.data.first()[Keys.AI_MEMORIES_JSON] ?: return emptyList()
    return runCatching { decodeAiMemories(raw) }.getOrElse { emptyList() }
  }

  suspend fun saveAiChatHistory(messages: List<AiChatMessage>) {
    context.otaDataStore.edit { prefs ->
      if (messages.isEmpty()) {
        prefs.remove(Keys.AI_CHAT_HISTORY_JSON)
      } else {
        prefs[Keys.AI_CHAT_HISTORY_JSON] = encodeAiChatHistory(messages)
      }
    }
  }

  suspend fun loadAiChatHistory(): List<AiChatMessage> {
    val raw = context.otaDataStore.data.first()[Keys.AI_CHAT_HISTORY_JSON] ?: return emptyList()
    return runCatching { decodeAiChatHistory(raw) }.getOrElse { emptyList() }
  }

  suspend fun saveBetaApplications(applications: List<BetaApplication>) {
    context.otaDataStore.edit { prefs ->
      if (applications.isEmpty()) {
        prefs.remove(Keys.BETA_APPLICATIONS_JSON)
      } else {
        prefs[Keys.BETA_APPLICATIONS_JSON] = OtaJsonCodec.serializeBetaApplications(applications)
      }
    }
  }

  suspend fun loadBetaApplications(): List<BetaApplication> {
    val raw = context.otaDataStore.data.first()[Keys.BETA_APPLICATIONS_JSON] ?: return emptyList()
    return OtaJsonCodec.parseBetaApplications(raw).getOrElse { emptyList() }
  }

  suspend fun saveTrackControls(controls: List<TrackControlState>) {
    context.otaDataStore.edit { prefs ->
      if (controls.isEmpty()) {
        prefs.remove(Keys.TRACK_CONTROLS_JSON)
      } else {
        prefs[Keys.TRACK_CONTROLS_JSON] =
          OtaJsonCodec.serializeAccessControlBundle(AccessControlBundle(trackControls = controls))
      }
    }
  }

  suspend fun loadTrackControls(): List<TrackControlState> {
    val raw = context.otaDataStore.data.first()[Keys.TRACK_CONTROLS_JSON] ?: return emptyList()
    return OtaJsonCodec.parseAccessControlBundle(raw).getOrElse { AccessControlBundle() }.trackControls
  }

  suspend fun saveApplicantIdentity(name: String, email: String, handle: String = "") {
    context.otaDataStore.edit { prefs ->
      prefs[Keys.LAST_APPLICANT_NAME] = name.trim()
      prefs[Keys.LAST_APPLICANT_EMAIL] = email.trim().lowercase()
      prefs[Keys.LAST_APPLICANT_HANDLE] = handle.trim().removePrefix("@")
    }
  }

  suspend fun loadApplicantIdentity(): Pair<String, String> {
    val prefs = context.otaDataStore.data.first()
    return (prefs[Keys.LAST_APPLICANT_NAME] ?: "") to (prefs[Keys.LAST_APPLICANT_EMAIL] ?: "")
  }

  suspend fun loadApplicantHandle(): String =
    context.otaDataStore.data.first()[Keys.LAST_APPLICANT_HANDLE] ?: ""

  suspend fun saveTombstones(tombstones: List<TombstoneRecord>) {
    context.otaDataStore.edit { prefs ->
      prefs[Keys.TOMBSTONES_JSON] = OtaJsonCodec.serializeTombstones(tombstones)
    }
  }

  suspend fun loadTombstones(): List<TombstoneRecord> {
    val raw = context.otaDataStore.data.first()[Keys.TOMBSTONES_JSON] ?: return emptyList()
    return OtaJsonCodec.parseTombstones(raw)
  }

  suspend fun saveBetaFormSchema(schema: BetaFormSchema) {
    context.otaDataStore.edit { prefs ->
      prefs[Keys.BETA_FORM_SCHEMA_JSON] = OtaJsonCodec.serializeBetaFormSchema(schema)
    }
  }

  suspend fun loadBetaFormSchema(): BetaFormSchema {
    val raw = context.otaDataStore.data.first()[Keys.BETA_FORM_SCHEMA_JSON] ?: return BetaFormSchema()
    return OtaJsonCodec.parseBetaFormSchema(raw)
  }

  suspend fun saveWhatsNewDismissedVersion(version: String) {
    context.otaDataStore.edit { prefs ->
      prefs[Keys.WHATS_NEW_DISMISSED_VERSION] = version.trim()
    }
  }

  suspend fun loadWhatsNewDismissedVersion(): String =
    context.otaDataStore.data.first()[Keys.WHATS_NEW_DISMISSED_VERSION] ?: ""

  suspend fun saveAmbientLightEnabled(enabled: Boolean) {
    context.otaDataStore.edit { prefs ->
      prefs[Keys.AMBIENT_LIGHT_ENABLED] = enabled
    }
  }

  suspend fun loadAmbientLightEnabled(): Boolean =
    context.otaDataStore.data.first()[Keys.AMBIENT_LIGHT_ENABLED] ?: false

  suspend fun saveUserLocaleCode(code: String) {
    val normalized =
      when (code.trim().lowercase()) {
        "ur" -> "ur"
        "zh" -> "zh"
        else -> "en"
      }
    context.otaDataStore.edit { prefs ->
      prefs[Keys.USER_LOCALE_CODE] = normalized
    }
  }

  suspend fun loadUserLocaleCode(): String =
    context.otaDataStore.data.first()[Keys.USER_LOCALE_CODE] ?: "en"

  suspend fun saveWifiOnlyDownloads(enabled: Boolean) {
    context.otaDataStore.edit { prefs -> prefs[Keys.WIFI_ONLY_DOWNLOADS] = enabled }
  }

  suspend fun loadWifiOnlyDownloads(): Boolean =
    context.otaDataStore.data.first()[Keys.WIFI_ONLY_DOWNLOADS] ?: false

  suspend fun saveOpenDirectToUser(enabled: Boolean) {
    context.otaDataStore.edit { prefs -> prefs[Keys.OPEN_DIRECT_TO_USER] = enabled }
  }

  suspend fun loadOpenDirectToUser(): Boolean =
    context.otaDataStore.data.first()[Keys.OPEN_DIRECT_TO_USER] ?: false

  suspend fun saveBackgroundCheckIntervalHours(hours: Int) {
    val safeHours = com.example.data.background.OtaJobScheduler.normalizeIntervalHours(hours)
    context.otaDataStore.edit { prefs -> prefs[Keys.BACKGROUND_CHECK_INTERVAL_HOURS] = safeHours }
  }

  suspend fun loadBackgroundCheckIntervalHours(): Int =
    com.example.data.background.OtaJobScheduler.normalizeIntervalHours(
      context.otaDataStore.data.first()[Keys.BACKGROUND_CHECK_INTERVAL_HOURS] ?: 6
    )

  suspend fun loadStorageSchemaVersion(): Int =
    context.otaDataStore.data.first()[Keys.STORAGE_SCHEMA_VERSION] ?: 0

  suspend fun loadPurgeEpoch(): Long =
    context.otaDataStore.data.first()[Keys.PURGE_EPOCH] ?: 0L

  suspend fun savePurgeEpoch(epoch: Long) {
    context.otaDataStore.edit { prefs ->
      val current = prefs[Keys.PURGE_EPOCH] ?: 0L
      prefs[Keys.PURGE_EPOCH] = maxOf(current, epoch)
    }
  }

  suspend fun bumpPurgeEpoch(): Long {
    var nextEpoch = 1L
    context.otaDataStore.edit { prefs ->
      nextEpoch = (prefs[Keys.PURGE_EPOCH] ?: 0L) + 1L
      prefs[Keys.PURGE_EPOCH] = nextEpoch
    }
    return nextEpoch
  }

  suspend fun savePurgeReceipts(receipts: List<PurgeReceipt>) {
    val cap = OtaV5RuntimeConfig.FROZEN_DEFAULT.maxPurgeReceiptsRetained
    context.otaDataStore.edit { prefs ->
      val trimmed = receipts.take(cap)
      if (trimmed.isEmpty()) {
        prefs.remove(Keys.PURGE_RECEIPTS_JSON)
      } else {
        prefs[Keys.PURGE_RECEIPTS_JSON] = encodePurgeReceipts(trimmed)
      }
    }
  }

  suspend fun loadPurgeReceipts(): List<PurgeReceipt> {
    val raw = context.otaDataStore.data.first()[Keys.PURGE_RECEIPTS_JSON] ?: return emptyList()
    return runCatching { decodePurgeReceipts(raw) }.getOrElse { emptyList() }
  }

  /**
   * Clears local residue (last selected context, matching staged drafts, and matching
   * beta applications) for a permanently purged device codename so nothing resurrects.
   */
  suspend fun purgeLocalResidueForDevice(codename: String): List<String> {
    val clean = codename.trim().lowercase()
    if (clean.isEmpty()) return emptyList()
    val cleared = mutableListOf<String>()
    context.otaDataStore.edit { prefs ->
      if (prefs[Keys.LAST_DEVICE]?.trim()?.lowercase() == clean) {
        prefs.remove(Keys.LAST_DEVICE)
        prefs.remove(Keys.LAST_NOTIFIED_RELEASE_ID)
        cleared += "user_device_selection"
      }
      val rawDrafts = prefs[Keys.STAGED_DRAFTS_JSON]
      if (!rawDrafts.isNullOrBlank()) {
        val decoded = runCatching { decodeStagedDrafts(rawDrafts) }.getOrNull()
        if (decoded != null) {
          val filtered = decoded.filterValues { !it.device.equals(clean, ignoreCase = true) }
          if (filtered.size != decoded.size) {
            if (filtered.isEmpty()) prefs.remove(Keys.STAGED_DRAFTS_JSON)
            else prefs[Keys.STAGED_DRAFTS_JSON] = encodeStagedDrafts(filtered)
            cleared += "staged_drafts"
          }
        }
      }
      val rawApps = prefs[Keys.BETA_APPLICATIONS_JSON]
      if (!rawApps.isNullOrBlank()) {
        val apps = OtaJsonCodec.parseBetaApplications(rawApps).getOrNull()
        if (apps != null) {
          val remaining = apps.filterNot { it.device.equals(clean, ignoreCase = true) }
          if (remaining.size != apps.size) {
            if (remaining.isEmpty()) prefs.remove(Keys.BETA_APPLICATIONS_JSON)
            else prefs[Keys.BETA_APPLICATIONS_JSON] = OtaJsonCodec.serializeBetaApplications(remaining)
            cleared += "beta_applications"
          }
        }
      }
    }
    return cleared
  }

  /**
   * Clears local residue (last selected region, matching staged drafts, and matching
   * beta applications) for a permanently purged region code so nothing resurrects.
   */
  suspend fun purgeLocalResidueForRegion(regionCode: String): List<String> {
    val clean = regionCode.trim().lowercase()
    if (clean.isEmpty()) return emptyList()
    val cleared = mutableListOf<String>()
    context.otaDataStore.edit { prefs ->
      if (prefs[Keys.LAST_REGION]?.trim()?.lowercase() == clean) {
        prefs.remove(Keys.LAST_REGION)
        prefs.remove(Keys.LAST_NOTIFIED_RELEASE_ID)
        cleared += "user_region_selection"
      }
      val rawDrafts = prefs[Keys.STAGED_DRAFTS_JSON]
      if (!rawDrafts.isNullOrBlank()) {
        val decoded = runCatching { decodeStagedDrafts(rawDrafts) }.getOrNull()
        if (decoded != null) {
          val filtered = decoded.filterValues { !it.region.equals(clean, ignoreCase = true) }
          if (filtered.size != decoded.size) {
            if (filtered.isEmpty()) prefs.remove(Keys.STAGED_DRAFTS_JSON)
            else prefs[Keys.STAGED_DRAFTS_JSON] = encodeStagedDrafts(filtered)
            cleared += "staged_drafts"
          }
        }
      }
      val rawApps = prefs[Keys.BETA_APPLICATIONS_JSON]
      if (!rawApps.isNullOrBlank()) {
        val apps = OtaJsonCodec.parseBetaApplications(rawApps).getOrNull()
        if (apps != null) {
          val remaining = apps.filterNot { it.region.equals(clean, ignoreCase = true) }
          if (remaining.size != apps.size) {
            if (remaining.isEmpty()) prefs.remove(Keys.BETA_APPLICATIONS_JSON)
            else prefs[Keys.BETA_APPLICATIONS_JSON] = OtaJsonCodec.serializeBetaApplications(remaining)
            cleared += "beta_applications"
          }
        }
      }
    }
    return cleared
  }

  /**
   * Idempotent v5 cache/storage migration guard.
   * Upgrades legacy v2/v4 storage in place, purges corrupt transient drafts so stale records
   * cannot resurrect, and preserves encrypted credentials, tombstones, and download history.
   */
  suspend fun runV5MigrationIfNeeded(): Boolean {
    var migrated = false
    context.otaDataStore.edit { prefs ->
      val storedVersion = prefs[Keys.STORAGE_SCHEMA_VERSION] ?: 0
      if (storedVersion < com.example.data.model.OtaV5Version.CACHE_SCHEMA_VERSION) {
        // Purge corrupt or unreadable staged drafts from legacy schemas.
        val rawDrafts = prefs[Keys.STAGED_DRAFTS_JSON]
        if (!rawDrafts.isNullOrBlank()) {
          val decoded = runCatching { decodeStagedDrafts(rawDrafts) }.getOrNull()
          if (decoded == null) {
            prefs.remove(Keys.STAGED_DRAFTS_JSON)
          }
        }
        // Reset legacy dismissed What's New version markers so users see v5 highlights cleanly once.
        val dismissed = prefs[Keys.WHATS_NEW_DISMISSED_VERSION].orEmpty()
        if (dismissed.isNotBlank() && dismissed != com.example.data.model.OtaV5Version.DISPLAY_VERSION) {
          prefs.remove(Keys.WHATS_NEW_DISMISSED_VERSION)
        }
        prefs[Keys.STORAGE_SCHEMA_VERSION] = com.example.data.model.OtaV5Version.CACHE_SCHEMA_VERSION
        migrated = true
      }
    }
    return migrated
  }

  private fun getOrCreateAesKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
    if (existing != null) return existing

    val keyGenerator =
      KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec =
      KeyGenParameterSpec.Builder(
          KEY_ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  private fun encryptToken(plainText: String): String {
    return try {
      val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
      cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
      val iv = cipher.iv
      val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
      val payload = JSONObject()
      payload.put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
      payload.put("ct", Base64.encodeToString(encrypted, Base64.NO_WRAP))
      payload.toString()
    } catch (e: Exception) {
      throw IllegalStateException(
        "Hardware-backed encryption is unavailable on this device: ${e.message ?: "Keystore error"}",
        e,
      )
    }
  }

  private fun decryptToken(stored: String): String {
    if (!stored.trimStart().startsWith("{")) return ""
    return try {
      val payload = JSONObject(stored)
      val ivRaw = payload.optString("iv")
      val ctRaw = payload.optString("ct")
      if (ivRaw.isBlank() || ctRaw.isBlank()) return ""
      val iv = Base64.decode(ivRaw, Base64.NO_WRAP)
      val ct = Base64.decode(ctRaw, Base64.NO_WRAP)
      val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
      String(cipher.doFinal(ct), Charsets.UTF_8)
    } catch (_: Exception) {
      ""
    }
  }

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "nextos_pat_aes_key"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"

    fun encodeDevices(devices: List<DeviceRegistryEntry>): String {
      val arr = JSONArray()
      devices.forEach { d ->
        arr.put(
          JSONObject().apply {
            put("codename", d.codename)
            put("displayName", d.displayName)
            put("soc", d.soc)
            put("partitionNotes", d.partitionNotes)
            put("dynamicPartitions", d.dynamicPartitions)
            put("buildTags", d.buildTags)
            put("defaultRomProps", d.defaultRomProps)
            put("defaultFallbackToFull", d.defaultFallbackToFull)
            if (d.aliases.isNotEmpty()) {
              val aliasArr = JSONArray()
              d.aliases.filter { it.isNotBlank() }.distinct().forEach { aliasArr.put(it.trim()) }
              put("aliases", aliasArr)
            }
            put("defaultCarrierSku", d.defaultCarrierSku)
            put("defaultHardwareRevision", d.defaultHardwareRevision)
            put("defaultNvId", d.defaultNvId)
            put("defaultBootloaderStatus", d.defaultBootloaderStatus.wireValue)
          }
        )
      }
      return arr.toString()
    }

    fun decodeDevices(json: String): List<DeviceRegistryEntry> {
      val arr = JSONArray(json)
      return buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val aliases = buildList {
            val aliasArr = o.optJSONArray("aliases")
            if (aliasArr != null) {
              for (j in 0 until aliasArr.length()) {
                val a = aliasArr.optString(j).trim()
                if (a.isNotEmpty() && a !in this) add(a)
              }
            }
          }
          add(
            DeviceRegistryEntry(
              codename = o.optString("codename"),
              displayName = o.optString("displayName"),
              soc = o.optString("soc", "Snapdragon"),
              partitionNotes = o.optString("partitionNotes", "A/B Virtual"),
              dynamicPartitions = o.optBoolean("dynamicPartitions", true),
              buildTags = o.optString("buildTags", "release-keys"),
              defaultRomProps = o.optString("defaultRomProps"),
              defaultFallbackToFull = o.optBoolean("defaultFallbackToFull", true),
              aliases = aliases,
              defaultCarrierSku = o.optString("defaultCarrierSku"),
              defaultHardwareRevision = o.optString("defaultHardwareRevision"),
              defaultNvId = o.optString("defaultNvId"),
              defaultBootloaderStatus =
                BootloaderRequirement.fromWire(o.optString("defaultBootloaderStatus")),
            )
          )
        }
      }
    }

    fun encodeRegions(regions: List<RegionRegistryEntry>): String {
      val arr = JSONArray()
      regions.forEach { r ->
        arr.put(
          JSONObject().apply {
            put("code", r.code)
            put("carrierTag", r.carrierTag)
            put("notes", r.notes)
            put("buildPropOverrides", r.buildPropOverrides)
            put("isActive", r.isActive)
          }
        )
      }
      return arr.toString()
    }

    fun decodeRegions(json: String): List<RegionRegistryEntry> {
      val arr = JSONArray(json)
      return buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          add(
            RegionRegistryEntry(
              code = o.optString("code"),
              carrierTag = o.optString("carrierTag"),
              notes = o.optString("notes"),
              buildPropOverrides = o.optString("buildPropOverrides"),
              isActive = o.optBoolean("isActive", true),
            )
          )
        }
      }
    }

    fun encodeDownloadHistory(
      incremental: List<DownloadHistoryItem>,
      full: List<DownloadHistoryItem>,
    ): String {
      fun toArr(items: List<DownloadHistoryItem>): JSONArray {
        val arr = JSONArray()
        items.take(15).forEach { item ->
          arr.put(
            JSONObject().apply {
              put("id", item.id)
              put("packageType", item.packageType.wireValue)
              put("releaseId", item.releaseId)
              put("routeLabel", item.routeLabel)
              put("fileName", item.fileName)
              put("sizeBytes", item.sizeBytes)
              put("status", item.status.name)
              put("computedSha256", item.computedSha256 ?: "")
              put("expectedSha256", item.expectedSha256)
              put("timestampLabel", item.timestampLabel)
            }
          )
        }
        return arr
      }
      return JSONObject()
        .apply {
          put("incremental", toArr(incremental))
          put("full", toArr(full))
        }
        .toString()
    }

    fun decodeDownloadHistory(
      json: String,
    ): Pair<List<DownloadHistoryItem>, List<DownloadHistoryItem>> {
      val obj = JSONObject(json)
      fun fromArr(arr: JSONArray?): List<DownloadHistoryItem> {
        if (arr == null) return emptyList()
        return buildList {
          for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val status =
              runCatching { DownloadStatus.valueOf(o.optString("status")) }
                .getOrDefault(DownloadStatus.COMPLETED)
            add(
              DownloadHistoryItem(
                id = o.optString("id"),
                packageType = PackageType.fromWire(o.optString("packageType")),
                releaseId = o.optString("releaseId"),
                routeLabel = o.optString("routeLabel"),
                fileName = o.optString("fileName"),
                sizeBytes = o.optLong("sizeBytes", 0L),
                status = status,
                computedSha256 = o.optString("computedSha256").ifBlank { null },
                expectedSha256 = o.optString("expectedSha256"),
                timestampLabel = o.optString("timestampLabel"),
              )
            )
          }
        }
      }
      return fromArr(obj.optJSONArray("incremental")) to fromArr(obj.optJSONArray("full"))
    }

    fun encodeStagedDrafts(drafts: Map<String, StagedManifest>): String {
      val arr = JSONArray()
      drafts.values.forEach { m ->
        arr.put(
          JSONObject().apply {
            put("path", m.path)
            put("device", m.device)
            put("region", m.region)
            put("remoteSha", m.remoteSha ?: "")
            put("existedOnGitHub", m.existedOnGitHub)
            put("originalJson", m.originalJson)
            put("editableJson", m.editableJson)
            put("commitMessage", m.commitMessage)
            put("isExplicitSnapshotRevert", m.isExplicitSnapshotRevert)
            val delArr = JSONArray()
            m.deletedReleaseIds.forEach { delArr.put(it) }
            put("deletedReleaseIds", delArr)
          }
        )
      }
      return arr.toString()
    }

    fun decodeStagedDrafts(json: String): Map<String, StagedManifest> {
      val arr = JSONArray(json)
      return buildMap {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val path = o.optString("path").trim()
          if (path.isEmpty()) continue
          val originalJson = o.optString("originalJson")
          val editableJson = o.optString("editableJson")
          val originalReleases = OtaJsonCodec.parseReleases(originalJson).getOrDefault(emptyList())
          val parsedEditable = OtaJsonCodec.parseReleases(editableJson)
          val deletedSet = buildSet {
            val delArr = o.optJSONArray("deletedReleaseIds")
            if (delArr != null) {
              for (j in 0 until delArr.length()) {
                val id = delArr.optString(j).trim()
                if (id.isNotEmpty()) add(id)
              }
            }
          }
          val manifest =
            StagedManifest(
              path = path,
              device = o.optString("device"),
              region = o.optString("region"),
              remoteSha = o.optString("remoteSha").ifBlank { null },
              existedOnGitHub = o.optBoolean("existedOnGitHub", false),
              originalJson = originalJson,
              originalReleases = originalReleases,
              releases = parsedEditable.getOrDefault(originalReleases),
              editableJson = editableJson,
              jsonParseError = parsedEditable.exceptionOrNull()?.message,
              schemaValidation = OtaJsonSchemaValidator.validateManifest(editableJson),
              commitMessage = o.optString("commitMessage", "Update $path"),
              lastSyncStatus = "Restored unsaved local draft from previous session.",
              deletedReleaseIds = deletedSet,
              isExplicitSnapshotRevert = o.optBoolean("isExplicitSnapshotRevert", false),
            )
          put(path, manifest)
        }
      }
    }

    fun encodeAiMemories(memories: List<AiMemoryItem>): String {
      val arr = JSONArray()
      memories.take(100).forEach { m ->
        arr.put(
          JSONObject().apply {
            put("id", m.id)
            put("category", m.category.wireValue)
            put("title", m.title)
            put("content", m.content)
            put("dueDateIso", m.dueDateIso)
            put("createdAtIso", m.createdAtIso)
          }
        )
      }
      return arr.toString()
    }

    fun decodeAiMemories(json: String): List<AiMemoryItem> {
      val arr = JSONArray(json)
      return buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val id = o.optString("id").trim()
          if (id.isEmpty()) continue
          add(
            AiMemoryItem(
              id = id,
              category = AiMemoryCategory.fromWire(o.optString("category")),
              title = o.optString("title"),
              content = o.optString("content"),
              dueDateIso = o.optString("dueDateIso"),
              createdAtIso = o.optString("createdAtIso"),
            )
          )
        }
      }
    }

    fun encodeAiChatHistory(messages: List<AiChatMessage>): String {
      val arr = JSONArray()
      messages.takeLast(30).forEach { msg ->
        arr.put(
          JSONObject().apply {
            put("id", msg.id)
            put("role", msg.role.name)
            put("text", msg.text)
            put("timestampLabel", msg.timestampLabel)
            put("isLocalFallback", msg.isLocalFallback)
            if (msg.modelUsed.isNotBlank()) put("modelUsed", msg.modelUsed)
            val badgesArr = JSONArray()
            msg.toolBadges.forEach { badgesArr.put(it) }
            put("toolBadges", badgesArr)
          }
        )
      }
      return arr.toString()
    }

    fun decodeAiChatHistory(json: String): List<AiChatMessage> {
      val arr = JSONArray(json)
      return buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val id = o.optString("id").trim()
          val text = o.optString("text")
          if (id.isEmpty() || text.isBlank()) continue
          val role =
            runCatching { AiChatRole.valueOf(o.optString("role")) }
              .getOrDefault(AiChatRole.ASSISTANT)
          val badges = buildList {
            val bArr = o.optJSONArray("toolBadges")
            if (bArr != null) {
              for (j in 0 until bArr.length()) {
                val b = bArr.optString(j)
                if (b.isNotBlank()) add(b)
              }
            }
          }
          add(
            AiChatMessage(
              id = id,
              role = role,
              text = text,
              timestampLabel = o.optString("timestampLabel"),
              toolBadges = badges,
              isLocalFallback = o.optBoolean("isLocalFallback", false),
              modelUsed = o.optString("modelUsed"),
            )
          )
        }
      }
    }

    fun encodePurgeReceipts(receipts: List<PurgeReceipt>): String {
      val arr = JSONArray()
      receipts.take(OtaV5RuntimeConfig.FROZEN_DEFAULT.maxPurgeReceiptsRetained).forEach { r ->
        arr.put(
          JSONObject().apply {
            put("receipt_id", r.receiptId)
            put("entity_kind", r.entityKind)
            put("target_label", r.targetLabel)
            put("remote_purge_status", r.remotePurgeStatus)
            put("purge_epoch", r.purgeEpoch)
            put("cleared_local_slices", JSONArray(r.clearedLocalSlices))
            put("timestamp_utc", r.timestampUtc)
          }
        )
      }
      return arr.toString()
    }

    fun decodePurgeReceipts(json: String): List<PurgeReceipt> {
      val arr = JSONArray(json)
      return buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val slicesArr = o.optJSONArray("cleared_local_slices")
          val slices =
            buildList {
              if (slicesArr != null) {
                for (j in 0 until slicesArr.length()) {
                  val s = slicesArr.optString(j).trim()
                  if (s.isNotEmpty()) add(s)
                }
              }
            }
          add(
            PurgeReceipt(
              receiptId = o.optString("receipt_id"),
              entityKind = o.optString("entity_kind"),
              targetLabel = o.optString("target_label"),
              remotePurgeStatus = o.optString("remote_purge_status"),
              purgeEpoch = o.optLong("purge_epoch", 0L),
              clearedLocalSlices = slices,
              timestampUtc = o.optString("timestamp_utc"),
            )
          )
        }
      }
    }
  }
}
