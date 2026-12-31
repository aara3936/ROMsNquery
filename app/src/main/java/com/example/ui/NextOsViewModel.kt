package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.OtaServiceLocator
import com.example.data.ai.AiAssistantUiState
import com.example.data.ai.AiMemoryCategory
import com.example.data.background.OtaJobScheduler
import com.example.data.background.OtaNotificationHelper
import com.example.data.diagnostics.DiagnosticClassification
import com.example.data.diagnostics.DiagnosticLogEntry
import com.example.data.diagnostics.DiagnosticSeverity
import com.example.data.diagnostics.DiagnosticSource
import com.example.data.diagnostics.SecretMasker
import com.example.data.download.DownloadStatus
import com.example.data.download.MismatchExportBlockedException
import com.example.data.json.ConfigShareCodec
import com.example.data.json.OtaJsonCodec
import com.example.data.json.OtaJsonSchemaValidator
import com.example.data.model.AtomicFileWrite
import com.example.data.model.BetaApplication
import com.example.data.model.BetaApplicationStatus
import com.example.data.model.BetaFormSchema
import com.example.data.model.BootloaderRequirement
import com.example.data.model.DefaultRegistrySeeds
import com.example.data.model.DeletedEntityType
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.LocalPackageFileInfo
import com.example.data.model.NetworkPolicy
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.model.RolloutTelemetrySettings
import com.example.data.model.ScheduleMode
import com.example.data.model.ShareableOtaConfig
import com.example.data.model.TombstoneRecord
import com.example.data.model.TrackControlState
import com.example.data.network.GitHubCommitResult
import com.example.data.security.DeveloperAccessConfig
import com.example.data.security.SecureConfigStore
import com.example.domain.BetaProgramManager
import com.example.domain.BulkActionResult
import com.example.domain.BulkAdminAction
import com.example.domain.DeviceRegionPathMatrix
import com.example.domain.IntegrityCheckResult
import com.example.domain.LocalReleaseSnapshot
import com.example.domain.ManifestSyncMerger
import com.example.domain.OtaAdminOperations
import com.example.domain.OtaIntegrityGuard
import com.example.domain.OtaResolver
import com.example.domain.OtaRootCauseClassifier
import com.example.domain.RootCauseDiagnosticInput
import com.example.domain.SessionActivityEntry
import com.example.domain.UpdateQueryFilter
import com.example.domain.UpdateResolution
import com.example.util.DeviceTelemetryProvider
import com.example.util.Formatters
import com.example.util.LiveDeviceTelemetry
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class NextOsViewModel(application: Application) : AndroidViewModel(application) {

  private val configStore = OtaServiceLocator.secureStore(application.applicationContext)
  private val diagnosticLogger = OtaServiceLocator.diagnosticLogger()
  private val gitHubClient = OtaServiceLocator.gitHubClient()
  private val geminiClient = OtaServiceLocator.geminiAgentClient()
  private val downloadManager =
    OtaServiceLocator.downloadManager(
      context = application.applicationContext,
      onHistoryPersisted = { inc, full ->
        viewModelScope.launch { configStore.saveDownloadHistory(inc, full) }
      },
      onVerificationOutcome = { release, outcomeStatus ->
        handleVerificationTelemetry(release, outcomeStatus)
      },
    )

  private var customPinHash: String? = null
  private var probeDigestJob: Job? = null
  private var autoCheckJob: Job? = null
  private var userCheckJob: Job? = null
  private var registrySyncJob: Job? = null
  private var accessSyncJob: Job? = null
  private val idempotencyGuard = com.example.data.model.ActionIdempotencyGuard()
  private val runtimeConfigResult =
    com.example.data.model.OtaV5RuntimeConfig.FROZEN_DEFAULT.validate()

  fun cancelTransientSyncs() {
    autoCheckJob?.cancel()
    autoCheckJob = null
    userCheckJob?.cancel()
    userCheckJob = null
    registrySyncJob?.cancel()
    registrySyncJob = null
    accessSyncJob?.cancel()
    accessSyncJob = null
    probeDigestJob?.cancel()
    probeDigestJob = null
    gitHubClient.cancelInFlightFetches()
    _uiState.update { state ->
      state.copy(
        updater = state.updater.copy(isChecking = false),
        admin =
          state.admin.copy(
            isTestingConnection = false,
            isSyncingGitHub = false,
            isScanningTree = false,
            isLoadingReleases = false,
            isUploadingAsset = false,
            isFetchingCommits = false,
            isCheckingSelfUpdate = false,
            isSyncingApplications = false,
            builder = state.admin.builder.copy(isProbingDigest = false),
          ),
      )
    }
  }

  override fun onCleared() {
    cancelTransientSyncs()
    super.onCleared()
  }

  private val _uiState = MutableStateFlow(NextOsUiState())
  val uiState: StateFlow<NextOsUiState> = _uiState.asStateFlow()

  val diagnosticLogs: StateFlow<List<DiagnosticLogEntry>> = diagnosticLogger.logs
  val diagnosticClassification: StateFlow<DiagnosticClassification?> =
    diagnosticLogger.classification

  private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

  private val aiHandler: NextOsAiAgentHandler by lazy {
    NextOsAiAgentHandler(
      scope = viewModelScope,
      configStore = configStore,
      gitHubClient = gitHubClient,
      geminiClient = geminiClient,
      bridge =
        object : AiViewModelBridge {
          override fun currentState(): NextOsUiState = _uiState.value
          override fun updateAdminState(transform: (AdminUiState) -> AdminUiState) {
            _uiState.update { it.copy(admin = transform(it.admin)) }
          }
          override fun updateAiState(transform: (AiAssistantUiState) -> AiAssistantUiState) {
            _uiState.update {
              it.copy(admin = it.admin.copy(aiAssistant = transform(it.admin.aiAssistant)))
            }
          }
          override fun upsertDevice(entry: DeviceRegistryEntry) = this@NextOsViewModel.upsertDevice(entry)
          override fun removeDevice(codename: String) = this@NextOsViewModel.removeDevice(codename)
          override fun upsertRegion(entry: RegionRegistryEntry) = this@NextOsViewModel.upsertRegion(entry)
          override fun removeRegion(code: String) = this@NextOsViewModel.removeRegion(code)
          override fun updateBuilder(transform: (ReleaseBuilderState) -> ReleaseBuilderState) =
            this@NextOsViewModel.updateBuilder(transform)
          override fun removeReleaseFromStaged(path: String, releaseId: String) =
            this@NextOsViewModel.removeReleaseFromStaged(path, releaseId)
          override fun setReleaseStatus(path: String, releaseId: String, status: ReleaseStatus) =
            this@NextOsViewModel.setReleaseStatus(path, releaseId, status)
          override fun pushRegistryToGitHub() = this@NextOsViewModel.pushRegistryToGitHub()
          override fun commitManifest(path: String) = this@NextOsViewModel.commitManifest(path)
          override fun commitAllStagedManifests() = this@NextOsViewModel.commitAllStagedManifests()
          override fun releaseAndCommitFromBuilder(customCommitMessage: String?) =
            this@NextOsViewModel.releaseAndCommitFromBuilder(customCommitMessage)
          override fun haltBuildAcrossAllRegions(targetIncrementalOrBuild: String, reason: String) =
            this@NextOsViewModel.haltBuildAcrossAllRegions(targetIncrementalOrBuild, reason)
          override fun setDeveloperSection(section: DeveloperSection) =
            this@NextOsViewModel.setDeveloperSection(section)
          override fun resolveDeviceCodename(input: String): String =
            this@NextOsViewModel.resolveDeviceCodename(input)
          override fun runSimulator() = this@NextOsViewModel.runSimulator()
          override fun persistStagedDrafts() = this@NextOsViewModel.persistStagedDraftsAsync()
          override fun currentUtcIso(offsetHours: Long): String = this@NextOsViewModel.currentUtcIso(offsetHours)
          override fun emitMessage(msg: String) = this@NextOsViewModel.emitMessage(msg)
          override fun touchDeveloperActivity() = this@NextOsViewModel.touchDeveloperActivity()
        },
    )
  }

  init {
    diagnosticLogger.setSecretsProvider {
      val s = _uiState.value
      buildSet {
        if (s.admin.tokenInput.isNotBlank()) add(s.admin.tokenInput)
        if (s.admin.readOnlyTokenInput.isNotBlank()) add(s.admin.readOnlyTokenInput)
        if (s.admin.aiAssistant.apiKeyInput.isNotBlank()) add(s.admin.aiAssistant.apiKeyInput)
        if (s.updater.applicantEmail.isNotBlank()) add(s.updater.applicantEmail)
        if (s.updater.applicantName.isNotBlank()) add(s.updater.applicantName)
        if (s.updater.applicantHandle.isNotBlank()) add(s.updater.applicantHandle)
        s.admin.applications.forEach { app ->
          if (app.applicantEmail.isNotBlank()) add(app.applicantEmail)
          if (app.applicantName.isNotBlank()) add(app.applicantName)
          if (app.userHandle.isNotBlank()) add(app.userHandle)
        }
        if (s.gitHubConfig.owner.isNotBlank() && s.gitHubConfig.repo.isNotBlank()) {
          add("${s.gitHubConfig.owner.trim()}/${s.gitHubConfig.repo.trim()}")
        }
      }
    }
    viewModelScope.launch {
      val bootData =
        withContext(Dispatchers.IO) {
          val snap =
            configStore.loadStartupSnapshot(DeveloperAccessConfig.DEFAULT_AUTO_LOCK_MINUTES)
          downloadManager.restoreHistory(snap.incrementalHistory, snap.fullHistory)
          val telemetry =
            runCatching {
              DeviceTelemetryProvider.readLiveTelemetry(application.applicationContext)
            }.getOrElse {
              LiveDeviceTelemetry(
                deviceCodename = "nextos_device",
                hardwareDisplayLabel = "Device Ready",
                osVersion = "",
                incrementalBuild = "",
                batteryPercent = 100,
                isWifiConnected = false,
              )
            }
          val deletedIds = snap.tombstones.map { it.normalizedId() }.toSet()
          val deletedDeviceIds =
            snap.tombstones
              .filter { it.entityType == DeletedEntityType.DEVICE }
              .map { it.normalizedId() }
              .toSet()
          val deletedRegionCodes =
            snap.tombstones
              .filter { it.entityType == DeletedEntityType.REGION }
              .map { it.normalizedId() }
              .toSet()
          val decodedDevices =
            snap.deviceRegistryJson?.let {
              runCatching { SecureConfigStore.decodeDevices(it) }.getOrNull()
            }
          val savedDevices =
            (decodedDevices ?: DefaultRegistrySeeds.devices)
              .filterNot { it.codename.trim().lowercase(Locale.US) in deletedDeviceIds }
          val filteredApps =
            snap.betaApplications.filterNot {
              it.applicationId.trim().lowercase(Locale.US) in deletedIds
            }
          val filteredDrafts =
            snap.stagedDrafts.filterKeys { it.trim().lowercase(Locale.US) !in deletedIds }
              .filterValues { draft -> draft.region.trim().lowercase(Locale.US) !in deletedRegionCodes }
          val decodedRegions =
            snap.regionRegistryJson?.let {
              runCatching { SecureConfigStore.decodeRegions(it) }.getOrNull()
            }
          val savedRegions =
            (decodedRegions ?: DefaultRegistrySeeds.regions)
              .filterNot { it.code.trim().lowercase(Locale.US) in deletedRegionCodes }
          val localFiles = runCatching { downloadManager.listLocalPackages() }.getOrDefault(emptyList())
          StartupBootPayload(
            snap = snap,
            telemetry = telemetry,
            deletedIds = deletedIds,
            savedDevices = savedDevices,
            filteredApps = filteredApps,
            filteredDrafts = filteredDrafts,
            savedRegions = savedRegions,
            localFiles = localFiles,
          )
        }

      val snap = bootData.snap
      val telemetry = bootData.telemetry
      val savedDeletedIds = bootData.deletedIds
      val savedDevices = bootData.savedDevices
      val filteredApps = bootData.filteredApps
      val filteredDrafts = bootData.filteredDrafts
      val savedRegions = bootData.savedRegions
      val localFiles = bootData.localFiles
      val extendedCtx = snap.extendedContext
      customPinHash = snap.customPinHash

      val resolvedUpdaterDevice =
        if (!snap.manualTelemetryOverride && snap.lastDevice.isBlank()) telemetry.deviceCodename
        else snap.lastDevice.ifBlank { savedDevices.firstOrNull()?.codename ?: telemetry.deviceCodename }

      val deletedRegionCodes =
        snap.tombstones
          .filter { it.entityType == DeletedEntityType.REGION }
          .map { it.normalizedId() }
          .toSet()
      val rawLastRegion = snap.lastRegion.trim().lowercase(Locale.US)
      val firstActiveRegion = savedRegions.firstOrNull { it.isActive }?.code.orEmpty()
      val resolvedRegion =
        if (rawLastRegion.isNotEmpty() && rawLastRegion !in deletedRegionCodes &&
          (savedRegions.isEmpty() || savedRegions.any { it.code.equals(rawLastRegion, ignoreCase = true) })
        ) {
          rawLastRegion
        } else {
          firstActiveRegion
        }
      val resolvedAdminDevice = savedDevices.firstOrNull()?.codename ?: resolvedUpdaterDevice
      val safeInitialChannel =
        when (extendedCtx.channelFilter) {
          ReleaseChannel.STAGED, ReleaseChannel.BETA -> extendedCtx.channelFilter
          else -> ReleaseChannel.STABLE
        }

      _uiState.update { state ->
        val safeBuilderRegions =
          state.admin.builder.selectedRegions
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() && it !in deletedRegionCodes }
            .toSet()
            .ifEmpty { if (resolvedRegion.isNotBlank()) setOf(resolvedRegion) else emptySet() }
        state.copy(
          portalRoute =
            if (snap.openDirectToUser && state.portalRoute == PortalRoute.ENTRY) PortalRoute.USER
            else state.portalRoute,
          isDarkTheme = snap.isDarkTheme,
          ambientLightEnabled = snap.ambientLightEnabled,
          wifiOnlyDownloads = snap.wifiOnlyDownloads,
          openDirectToUser = snap.openDirectToUser,
          backgroundCheckIntervalHours = snap.backgroundCheckIntervalHours,
          userLocaleCode = snap.userLocaleCode,
          whatsNewDismissedVersion = snap.whatsNewDismissedVersion,
          showWhatsNewDialog = false,
          gitHubConfig = snap.gitHubConfig,
          updater =
            state.updater.copy(
              device = resolvedUpdaterDevice,
              region = resolvedRegion,
              currentIncremental = snap.lastIncremental.ifBlank { telemetry.incrementalBuild },
              channelFilter = safeInitialChannel,
              clientBucket = snap.clientBucket,
              cacheBust = extendedCtx.cacheBust,
              hardwareLabel = telemetry.hardwareDisplayLabel,
              manualTelemetryOverride = snap.manualTelemetryOverride,
              backgroundAlertsEnabled = snap.backgroundAlertsEnabled,
              currentOsVersion =
                if (!snap.manualTelemetryOverride) telemetry.osVersion else state.updater.currentOsVersion,
              carrierSku = extendedCtx.carrierSku,
              hardwareRevision = extendedCtx.hardwareRevision,
              nvId = extendedCtx.nvId,
              isBootloaderLocked = extendedCtx.isBootloaderLocked,
              batteryPercent =
                if (!snap.manualTelemetryOverride) telemetry.batteryPercent else state.updater.batteryPercent,
              isWifiConnected =
                if (!snap.manualTelemetryOverride) telemetry.isWifiConnected else state.updater.isWifiConnected,
              localPackages = localFiles,
              applications = filteredApps,
              trackControls = snap.trackControls,
              betaFormSchema = snap.betaFormSchema,
              applicantName = snap.applicantName,
              applicantEmail = snap.applicantEmail,
              applicantHandle = snap.applicantHandle,
            ),
          admin =
            state.admin.copy(
              tokenInput = snap.savedToken,
              hasSavedToken = snap.savedToken.isNotBlank(),
              readOnlyTokenInput = snap.savedReadOnlyToken,
              hasSavedReadOnlyToken = snap.savedReadOnlyToken.isNotBlank(),
              autoLockMinutes = snap.autoLockMinutes,
              hasCustomPin = customPinHash != null,
              isDevPinConfigured = customPinHash != null || DeveloperAccessConfig.hasBuildDefaultPin(),
              hideDeveloperEntry = snap.hideDeveloperEntry,
              devices = savedDevices,
              regions = savedRegions,
              stagedManifests = filteredDrafts,
              activeManifestPath = filteredDrafts.keys.firstOrNull(),
              restoredDraftsCount = filteredDrafts.size,
              syncBannerMessage =
                if (filteredDrafts.isNotEmpty())
                  "Restored ${filteredDrafts.size} unsaved staged draft(s) from last session."
                else null,
              telemetrySettings = snap.telemetrySettings,
              telemetryStats = snap.telemetryStats,
              applications = filteredApps,
              trackControls = snap.trackControls,
              betaFormSchema = snap.betaFormSchema,
              tombstones = snap.tombstones,
              deletedIds = savedDeletedIds,
              purgeEpoch = snap.purgeEpoch,
              purgeReceipts = snap.purgeReceipts,
              runtimeConfigValid = runtimeConfigResult.isValid,
              runtimeConfigNote = runtimeConfigResult.statusSummary,
              removedDeviceCodenames =
                snap.tombstones
                  .filter { it.entityType == DeletedEntityType.DEVICE }
                  .map { it.normalizedId() }
                  .toSet(),
              removedRegionCodes =
                snap.tombstones
                  .filter { it.entityType == DeletedEntityType.REGION }
                  .map { it.normalizedId() }
                  .toSet(),
              builder = state.admin.builder.copy(
                device = resolvedAdminDevice,
                selectedRegions = safeBuilderRegions,
              ),
              inspector =
                state.admin.inspector.copy(
                  device = resolvedAdminDevice,
                  region = resolvedRegion,
                  currentIncremental = snap.lastIncremental,
                  bucket = snap.clientBucket,
                  simulatedTimeIso = currentUtcIso(),
                ),
            ),
        )
      }

      if (snap.backgroundAlertsEnabled) {
        runCatching { OtaJobScheduler.schedulePeriodicCheck(application.applicationContext, true) }
      }
      aiHandler.restoreInitialAiStateFromSnapshot(snap)
      if (snap.gitHubConfig.isValidRepoConfig()) {
        syncPublicRegistrySilently(snap.gitHubConfig)
      }
    }

    viewModelScope.launch {
      downloadManager.state.collect { dlState ->
        val files =
          withContext(Dispatchers.IO) {
            runCatching { downloadManager.listLocalPackages() }.getOrDefault(emptyList())
          }
        _uiState.update { it.copy(downloads = dlState, updater = it.updater.copy(localPackages = files)) }
      }
    }
  }

  private data class StartupBootPayload(
    val snap: SecureConfigStore.StartupSnapshot,
    val telemetry: LiveDeviceTelemetry,
    val deletedIds: Set<String>,
    val savedDevices: List<DeviceRegistryEntry>,
    val filteredApps: List<BetaApplication>,
    val filteredDrafts: Map<String, StagedManifest>,
    val savedRegions: List<RegionRegistryEntry>,
    val localFiles: List<LocalPackageFileInfo>,
  )

  fun navigateToPortal(route: PortalRoute) {
    if (route != _uiState.value.portalRoute) {
      cancelTransientSyncs()
    }
    _uiState.update { state ->
      val updatedAdmin =
        if (route == PortalRoute.DEVELOPER && state.admin.isDeveloperUnlocked) {
          state.admin.copy(lastActivityMillis = System.currentTimeMillis())
        } else {
          state.admin.copy(pinErrorMessage = null)
        }
      state.copy(portalRoute = route, admin = updatedAdmin)
    }
    if (route == PortalRoute.USER) {
      val state = _uiState.value
      if (state.gitHubConfig.isValidRepoConfig() &&
          state.updater.device.isNotBlank() &&
          state.updater.region.isNotBlank()) {
        checkForUpdates()
      }
    }
  }

  fun setDeveloperSection(section: DeveloperSection) {
    touchDeveloperActivity()
    val adminTab = AdminSection.fromDeveloperSection(section)
    _uiState.update {
      it.copy(
        admin =
          it.admin.copy(
            section = section,
            activeAdminTab = adminTab,
            showLogsPane = false,
          )
      )
    }
  }

  fun selectAdminSection(tab: AdminSection) {
    touchDeveloperActivity()
    val current = _uiState.value.admin.section
    val targetSection =
      when (tab) {
        AdminSection.DEVICES ->
          if (current == DeveloperSection.DEVICES || current == DeveloperSection.HEALTH) current
          else DeveloperSection.DEVICES
        AdminSection.RELEASES ->
          if (current == DeveloperSection.AUTHORING ||
            current == DeveloperSection.ROLLOUT ||
            current == DeveloperSection.QUERIES
          ) current
          else DeveloperSection.ROLLOUT
        AdminSection.SYNC_JSON ->
          if (current == DeveloperSection.SETUP || current == DeveloperSection.ASSISTANT) current
          else DeveloperSection.SETUP
      }
    _uiState.update {
      it.copy(
        admin =
          it.admin.copy(
            section = targetSection,
            activeAdminTab = tab,
            showLogsPane = false,
          )
      )
    }
  }

  fun setShowLogsPane(show: Boolean) {
    touchDeveloperActivity()
    _uiState.update {
      it.copy(
        admin =
          it.admin.copy(
            showLogsPane = show,
            activeAdminTab = if (show) AdminSection.SYNC_JSON else AdminSection.fromDeveloperSection(it.admin.section),
          )
      )
    }
  }

  /**
   * Deterministic back navigation inside Developer Mode.
   * Returns true if handled internally, or false when already at root (DEVICES).
   */
  fun navigateBackFromDeveloper(): Boolean {
    val admin = _uiState.value.admin
    if (admin.showLogsPane) {
      setShowLogsPane(false)
      return true
    }
    if (admin.activeAdminTab != AdminSection.DEVICES || admin.section != DeveloperSection.DEVICES) {
      setDeveloperSection(DeveloperSection.DEVICES)
      return true
    }
    return false
  }

  // -------------------- DEVELOPER ACCESS SECURITY GATE --------------------

  fun updatePinInput(pin: String) {
    _uiState.update {
      it.copy(admin = it.admin.copy(pinInput = pin, pinErrorMessage = null))
    }
  }

  fun toggleShowPin() {
    _uiState.update { it.copy(admin = it.admin.copy(showPin = !it.admin.showPin)) }
  }

  fun toggleDarkTheme() {
    val next = !_uiState.value.isDarkTheme
    _uiState.update { it.copy(isDarkTheme = next) }
    viewModelScope.launch { configStore.saveIsDarkTheme(next) }
  }

  fun setAmbientLightEnabled(enabled: Boolean) {
    _uiState.update { it.copy(ambientLightEnabled = enabled) }
    viewModelScope.launch { configStore.saveAmbientLightEnabled(enabled) }
  }

  fun setWifiOnlyDownloads(enabled: Boolean) {
    _uiState.update { it.copy(wifiOnlyDownloads = enabled) }
    viewModelScope.launch { configStore.saveWifiOnlyDownloads(enabled) }
  }

  fun setOpenDirectToUser(enabled: Boolean) {
    _uiState.update { it.copy(openDirectToUser = enabled) }
    viewModelScope.launch { configStore.saveOpenDirectToUser(enabled) }
  }

  fun setBackgroundCheckIntervalHours(hours: Int) {
    val safeHours = OtaJobScheduler.normalizeIntervalHours(hours)
    _uiState.update { it.copy(backgroundCheckIntervalHours = safeHours) }
    viewModelScope.launch { configStore.saveBackgroundCheckIntervalHours(safeHours) }
    if (_uiState.value.updater.backgroundAlertsEnabled) {
      OtaJobScheduler.schedulePeriodicCheck(getApplication(), enabled = true, intervalHours = safeHours)
    }
    emitMessage("Background check schedule set to every ${safeHours}h (Wi-Fi + battery OK)")
  }

  fun setUserLocaleCode(code: String) {
    val normalized = com.example.ui.i18n.AppLocale.fromCode(code).code
    _uiState.update { it.copy(userLocaleCode = normalized) }
    viewModelScope.launch { configStore.saveUserLocaleCode(normalized) }
  }

  fun openWhatsNew() {
    _uiState.update { it.copy(showWhatsNewDialog = true) }
  }

  fun dismissWhatsNew(dontShowAgain: Boolean) {
    val currentVersion = NextOsUiState.CURRENT_APP_UPDATE_VERSION
    _uiState.update {
      it.copy(
        showWhatsNewDialog = false,
        whatsNewDismissedVersion = if (dontShowAgain) currentVersion else it.whatsNewDismissedVersion,
      )
    }
    if (dontShowAgain) {
      viewModelScope.launch { configStore.saveWhatsNewDismissedVersion(currentVersion) }
    }
  }

  fun setHideDeveloperEntry(hidden: Boolean) {
    touchDeveloperActivity()
    _uiState.update { it.copy(admin = it.admin.copy(hideDeveloperEntry = hidden)) }
    viewModelScope.launch { configStore.saveHideDeveloperEntry(hidden) }
    emitMessage(
      if (hidden) "Developer Portal card hidden on home screen (long-press NextOS logo to open)"
      else "Developer Portal card visible on home screen"
    )
  }

  fun attemptUnlockDeveloperPortal() {
    val admin = _uiState.value.admin
    val now = System.currentTimeMillis()
    if (now < admin.lockoutUntilMillis) {
      val remainingSec = ((admin.lockoutUntilMillis - now) / 1000L).coerceAtLeast(1L)
      _uiState.update {
        it.copy(
          admin =
            it.admin.copy(
              pinInput = "",
              pinErrorMessage = "Too many failed attempts. Try again in ${remainingSec}s.",
            )
        )
      }
      return
    }

    val candidate = admin.pinInput
    if (candidate.isBlank()) {
      _uiState.update {
        it.copy(
          admin = it.admin.copy(pinErrorMessage = "Enter Developer Access Code to continue.")
        )
      }
      return
    }
    val expectedHash = customPinHash ?: DeveloperAccessConfig.BUILD_DEFAULT_DEV_CODE_HASH
    if (expectedHash.isEmpty()) {
      _uiState.update {
        it.copy(
          admin =
            it.admin.copy(
              isDevPinConfigured = false,
              pinErrorMessage = "No Developer PIN is configured yet. Create a private PIN below.",
            )
        )
      }
      return
    }
    if (DeveloperAccessConfig.verifyAccessCode(candidate, expectedHash)) {
      _uiState.update {
        it.copy(
          admin =
            it.admin.copy(
              isDeveloperUnlocked = true,
              isDevPinConfigured = true,
              pinInput = "",
              showPin = false,
              pinErrorMessage = null,
              failedPinAttempts = 0,
              lockoutUntilMillis = 0L,
              lastActivityMillis = now,
            )
        )
      }
      aiHandler.refreshAuditReport()
      val cfg = _uiState.value.gitHubConfig
      if (cfg.isValidRepoConfig()) {
        syncPublicRegistrySilently(cfg)
      }
    } else {
      _uiState.update { state ->
        val attempts = state.admin.failedPinAttempts + 1
        val lockedOut = attempts >= DeveloperAccessConfig.MAX_FAILED_ATTEMPTS
        val nextLockout =
          if (lockedOut) now + DeveloperAccessConfig.LOCKOUT_DURATION_MILLIS else 0L
        val msg =
          if (lockedOut)
            "5 invalid attempts. Portal locked for ${DeveloperAccessConfig.LOCKOUT_DURATION_MILLIS / 1000L}s."
          else
            "Invalid Developer Access Code (attempt $attempts/${DeveloperAccessConfig.MAX_FAILED_ATTEMPTS})."
        state.copy(
          admin =
            state.admin.copy(
              isDeveloperUnlocked = false,
              pinInput = "",
              failedPinAttempts = if (lockedOut) 0 else attempts,
              lockoutUntilMillis = nextLockout,
              pinErrorMessage = msg,
            )
        )
      }
    }
  }

  fun setInitialDeveloperPin(newPin: String, confirmPin: String): Boolean {
    if (customPinHash != null || DeveloperAccessConfig.hasBuildDefaultPin()) {
      emitMessage("A Developer PIN is already configured. Unlock with your existing PIN.")
      return false
    }
    val cleanNew = newPin.trim()
    if (cleanNew.length < DeveloperAccessConfig.MIN_CUSTOM_PIN_LENGTH) {
      _uiState.update {
        it.copy(
          admin =
            it.admin.copy(
              pinErrorMessage =
                "Developer PIN must be at least ${DeveloperAccessConfig.MIN_CUSTOM_PIN_LENGTH} characters."
            )
        )
      }
      return false
    }
    if (cleanNew != confirmPin.trim()) {
      _uiState.update {
        it.copy(admin = it.admin.copy(pinErrorMessage = "PIN confirmation does not match."))
      }
      return false
    }
    val nextHash = DeveloperAccessConfig.hashPasscodePbkdf2(cleanNew)
    val now = System.currentTimeMillis()
    customPinHash = nextHash
    _uiState.update {
      it.copy(
        admin =
          it.admin.copy(
            isDeveloperUnlocked = true,
            hasCustomPin = true,
            isDevPinConfigured = true,
            pinInput = "",
            showPin = false,
            pinErrorMessage = null,
            failedPinAttempts = 0,
            lockoutUntilMillis = 0L,
            lastActivityMillis = now,
            syncBannerMessage = "Private Developer PIN hashed (PBKDF2-SHA256) and Keystore-encrypted.",
          )
      )
    }
    viewModelScope.launch {
      runCatching { configStore.saveCustomPinHash(nextHash) }.onFailure { err ->
        emitMessage("PIN unlocked this session; Keystore save failed: ${err.message ?: "error"}")
      }
    }
    aiHandler.refreshAuditReport()
    val cfg = _uiState.value.gitHubConfig
    if (cfg.isValidRepoConfig()) {
      syncPublicRegistrySilently(cfg)
    }
    return true
  }

  fun rotateCustomDeveloperPin(currentPin: String, newPin: String, confirmPin: String): Boolean {
    touchDeveloperActivity()
    val expectedHash = customPinHash ?: DeveloperAccessConfig.BUILD_DEFAULT_DEV_CODE_HASH
    if (!DeveloperAccessConfig.verifyAccessCode(currentPin, expectedHash)) {
      emitMessage("Current PIN verification failed")
      return false
    }
    val cleanNew = newPin.trim()
    if (cleanNew.length < DeveloperAccessConfig.MIN_PIN_LENGTH) {
      emitMessage("New PIN must be at least ${DeveloperAccessConfig.MIN_PIN_LENGTH} characters")
      return false
    }
    if (cleanNew != confirmPin.trim()) {
      emitMessage("New PIN confirmation does not match")
      return false
    }
    val nextHash = DeveloperAccessConfig.hashPasscodePbkdf2(cleanNew)
    viewModelScope.launch {
      runCatching { configStore.saveCustomPinHash(nextHash) }.fold(
        onSuccess = {
          customPinHash = nextHash
          _uiState.update {
            it.copy(
              admin =
                it.admin.copy(
                  hasCustomPin = true,
                  isDevPinConfigured = true,
                  syncBannerMessage = "Custom Developer PIN rotated (PBKDF2-SHA256) and encrypted via Android Keystore.",
                )
            )
          }
          emitMessage("Custom Developer PIN updated")
        },
        onFailure = { err ->
          emitMessage("Failed saving encrypted PIN: ${err.message ?: "Keystore unavailable"}")
        },
      )
    }
    return true
  }

  fun resetCustomPinToDefault(currentPin: String): Boolean {
    touchDeveloperActivity()
    if (!DeveloperAccessConfig.hasBuildDefaultPin()) {
      emitMessage("No build-time default PIN is configured in this build; rotate to a new custom PIN instead.")
      return false
    }
    val expectedHash = customPinHash ?: DeveloperAccessConfig.BUILD_DEFAULT_DEV_CODE_HASH
    if (!DeveloperAccessConfig.verifyAccessCode(currentPin, expectedHash)) {
      emitMessage("Current PIN verification failed")
      return false
    }
    customPinHash = null
    viewModelScope.launch { configStore.saveCustomPinHash(null) }
    _uiState.update {
      it.copy(
        admin =
          it.admin.copy(
            hasCustomPin = false,
            isDevPinConfigured = true,
            syncBannerMessage = "Developer PIN reset to private build-time secret hash.",
          )
      )
    }
    emitMessage("Reverted to private build default Developer PIN")
    return true
  }

  fun recoverDeveloperAccessWithOwnerPasscode(
    ownerPasscode: String,
    newPin: String,
    confirmPin: String,
  ): Boolean {
    val admin = _uiState.value.admin
    val now = System.currentTimeMillis()
    if (now < admin.lockoutUntilMillis) {
      val remainingSec = ((admin.lockoutUntilMillis - now) / 1000L).coerceAtLeast(1L)
      _uiState.update {
        it.copy(
          admin = it.admin.copy(pinErrorMessage = "Too many failed attempts. Try again in ${remainingSec}s.")
        )
      }
      return false
    }
    if (!DeveloperAccessConfig.hasBuildDefaultPin()) {
      _uiState.update {
        it.copy(
          admin = it.admin.copy(
            pinErrorMessage = "Build-time owner passcode recovery is not provisioned in this build."
          )
        )
      }
      return false
    }
    if (
      !DeveloperAccessConfig.verifyAccessCode(
        ownerPasscode,
        DeveloperAccessConfig.BUILD_DEFAULT_DEV_CODE_HASH,
      )
    ) {
      _uiState.update { state ->
        val attempts = state.admin.failedPinAttempts + 1
        val lockedOut = attempts >= DeveloperAccessConfig.MAX_FAILED_ATTEMPTS
        val nextLockout =
          if (lockedOut) now + DeveloperAccessConfig.LOCKOUT_DURATION_MILLIS else 0L
        val msg =
          if (lockedOut)
            "5 invalid attempts. Recovery locked for ${DeveloperAccessConfig.LOCKOUT_DURATION_MILLIS / 1000L}s."
          else
            "Invalid owner recovery passcode (attempt $attempts/${DeveloperAccessConfig.MAX_FAILED_ATTEMPTS})."
        state.copy(
          admin =
            state.admin.copy(
              failedPinAttempts = if (lockedOut) 0 else attempts,
              lockoutUntilMillis = nextLockout,
              pinErrorMessage = msg,
            )
        )
      }
      return false
    }
    return applyRecoveredCustomPin(newPin, confirmPin, "Owner passcode verified; Keystore PIN reset.")
  }

  fun recoverDeveloperAccessAfterDeviceCredential(
    newPin: String,
    confirmPin: String,
  ): Boolean =
    applyRecoveredCustomPin(
      newPin = newPin,
      confirmPin = confirmPin,
      banner = "Device lock-screen verified; new Keystore-encrypted PIN saved.",
    )

  private fun applyRecoveredCustomPin(
    newPin: String,
    confirmPin: String,
    banner: String,
  ): Boolean {
    val cleanNew = newPin.trim()
    if (cleanNew.length < DeveloperAccessConfig.MIN_CUSTOM_PIN_LENGTH) {
      _uiState.update {
        it.copy(
          admin =
            it.admin.copy(
              pinErrorMessage =
                "New PIN must be at least ${DeveloperAccessConfig.MIN_CUSTOM_PIN_LENGTH} characters."
            )
        )
      }
      return false
    }
    if (cleanNew != confirmPin.trim()) {
      _uiState.update {
        it.copy(admin = it.admin.copy(pinErrorMessage = "PIN confirmation does not match."))
      }
      return false
    }
    val nextHash = DeveloperAccessConfig.hashPasscodePbkdf2(cleanNew)
    val now = System.currentTimeMillis()
    customPinHash = nextHash
    _uiState.update {
      it.copy(
        admin =
          it.admin.copy(
            isDeveloperUnlocked = true,
            hasCustomPin = true,
            isDevPinConfigured = true,
            pinInput = "",
            showPin = false,
            pinErrorMessage = null,
            failedPinAttempts = 0,
            lockoutUntilMillis = 0L,
            lastActivityMillis = now,
            syncBannerMessage = banner,
          )
      )
    }
    viewModelScope.launch {
      runCatching { configStore.saveCustomPinHash(nextHash) }.onFailure { err ->
        emitMessage("Recovered session; Keystore save failed: ${err.message ?: "error"}")
      }
    }
    aiHandler.refreshAuditReport()
    return true
  }

  fun lockDeveloperPortal(reason: String = "Developer Portal locked") {
    cancelTransientSyncs()
    _uiState.update {
      it.copy(
        admin =
          it.admin.copy(
            isDeveloperUnlocked = false,
            pinInput = "",
            showPin = false,
            pinErrorMessage = null,
            inspectedCommitJson = null,
            inspectedCommitSha = null,
          )
      )
    }
    emitMessage(reason)
  }

  fun touchDeveloperActivity() {
    if (_uiState.value.admin.isDeveloperUnlocked) {
      _uiState.update {
        it.copy(admin = it.admin.copy(lastActivityMillis = System.currentTimeMillis()))
      }
    }
  }

  fun setAutoLockTimeout(minutes: Int) {
    touchDeveloperActivity()
    val clamped = minutes.coerceAtLeast(0)
    _uiState.update {
      it.copy(admin = it.admin.copy(autoLockMinutes = clamped))
    }
    viewModelScope.launch { configStore.saveAutoLockMinutes(clamped) }
    emitMessage("Developer auto-lock set to ${DeveloperAccessConfig.formatTimeoutLabel(clamped)}")
  }

  fun checkAutoLockTimeout(nowMillis: Long = System.currentTimeMillis()) {
    val admin = _uiState.value.admin
    if (!admin.isDeveloperUnlocked || admin.autoLockMinutes <= 0) return
    val elapsedMillis = nowMillis - admin.lastActivityMillis
    val limitMillis = admin.autoLockMinutes * 60_000L
    if (elapsedMillis >= limitMillis) {
      lockDeveloperPortal("Auto-locked Developer Portal after ${admin.autoLockMinutes} min inactivity")
    }
  }

  fun updateGitHubConfig(
    owner: String = _uiState.value.gitHubConfig.owner,
    repo: String = _uiState.value.gitHubConfig.repo,
    branch: String = _uiState.value.gitHubConfig.branch,
    dataRoot: String = _uiState.value.gitHubConfig.dataRoot,
  ) {
    touchDeveloperActivity()
    val updated = GitHubConfig(owner = owner, repo = repo, branch = branch, dataRoot = dataRoot)
    _uiState.update { it.copy(gitHubConfig = updated) }
    viewModelScope.launch { configStore.saveGitHubConfig(updated) }
  }

  // -------------------- USER PORTAL (OPEN, PUBLIC, READ-ONLY) --------------------

  fun updateUpdaterContext(
    device: String = _uiState.value.updater.device,
    region: String = _uiState.value.updater.region,
    currentIncremental: String = _uiState.value.updater.currentIncremental,
    channelFilter: ReleaseChannel? = _uiState.value.updater.channelFilter,
    clientBucket: Int = _uiState.value.updater.clientBucket,
    cacheBust: Boolean = _uiState.value.updater.cacheBust,
    currentOsVersion: String = _uiState.value.updater.currentOsVersion,
    carrierSku: String = _uiState.value.updater.carrierSku,
    hardwareRevision: String = _uiState.value.updater.hardwareRevision,
    nvId: String = _uiState.value.updater.nvId,
    isBootloaderLocked: Boolean = _uiState.value.updater.isBootloaderLocked,
    batteryPercent: Int = _uiState.value.updater.batteryPercent,
    isWifiConnected: Boolean = _uiState.value.updater.isWifiConnected,
  ) {
    val previousUpdater = _uiState.value.updater
    // Default User Mode to Stable; allow optional Early Access or Beta when chosen from top-bar menu.
    val effectiveChannelFilter: ReleaseChannel =
      when (channelFilter) {
        ReleaseChannel.STAGED, ReleaseChannel.BETA -> channelFilter
        else -> ReleaseChannel.STABLE
      }
    val deviceOrRegionChanged =
      !previousUpdater.device.trim().equals(device.trim(), ignoreCase = true) ||
        !previousUpdater.region.trim().equals(region.trim(), ignoreCase = true)
    val channelOrCacheChanged =
      previousUpdater.channelFilter != effectiveChannelFilter ||
        previousUpdater.cacheBust != cacheBust

    val clampedBucket = clientBucket.coerceIn(0, 99)
    val clampedBattery = batteryPercent.coerceIn(0, 100)
    _uiState.update { state ->
      state.copy(
        updater =
          state.updater.copy(
            device = device,
            region = region,
            currentIncremental = currentIncremental,
            channelFilter = effectiveChannelFilter,
            clientBucket = clampedBucket,
            cacheBust = cacheBust,
            currentOsVersion = currentOsVersion,
            carrierSku = carrierSku,
            hardwareRevision = hardwareRevision,
            nvId = nvId,
            isBootloaderLocked = isBootloaderLocked,
            batteryPercent = clampedBattery,
            isWifiConnected = isWifiConnected,
            fetchedReleases = if (deviceOrRegionChanged) emptyList() else state.updater.fetchedReleases,
            userDownloadPackages =
              if (deviceOrRegionChanged) emptyList() else state.updater.userDownloadPackages,
            resolution = if (deviceOrRegionChanged) null else state.updater.resolution,
            errorMessage = if (deviceOrRegionChanged) null else state.updater.errorMessage,
          )
      )
    }
    viewModelScope.launch {
      configStore.saveUpdaterContext(device, region, currentIncremental)
      configStore.saveClientBucket(clampedBucket)
      configStore.saveExtendedUpdaterContext(
        SecureConfigStore.ExtendedUpdaterContext(
          channelFilter = effectiveChannelFilter,
          carrierSku = carrierSku,
          hardwareRevision = hardwareRevision,
          nvId = nvId,
          isBootloaderLocked = isBootloaderLocked,
          cacheBust = cacheBust,
        )
      )
    }

    if (_uiState.value.portalRoute == PortalRoute.USER &&
        (deviceOrRegionChanged || channelOrCacheChanged) &&
        _uiState.value.gitHubConfig.isValidRepoConfig() &&
        device.isNotBlank() &&
        region.isNotBlank()) {
      autoCheckJob?.cancel()
      autoCheckJob =
        viewModelScope.launch {
          kotlinx.coroutines.delay(350L)
          checkForUpdates()
        }
    } else if (!deviceOrRegionChanged) {
      val existing = _uiState.value.updater.fetchedReleases
      if (existing.isNotEmpty()) {
        reEvaluateUpdater(existing)
      }
    }
  }

  fun randomizeClientBucket() {
    val next = Random.nextInt(0, 100)
    updateUpdaterContext(clientBucket = next)
    emitMessage("Generated rollout bucket: $next")
  }

  fun setManualTelemetryOverride(manual: Boolean) {
    _uiState.update {
      it.copy(updater = it.updater.copy(manualTelemetryOverride = manual))
    }
    viewModelScope.launch { configStore.saveManualTelemetryOverride(manual) }
    if (!manual) {
      applyAutoDetectedTelemetry()
    } else {
      emitMessage("Manual Test Override enabled")
    }
  }

  fun applyAutoDetectedTelemetry() {
    val telemetry = DeviceTelemetryProvider.readLiveTelemetry(getApplication())
    _uiState.update { state ->
      state.copy(
        updater =
          state.updater.copy(
            device = telemetry.deviceCodename,
            currentOsVersion = telemetry.osVersion,
            currentIncremental =
              state.updater.currentIncremental.ifBlank { telemetry.incrementalBuild },
            batteryPercent = telemetry.batteryPercent,
            isWifiConnected = telemetry.isWifiConnected,
            hardwareLabel = telemetry.hardwareDisplayLabel,
            manualTelemetryOverride = false,
          )
      )
    }
    viewModelScope.launch {
      configStore.saveManualTelemetryOverride(false)
      val u = _uiState.value.updater
      configStore.saveUpdaterContext(u.device, u.region, u.currentIncremental)
    }
    val existing = _uiState.value.updater.fetchedReleases
    if (existing.isNotEmpty()) reEvaluateUpdater(existing)
    emitMessage("Synced device hardware telemetry (${telemetry.deviceCodename})")
  }

  fun setBackgroundAlertsEnabled(enabled: Boolean) {
    val intervalHours = _uiState.value.backgroundCheckIntervalHours
    _uiState.update {
      it.copy(updater = it.updater.copy(backgroundAlertsEnabled = enabled))
    }
    viewModelScope.launch { configStore.saveBackgroundAlertsEnabled(enabled) }
    OtaJobScheduler.schedulePeriodicCheck(getApplication(), enabled, intervalHours)
    emitMessage(
      if (enabled) "Periodic Wi-Fi OTA update alerts enabled (every ${intervalHours}h)"
      else "Background OTA update alerts disabled"
    )
  }

  fun testUpdateNotificationNow() {
    val res = _uiState.value.updater.resolution
    if (res is UpdateResolution.UpdateAvailable) {
      OtaNotificationHelper.showUpdateAvailableNotification(getApplication(), res.primaryRelease)
      emitMessage("Dispatched OTA notification preview")
    } else {
      emitMessage("Run 'Check for Update' with an available build to preview notification")
    }
  }

  private fun findRegisteredDevice(input: String): DeviceRegistryEntry? {
    val clean = input.trim()
    if (clean.isEmpty()) return null
    return _uiState.value.admin.devices.firstOrNull { entry ->
      entry.codename.equals(clean, ignoreCase = true) ||
        entry.displayName.equals(clean, ignoreCase = true) ||
        entry.aliases.any { alias -> alias.equals(clean, ignoreCase = true) }
    }
  }

  private fun resolveDeviceCodename(input: String): String {
    val clean = input.trim()
    if (clean.isEmpty()) return ""
    val matched = findRegisteredDevice(clean)
    return (matched?.codename ?: clean).trim().lowercase(Locale.US)
  }

  private fun aliasesForDevice(input: String): Set<String> {
    val clean = input.trim()
    if (clean.isEmpty()) return emptySet()
    val matched = findRegisteredDevice(clean)
    return buildSet {
      add(clean)
      if (matched != null) {
        if (matched.codename.isNotBlank()) add(matched.codename)
        if (matched.displayName.isNotBlank()) add(matched.displayName)
        matched.aliases.forEach { alias ->
          if (alias.isNotBlank()) add(alias.trim())
        }
      }
    }
  }

  private suspend fun refreshPublicRegistryNow(config: GitHubConfig) {
    // v5 Phase 3: Public registry reads never require a PAT; /user stays operational without auth.
    val fetched =
      gitHubClient
        .fetchPublicRegistry(config, cacheBust = true, readOnlyToken = "")
        .getOrNull() ?: return
    val (remoteDevs, remoteRegs) = fetched
    val adminState = _uiState.value.admin

    val activeDeviceTombstones =
      adminState.deletedIds + adminState.removedDeviceCodenames.map { it.trim().lowercase(Locale.US) }
    val activeRegionTombstones =
      adminState.removedRegionCodes.map { it.trim().lowercase(Locale.US) }.toSet() +
        adminState.tombstones
          .filter { it.entityType == DeletedEntityType.REGION }
          .map { it.normalizedId() }
          .toSet()
    val (finalDevs, finalRegs) =
      if (adminState.hasLocalRegistryEdits || activeDeviceTombstones.isNotEmpty() || activeRegionTombstones.isNotEmpty()) {
        val merged =
          ManifestSyncMerger.mergeRegistry(
            remoteDevices = remoteDevs,
            localDevices = adminState.devices,
            removedDeviceCodenames = activeDeviceTombstones,
            remoteRegions = remoteRegs,
            localRegions = adminState.regions,
            removedRegionCodes = activeRegionTombstones,
          )
        merged.devices to merged.regions
      } else {
        remoteDevs to remoteRegs.ifEmpty { adminState.regions }
      }

    configStore.saveDeviceRegistryJson(SecureConfigStore.encodeDevices(finalDevs))
    configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(finalRegs))
    _uiState.update { state ->
      val fallbackRegion = finalRegs.firstOrNull { it.isActive }?.code.orEmpty()
      val nextUpdaterDevice =
        if (state.updater.device.isBlank() && finalDevs.isNotEmpty()) finalDevs.first().codename
        else state.updater.device
      val nextUpdaterRegion =
        if (state.updater.region.trim().lowercase(Locale.US) in activeRegionTombstones ||
          (state.updater.region.isBlank() && fallbackRegion.isNotBlank())
        ) {
          fallbackRegion
        } else {
          state.updater.region
        }
      val nextBuilderDevice =
        if (state.admin.builder.device.isBlank() && finalDevs.isNotEmpty()) finalDevs.first().codename
        else state.admin.builder.device
      val nextBuilderRegions =
        state.admin.builder.selectedRegions
          .map { it.trim().lowercase(Locale.US) }
          .filter { it.isNotEmpty() && it !in activeRegionTombstones }
          .toSet()
          .ifEmpty { if (fallbackRegion.isNotBlank()) setOf(fallbackRegion) else emptySet() }
      val nextInspectorRegion =
        if (state.admin.inspector.region.trim().lowercase(Locale.US) in activeRegionTombstones ||
          (state.admin.inspector.region.isBlank() && fallbackRegion.isNotBlank())
        ) {
          fallbackRegion
        } else {
          state.admin.inspector.region
        }
      state.copy(
        updater = state.updater.copy(device = nextUpdaterDevice, region = nextUpdaterRegion),
        admin =
          state.admin.copy(
            devices = finalDevs,
            regions = finalRegs,
            builder = state.admin.builder.copy(device = nextBuilderDevice, selectedRegions = nextBuilderRegions),
            inspector = state.admin.inspector.copy(region = nextInspectorRegion),
          ),
      )
    }
  }

  private fun syncPublicRegistrySilently(config: GitHubConfig) {
    registrySyncJob?.cancel()
    registrySyncJob =
      viewModelScope.launch {
        refreshPublicRegistryNow(config)
        val state = _uiState.value
        if (state.portalRoute == PortalRoute.USER &&
            config.isValidRepoConfig() &&
            state.updater.device.isNotBlank() &&
            state.updater.region.isNotBlank() &&
            !state.updater.isChecking) {
          checkForUpdates()
        }
      }
  }

  fun checkForUpdates() {
    autoCheckJob?.cancel()
    val config = _uiState.value.gitHubConfig
    val updater = _uiState.value.updater
    if (!config.isValidRepoConfig()) {
      _uiState.update {
        it.copy(
          updater =
            it.updater.copy(
              errorMessage = "Update unavailable right now. Please try again later."
            )
        )
      }
      return
    }
    if (updater.device.isBlank() || updater.region.isBlank()) {
      _uiState.update {
        it.copy(
          updater =
            it.updater.copy(
              errorMessage = "Select your phone model and region to check for updates."
            )
        )
      }
      return
    }

    userCheckJob?.cancel()
    userCheckJob = viewModelScope.launch {
      try {
        _uiState.update {
          it.copy(
            updater =
              it.updater.copy(
                isChecking = true,
                errorMessage = null,
              )
          )
        }

        val rawDeviceInput = updater.device.trim()
        val rawRegionInput = updater.region.trim()
        val preDevice = resolveDeviceCodename(rawDeviceInput)
        val preRegion = rawRegionInput.lowercase(Locale.US)
        val repoSummary =
          SecretMasker.maskRepoSummary(
            owner = config.owner,
            repo = config.repo,
            branch = config.branch,
            dataRoot = config.dataRoot,
            isPrivateOrSensitive = true,
          )
        diagnosticLogger.beginRun(
          source = DiagnosticSource.USER_PORTAL,
          repoSummary = repoSummary,
          querySummary = "device=$rawDeviceInput→$preDevice, region=$rawRegionInput→$preRegion, build=${updater.currentIncremental.ifBlank { "<blank>" }}, bucket=${updater.clientBucket}%, track=${updater.channelFilter?.label ?: "Stable (default)"}",
        )

        // Live sync registry when cacheBust is active or device aliases aren't resolved yet.
        if (updater.cacheBust ||
            _uiState.value.admin.devices.none { it.codename.equals(updater.device.trim(), ignoreCase = true) }) {
          refreshPublicRegistryNow(config)
        }

        val latestUpdater = _uiState.value.updater
        val effectiveDevice = resolveDeviceCodename(latestUpdater.device)
        val effectiveRegion = latestUpdater.region.trim().lowercase(Locale.US)
        if (effectiveDevice.isBlank() || effectiveRegion.isBlank()) {
          _uiState.update {
            it.copy(
              updater =
                it.updater.copy(
                  isChecking = false,
                  errorMessage = "Select an active phone model and region to check for updates.",
                )
            )
          }
          return@launch
        }
        val manifestPath = config.manifestPath(effectiveDevice, effectiveRegion)
        val userFeedPath = config.userDownloadsPath(effectiveDevice, effectiveRegion)
        val rawUrl = config.rawUrl(effectiveDevice, effectiveRegion)

        val adminSnapshot = _uiState.value.admin
        val regRegion =
          adminSnapshot.regions.firstOrNull { it.code.trim().equals(effectiveRegion, ignoreCase = true) }
        val regDevice =
          adminSnapshot.devices.firstOrNull { d ->
            d.codename.trim().equals(effectiveDevice, ignoreCase = true) ||
              d.aliases.any { it.trim().equals(latestUpdater.device.trim(), ignoreCase = true) }
          }
        diagnosticLogger.record(
          step = "REGISTRY_LOOKUP",
          url = config.registryPath(),
          snippet =
            "device=${latestUpdater.device}→$effectiveDevice (listed=${regDevice != null}), " +
              "region=${latestUpdater.region}→$effectiveRegion (listed=${regRegion != null}, active=${regRegion?.isActive})",
          severity =
            when {
              regRegion != null && !regRegion.isActive -> DiagnosticSeverity.ERROR
              regDevice == null || regRegion == null -> DiagnosticSeverity.WARN
              else -> DiagnosticSeverity.OK
            },
        )

        _uiState.update {
          it.copy(updater = it.updater.copy(lastCheckedUrl = rawUrl))
        }

        // v5 Phase 3: /user portal reads are strictly PAT-free so downloads never lock out.
        val roToken = ""
        val hasReadToken = false
        gitHubClient.fetchAccessControlBundle(
          config = config,
          cacheBust = latestUpdater.cacheBust,
          readOnlyToken = roToken,
        ).onSuccess { remoteBundle ->
          val mergedTombstones = BetaProgramManager.mergeTombstones(_uiState.value.admin.tombstones, remoteBundle.tombstones)
          val allDeleted = _uiState.value.admin.deletedIds + remoteBundle.deletedIds + mergedTombstones.map { it.normalizedId() }
          val mergedApps =
            BetaProgramManager.mergeApplications(
              localApps = _uiState.value.admin.applications,
              remoteApps = remoteBundle.applications,
              deletedIds = allDeleted,
            )
          val mergedControls = BetaProgramManager.mergeTrackControls(_uiState.value.admin.trackControls, remoteBundle.trackControls)
          val resolvedSchema =
            if (remoteBundle.betaFormSchema.updatedAt >= _uiState.value.admin.betaFormSchema.updatedAt) {
              remoteBundle.betaFormSchema
            } else {
              _uiState.value.admin.betaFormSchema
            }
          val filteredDevs =
            _uiState.value.admin.devices.filterNot { it.codename.trim().lowercase(Locale.US) in allDeleted }
          _uiState.update { st ->
            st.copy(
              updater =
                st.updater.copy(
                  applications = mergedApps,
                  trackControls = mergedControls,
                  betaFormSchema = resolvedSchema,
                ),
              admin =
                st.admin.copy(
                  devices = filteredDevs,
                  applications = mergedApps,
                  trackControls = mergedControls,
                  betaFormSchema = resolvedSchema,
                  tombstones = mergedTombstones,
                  deletedIds = allDeleted,
                ),
            )
          }
          configStore.saveBetaApplications(mergedApps)
          configStore.saveTrackControls(mergedControls)
          configStore.saveTombstones(mergedTombstones)
          configStore.saveBetaFormSchema(resolvedSchema)
        }

        val result =
          gitHubClient.fetchRawManifest(
            config = config,
            device = effectiveDevice,
            region = effectiveRegion,
            cacheBust = latestUpdater.cacheBust,
            readOnlyToken = roToken,
          )

        val dedicatedFeedResult =
          gitHubClient.fetchUserDownloadFeed(
            config = config,
            device = effectiveDevice,
            region = effectiveRegion,
            cacheBust = latestUpdater.cacheBust,
            readOnlyToken = roToken,
          )
        val dedicatedUserFeed = dedicatedFeedResult.getOrNull()
        val manifestErrText = result.exceptionOrNull()?.message
        val feedErrText = dedicatedFeedResult.exceptionOrNull()?.message

        result.fold(
          onSuccess = { (rawJson, releases) ->
            val blockedIds =
              releases
                .filter {
                  it.halted ||
                    it.status == ReleaseStatus.HALTED ||
                    it.status == ReleaseStatus.PAUSED ||
                    it.status == ReleaseStatus.ROLLED_BACK
                }
                .map { it.releaseId }
                .toSet()

            val resolvedPackages =
              (dedicatedUserFeed?.packages
                ?.filter {
                  it.available &&
                    it.releaseId !in blockedIds &&
                    OtaIntegrityGuard.validateFeedPackage(it) is IntegrityCheckResult.Valid
                }
                .orEmpty())
                .ifEmpty {
                  OtaJsonCodec.parseUserDownloadFeed(
                    OtaJsonCodec.serializeUserDownloadFeed(
                      device = effectiveDevice,
                      region = effectiveRegion,
                      releases = releases,
                      updatedAtIso = currentUtcIso(),
                    )
                  ).getOrNull()?.packages
                    ?.filter { OtaIntegrityGuard.validateFeedPackage(it) is IntegrityCheckResult.Valid }
                    .orEmpty()
                }

            val manifestCacheKey = config.manifestPath(effectiveDevice, effectiveRegion)
            val feedCacheKey = config.userDownloadsPath(effectiveDevice, effectiveRegion)
            val servedStale =
              gitHubClient.isStaleFallbackActive(buildRawKey(config, manifestCacheKey)) ||
                gitHubClient.isStaleFallbackActive(buildRawKey(config, feedCacheKey))

            diagnosticLogger.record(
              step = "MANIFEST_VS_FEED",
              snippet =
                "manifest=$manifestPath (${releases.size} releases) | " +
                  "feed=$userFeedPath (${dedicatedUserFeed?.packages?.size ?: 0} pkgs, err=${feedErrText ?: "none"}) | " +
                  "staleCache=$servedStale",
              severity =
                when {
                  dedicatedUserFeed == null -> DiagnosticSeverity.WARN
                  servedStale -> DiagnosticSeverity.WARN
                  else -> DiagnosticSeverity.OK
                },
            )

            _uiState.update {
              it.copy(
                updater =
                  it.updater.copy(
                    isChecking = false,
                    fetchedReleases = releases,
                    userDownloadPackages = resolvedPackages,
                    rawManifestPreview = rawJson,
                    errorMessage =
                      if (servedStale) {
                        "Check internet connection. Showing your last saved update check."
                      } else {
                        null
                      },
                  )
              )
            }
            reEvaluateUpdater(releases)
            recordDiagnosticClassification(
              source = DiagnosticSource.USER_PORTAL,
              config = config,
              rawDeviceInput = rawDeviceInput,
              resolvedDevice = effectiveDevice,
              rawRegionInput = rawRegionInput,
              normalizedRegion = effectiveRegion,
              hasReadToken = hasReadToken,
              manifestError = null,
              manifestReleases = releases,
              feedError = feedErrText,
              userDownloadFeed = dedicatedUserFeed,
              servedStaleCache = servedStale,
            )
          },
          onFailure = { err ->
            if (dedicatedUserFeed != null) {
              val validFeedPackages =
                dedicatedUserFeed.packages.filter {
                  OtaIntegrityGuard.validateFeedPackage(it) is IntegrityCheckResult.Valid
                }
              val fallbackReleases = validFeedPackages.map { it.toOtaRelease() }
              _uiState.update {
                it.copy(
                  updater =
                    it.updater.copy(
                      isChecking = false,
                      fetchedReleases = fallbackReleases,
                      userDownloadPackages = validFeedPackages,
                      rawManifestPreview = "",
                      errorMessage = null,
                    )
                )
              }
              if (fallbackReleases.isNotEmpty()) {
                reEvaluateUpdater(fallbackReleases)
              } else {
                _uiState.update {
                  it.copy(
                    updater =
                      it.updater.copy(
                        resolution =
                          UpdateResolution.NoUpdateAvailable(
                            reason = "Update unavailable right now.",
                            trace = emptyList(),
                          )
                      )
                  )
                }
              }
              recordDiagnosticClassification(
                source = DiagnosticSource.USER_PORTAL,
                config = config,
                rawDeviceInput = rawDeviceInput,
                resolvedDevice = effectiveDevice,
                rawRegionInput = rawRegionInput,
                normalizedRegion = effectiveRegion,
                hasReadToken = hasReadToken,
                manifestError = manifestErrText,
                manifestReleases = emptyList(),
                feedError = null,
                userDownloadFeed = dedicatedUserFeed,
                servedStaleCache = false,
              )
            } else {
              val msg = err.message ?: "Failed to fetch OTA manifest ($manifestPath)."
              val isNotPublishedYet =
                msg.contains("404", ignoreCase = true) ||
                  msg.contains("No OTA manifest published yet", ignoreCase = true) ||
                  msg.contains("not found", ignoreCase = true)
              _uiState.update {
                val hasPreviousSnapshot =
                  !isNotPublishedYet &&
                    it.updater.fetchedReleases.isNotEmpty()
                it.copy(
                  updater =
                    it.updater.copy(
                      isChecking = false,
                      fetchedReleases = if (hasPreviousSnapshot) it.updater.fetchedReleases else emptyList(),
                      userDownloadPackages = if (hasPreviousSnapshot) it.updater.userDownloadPackages else emptyList(),
                      resolution =
                        when {
                          hasPreviousSnapshot -> it.updater.resolution
                          isNotPublishedYet ->
                            UpdateResolution.NoUpdateAvailable(
                              reason = "Update unavailable right now.",
                              trace = emptyList(),
                            )
                          else -> null
                        },
                      errorMessage =
                        when {
                          isNotPublishedYet -> null
                          hasPreviousSnapshot -> "Check internet connection. Showing your last saved update check."
                          else -> "Check internet connection and try again."
                        },
                    )
                )
              }
              recordDiagnosticClassification(
                source = DiagnosticSource.USER_PORTAL,
                config = config,
                rawDeviceInput = rawDeviceInput,
                resolvedDevice = effectiveDevice,
                rawRegionInput = rawRegionInput,
                normalizedRegion = effectiveRegion,
                hasReadToken = hasReadToken,
                manifestError = manifestErrText ?: msg,
                manifestReleases = emptyList(),
                feedError = feedErrText,
                userDownloadFeed = null,
                servedStaleCache = !isNotPublishedYet && _uiState.value.updater.fetchedReleases.isNotEmpty(),
              )
            }
          },
        )
      } finally {
        _uiState.update { it.copy(updater = it.updater.copy(isChecking = false)) }
      }
    }
  }

  private fun reEvaluateUpdater(releases: List<OtaRelease>) {
    val updater = _uiState.value.updater
    val effectiveDevice = resolveDeviceCodename(updater.device)
    val devAliasSet = aliasesForDevice(updater.device)
    val devAliases = devAliasSet.toList()
    val selectedTrack = updater.channelFilter
    val trackAvailability =
      BetaProgramManager.computeTrackAvailability(
        releases = releases,
        device = effectiveDevice,
        region = updater.region,
        aliases = devAliases,
        trackControls = updater.trackControls,
      )

    // Keep Early Access open (no application) unless explicitly locked in Admin;
    // keep Closed Beta & CB isolated and require approval / allowlist.
    val visibleReleases =
      BetaProgramManager.filterPublicOrApprovedReleases(
        releases = releases,
        selectedTrack = selectedTrack,
        device = effectiveDevice,
        region = updater.region,
        applicantEmail = updater.applicantEmail,
        applications = updater.applications,
        aliases = devAliases,
        trackControls = updater.trackControls,
        userHandle = updater.applicantHandle,
      )

    if (selectedTrack == ReleaseChannel.STAGED && !trackAvailability.earlyAccessOpen) {
      _uiState.update {
        it.copy(
          updater =
            it.updater.copy(
              resolution =
                UpdateResolution.NoUpdateAvailable(
                  reason = "Early Access is not open for this phone right now.",
                  trace = emptyList(),
                )
            )
        )
      }
      return
    }

    if (BetaProgramManager.isApplicationRequired(selectedTrack) && selectedTrack != null) {
      val trackOpen = trackAvailability.isTrackOpen(selectedTrack)
      val approved =
        BetaProgramManager.isUserApprovedForTrack(
          applications = updater.applications,
          track = selectedTrack,
          device = effectiveDevice,
          region = updater.region,
          applicantEmail = updater.applicantEmail,
          aliases = devAliases,
          trackControls = updater.trackControls,
          userHandle = updater.applicantHandle,
        )
      val trackDisplayName = if (selectedTrack == ReleaseChannel.BETA) "Closed Beta" else selectedTrack.label
      if (!trackOpen) {
        _uiState.update {
          it.copy(
            updater =
              it.updater.copy(
                resolution =
                  UpdateResolution.NoUpdateAvailable(
                    reason = "$trackDisplayName is locked right now.",
                    trace = emptyList(),
                  )
              )
          )
        }
        return
      }
      if (!approved) {
        val matchingApp =
          BetaProgramManager.findMatchingApplication(
            applications = updater.applications,
            track = selectedTrack,
            device = effectiveDevice,
            region = updater.region,
            applicantEmail = updater.applicantEmail,
            aliases = devAliases,
            userHandle = updater.applicantHandle,
          )
        val gatingMsg =
          when (matchingApp?.status) {
            BetaApplicationStatus.PENDING ->
              "Your $trackDisplayName application is pending approval. Downloads stay locked until approved."
            BetaApplicationStatus.REVOKED ->
              "Your $trackDisplayName access has been revoked. Downloads are locked."
            BetaApplicationStatus.DECLINED ->
              "Your $trackDisplayName application was not approved for this round."
            else ->
              "$trackDisplayName requires an approved application before downloads unlock."
          }
        _uiState.update {
          it.copy(
            updater =
              it.updater.copy(
                resolution =
                  UpdateResolution.NoUpdateAvailable(
                    reason = gatingMsg,
                    trace = emptyList(),
                  )
              )
          )
        }
        return
      }
    }

    val effectiveChannelForResolver =
      when (selectedTrack) {
        ReleaseChannel.STAGED, ReleaseChannel.BETA -> selectedTrack
        else -> ReleaseChannel.STABLE
      }

    val baseResolution =
      OtaResolver.resolve(
        releases = visibleReleases,
        device = effectiveDevice,
        region = updater.region,
        currentIncremental = updater.currentIncremental,
        channelFilter = effectiveChannelForResolver,
        clientBucket = updater.clientBucket,
        deviceContext = updater.toDeviceQueryContext(),
        deviceAliases = devAliasSet,
      )

    // When /user checks updates without requiring a user-entered Build ID, surface the latest
    // active eligible Full/Incremental ROM if incremental-chain matching did not find a better delta
    // and the build is not explicitly halted, scheduled, or outside its rollout slab.
    val aliases = devAliasSet + effectiveDevice
    val cleanRegion = updater.region.trim().lowercase(Locale.US)
    val nowMillis = System.currentTimeMillis()
    val deviceCtx = updater.toDeviceQueryContext()
    val eligibleActiveReleases =
      visibleReleases
        .filter { rel ->
          val expiresMillis = OtaResolver.parseIsoMillis(rel.expiresAt)
          val notExpired = expiresMillis == null || nowMillis < expiresMillis
          val publishMillis =
            if (rel.scheduleMode == ScheduleMode.SCHEDULED || rel.status == ReleaseStatus.SCHEDULED) {
              OtaResolver.parseIsoMillis(rel.publishAt)
            } else null
          val published = publishMillis == null || nowMillis >= publishMillis
          !rel.halted &&
            rel.status == ReleaseStatus.ACTIVE &&
            OtaJsonCodec.isUserDownloadAvailable(rel) &&
            notExpired &&
            published &&
            (aliases.any { a -> a.equals(rel.device.trim(), ignoreCase = true) } || rel.device.isBlank()) &&
            rel.region.trim().equals(cleanRegion, ignoreCase = true) &&
            (effectiveChannelForResolver == null || rel.channel == effectiveChannelForResolver) &&
            rel.rolloutSlab.containsBucket(updater.clientBucket) &&
            OtaResolver.evaluateOemCompatibility(rel, cleanRegion, deviceCtx).blockerReason == null
        }
        .sortedByDescending { it.toIncremental.toIntOrNull() ?: 0 }

    val rawResolution =
      if (baseResolution is UpdateResolution.NoUpdateAvailable && eligibleActiveReleases.isNotEmpty()) {
        val fullCandidate = eligibleActiveReleases.firstOrNull { it.packageType == PackageType.FULL }
        val incCandidate = eligibleActiveReleases.firstOrNull { it.packageType == PackageType.INCREMENTAL }
        val primary = fullCandidate ?: incCandidate ?: eligibleActiveReleases.first()
        val altFull = if (primary.packageType == PackageType.INCREMENTAL) fullCandidate else null
        val oemEval = OtaResolver.evaluateOemCompatibility(primary, cleanRegion, deviceCtx)
        UpdateResolution.UpdateAvailable(
          primaryRelease = primary,
          alternateFullRelease = altFull,
          matchReason =
            "Published ${primary.packageType.badgeLabel} release (${primary.fromIncremental} -> ${primary.toIncremental}) ready for download.",
          oemDiagnostics = oemEval.checks,
          trace = baseResolution.trace,
        )
      } else {
        baseResolution
      }

    val resolution =
      OtaIntegrityGuard.guardUserDownloadResolution(
        resolution = rawResolution,
        clientBucket = updater.clientBucket,
      )

    _uiState.update { it.copy(updater = it.updater.copy(resolution = resolution)) }

    diagnosticLogger.record(
      step = "RESOLUTION_GATE",
      snippet =
        "channel=${effectiveChannelForResolver.label}, currBuild=${updater.currentIncremental.ifBlank { "<blank>" }}, " +
          "bucket=${updater.clientBucket}%, visible=${visibleReleases.size}/${releases.size}, " +
          "outcome=${resolution::class.simpleName}",
      failureReason =
        when (resolution) {
          is UpdateResolution.BuildHalted -> resolution.reasonSummary
          is UpdateResolution.NoUpdateAvailable -> resolution.reason
          is UpdateResolution.StagedNotInSlab -> resolution.reasonSummary
          is UpdateResolution.ScheduledComingSoon -> resolution.reasonSummary
          else -> ""
        },
      severity =
        when (resolution) {
          is UpdateResolution.UpdateAvailable -> DiagnosticSeverity.OK
          is UpdateResolution.BuildHalted -> DiagnosticSeverity.ERROR
          is UpdateResolution.UpToDate -> DiagnosticSeverity.INFO
          else -> DiagnosticSeverity.WARN
        },
    )

    if (resolution is UpdateResolution.UpdateAvailable) {
      if (resolution.primaryRelease.packageType == PackageType.INCREMENTAL) {
        downloadManager.attachCandidate(resolution.primaryRelease)
        resolution.alternateFullRelease?.let { downloadManager.attachCandidate(it) }
      } else {
        downloadManager.attachCandidate(resolution.primaryRelease)
        eligibleActiveReleases
          .firstOrNull {
            it.packageType == PackageType.INCREMENTAL &&
              OtaIntegrityGuard.validateReleaseForUserDownload(
                release = it,
                clientBucket = updater.clientBucket,
              ) is IntegrityCheckResult.Valid
          }
          ?.let { downloadManager.attachCandidate(it) }
      }
    }
  }

  private fun buildRawKey(config: GitHubConfig, path: String): String =
    gitHubClient.buildRawFileUrl(config, path)

  fun startOrResumeDownload(release: OtaRelease) {
    val updater = _uiState.value.updater
    if (BetaProgramManager.isApplicationRequired(release.channel)) {
      if (release.channel == ReleaseChannel.CB) {
        emitMessage("Closed Beta (CB) builds are managed in Developer Mode only.")
        return
      }
      val effectiveDev = resolveDeviceCodename(updater.device).ifBlank { release.device }
      val approved =
        BetaProgramManager.isUserApprovedForTrack(
          applications = updater.applications,
          track = release.channel,
          device = effectiveDev,
          region = updater.region.ifBlank { release.region },
          applicantEmail = updater.applicantEmail,
          aliases = aliasesForDevice(updater.device).toList(),
        )
      if (!approved) {
        openBetaApplicationForm(release.channel)
        emitMessage("Apply for ${release.channel.label} and wait for developer approval to download.")
        return
      }
    }
    val guardCheck = OtaIntegrityGuard.validateReleaseForUserDownload(release)
    if (guardCheck is IntegrityCheckResult.Blocked) {
      _uiState.update {
        it.copy(
          updater =
            it.updater.copy(
              resolution =
                UpdateResolution.BuildHalted(
                  haltedReleases = listOf(release),
                  statusLabel = guardCheck.statusLabel,
                  reasonSummary = guardCheck.reason,
                  trace = emptyList(),
                )
            )
        )
      }
      emitMessage(guardCheck.reason)
      return
    }
    val wifiRequired =
      release.networkPolicy == NetworkPolicy.WIFI_ONLY || _uiState.value.wifiOnlyDownloads
    if (wifiRequired && !updater.isWifiConnected) {
      emitMessage(
        if (_uiState.value.wifiOnlyDownloads && release.networkPolicy != NetworkPolicy.WIFI_ONLY) {
          com.example.ui.i18n.OtaLocalization.forLocale(
            com.example.ui.i18n.AppLocale.fromCode(_uiState.value.userLocaleCode)
          ).downloadWifiOnlyBlockedMsg
        } else {
          "Download blocked: release requires Wi-Fi Only connection."
        }
      )
      return
    }
    if (updater.batteryPercent < release.batteryMinPercent) {
      emitMessage(
        "Download blocked: battery ${updater.batteryPercent}% is below required ${release.batteryMinPercent}%."
      )
      return
    }
    downloadManager.startOrResume(release)
  }

  fun pauseDownload(type: PackageType) = downloadManager.pause(type)

  fun cancelDownload(type: PackageType) = downloadManager.cancel(type)

  fun verifyDownloaded(type: PackageType) = downloadManager.verifyDownloadedFile(type)

  fun verifyLocalFile(type: PackageType, uri: Uri, release: OtaRelease) =
    downloadManager.verifyLocalUri(type, uri, release)

  fun exportDownloadedPackage(type: PackageType, allowMismatchExport: Boolean = false) {
    viewModelScope.launch {
      val res = downloadManager.exportPackageToPublicDownloads(type, allowMismatchExport)
      res.fold(
        onSuccess = { path ->
          _uiState.update { it.copy(updater = it.updater.copy(pendingMismatchExportType = null)) }
          emitMessage("Exported ROM ZIP to $path")
        },
        onFailure = { err ->
          if (err is MismatchExportBlockedException) {
            _uiState.update { it.copy(updater = it.updater.copy(pendingMismatchExportType = type)) }
          } else {
            emitMessage("Export failed: ${err.message ?: "Error"}")
          }
        },
      )
    }
  }

  fun dismissMismatchExportPrompt() {
    _uiState.update { it.copy(updater = it.updater.copy(pendingMismatchExportType = null)) }
  }

  fun confirmMismatchExport() {
    val targetType = _uiState.value.updater.pendingMismatchExportType ?: return
    exportDownloadedPackage(targetType, allowMismatchExport = true)
  }

  fun refreshLocalPackages() {
    val files = downloadManager.listLocalPackages()
    _uiState.update { it.copy(updater = it.updater.copy(localPackages = files)) }
  }

  fun deleteLocalPackage(fileName: String) {
    val deleted = downloadManager.deleteLocalPackage(fileName)
    refreshLocalPackages()
    emitMessage(if (deleted) "Deleted $fileName" else "Unable to delete $fileName")
  }

  fun clearDownloadedPackages(includePartial: Boolean) {
    val count = downloadManager.clearDownloadedPackages(includePartial)
    refreshLocalPackages()
    emitMessage(
      if (count > 0) "Cleared $count local package file(s)"
      else "No local packages matched cleanup criteria"
    )
  }

  fun saveReadOnlyFeedToken(token: String) {
    touchDeveloperActivity()
    val clean = token.trim()
    viewModelScope.launch {
      runCatching { configStore.saveReadOnlyToken(clean) }.fold(
        onSuccess = {
          _uiState.update {
            it.copy(
              admin =
                it.admin.copy(
                  readOnlyTokenInput = clean,
                  hasSavedReadOnlyToken = clean.isNotBlank(),
                )
            )
          }
          emitMessage(
            if (clean.isNotBlank()) "Read-only feed token encrypted & saved"
            else "Read-only feed token cleared (using CDN raw feed)"
          )
        },
        onFailure = { err ->
          emitMessage("Failed encrypting read-only token: ${err.message ?: "Keystore unavailable"}")
        },
      )
    }
  }

  // -------------------- DEVELOPER: CONNECTION & REGISTRY SYNC --------------------

  fun updateTokenInput(token: String) {
    touchDeveloperActivity()
    _uiState.update { it.copy(admin = it.admin.copy(tokenInput = token)) }
  }

  fun toggleShowToken() {
    touchDeveloperActivity()
    _uiState.update { it.copy(admin = it.admin.copy(showToken = !it.admin.showToken)) }
  }

  fun saveToken() {
    touchDeveloperActivity()
    val token = _uiState.value.admin.tokenInput.trim()
    viewModelScope.launch {
      runCatching { configStore.saveToken(token) }.fold(
        onSuccess = {
          _uiState.update { it.copy(admin = it.admin.copy(hasSavedToken = token.isNotBlank())) }
          emitMessage(
            if (token.isNotBlank()) "PAT encrypted via Android Keystore and saved locally"
            else "Token cleared"
          )
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              admin =
                it.admin.copy(
                  syncErrorMessage = "Failed encrypting PAT: ${err.message ?: "Keystore unavailable"}"
                )
            )
          }
          emitMessage("Failed saving encrypted PAT: ${err.message ?: "Keystore error"}")
        },
      )
    }
  }

  fun clearToken() {
    touchDeveloperActivity()
    viewModelScope.launch {
      configStore.clearToken()
      _uiState.update {
        it.copy(
          admin = it.admin.copy(tokenInput = "", hasSavedToken = false, connectionStatus = null)
        )
      }
      emitMessage("GitHub Personal Access Token removed")
    }
  }

  fun testGitHubConnection() {
    touchDeveloperActivity()
    val config = _uiState.value.gitHubConfig
    val token = _uiState.value.admin.tokenInput.trim()
    viewModelScope.launch {
      try {
        _uiState.update { it.copy(admin = it.admin.copy(isTestingConnection = true)) }
        val status = gitHubClient.testConnection(config, token)
        _uiState.update {
          it.copy(admin = it.admin.copy(isTestingConnection = false, connectionStatus = status))
        }
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isTestingConnection = false)) }
      }
    }
  }

  fun upsertDevice(entry: DeviceRegistryEntry) {
    touchDeveloperActivity()
    val cleanCode = entry.codename.trim().lowercase()
    if (cleanCode.isEmpty()) return
    val normalized = entry.copy(codename = cleanCode)
    val updated =
      _uiState.value.admin.devices
        .filterNot { it.codename.equals(cleanCode, ignoreCase = true) }
        .plus(normalized)
    _uiState.update {
      it.copy(
        admin =
          it.admin.copy(
            devices = updated,
            removedDeviceCodenames = it.admin.removedDeviceCodenames - cleanCode,
            hasLocalRegistryEdits = true,
          )
      )
    }
    viewModelScope.launch { configStore.saveDeviceRegistryJson(SecureConfigStore.encodeDevices(updated)) }
    emitMessage("Saved device '$cleanCode'")
  }

  fun removeDevice(codename: String) {
    permanentlyDeleteDevice(codename, deleteRemoteManifests = false)
  }

  fun permanentlyDeleteDevice(codename: String, deleteRemoteManifests: Boolean = true) {
    touchDeveloperActivity()
    val cleanCode = codename.trim().lowercase(Locale.US)
    if (cleanCode.isEmpty()) return
    val actionKey = "purge_device:$cleanCode"
    if (!idempotencyGuard.tryAcquire(actionKey)) return

    val existingLabel =
      _uiState.value.admin.devices.firstOrNull { it.codename.equals(cleanCode, ignoreCase = true) }?.displayName
        ?.ifBlank { cleanCode } ?: cleanCode
    val deletedAt = currentUtcIso()
    val matchingManifests =
      _uiState.value.admin.stagedManifests.filter { (_, m) -> m.device.equals(cleanCode, ignoreCase = true) }
    gitHubClient.evictCacheForDevice(cleanCode)
    val newTombstones = buildList {
      add(
        TombstoneRecord(
          id = cleanCode,
          entityType = DeletedEntityType.DEVICE,
          label = "$existingLabel ($cleanCode)",
          deletedAt = deletedAt,
          syncedToRepo = false,
        )
      )
      matchingManifests.keys.forEach { path ->
        gitHubClient.evictCacheMatchingPath(path)
        add(
          TombstoneRecord(
            id = path,
            entityType = DeletedEntityType.MANIFEST,
            label = path,
            deletedAt = deletedAt,
            syncedToRepo = false,
          )
        )
      }
    }
    val updatedDevices = _uiState.value.admin.devices.filterNot { it.codename.equals(cleanCode, ignoreCase = true) }
    val updatedManifests = _uiState.value.admin.stagedManifests - matchingManifests.keys
    val remainingApps = _uiState.value.admin.applications.filterNot { it.device.equals(cleanCode, ignoreCase = true) }
    val mergedTombstones = BetaProgramManager.mergeTombstones(_uiState.value.admin.tombstones, newTombstones)
    val nextDeletedIds = _uiState.value.admin.deletedIds + newTombstones.map { it.normalizedId() }
    val nextRemovedDevices = _uiState.value.admin.removedDeviceCodenames + cleanCode
    val nextEpoch = _uiState.value.admin.purgeEpoch + 1L

    val prevUpdaterDevice = _uiState.value.updater.device
    var nextPersistedDevice = prevUpdaterDevice
    val nextUpdaterRegionForSave = _uiState.value.updater.region
    val nextUpdaterIncForSave = _uiState.value.updater.currentIncremental
    _uiState.update { state ->
      val deviceWasSelected = state.updater.device.equals(cleanCode, ignoreCase = true)
      val nextUpdaterDevice = if (deviceWasSelected) "" else state.updater.device
      nextPersistedDevice = nextUpdaterDevice
      val nextBuilderDevice =
        if (state.admin.builder.device.equals(cleanCode, ignoreCase = true)) {
          updatedDevices.firstOrNull()?.codename.orEmpty()
        } else state.admin.builder.device
      val nextInspectorDevice =
        if (state.admin.inspector.device.equals(cleanCode, ignoreCase = true)) {
          updatedDevices.firstOrNull()?.codename.orEmpty()
        } else state.admin.inspector.device
      state.copy(
        updater =
          state.updater.copy(
            device = nextUpdaterDevice,
            applications = remainingApps,
            resolution = if (deviceWasSelected) null else state.updater.resolution,
            fetchedReleases = if (deviceWasSelected) emptyList() else state.updater.fetchedReleases,
            userDownloadPackages = if (deviceWasSelected) emptyList() else state.updater.userDownloadPackages,
          ),
        admin =
          state.admin.copy(
            devices = updatedDevices,
            stagedManifests = updatedManifests,
            applications = remainingApps,
            activeManifestPath =
              if (state.admin.activeManifestPath in matchingManifests.keys) updatedManifests.keys.firstOrNull()
              else state.admin.activeManifestPath,
            removedDeviceCodenames = nextRemovedDevices,
            tombstones = mergedTombstones,
            deletedIds = nextDeletedIds,
            purgeEpoch = nextEpoch,
            hasLocalRegistryEdits = true,
            builder = state.admin.builder.copy(device = nextBuilderDevice),
            inspector = state.admin.inspector.copy(device = nextInspectorDevice),
            syncBannerMessage = "Purged '$cleanCode' (epoch #$nextEpoch). Local residue cleared & tombstone guard saved.",
          )
      )
    }
    viewModelScope.launch {
      try {
        val persistedEpoch = configStore.bumpPurgeEpoch()
        val clearedSlices = configStore.purgeLocalResidueForDevice(cleanCode) + "memory_cache"
        if (!nextPersistedDevice.equals(prevUpdaterDevice, ignoreCase = true)) {
          configStore.saveUpdaterContext(nextPersistedDevice, nextUpdaterRegionForSave, nextUpdaterIncForSave)
        }
        configStore.saveDeviceRegistryJson(SecureConfigStore.encodeDevices(updatedDevices))
        configStore.saveTombstones(mergedTombstones)
        configStore.saveStagedDrafts(updatedManifests)
        configStore.saveBetaApplications(remainingApps)
        var remoteStatus = "Local purge only (Read-Only / Token Not Set)"
        if (deleteRemoteManifests) {
          val cfg = _uiState.value.gitHubConfig
          val token = _uiState.value.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
          if (cfg.isValidRepoConfig() && token.isNotBlank()) {
            var allOk = true
            matchingManifests.forEach { (path, manifest) ->
              val res = gitHubClient.deleteContentsFile(cfg, path, manifest.remoteSha, "Purge device manifest $path", token)
              if (res !is GitHubCommitResult.Success) allOk = false
            }
            // Remove device entry from remote registry catalog too so zero remote residue remains.
            val regPath = cfg.registryPath()
            val remoteReg = gitHubClient.fetchRawContentsAtPath(cfg, regPath, token, parseAsReleases = false).getOrNull()
            if (remoteReg != null && remoteReg.existedOnGitHub) {
              val parsed = OtaJsonCodec.parseRegistry(remoteReg.rawJson).getOrNull()
              if (parsed != null) {
                val (rDevs, rRegs) = parsed
                val filteredRemoteDevs = rDevs.filterNot { it.codename.equals(cleanCode, ignoreCase = true) }
                val remoteDeleted = OtaJsonCodec.parseRegistryDeletedIds(remoteReg.rawJson) + cleanCode
                val updatedRegJson = OtaJsonCodec.serializeRegistry(filteredRemoteDevs, rRegs, deletedIds = remoteDeleted)
                val regRes =
                  gitHubClient.commitContentsFile(
                    config = cfg,
                    path = regPath,
                    jsonContent = updatedRegJson,
                    sha = remoteReg.sha,
                    commitMessage = "Purge device '$cleanCode' (epoch #$persistedEpoch)",
                    token = token,
                  )
                if (regRes !is GitHubCommitResult.Success) allOk = false
              }
            }
            if (allOk) {
              val syncedSet = newTombstones.map { it.normalizedId() }.toSet()
              val updatedT =
                _uiState.value.admin.tombstones.map {
                  if (it.normalizedId() in syncedSet) it.copy(syncedToRepo = true) else it
                }
              _uiState.update { it.copy(admin = it.admin.copy(tombstones = updatedT)) }
              configStore.saveTombstones(updatedT)
              remoteStatus = "Remote purge verified (epoch #$persistedEpoch)"
            } else {
              remoteStatus = "Partial remote purge; tombstone guard active"
            }
          }
        }
        val receipt =
          com.example.data.model.PurgeReceipt.createRedacted(
            entityKind = "DEVICE",
            targetLabel = existingLabel,
            remotePurgeStatus = remoteStatus,
            purgeEpoch = persistedEpoch,
            clearedLocalSlices = clearedSlices,
            timestampUtc = deletedAt,
          )
        val nextReceipts = (listOf(receipt) + _uiState.value.admin.purgeReceipts).take(25)
        _uiState.update {
          it.copy(admin = it.admin.copy(purgeEpoch = persistedEpoch, purgeReceipts = nextReceipts))
        }
        configStore.savePurgeReceipts(nextReceipts)
      } finally {
        idempotencyGuard.release(actionKey)
      }
    }
    logAdminActivity("Purged device", cleanCode, isWarning = true)
    emitMessage("Purged '$cleanCode'. Review receipt in Deleted / Restore.")
  }

  fun permanentlyDeleteManifest(path: String) {
    touchDeveloperActivity()
    val cleanPath = path.trim().trimStart('/')
    if (cleanPath.isEmpty()) return
    val actionKey = "purge_manifest:$cleanPath"
    if (!idempotencyGuard.tryAcquire(actionKey)) return
    val targetManifest = _uiState.value.admin.stagedManifests[cleanPath]
    val deletedAt = currentUtcIso()
    val tombstone =
      TombstoneRecord(
        id = cleanPath,
        entityType = DeletedEntityType.MANIFEST,
        label = cleanPath,
        deletedAt = deletedAt,
        syncedToRepo = false,
      )
    gitHubClient.evictCacheMatchingPath(cleanPath)
    val updatedManifests = _uiState.value.admin.stagedManifests - cleanPath
    val mergedTombstones = BetaProgramManager.mergeTombstones(_uiState.value.admin.tombstones, listOf(tombstone))
    val nextDeletedIds = _uiState.value.admin.deletedIds + tombstone.normalizedId()
    val nextEpoch = _uiState.value.admin.purgeEpoch + 1L
    _uiState.update { state ->
      state.copy(
        admin =
          state.admin.copy(
            stagedManifests = updatedManifests,
            activeManifestPath =
              if (state.admin.activeManifestPath == cleanPath) updatedManifests.keys.firstOrNull()
              else state.admin.activeManifestPath,
            tombstones = mergedTombstones,
            deletedIds = nextDeletedIds,
            purgeEpoch = nextEpoch,
            syncBannerMessage = "Deleted manifest (epoch #$nextEpoch) and blocked re-sync via tombstone.",
          )
      )
    }
    viewModelScope.launch {
      try {
        val persistedEpoch = configStore.bumpPurgeEpoch()
        configStore.saveStagedDrafts(updatedManifests)
        configStore.saveTombstones(mergedTombstones)
        val cfg = _uiState.value.gitHubConfig
        val token = _uiState.value.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
        var remoteStatus = "Local purge only (Read-Only / Token Not Set)"
        if (cfg.isValidRepoConfig() && token.isNotBlank()) {
          val res = gitHubClient.deleteContentsFile(cfg, cleanPath, targetManifest?.remoteSha, "Purge $cleanPath", token)
          if (res is GitHubCommitResult.Success) {
            val updatedT =
              _uiState.value.admin.tombstones.map {
                if (it.normalizedId() == tombstone.normalizedId()) it.copy(syncedToRepo = true) else it
              }
            _uiState.update { it.copy(admin = it.admin.copy(tombstones = updatedT)) }
            configStore.saveTombstones(updatedT)
            remoteStatus = "Remote purge verified (epoch #$persistedEpoch)"
          } else {
            remoteStatus = "Remote purge pending; tombstone guard active"
          }
        }
        val receipt =
          com.example.data.model.PurgeReceipt.createRedacted(
            entityKind = "MANIFEST",
            targetLabel = targetManifest?.let { "${it.device}/${it.region}" } ?: "manifest",
            remotePurgeStatus = remoteStatus,
            purgeEpoch = persistedEpoch,
            clearedLocalSlices = listOf("staged_drafts", "memory_cache"),
            timestampUtc = deletedAt,
          )
        val nextReceipts = (listOf(receipt) + _uiState.value.admin.purgeReceipts).take(25)
        _uiState.update {
          it.copy(admin = it.admin.copy(purgeEpoch = persistedEpoch, purgeReceipts = nextReceipts))
        }
        configStore.savePurgeReceipts(nextReceipts)
      } finally {
        idempotencyGuard.release(actionKey)
      }
    }
    logAdminActivity("Purged manifest file", cleanPath, isWarning = true)
    emitMessage("Deleted manifest. Review receipt under Deleted / Restore.")
  }

  fun restoreTombstone(tombstoneId: String) {
    touchDeveloperActivity()
    val key = tombstoneId.trim().lowercase(Locale.US)
    val target = _uiState.value.admin.tombstones.firstOrNull { it.normalizedId() == key } ?: return
    val remaining = _uiState.value.admin.tombstones.filterNot { it.normalizedId() == key }
    val remainingIds = _uiState.value.admin.deletedIds - key
    val remainingRemovedDevs =
      if (target.entityType == DeletedEntityType.DEVICE) _uiState.value.admin.removedDeviceCodenames - key
      else _uiState.value.admin.removedDeviceCodenames
    val remainingRemovedRegs =
      if (target.entityType == DeletedEntityType.REGION) _uiState.value.admin.removedRegionCodes - key
      else _uiState.value.admin.removedRegionCodes
    _uiState.update { state ->
      state.copy(
        admin =
          state.admin.copy(
            tombstones = remaining,
            deletedIds = remainingIds,
            removedDeviceCodenames = remainingRemovedDevs,
            removedRegionCodes = remainingRemovedRegs,
            hasLocalRegistryEdits = true,
            syncBannerMessage = "Restored '${target.label}'. Pull or sync to re-fetch it.",
          )
      )
    }
    viewModelScope.launch { configStore.saveTombstones(remaining) }
    logAdminActivity("Restored item", target.label)
    emitMessage("Restored '${target.label}'.")
  }

  fun upsertRegion(entry: RegionRegistryEntry) {
    touchDeveloperActivity()
    val cleanCode = entry.code.trim().lowercase()
    if (cleanCode.isEmpty()) return
    val normalized = entry.copy(code = cleanCode)
    val updated =
      _uiState.value.admin.regions
        .filterNot { it.code.equals(cleanCode, ignoreCase = true) }
        .plus(normalized)
    _uiState.update {
      it.copy(
        admin =
          it.admin.copy(
            regions = updated,
            removedRegionCodes = it.admin.removedRegionCodes - cleanCode,
            hasLocalRegistryEdits = true,
          )
      )
    }
    viewModelScope.launch { configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(updated)) }
    emitMessage("Saved region '$cleanCode'")
  }

  fun toggleRegionActive(code: String) {
    touchDeveloperActivity()
    val updated =
      _uiState.value.admin.regions.map {
        if (it.code.equals(code, ignoreCase = true)) it.copy(isActive = !it.isActive) else it
      }
    _uiState.update {
      it.copy(admin = it.admin.copy(regions = updated, hasLocalRegistryEdits = true))
    }
    viewModelScope.launch { configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(updated)) }
  }

  fun removeRegion(code: String) {
    permanentlyDeleteRegion(code, deleteRemoteManifests = true)
  }

  fun permanentlyDeleteRegion(code: String, deleteRemoteManifests: Boolean = true) {
    touchDeveloperActivity()
    val cleanCode = code.trim().lowercase(Locale.US)
    if (cleanCode.isEmpty()) return
    val actionKey = "purge_region:$cleanCode"
    if (!idempotencyGuard.tryAcquire(actionKey)) return

    val deletedAt = currentUtcIso()
    val matchingManifests =
      _uiState.value.admin.stagedManifests.filter { (_, m) -> m.region.equals(cleanCode, ignoreCase = true) }
    gitHubClient.evictCacheForRegion(cleanCode)
    val regionTombstone =
      TombstoneRecord(
        id = cleanCode,
        entityType = DeletedEntityType.REGION,
        label = cleanCode.uppercase(Locale.US),
        deletedAt = deletedAt,
        syncedToRepo = false,
      )
    val newTombstones =
      listOf(regionTombstone) +
        matchingManifests.keys.map { path ->
          gitHubClient.evictCacheMatchingPath(path)
          TombstoneRecord(
            id = path,
            entityType = DeletedEntityType.MANIFEST,
            label = path,
            deletedAt = deletedAt,
            syncedToRepo = false,
          )
        }
    val updatedRegions = _uiState.value.admin.regions.filterNot { it.code.equals(cleanCode, ignoreCase = true) }
    val updatedManifests = _uiState.value.admin.stagedManifests - matchingManifests.keys
    val remainingApps = _uiState.value.admin.applications.filterNot { it.region.equals(cleanCode, ignoreCase = true) }
    val mergedTombstones = BetaProgramManager.mergeTombstones(_uiState.value.admin.tombstones, newTombstones)
    val nextDeletedIds = _uiState.value.admin.deletedIds + newTombstones.map { it.normalizedId() }
    val nextRemovedRegions = _uiState.value.admin.removedRegionCodes + cleanCode
    val nextEpoch = _uiState.value.admin.purgeEpoch + 1L

    val prevUpdaterRegion = _uiState.value.updater.region
    val curUpdaterDevice = _uiState.value.updater.device
    val curUpdaterInc = _uiState.value.updater.currentIncremental
    val fallbackRegion = updatedRegions.firstOrNull { it.isActive }?.code.orEmpty()
    val nextUpdaterRegion =
      if (prevUpdaterRegion.equals(cleanCode, ignoreCase = true)) fallbackRegion else prevUpdaterRegion
    val regionWasSelected = prevUpdaterRegion.equals(cleanCode, ignoreCase = true)

    _uiState.update { state ->
      val nextBuilderRegions =
        state.admin.builder.selectedRegions
          .filterNot { it.equals(cleanCode, ignoreCase = true) }
          .toSet()
          .ifEmpty { if (fallbackRegion.isNotBlank()) setOf(fallbackRegion) else emptySet() }
      val nextInspectorRegion =
        if (state.admin.inspector.region.equals(cleanCode, ignoreCase = true)) fallbackRegion
        else state.admin.inspector.region
      state.copy(
        updater =
          state.updater.copy(
            region = nextUpdaterRegion,
            applications = remainingApps,
            resolution = if (regionWasSelected) null else state.updater.resolution,
            fetchedReleases = if (regionWasSelected) emptyList() else state.updater.fetchedReleases,
            userDownloadPackages = if (regionWasSelected) emptyList() else state.updater.userDownloadPackages,
          ),
        admin =
          state.admin.copy(
            regions = updatedRegions,
            stagedManifests = updatedManifests,
            applications = remainingApps,
            activeManifestPath =
              if (state.admin.activeManifestPath in matchingManifests.keys) updatedManifests.keys.firstOrNull()
              else state.admin.activeManifestPath,
            removedRegionCodes = nextRemovedRegions,
            tombstones = mergedTombstones,
            deletedIds = nextDeletedIds,
            purgeEpoch = nextEpoch,
            hasLocalRegistryEdits = true,
            builder = state.admin.builder.copy(selectedRegions = nextBuilderRegions),
            inspector = state.admin.inspector.copy(region = nextInspectorRegion),
            syncBannerMessage = "Purged region '${cleanCode.uppercase(Locale.US)}' (epoch #$nextEpoch).",
          ),
      )
    }
    viewModelScope.launch {
      try {
        val persistedEpoch = configStore.bumpPurgeEpoch()
        val clearedSlices = configStore.purgeLocalResidueForRegion(cleanCode) + "memory_cache"
        if (regionWasSelected) {
          configStore.saveUpdaterContext(curUpdaterDevice, nextUpdaterRegion, curUpdaterInc)
        }
        configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(updatedRegions))
        configStore.saveTombstones(mergedTombstones)
        configStore.saveStagedDrafts(updatedManifests)
        configStore.saveBetaApplications(remainingApps)
        var remoteStatus = "Local purge only (Read-Only / Token Not Set)"
        if (deleteRemoteManifests) {
          val cfg = _uiState.value.gitHubConfig
          val token = _uiState.value.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
          if (cfg.isValidRepoConfig() && token.isNotBlank()) {
            var allOk = true
            matchingManifests.forEach { (path, manifest) ->
              val res = gitHubClient.deleteContentsFile(cfg, path, manifest.remoteSha, "Purge region manifest $path", token)
              if (res !is GitHubCommitResult.Success) allOk = false
              val feedPath = cfg.userDownloadsPath(manifest.device, cleanCode)
              val feedSha = runCatching { gitHubClient.fetchRemoteFileSha(cfg, feedPath, token) }.getOrNull()
              if (!feedSha.isNullOrBlank()) {
                val feedRes = gitHubClient.deleteContentsFile(cfg, feedPath, feedSha, "Purge region download feed $feedPath", token)
                if (feedRes !is GitHubCommitResult.Success) allOk = false
              }
            }
            val regPath = cfg.registryPath()
            val remoteReg = gitHubClient.fetchRawContentsAtPath(cfg, regPath, token, parseAsReleases = false).getOrNull()
            if (remoteReg != null && remoteReg.existedOnGitHub) {
              val parsed = OtaJsonCodec.parseRegistry(remoteReg.rawJson).getOrNull()
              if (parsed != null) {
                val (rDevs, rRegs) = parsed
                val filteredRemoteRegs = rRegs.filterNot { it.code.equals(cleanCode, ignoreCase = true) }
                val remoteDeleted = OtaJsonCodec.parseRegistryDeletedIds(remoteReg.rawJson) + cleanCode
                val updatedRegJson = OtaJsonCodec.serializeRegistry(rDevs, filteredRemoteRegs, deletedIds = remoteDeleted)
                val regRes =
                  gitHubClient.commitContentsFile(
                    config = cfg,
                    path = regPath,
                    jsonContent = updatedRegJson,
                    sha = remoteReg.sha,
                    commitMessage = "Purge region '$cleanCode' (epoch #$persistedEpoch)",
                    token = token,
                  )
                if (regRes is GitHubCommitResult.Success) {
                  _uiState.update { it.copy(admin = it.admin.copy(registryRemoteSha = regRes.newSha)) }
                } else {
                  allOk = false
                }
              }
            }
            if (allOk) {
              val syncedSet = newTombstones.map { it.normalizedId() }.toSet()
              val updatedT =
                _uiState.value.admin.tombstones.map {
                  if (it.normalizedId() in syncedSet) it.copy(syncedToRepo = true) else it
                }
              _uiState.update { it.copy(admin = it.admin.copy(tombstones = updatedT)) }
              configStore.saveTombstones(updatedT)
              remoteStatus = "Remote purge verified (epoch #$persistedEpoch)"
            } else {
              remoteStatus = "Partial remote purge; tombstone guard active"
            }
          }
        }
        val receipt =
          com.example.data.model.PurgeReceipt.createRedacted(
            entityKind = "REGION",
            targetLabel = cleanCode.uppercase(Locale.US),
            remotePurgeStatus = remoteStatus,
            purgeEpoch = persistedEpoch,
            clearedLocalSlices = clearedSlices,
            timestampUtc = deletedAt,
          )
        val nextReceipts = (listOf(receipt) + _uiState.value.admin.purgeReceipts).take(25)
        _uiState.update {
          it.copy(admin = it.admin.copy(purgeEpoch = persistedEpoch, purgeReceipts = nextReceipts))
        }
        configStore.savePurgeReceipts(nextReceipts)
      } finally {
        idempotencyGuard.release(actionKey)
      }
    }
    logAdminActivity("Purged region", cleanCode.uppercase(Locale.US), isWarning = true)
    emitMessage("Purged region '${cleanCode.uppercase(Locale.US)}'. Receipt saved in Deleted / Restore.")
  }

  fun pullRegistryFromGitHub() {
    touchDeveloperActivity()
    val config = _uiState.value.gitHubConfig
    if (!config.isValidRepoConfig()) {
      emitMessage("Configure GitHub Owner, Repo, and Branch first")
      return
    }
    val token = _uiState.value.admin.tokenInput.trim()
    val path = config.registryPath()

    viewModelScope.launch {
      try {
        _uiState.update {
          it.copy(
            admin =
              it.admin.copy(
                isSyncingGitHub = true,
                syncErrorMessage = null,
                syncErrorHint = null,
                syncBannerMessage = null,
              )
          )
        }
        val res = gitHubClient.fetchRawContentsAtPath(config, path, token, parseAsReleases = false)
        res.fold(
          onSuccess = { fetched ->
            if (!fetched.existedOnGitHub) {
              _uiState.update {
                it.copy(
                  admin =
                    it.admin.copy(
                      isSyncingGitHub = false,
                      registryRemoteSha = null,
                      syncBannerMessage = "$path not found yet on GitHub. Push Registry to create it.",
                    )
                )
              }
            } else {
              val parsed = OtaJsonCodec.parseRegistry(fetched.rawJson)
              parsed.fold(
                onSuccess = { (devs, regs) ->
                  val remoteDeleted = OtaJsonCodec.parseRegistryDeletedIds(fetched.rawJson)
                  val allDeleted = _uiState.value.admin.deletedIds +
                    _uiState.value.admin.removedDeviceCodenames.map { it.trim().lowercase(Locale.US) } +
                    _uiState.value.admin.removedRegionCodes.map { it.trim().lowercase(Locale.US) } +
                    remoteDeleted
                  val filteredDevs = devs.filterNot { it.codename.trim().lowercase(Locale.US) in allDeleted }
                  val finalRegs = regs.filterNot { it.code.trim().lowercase(Locale.US) in allDeleted }
                  val fallbackReg = finalRegs.firstOrNull { it.isActive }?.code.orEmpty()
                  configStore.saveDeviceRegistryJson(SecureConfigStore.encodeDevices(filteredDevs))
                  configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(finalRegs))
                  _uiState.update { state ->
                    val nextUpdaterRegion =
                      if (state.updater.region.trim().lowercase(Locale.US) in allDeleted) fallbackRegion(finalRegs)
                      else state.updater.region
                    val nextBuilderRegions =
                      state.admin.builder.selectedRegions
                        .filterNot { it.trim().lowercase(Locale.US) in allDeleted }
                        .toSet()
                        .ifEmpty { if (fallbackReg.isNotBlank()) setOf(fallbackReg) else emptySet() }
                    val nextInspectorRegion =
                      if (state.admin.inspector.region.trim().lowercase(Locale.US) in allDeleted) fallbackReg
                      else state.admin.inspector.region
                    state.copy(
                      updater = state.updater.copy(region = nextUpdaterRegion),
                      admin =
                        state.admin.copy(
                          isSyncingGitHub = false,
                          devices = filteredDevs,
                          regions = finalRegs,
                          registryRemoteSha = fetched.sha,
                          deletedIds = allDeleted,
                          hasLocalRegistryEdits = false,
                          builder = state.admin.builder.copy(selectedRegions = nextBuilderRegions),
                          inspector = state.admin.inspector.copy(region = nextInspectorRegion),
                          syncErrorMessage = null,
                          syncErrorHint = null,
                          syncBannerMessage =
                            "Pulled ${filteredDevs.size} devices & ${finalRegs.size} regions from $path (${allDeleted.size} tombstone(s) respected).",
                        )
                    )
                  }
                },
                onFailure = { err ->
                  _uiState.update {
                    it.copy(
                      admin =
                        it.admin.copy(
                          isSyncingGitHub = false,
                          syncErrorMessage = "Failed parsing $path: ${err.message}",
                        )
                    )
                  }
                },
              )
            }
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isSyncingGitHub = false,
                    syncErrorMessage = err.message ?: "Failed pulling $path",
                  )
              )
            }
          },
        )
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isSyncingGitHub = false)) }
      }
    }
  }

  fun pushRegistryToGitHub() {
    touchDeveloperActivity()
    val config = _uiState.value.gitHubConfig
    val admin = _uiState.value.admin

    viewModelScope.launch {
      try {
        val savedPat = configStore.loadToken().trim()
        if (!admin.hasSavedToken || savedPat.isBlank()) {
          _uiState.update {
            it.copy(
              admin =
                it.admin.copy(
                  syncErrorMessage = "Write action blocked: save a Fine-Grained PAT first.",
                  syncErrorHint =
                    "GitHub write commits strictly require a saved PAT with 'Contents: Read and write' permission.",
                )
            )
          }
          return@launch
        }

        val path = config.registryPath()
        _uiState.update {
          it.copy(
            admin =
              it.admin.copy(
                isSyncingGitHub = true,
                syncErrorMessage = null,
                syncErrorHint = null,
                syncBannerMessage = null,
              )
          )
        }

        val remoteFetch = gitHubClient.fetchRawContentsAtPath(config, path, savedPat, parseAsReleases = false)
        val remoteResult =
          remoteFetch.getOrElse { err ->
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isSyncingGitHub = false,
                    syncErrorMessage = err.message ?: "Failed syncing $path before push.",
                    syncErrorHint =
                      "Push aborted to prevent wiping existing remote devices/regions. Check connectivity and retry.",
                  )
              )
            }
            return@launch
          }

        var mergedDevices = admin.devices
        var mergedRegions = admin.regions
        var allDeletedIds =
          admin.deletedIds +
            admin.removedDeviceCodenames.map { it.trim().lowercase(Locale.US) } +
            admin.removedRegionCodes.map { it.trim().lowercase(Locale.US) }
        if (remoteResult.existedOnGitHub) {
          allDeletedIds = allDeletedIds + OtaJsonCodec.parseRegistryDeletedIds(remoteResult.rawJson)
          val parsedRemote = OtaJsonCodec.parseRegistry(remoteResult.rawJson).getOrNull()
          if (parsedRemote != null) {
            val (remoteDevs, remoteRegs) = parsedRemote
            val merged =
              ManifestSyncMerger.mergeRegistry(
                remoteDevices = remoteDevs,
                localDevices = admin.devices,
                removedDeviceCodenames = allDeletedIds,
                remoteRegions = remoteRegs,
                localRegions = admin.regions,
                removedRegionCodes = admin.removedRegionCodes + allDeletedIds,
              )
            mergedDevices = merged.devices
            mergedRegions = merged.regions
          }
        }

        configStore.saveDeviceRegistryJson(SecureConfigStore.encodeDevices(mergedDevices))
        configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(mergedRegions))

        val payloadJson = OtaJsonCodec.serializeRegistry(mergedDevices, mergedRegions, allDeletedIds)

        when (
          val res =
            gitHubClient.commitContentsFile(
              config = config,
              path = path,
              jsonContent = payloadJson,
              sha = if (remoteResult.existedOnGitHub) remoteResult.sha else null,
              commitMessage =
                "Update device & region registry (${mergedDevices.size} devices, ${mergedRegions.size} regions) [skip ci]",
              token = savedPat,
              autoResolveSha = false,
            )
        ) {
          is GitHubCommitResult.Success -> {
            val syncedTombstones =
              admin.tombstones.map {
                if ((it.entityType == DeletedEntityType.DEVICE || it.entityType == DeletedEntityType.REGION) &&
                  it.normalizedId() in allDeletedIds
                ) it.copy(syncedToRepo = true)
                else it
              }
            configStore.saveTombstones(syncedTombstones)
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isSyncingGitHub = false,
                    devices = mergedDevices,
                    regions = mergedRegions,
                    registryRemoteSha = res.newSha,
                    tombstones = syncedTombstones,
                    deletedIds = allDeletedIds,
                    hasLocalRegistryEdits = false,
                    syncBannerMessage =
                      if (remoteResult.existedOnGitHub)
                        "Merged & committed $path to ${config.branch} (${mergedDevices.size} devices, ${mergedRegions.size} regions)."
                      else
                        "Created $path on ${config.branch} (${mergedDevices.size} devices, ${mergedRegions.size} regions).",
                  )
              )
            }
          }
          is GitHubCommitResult.ShaConflict -> {
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isSyncingGitHub = false,
                    syncErrorMessage = res.message,
                    syncErrorHint = "Remote registry updated concurrently. Tap Push Registry again to merge and commit.",
                  )
              )
            }
          }
          is GitHubCommitResult.Failure -> {
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isSyncingGitHub = false,
                    syncErrorMessage = "HTTP ${res.httpCode}: ${res.message}",
                    syncErrorHint = res.hint,
                  )
              )
            }
          }
        }
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isSyncingGitHub = false)) }
      }
    }
  }

  // -------------------- DEVELOPER: RELEASE BUILDER, CLONE & AUTO-DIGEST --------------------

  fun updateBuilder(transform: (ReleaseBuilderState) -> ReleaseBuilderState) {
    touchDeveloperActivity()
    _uiState.update { state ->
      state.copy(admin = state.admin.copy(builder = transform(state.admin.builder)))
    }
  }

  fun selectBuilderDevice(codenameOrAlias: String) {
    val resolved = resolveDeviceCodename(codenameOrAlias)
    val entry = findRegisteredDevice(codenameOrAlias)
    updateBuilder { b ->
      b.copy(
        device = resolved,
        carrierSku = b.carrierSku.ifBlank { entry?.defaultCarrierSku.orEmpty() },
        hardwareRevision = b.hardwareRevision.ifBlank { entry?.defaultHardwareRevision.orEmpty() },
        nvId = b.nvId.ifBlank { entry?.defaultNvId.orEmpty() },
        bootloaderStatus =
          if (b.bootloaderStatus == BootloaderRequirement.ANY && entry != null) {
            entry.defaultBootloaderStatus
          } else {
            b.bootloaderStatus
          },
      )
    }
  }

  fun toggleBuilderRegion(regionCode: String) {
    val clean = regionCode.trim().lowercase()
    if (clean.isEmpty()) return
    updateBuilder { b ->
      val next =
        if (clean in b.selectedRegions) b.selectedRegions - clean
        else b.selectedRegions + clean
      b.copy(selectedRegions = next)
    }
  }

  fun updateRegionOverride(regionCode: String, transform: (RegionBatchOverride) -> RegionBatchOverride) {
    val clean = regionCode.trim().lowercase()
    updateBuilder { b ->
      val existing = b.regionOverrides[clean] ?: RegionBatchOverride(regionCode = clean)
      b.copy(regionOverrides = b.regionOverrides + (clean to transform(existing)))
    }
  }

  fun selectAllActiveBuilderRegions() {
    val activeCodes = _uiState.value.admin.regions.filter { it.isActive }.map { it.code }.toSet()
    updateBuilder { it.copy(selectedRegions = activeCodes) }
  }

  fun clearBuilderRegions() {
    updateBuilder { it.copy(selectedRegions = emptySet()) }
  }

  fun applySlabPreset(slab: RolloutSlab) {
    updateBuilder { it.copy(slabStart = slab.startPercent, slabEnd = slab.endPercent) }
  }

  fun loadReleaseIntoBuilder(release: OtaRelease) {
    updateBuilder {
      releaseToBuilderState(release, asClone = false)
    }
    setDeveloperSection(DeveloperSection.AUTHORING)
    emitMessage("Loaded ${release.releaseId} into Build Authoring")
  }

  fun cloneReleaseIntoBuilder(release: OtaRelease) {
    updateBuilder {
      releaseToBuilderState(release, asClone = true)
    }
    setDeveloperSection(DeveloperSection.AUTHORING)
    emitMessage("Cloned '${release.releaseId}' template for quick patch/hotfix")
  }

  private fun releaseToBuilderState(release: OtaRelease, asClone: Boolean): ReleaseBuilderState {
    val nextFrom =
      if (asClone && release.packageType == PackageType.INCREMENTAL) release.toIncremental
      else release.fromIncremental
    val nextTo =
      if (asClone && release.toIncremental.toIntOrNull() != null) {
        (release.toIncremental.toInt() + 1).toString()
      } else {
        release.toIncremental
      }

    return ReleaseBuilderState(
      releaseId = if (asClone) "" else release.releaseId,
      buildId = release.buildId,
      device = release.device,
      selectedRegions = setOf(release.region),
      channel = if (asClone && release.channel == ReleaseChannel.STABLE) ReleaseChannel.HOTFIX else release.channel,
      fromIncremental = nextFrom,
      toIncremental = nextTo,
      packageType = release.packageType,
      androidVersion = release.androidVersion,
      securityPatch = release.securityPatch,
      romVersion = release.romVersion,
      buildType = release.buildType,
      slabStart = if (asClone) 0 else release.rolloutSlab.startPercent,
      slabEnd = if (asClone) 25 else release.rolloutSlab.endPercent,
      scheduleMode = release.scheduleMode,
      publishAt = release.publishAt,
      expiresAt = release.expiresAt,
      status = if (asClone) ReleaseStatus.DRAFT else release.status,
      minRequiredIncremental = release.minRequiredIncremental,
      forceFullRom = release.forceFullRom,
      targetAndroidVersionsInput = release.targetAndroidVersions.joinToString(", "),
      minOsVersion = release.minOsVersion,
      maxOsVersion = release.maxOsVersion,
      carrierSku = release.carrierSku,
      regionLock = release.regionLock,
      hardwareRevision = release.hardwareRevision,
      nvId = release.nvId,
      bootloaderStatus = release.bootloaderStatus,
      batteryMinPercentInput = release.batteryMinPercent.toString(),
      networkPolicy = release.networkPolicy,
      mandatoryUpdate = release.mandatoryUpdate,
      halted = if (asClone) false else release.halted,
      haltReason = if (asClone) "" else release.haltReason,
      url = release.url,
      sizeBytesInput = if (!asClone && release.sizeBytes > 0L) release.sizeBytes.toString() else "",
      sha256 = if (asClone) "" else release.sha256,
      md5 = if (asClone) "" else release.md5,
      gpgSignature = if (asClone) "" else release.gpgSignature,
      mirrorsInput = release.mirrorUrls.joinToString(", "),
      changelog = release.changelog,
      secSecurity = release.changelogSections.security,
      secSystem = release.changelogSections.system,
      secUi = release.changelogSections.ui,
      secCamera = release.changelogSections.camera,
      secPerformance = release.changelogSections.performance,
      secBugFixes = release.changelogSections.bugFixes,
      autoPipelineEnabled = release.promotionPipeline?.enabled == true,
      pipelineMode = release.promotionPipeline?.mode ?: com.example.data.model.PromotionPipelineMode.FULL_THREE_TRACK,
      pipelineStartAtIso = if (asClone) "" else release.promotionPipeline?.startAtIso.orEmpty(),
      pipelineAutoAdvanceByTime = release.promotionPipeline?.autoAdvanceByTime ?: true,
      pipelineRequireHealthGate = release.promotionPipeline?.requireHealthGate ?: true,
      pipelineSteps =
        if (asClone) {
          release.promotionPipeline?.steps?.map { it.copy(activateAtIso = "") }.orEmpty()
        } else {
          release.promotionPipeline?.steps.orEmpty()
        },
    )
  }

  fun probeRemoteArtifactDigest() {
    touchDeveloperActivity()
    val targetUrl = _uiState.value.admin.builder.url.trim()
    if (!Formatters.isValidHttpUrl(targetUrl)) {
      updateBuilder {
        it.copy(digestStatusMessage = "Enter a valid https:// or http:// ROM URL first.")
      }
      return
    }
    probeDigestJob?.cancel()
    probeDigestJob =
      viewModelScope.launch {
        try {
          updateBuilder {
            it.copy(
              isProbingDigest = true,
              digestDownloadedBytes = 0L,
              digestTotalBytes = null,
              digestStatusMessage = "Checking HEAD size & .sha256 sidecar...",
            )
          }
          val result =
            gitHubClient.probeRemoteDigest(targetUrl) { received, total ->
              updateBuilder { cur ->
                if (!cur.isProbingDigest) cur
                else {
                  val pct =
                    if (total != null && total > 0L) " (${((received * 100L) / total).coerceIn(0L, 100L)}%)"
                    else ""
                  cur.copy(
                    digestDownloadedBytes = received,
                    digestTotalBytes = total,
                    digestStatusMessage =
                      "Streaming remote ROM: ${Formatters.formatBytes(received)}" +
                        (if (total != null && total > 0L) " / ${Formatters.formatBytes(total)}$pct" else "..."),
                  )
                }
              }
            }
          result.fold(
            onSuccess = { probe ->
              updateBuilder {
                it.copy(
                  isProbingDigest = false,
                  sizeBytesInput = if (probe.sizeBytes > 0L) probe.sizeBytes.toString() else it.sizeBytesInput,
                  sha256 = probe.sha256,
                  digestStatusMessage =
                    if (probe.usedSidecar)
                      "Verified via .sha256 sidecar${if (probe.sizeBytes > 0L) " + HEAD (${Formatters.formatBytes(probe.sizeBytes)})" else ""}."
                    else
                      "Verified remote stream: ${Formatters.formatBytes(probe.sizeBytes)} (${probe.sizeBytes} B) • SHA-256 populated.",
                )
              }
              emitMessage(
                if (probe.usedSidecar) "Loaded SHA-256 from .sha256 sidecar"
                else "Computed remote SHA-256 & byte size"
              )
            },
            onFailure = { err ->
              if (err !is CancellationException) {
                updateBuilder {
                  it.copy(
                    isProbingDigest = false,
                    digestStatusMessage = "Remote digest failed: ${err.message ?: "Network error"}",
                  )
                }
              }
            },
          )
        } finally {
          updateBuilder { it.copy(isProbingDigest = false) }
        }
      }
  }

  fun cancelRemoteDigestProbe() {
    probeDigestJob?.cancel()
    probeDigestJob = null
    updateBuilder {
      it.copy(
        isProbingDigest = false,
        digestStatusMessage = "Remote digest probe cancelled.",
      )
    }
  }

  fun probeLocalFileDigest(uri: Uri) {
    touchDeveloperActivity()
    viewModelScope.launch {
      try {
        updateBuilder {
          it.copy(isProbingDigest = true, digestStatusMessage = "Computing exact byte size & SHA-256 from local test file...")
        }
        val result = downloadManager.computeLocalUriDigest(uri)
        result.fold(
          onSuccess = { (bytes, sha) ->
            updateBuilder {
              it.copy(
                isProbingDigest = false,
                sizeBytesInput = bytes.toString(),
                sha256 = sha,
                digestStatusMessage =
                  "Computed from local file: ${Formatters.formatBytes(bytes)} ($bytes B) • SHA-256 populated.",
              )
            }
            emitMessage("Computed local file SHA-256 & byte size")
          },
          onFailure = { err ->
            updateBuilder {
              it.copy(
                isProbingDigest = false,
                digestStatusMessage = "Local digest failed: ${err.message ?: "Unable to read file"}",
              )
            }
          },
        )
      } finally {
        updateBuilder { it.copy(isProbingDigest = false) }
      }
    }
  }

  fun stageBuilderReleasesAndInspect(targetSection: DeveloperSection = DeveloperSection.ROLLOUT) {
    touchDeveloperActivity()
    val config = _uiState.value.gitHubConfig
    val builder = _uiState.value.admin.builder
    val deletedRegions = activeRegionTombstones(_uiState.value.admin)
    val targetRegions =
      builder.selectedRegions
        .map { it.trim().lowercase(Locale.US) }
        .filter { it.isNotEmpty() && it !in deletedRegions }
        .distinct()
        .sorted()
    if (builder.device.isBlank() || targetRegions.isEmpty()) {
      emitMessage(
        if (builder.selectedRegions.isNotEmpty()) "Selected region was deleted. Choose an active region first."
        else "Select a device and at least one target region"
      )
      return
    }
    if (builder.toIncremental.isBlank()) {
      emitMessage("Target incremental build ID is required")
      return
    }

    val tokenInput = _uiState.value.admin.tokenInput.trim()

    viewModelScope.launch {
      try {
        val token = tokenInput.ifEmpty { configStore.loadToken().trim() }
        _uiState.update {
          it.copy(
            admin =
              it.admin.copy(
                isSyncingGitHub = true,
                syncBannerMessage = null,
                syncErrorMessage = null,
                syncErrorHint = null,
              )
          )
        }

        val stagedMap = _uiState.value.admin.stagedManifests.toMutableMap()
        var firstPath: String? = null
        var stagedCount = 0
        var fetchError: String? = null

        val normalizedDevice = resolveDeviceCodename(builder.device)
        val normalizedBuilder =
          if (normalizedDevice == builder.device.trim().lowercase(Locale.US)) builder
          else builder.copy(device = normalizedDevice)

        for (region in targetRegions) {
          val cleanRegion = region.trim().lowercase(Locale.US)
          val path = config.manifestPath(normalizedDevice, cleanRegion)
          val newEntry = normalizedBuilder.buildReleaseForRegion(cleanRegion)

          val existingStaged = stagedMap[path]
          val remoteBaseline =
            if (existingStaged != null) {
              Quad(
                existingStaged.remoteSha,
                existingStaged.existedOnGitHub,
                existingStaged.originalJson,
                existingStaged.originalReleases,
              )
            } else if (config.isValidRepoConfig()) {
              val fetched = gitHubClient.fetchContentsFile(config, normalizedDevice, cleanRegion, token)
              val fetchedRes = fetched.getOrNull()
              if (fetchedRes == null) {
                fetchError =
                  fetched.exceptionOrNull()?.message
                    ?: "Failed pulling $path from GitHub."
                null
              } else {
                Quad(
                  fetchedRes.sha,
                  fetchedRes.existedOnGitHub,
                  OtaJsonCodec.serializeReleases(fetchedRes.releases),
                  fetchedRes.releases,
                )
              }
            } else {
              Quad(null, false, "[]\n", emptyList())
            }

          if (remoteBaseline == null) {
            // Abort staging this path rather than creating an empty baseline that could wipe remote releases.
            continue
          }

          if (firstPath == null) firstPath = path
          stagedCount++

          val (sha, existed, origJson, baseReleases) = remoteBaseline
          val currentBase = existingStaged?.releases ?: baseReleases
          val replacedIds =
            currentBase
              .filter {
                it.releaseId == newEntry.releaseId ||
                  (it.fromIncremental.equals(newEntry.fromIncremental, ignoreCase = true) &&
                    it.toIncremental.equals(newEntry.toIncremental, ignoreCase = true) &&
                    it.packageType == newEntry.packageType)
              }
              .map { it.releaseId }
              .filter { it != newEntry.releaseId }
          val updatedList =
            currentBase
              .filterNot {
                it.releaseId == newEntry.releaseId ||
                  (it.fromIncremental.equals(newEntry.fromIncremental, ignoreCase = true) &&
                    it.toIncremental.equals(newEntry.toIncremental, ignoreCase = true) &&
                    it.packageType == newEntry.packageType)
              }
              .plus(newEntry)

          val jsonPreview = OtaJsonCodec.serializeReleases(updatedList)
          val validation = OtaJsonSchemaValidator.validateManifest(jsonPreview)
          val commitMsg =
            "Release ${newEntry.device} ${newEntry.region}: ${newEntry.fromIncremental} -> ${newEntry.toIncremental} (${newEntry.packageType.wireValue}) [skip ci]"

          stagedMap[path] =
            StagedManifest(
              path = path,
              device = newEntry.device,
              region = newEntry.region,
              remoteSha = sha,
              existedOnGitHub = existed,
              originalJson = origJson,
              originalReleases = baseReleases,
              releases = updatedList,
              editableJson = jsonPreview,
              schemaValidation = validation,
              commitMessage = commitMsg,
              deletedReleaseIds =
                ((existingStaged?.deletedReleaseIds ?: emptySet()) + replacedIds) - newEntry.releaseId,
              isExplicitSnapshotRevert = false,
            )
        }

        _uiState.update { state ->
          state.copy(
            admin =
              state.admin.copy(
                isSyncingGitHub = false,
                stagedManifests = stagedMap,
                activeManifestPath = firstPath ?: state.admin.activeManifestPath,
                section = if (stagedCount > 0) targetSection else state.admin.section,
                syncBannerMessage =
                  if (stagedCount > 0)
                    "Staged $stagedCount/${targetRegions.size} regional manifest(s). Run schema check & commit when ready."
                  else null,
                syncErrorMessage = fetchError,
                syncErrorHint =
                  if (fetchError != null)
                    "Skipped unpulled region(s) to protect existing remote releases from being overwritten. Check network/PAT and retry."
                  else null,
                inspector =
                  state.admin.inspector.copy(
                    device = normalizedDevice,
                    region = targetRegions.first(),
                  ),
              )
          )
        }
        persistStagedDraftsAsync()
        if (stagedCount > 0) runSimulator()
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isSyncingGitHub = false)) }
      }
    }
  }

  /**
   * Single Release Action -> Dual Representation:
   * Builds and validates BOTH Management Control (releases/{device}/{region}.json)
   * AND User Download Feed (releases/downloads/{device}/{region}.json),
   * then pushes all affected files directly to branch `main` in one atomic commit.
   */
  fun releaseAndCommitFromBuilder(customCommitMessage: String? = null) {
    touchDeveloperActivity()
    val config = _uiState.value.gitHubConfig
    val builder = _uiState.value.admin.builder
    val deletedRegions = activeRegionTombstones(_uiState.value.admin)
    val targetRegions =
      builder.selectedRegions
        .map { it.trim().lowercase(Locale.US) }
        .filter { it.isNotEmpty() && it !in deletedRegions }
        .distinct()
        .sorted()
    if (!config.isValidRepoConfig()) {
      emitMessage("Configure GitHub Owner, Repository, and Branch first")
      return
    }
    if (builder.device.isBlank() || targetRegions.isEmpty() || builder.toIncremental.isBlank()) {
      emitMessage(
        if (builder.selectedRegions.isNotEmpty() && targetRegions.isEmpty())
          "Selected region was deleted. Choose an active region before releasing."
        else
          "Device codename, at least one target region, and Target Build ID are required"
      )
      return
    }

    val tokenInput = _uiState.value.admin.tokenInput.trim()
    val hasSavedTokenFlag = _uiState.value.admin.hasSavedToken

    viewModelScope.launch {
      try {
        val token = tokenInput.ifEmpty { configStore.loadToken().trim() }
        if ((!hasSavedTokenFlag && tokenInput.isBlank()) || token.isBlank()) {
          _uiState.update {
            it.copy(
              admin =
                it.admin.copy(
                  syncErrorMessage = "Release & Commit blocked: save a Fine-Grained GitHub PAT first.",
                  syncErrorHint = "Direct file commits to releases/** require a saved PAT with Contents: Read and write.",
                )
            )
          }
          emitMessage("Save a GitHub PAT with Contents write permission in Setup first")
          return@launch
        }

        _uiState.update {
          it.copy(
            admin =
              it.admin.copy(
                isSyncingGitHub = true,
                syncBannerMessage = null,
                syncErrorMessage = null,
                syncErrorHint = null,
              )
          )
        }

        val normalizedDevice = resolveDeviceCodename(builder.device)
        val normalizedBuilder =
          if (normalizedDevice == builder.device.trim().lowercase(Locale.US)) builder
          else builder.copy(device = normalizedDevice)

        val stagedMap = _uiState.value.admin.stagedManifests.toMutableMap()
        val atomicWrites = mutableListOf<AtomicFileWrite>()
        val stagedPendingUpdate = mutableMapOf<String, Triple<StagedManifest, List<OtaRelease>, String>>()
        val updatedIso = currentUtcIso()
        var firstPath: String? = null
        var prepError: String? = null
        var prepHint: String? = null

        for (region in targetRegions) {
          val cleanRegion = region.trim().lowercase(Locale.US)
          val path = config.manifestPath(normalizedDevice, cleanRegion)
          val userFeedPath = config.userDownloadsPath(normalizedDevice, cleanRegion)
          val newEntry = normalizedBuilder.buildReleaseForRegion(cleanRegion)

          val remoteFetch = gitHubClient.fetchContentsFile(config, normalizedDevice, cleanRegion, token)
          val remoteRes = remoteFetch.getOrNull()
          if (remoteRes == null) {
            prepError = remoteFetch.exceptionOrNull()?.message ?: "Failed syncing $path before release."
            prepHint = "Release aborted safely before modifying GitHub."
            break
          }

          val existingStaged = stagedMap[path]
          val currentBase =
            if (existingStaged != null && remoteRes.existedOnGitHub && remoteRes.sha != existingStaged.remoteSha) {
              ManifestSyncMerger.mergeReleasesNonDestructive(
                remoteReleases = remoteRes.releases,
                stagedReleases = existingStaged.releases,
                originalStagedReleases = existingStaged.originalReleases,
                explicitlyDeletedIds = existingStaged.deletedReleaseIds,
              )
            } else {
              existingStaged?.releases ?: remoteRes.releases
            }

          val updatedList =
            currentBase
              .filterNot {
                it.releaseId == newEntry.releaseId ||
                  (it.fromIncremental.equals(newEntry.fromIncremental, ignoreCase = true) &&
                    it.toIncremental.equals(newEntry.toIncremental, ignoreCase = true) &&
                    it.packageType == newEntry.packageType)
              }
              .plus(newEntry)

          val finalJson = OtaJsonCodec.serializeReleases(updatedList)
          val validation = OtaJsonSchemaValidator.validateManifest(finalJson)
          if (!validation.isValid) {
            prepError = "Pre-Release Validation failed on $path (${validation.errors.size} issue(s))"
            prepHint = validation.errors.firstOrNull()
            val failedStaged =
              StagedManifest(
                path = path,
                device = normalizedDevice,
                region = cleanRegion,
                remoteSha = remoteRes.sha,
                existedOnGitHub = remoteRes.existedOnGitHub,
                originalJson = OtaJsonCodec.serializeReleases(remoteRes.releases),
                originalReleases = remoteRes.releases,
                releases = updatedList,
                editableJson = finalJson,
                schemaValidation = validation,
                commitMessage = "Release $normalizedDevice $cleanRegion: ${newEntry.fromIncremental} -> ${newEntry.toIncremental} [skip ci]",
              )
            stagedMap[path] = failedStaged
            if (firstPath == null) firstPath = path
            break
          }

          val userFeedJson =
            OtaJsonCodec.serializeUserDownloadFeed(
              device = normalizedDevice,
              region = cleanRegion,
              releases = updatedList,
              updatedAtIso = updatedIso,
            )
          atomicWrites += AtomicFileWrite(path = path, utf8Content = finalJson)
          atomicWrites += AtomicFileWrite(path = userFeedPath, utf8Content = userFeedJson)

          val commitMsg =
            "Release $normalizedDevice $cleanRegion: ${newEntry.fromIncremental} -> ${newEntry.toIncremental} (${newEntry.packageType.wireValue}) [skip ci]"
          val draftStaged =
            StagedManifest(
              path = path,
              device = normalizedDevice,
              region = cleanRegion,
              remoteSha = remoteRes.sha,
              existedOnGitHub = remoteRes.existedOnGitHub,
              originalJson = finalJson,
              originalReleases = updatedList,
              releases = updatedList,
              editableJson = finalJson,
              schemaValidation = validation,
              commitMessage = commitMsg,
            )
          stagedPendingUpdate[path] = Triple(draftStaged, updatedList, finalJson)
          if (firstPath == null) firstPath = path
        }

        if (prepError != null) {
          _uiState.update { state ->
            state.copy(
              admin =
                state.admin.copy(
                  isSyncingGitHub = false,
                  stagedManifests = stagedMap,
                  activeManifestPath = firstPath ?: state.admin.activeManifestPath,
                  syncErrorMessage = prepError,
                  syncErrorHint = prepHint,
                )
            )
          }
          persistStagedDraftsAsync()
          return@launch
        }

        val regSync =
          prepareRegistryWriteIfMissing(
            config = config,
            token = token,
            targetDevices = setOf(normalizedDevice),
            targetRegions = targetRegions.map { it.trim().lowercase(Locale.US) }.toSet(),
          )
        if (regSync != null) {
          atomicWrites += regSync.write
        }

        val buildLabel = "${normalizedBuilder.fromIncremental} -> ${normalizedBuilder.toIncremental}"
        val effectiveMsg =
          customCommitMessage?.trim()?.takeIf { it.isNotEmpty() }
            ?: "Release $normalizedDevice $buildLabel across ${targetRegions.joinToString(",")} (management + user downloads${if (regSync != null) " + registry" else ""}) [skip ci]"

        val commitRes =
          gitHubClient.commitFilesAtomically(
            config = config,
            writes = atomicWrites,
            commitMessage = effectiveMsg,
            token = token,
          )

        commitRes.fold(
          onSuccess = { batch ->
            for ((path, triple) in stagedPendingUpdate) {
              val (draft, releasesList, jsonPayload) = triple
              val freshBlobSha =
                batch.fileBlobShas[path]
                  ?: runCatching { gitHubClient.fetchRemoteFileSha(config, path, token) }.getOrNull()
              stagedMap[path] =
                draft.copy(
                  remoteSha = freshBlobSha ?: draft.remoteSha,
                  existedOnGitHub = true,
                  originalJson = jsonPayload,
                  originalReleases = releasesList,
                  deletedReleaseIds = emptySet(),
                  isExplicitSnapshotRevert = false,
                  hasShaConflict = false,
                  lastCommitUrl = batch.commitUrl,
                  lastSyncStatus = "Released dual format (${batch.commitSha.take(7)})",
                )
            }
            val registryBlobSha =
              if (regSync != null) {
                configStore.saveDeviceRegistryJson(SecureConfigStore.encodeDevices(regSync.devices))
                configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(regSync.regions))
                batch.fileBlobShas[regSync.write.path]
              } else {
                null
              }
            _uiState.update { state ->
              state.copy(
                admin =
                  state.admin.copy(
                    isSyncingGitHub = false,
                    devices = regSync?.devices ?: state.admin.devices,
                    regions = regSync?.regions ?: state.admin.regions,
                    registryRemoteSha = registryBlobSha ?: state.admin.registryRemoteSha,
                    stagedManifests = stagedMap,
                    activeManifestPath = firstPath ?: state.admin.activeManifestPath,
                    syncErrorMessage = null,
                    syncErrorHint = null,
                    syncBannerMessage =
                      "Released $normalizedDevice $buildLabel across ${targetRegions.size} region(s): wrote management manifests + user download feeds${if (regSync != null) " + updated registry.json" else ""} (${batch.commitSha.take(7)}).",
                    inspector =
                      state.admin.inspector.copy(
                        device = normalizedDevice,
                        region = targetRegions.first(),
                      ),
                  )
              )
            }
            persistStagedDraftsAsync()
            runSimulator()
            firstPath?.let { fetchCommitHistory(it) }
            emitMessage("Released & committed ${targetRegions.size} region(s) (${batch.commitSha.take(7)})")
          },
          onFailure = { err ->
            _uiState.update { state ->
              state.copy(
                admin =
                  state.admin.copy(
                    isSyncingGitHub = false,
                    stagedManifests = stagedMap,
                    syncErrorMessage = "Release commit failed: ${err.message ?: "Error"}",
                    syncErrorHint = "Verify GitHub PAT Contents: Read and write permission and network connectivity.",
                  )
              )
            }
          },
        )
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isSyncingGitHub = false)) }
      }
    }
  }

  // -------------------- DEVELOPER: SLAB PROMOTION, KILL-SWITCH & SYNC --------------------

  fun promoteReleaseSlab(path: String, releaseId: String) {
    touchDeveloperActivity()
    val target = _uiState.value.admin.stagedManifests[path]?.releases?.firstOrNull { it.releaseId == releaseId }
    if (target != null) {
      val check = OtaIntegrityGuard.validateReleaseForUserDownload(target.copy(status = ReleaseStatus.ACTIVE, halted = false))
      if (check is IntegrityCheckResult.Blocked) {
        emitMessage("Blocked by safety check: ${check.reason}")
        logAdminActivity("Expansion blocked", "${target.releaseId}: ${check.reason}", isWarning = true)
        return
      }
    }
    var nextSummary = "next rollout group"
    updateSingleStagedRelease(path, releaseId) { rel ->
      val hasPipeline = rel.promotionPipeline?.enabled == true && rel.promotionPipeline.steps.isNotEmpty()
      val updated =
        if (hasPipeline) {
          com.example.domain.PromotionPipelineEngine.advanceToNextStep(rel)
        } else {
          val nextSlab = rel.rolloutSlab.nextPromotedSlab()
          rel.copy(rolloutSlab = nextSlab, status = ReleaseStatus.ACTIVE, halted = false, haltReason = "")
        }
      nextSummary = "${updated.channel.label} ${updated.rolloutSlab.formattedWindow()}"
      updated
    }
    logAdminActivity("Rollout promoted", "$releaseId -> $nextSummary (staged locally)")
    emitMessage("Promoted to $nextSummary locally — tap Commit to GitHub to publish.")
  }

  fun setReleaseStatus(path: String, releaseId: String, status: ReleaseStatus) {
    touchDeveloperActivity()
    if (status == ReleaseStatus.ACTIVE) {
      val target = _uiState.value.admin.stagedManifests[path]?.releases?.firstOrNull { it.releaseId == releaseId }
      if (target != null) {
        val check = OtaIntegrityGuard.validateReleaseForUserDownload(target.copy(status = ReleaseStatus.ACTIVE, halted = false))
        if (check is IntegrityCheckResult.Blocked) {
          emitMessage("Cannot make live yet: ${check.reason}")
          logAdminActivity("Activation blocked", "${target.releaseId}: ${check.reason}", isWarning = true)
          return
        }
      }
    }
    updateSingleStagedRelease(path, releaseId) { rel ->
      rel.copy(
        status = status,
        halted = status == ReleaseStatus.HALTED,
        haltReason = if (status == ReleaseStatus.ACTIVE) "" else rel.haltReason,
      )
    }
    logAdminActivity("Status updated", "$releaseId -> ${status.label} (staged locally)")
    emitMessage("Status set to ${status.label} locally — tap Commit to GitHub to publish.")
  }

  fun toggleGlobalKillSwitch(path: String, releaseId: String, reason: String) {
    touchDeveloperActivity()
    val cleanReason = reason.trim().ifBlank { "Stopped by admin for safety" }
    val target = _uiState.value.admin.stagedManifests[path]?.releases?.firstOrNull { it.releaseId == releaseId }
    val currentlyHalted = target != null && (target.halted || target.status == ReleaseStatus.HALTED)
    if (target != null && currentlyHalted) {
      val check = OtaIntegrityGuard.validateReleaseForUserDownload(target.copy(status = ReleaseStatus.ACTIVE, halted = false))
      if (check is IntegrityCheckResult.Blocked) {
        emitMessage("Cannot resume yet: ${check.reason}")
        logAdminActivity("Resume blocked", "${target.releaseId}: ${check.reason}", isWarning = true)
        return
      }
    }
    updateSingleStagedRelease(path, releaseId) { rel ->
      val nextHalted = !(rel.halted || rel.status == ReleaseStatus.HALTED)
      rel.copy(
        halted = nextHalted,
        status = if (nextHalted) ReleaseStatus.HALTED else ReleaseStatus.ACTIVE,
        haltReason = if (nextHalted) cleanReason else "",
      )
    }
    logAdminActivity(
      action = if (currentlyHalted) "Update resumed" else "Update stopped",
      detail = "$releaseId" + if (!currentlyHalted) " ($cleanReason)" else "" + " (staged locally)",
      isWarning = !currentlyHalted,
    )
    emitMessage(
      if (currentlyHalted) "Update resumed locally — tap Commit to GitHub to publish."
      else "Update stopped locally — tap Commit to GitHub to halt on phones."
    )
  }

  fun promoteAllStagedSlabsNextWave() {
    touchDeveloperActivity()
    val currentMap = _uiState.value.admin.stagedManifests
    if (currentMap.isEmpty()) return
    val nextMap =
      currentMap.mapValues { (_, manifest) ->
        val nextReleases =
          manifest.releases.map { rel ->
            if (!rel.halted && rel.status == ReleaseStatus.ACTIVE) {
              if (rel.promotionPipeline?.enabled == true && rel.promotionPipeline.steps.isNotEmpty()) {
                com.example.domain.PromotionPipelineEngine.advanceToNextStep(rel)
              } else {
                rel.copy(rolloutSlab = rel.rolloutSlab.nextPromotedSlab())
              }
            } else {
              rel
            }
          }
        manifest.withReleases(nextReleases)
      }
    _uiState.update {
      it.copy(
        admin =
          it.admin.copy(
            stagedManifests = nextMap,
            syncBannerMessage = "Promoted all active staged releases to next rollout wave.",
          )
      )
    }
    persistStagedDraftsAsync()
    runSimulator()
    emitMessage("Promoted all active staged releases to next wave")
  }

  fun pullAllActiveRegionsForDevice(device: String) {
    touchDeveloperActivity()
    val cleanDevice = resolveDeviceCodename(device)
    val config = _uiState.value.gitHubConfig
    if (cleanDevice.isEmpty() || !config.isValidRepoConfig()) {
      emitMessage("Enter a device codename and valid GitHub config first")
      return
    }
    val activeRegions = _uiState.value.admin.regions.filter { it.isActive }
    if (activeRegions.isEmpty()) {
      emitMessage("No active regions configured")
      return
    }
    val tokenInput = _uiState.value.admin.tokenInput.trim()

    viewModelScope.launch {
      try {
        val token = tokenInput.ifEmpty { configStore.loadToken().trim() }
        _uiState.update {
          it.copy(
            admin =
              it.admin.copy(
                isSyncingGitHub = true,
                syncErrorMessage = null,
                syncBannerMessage = null,
              )
          )
        }

        val stagedMap = _uiState.value.admin.stagedManifests.toMutableMap()
        var firstPath: String? = null
        var existingCount = 0
        var firstError: String? = null

        for (reg in activeRegions) {
          val fetched = gitHubClient.fetchContentsFile(config, cleanDevice, reg.code, token)
          fetched.fold(
            onSuccess = { remote ->
              if (firstPath == null) firstPath = remote.path
              if (remote.existedOnGitHub) existingCount++
              val pretty = OtaJsonCodec.serializeReleases(remote.releases)
              stagedMap[remote.path] =
                StagedManifest(
                  path = remote.path,
                  device = cleanDevice,
                  region = reg.code,
                  remoteSha = remote.sha,
                  existedOnGitHub = remote.existedOnGitHub,
                  originalJson = pretty,
                  originalReleases = remote.releases,
                  releases = remote.releases,
                  editableJson = pretty,
                  schemaValidation = OtaJsonSchemaValidator.validateManifest(pretty),
                  commitMessage = "Update $cleanDevice ${reg.code} OTA manifest [skip ci]",
                )
            },
            onFailure = { err ->
              if (firstError == null) firstError = err.message
            },
          )
        }

        _uiState.update { state ->
          state.copy(
            admin =
              state.admin.copy(
                isSyncingGitHub = false,
                stagedManifests = stagedMap,
                activeManifestPath = firstPath ?: state.admin.activeManifestPath,
                syncBannerMessage =
                  "Pulled ${activeRegions.size} active region(s) for $cleanDevice ($existingCount found on GitHub).",
                syncErrorMessage = firstError,
              )
          )
        }
        persistStagedDraftsAsync()
        runSimulator()
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isSyncingGitHub = false)) }
      }
    }
  }

  fun activateGlobalKillSwitchAllActive(reason: String) {
    touchDeveloperActivity()
    val cleanReason = reason.trim().ifBlank { "Global Emergency Kill-Switch activated" }
    val nextMap =
      _uiState.value.admin.stagedManifests.mapValues { (_, manifest) ->
        val nextReleases =
          manifest.releases.map { rel ->
            if (rel.status == ReleaseStatus.ACTIVE || rel.status == ReleaseStatus.SCHEDULED) {
              rel.copy(halted = true, status = ReleaseStatus.HALTED, haltReason = cleanReason)
            } else {
              rel
            }
          }
        manifest.withReleases(nextReleases)
      }
    _uiState.update { it.copy(admin = it.admin.copy(stagedManifests = nextMap)) }
    persistStagedDraftsAsync()
    runSimulator()
    emitMessage("Global Kill-Switch halted all active staged releases")
  }

  private fun updateSingleStagedRelease(
    path: String,
    releaseId: String,
    transform: (OtaRelease) -> OtaRelease,
  ) {
    val existing = _uiState.value.admin.stagedManifests[path] ?: return
    val nextList = existing.releases.map { if (it.releaseId == releaseId) transform(it) else it }
    val updated = existing.withReleases(nextList)
    _uiState.update {
      it.copy(admin = it.admin.copy(stagedManifests = it.admin.stagedManifests + (path to updated)))
    }
    persistStagedDraftsAsync()
    runSimulator()
  }

  fun upgradePathMatrices(): List<DeviceRegionPathMatrix> {
    val all = _uiState.value.admin.stagedManifests.values.flatMap { it.releases }
    return OtaResolver.analyzeUpgradePaths(all)
  }

  fun validateDeltaChains(): List<DeltaChainValidation> {
    val all = _uiState.value.admin.stagedManifests.values.flatMap { it.releases }
    return all
      .filter { it.packageType == PackageType.INCREMENTAL }
      .map { inc ->
        val sameScope =
          all.filter {
            it.device.equals(inc.device, ignoreCase = true) &&
              it.region.equals(inc.region, ignoreCase = true)
          }
        val hasFullFallback =
          sameScope.any {
            it.packageType == PackageType.FULL &&
              it.fromIncremental == "*" &&
              it.toIncremental == inc.toIncremental
          }
        val hasBase =
          inc.fromIncremental.isNotBlank() && inc.fromIncremental != inc.toIncremental
        val msg =
          when {
            !hasBase -> "Invalid incremental base '${inc.fromIncremental}'"
            !hasFullFallback -> "Missing Full ROM (*) fallback for target ${inc.toIncremental}"
            else -> "Valid delta chain + Full ROM fallback present"
          }
        DeltaChainValidation(
          device = inc.device,
          region = inc.region,
          chainLabel = "${inc.fromIncremental} -> ${inc.toIncremental}",
          hasFullFallback = hasFullFallback,
          hasBaseOrTargetValid = hasBase,
          message = msg,
        )
      }
  }

  fun fetchManifestIntoAdmin(device: String, region: String) {
    touchDeveloperActivity()
    val config = _uiState.value.gitHubConfig
    if (!config.isValidRepoConfig()) {
      _uiState.update {
        it.copy(
          admin =
            it.admin.copy(
              syncErrorMessage = "Configure GitHub Owner, Repo, and Branch first."
            )
        )
      }
      return
    }
    val cleanDevice = resolveDeviceCodename(device)
    val cleanRegion = region.trim().lowercase(Locale.US)
    val tokenInput = _uiState.value.admin.tokenInput.trim()

    viewModelScope.launch {
      try {
        val token = tokenInput.ifEmpty { configStore.loadToken().trim() }
        _uiState.update {
          it.copy(
            admin =
              it.admin.copy(
                isSyncingGitHub = true,
                syncErrorMessage = null,
                syncErrorHint = null,
                syncBannerMessage = null,
              )
          )
        }

        val res = gitHubClient.fetchContentsFile(config, cleanDevice, cleanRegion, token)
        res.fold(
          onSuccess = { fetched ->
            val pretty = OtaJsonCodec.serializeReleases(fetched.releases)
            val validation = OtaJsonSchemaValidator.validateManifest(pretty)
            val staged =
              StagedManifest(
                path = fetched.path,
                device = cleanDevice,
                region = cleanRegion,
                remoteSha = fetched.sha,
                existedOnGitHub = fetched.existedOnGitHub,
                originalJson = pretty,
                originalReleases = fetched.releases,
                releases = fetched.releases,
                editableJson = pretty,
                schemaValidation = validation,
                commitMessage =
                  "Update $cleanDevice $cleanRegion OTA manifest [skip ci]",
              )
            _uiState.update { state ->
              state.copy(
                admin =
                  state.admin.copy(
                    isSyncingGitHub = false,
                    stagedManifests = state.admin.stagedManifests + (fetched.path to staged),
                    activeManifestPath = fetched.path,
                    syncBannerMessage =
                      if (fetched.existedOnGitHub)
                        "Loaded ${fetched.releases.size} release(s) from ${fetched.path}."
                      else "New file ${fetched.path} (not on GitHub yet). Committing will auto-create it.",
                  )
              )
            }
            persistStagedDraftsAsync()
            runSimulator()
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isSyncingGitHub = false,
                    syncErrorMessage = err.message ?: "Failed to fetch file via Contents API",
                  )
              )
            }
          },
        )
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isSyncingGitHub = false)) }
      }
    }
  }

  fun setActiveManifestPath(path: String) {
    touchDeveloperActivity()
    _uiState.update { it.copy(admin = it.admin.copy(activeManifestPath = path)) }
  }

  fun updateEditableJson(path: String, newJson: String) {
    touchDeveloperActivity()
    val existing = _uiState.value.admin.stagedManifests[path] ?: return
    val parsed = OtaJsonCodec.parseReleases(newJson)
    val validation = OtaJsonSchemaValidator.validateManifest(newJson)
    val updated =
      parsed.fold(
        onSuccess = { list ->
          existing.copy(
            editableJson = newJson,
            releases = list,
            jsonParseError = null,
            schemaValidation = validation,
          )
        },
        onFailure = { err ->
          existing.copy(
            editableJson = newJson,
            jsonParseError = err.message ?: "Invalid JSON",
            schemaValidation = validation,
          )
        },
      )
    _uiState.update {
      it.copy(admin = it.admin.copy(stagedManifests = it.admin.stagedManifests + (path to updated)))
    }
    persistStagedDraftsAsync()
  }

  fun formatStagedJson(path: String) {
    touchDeveloperActivity()
    val existing = _uiState.value.admin.stagedManifests[path] ?: return
    OtaJsonCodec.formatPrettyJson(existing.editableJson).fold(
      onSuccess = { formatted ->
        updateEditableJson(path, formatted)
        emitMessage("Formatted JSON cleanly")
      },
      onFailure = { err ->
        emitMessage("Cannot format invalid JSON: ${err.message ?: "Syntax error"}")
      },
    )
  }

  fun discardStagedJsonChanges(path: String) {
    touchDeveloperActivity()
    val existing = _uiState.value.admin.stagedManifests[path] ?: return
    val restored = OtaJsonCodec.parseReleases(existing.originalJson).getOrElse { existing.originalReleases }
    val updated =
      existing.copy(
        releases = restored,
        editableJson = existing.originalJson,
        jsonParseError = null,
        schemaValidation = OtaJsonSchemaValidator.validateManifest(existing.originalJson),
        deletedReleaseIds = emptySet(),
        isExplicitSnapshotRevert = false,
      )
    _uiState.update {
      it.copy(admin = it.admin.copy(stagedManifests = it.admin.stagedManifests + (path to updated)))
    }
    persistStagedDraftsAsync()
    runSimulator()
    emitMessage("Discarded local edits for ${existing.device}/${existing.region}")
  }

  fun updateCommitMessage(path: String, message: String) {
    touchDeveloperActivity()
    val existing = _uiState.value.admin.stagedManifests[path] ?: return
    val updated = existing.copy(commitMessage = message)
    _uiState.update {
      it.copy(admin = it.admin.copy(stagedManifests = it.admin.stagedManifests + (path to updated)))
    }
    persistStagedDraftsAsync()
  }

  fun removeReleaseFromStaged(path: String, releaseId: String) {
    touchDeveloperActivity()
    val existing = _uiState.value.admin.stagedManifests[path] ?: return
    val nextList = existing.releases.filterNot { it.releaseId == releaseId }
    val updated = existing.withReleases(nextList, extraDeletedIds = setOf(releaseId))
    _uiState.update {
      it.copy(admin = it.admin.copy(stagedManifests = it.admin.stagedManifests + (path to updated)))
    }
    persistStagedDraftsAsync()
    runSimulator()
  }

  private suspend fun commitStagedManifestSafely(
    config: GitHubConfig,
    staged: StagedManifest,
    token: String,
  ): Pair<StagedManifest, GitHubCommitResult> {
    if (staged.jsonParseError != null) {
      val initialValidation = OtaJsonSchemaValidator.validateManifest(staged.editableJson)
      return staged.copy(schemaValidation = initialValidation) to
        GitHubCommitResult.Failure(
          httpCode = 422,
          message = "Fix JSON syntax error before committing.",
          hint = staged.jsonParseError,
        )
    }

    // Regenerate strictly from `releases` so releases is always the single source of truth.
    val finalReleases = staged.releases
    val finalJson = OtaJsonCodec.serializeReleases(finalReleases)
    val finalValidation = OtaJsonSchemaValidator.validateManifest(finalJson)
    if (!finalValidation.isValid) {
      return staged.copy(
        releases = finalReleases,
        editableJson = finalJson,
        schemaValidation = finalValidation,
      ) to
        GitHubCommitResult.Failure(
          httpCode = 422,
          message = "Pre-Commit Schema Validation failed (${finalValidation.errors.size} issue(s))",
          hint = finalValidation.errors.firstOrNull(),
        )
    }

    val remoteFetch =
      gitHubClient.fetchContentsFile(config, staged.device, staged.region, token)
    val remote =
      remoteFetch.getOrElse { err ->
        return staged to
          GitHubCommitResult.Failure(
            httpCode = 0,
            message = err.message ?: "Failed checking remote ${staged.path} before commit.",
            hint = "Commit aborted so remote releases are not accidentally overwritten. Retry when online.",
          )
      }

    // Block silent overwrites whenever the remote SHA differs from the staged baseline.
    val hasShaConflict =
      remote.existedOnGitHub &&
        !staged.isExplicitSnapshotRevert &&
        (!staged.existedOnGitHub || (staged.remoteSha != null && remote.sha != staged.remoteSha))
    if (hasShaConflict) {
      return staged.copy(
        hasShaConflict = true,
        lastSyncStatus = "Conflict blocked — remote SHA changed",
      ) to
        GitHubCommitResult.ShaConflict(
          path = staged.path,
          message =
            "Remote file changed on GitHub (${remote.sha?.take(7) ?: "new"} vs ${staged.remoteSha?.take(7) ?: "unstaged"}). Tap Refresh SHA to inspect & merge before committing.",
        )
    }

    val mgmtWrite = AtomicFileWrite(path = staged.path, utf8Content = finalJson)
    val userFeedJson =
      OtaJsonCodec.serializeUserDownloadFeed(
        device = staged.device,
        region = staged.region,
        releases = finalReleases,
        updatedAtIso = currentUtcIso(),
      )
    val userWrite =
      AtomicFileWrite(
        path = config.userDownloadsPath(staged.device, staged.region),
        utf8Content = userFeedJson,
      )
    val commitMessage = staged.commitMessage.ifBlank { "Update ${staged.path} + user downloads [skip ci]" }

    val atomicRes =
      gitHubClient.commitFilesAtomically(
        config = config,
        writes = listOf(mgmtWrite, userWrite),
        commitMessage = commitMessage,
        token = token,
      )

    return atomicRes.fold(
      onSuccess = { batch ->
        val latestBlobSha =
          batch.fileBlobShas[staged.path]
            ?: runCatching { gitHubClient.fetchRemoteFileSha(config, staged.path, token) }.getOrNull()
        val nextStaged =
          staged.copy(
            remoteSha = latestBlobSha ?: staged.remoteSha,
            existedOnGitHub = true,
            originalJson = finalJson,
            originalReleases = finalReleases,
            releases = finalReleases,
            editableJson = finalJson,
            jsonParseError = null,
            deletedReleaseIds = emptySet(),
            isExplicitSnapshotRevert = false,
            schemaValidation = finalValidation,
            hasShaConflict = false,
            lastCommitUrl = batch.commitUrl,
            lastSyncStatus = "Committed dual files (${batch.commitSha.take(7)})",
          )
        nextStaged to
          GitHubCommitResult.Success(
            path = staged.path,
            newSha = latestBlobSha ?: staged.remoteSha.orEmpty(),
            commitUrl = batch.commitUrl,
          )
      },
      onFailure = { err ->
        val isConflict = err.message?.contains("409") == true
        if (isConflict) {
          staged.copy(hasShaConflict = true, lastSyncStatus = "SHA conflict (409)") to
            GitHubCommitResult.ShaConflict(
              path = staged.path,
              message = err.message ?: "Concurrent remote change (409)",
            )
        } else {
          staged to
            GitHubCommitResult.Failure(
              httpCode = 0,
              message = err.message ?: "Failed direct dual-file commit for ${staged.path}",
              hint = "Ensure Fine-Grained PAT grants Contents: Read and write and retry.",
            )
        }
      },
    )
  }

  fun commitManifest(path: String) {
    touchDeveloperActivity()
    val staged = _uiState.value.admin.stagedManifests[path] ?: return
    val validation = OtaJsonSchemaValidator.validateManifest(staged.editableJson)
    if (staged.jsonParseError != null || !validation.isValid) {
      val updatedStaged = staged.copy(schemaValidation = validation)
      _uiState.update {
        it.copy(
          admin =
            it.admin.copy(
              stagedManifests = it.admin.stagedManifests + (path to updatedStaged),
              syncErrorMessage =
                "Pre-Commit Schema Validation failed (${validation.errors.size} issue(s))",
              syncErrorHint = validation.errors.firstOrNull() ?: staged.jsonParseError,
            )
        )
      }
      return
    }

    val gateResult =
      com.example.data.model.FailClosedIntegrityGate.checkReleasePublish(
        jsonContent = staged.editableJson,
        releases = staged.releases,
        explicitSecrets =
          listOfNotNull(
            _uiState.value.admin.tokenInput.takeIf { it.isNotBlank() },
            _uiState.value.admin.readOnlyTokenInput.takeIf { it.isNotBlank() },
            _uiState.value.admin.aiAssistant.apiKeyInput.takeIf { it.isNotBlank() },
          ),
        enforceHttps = com.example.data.model.OtaV5RuntimeConfig.FROZEN_DEFAULT.enforceHttpsForDownloads,
      )
    if (!gateResult.allowed) {
      _uiState.update {
        it.copy(
          admin =
            it.admin.copy(
              syncErrorMessage = gateResult.summary,
              syncErrorHint = "Remove leaked secrets, insecure URLs, or invalid checksums before publishing.",
            )
        )
      }
      logAdminActivity("Blocked publish by integrity gate", gateResult.blockers.firstOrNull().orEmpty(), isWarning = true)
      return
    }

    val actionKey = "commit_manifest:$path"
    if (!idempotencyGuard.tryAcquire(actionKey)) {
      return
    }

    val config = _uiState.value.gitHubConfig
    val hasSavedTokenFlag = _uiState.value.admin.hasSavedToken

    viewModelScope.launch {
      try {
        val savedPat = configStore.loadToken().trim()
        if (!hasSavedTokenFlag || savedPat.isBlank()) {
          _uiState.update {
            it.copy(
              admin =
                it.admin.copy(
                  syncErrorMessage = "Write action blocked: save a Fine-Grained PAT first.",
                  syncErrorHint =
                    "GitHub Contents API writes strictly require a saved PAT in Connection settings.",
                )
            )
          }
          return@launch
        }

        _uiState.update {
          it.copy(
            admin =
              it.admin.copy(
                isSyncingGitHub = true,
                syncErrorMessage = null,
                syncErrorHint = null,
                syncBannerMessage = null,
              )
          )
        }

        val (updatedStaged, result) = commitStagedManifestSafely(config, staged, savedPat)
        when (result) {
          is GitHubCommitResult.Success -> {
            _uiState.update { state ->
              state.copy(
                admin =
                  state.admin.copy(
                    isSyncingGitHub = false,
                    stagedManifests = state.admin.stagedManifests + (path to updatedStaged),
                    syncBannerMessage = "${updatedStaged.lastSyncStatus ?: "Committed"} • ${staged.path} on ${config.branch}.",
                  )
              )
            }
            persistStagedDraftsAsync()
            fetchCommitHistory(staged.path)
          }
          is GitHubCommitResult.ShaConflict -> {
            _uiState.update { state ->
              state.copy(
                admin =
                  state.admin.copy(
                    isSyncingGitHub = false,
                    stagedManifests = state.admin.stagedManifests + (path to updatedStaged),
                    syncErrorMessage = result.message,
                    syncErrorHint = "Tap 'Refresh SHA' or retry commit to merge concurrent remote changes.",
                  )
              )
            }
          }
          is GitHubCommitResult.Failure -> {
            _uiState.update { state ->
              state.copy(
                admin =
                  state.admin.copy(
                    isSyncingGitHub = false,
                    stagedManifests = state.admin.stagedManifests + (path to updatedStaged),
                    syncErrorMessage =
                      if (result.httpCode > 0) "HTTP ${result.httpCode}: ${result.message}"
                      else result.message,
                    syncErrorHint = result.hint,
                  )
              )
            }
          }
        }
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isSyncingGitHub = false)) }
        idempotencyGuard.release(actionKey, markCompleted = true)
      }
    }
  }

  fun commitAllStagedManifests() {
    touchDeveloperActivity()
    val manifests = _uiState.value.admin.stagedManifests.values.toList()
    if (manifests.isEmpty()) return
    val config = _uiState.value.gitHubConfig
    val hasSavedTokenFlag = _uiState.value.admin.hasSavedToken

    viewModelScope.launch {
      try {
        val savedPat = configStore.loadToken().trim()
        if (!hasSavedTokenFlag || savedPat.isBlank()) {
          _uiState.update {
            it.copy(
              admin =
                it.admin.copy(
                  syncErrorMessage = "Write action blocked: save a Fine-Grained PAT first.",
                  syncErrorHint =
                    "Batch commit requires a saved Fine-Grained PAT with Repository Contents: Read and write.",
                )
            )
          }
          return@launch
        }

        _uiState.update {
          it.copy(
            admin =
              it.admin.copy(
                isSyncingGitHub = true,
                syncErrorMessage = null,
                syncErrorHint = null,
                syncBannerMessage = null,
              )
          )
        }

        // Validate every staged manifest and check remote SHA before building one atomic commit.
        val updatedMap = _uiState.value.admin.stagedManifests.toMutableMap()
        val atomicWrites = mutableListOf<AtomicFileWrite>()
        val mergedManifestPayloads = mutableMapOf<String, Pair<List<OtaRelease>, String>>()
        var prepError: String? = null
        var prepHint: String? = null

        for (staged in manifests) {
          if (staged.jsonParseError != null) {
            val initialValidation = OtaJsonSchemaValidator.validateManifest(staged.editableJson)
            updatedMap[staged.path] = staged.copy(schemaValidation = initialValidation)
            prepError = "Pre-Commit Validation failed on ${staged.path}"
            prepHint = staged.jsonParseError
            break
          }
          val finalReleases = staged.releases
          val finalJson = OtaJsonCodec.serializeReleases(finalReleases)
          val finalValidation = OtaJsonSchemaValidator.validateManifest(finalJson)
          if (!finalValidation.isValid) {
            updatedMap[staged.path] =
              staged.copy(
                releases = finalReleases,
                editableJson = finalJson,
                schemaValidation = finalValidation,
              )
            prepError = "Pre-Commit Validation failed on ${staged.path}"
            prepHint = finalValidation.errors.firstOrNull()
            break
          }
          val remoteFetch = gitHubClient.fetchContentsFile(config, staged.device, staged.region, savedPat)
          val remote = remoteFetch.getOrNull()
          if (remote == null) {
            prepError = remoteFetch.exceptionOrNull()?.message ?: "Failed pulling ${staged.path} before atomic commit."
            prepHint = "Batch commit aborted safely before modifying GitHub."
            break
          }

          val hasShaConflict =
            remote.existedOnGitHub &&
              !staged.isExplicitSnapshotRevert &&
              (!staged.existedOnGitHub || (staged.remoteSha != null && remote.sha != staged.remoteSha))
          if (hasShaConflict) {
            updatedMap[staged.path] =
              staged.copy(
                hasShaConflict = true,
                lastSyncStatus = "Conflict blocked — remote SHA changed",
              )
            prepError = "SHA conflict on ${staged.path} — batch commit blocked"
            prepHint =
              "Remote changed (${remote.sha?.take(7) ?: "new"} vs ${staged.remoteSha?.take(7) ?: "unstaged"}). Tap Refresh SHA on ${staged.path} before committing."
            break
          }
          val userFeedJson =
            OtaJsonCodec.serializeUserDownloadFeed(
              device = staged.device,
              region = staged.region,
              releases = finalReleases,
              updatedAtIso = currentUtcIso(),
            )
          atomicWrites += AtomicFileWrite(path = staged.path, utf8Content = finalJson)
          atomicWrites +=
            AtomicFileWrite(
              path = config.userDownloadsPath(staged.device, staged.region),
              utf8Content = userFeedJson,
            )
          mergedManifestPayloads[staged.path] = finalReleases to finalJson
        }

        if (prepError != null) {
          _uiState.update { state ->
            state.copy(
              admin =
                state.admin.copy(
                  isSyncingGitHub = false,
                  stagedManifests = updatedMap,
                  syncErrorMessage = prepError,
                  syncErrorHint = prepHint,
                )
            )
          }
          return@launch
        }

        val regSync =
          prepareRegistryWriteIfMissing(
            config = config,
            token = savedPat,
            targetDevices = manifests.map { it.device.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet(),
            targetRegions = manifests.map { it.region.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet(),
          )
        if (regSync != null) {
          atomicWrites += regSync.write
        }

        val batchMessage =
          "Batch sync ${manifests.size} OTA target(s) (${atomicWrites.size} files): ${manifests.take(3).joinToString(", ") { "${it.device}/${it.region}" }} [skip ci]"
        val atomicRes =
          gitHubClient.commitFilesAtomically(
            config = config,
            writes = atomicWrites,
            commitMessage = batchMessage,
            token = savedPat,
          )

        atomicRes.fold(
          onSuccess = { batch ->
            for (staged in manifests) {
              val (finalReleases, finalJson) = mergedManifestPayloads[staged.path] ?: continue
              val freshBlobSha =
                batch.fileBlobShas[staged.path]
                  ?: runCatching { gitHubClient.fetchRemoteFileSha(config, staged.path, savedPat) }.getOrNull()
              updatedMap[staged.path] =
                staged.copy(
                  remoteSha = freshBlobSha ?: staged.remoteSha,
                  existedOnGitHub = true,
                  originalJson = finalJson,
                  originalReleases = finalReleases,
                  releases = finalReleases,
                  editableJson = finalJson,
                  jsonParseError = null,
                  deletedReleaseIds = emptySet(),
                  isExplicitSnapshotRevert = false,
                  schemaValidation = OtaJsonSchemaValidator.validateManifest(finalJson),
                  hasShaConflict = false,
                  lastCommitUrl = batch.commitUrl,
                  lastSyncStatus = "Atomic commit (${batch.commitSha.take(7)})",
                )
            }
            val registryBlobSha =
              if (regSync != null) {
                configStore.saveDeviceRegistryJson(SecureConfigStore.encodeDevices(regSync.devices))
                configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(regSync.regions))
                batch.fileBlobShas[regSync.write.path]
              } else {
                null
              }
            _uiState.update { state ->
              state.copy(
                admin =
                  state.admin.copy(
                    isSyncingGitHub = false,
                    devices = regSync?.devices ?: state.admin.devices,
                    regions = regSync?.regions ?: state.admin.regions,
                    registryRemoteSha = registryBlobSha ?: state.admin.registryRemoteSha,
                    stagedManifests = updatedMap,
                    syncBannerMessage =
                      "${batch.message} All ${batch.filesCommitted} file(s) pushed in one commit${if (regSync != null) " (including registry.json)" else ""}.",
                    syncErrorMessage = null,
                    syncErrorHint = null,
                  )
              )
            }
            persistStagedDraftsAsync()
            emitMessage("Committed ${batch.filesCommitted} files atomically (${batch.commitSha.take(7)})")
          },
          onFailure = { err ->
            _uiState.update { state ->
              state.copy(
                admin =
                  state.admin.copy(
                    isSyncingGitHub = false,
                    stagedManifests = updatedMap,
                    syncErrorMessage = "Atomic commit failed: ${err.message ?: "Error"}",
                    syncErrorHint = "Retry batch commit or commit individual manifests.",
                  )
              )
            }
          },
        )
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isSyncingGitHub = false)) }
      }
    }
  }

  fun refreshShaForManifest(path: String) {
    touchDeveloperActivity()
    val staged = _uiState.value.admin.stagedManifests[path] ?: return
    val config = _uiState.value.gitHubConfig
    val tokenInput = _uiState.value.admin.tokenInput.trim()

    viewModelScope.launch {
      try {
        val token = tokenInput.ifEmpty { configStore.loadToken().trim() }
        _uiState.update { it.copy(admin = it.admin.copy(isSyncingGitHub = true)) }
        val fetched = gitHubClient.fetchContentsFile(config, staged.device, staged.region, token)
        fetched.fold(
          onSuccess = { remote ->
            val mergedReleases =
              if (remote.existedOnGitHub && !staged.isExplicitSnapshotRevert) {
                ManifestSyncMerger.mergeReleasesNonDestructive(
                  remoteReleases = remote.releases,
                  stagedReleases = staged.releases,
                  originalStagedReleases = staged.originalReleases,
                  explicitlyDeletedIds = staged.deletedReleaseIds,
                )
              } else {
                staged.releases
              }
            val mergedJson = OtaJsonCodec.serializeReleases(mergedReleases)
            val updated =
              staged.copy(
                remoteSha = remote.sha,
                existedOnGitHub = remote.existedOnGitHub,
                originalJson = OtaJsonCodec.serializeReleases(remote.releases),
                originalReleases = remote.releases,
                releases = mergedReleases,
                editableJson = mergedJson,
                jsonParseError = null,
                schemaValidation = OtaJsonSchemaValidator.validateManifest(mergedJson),
                hasShaConflict = false,
                lastSyncStatus = "Merged & SHA refreshed (${remote.sha?.take(7) ?: "new"})",
              )
            _uiState.update { state ->
              state.copy(
                admin =
                  state.admin.copy(
                    isSyncingGitHub = false,
                    stagedManifests = state.admin.stagedManifests + (path to updated),
                    syncErrorMessage = null,
                    syncErrorHint = null,
                    syncBannerMessage = "Synced & merged remote changes for $path. Review diff and commit.",
                  )
              )
            }
            persistStagedDraftsAsync()
            runSimulator()
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isSyncingGitHub = false,
                    syncErrorMessage = err.message ?: "Failed to refresh SHA",
                  )
              )
            }
          },
        )
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isSyncingGitHub = false)) }
      }
    }
  }

  // -------------------- DEVELOPER: RELEASE AUDIT & COMMIT HISTORY --------------------

  fun fetchCommitHistory(pathFilter: String? = _uiState.value.admin.activeManifestPath) {
    touchDeveloperActivity()
    val config = _uiState.value.gitHubConfig
    if (!config.isValidRepoConfig()) {
      _uiState.update {
        it.copy(
          admin =
            it.admin.copy(commitHistoryError = "Configure GitHub Owner, Repo, and Branch first.")
        )
      }
      return
    }
    val token = _uiState.value.admin.tokenInput.trim()
    viewModelScope.launch {
      try {
        _uiState.update {
          it.copy(admin = it.admin.copy(isFetchingCommits = true, commitHistoryError = null))
        }
        val res = gitHubClient.fetchRecentCommits(config, pathFilter, token)
        res.fold(
          onSuccess = { commits ->
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isFetchingCommits = false,
                    commitHistory = commits,
                    commitHistoryError = null,
                  )
              )
            }
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isFetchingCommits = false,
                    commitHistoryError = err.message ?: "Failed to fetch commit history",
                  )
              )
            }
          },
        )
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isFetchingCommits = false)) }
      }
    }
  }

  fun inspectManifestAtCommit(path: String, commitSha: String) {
    touchDeveloperActivity()
    val config = _uiState.value.gitHubConfig
    val token = _uiState.value.admin.tokenInput.trim()
    viewModelScope.launch {
      try {
        _uiState.update {
          it.copy(admin = it.admin.copy(isFetchingCommits = true, commitHistoryError = null))
        }
        val res = gitHubClient.fetchManifestAtCommit(config, path, commitSha, token)
        res.fold(
          onSuccess = { snapshot ->
            val pretty = OtaJsonCodec.serializeReleases(snapshot.releases)
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isFetchingCommits = false,
                    inspectedCommitSha = commitSha,
                    inspectedCommitPath = path,
                    inspectedCommitJson = pretty,
                  )
              )
            }
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isFetchingCommits = false,
                    commitHistoryError = err.message ?: "Snapshot unavailable for commit ${commitSha.take(7)}",
                  )
              )
            }
          },
        )
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isFetchingCommits = false)) }
      }
    }
  }

  fun clearInspectedCommitSnapshot() {
    _uiState.update {
      it.copy(
        admin =
          it.admin.copy(
            inspectedCommitSha = null,
            inspectedCommitPath = null,
            inspectedCommitJson = null,
          )
      )
    }
  }

  fun stageRevertFromInspectedCommit() {
    touchDeveloperActivity()
    val admin = _uiState.value.admin
    val path = admin.inspectedCommitPath ?: return
    val commitSha = admin.inspectedCommitSha ?: return
    val snapshotJson = admin.inspectedCommitJson ?: return
    val existing = admin.stagedManifests[path] ?: return
    val parsedReleases = OtaJsonCodec.parseReleases(snapshotJson).getOrElse { emptyList() }
    val updated =
      existing.copy(
        releases = parsedReleases,
        editableJson = snapshotJson,
        jsonParseError = null,
        schemaValidation = OtaJsonSchemaValidator.validateManifest(snapshotJson),
        commitMessage = "Revert ${existing.path} to commit ${commitSha.take(7)} [skip ci]",
        isExplicitSnapshotRevert = true,
      )
    _uiState.update {
      it.copy(
        admin =
          it.admin.copy(
            stagedManifests = it.admin.stagedManifests + (path to updated),
            inspectedCommitSha = null,
            inspectedCommitPath = null,
            inspectedCommitJson = null,
            syncBannerMessage =
              "Staged rollback to snapshot ${commitSha.take(7)} in $path. Review and Commit to push.",
          )
      )
    }
    persistStagedDraftsAsync()
    runSimulator()
  }

  // -------------------- REPO TREE SCAN, RELEASES UPLOAD, HALT ALL REGIONS, SELF-UPDATE, SHARE, TELEMETRY --------------------

  fun scanRepositoryTree() {
    touchDeveloperActivity()
    val config = _uiState.value.gitHubConfig
    if (!config.isValidRepoConfig()) {
      emitMessage("Configure GitHub Owner, Repo, and Branch first")
      return
    }
    viewModelScope.launch {
      try {
        val token =
          _uiState.value.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
        _uiState.update { it.copy(admin = it.admin.copy(isScanningTree = true)) }
        val res = gitHubClient.scanReleaseTree(config, token, _uiState.value.admin.devices)
        res.fold(
          onSuccess = { scan ->
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isScanningTree = false,
                    treeScanResult = scan,
                    syncBannerMessage =
                      "Scanned ${scan.totalManifestFiles} manifest(s) across ${scan.discoveredDevices.size} device folder(s).",
                  )
              )
            }
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isScanningTree = false,
                    syncErrorMessage = "Tree scan failed: ${err.message ?: "Error"}",
                  )
              )
            }
          },
        )
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isScanningTree = false)) }
      }
    }
  }

  fun syncUnlistedDevicesFromScan() {
    touchDeveloperActivity()
    val scan = _uiState.value.admin.treeScanResult ?: return
    if (scan.unlistedDevices.isEmpty()) {
      emitMessage("No unlisted devices detected in repository tree")
      return
    }
    val existingDevices = _uiState.value.admin.devices.toMutableList()
    val addedCodenames = mutableListOf<String>()
    scan.unlistedDevices.forEach { codename ->
      if (existingDevices.none { it.codename.equals(codename, ignoreCase = true) }) {
        existingDevices +=
          DeviceRegistryEntry(
            codename = codename.lowercase(Locale.US),
            displayName = codename.replace('_', ' ').uppercase(Locale.US),
            soc = "Unspecified",
            partitionNotes = "A/B Virtual",
            dynamicPartitions = true,
            buildTags = "release-keys",
            defaultFallbackToFull = true,
          )
        addedCodenames += codename
      }
    }
    val discoveredRegions = scan.deviceRegionsMap.values.flatten().distinct()
    val existingRegions = _uiState.value.admin.regions.toMutableList()
    discoveredRegions.forEach { regCode ->
      if (existingRegions.none { it.code.equals(regCode, ignoreCase = true) }) {
        existingRegions += RegionRegistryEntry(code = regCode, carrierTag = regCode.uppercase(Locale.US), isActive = true)
      }
    }
    _uiState.update { state ->
      state.copy(
        admin =
          state.admin.copy(
            devices = existingDevices,
            regions = existingRegions,
            removedDeviceCodenames = state.admin.removedDeviceCodenames - addedCodenames.toSet(),
            hasLocalRegistryEdits = true,
            treeScanResult = scan.copy(unlistedDevices = emptyList(), registryDevicesCount = existingDevices.size),
            syncBannerMessage = "Added ${addedCodenames.size} discovered device(s) to local registry. Tap Push Registry to commit.",
          )
      )
    }
    viewModelScope.launch {
      configStore.saveDeviceRegistryJson(SecureConfigStore.encodeDevices(existingDevices))
      configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(existingRegions))
    }
    emitMessage("Synced ${addedCodenames.size} discovered device(s) to registry")
  }

  fun pullDiscoveredManifestsForDevice(deviceCodename: String) {
    touchDeveloperActivity()
    val scan = _uiState.value.admin.treeScanResult ?: return
    val regions = scan.deviceRegionsMap[deviceCodename.lowercase(Locale.US)].orEmpty()
    if (regions.isEmpty()) {
      emitMessage("No manifests found under $deviceCodename")
      return
    }
    val config = _uiState.value.gitHubConfig
    viewModelScope.launch {
      try {
        val token =
          _uiState.value.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
        _uiState.update { it.copy(admin = it.admin.copy(isSyncingGitHub = true)) }
        val stagedMap = _uiState.value.admin.stagedManifests.toMutableMap()
        var firstPath: String? = null
        var pulled = 0
        regions.forEach { reg ->
          gitHubClient.fetchContentsFile(config, deviceCodename, reg, token).onSuccess { remote ->
            if (firstPath == null) firstPath = remote.path
            if (remote.existedOnGitHub) pulled++
            val pretty = OtaJsonCodec.serializeReleases(remote.releases)
            stagedMap[remote.path] =
              StagedManifest(
                path = remote.path,
                device = deviceCodename.lowercase(Locale.US),
                region = reg,
                remoteSha = remote.sha,
                existedOnGitHub = remote.existedOnGitHub,
                originalJson = pretty,
                originalReleases = remote.releases,
                releases = remote.releases,
                editableJson = pretty,
                schemaValidation = OtaJsonSchemaValidator.validateManifest(pretty),
                commitMessage = "Update $deviceCodename $reg OTA manifest [skip ci]",
              )
          }
        }
        _uiState.update { state ->
          state.copy(
            admin =
              state.admin.copy(
                isSyncingGitHub = false,
                stagedManifests = stagedMap,
                activeManifestPath = firstPath ?: state.admin.activeManifestPath,
                section = DeveloperSection.ROLLOUT,
                syncBannerMessage = "Pulled $pulled discovered manifest(s) for $deviceCodename.",
              )
          )
        }
        persistStagedDraftsAsync()
        runSimulator()
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isSyncingGitHub = false)) }
      }
    }
  }

  fun loadGitHubReleases() {
    touchDeveloperActivity()
    val config = _uiState.value.gitHubConfig
    if (!config.isValidRepoConfig()) {
      emitMessage("Configure GitHub Owner, Repo, and Branch first")
      return
    }
    viewModelScope.launch {
      try {
        val token =
          _uiState.value.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
        _uiState.update { it.copy(admin = it.admin.copy(isLoadingReleases = true)) }
        gitHubClient.listGitHubReleases(config, token).fold(
          onSuccess = { list ->
            _uiState.update { state ->
              val currentTag = state.admin.selectedReleaseTag
              val resolvedTag =
                if (currentTag.isNotBlank() && list.any { it.tagName == currentTag }) currentTag
                else list.firstOrNull()?.tagName.orEmpty()
              state.copy(
                admin =
                  state.admin.copy(
                    isLoadingReleases = false,
                    gitHubReleases = list,
                    selectedReleaseTag = resolvedTag,
                    assetUploadStatus = "Loaded ${list.size} GitHub Release(s).",
                  )
              )
            }
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isLoadingReleases = false,
                    assetUploadStatus = "Failed loading releases: ${err.message ?: "Error"}",
                  )
              )
            }
          },
        )
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isLoadingReleases = false)) }
      }
    }
  }

  fun selectGitHubReleaseTag(tag: String) {
    touchDeveloperActivity()
    _uiState.update { it.copy(admin = it.admin.copy(selectedReleaseTag = tag)) }
  }

  fun createGitHubRelease(tagName: String, title: String, notes: String) {
    touchDeveloperActivity()
    val config = _uiState.value.gitHubConfig
    val cleanTag = tagName.trim()
    if (cleanTag.isEmpty()) {
      emitMessage("Enter a release tag name (e.g. nextos-1.0-112)")
      return
    }
    viewModelScope.launch {
      try {
        val pat = _uiState.value.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
        if (pat.isBlank()) {
          emitMessage("Save a GitHub PAT with Contents write permission in Setup first")
          return@launch
        }
        _uiState.update {
          it.copy(admin = it.admin.copy(isLoadingReleases = true, assetUploadStatus = "Creating release $cleanTag..."))
        }
        gitHubClient.createGitHubRelease(config, cleanTag, title, notes, pat).fold(
          onSuccess = { created ->
            _uiState.update { state ->
              val updatedList = listOf(created) + state.admin.gitHubReleases.filterNot { it.tagName == created.tagName }
              state.copy(
                admin =
                  state.admin.copy(
                    isLoadingReleases = false,
                    gitHubReleases = updatedList,
                    selectedReleaseTag = created.tagName,
                    assetUploadStatus = "Created GitHub Release '${created.tagName}'. Ready to upload ROM ZIP.",
                  )
              )
            }
            emitMessage("Created GitHub Release ${created.tagName}")
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isLoadingReleases = false,
                    assetUploadStatus = "Create release failed: ${err.message ?: "Error"}",
                  )
              )
            }
          },
        )
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isLoadingReleases = false)) }
      }
    }
  }

  fun uploadFileToGitHubRelease(uri: Uri, releaseTag: String) {
    touchDeveloperActivity()
    val releaseObj =
      _uiState.value.admin.gitHubReleases.firstOrNull { it.tagName == releaseTag }
        ?: run {
          emitMessage("Select or create a GitHub Release tag first")
          return
        }
    viewModelScope.launch {
      try {
        val pat = _uiState.value.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
        if (pat.isBlank()) {
          emitMessage("Save a GitHub PAT in Setup first")
          return@launch
        }
        _uiState.update {
          it.copy(
            admin =
              it.admin.copy(
                isUploadingAsset = true,
                assetUploadStatus = "Computing SHA-256 & byte size before upload...",
              )
          )
        }

        val resolver = getApplication<Application>().contentResolver
        val rawDisplayName =
          resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
          } ?: "ota_package_${System.currentTimeMillis()}.zip"
        val fileName = rawDisplayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")

        val digestPair =
          withContext(Dispatchers.IO) {
            runCatching {
              val md = MessageDigest.getInstance("SHA-256")
              var total = 0L
              val buf = ByteArray(65536)
              resolver.openInputStream(uri)?.use { input ->
                while (true) {
                  val read = input.read(buf)
                  if (read <= 0) break
                  md.update(buf, 0, read)
                  total += read
                }
              } ?: error("Unable to read selected file")
              val hex = md.digest().joinToString("") { "%02x".format(Locale.US, it) }
              total to hex
            }
          }

        val (fileSize, shaHex) =
          digestPair.getOrElse { err ->
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isUploadingAsset = false,
                    assetUploadStatus = "File read failed: ${err.message ?: "Error"}",
                  )
              )
            }
            return@launch
          }

        _uiState.update {
          it.copy(
            admin =
              it.admin.copy(
                assetUploadStatus = "Uploading $fileName (${Formatters.formatBytes(fileSize)}) to ${releaseObj.tagName}...",
              )
          )
        }

        val uploadRes =
          gitHubClient.uploadReleaseAsset(
            uploadUrlTemplate = releaseObj.uploadUrl,
            fileName = fileName,
            contentType = "application/zip",
            contentLength = fileSize,
            openStream = {
              resolver.openInputStream(uri) ?: error("Unable to open selected file stream")
            },
            token = pat,
            onProgress = { uploaded, total ->
              val pct = if (total > 0L) ((uploaded * 100L) / total).coerceIn(0L, 100L) else 0L
              _uiState.update { st ->
                st.copy(
                  admin =
                    st.admin.copy(
                      assetUploadStatus = "Uploading $fileName: $pct% (${Formatters.formatBytes(uploaded)} / ${Formatters.formatBytes(total)})"
                    )
                )
              }
            },
          )

        uploadRes.fold(
          onSuccess = { uploadedAsset ->
            val sidecarBytes = "$shaHex  $fileName\n".toByteArray(Charsets.UTF_8)
            val sidecarRes =
              gitHubClient.uploadReleaseAsset(
                uploadUrlTemplate = releaseObj.uploadUrl,
                fileName = "$fileName.sha256",
                contentType = "text/plain",
                contentLength = sidecarBytes.size.toLong(),
                openStream = { ByteArrayInputStream(sidecarBytes) },
                token = pat,
              )
            val sidecarNote = if (sidecarRes.isSuccess) " + .sha256 sidecar uploaded" else ""
            _uiState.update { state ->
              state.copy(
                admin =
                  state.admin.copy(
                    isUploadingAsset = false,
                    assetUploadStatus = "Uploaded ${uploadedAsset.name}$sidecarNote! URL, byte size & SHA-256 populated.",
                    builder =
                      state.admin.builder.copy(
                        url = uploadedAsset.downloadUrl,
                        sizeBytesInput = uploadedAsset.sizeBytes.toString(),
                        sha256 = shaHex,
                        digestStatusMessage = "Auto-filled from GitHub Release upload (${uploadedAsset.name}).",
                      ),
                  )
              )
            }
            emitMessage("Uploaded ROM ZIP + auto-filled URL, size & SHA-256")
            loadGitHubReleases()
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isUploadingAsset = false,
                    assetUploadStatus = "Upload failed: ${err.message ?: "Error"}",
                  )
              )
            }
          },
        )
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isUploadingAsset = false)) }
      }
    }
  }

  fun haltBuildAcrossAllRegions(targetIncrementalOrBuild: String, reason: String) {
    touchDeveloperActivity()
    val builder = _uiState.value.admin.builder
    val targetDevice = resolveDeviceCodename(builder.device)
    if (targetDevice.isBlank()) {
      emitMessage("Select a target device first")
      return
    }
    val cleanTarget = targetIncrementalOrBuild.trim()
    val cleanReason = reason.trim().ifBlank { "Emergency multi-region engineering halt" }
    val config = _uiState.value.gitHubConfig
    val activeRegions = _uiState.value.admin.regions.filter { it.isActive }
    if (activeRegions.isEmpty()) {
      emitMessage("No active regions configured")
      return
    }

    viewModelScope.launch {
      try {
        val pat = _uiState.value.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
        if (pat.isBlank()) {
          emitMessage("Save a GitHub PAT with write permission in Setup first")
          return@launch
        }
        _uiState.update {
          it.copy(
            admin =
              it.admin.copy(
                isSyncingGitHub = true,
                syncErrorMessage = null,
                syncBannerMessage = null,
              )
          )
        }

        val stagedMap = _uiState.value.admin.stagedManifests.toMutableMap()
        val writes = mutableListOf<AtomicFileWrite>()
        var haltedReleaseCount = 0

        val haltedRegionCodes = mutableSetOf<String>()
        for (reg in activeRegions) {
          val fetched = gitHubClient.fetchContentsFile(config, targetDevice, reg.code, pat).getOrNull()
          if (fetched != null && fetched.existedOnGitHub && fetched.releases.isNotEmpty()) {
            var regionChanged = false
            val updatedReleases =
              fetched.releases.map { rel ->
                val matchesTarget =
                  cleanTarget.isEmpty() ||
                    rel.toIncremental.equals(cleanTarget, ignoreCase = true) ||
                    rel.buildId.equals(cleanTarget, ignoreCase = true) ||
                    rel.releaseId.equals(cleanTarget, ignoreCase = true)
                if (matchesTarget && (rel.status == ReleaseStatus.ACTIVE || rel.status == ReleaseStatus.SCHEDULED)) {
                  regionChanged = true
                  haltedReleaseCount++
                  rel.copy(halted = true, status = ReleaseStatus.HALTED, haltReason = cleanReason)
                } else {
                  rel
                }
              }
            if (regionChanged) {
              val json = OtaJsonCodec.serializeReleases(updatedReleases)
              val validation = OtaJsonSchemaValidator.validateManifest(json)
              if (validation.isValid) {
                val userFeedJson =
                  OtaJsonCodec.serializeUserDownloadFeed(
                    device = targetDevice,
                    region = reg.code,
                    releases = updatedReleases,
                    updatedAtIso = currentUtcIso(),
                  )
                writes += AtomicFileWrite(path = fetched.path, utf8Content = json)
                writes +=
                  AtomicFileWrite(
                    path = config.userDownloadsPath(targetDevice, reg.code),
                    utf8Content = userFeedJson,
                  )
                haltedRegionCodes += reg.code.trim().lowercase(Locale.US)
                stagedMap[fetched.path] =
                  StagedManifest(
                    path = fetched.path,
                    device = targetDevice,
                    region = reg.code,
                    remoteSha = fetched.sha,
                    existedOnGitHub = true,
                    originalJson = json,
                    originalReleases = updatedReleases,
                    releases = updatedReleases,
                    editableJson = json,
                    schemaValidation = validation,
                    commitMessage = "Emergency halt $targetDevice ${cleanTarget.ifEmpty { "active" }} [skip ci]",
                    lastSyncStatus = "Halted across regions",
                  )
              }
            }
          }
        }

        if (writes.isEmpty()) {
          _uiState.update {
            it.copy(
              admin =
                it.admin.copy(
                  isSyncingGitHub = false,
                  syncBannerMessage = "No matching active releases found on GitHub for $targetDevice${if (cleanTarget.isNotBlank()) " ($cleanTarget)" else ""}.",
                )
            )
          }
          return@launch
        }

        val regionCount = haltedRegionCodes.size.coerceAtLeast(1)
        val commitRes =
          gitHubClient.commitFilesAtomically(
            config = config,
            writes = writes,
            commitMessage = "Emergency halt $targetDevice ($haltedReleaseCount release(s) across $regionCount region(s)) [skip ci]",
            token = pat,
          )

        commitRes.fold(
          onSuccess = { batch ->
            val refreshedMap = stagedMap.toMutableMap()
            for ((path, stagedEntry) in stagedMap) {
              if (stagedEntry.device == targetDevice && stagedEntry.region.lowercase(Locale.US) in haltedRegionCodes) {
                val freshBlobSha =
                  batch.fileBlobShas[path]
                    ?: runCatching { gitHubClient.fetchRemoteFileSha(config, path, pat) }.getOrNull()
                if (freshBlobSha != null) {
                  refreshedMap[path] = stagedEntry.copy(
                    remoteSha = freshBlobSha,
                    lastCommitUrl = batch.commitUrl,
                    lastSyncStatus = "Halted (${batch.commitSha.take(7)})",
                  )
                }
              }
            }
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isSyncingGitHub = false,
                    stagedManifests = refreshedMap,
                    syncBannerMessage =
                      "Halted $haltedReleaseCount release(s) across $regionCount region(s) in atomic commit ${batch.commitSha.take(7)}.",
                  )
              )
            }
            persistStagedDraftsAsync()
            runSimulator()
            emitMessage("Halted across $regionCount region(s) (${batch.commitSha.take(7)})")
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isSyncingGitHub = false,
                    syncErrorMessage = "Multi-region halt commit failed: ${err.message ?: "Error"}",
                  )
              )
            }
          },
        )
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isSyncingGitHub = false)) }
      }
    }
  }

  fun checkSelfAppUpdate() {
    val config = _uiState.value.gitHubConfig
    if (!config.isValidRepoConfig()) {
      emitMessage("Configure GitHub Owner and Repo first")
      return
    }
    viewModelScope.launch {
      try {
        _uiState.update { it.copy(admin = it.admin.copy(isCheckingSelfUpdate = true)) }
        val ctx = getApplication<Application>()
        val pkgInfo =
          runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
        val versionName =
          pkgInfo?.versionName?.takeIf { it.isNotBlank() }
            ?: com.example.data.model.NextOsConfig.DISPLAY_VERSION
        val versionCode = pkgInfo?.let { PackageInfoCompat.getLongVersionCode(it) } ?: 1L
        // Public release check works without any PAT; never lock out updates if token is unset.
        gitHubClient.fetchLatestAppRelease(config, versionName, versionCode, token = "").fold(
          onSuccess = { info ->
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isCheckingSelfUpdate = false,
                    selfUpdateInfo = info,
                  )
              )
            }
            emitMessage(info.statusSummary)
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(
                admin =
                  it.admin.copy(
                    isCheckingSelfUpdate = false,
                    syncErrorMessage = "App update check failed: ${err.message ?: "Error"}",
                  )
              )
            }
          },
        )
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isCheckingSelfUpdate = false)) }
      }
    }
  }

  fun computeBuilderLivePreview(): UpdateResolution {
    val admin = _uiState.value.admin
    val builder = admin.builder
    val sim = admin.inspector
    val targetDevice = resolveDeviceCodename(builder.device.ifBlank { sim.device })
    val targetRegion =
      builder.selectedRegions.firstOrNull()
        ?: sim.region.trim().lowercase(Locale.US).ifBlank {
          admin.regions.firstOrNull { it.isActive }?.code.orEmpty()
        }
    val draftRelease = builder.buildReleaseForRegion(targetRegion).copy(device = targetDevice)
    val existing = admin.stagedManifests.values.flatMap { it.releases }
    val combined =
      existing.filterNot { it.releaseId == draftRelease.releaseId } + draftRelease
    val evalMillis = OtaResolver.parseIsoMillis(sim.simulatedTimeIso) ?: System.currentTimeMillis()
    return OtaResolver.resolve(
      releases = combined,
      device = targetDevice,
      region = targetRegion,
      currentIncremental = sim.currentIncremental.ifBlank { builder.fromIncremental },
      channelFilter = sim.channelFilter,
      clientBucket = sim.bucket,
      evaluationTimeMillis = evalMillis,
      deviceContext = sim.toDeviceQueryContext(),
      deviceAliases = aliasesForDevice(targetDevice),
    )
  }

  fun exportShareConfigJson(): String {
    val state = _uiState.value
    return ConfigShareCodec.encodeToJson(
      ShareableOtaConfig(
        owner = state.gitHubConfig.owner,
        repo = state.gitHubConfig.repo,
        branch = state.gitHubConfig.branch,
        dataRoot = state.gitHubConfig.dataRoot,
        device = state.updater.device.ifBlank { state.admin.builder.device },
        region = state.updater.region,
        channel = state.updater.channelFilter?.wireValue,
      )
    )
  }

  fun exportShareConfigDeepLink(): String {
    val state = _uiState.value
    return ConfigShareCodec.encodeToDeepLink(
      ShareableOtaConfig(
        owner = state.gitHubConfig.owner,
        repo = state.gitHubConfig.repo,
        branch = state.gitHubConfig.branch,
        dataRoot = state.gitHubConfig.dataRoot,
        device = state.updater.device.ifBlank { state.admin.builder.device },
        region = state.updater.region,
        channel = state.updater.channelFilter?.wireValue,
      )
    )
  }

  fun importShareConfig(rawInput: String): Boolean {
    val parsed = ConfigShareCodec.parse(rawInput)
    return parsed.fold(
      onSuccess = { shared ->
        val nextCfg =
          GitHubConfig(
            owner = shared.owner,
            repo = shared.repo,
            branch = shared.branch,
            dataRoot = shared.dataRoot,
          )
        val parsedChannel = shared.channel?.let { ReleaseChannel.fromWire(it) }
        _uiState.update { state ->
          state.copy(
            gitHubConfig = nextCfg,
            updater =
              state.updater.copy(
                device = shared.device.ifBlank { state.updater.device },
                region = shared.region.ifBlank { state.updater.region },
                channelFilter = parsedChannel ?: state.updater.channelFilter,
              ),
          )
        }
        viewModelScope.launch {
          configStore.saveGitHubConfig(nextCfg)
          val u = _uiState.value.updater
          configStore.saveUpdaterContext(u.device, u.region, u.currentIncremental)
        }
        emitMessage("Imported shared OTA feed: ${nextCfg.owner}/${nextCfg.repo} (${shared.device}/${shared.region})")
        syncPublicRegistrySilently(nextCfg)
        true
      },
      onFailure = { err ->
        emitMessage("Invalid share config: ${err.message ?: "Parse error"}")
        false
      },
    )
  }

  fun handleIncomingDeepLink(uri: Uri?) {
    val parsed = ConfigShareCodec.parseAndroidUri(uri) ?: return
    parsed.fold(
      onSuccess = { shared ->
        importShareConfig(ConfigShareCodec.encodeToDeepLink(shared))
        navigateToPortal(PortalRoute.USER)
      },
      onFailure = { err ->
        emitMessage("Invalid nextos:// link: ${err.message ?: "Error"}")
      },
    )
  }

  fun saveTelemetrySettings(optInEnabled: Boolean, webhookUrl: String) {
    touchDeveloperActivity()
    val cleanUrl = webhookUrl.trim()
    if (optInEnabled && cleanUrl.isNotEmpty() && !cleanUrl.startsWith("https://")) {
      emitMessage("Webhook URL must begin with https://")
      return
    }
    val next = RolloutTelemetrySettings(optInEnabled = optInEnabled, webhookUrl = cleanUrl)
    _uiState.update { it.copy(admin = it.admin.copy(telemetrySettings = next)) }
    viewModelScope.launch { configStore.saveTelemetrySettings(next) }
    emitMessage(if (optInEnabled) "Opt-in rollout telemetry enabled" else "Rollout telemetry disabled")
  }

  private fun handleVerificationTelemetry(release: OtaRelease, status: DownloadStatus) {
    val eventType =
      when (status) {
        DownloadStatus.VERIFIED_OK -> "download_verified_ok"
        DownloadStatus.VERIFIED_MISMATCH -> "sha_mismatch"
        DownloadStatus.FAILED -> "download_failed"
        else -> return
      }
    viewModelScope.launch {
      val currentStats = _uiState.value.admin.telemetryStats
      val nextStats =
        when (status) {
          DownloadStatus.VERIFIED_OK ->
            currentStats.copy(
              downloadsSucceeded = currentStats.downloadsSucceeded + 1,
              lastEventSummary = "$eventType (${release.device}/${release.region} -> ${release.toIncremental})",
            )
          DownloadStatus.VERIFIED_MISMATCH ->
            currentStats.copy(
              shaMismatches = currentStats.shaMismatches + 1,
              lastEventSummary = "$eventType (${release.device}/${release.region} -> ${release.toIncremental})",
            )
          DownloadStatus.FAILED ->
            currentStats.copy(
              downloadsFailed = currentStats.downloadsFailed + 1,
              lastEventSummary = "$eventType (${release.device}/${release.region} -> ${release.toIncremental})",
            )
          else -> currentStats
        }
      _uiState.update { it.copy(admin = it.admin.copy(telemetryStats = nextStats)) }
      configStore.saveTelemetryStats(nextStats)

      val settings = _uiState.value.admin.telemetrySettings
      if (settings.optInEnabled && settings.webhookUrl.startsWith("https://")) {
        val payload =
          JSONObject().apply {
            put("event", eventType)
            put("device", release.device)
            put("region", release.region)
            put("package_type", release.packageType.wireValue)
            put("to_incremental", release.toIncremental)
            put("size_bytes", release.sizeBytes)
            put("status", status.name)
            put("timestamp_utc", currentUtcIso())
          }
        gitHubClient.postRolloutTelemetryEvent(settings.webhookUrl, payload).onSuccess {
          val bumped = _uiState.value.admin.telemetryStats.let {
            it.copy(webhookEventsSent = it.webhookEventsSent + 1)
          }
          _uiState.update { st -> st.copy(admin = st.admin.copy(telemetryStats = bumped)) }
          configStore.saveTelemetryStats(bumped)
        }
      }
    }
  }

  private fun persistStagedDraftsAsync() {
    val snapshot = _uiState.value.admin.stagedManifests
    viewModelScope.launch { configStore.saveStagedDrafts(snapshot) }
  }

  // -------------------- FILTERS & SIMULATOR --------------------

  fun updateFilters(transform: (ReleaseFilterState) -> ReleaseFilterState) {
    touchDeveloperActivity()
    _uiState.update { state ->
      state.copy(admin = state.admin.copy(filters = transform(state.admin.filters)))
    }
  }

  fun updateInspector(transform: (InspectorSimulatorState) -> InspectorSimulatorState) {
    touchDeveloperActivity()
    _uiState.update { state ->
      state.copy(admin = state.admin.copy(inspector = transform(state.admin.inspector)))
    }
  }

  fun runSimulator() {
    val admin = _uiState.value.admin
    val sim = admin.inspector
    val allReleases = admin.stagedManifests.values.flatMap { it.releases }
    val evalMillis = OtaResolver.parseIsoMillis(sim.simulatedTimeIso) ?: System.currentTimeMillis()

    val effectiveSimDevice = resolveDeviceCodename(sim.device)
    val res =
      OtaResolver.resolve(
        releases = allReleases,
        device = effectiveSimDevice,
        region = sim.region,
        currentIncremental = sim.currentIncremental,
        channelFilter = sim.channelFilter,
        clientBucket = sim.bucket,
        evaluationTimeMillis = evalMillis,
        deviceContext = sim.toDeviceQueryContext(),
        deviceAliases = aliasesForDevice(sim.device),
      )
    _uiState.update { state ->
      state.copy(admin = state.admin.copy(inspector = sim.copy(result = res)))
    }
  }

  fun currentUtcIso(offsetHours: Long = 0L): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
    sdf.timeZone = TimeZone.getTimeZone("UTC")
    return sdf.format(Date(System.currentTimeMillis() + offsetHours * 3_600_000L))
  }

  // -------------------- DEVELOPER AI ASSISTANT --------------------

  fun updateAiApiKeyInput(input: String) = aiHandler.updateApiKeyInput(input)

  fun updateAiBaseUrlInput(input: String) = aiHandler.updateApiBaseUrlInput(input)

  fun toggleShowAiApiKey() = aiHandler.toggleShowApiKey()

  fun selectAiModel(model: String) = aiHandler.selectModel(model)

  fun setAiModelSelectionMode(mode: com.example.data.ai.AiModelSelectionMode) =
    aiHandler.setModelSelectionMode(mode)

  fun saveAndTestAiApiKey() = aiHandler.saveAndTestApiKey()

  fun clearAiApiKey() = aiHandler.clearApiKey()

  fun sendAiMessage(prompt: String) = aiHandler.sendUserMessage(prompt)

  fun refreshAiAudit() {
    touchDeveloperActivity()
    aiHandler.refreshAuditReport()
  }

  fun confirmPendingAiAction(confirmationId: String) = aiHandler.confirmPendingAction(confirmationId)

  fun cancelPendingAiAction(confirmationId: String) = aiHandler.cancelPendingAction(confirmationId)

  fun addAiMemory(
    category: AiMemoryCategory,
    title: String,
    content: String,
    dueDateIso: String = "",
  ) = aiHandler.addMemoryItem(category, title, content, dueDateIso)

  fun deleteAiMemory(memoryId: String) = aiHandler.deleteMemoryItem(memoryId)

  fun clearAiChatHistory() = aiHandler.clearChatHistory()

  private data class RegistrySyncWrite(
    val write: AtomicFileWrite,
    val devices: List<DeviceRegistryEntry>,
    val regions: List<RegionRegistryEntry>,
  )

  private fun activeDeviceTombstones(adminState: AdminUiState): Set<String> =
    (adminState.removedDeviceCodenames +
      adminState.tombstones
        .filter { it.entityType == DeletedEntityType.DEVICE }
        .map { it.normalizedId() })
      .map { it.trim().lowercase(Locale.US) }
      .filter { it.isNotEmpty() }
      .toSet()

  private fun activeRegionTombstones(adminState: AdminUiState): Set<String> =
    (adminState.removedRegionCodes +
      adminState.tombstones
        .filter { it.entityType == DeletedEntityType.REGION }
        .map { it.normalizedId() })
      .map { it.trim().lowercase(Locale.US) }
      .filter { it.isNotEmpty() }
      .toSet()

  private fun fallbackRegion(regions: List<RegionRegistryEntry>): String =
    regions.firstOrNull { it.isActive }?.code.orEmpty()

  private suspend fun prepareRegistryWriteIfMissing(
    config: GitHubConfig,
    token: String,
    targetDevices: Set<String>,
    targetRegions: Set<String>,
  ): RegistrySyncWrite? {
    val adminState = _uiState.value.admin
    val deletedDevs = activeDeviceTombstones(adminState)
    val deletedRegs = activeRegionTombstones(adminState)
    val cleanDevices =
      targetDevices.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() && it !in deletedDevs }.toSet()
    val cleanRegions =
      targetRegions.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() && it !in deletedRegs }.toSet()
    if (cleanDevices.isEmpty() && cleanRegions.isEmpty()) return null

    val regPath = config.registryPath()
    val remoteFetch =
      runCatching { gitHubClient.fetchRawContentsAtPath(config, regPath, token, parseAsReleases = false).getOrNull() }
        .getOrNull()
        ?: return null
    val (remoteDevs, remoteRegs) =
      if (remoteFetch.existedOnGitHub) {
        OtaJsonCodec.parseRegistry(remoteFetch.rawJson).getOrNull() ?: (emptyList<DeviceRegistryEntry>() to emptyList())
      } else {
        emptyList<DeviceRegistryEntry>() to emptyList()
      }
    val remoteDeleted =
      if (remoteFetch.existedOnGitHub) OtaJsonCodec.parseRegistryDeletedIds(remoteFetch.rawJson)
      else emptySet()
    val allDeletedDevs = deletedDevs + remoteDeleted
    val allDeletedRegs = deletedRegs + remoteDeleted

    val existingDevCodes = remoteDevs.map { it.codename.trim().lowercase(Locale.US) }.toSet()
    val existingRegCodes = remoteRegs.map { it.code.trim().lowercase(Locale.US) }.toSet()
    val missingDevices = cleanDevices.filter { it !in existingDevCodes && it !in allDeletedDevs }
    val missingRegions = cleanRegions.filter { it !in existingRegCodes && it !in allDeletedRegs }
    if (missingDevices.isEmpty() && missingRegions.isEmpty()) return null

    val candidateDevices =
      buildList {
        addAll(adminState.devices.filterNot { it.codename.trim().lowercase(Locale.US) in allDeletedDevs })
        missingDevices.forEach { code ->
          if (none { it.codename.equals(code, ignoreCase = true) }) {
            add(
              DeviceRegistryEntry(
                codename = code,
                displayName = code.replace('_', ' ').uppercase(Locale.US),
                soc = "Unspecified",
                partitionNotes = "A/B Virtual",
                dynamicPartitions = true,
                buildTags = "release-keys",
                defaultFallbackToFull = true,
              )
            )
          }
        }
      }
    val candidateRegions =
      buildList {
        addAll(adminState.regions.filterNot { it.code.trim().lowercase(Locale.US) in allDeletedRegs })
        missingRegions.forEach { code ->
          if (none { it.code.equals(code, ignoreCase = true) }) {
            add(RegionRegistryEntry(code = code, carrierTag = code.uppercase(Locale.US), isActive = true))
          }
        }
      }
    val merged =
      ManifestSyncMerger.mergeRegistry(
        remoteDevices = remoteDevs,
        localDevices = candidateDevices,
        removedDeviceCodenames = allDeletedDevs,
        remoteRegions = remoteRegs,
        localRegions = candidateRegions,
        removedRegionCodes = allDeletedRegs,
      )
    val allDeletedIds = adminState.deletedIds + allDeletedDevs + allDeletedRegs
    val payload = OtaJsonCodec.serializeRegistry(merged.devices, merged.regions, deletedIds = allDeletedIds)
    return RegistrySyncWrite(
      write = AtomicFileWrite(path = regPath, utf8Content = payload),
      devices = merged.devices,
      regions = merged.regions,
    )
  }

  // -------------------- UPDATE QUERIES, ADMIN HEALTH & BULK GUARD --------------------

  fun updateQueryFilter(transform: (UpdateQueryFilter) -> UpdateQueryFilter) {
    touchDeveloperActivity()
    _uiState.update { state ->
      state.copy(admin = state.admin.copy(queryFilter = transform(state.admin.queryFilter)))
    }
  }

  fun isStaleFallbackActiveForCurrentFeed(): Boolean {
    val state = _uiState.value
    val cfg = state.gitHubConfig
    if (!cfg.isValidRepoConfig()) return false
    val dev = resolveDeviceCodename(state.updater.device).trim().lowercase(Locale.US)
    val reg = state.updater.region.trim().lowercase(Locale.US)
    if (dev.isBlank() || reg.isBlank()) return false
    val path = cfg.manifestPath(dev, reg)
    return gitHubClient.isStaleFallbackActive(buildRawKey(cfg, path))
  }

  // -------------------- LIVE DIAGNOSTICS & ROOT CAUSE --------------------

  fun openDiagnostics() {
    val s = _uiState.value
    if (s.portalRoute != PortalRoute.DEVELOPER || !s.admin.isDeveloperUnlocked) {
      return
    }
    _uiState.update { it.copy(showDiagnosticsSheet = true) }
  }

  fun dismissDiagnostics() {
    _uiState.update { it.copy(showDiagnosticsSheet = false) }
  }

  fun clearDiagnostics() {
    val s = _uiState.value
    if (s.portalRoute != PortalRoute.DEVELOPER || !s.admin.isDeveloperUnlocked) {
      return
    }
    diagnosticLogger.clear()
  }

  fun buildDiagnosticReport(): String =
    OtaDiagnosticsHelper.buildRedactedReport(_uiState.value, diagnosticLogger)

  fun runAdminPhoneTestDiagnostics(
    rawDevice: String,
    rawRegion: String,
    currentBuild: String,
    bucket: Int,
    allReleases: List<OtaRelease>,
    resolution: UpdateResolution,
  ) {
    val state = _uiState.value
    OtaDiagnosticsHelper.recordAdminPhoneTest(
      state = state,
      logger = diagnosticLogger,
      rawDevice = rawDevice,
      resolvedDevice = resolveDeviceCodename(rawDevice),
      rawRegion = rawRegion,
      currentBuild = currentBuild,
      bucket = bucket,
      allReleases = allReleases,
      resolution = resolution,
    )
  }

  private fun recordDiagnosticClassification(
    source: DiagnosticSource,
    config: GitHubConfig,
    rawDeviceInput: String,
    resolvedDevice: String,
    rawRegionInput: String,
    normalizedRegion: String,
    hasReadToken: Boolean,
    manifestError: String?,
    manifestReleases: List<OtaRelease>,
    feedError: String?,
    userDownloadFeed: com.example.data.model.UserDownloadFeed?,
    servedStaleCache: Boolean,
  ) {
    val state = _uiState.value
    val manifestCode =
      manifestError?.let { Regex("""HTTP\s+(\d{3})""").find(it)?.groupValues?.get(1)?.toIntOrNull() }
    val feedCode =
      feedError?.let { Regex("""HTTP\s+(\d{3})""").find(it)?.groupValues?.get(1)?.toIntOrNull() }
    val uiHidingValid =
      state.updater.resolution is UpdateResolution.NoUpdateAvailable &&
        manifestReleases.any { rel ->
          !rel.halted &&
            rel.status == ReleaseStatus.ACTIVE &&
            rel.region.trim().equals(normalizedRegion, ignoreCase = true) &&
            (state.updater.channelFilter == null || rel.channel == state.updater.channelFilter) &&
            rel.rolloutSlab.containsBucket(state.updater.clientBucket) &&
            OtaIntegrityGuard.validateReleaseForUserDownload(rel) is IntegrityCheckResult.Valid
        }
    val classification =
      OtaRootCauseClassifier.classify(
        RootCauseDiagnosticInput(
          source = source,
          config = config,
          rawDeviceInput = rawDeviceInput,
          resolvedDevice = resolvedDevice,
          rawRegionInput = rawRegionInput,
          normalizedRegion = normalizedRegion,
          currentIncremental = state.updater.currentIncremental,
          clientBucket = state.updater.clientBucket,
          selectedChannel = state.updater.channelFilter,
          hasReadToken = hasReadToken,
          registryDevices = state.admin.devices,
          registryRegions = state.admin.regions,
          manifestFetchAttempted = true,
          manifestHttpCode = manifestCode,
          manifestError = manifestError,
          manifestReleases = manifestReleases,
          feedFetchAttempted = true,
          feedHttpCode = feedCode,
          feedError = feedError,
          userDownloadFeed = userDownloadFeed,
          servedStaleCache = servedStaleCache,
          resolution = state.updater.resolution,
          uiHidingValidMatch = uiHidingValid,
          recentLogs = diagnosticLogger.snapshotEntries(),
        )
      )
    diagnosticLogger.setClassification(classification)
  }

  fun logAdminActivity(action: String, detail: String, isWarning: Boolean = false) {
    val entry =
      SessionActivityEntry(
        id = UUID.randomUUID().toString(),
        timestampLabel = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date()),
        action = action,
        detail = detail,
        isWarning = isWarning,
      )
    _uiState.update { state ->
      state.copy(
        admin = state.admin.copy(activityLog = (listOf(entry) + state.admin.activityLog).take(60))
      )
    }
  }

  fun clearActivityLog() {
    touchDeveloperActivity()
    _uiState.update { state -> state.copy(admin = state.admin.copy(activityLog = emptyList())) }
    emitMessage("Session activity log cleared.")
  }

  fun captureLocalSnapshot(label: String) {
    touchDeveloperActivity()
    val manifests = _uiState.value.admin.stagedManifests
    if (manifests.isEmpty()) {
      emitMessage("No loaded update files to save yet.")
      return
    }
    val snapshot =
      LocalReleaseSnapshot(
        id = UUID.randomUUID().toString(),
        timestampLabel = SimpleDateFormat("MMM d, HH:mm:ss", Locale.US).format(Date()),
        label = label.ifBlank { "Saved state" },
        manifestsJsonByPath = manifests.mapValues { it.value.editableJson },
      )
    _uiState.update { state ->
      state.copy(
        admin =
          state.admin.copy(
            localSnapshots = (listOf(snapshot) + state.admin.localSnapshots).take(12)
          )
      )
    }
    logAdminActivity("Snapshot saved", "${snapshot.label} (${snapshot.manifestsJsonByPath.size} file(s))")
    emitMessage("Saved local backup: ${snapshot.label}")
  }

  fun restoreLocalSnapshot(snapshotId: String) {
    touchDeveloperActivity()
    val snap = _uiState.value.admin.localSnapshots.firstOrNull { it.id == snapshotId } ?: return
    val current = _uiState.value.admin.stagedManifests.toMutableMap()
    var restoredFiles = 0
    var blockedReleases = 0
    snap.manifestsJsonByPath.forEach { (path, json) ->
      val existing = current[path] ?: return@forEach
      val parsed = OtaJsonCodec.parseReleases(json).getOrElse { return@forEach }
      blockedReleases +=
        parsed.count {
          OtaIntegrityGuard.validateReleaseForUserDownload(it) is IntegrityCheckResult.Blocked
        }
      current[path] =
        existing.copy(
          releases = parsed,
          editableJson = json,
          jsonParseError = null,
          schemaValidation = OtaJsonSchemaValidator.validateManifest(json),
          commitMessage = "Restore snapshot: ${snap.label}",
          isExplicitSnapshotRevert = true,
        )
      restoredFiles++
    }
    _uiState.update { state ->
      state.copy(
        admin =
          state.admin.copy(
            stagedManifests = current,
            lastBulkActionSummary =
              "Restored '${snap.label}' ($restoredFiles file(s))" +
                if (blockedReleases > 0) " • $blockedReleases blocked by safety checks." else ".",
          )
      )
    }
    persistStagedDraftsAsync()
    logAdminActivity(
      action = "Snapshot restored",
      detail =
        "${snap.label} ($restoredFiles file(s))" +
          if (blockedReleases > 0) " — $blockedReleases file(s) still protected by safety checks" else "",
      isWarning = blockedReleases > 0,
    )
    emitMessage("Restored '$restoredFiles' file(s) from '${snap.label}'. Review and commit to save online.")
  }

  fun runBulkAdminAction(action: BulkAdminAction): BulkActionResult {
    touchDeveloperActivity()
    val manifests = _uiState.value.admin.stagedManifests
    if (manifests.isEmpty()) {
      val emptyRes =
        BulkActionResult(
          updatedReleases = emptyList(),
          appliedCount = 0,
          skippedCount = 0,
          blockedIds = emptyList(),
          summary = "No staged update files loaded yet. Pull or create one first.",
        )
      _uiState.update { state ->
        state.copy(admin = state.admin.copy(lastBulkActionSummary = emptyRes.summary))
      }
      emitMessage(emptyRes.summary)
      return emptyRes
    }

    // Save an undo point before applying any bulk change.
    captureLocalSnapshot("Before ${action.label}")

    var totalApplied = 0
    var totalSkipped = 0
    val allBlockedIds = mutableListOf<String>()
    val allUpdated = mutableListOf<OtaRelease>()
    val nextMap = manifests.toMutableMap()

    manifests.forEach { (path, staged) ->
      val res = OtaAdminOperations.applyBulkActionWithGuard(staged.releases, action)
      totalApplied += res.appliedCount
      totalSkipped += res.skippedCount
      allBlockedIds += res.blockedIds
      allUpdated += res.updatedReleases
      if (res.appliedCount > 0) {
        val nextJson = OtaJsonCodec.serializeReleases(res.updatedReleases)
        nextMap[path] =
          staged.copy(
            releases = res.updatedReleases,
            editableJson = nextJson,
            jsonParseError = null,
            schemaValidation = OtaJsonSchemaValidator.validateManifest(nextJson),
            commitMessage = "Bulk action: ${action.label} (${res.appliedCount} updated)",
          )
      }
    }

    val summary =
      buildString {
        append("${action.label}: updated $totalApplied")
        if (allBlockedIds.isNotEmpty()) append(", safely blocked ${allBlockedIds.size} unverified/halted")
        if (totalSkipped > 0) append(", skipped $totalSkipped")
        append(".")
      }

    _uiState.update { state ->
      state.copy(
        admin =
          state.admin.copy(
            stagedManifests = nextMap,
            lastBulkActionSummary = summary,
          )
      )
    }
    if (totalApplied > 0) {
      persistStagedDraftsAsync()
    }
    logAdminActivity(
      action = action.label,
      detail = summary,
      isWarning = allBlockedIds.isNotEmpty(),
    )
    emitMessage(summary)
    return BulkActionResult(
      updatedReleases = allUpdated,
      appliedCount = totalApplied,
      skippedCount = totalSkipped,
      blockedIds = allBlockedIds,
      summary = summary,
    )
  }

  // -------------------- BETA & CB APPLICATION WORKFLOW --------------------

  fun openBetaApplicationForm(track: ReleaseChannel) {
    val normalized = if (track == ReleaseChannel.CB) ReleaseChannel.CB else ReleaseChannel.BETA
    _uiState.update { state ->
      state.copy(
        updater =
          state.updater.copy(
            showBetaApplicationDialog = true,
            pendingApplicationTrack = normalized,
          )
      )
    }
  }

  fun dismissBetaApplicationForm() {
    _uiState.update { state ->
      state.copy(updater = state.updater.copy(showBetaApplicationDialog = false))
    }
  }

  fun submitBetaApplication(
    track: ReleaseChannel,
    name: String,
    email: String,
    note: String,
  ): BetaApplication? =
    submitBetaApplication(
      track = track,
      name = name,
      email = email,
      handle = _uiState.value.updater.applicantHandle,
      device = _uiState.value.updater.device,
      region = _uiState.value.updater.region,
      currentBuild = _uiState.value.updater.currentIncremental,
      note = note,
    )

  fun submitBetaApplication(
    track: ReleaseChannel,
    name: String,
    email: String,
    handle: String,
    device: String,
    region: String,
    currentBuild: String,
    note: String,
  ): BetaApplication? {
    val updater = _uiState.value.updater
    val validation =
      OtaBetaApplicationValidator.validateAndBuild(
        schema = _uiState.value.admin.betaFormSchema,
        track = track,
        name = name,
        email = email,
        handle = handle,
        resolvedDevice = resolveDeviceCodename(device.ifBlank { updater.device }),
        region = region.ifBlank { updater.region },
        currentBuild = currentBuild.ifBlank { updater.currentIncremental },
        note = note,
        submittedAtIso = currentUtcIso(),
      )
    if (validation is BetaValidationResult.Invalid) {
      emitMessage(validation.message)
      return null
    }
    val valid = validation as BetaValidationResult.Valid
    val app = valid.application
    val cleanName = valid.cleanName
    val cleanEmail = valid.cleanEmail
    val cleanHandle = valid.cleanHandle
    val cleanDevice = valid.cleanDevice
    val cleanRegion = app.region
    val normalizedTrack = valid.normalizedTrack

    val merged =
      BetaProgramManager.mergeApplications(
        localApps = listOf(app) + _uiState.value.admin.applications.filterNot {
          ((cleanEmail.isNotBlank() && it.applicantEmail.equals(cleanEmail, ignoreCase = true)) ||
            (cleanHandle.isNotBlank() && it.userHandle.equals(cleanHandle, ignoreCase = true))) &&
            it.device.equals(cleanDevice, ignoreCase = true) &&
            it.track == normalizedTrack
        },
        remoteApps = emptyList(),
      )

    _uiState.update { state ->
      state.copy(
        updater =
          state.updater.copy(
            applications = merged,
            applicantName = cleanName,
            applicantEmail = cleanEmail,
            applicantHandle = cleanHandle,
            showBetaApplicationDialog = false,
            channelFilter = normalizedTrack,
          ),
        admin = state.admin.copy(applications = merged),
      )
    }
    viewModelScope.launch {
      configStore.saveApplicantIdentity(cleanName, cleanEmail, cleanHandle)
      configStore.saveBetaApplications(merged)
    }
    logAdminActivity(
      action = "Closed Beta application received",
      detail = "$cleanDevice/${cleanRegion.uppercase()}",
    )
    if (_uiState.value.updater.fetchedReleases.isNotEmpty()) {
      reEvaluateUpdater(_uiState.value.updater.fetchedReleases)
    }
    emitMessage("Application submitted. Downloads unlock once your request is approved.")
    return app
  }

  fun importBetaApplicationRequest(rawJson: String): Boolean {
    touchDeveloperActivity()
    return OtaJsonCodec.parseSingleApplication(rawJson).fold(
      onSuccess = { app ->
        val merged = BetaProgramManager.mergeApplications(listOf(app), _uiState.value.admin.applications)
        _uiState.update { state ->
          state.copy(
            updater = state.updater.copy(applications = merged),
            admin = state.admin.copy(applications = merged),
          )
        }
        viewModelScope.launch { configStore.saveBetaApplications(merged) }
        logAdminActivity("Imported applicant", "${app.track.label} • ${app.device}")
        emitMessage("Added ${app.applicantName} to ${app.track.label} review list.")
        true
      },
      onFailure = { err ->
        emitMessage("Could not read application code: ${err.message ?: "Invalid format"}")
        false
      },
    )
  }

  fun updateTrackControl(
    device: String,
    region: String,
    transform: (TrackControlState) -> TrackControlState,
  ) {
    touchDeveloperActivity()
    val cleanDevice = resolveDeviceCodename(device).trim().lowercase(Locale.US)
    val cleanRegion = region.trim().lowercase(Locale.US)
    if (cleanDevice.isBlank() || cleanRegion.isBlank()) {
      emitMessage("Enter a device and region first.")
      return
    }
    val existing =
      BetaProgramManager.findTrackControl(_uiState.value.admin.trackControls, cleanDevice, cleanRegion)
        ?: TrackControlState(device = cleanDevice, region = cleanRegion)
    val next =
      transform(existing).copy(
        device = cleanDevice,
        region = cleanRegion,
        updatedAt = currentUtcIso(),
      )
    val merged = BetaProgramManager.mergeTrackControls(_uiState.value.admin.trackControls, listOf(next))
    _uiState.update { state ->
      state.copy(
        updater = state.updater.copy(trackControls = merged),
        admin = state.admin.copy(trackControls = merged),
      )
    }
    viewModelScope.launch { configStore.saveTrackControls(merged) }
    reEvaluateUpdater(_uiState.value.updater.fetchedReleases)
    logAdminActivity(
      action = "Updated live track controls",
      detail = "$cleanDevice/${cleanRegion.uppercase()} • EA=${!next.earlyAccessLocked && next.earlyAccessEnabled}, CB=${!next.closedBetaLocked && next.closedBetaEnabled} (${if (next.closedBetaOpenMode) "Type B Direct" else "Type A Gated"}, ${next.closedBetaAllowlist.size} allowlisted)",
    )
  }

  fun addClosedBetaAllowlistEntry(device: String, region: String, identifier: String) {
    val clean = identifier.trim()
    if (clean.isBlank()) return
    updateTrackControl(device, region) { curr ->
      val updatedList =
        (curr.closedBetaAllowlist + clean)
          .map { it.trim() }
          .filter { it.isNotBlank() }
          .distinctBy { it.lowercase(Locale.US).removePrefix("@") }
      curr.copy(closedBetaAllowlist = updatedList)
    }
    emitMessage("Added selected user to Closed Beta allowlist.")
  }

  fun removeClosedBetaAllowlistEntry(device: String, region: String, identifier: String) {
    val key = identifier.trim().lowercase(Locale.US).removePrefix("@")
    updateTrackControl(device, region) { curr ->
      curr.copy(
        closedBetaAllowlist =
          curr.closedBetaAllowlist.filterNot {
            it.trim().lowercase(Locale.US).removePrefix("@") == key
          }
      )
    }
    emitMessage("Removed user from Closed Beta allowlist.")
  }

  fun reviewBetaApplication(
    applicationId: String,
    nextStatus: BetaApplicationStatus,
    reviewNote: String = "",
  ) {
    touchDeveloperActivity()
    val reviewedIso = currentUtcIso()
    val updated =
      _uiState.value.admin.applications.map { app ->
        if (app.applicationId == applicationId) {
          app.copy(
            status = nextStatus,
            reviewedAt = reviewedIso,
            reviewNote = reviewNote.trim(),
          )
        } else app
      }
    val target = updated.firstOrNull { it.applicationId == applicationId }
    val updatedControls =
      if (target != null && target.track == ReleaseChannel.BETA && target.device.isNotBlank() && target.region.isNotBlank()) {
        val idsToSync =
          listOfNotNull(
            target.applicantEmail.takeIf { it.isNotBlank() },
            target.userHandle.takeIf { it.isNotBlank() },
          )
        val existingCtrl =
          BetaProgramManager.findTrackControl(_uiState.value.admin.trackControls, target.device, target.region)
            ?: TrackControlState(device = target.device, region = target.region)
        val nextAllowlist =
          when (nextStatus) {
            BetaApplicationStatus.APPROVED ->
              (existingCtrl.closedBetaAllowlist + idsToSync)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase(Locale.US).removePrefix("@") }
            BetaApplicationStatus.REVOKED, BetaApplicationStatus.DECLINED -> {
              val dropSet = idsToSync.map { it.trim().lowercase(Locale.US).removePrefix("@") }.toSet()
              existingCtrl.closedBetaAllowlist.filterNot {
                it.trim().lowercase(Locale.US).removePrefix("@") in dropSet
              }
            }
            BetaApplicationStatus.PENDING -> existingCtrl.closedBetaAllowlist
          }
        val nextCtrl = existingCtrl.copy(closedBetaAllowlist = nextAllowlist, updatedAt = reviewedIso)
        BetaProgramManager.mergeTrackControls(_uiState.value.admin.trackControls, listOf(nextCtrl))
      } else {
        _uiState.value.admin.trackControls
      }
    _uiState.update { state ->
      state.copy(
        updater = state.updater.copy(applications = updated, trackControls = updatedControls),
        admin = state.admin.copy(applications = updated, trackControls = updatedControls),
      )
    }
    viewModelScope.launch {
      configStore.saveBetaApplications(updated)
      configStore.saveTrackControls(updatedControls)
    }
    if (target != null) {
      logAdminActivity(
        action = "${target.track.label} applicant ${nextStatus.label.lowercase()}",
        detail = "${target.device}/${target.region.uppercase()}",
        isWarning = nextStatus == BetaApplicationStatus.DECLINED || nextStatus == BetaApplicationStatus.REVOKED,
      )
    }
    if (_uiState.value.updater.fetchedReleases.isNotEmpty()) {
      reEvaluateUpdater(_uiState.value.updater.fetchedReleases)
    }
    emitMessage("Applicant marked ${nextStatus.label}.")
  }

  fun deleteBetaApplication(applicationId: String) {
    touchDeveloperActivity()
    val target = _uiState.value.admin.applications.firstOrNull { it.applicationId == applicationId } ?: return
    val tombstone =
      TombstoneRecord(
        id = applicationId,
        entityType = DeletedEntityType.APPLICATION,
        label = "${target.applicantName} (${target.device}/${target.region.uppercase()})",
        deletedAt = currentUtcIso(),
        syncedToRepo = false,
      )
    val remainingApps = _uiState.value.admin.applications.filterNot { it.applicationId == applicationId }
    val mergedTombstones = BetaProgramManager.mergeTombstones(_uiState.value.admin.tombstones, listOf(tombstone))
    val nextDeleted = _uiState.value.admin.deletedIds + tombstone.normalizedId()
    _uiState.update { state ->
      state.copy(
        updater = state.updater.copy(applications = remainingApps),
        admin =
          state.admin.copy(
            applications = remainingApps,
            tombstones = mergedTombstones,
            deletedIds = nextDeleted,
          ),
      )
    }
    viewModelScope.launch {
      configStore.saveBetaApplications(remainingApps)
      configStore.saveTombstones(mergedTombstones)
    }
    logAdminActivity("Deleted beta application", target.applicantName, isWarning = true)
    emitMessage("Deleted application. Restore anytime in Deleted / Restore.")
  }

  fun updateBetaFormSchema(transform: (BetaFormSchema) -> BetaFormSchema) {
    touchDeveloperActivity()
    val updated = transform(_uiState.value.admin.betaFormSchema).copy(updatedAt = currentUtcIso())
    _uiState.update { state ->
      state.copy(
        updater = state.updater.copy(betaFormSchema = updated),
        admin = state.admin.copy(betaFormSchema = updated),
      )
    }
    viewModelScope.launch { configStore.saveBetaFormSchema(updated) }
    logAdminActivity("Updated Closed Beta form schema", "Saved configurable fields")
  }

  fun syncApplicationsWithGitHub(pushToRepo: Boolean) {
    touchDeveloperActivity()
    val cfg = _uiState.value.gitHubConfig
    if (!cfg.isValidRepoConfig()) {
      emitMessage("Connect your GitHub repository in Setup first.")
      return
    }
    accessSyncJob?.cancel()
    accessSyncJob = viewModelScope.launch {
      try {
        _uiState.update { it.copy(admin = it.admin.copy(isSyncingApplications = true)) }
        if (pushToRepo) {
          val token = _uiState.value.admin.tokenInput.trim().ifEmpty { configStore.loadToken().trim() }
          if (token.isBlank()) {
            _uiState.update { it.copy(admin = it.admin.copy(isSyncingApplications = false)) }
            emitMessage("Add your GitHub token in Setup before publishing access controls online.")
            return@launch
          }
          val apps = _uiState.value.admin.applications
          val controls = _uiState.value.admin.trackControls
          val tombstones = _uiState.value.admin.tombstones
          val deletedIds = _uiState.value.admin.deletedIds
          val schema = _uiState.value.admin.betaFormSchema
          gitHubClient.commitAccessControlBundle(
            config = cfg,
            token = token,
            applications = apps,
            trackControls = controls,
            updatedAtIso = currentUtcIso(),
            commitMessage = "Update Beta Access & tombstones (${apps.count { it.status == BetaApplicationStatus.APPROVED }} approved)",
            deletedIds = deletedIds,
            tombstones = tombstones,
            betaFormSchema = schema,
          ).fold(
            onSuccess = {
              val syncedT = tombstones.map { it.copy(syncedToRepo = true) }
              configStore.saveTombstones(syncedT)
              logAdminActivity("Published Beta Access controls", "Saved ${apps.size} applicant(s), ${controls.size} track control(s), ${syncedT.size} tombstone(s)")
              _uiState.update { it.copy(admin = it.admin.copy(isSyncingApplications = false, tombstones = syncedT)) }
              emitMessage("Published Beta Access, form schema, and tombstones online.")
            },
            onFailure = { err ->
              _uiState.update { it.copy(admin = it.admin.copy(isSyncingApplications = false)) }
              emitMessage("Could not publish controls online: ${err.message ?: "Error"}")
            },
          )
        } else {
          // v5 Phase 3: Reading access controls is PAT-free so public portals never lock out.
          gitHubClient.fetchAccessControlBundle(cfg, cacheBust = true, readOnlyToken = "").fold(
            onSuccess = { remoteBundle ->
              val mergedTombstones = BetaProgramManager.mergeTombstones(_uiState.value.admin.tombstones, remoteBundle.tombstones)
              val allDeleted = _uiState.value.admin.deletedIds + remoteBundle.deletedIds + mergedTombstones.map { it.normalizedId() }
              val mergedApps =
                BetaProgramManager.mergeApplications(
                  localApps = _uiState.value.admin.applications,
                  remoteApps = remoteBundle.applications,
                  deletedIds = allDeleted,
                )
              val mergedControls = BetaProgramManager.mergeTrackControls(_uiState.value.admin.trackControls, remoteBundle.trackControls)
              val resolvedSchema =
                if (remoteBundle.betaFormSchema.updatedAt >= _uiState.value.admin.betaFormSchema.updatedAt) {
                  remoteBundle.betaFormSchema
                } else {
                  _uiState.value.admin.betaFormSchema
                }
              val filteredDevs = _uiState.value.admin.devices.filterNot { it.codename.trim().lowercase(Locale.US) in allDeleted }
              _uiState.update { state ->
                state.copy(
                  updater =
                    state.updater.copy(
                      applications = mergedApps,
                      trackControls = mergedControls,
                      betaFormSchema = resolvedSchema,
                    ),
                  admin =
                    state.admin.copy(
                      devices = filteredDevs,
                      applications = mergedApps,
                      trackControls = mergedControls,
                      betaFormSchema = resolvedSchema,
                      tombstones = mergedTombstones,
                      deletedIds = allDeleted,
                      isSyncingApplications = false,
                    ),
                )
              }
              configStore.saveBetaApplications(mergedApps)
              configStore.saveTrackControls(mergedControls)
              configStore.saveTombstones(mergedTombstones)
              configStore.saveBetaFormSchema(resolvedSchema)
              if (_uiState.value.updater.fetchedReleases.isNotEmpty()) {
                reEvaluateUpdater(_uiState.value.updater.fetchedReleases)
              }
              emitMessage("Loaded ${mergedApps.size} applicant(s), ${mergedControls.size} control(s), & ${mergedTombstones.size} tombstone(s).")
            },
            onFailure = { err ->
              _uiState.update { it.copy(admin = it.admin.copy(isSyncingApplications = false)) }
              emitMessage("No online controls yet or fetch failed: ${err.message ?: "Not found"}")
            },
          )
        }
      } finally {
        _uiState.update { it.copy(admin = it.admin.copy(isSyncingApplications = false)) }
      }
    }
  }

  /**
   * Generates an export-safe, deeply redacted v5 diagnostic bundle containing strictly
   * schema/revision metadata, purge epoch, state-machine counts, and sanitized error codes.
   */
  fun buildRedactedDiagnosticBundle(): String {
    val state = _uiState.value
    val stageCounts =
      state.admin.trackControls
        .groupingBy { com.example.data.model.BetaLifecycleStage.inferFromTrackControl(it) }
        .eachCount()
    val errorCodes =
      diagnosticLogs.value
        .filter { it.severity == DiagnosticSeverity.ERROR || it.severity == DiagnosticSeverity.WARN }
        .mapNotNull { entry ->
          entry.responseCode?.let { "HTTP_$it" } ?: entry.step.takeIf { it.isNotBlank() }
        }
    return com.example.data.model.RedactedDiagnosticBundle.buildJson(
      configResult = runtimeConfigResult,
      purgeEpoch = state.admin.purgeEpoch,
      isReadOnlyAdminMode = state.admin.isReadOnlyAdminMode,
      deviceCount = state.admin.devices.size,
      activeRegionCount = state.admin.regions.count { it.isActive },
      tombstoneCount = state.admin.tombstones.size,
      betaStageCounts = stageCounts,
      recentPurgeReceipts = state.admin.purgeReceipts,
      sanitizedErrorCodes = errorCodes,
      explicitSecrets =
        listOfNotNull(
          state.admin.tokenInput.takeIf { it.isNotBlank() },
          state.admin.readOnlyTokenInput.takeIf { it.isNotBlank() },
          state.admin.aiAssistant.apiKeyInput.takeIf { it.isNotBlank() },
          state.updater.applicantEmail.takeIf { it.isNotBlank() },
          state.updater.applicantName.takeIf { it.isNotBlank() },
        ),
    )
  }

  private fun emitMessage(msg: String) {
    _snackbarEvents.tryEmit(msg)
  }

  private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
