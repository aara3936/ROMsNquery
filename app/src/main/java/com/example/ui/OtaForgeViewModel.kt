package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.download.IndependentDownloadManager
import com.example.data.json.OtaJsonCodec
import com.example.data.model.DefaultRegistrySeeds
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.network.GitHubCommitResult
import com.example.data.network.GitHubOtaClient
import com.example.data.security.SecureConfigStore
import com.example.domain.OtaResolver
import com.example.domain.UpdateResolution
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
    IndependentDownloadManager(application.applicationContext, gitHubClient.okHttpClient)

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

      val savedDevices =
        configStore.loadDeviceRegistryJson()?.let {
          runCatching { SecureConfigStore.decodeDevices(it) }.getOrNull()
        }?.takeIf { it.isNotEmpty() } ?: DefaultRegistrySeeds.devices

      val savedRegions =
        configStore.loadRegionRegistryJson()?.let {
          runCatching { SecureConfigStore.decodeRegions(it) }.getOrNull()
        }?.takeIf { it.isNotEmpty() } ?: DefaultRegistrySeeds.regions

      _uiState.update { state ->
        state.copy(
          gitHubConfig = initialConfig,
          updater =
            state.updater.copy(
              device = lastDev,
              region = lastReg,
              currentIncremental = lastInc,
              clientBucket = initialBucket,
            ),
          admin =
            state.admin.copy(
              tokenInput = savedToken,
              hasSavedToken = savedToken.isNotBlank(),
              devices = savedDevices,
              regions = savedRegions,
              inspector =
                state.admin.inspector.copy(
                  device = lastDev,
                  region = lastReg,
                  currentIncremental = lastInc,
                  bucket = initialBucket,
                  simulatedTimeIso = currentUtcIso(),
                ),
            ),
        )
      }
    }

    viewModelScope.launch {
      downloadManager.state.collect { dlState ->
        _uiState.update { it.copy(downloads = dlState) }
      }
    }
  }

  fun navigateToPortal(route: PortalRoute) {
    _uiState.update { it.copy(portalRoute = route) }
  }

  fun setDeveloperSection(section: DeveloperSection) {
    _uiState.update { it.copy(admin = it.admin.copy(section = section)) }
  }

  fun updateGitHubConfig(
    owner: String = _uiState.value.gitHubConfig.owner,
    repo: String = _uiState.value.gitHubConfig.repo,
    branch: String = _uiState.value.gitHubConfig.branch,
    dataRoot: String = _uiState.value.gitHubConfig.dataRoot,
  ) {
    val updated = GitHubConfig(owner = owner, repo = repo, branch = branch, dataRoot = dataRoot)
    _uiState.update { it.copy(gitHubConfig = updated) }
    viewModelScope.launch { configStore.saveGitHubConfig(updated) }
  }

  // -------------------- USER PORTAL --------------------

  fun updateUpdaterContext(
    device: String = _uiState.value.updater.device,
    region: String = _uiState.value.updater.region,
    currentIncremental: String = _uiState.value.updater.currentIncremental,
    channelFilter: ReleaseChannel? = _uiState.value.updater.channelFilter,
    clientBucket: Int = _uiState.value.updater.clientBucket,
    cacheBust: Boolean = _uiState.value.updater.cacheBust,
  ) {
    val clampedBucket = clientBucket.coerceIn(0, 99)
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

  fun checkForUpdates() {
    val config = _uiState.value.gitHubConfig
    val updater = _uiState.value.updater
    if (!config.isValidRepoConfig()) {
      _uiState.update {
        it.copy(
          updater =
            it.updater.copy(
              errorMessage = "Configure GitHub Owner, Repository, and Branch before checking."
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

  fun startOrResumeDownload(release: OtaRelease) = downloadManager.startOrResume(release)

  fun pauseDownload(type: PackageType) = downloadManager.pause(type)

  fun cancelDownload(type: PackageType) = downloadManager.cancel(type)

  fun verifyDownloaded(type: PackageType) = downloadManager.verifyDownloadedFile(type)

  fun verifyLocalFile(type: PackageType, uri: Uri, release: OtaRelease) =
    downloadManager.verifyLocalUri(type, uri, release)

  // -------------------- DEVELOPER: CONNECTION & REGISTRY SYNC --------------------

  fun updateTokenInput(token: String) {
    _uiState.update { it.copy(admin = it.admin.copy(tokenInput = token)) }
  }

  fun toggleShowToken() {
    _uiState.update { it.copy(admin = it.admin.copy(showToken = !it.admin.showToken)) }
  }

  fun saveToken() {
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
    val updated = _uiState.value.admin.devices.filterNot { it.codename == codename }
    _uiState.update { it.copy(admin = it.admin.copy(devices = updated)) }
    viewModelScope.launch { configStore.saveDeviceRegistryJson(SecureConfigStore.encodeDevices(updated)) }
  }

  fun upsertRegion(entry: RegionRegistryEntry) {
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
    val updated =
      _uiState.value.admin.regions.map {
        if (it.code == code) it.copy(isActive = !it.isActive) else it
      }
    _uiState.update { it.copy(admin = it.admin.copy(regions = updated)) }
    viewModelScope.launch { configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(updated)) }
  }

  fun removeRegion(code: String) {
    val updated = _uiState.value.admin.regions.filterNot { it.code == code }
    _uiState.update { it.copy(admin = it.admin.copy(regions = updated)) }
    viewModelScope.launch { configStore.saveRegionRegistryJson(SecureConfigStore.encodeRegions(updated)) }
  }

  fun pullRegistryFromGitHub() {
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
    val config = _uiState.value.gitHubConfig
    val admin = _uiState.value.admin
    val token = admin.tokenInput.trim()
    val path = config.registryPath()
    val payloadJson = OtaJsonCodec.serializeRegistry(admin.devices, admin.regions)

    viewModelScope.launch {
      _uiState.update {
        it.copy(admin = it.admin.copy(isSyncingGitHub = true, syncErrorMessage = null))
      }
      val existingSha =
        admin.registryRemoteSha
          ?: gitHubClient
            .fetchRawContentsAtPath(config, path, token, parseAsReleases = false)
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
            token = token,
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

  // -------------------- DEVELOPER: RELEASE BUILDER & BULK CLONE --------------------

  fun updateBuilder(transform: (ReleaseBuilderState) -> ReleaseBuilderState) {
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
      ReleaseBuilderState(
        releaseId = release.releaseId,
        buildId = release.buildId,
        device = release.device,
        selectedRegions = setOf(release.region),
        channel = release.channel,
        fromIncremental = release.fromIncremental,
        toIncremental = release.toIncremental,
        packageType = release.packageType,
        androidVersion = release.androidVersion,
        securityPatch = release.securityPatch,
        romVersion = release.romVersion,
        buildType = release.buildType,
        slabStart = release.rolloutSlab.startPercent,
        slabEnd = release.rolloutSlab.endPercent,
        scheduleMode = release.scheduleMode,
        publishAt = release.publishAt,
        expiresAt = release.expiresAt,
        status = release.status,
        minRequiredIncremental = release.minRequiredIncremental,
        forceFullRom = release.forceFullRom,
        url = release.url,
        sizeBytesInput = if (release.sizeBytes > 0L) release.sizeBytes.toString() else "",
        sha256 = release.sha256,
        md5 = release.md5,
        gpgSignature = release.gpgSignature,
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
    setDeveloperSection(DeveloperSection.BUILDS_CHAINS)
    emitMessage("Loaded ${release.releaseId} into Release Builder")
  }

  fun stageBuilderReleasesAndInspect(targetSection: DeveloperSection = DeveloperSection.INSPECTOR_SYNC) {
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
                "Staged ${targetRegions.size} regional manifest(s) for review & GitHub commit.",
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

  // -------------------- DEVELOPER: SLAB PROMOTION, HALT & SYNC --------------------

  fun promoteReleaseSlab(path: String, releaseId: String) {
    updateSingleStagedRelease(path, releaseId) { rel ->
      val nextSlab = rel.rolloutSlab.nextPromotedSlab()
      rel.copy(rolloutSlab = nextSlab, status = ReleaseStatus.ACTIVE)
    }
    emitMessage("Promoted rollout slab")
  }

  fun setReleaseStatus(path: String, releaseId: String, status: ReleaseStatus) {
    updateSingleStagedRelease(path, releaseId) { rel -> rel.copy(status = status) }
    emitMessage("Updated release status to ${status.label}")
  }

  private fun updateSingleStagedRelease(
    path: String,
    releaseId: String,
    transform: (OtaRelease) -> OtaRelease,
  ) {
    val existing = _uiState.value.admin.stagedManifests[path] ?: return
    val nextList = existing.releases.map { if (it.releaseId == releaseId) transform(it) else it }
    val updated =
      existing.copy(
        releases = nextList,
        editableJson = OtaJsonCodec.serializeReleases(nextList),
        jsonParseError = null,
      )
    _uiState.update {
      it.copy(admin = it.admin.copy(stagedManifests = it.admin.stagedManifests + (path to updated)))
    }
    runSimulator()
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
    _uiState.update { it.copy(admin = it.admin.copy(activeManifestPath = path)) }
  }

  fun updateEditableJson(path: String, newJson: String) {
    val existing = _uiState.value.admin.stagedManifests[path] ?: return
    val parsed = OtaJsonCodec.parseReleases(newJson)
    val updated =
      parsed.fold(
        onSuccess = { list ->
          existing.copy(editableJson = newJson, releases = list, jsonParseError = null)
        },
        onFailure = { err ->
          existing.copy(editableJson = newJson, jsonParseError = err.message ?: "Invalid JSON")
        },
      )
    _uiState.update {
      it.copy(admin = it.admin.copy(stagedManifests = it.admin.stagedManifests + (path to updated)))
    }
  }

  fun updateCommitMessage(path: String, message: String) {
    val existing = _uiState.value.admin.stagedManifests[path] ?: return
    val updated = existing.copy(commitMessage = message)
    _uiState.update {
      it.copy(admin = it.admin.copy(stagedManifests = it.admin.stagedManifests + (path to updated)))
    }
  }

  fun removeReleaseFromStaged(path: String, releaseId: String) {
    val existing = _uiState.value.admin.stagedManifests[path] ?: return
    val nextList = existing.releases.filterNot { it.releaseId == releaseId }
    val updated =
      existing.copy(
        releases = nextList,
        editableJson = OtaJsonCodec.serializeReleases(nextList),
        jsonParseError = null,
      )
    _uiState.update {
      it.copy(admin = it.admin.copy(stagedManifests = it.admin.stagedManifests + (path to updated)))
    }
    runSimulator()
  }

  fun commitManifest(path: String) {
    val staged = _uiState.value.admin.stagedManifests[path] ?: return
    if (staged.jsonParseError != null) {
      _uiState.update {
        it.copy(admin = it.admin.copy(syncErrorMessage = "Fix JSON syntax errors before committing."))
      }
      return
    }
    val config = _uiState.value.gitHubConfig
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

      when (
        val result =
          gitHubClient.commitContentsFile(
            config = config,
            path = staged.path,
            jsonContent = staged.editableJson,
            sha = staged.remoteSha,
            commitMessage = staged.commitMessage.ifBlank { "Update ${staged.path}" },
            token = token,
          )
      ) {
        is GitHubCommitResult.Success -> {
          val updated =
            staged.copy(
              remoteSha = result.newSha,
              existedOnGitHub = true,
              originalJson = staged.editableJson,
              originalReleases = staged.releases,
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
    val manifests = _uiState.value.admin.stagedManifests.values.toList()
    if (manifests.isEmpty()) return
    val config = _uiState.value.gitHubConfig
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

      var successCount = 0
      var firstError: String? = null
      var firstHint: String? = null
      val updatedMap = _uiState.value.admin.stagedManifests.toMutableMap()

      for (staged in manifests) {
        if (staged.jsonParseError != null) {
          firstError = "Skipped ${staged.path}: JSON syntax error."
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
              token = token,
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

  fun updateFilters(transform: (ReleaseFilterState) -> ReleaseFilterState) {
    _uiState.update { state ->
      state.copy(admin = state.admin.copy(filters = transform(state.admin.filters)))
    }
  }

  fun updateInspector(transform: (InspectorSimulatorState) -> InspectorSimulatorState) {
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
