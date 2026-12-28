package com.example.ui

import com.example.data.diagnostics.DiagnosticSeverity
import com.example.data.diagnostics.DiagnosticSource
import com.example.data.diagnostics.OtaDiagnosticLogger
import com.example.data.model.OtaRelease
import com.example.domain.OtaRootCauseClassifier
import com.example.domain.RootCauseDiagnosticInput
import com.example.domain.UpdateResolution
import java.util.Locale

/**
 * Pure helper extracted from OtaForgeViewModel for secret/PII-masked diagnostic report generation
 * and Admin Phone Test diagnostic logging.
 */
internal object OtaDiagnosticsHelper {

  fun buildRedactedReport(
    state: OtaForgeUiState,
    logger: OtaDiagnosticLogger,
  ): String =
    logger.formatReport(
      extraSecrets =
        buildSet {
          if (state.admin.tokenInput.isNotBlank()) add(state.admin.tokenInput)
          if (state.admin.readOnlyTokenInput.isNotBlank()) add(state.admin.readOnlyTokenInput)
          if (state.admin.aiAssistant.apiKeyInput.isNotBlank()) add(state.admin.aiAssistant.apiKeyInput)
          if (state.updater.applicantEmail.isNotBlank()) add(state.updater.applicantEmail)
          if (state.updater.applicantName.isNotBlank()) add(state.updater.applicantName)
          if (state.updater.applicantHandle.isNotBlank()) add(state.updater.applicantHandle)
          state.admin.applications.forEach { app ->
            if (app.applicantEmail.isNotBlank()) add(app.applicantEmail)
            if (app.applicantName.isNotBlank()) add(app.applicantName)
            if (app.userHandle.isNotBlank()) add(app.userHandle)
          }
          if (state.gitHubConfig.owner.isNotBlank() && state.gitHubConfig.repo.isNotBlank()) {
            add("${state.gitHubConfig.owner.trim()}/${state.gitHubConfig.repo.trim()}")
          }
        },
    )

  fun recordAdminPhoneTest(
    state: OtaForgeUiState,
    logger: OtaDiagnosticLogger,
    rawDevice: String,
    resolvedDevice: String,
    rawRegion: String,
    currentBuild: String,
    bucket: Int,
    allReleases: List<OtaRelease>,
    resolution: UpdateResolution,
  ) {
    val cfg = state.gitHubConfig
    val normReg = rawRegion.trim().lowercase(Locale.US)
    logger.beginRun(
      source = DiagnosticSource.ADMIN_TEST_PHONE,
      repoSummary = "${cfg.owner}/${cfg.repo}@${cfg.branch} (${cfg.dataRoot}/)",
      querySummary =
        "device=$rawDevice→$resolvedDevice, region=$rawRegion→$normReg, build=${currentBuild.ifBlank { "<blank>" }}, bucket=$bucket%",
    )
    val regRegion =
      state.admin.regions.firstOrNull { it.code.trim().equals(normReg, ignoreCase = true) }
    val matchingReleases =
      allReleases.filter { rel ->
        rel.device.trim().equals(resolvedDevice, ignoreCase = true) &&
          rel.region.trim().equals(normReg, ignoreCase = true)
      }
    logger.record(
      step = "ADMIN_PHONE_TEST",
      snippet =
        "stagedReleases=${allReleases.size}, matchingScope=${matchingReleases.size}, " +
          "regionListed=${regRegion != null}, regionActive=${regRegion?.isActive}, outcome=${resolution::class.simpleName}",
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
          else -> DiagnosticSeverity.WARN
        },
    )
    val hasToken =
      state.admin.readOnlyTokenInput.isNotBlank() || state.admin.tokenInput.isNotBlank()
    val classification =
      OtaRootCauseClassifier.classify(
        RootCauseDiagnosticInput(
          source = DiagnosticSource.ADMIN_TEST_PHONE,
          config = cfg,
          rawDeviceInput = rawDevice,
          resolvedDevice = resolvedDevice,
          rawRegionInput = rawRegion,
          normalizedRegion = normReg,
          currentIncremental = currentBuild,
          clientBucket = bucket,
          selectedChannel = null,
          hasReadToken = hasToken,
          registryDevices = state.admin.devices,
          registryRegions = state.admin.regions,
          manifestFetchAttempted = matchingReleases.isNotEmpty(),
          manifestReleases = matchingReleases,
          feedFetchAttempted = false,
          userDownloadFeed = null,
          servedStaleCache = false,
          resolution = resolution,
          recentLogs = logger.snapshotEntries(),
        )
      )
    logger.setClassification(classification)
  }
}
