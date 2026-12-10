package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.background.OtaJobScheduler
import com.example.data.background.OtaNotificationHelper
import com.example.data.download.IndependentDownloadManager
import com.example.data.json.OtaJsonCodec
import com.example.data.json.OtaJsonSchemaValidator
import com.example.data.model.DefaultRegistrySeeds
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.NetworkPolicy
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.network.GitHubCommitResult
import com.example.data.network.GitHubOtaClient
import com.example.data.security.DeveloperAccessConfig
import com.example.data.security.SecureConfigStore
import com.example.domain.DeviceRegionPathMatrix
import com.example.domain.OtaResolver
import com.example.domain.UpdateResolution
import com.example.util.DeviceTelemetryProvider
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class OtaForgeViewModel(application: Application) : AndroidViewModel(application) {

  private val configStore = SecureConfigStore(application.applicationContext)
  private val gitHubClient = GitHubOtaClient()
  private val downloadManager =
    IndependentDownloadManager(
      context = application.applicationContext,
      okHttpClient = gitHubClient.okHttpClient,
      onHistoryPersisted = { inc, full ->
        viewModelScope.launch { configStore.saveDownloadHistory(inc, full) }
      },
    )

  private var customPinHash: String? = null

  private val _uiState = MutableStateFlow(OtaForgeUiState())
  val uiState: StateFlow<OtaForgeUiState> = _uiState.asStateFlow()

  private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

  init {
    viewModelScope.launch {
      val initialConfig = configStore.configFlow.first()
      val initialBucket = configStore.clientBucketFlow.first()
      val (lastDev, lastReg, lastInc) = configStore.lastUpdaterDeviceFlow.first()
      val savedToken = configStore.loadToken()
      val savedDarkTheme = configStore.loadIsDarkTheme()
      val savedBackgroundAlerts = configStore.loadBackgroundAlertsEnabled()
      val savedManualOverride = configStore.loadManualTelemetryOverride()
      val savedHideDev = configStore.loadHideDeveloperEntry()
      customPinHash = configStore.loadCustomPinHash()
      val (incHistory, fullHistory) = configStore.loadDownloadHistory()
      downloadManager.restoreHistory(incHistory, fullHistory)

      val telemetry = DeviceTelemetryProvider.readLiveTelemetry(application.applicationContext)

      val savedDevices =
        configStore.loadDeviceRegistryJson()?.let {
          runCatching { SecureConfigStore.decodeDevices(it) }.getOrNull()
        }?.takeIf { it.isNotEmpty() } ?: DefaultRegistrySeeds.devices

      val savedRegions =
        configStore.loadRegionRegistryJson()?.let {
          runCatching { SecureConfigStore.decodeRegions(it) }.getOrNull()
        }?.takeIf { it.isNotEmpty() } ?: DefaultRegistrySeeds.regions

      val resolvedUpdaterDevice =
        if (!savedManualOverride && lastDev.isBlank()) telemetry.deviceCodename
        else lastDev.ifBlank { savedDevices.firstOrNull()?.codename ?: telemetry.deviceCodename }

      val resolvedAdminDevice = savedDevices.firstOrNull()?.codename ?: resolvedUpdaterDevice

      _uiState.update { state ->
        state.copy(
          isDarkTheme = savedDarkTheme,
          gitHubConfig = initialConfig,
          updater =
            state.updater.copy(
              device = resolvedUpdaterDevice,
              region = lastReg,
              currentIncremental = lastInc.ifBlank { telemetry.incrementalBuild },
              clientBucket = initialBucket,
              hardwareLabel = telemetry.hardwareDisplayLabel,
              manualTelemetryOverride = savedManualOverride,
              backgroundAlertsEnabled = savedBackgroundAlerts,
              currentOsVersion = if (!savedManualOverride) telemetry.osVersion else state.updater.currentOsVersion,
              batteryPercent = if (!savedManualOverride) telemetry.batteryPercent else state.updater.batteryPercent,
              isWifiConnected = if (!savedManualOverride) telemetry.isWifiConnected else state.updater.isWifiConnected,
            ),
          admin =
            state.admin.copy(
              tokenInput = savedToken,
              hasSavedToken = savedToken.isNotBlank(),
              hasCustomPin = customPinHash != null,
              hideDeveloperEntry = savedHideDev,
              devices = savedDevices,
              regions = savedRegions,
              builder = state.admin.builder.copy(device = resolvedAdminDevice),
              inspector =
                state.admin.inspector.copy(
                  device = resolvedAdminDevice,
                  region = lastReg,
                  currentIncremental = lastInc,
                  bucket = initialBucket,
                  simulatedTimeIso = currentUtcIso(),
                ),
            ),
        )
      }

      if (savedBackgroundAlerts) {
        OtaJobScheduler.schedulePeriodicCheck(application.applicationContext, true)
      }
      if (initialConfig.isValidRepoConfig()) {
        syncPublicRegistrySilently(initialConfig)
      }
    }

    viewModelScope.launch {
      downloadManager.state.collect { dlState ->
        _uiState.update { it.copy(downloads = dlState) }
      }
    }
  }

  fun navigateToPortal(route: PortalRoute) {
    _uiState.update { state ->
      val updatedAdmin =
        if (route == PortalRoute.DEVELOPER && state.admin.isDeveloperUnlocked) {
          state.admin.copy(lastActivityMillis = System.currentTimeMillis())
        } else {
          state.admin.copy(pinErrorMessage = null)
        }
      state.copy(portalRoute = route, admin = updatedAdmin)
    }
  }

  fun setDeveloperSection(section: DeveloperSection) {
    touchDeveloperActivity()
    _uiState.update { it.copy(admin = it.admin.copy(section = section)) }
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

  fun setHideDeveloperEntry(hidden: Boolean) {
    touchDeveloperActivity()
    _uiState.update { it.copy(admin = it.admin.copy(hideDeveloperEntry = hidden)) }
    viewModelScope.launch { configStore.saveHideDeveloperEntry(hidden) }
    emitMessage(
      if (hidden) "Developer Portal card hidden on home screen (long-press OTA Forge logo to open)"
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
    val expectedHash = customPinHash ?: DeveloperAccessConfig.DEFAULT_DEV_CODE_HASH
    if (DeveloperAccessConfig.verifyAccessCode(candidate, expectedHash)) {
      _uiState.update {
        it.copy(
          admin =
            it.admin.copy(
              isDeveloperUnlocked = true,
              pinInput = "",
              showPin = false,
              pinErrorMessage = null,
              failedPinAttempts = 0,
              lockoutUntilMillis = 0L,
              lastActivityMillis = now,
            )
        )
      }
      emitMessage("Developer Portal unlocked")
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

  fun rotateCustomDeveloperPin(currentPin: String, newPin: String, confirmPin: String): Boolean {
    touchDeveloperActivity()
    val expectedHash = customPinHash ?: DeveloperAccessConfig.DEFAULT_DEV_CODE_HASH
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
    val nextHash = DeveloperAccessConfig.sha256Hex(cleanNew)
    customPinHash = nextHash
    viewModelScope.launch { configStore.saveCustomPinHash(nextHash) }
    _uiState.update {
      it.copy(
        admin =
          it.admin.copy(
            hasCustomPin = true,
            syncBannerMessage = "Custom Developer PIN rotated and encrypted via Android Keystore.",
          )
      )
    }
    emitMessage("Custom Developer PIN updated")
    return true
  }

  fun resetCustomPinToDefault(currentPin: String): Boolean {
    touchDeveloperActivity()
    val expectedHash = customPinHash ?: DeveloperAccessConfig.DEFAULT_DEV_CODE_HASH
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
            syncBannerMessage = "Developer PIN reset to build default hash.",
          )
      )
    }
    emitMessage("Reverted to build default Developer PIN")
    return true
  }

  fun lockDeveloperPortal(reason: String = "Developer Portal locked") {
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
    _uiState.update {
      it.copy(admin = it.admin.copy(autoLockMinutes = minutes.coerceAtLeast(0)))
    }
    emitMessage("Developer auto-lock set to ${DeveloperAccessConfig.formatTimeoutLabel(minutes)}")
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
    val clampedBucket = clientBucket.coerceIn(0, 99)
    val clampedBattery = batteryPercent.coerceIn(0, 100)
    _uiState.update { state ->
      state.copy(
        updater =
          state.updater.copy(
            device = device,
            region = region,
            currentIncremental = currentIncremental,
            channelFilter = channelFilter,
            clientBucket = clampedBucket,
            cacheBust = cacheBust,
            currentOsVersion = currentOsVersion,
            carrierSku = carrierSku,
            hardwareRevision = hardwareRevision,
            nvId = nvId,
            isBootloaderLocked = isBootloaderLocked,
            batteryPercent = clampedBattery,
            isWifiConnected = isWifiConnected,
          )
      )
    }
    viewModelScope.launch {
      configStore.saveUpdaterContext(device, region, currentIncremental)
      configStore.saveClientBucket(clampedBucket)
    }
    val existing = _uiState.value.updater.fetchedReleases
    if (existing.isNotEmpty()) {
      reEvaluateUpdater(existing)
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
    _uiState.update {
      it.copy(updater = it.updater.copy(backgroundAlertsEnabled = enabled))
    }
    viewModelScope.launch { configStore.saveBackgroundAlertsEnabled(enabled) }
    OtaJobScheduler.schedulePeriodicCheck(getApplication(), enabled)
    emitMessage(
      if (enabled) "Periodic Wi-Fi OTA update alerts enabled (every 6h)"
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

  private fun syncPublicRegistrySilently(config: GitHubConfig) {
    viewModelScope.launch {
      val fetched = gitHubClient.fetchPublicRegistry(config, cacheBust = true).getOrNull() ?: return@launch
      val (devs, regs) = fetched
      val finalDevs = devs.ifEmpty { _uiState.value.admin.devices }
      val finalRegs = regs.ifEmpty { _uiState.value.admin.regions }
      if (devs.isNotEmpty()) {
        configStore.saveDeviceRegistryJson(SecureConfigStore.encodeDevices(finalDevs))
      }
      if (regs.isNotEmpty()) {
        configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(finalRegs))
      }
      _uiState.update { state ->
        val nextUpdaterDevice =
          if (state.updater.device.isBlank() && finalDevs.isNotEmpty()) finalDevs.first().codename
          else state.updater.device
        val nextBuilderDevice =
          if (state.admin.builder.device.isBlank() && finalDevs.isNotEmpty()) finalDevs.first().codename
          else state.admin.builder.device
        state.copy(
          updater = state.updater.copy(device = nextUpdaterDevice),
          admin =
            state.admin.copy(
              devices = finalDevs,
              regions = finalRegs,
              builder = state.admin.builder.copy(device = nextBuilderDevice),
            ),
        )
      }
    }
  }

  fun checkForUpdates() {
    val config = _uiState.value.gitHubConfig
    val updater = _uiState.value.updater
    if (!config.isValidRepoConfig()) {
      _uiState.update {
        it.copy(
          updater =
            it.updater.copy(
              errorMessage = "OTA update feed is not configured yet. Contact the administrator in Developer Portal."
            )
        )
      }
      return
    }
    if (updater.device.isBlank() || updater.region.isBlank() || updater.currentIncremental.isBlank()) {
      _uiState.update {
        it.copy(
          updater =
            it.updater.copy(
              errorMessage = "Device codename, region code, and current build ID are required."
            )
        )
      }
      return
    }

    syncPublicRegistrySilently(config)
    val rawUrl = config.rawUrl(updater.device, updater.region)
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          updater =
            it.updater.copy(
              isChecking = true,
              errorMessage = null,
              lastCheckedUrl = rawUrl,
            )
        )
      }

      val result =
        gitHubClient.fetchRawManifest(
          config = config,
          device = updater.device,
          region = updater.region,
          cacheBust = updater.cacheBust,
        )

      result.fold(
        onSuccess = { (rawJson, releases) ->
          _uiState.update {
            it.copy(
              updater =
                it.updater.copy(
                  isChecking = false,
                  fetchedReleases = releases,
                  rawManifestPreview = rawJson,
                  errorMessage = null,
                )
            )
          }
          reEvaluateUpdater(releases)
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              updater =
                it.updater.copy(
                  isChecking = false,
                  fetchedReleases = emptyList(),
                  resolution = null,
                  errorMessage = err.message ?: "Failed to fetch OTA manifest",
                )
            )
          }
        },
      )
    }
  }

  private fun reEvaluateUpdater(releases: List<OtaRelease>) {
    val updater = _uiState.value.updater
    val resolution =
      OtaResolver.resolve(
        releases = releases,
        device = updater.device,
        region = updater.region,
        currentIncremental = updater.currentIncremental,
        channelFilter = updater.channelFilter,
        clientBucket = updater.clientBucket,
        deviceContext = updater.toDeviceQueryContext(),
      )
    _uiState.update { it.copy(updater = it.updater.copy(resolution = resolution)) }

    if (resolution is UpdateResolution.UpdateAvailable) {
      if (resolution.primaryRelease.packageType == PackageType.INCREMENTAL) {
        downloadManager.attachCandidate(resolution.primaryRelease)
        resolution.alternateFullRelease?.let { downloadManager.attachCandidate(it) }
      } else {
        downloadManager.attachCandidate(resolution.primaryRelease)
      }
    }
  }

  fun startOrResumeDownload(release: OtaRelease) {
    if (release.halted ||
        release.status == ReleaseStatus.HALTED ||
        release.status == ReleaseStatus.PAUSED ||
        release.status == ReleaseStatus.ROLLED_BACK) {
      emitMessage(
        release.haltReason.ifBlank {
          "Download blocked: build ${release.toIncremental} is currently halted."
        }
      )
      return
    }
    val updater = _uiState.value.updater
    if (release.networkPolicy == NetworkPolicy.WIFI_ONLY && !updater.isWifiConnected) {
      emitMessage("Download blocked: release requires Wi-Fi Only connection.")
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

  fun exportDownloadedPackage(type: PackageType) {
    viewModelScope.launch {
      val res = downloadManager.exportPackageToPublicDownloads(type)
      res.fold(
        onSuccess = { path -> emitMessage("Exported ROM ZIP to $path") },
        onFailure = { err -> emitMessage("Export failed: ${err.message ?: "Error"}") },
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
      configStore.saveToken(token)
      _uiState.update { it.copy(admin = it.admin.copy(hasSavedToken = token.isNotBlank())) }
      emitMessage(
        if (token.isNotBlank()) "PAT encrypted via Android Keystore and saved locally"
        else "Token cleared"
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
      _uiState.update { it.copy(admin = it.admin.copy(isTestingConnection = true)) }
      val status = gitHubClient.testConnection(config, token)
      _uiState.update {
        it.copy(admin = it.admin.copy(isTestingConnection = false, connectionStatus = status))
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
    _uiState.update { it.copy(admin = it.admin.copy(devices = updated)) }
    viewModelScope.launch { configStore.saveDeviceRegistryJson(SecureConfigStore.encodeDevices(updated)) }
    emitMessage("Saved device '$cleanCode'")
  }

  fun removeDevice(codename: String) {
    touchDeveloperActivity()
    val updated = _uiState.value.admin.devices.filterNot { it.codename == codename }
    _uiState.update { it.copy(admin = it.admin.copy(devices = updated)) }
    viewModelScope.launch { configStore.saveDeviceRegistryJson(SecureConfigStore.encodeDevices(updated)) }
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
    _uiState.update { it.copy(admin = it.admin.copy(regions = updated)) }
    viewModelScope.launch { configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(updated)) }
    emitMessage("Saved region '$cleanCode'")
  }

  fun toggleRegionActive(code: String) {
    touchDeveloperActivity()
    val updated =
      _uiState.value.admin.regions.map {
        if (it.code == code) it.copy(isActive = !it.isActive) else it
      }
    _uiState.update { it.copy(admin = it.admin.copy(regions = updated)) }
    viewModelScope.launch { configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(updated)) }
  }

  fun removeRegion(code: String) {
    touchDeveloperActivity()
    val updated = _uiState.value.admin.regions.filterNot { it.code == code }
    _uiState.update { it.copy(admin = it.admin.copy(regions = updated)) }
    viewModelScope.launch { configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(updated)) }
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
      _uiState.update { it.copy(admin = it.admin.copy(isSyncingGitHub = true)) }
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
                val finalDevs = devs.ifEmpty { _uiState.value.admin.devices }
                val finalRegs = regs.ifEmpty { _uiState.value.admin.regions }
                configStore.saveDeviceRegistryJson(SecureConfigStore.encodeDevices(finalDevs))
                configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(finalRegs))
                _uiState.update {
                  it.copy(
                    admin =
                      it.admin.copy(
                        isSyncingGitHub = false,
                        devices = finalDevs,
                        regions = finalRegs,
                        registryRemoteSha = fetched.sha,
                        syncBannerMessage =
                          "Pulled ${finalDevs.size} devices & ${finalRegs.size} regions from $path.",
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
    }
  }

  fun pushRegistryToGitHub() {
    touchDeveloperActivity()
    val config = _uiState.value.gitHubConfig
    val admin = _uiState.value.admin

    viewModelScope.launch {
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
      val payloadJson = OtaJsonCodec.serializeRegistry(admin.devices, admin.regions)
      _uiState.update {
        it.copy(admin = it.admin.copy(isSyncingGitHub = true, syncErrorMessage = null))
      }
      val existingSha =
        admin.registryRemoteSha
          ?: gitHubClient
            .fetchRawContentsAtPath(config, path, savedPat, parseAsReleases = false)
            .getOrNull()
            ?.sha

      when (
        val res =
          gitHubClient.commitContentsFile(
            config = config,
            path = path,
            jsonContent = payloadJson,
            sha = existingSha,
            commitMessage =
              "Update device & region registry (${admin.devices.size} devices, ${admin.regions.size} regions)",
            token = savedPat,
          )
      ) {
        is GitHubCommitResult.Success -> {
          _uiState.update {
            it.copy(
              admin =
                it.admin.copy(
                  isSyncingGitHub = false,
                  registryRemoteSha = res.newSha,
                  syncBannerMessage = "Committed $path to ${config.branch}.",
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
                  syncErrorHint = "Tap Pull Registry before pushing to sync latest SHA.",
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
    }
  }

  // -------------------- DEVELOPER: RELEASE BUILDER, CLONE & AUTO-DIGEST --------------------

  fun updateBuilder(transform: (ReleaseBuilderState) -> ReleaseBuilderState) {
    touchDeveloperActivity()
    _uiState.update { state ->
      state.copy(admin = state.admin.copy(builder = transform(state.admin.builder)))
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
    viewModelScope.launch {
      updateBuilder {
        it.copy(isProbingDigest = true, digestStatusMessage = "Streaming remote ROM to compute byte size & SHA-256...")
      }
      val result = downloadManager.computeRemoteDigest(targetUrl)
      result.fold(
        onSuccess = { (bytes, sha) ->
          updateBuilder {
            it.copy(
              isProbingDigest = false,
              sizeBytesInput = bytes.toString(),
              sha256 = sha,
              digestStatusMessage =
                "Verified remote payload: ${Formatters.formatBytes(bytes)} ($bytes B) • SHA-256 populated.",
            )
          }
          emitMessage("Computed remote SHA-256 & byte size")
        },
        onFailure = { err ->
          updateBuilder {
            it.copy(
              isProbingDigest = false,
              digestStatusMessage = "Remote digest failed: ${err.message ?: "Network error"}",
            )
          }
        },
      )
    }
  }

  fun probeLocalFileDigest(uri: Uri) {
    touchDeveloperActivity()
    viewModelScope.launch {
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
    }
  }

  fun stageBuilderReleasesAndInspect(targetSection: DeveloperSection = DeveloperSection.ROLLOUT) {
    touchDeveloperActivity()
    val config = _uiState.value.gitHubConfig
    val builder = _uiState.value.admin.builder
    val targetRegions = builder.selectedRegions.toList().sorted()
    if (builder.device.isBlank() || targetRegions.isEmpty()) {
      emitMessage("Select a device and at least one target region")
      return
    }
    if (builder.toIncremental.isBlank()) {
      emitMessage("Target incremental build ID is required")
      return
    }

    val token = _uiState.value.admin.tokenInput.trim()

    viewModelScope.launch {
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
      var fetchError: String? = null

      for (region in targetRegions) {
        val path = config.manifestPath(builder.device, region)
        if (firstPath == null) firstPath = path

        val newEntry = builder.buildReleaseForRegion(region)

        val existingStaged = stagedMap[path]
        val (sha, existed, origJson, baseReleases) =
          if (existingStaged != null) {
            Quad(
              existingStaged.remoteSha,
              existingStaged.existedOnGitHub,
              existingStaged.originalJson,
              existingStaged.originalReleases,
            )
          } else if (config.isValidRepoConfig()) {
            val fetched = gitHubClient.fetchContentsFile(config, builder.device, region, token)
            fetched.fold(
              onSuccess = { res ->
                Quad(res.sha, res.existedOnGitHub, OtaJsonCodec.serializeReleases(res.releases), res.releases)
              },
              onFailure = { err ->
                fetchError = err.message
                Quad(null, false, "[]", emptyList())
              },
            )
          } else {
            Quad(null, false, "[]", emptyList())
          }

        val currentBase = existingStaged?.releases ?: baseReleases
        val updatedList =
          currentBase
            .filterNot {
              it.releaseId == newEntry.releaseId ||
                (it.fromIncremental == newEntry.fromIncremental &&
                  it.toIncremental == newEntry.toIncremental &&
                  it.packageType == newEntry.packageType)
            }
            .plus(newEntry)

        val jsonPreview = OtaJsonCodec.serializeReleases(updatedList)
        val validation = OtaJsonSchemaValidator.validateManifest(jsonPreview)
        val commitMsg =
          "Release ${newEntry.device} ${newEntry.region}: ${newEntry.fromIncremental} -> ${newEntry.toIncremental} (${newEntry.packageType.wireValue})"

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
          )
      }

      _uiState.update { state ->
        state.copy(
          admin =
            state.admin.copy(
              isSyncingGitHub = false,
              stagedManifests = stagedMap,
              activeManifestPath = firstPath ?: state.admin.activeManifestPath,
              section = targetSection,
              syncBannerMessage =
                "Staged ${targetRegions.size} regional manifest(s). Run schema check & commit when ready.",
              syncErrorMessage = fetchError,
              inspector =
                state.admin.inspector.copy(
                  device = builder.device.trim().lowercase(),
                  region = targetRegions.first(),
                ),
            )
        )
      }
      runSimulator()
    }
  }

  // -------------------- DEVELOPER: SLAB PROMOTION, KILL-SWITCH & SYNC --------------------

  fun promoteReleaseSlab(path: String, releaseId: String) {
    touchDeveloperActivity()
    updateSingleStagedRelease(path, releaseId) { rel ->
      val nextSlab = rel.rolloutSlab.nextPromotedSlab()
      rel.copy(rolloutSlab = nextSlab, status = ReleaseStatus.ACTIVE, halted = false, haltReason = "")
    }
    emitMessage("Promoted rollout slab")
  }

  fun setReleaseStatus(path: String, releaseId: String, status: ReleaseStatus) {
    touchDeveloperActivity()
    updateSingleStagedRelease(path, releaseId) { rel ->
      rel.copy(
        status = status,
        halted = status == ReleaseStatus.HALTED,
        haltReason = if (status == ReleaseStatus.ACTIVE) "" else rel.haltReason,
      )
    }
    emitMessage("Updated release status to ${status.label}")
  }

  fun toggleGlobalKillSwitch(path: String, releaseId: String, reason: String) {
    touchDeveloperActivity()
    val cleanReason = reason.trim().ifBlank { "Emergency engineering halt triggered" }
    updateSingleStagedRelease(path, releaseId) { rel ->
      val nextHalted = !(rel.halted || rel.status == ReleaseStatus.HALTED)
      rel.copy(
        halted = nextHalted,
        status = if (nextHalted) ReleaseStatus.HALTED else ReleaseStatus.ACTIVE,
        haltReason = if (nextHalted) cleanReason else "",
      )
    }
    emitMessage("Updated Global Kill-Switch state")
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
              rel.copy(rolloutSlab = rel.rolloutSlab.nextPromotedSlab())
            } else {
              rel
            }
          }
        val json = OtaJsonCodec.serializeReleases(nextReleases)
        manifest.copy(
          releases = nextReleases,
          editableJson = json,
          jsonParseError = null,
          schemaValidation = OtaJsonSchemaValidator.validateManifest(json),
        )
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
    runSimulator()
    emitMessage("Promoted all active staged releases to next wave")
  }

  fun pullAllActiveRegionsForDevice(device: String) {
    touchDeveloperActivity()
    val cleanDevice = device.trim().lowercase()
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
    val token = _uiState.value.admin.tokenInput.trim()

    viewModelScope.launch {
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
                commitMessage = "Update $cleanDevice ${reg.code} OTA manifest",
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
      runSimulator()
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
        val json = OtaJsonCodec.serializeReleases(nextReleases)
        manifest.copy(
          releases = nextReleases,
          editableJson = json,
          jsonParseError = null,
          schemaValidation = OtaJsonSchemaValidator.validateManifest(json),
        )
      }
    _uiState.update { it.copy(admin = it.admin.copy(stagedManifests = nextMap)) }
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
    val nextJson = OtaJsonCodec.serializeReleases(nextList)
    val updated =
      existing.copy(
        releases = nextList,
        editableJson = nextJson,
        jsonParseError = null,
        schemaValidation = OtaJsonSchemaValidator.validateManifest(nextJson),
      )
    _uiState.update {
      it.copy(admin = it.admin.copy(stagedManifests = it.admin.stagedManifests + (path to updated)))
    }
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
    val token = _uiState.value.admin.tokenInput.trim()

    viewModelScope.launch {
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

      val res = gitHubClient.fetchContentsFile(config, device, region, token)
      res.fold(
        onSuccess = { fetched ->
          val pretty = OtaJsonCodec.serializeReleases(fetched.releases)
          val validation = OtaJsonSchemaValidator.validateManifest(pretty)
          val staged =
            StagedManifest(
              path = fetched.path,
              device = device.trim().lowercase(),
              region = region.trim().lowercase(),
              remoteSha = fetched.sha,
              existedOnGitHub = fetched.existedOnGitHub,
              originalJson = pretty,
              originalReleases = fetched.releases,
              releases = fetched.releases,
              editableJson = pretty,
              schemaValidation = validation,
              commitMessage =
                "Update ${device.trim().lowercase()} ${region.trim().lowercase()} OTA manifest",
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
                    else "File ${fetched.path} does not exist yet (404). Starting with [].",
                )
            )
          }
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
  }

  fun updateCommitMessage(path: String, message: String) {
    touchDeveloperActivity()
    val existing = _uiState.value.admin.stagedManifests[path] ?: return
    val updated = existing.copy(commitMessage = message)
    _uiState.update {
      it.copy(admin = it.admin.copy(stagedManifests = it.admin.stagedManifests + (path to updated)))
    }
  }

  fun removeReleaseFromStaged(path: String, releaseId: String) {
    touchDeveloperActivity()
    val existing = _uiState.value.admin.stagedManifests[path] ?: return
    val nextList = existing.releases.filterNot { it.releaseId == releaseId }
    val nextJson = OtaJsonCodec.serializeReleases(nextList)
    val updated =
      existing.copy(
        releases = nextList,
        editableJson = nextJson,
        jsonParseError = null,
        schemaValidation = OtaJsonSchemaValidator.validateManifest(nextJson),
      )
    _uiState.update {
      it.copy(admin = it.admin.copy(stagedManifests = it.admin.stagedManifests + (path to updated)))
    }
    runSimulator()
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

    val config = _uiState.value.gitHubConfig
    val hasSavedTokenFlag = _uiState.value.admin.hasSavedToken

    viewModelScope.launch {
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

      when (
        val result =
          gitHubClient.commitContentsFile(
            config = config,
            path = staged.path,
            jsonContent = staged.editableJson,
            sha = staged.remoteSha,
            commitMessage = staged.commitMessage.ifBlank { "Update ${staged.path}" },
            token = savedPat,
          )
      ) {
        is GitHubCommitResult.Success -> {
          val updated =
            staged.copy(
              remoteSha = result.newSha,
              existedOnGitHub = true,
              originalJson = staged.editableJson,
              originalReleases = staged.releases,
              schemaValidation = validation,
              hasShaConflict = false,
              lastCommitUrl = result.commitUrl,
              lastSyncStatus = "Committed (${result.newSha?.take(7) ?: "ok"})",
            )
          _uiState.update { state ->
            state.copy(
              admin =
                state.admin.copy(
                  isSyncingGitHub = false,
                  stagedManifests = state.admin.stagedManifests + (path to updated),
                  syncBannerMessage = "Committed ${staged.path} to ${config.branch}.",
                )
            )
          }
          fetchCommitHistory(staged.path)
        }
        is GitHubCommitResult.ShaConflict -> {
          val updated = staged.copy(hasShaConflict = true, lastSyncStatus = "SHA conflict (409)")
          _uiState.update { state ->
            state.copy(
              admin =
                state.admin.copy(
                  isSyncingGitHub = false,
                  stagedManifests = state.admin.stagedManifests + (path to updated),
                  syncErrorMessage = result.message,
                  syncErrorHint = "Tap 'Refresh SHA' to sync latest remote SHA and preserve staged edits.",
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
                  syncErrorMessage = "HTTP ${result.httpCode}: ${result.message}",
                  syncErrorHint = result.hint,
                )
            )
          }
        }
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

      var successCount = 0
      var firstError: String? = null
      var firstHint: String? = null
      val updatedMap = _uiState.value.admin.stagedManifests.toMutableMap()

      for (staged in manifests) {
        val validation = OtaJsonSchemaValidator.validateManifest(staged.editableJson)
        if (staged.jsonParseError != null || !validation.isValid) {
          updatedMap[staged.path] = staged.copy(schemaValidation = validation)
          firstError = "Blocked ${staged.path}: failed JSON Schema Validation."
          firstHint = validation.errors.firstOrNull() ?: staged.jsonParseError
          continue
        }
        when (
          val res =
            gitHubClient.commitContentsFile(
              config = config,
              path = staged.path,
              jsonContent = staged.editableJson,
              sha = staged.remoteSha,
              commitMessage = staged.commitMessage.ifBlank { "Update ${staged.path}" },
              token = savedPat,
            )
        ) {
          is GitHubCommitResult.Success -> {
            successCount++
            updatedMap[staged.path] =
              staged.copy(
                remoteSha = res.newSha,
                existedOnGitHub = true,
                originalJson = staged.editableJson,
                originalReleases = staged.releases,
                schemaValidation = validation,
                hasShaConflict = false,
                lastCommitUrl = res.commitUrl,
                lastSyncStatus = "Committed (${res.newSha?.take(7) ?: "ok"})",
              )
          }
          is GitHubCommitResult.ShaConflict -> {
            updatedMap[staged.path] = staged.copy(hasShaConflict = true, lastSyncStatus = "409 Conflict")
            firstError = res.message
            firstHint = "Refresh SHA on conflicted manifests before retrying."
          }
          is GitHubCommitResult.Failure -> {
            firstError = "HTTP ${res.httpCode} on ${staged.path}: ${res.message}"
            firstHint = res.hint
          }
        }
      }

      _uiState.update { state ->
        state.copy(
          admin =
            state.admin.copy(
              isSyncingGitHub = false,
              stagedManifests = updatedMap,
              syncBannerMessage =
                if (successCount > 0) "Committed $successCount/${manifests.size} manifest(s) to GitHub."
                else null,
              syncErrorMessage = firstError,
              syncErrorHint = firstHint,
            )
        )
      }
    }
  }

  fun refreshShaForManifest(path: String) {
    touchDeveloperActivity()
    val staged = _uiState.value.admin.stagedManifests[path] ?: return
    val config = _uiState.value.gitHubConfig
    val token = _uiState.value.admin.tokenInput.trim()

    viewModelScope.launch {
      _uiState.update { it.copy(admin = it.admin.copy(isSyncingGitHub = true)) }
      val fetched = gitHubClient.fetchContentsFile(config, staged.device, staged.region, token)
      fetched.fold(
        onSuccess = { remote ->
          val updated =
            staged.copy(
              remoteSha = remote.sha,
              existedOnGitHub = remote.existedOnGitHub,
              originalJson = OtaJsonCodec.serializeReleases(remote.releases),
              originalReleases = remote.releases,
              hasShaConflict = false,
              lastSyncStatus = "SHA refreshed (${remote.sha?.take(7) ?: "new"})",
            )
          _uiState.update { state ->
            state.copy(
              admin =
                state.admin.copy(
                  isSyncingGitHub = false,
                  stagedManifests = state.admin.stagedManifests + (path to updated),
                  syncErrorMessage = null,
                  syncErrorHint = null,
                  syncBannerMessage = "Refreshed remote SHA for $path. Review diff and commit.",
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
                  syncErrorMessage = err.message ?: "Failed to refresh SHA",
                )
            )
          }
        },
      )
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
    }
  }

  fun inspectManifestAtCommit(path: String, commitSha: String) {
    touchDeveloperActivity()
    val config = _uiState.value.gitHubConfig
    val token = _uiState.value.admin.tokenInput.trim()
    viewModelScope.launch {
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
        commitMessage = "Revert ${existing.path} to commit ${commitSha.take(7)}",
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
    runSimulator()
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

    val res =
      OtaResolver.resolve(
        releases = allReleases,
        device = sim.device,
        region = sim.region,
        currentIncremental = sim.currentIncremental,
        channelFilter = sim.channelFilter,
        clientBucket = sim.bucket,
        evaluationTimeMillis = evalMillis,
        deviceContext = sim.toDeviceQueryContext(),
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

  private fun emitMessage(msg: String) {
    _snackbarEvents.tryEmit(msg)
  }

  private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
