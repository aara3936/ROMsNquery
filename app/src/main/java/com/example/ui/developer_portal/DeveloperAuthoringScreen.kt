package com.example.ui.developer_portal

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BuildType
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ScheduleMode
import com.example.domain.DeviceRegionPathMatrix
import com.example.domain.OtaResolver
import com.example.domain.UpdateResolution
import com.example.ui.DeltaChainValidation
import com.example.ui.DeveloperSection
import com.example.ui.NextOsUiState
import com.example.ui.ReleaseBuilderState
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeSwitch
import com.example.ui.components.ForgeTextField
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.WorkflowStepBanner
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.adaptiveSemanticInk
import com.example.ui.theme.forgeItemMotion
import com.example.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperAuthoringScreen(
  uiState: NextOsUiState,
  pathMatrices: List<DeviceRegionPathMatrix>,
  chainValidations: List<DeltaChainValidation>,
  onSelectBuilderDevice: (String) -> Unit = {},
  onUpdateBuilder: ((ReleaseBuilderState) -> ReleaseBuilderState) -> Unit,
  onToggleBuilderRegion: (String) -> Unit,
  onCloneRelease: (OtaRelease) -> Unit,
  onProbeRemoteDigest: () -> Unit,
  onCancelRemoteDigestProbe: () -> Unit = {},
  onProbeLocalFileDigest: (Uri) -> Unit,
  onLoadGitHubReleases: () -> Unit = {},
  onSelectReleaseTag: (String) -> Unit = {},
  onCreateGitHubRelease: (String, String, String) -> Unit = { _, _, _ -> },
  onUploadReleaseAsset: (Uri, String) -> Unit = { _, _ -> },
  livePreviewResolution: UpdateResolution? = null,
  currentUtcIso: (Long) -> String = { "" },
  onSaveLocalDraft: () -> Unit = {},
  onContinueToRollout: () -> Unit,
  onStageAndOpenRollout: () -> Unit,
  onReleaseAndCommitNow: () -> Unit = {},
  onAddFullRomFallback: (String, String) -> Unit = { _, _ -> },
  onNavigateSection: (DeveloperSection) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val admin = uiState.admin
  val config = uiState.gitHubConfig
  val b = admin.builder
  val reducedMotion = LocalPrefersReducedMotion.current
  val stagedReleases = admin.stagedManifests.values.flatMap { it.releases }
  val hasBrokenGraphs = pathMatrices.any { it.hasBrokenChains }
  val hasMissingFallback =
    pathMatrices.any { m ->
      m.hops.any { it.packageType == PackageType.INCREMENTAL } && m.fullFallbackTargets.isEmpty()
    }
  val isConnected =
    admin.connectionStatus?.ok == true || (config.isValidRepoConfig() && admin.hasSavedToken)
  val unsavedManifests = admin.stagedManifests.values.filter { it.hasUnsavedChanges }
  val hasValidHttpsUrl = Formatters.isValidHttpUrl(b.url.trim()) && b.url.trim().startsWith("https://", ignoreCase = true)
  val hasPositiveSize = (b.sizeBytesInput.trim().toLongOrNull() ?: 0L) > 0L
  val hasValidSha = Formatters.isValidSha256(b.sha256.trim())
  val canReleaseNow =
    !admin.isSyncingGitHub &&
      admin.hasSavedToken &&
      config.isValidRepoConfig() &&
      b.selectedRegions.isNotEmpty() &&
      hasValidHttpsUrl &&
      hasPositiveSize &&
      hasValidSha

  val pickLocalRomLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        onProbeLocalFileDigest(uri)
      }
    }

  val pickReleaseAssetLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null && admin.selectedReleaseTag.isNotBlank()) {
        onUploadReleaseAsset(uri, admin.selectedReleaseTag)
      }
    }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item(key = "author_banner") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        WorkflowStepBanner(
          currentSection = DeveloperSection.AUTHORING,
          isConnected = isConnected,
          hasDevicesAndRegions = admin.devices.isNotEmpty() && admin.regions.isNotEmpty(),
          hasStagedManifests = admin.stagedManifests.isNotEmpty(),
          onSelectSection = onNavigateSection,
        )
      }
    }

    if (stagedReleases.isNotEmpty()) {
      item(key = "author_clone_picker") {
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          CloneReleasePickerCard(
            stagedReleases = stagedReleases,
            onCloneRelease = onCloneRelease,
          )
        }
      }
    }

    // 1. ROM Metadata, Upgrade Gates & Release Schedule
    item(key = "author_metadata") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "1. Device, Regions, Versions & Schedule",
          subtitle = "Target device, regions, build numbers, minimum incremental gate, and publish timing",
          trailing = { StatusBadge(b.packageType.badgeLabel, MaterialTheme.colorScheme.primary) },
        ) {
          Text("Device", style = MaterialTheme.typography.labelLarge)
          Spacer(modifier = Modifier.height(6.dp))
          if (admin.devices.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              admin.devices.forEach { dev ->
                ForgeFilterChip(
                  selected = b.device.equals(dev.codename, ignoreCase = true),
                  onClick = { onSelectBuilderDevice(dev.codename) },
                  label = { Text("${dev.displayName} (${dev.codename})") },
                )
              }
            }
            Spacer(modifier = Modifier.height(8.dp))
          }
          ForgeTextField(
            value = b.device,
            onValueChange = { v -> onUpdateBuilder { it.copy(device = v) } },
            label = { Text("Device Codename or Alias") },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
            modifier = Modifier.fillMaxWidth().testTag("builder_device_input"),
          )

          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = "Target Regions (${b.selectedRegions.size} selected)",
            style = MaterialTheme.typography.labelLarge,
          )
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            admin.regions.forEach { reg ->
              ForgeFilterChip(
                selected = reg.code in b.selectedRegions,
                onClick = { onToggleBuilderRegion(reg.code) },
                label = { Text(reg.code.uppercase(), style = MaterialTheme.typography.labelMedium) },
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            PackageType.entries.forEach { type ->
              ForgeFilterChip(
                selected = b.packageType == type,
                onClick = {
                  onUpdateBuilder {
                    it.copy(
                      packageType = type,
                      fromIncremental =
                        if (type == PackageType.FULL) "*"
                        else if (it.fromIncremental == "*") "100"
                        else it.fromIncremental,
                    )
                  }
                },
                label = { Text(type.badgeLabel) },
              )
            }
            BuildType.entries.forEach { bt ->
              ForgeFilterChip(
                selected = b.buildType == bt,
                onClick = { onUpdateBuilder { it.copy(buildType = bt) } },
                label = { Text(bt.wireValue) },
              )
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeTextField(
              value = b.fromIncremental,
              onValueChange = { v -> onUpdateBuilder { it.copy(fromIncremental = v) } },
              label = { Text("From Build (* = Full ROM)") },
              singleLine = true,
              textStyle =
                MaterialTheme.typography.bodyMedium.copy(
                  fontFamily = MonoFontFamily,
                  fontFeatureSettings = TABULAR_NUMBERS,
                ),
              modifier = Modifier.weight(1f).testTag("builder_from_input"),
            )
            ForgeTextField(
              value = b.toIncremental,
              onValueChange = { v -> onUpdateBuilder { it.copy(toIncremental = v) } },
              label = { Text("Target Build Number") },
              singleLine = true,
              textStyle =
                MaterialTheme.typography.bodyMedium.copy(
                  fontFamily = MonoFontFamily,
                  fontFeatureSettings = TABULAR_NUMBERS,
                ),
              modifier = Modifier.weight(1f).testTag("builder_to_input"),
            )
          }

          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeTextField(
              value = b.buildId,
              onValueChange = { v -> onUpdateBuilder { it.copy(buildId = v) } },
              label = { Text("System Build ID") },
              singleLine = true,
              textStyle =
                MaterialTheme.typography.bodyMedium.copy(
                  fontFamily = MonoFontFamily,
                  fontFeatureSettings = TABULAR_NUMBERS,
                ),
              modifier = Modifier.weight(1f),
            )
            ForgeTextField(
              value = b.romVersion,
              onValueChange = { v -> onUpdateBuilder { it.copy(romVersion = v) } },
              label = { Text("ROM Version Name") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }

          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeTextField(
              value = b.androidVersion,
              onValueChange = { v -> onUpdateBuilder { it.copy(androidVersion = v) } },
              label = { Text("Android OS") },
              singleLine = true,
              textStyle =
                MaterialTheme.typography.bodyMedium.copy(
                  fontFamily = MonoFontFamily,
                  fontFeatureSettings = TABULAR_NUMBERS,
                ),
              modifier = Modifier.weight(0.8f),
            )
            ForgeTextField(
              value = b.securityPatch,
              onValueChange = { v -> onUpdateBuilder { it.copy(securityPatch = v) } },
              label = { Text("Security Patch") },
              singleLine = true,
              textStyle =
                MaterialTheme.typography.bodyMedium.copy(
                  fontFamily = MonoFontFamily,
                  fontFeatureSettings = TABULAR_NUMBERS,
                ),
              modifier = Modifier.weight(1.2f),
            )
          }

          val publishMillis = if (b.publishAt.isNotBlank()) OtaResolver.parseIsoMillis(b.publishAt) else null
          val publishFormatError = b.publishAt.isNotBlank() && publishMillis == null
          val expiresMillis = if (b.expiresAt.isNotBlank()) OtaResolver.parseIsoMillis(b.expiresAt) else null
          val expiresFormatError = b.expiresAt.isNotBlank() && expiresMillis == null
          val expiresBeforePublish =
            publishMillis != null && expiresMillis != null && expiresMillis <= publishMillis
          val hasRuleErrors = publishFormatError || expiresFormatError || expiresBeforePublish

          Spacer(modifier = Modifier.height(10.dp))
          CollapsibleSection(
            title = "Build Rules & Scheduled Publish Window",
            subtitle =
              if (b.scheduleMode == ScheduleMode.SCHEDULED)
                "Scheduled release • Min build: ${b.minRequiredIncremental.ifBlank { "None" }}"
              else "Minimum required build, expiry window & require-Full-ROM switch",
            badgeText =
              if (hasRuleErrors) "CHECK TIME"
              else if (b.scheduleMode == ScheduleMode.SCHEDULED) "SCHEDULED"
              else null,
            badgeColor = if (hasRuleErrors) StatusCoral else StatusAmber,
            initiallyExpanded = b.scheduleMode == ScheduleMode.SCHEDULED || hasRuleErrors,
            testTag = "author_rules_schedule_toggle",
          ) {
            Text("Release Schedule", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              ScheduleMode.entries.forEach { mode ->
                ForgeFilterChip(
                  selected = b.scheduleMode == mode,
                  onClick = {
                    onUpdateBuilder {
                      it.copy(
                        scheduleMode = mode,
                        publishAt =
                          if (mode == ScheduleMode.SCHEDULED && it.publishAt.isBlank())
                            currentUtcIso(1L)
                          else it.publishAt,
                      )
                    }
                  },
                  label = { Text(mode.label) },
                )
              }
            }
            if (b.scheduleMode == ScheduleMode.SCHEDULED) {
              Spacer(modifier = Modifier.height(8.dp))
              ForgeTextField(
                value = b.publishAt,
                onValueChange = { v -> onUpdateBuilder { it.copy(publishAt = v) } },
                label = { Text("Scheduled Publish Time (UTC ISO-8601)") },
                isError = publishFormatError,
                supportingText =
                  if (publishFormatError) {
                    { Text("Expected UTC ISO-8601, e.g. 2026-12-30T23:59:59Z", color = StatusCoral) }
                  } else null,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                modifier = Modifier.fillMaxWidth().testTag("builder_publish_at_input"),
              )
              Spacer(modifier = Modifier.height(6.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ForgeOutlinedButton(
                  onClick = { onUpdateBuilder { it.copy(publishAt = currentUtcIso(0L)) } },
                ) { Text("Now") }
                ForgeOutlinedButton(
                  onClick = { onUpdateBuilder { it.copy(publishAt = currentUtcIso(1L)) } },
                ) {
                  Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("+1h")
                }
                ForgeOutlinedButton(
                  onClick = { onUpdateBuilder { it.copy(publishAt = currentUtcIso(24L)) } },
                ) { Text("+24h") }
              }
            }

            Spacer(modifier = Modifier.height(8.dp))
            ForgeTextField(
              value = b.minRequiredIncremental,
              onValueChange = { v -> onUpdateBuilder { it.copy(minRequiredIncremental = v) } },
              label = { Text("Minimum Required Build (Optional)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("builder_min_required_input"),
            )
            Spacer(modifier = Modifier.height(8.dp))
            ForgeTextField(
              value = b.expiresAt,
              onValueChange = { v -> onUpdateBuilder { it.copy(expiresAt = v) } },
              label = { Text("Expiry Time (Optional, UTC ISO-8601)") },
              isError = expiresFormatError || expiresBeforePublish,
              supportingText =
                when {
                  expiresFormatError -> {
                    { Text("Expected UTC ISO-8601, e.g. 2026-12-30T23:59:59Z", color = StatusCoral) }
                  }
                  expiresBeforePublish -> {
                    { Text("Expiry must be strictly after scheduled publish time", color = StatusCoral) }
                  }
                  else -> null
                },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("builder_expires_at_input"),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Require Full ROM (Block Delta Updates)",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
              )
              ForgeSwitch(
                checked = b.forceFullRom,
                onCheckedChange = { checked -> onUpdateBuilder { it.copy(forceFullRom = checked) } },
                modifier = Modifier.testTag("builder_force_full_switch"),
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          val selectedDeviceSoakDays =
            admin.devices.firstOrNull { it.codename.equals(b.device, ignoreCase = true) }?.soakDaysPerWave ?: 2
          val stagedForReadiness =
            admin.stagedManifests.values.flatMap { it.releases }
          PromotionPipelineEditorCard(
            builder = b,
            soakDaysPerWave = selectedDeviceSoakDays,
            allStagedReleases = stagedForReadiness,
            currentUtcIso = currentUtcIso,
            onUpdateBuilder = onUpdateBuilder,
          )
        }
      }
    }

    // 2. URL, Byte Size & SHA-256 Checksum
    item(key = "author_artifacts") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "2. Download Link, Size & SHA-256",
          subtitle = "Paste ZIP URL or pick a local ROM file to auto-fill exact byte size & SHA-256",
        ) {
          ForgeTextField(
            value = b.url,
            onValueChange = { v -> onUpdateBuilder { it.copy(url = v) } },
            label = { Text("Direct ZIP Download Link (https://...)") },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
            modifier = Modifier.fillMaxWidth().testTag("builder_url_input"),
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeOutlinedButton(
              onClick = onProbeRemoteDigest,
              enabled = !b.isProbingDigest,
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(1f).testTag("auto_digest_url_button"),
            ) {
              if (b.isProbingDigest) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              } else {
                Icon(Icons.Filled.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
              }
              Spacer(modifier = Modifier.width(6.dp))
              Text("Hash from URL", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            ForgeOutlinedButton(
              onClick = { pickLocalRomLauncher.launch(arrayOf("*/*")) },
              enabled = !b.isProbingDigest,
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(1f).testTag("auto_digest_local_button"),
            ) {
              Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Hash Local ZIP", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          if (b.isProbingDigest) {
            Spacer(modifier = Modifier.height(8.dp))
            val total = b.digestTotalBytes
            if (total != null && total > 0L) {
              LinearProgressIndicator(
                progress = { (b.digestDownloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(ForgeShapeTokens.ExtraSmall),
              )
            } else {
              LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(ForgeShapeTokens.ExtraSmall),
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            ForgeOutlinedButton(
              onClick = onCancelRemoteDigestProbe,
              glowColor = StatusCoral,
              modifier = Modifier.fillMaxWidth().testTag("cancel_digest_probe_button"),
            ) {
              Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Cancel Probe")
            }
          }
          if (!b.digestStatusMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = b.digestStatusMessage,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }

          Spacer(modifier = Modifier.height(8.dp))
          val parsedBytes = b.sizeBytesInput.trim().toLongOrNull() ?: 0L
          ForgeTextField(
            value = b.sizeBytesInput,
            onValueChange = { v -> onUpdateBuilder { it.copy(sizeBytesInput = v) } },
            label = {
              Text(
                if (parsedBytes > 0L) "Size in Bytes (${Formatters.formatBytes(parsedBytes)})"
                else "Size in Bytes"
              )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            textStyle =
              MaterialTheme.typography.bodyMedium.copy(
                fontFamily = MonoFontFamily,
                fontFeatureSettings = TABULAR_NUMBERS,
              ),
            modifier = Modifier.fillMaxWidth().testTag("builder_size_input"),
          )
          Spacer(modifier = Modifier.height(8.dp))
          ForgeTextField(
            value = b.sha256,
            onValueChange = { v -> onUpdateBuilder { it.copy(sha256 = v) } },
            label = { Text("SHA-256 Digest (64 hex chars)") },
            singleLine = true,
            textStyle =
              MaterialTheme.typography.bodyMedium.copy(
                fontFamily = MonoFontFamily,
                fontFeatureSettings = TABULAR_NUMBERS,
              ),
            modifier = Modifier.fillMaxWidth().testTag("builder_sha_input"),
          )

          Spacer(modifier = Modifier.height(10.dp))
          CollapsibleSection(
            title = "Optional Mirrors, MD5 & GPG Signature",
            subtitle = "Secondary mirror URLs, MD5 hash, and signature ID",
            initiallyExpanded = false,
            testTag = "author_mirrors_optional_toggle",
          ) {
            ForgeTextField(
              value = b.mirrorsInput,
              onValueChange = { v -> onUpdateBuilder { it.copy(mirrorsInput = v) } },
              label = { Text("Backup Mirror URLs (comma-separated)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ForgeTextField(
                value = b.md5,
                onValueChange = { v -> onUpdateBuilder { it.copy(md5 = v) } },
                label = { Text("MD5 (optional)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                modifier = Modifier.weight(1f),
              )
              ForgeTextField(
                value = b.gpgSignature,
                onValueChange = { v -> onUpdateBuilder { it.copy(gpgSignature = v) } },
                label = { Text("GPG / Signature ID") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                modifier = Modifier.weight(1f),
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          var showCreateReleaseForm by remember { mutableStateOf(false) }
          var newTagInput by remember { mutableStateOf("") }
          var newTitleInput by remember { mutableStateOf("") }
          var newNotesInput by remember { mutableStateOf("") }

          CollapsibleSection(
            title = "GitHub Releases Asset Manager",
            subtitle = "Create release tags and upload ROM ZIP + .sha256 sidecar directly",
            badgeText =
              if (admin.selectedReleaseTag.isNotBlank()) admin.selectedReleaseTag
              else if (admin.gitHubReleases.isNotEmpty()) "${admin.gitHubReleases.size} Tags"
              else null,
            initiallyExpanded = false,
            testTag = "author_releases_manager_toggle",
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ForgeOutlinedButton(
                onClick = onLoadGitHubReleases,
                enabled = !admin.isLoadingReleases && !admin.isUploadingAsset,
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.weight(1f).testTag("refresh_github_releases_button"),
              ) {
                if (admin.isLoadingReleases) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                  Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text("Refresh Releases", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              ForgeOutlinedButton(
                onClick = { showCreateReleaseForm = !showCreateReleaseForm },
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.weight(1f).testTag("toggle_new_release_tag_button"),
              ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("New Release Tag", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }

            if (showCreateReleaseForm) {
              Spacer(modifier = Modifier.height(8.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                ForgeTextField(
                  value = newTagInput,
                  onValueChange = { newTagInput = it },
                  label = { Text("Tag (e.g. v3.2-${b.device.ifBlank { "rom" }})") },
                  singleLine = true,
                  textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                  modifier = Modifier.weight(1f).testTag("new_release_tag_input"),
                )
                ForgeTextField(
                  value = newTitleInput,
                  onValueChange = { newTitleInput = it },
                  label = { Text("Release Title") },
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("new_release_title_input"),
                )
              }
              Spacer(modifier = Modifier.height(6.dp))
              ForgeTextField(
                value = newNotesInput,
                onValueChange = { newNotesInput = it },
                label = { Text("Release Notes (optional)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
              )
              Spacer(modifier = Modifier.height(6.dp))
              ForgeButton(
                onClick = {
                  onCreateGitHubRelease(newTagInput, newTitleInput, newNotesInput)
                  newTagInput = ""
                  newTitleInput = ""
                  newNotesInput = ""
                  showCreateReleaseForm = false
                },
                enabled = newTagInput.isNotBlank() && !admin.isLoadingReleases,
                modifier = Modifier.fillMaxWidth().testTag("create_release_tag_button"),
              ) {
                Text("Create Release Tag on GitHub")
              }
            }

            if (admin.gitHubReleases.isNotEmpty()) {
              Spacer(modifier = Modifier.height(8.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                admin.gitHubReleases.take(12).forEach { rel ->
                  ForgeFilterChip(
                    selected = rel.tagName == admin.selectedReleaseTag,
                    onClick = { onSelectReleaseTag(rel.tagName) },
                    label = { Text("${rel.tagName} (${rel.assets.size})") },
                  )
                }
              }
            }

            Spacer(modifier = Modifier.height(8.dp))
            ForgeButton(
              onClick = { pickReleaseAssetLauncher.launch(arrayOf("*/*")) },
              enabled = !admin.isUploadingAsset && admin.selectedReleaseTag.isNotBlank(),
              modifier = Modifier.fillMaxWidth().testTag("upload_release_zip_button"),
            ) {
              if (admin.isUploadingAsset) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Uploading ROM & .sha256...")
              } else {
                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text =
                    if (admin.selectedReleaseTag.isNotBlank())
                      "Upload ZIP + .sha256 to ${admin.selectedReleaseTag}"
                    else "Select or Create Release Tag First",
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            if (!admin.assetUploadStatus.isNullOrBlank()) {
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = admin.assetUploadStatus,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }
    }

    // 3. Changelog, Compatibility & Staging Drafts
    item(key = "author_changelog") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "3. Release Notes, Compatibility & Drafts",
          subtitle = "Changelog, OEM targeting gates, live preview & staging to drafts (never publishes live immediately)",
        ) {
          ForgeTextField(
            value = b.changelog,
            onValueChange = { v -> onUpdateBuilder { it.copy(changelog = v) } },
            label = { Text("Summary Headline / What's New") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
          )

          Spacer(modifier = Modifier.height(10.dp))
          CollapsibleSection(
            title = "Categorized Changelog Sections",
            subtitle = "Security, System, UI, Camera, Performance & Bug Fixes",
            initiallyExpanded = false,
            testTag = "author_categorized_changelog_toggle",
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ForgeTextField(
                value = b.secSecurity,
                onValueChange = { v -> onUpdateBuilder { it.copy(secSecurity = v) } },
                label = { Text("Security") },
                modifier = Modifier.weight(1f),
              )
              ForgeTextField(
                value = b.secSystem,
                onValueChange = { v -> onUpdateBuilder { it.copy(secSystem = v) } },
                label = { Text("System") },
                modifier = Modifier.weight(1f),
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ForgeTextField(
                value = b.secUi,
                onValueChange = { v -> onUpdateBuilder { it.copy(secUi = v) } },
                label = { Text("UI & Experience") },
                modifier = Modifier.weight(1f),
              )
              ForgeTextField(
                value = b.secCamera,
                onValueChange = { v -> onUpdateBuilder { it.copy(secCamera = v) } },
                label = { Text("Camera") },
                modifier = Modifier.weight(1f),
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ForgeTextField(
                value = b.secPerformance,
                onValueChange = { v -> onUpdateBuilder { it.copy(secPerformance = v) } },
                label = { Text("Performance") },
                modifier = Modifier.weight(1f),
              )
              ForgeTextField(
                value = b.secBugFixes,
                onValueChange = { v -> onUpdateBuilder { it.copy(secBugFixes = v) } },
                label = { Text("Bug Fixes") },
                modifier = Modifier.weight(1f),
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          OemTargetingRulesCollapsible(
            builder = b,
            onUpdateBuilder = onUpdateBuilder,
          )

          if (livePreviewResolution != null) {
            Spacer(modifier = Modifier.height(10.dp))
            BuilderLiveEligibilityBanner(resolution = livePreviewResolution)
          }

          Spacer(modifier = Modifier.height(14.dp))
          // Grouped UNSAVED manifests + Pre-Publish Validation Checklist
          LiquidGlassSurface(
            shape = ForgeShapeTokens.Small,
            cornerRadius = ForgeCornerRadius.Small,
            glowColor = if (canReleaseNow) StatusEmerald else StatusAmber,
            accentHighlighted = true,
            contentPadding = 12.dp,
            modifier = Modifier.fillMaxWidth().testTag("author_validation_checklist"),
          ) {
            val isDarkChecklist = MaterialTheme.colorScheme.background.red < 0.2f
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text =
                  if (canReleaseNow) "Ready to Release & Commit"
                  else "Release & Commit Checklist",
                style = MaterialTheme.typography.labelLarge,
                color = adaptiveSemanticInk(if (canReleaseNow) StatusEmerald else StatusAmber, isDarkChecklist),
              )
              if (unsavedManifests.isNotEmpty()) {
                Text(
                  text = "Unsaved (${unsavedManifests.size}): ${unsavedManifests.joinToString(", ") { it.path.substringAfterLast('/') }}",
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              val checkItems =
                listOf(
                  "GitHub write token saved (Setup)" to admin.hasSavedToken,
                  "Valid HTTPS download URL" to hasValidHttpsUrl,
                  "Non-zero package size" to hasPositiveSize,
                  "Valid 64-char SHA-256 checksum" to hasValidSha,
                  "At least 1 target region selected" to b.selectedRegions.isNotEmpty(),
                  "Full ROM (*) fallback present" to !hasMissingFallback,
                )
              checkItems.forEach { (label, ok) ->
                val itemColor = adaptiveSemanticInk(if (ok) StatusEmerald else StatusAmber, isDarkChecklist)
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = itemColor,
                    modifier = Modifier.size(14.dp),
                  )
                  Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ok) MaterialTheme.colorScheme.onSurface else itemColor,
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeOutlinedButton(
              onClick = onSaveLocalDraft,
              enabled = !admin.isSyncingGitHub,
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(1f).testTag("save_local_draft_button"),
            ) {
              Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Save Draft", maxLines = 1, softWrap = false)
            }
            ForgeButton(
              onClick = onStageAndOpenRollout,
              enabled = !admin.isSyncingGitHub,
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.weight(1f).testTag("stage_release_button"),
            ) {
              if (admin.isSyncingGitHub) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Staging...", maxLines = 1)
              } else {
                Icon(Icons.Filled.Publish, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Stage (${b.selectedRegions.size})", maxLines = 1, softWrap = false)
              }
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          ForgeButton(
            onClick = onReleaseAndCommitNow,
            enabled = canReleaseNow,
            glowColor = StatusEmerald,
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.fillMaxWidth().testTag("release_and_commit_now_button"),
          ) {
            if (admin.isSyncingGitHub) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Committing Dual Manifests...", maxLines = 2)
            } else {
              Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text =
                  if (!admin.hasSavedToken) "Read-Only (Token Required)"
                  else "Release & Commit (${b.selectedRegions.size})",
                maxLines = 2,
              )
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text =
              "Single action writes both management controls (${config.dataRoot}/{device}/{region}.json) and User Portal downloads (${config.dataRoot}/downloads/{device}/{region}.json) directly to branch ${config.branch} with zero GitHub Actions workflows.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(8.dp))
          ForgeOutlinedButton(
            onClick = onContinueToRollout,
            modifier = Modifier.fillMaxWidth().testTag("continue_to_rollout_button"),
          ) {
            Text("Open Rollout & Publish", maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
          }
        }
      }
    }

    // Upgrade Path Matrix & Delta Chain Validator
    item(key = "author_matrix") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        UpgradePathMatrixCard(
          matrices = pathMatrices,
          onAddFullRomFallback = onAddFullRomFallback,
        )
      }
    }

    item(key = "author_chain_check") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Upgrade Path & Delta Chain Check",
          subtitle = "Checks incremental build paths & Full ROM (*) fallback coverage",
          trailing = { Icon(Icons.Filled.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
          accentColor = if (hasBrokenGraphs) StatusCoral else MaterialTheme.colorScheme.primary,
        ) {
          if (chainValidations.isEmpty()) {
            EmptyStatePanel(
              icon = Icons.Filled.Link,
              title = "No Chains Checked Yet",
              message = "Stage or pull incremental releases to validate delta bases and Full ROM (*) fallback coverage.",
            )
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              chainValidations.forEach { item ->
                val ok = item.hasFullFallback && item.hasBaseOrTargetValid
                val color = if (ok) StatusEmerald else StatusAmber
                LiquidGlassSurface(
                  shape = ForgeShapeTokens.Medium,
                  cornerRadius = ForgeCornerRadius.Medium,
                  glowColor = color,
                  accentHighlighted = true,
                  contentPadding = 12.dp,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Icon(
                      imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                      contentDescription = null,
                      tint = color,
                    )
                    Column {
                      Text(
                        text = "${item.device}/${item.region}: ${item.chainLabel}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                      )
                      Text(text = item.message, style = MaterialTheme.typography.bodySmall)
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
}

@Composable
internal fun BuilderLiveEligibilityBanner(resolution: UpdateResolution) {
  val (label, detail, color) =
    when (resolution) {
      is UpdateResolution.UpdateAvailable ->
        Triple(
          "ELIGIBLE PREVIEW",
          "Sim device resolves ${resolution.primaryRelease.packageType.badgeLabel} -> ${resolution.primaryRelease.toIncremental} (${resolution.matchReason})",
          StatusEmerald,
        )
      is UpdateResolution.ScheduledComingSoon ->
        Triple("SCHEDULED PREVIEW", resolution.reasonSummary, StatusAmber)
      is UpdateResolution.StagedNotInSlab ->
        Triple("HELD IN SLAB", resolution.reasonSummary, StatusAmber)
      is UpdateResolution.BuildHalted ->
        Triple(resolution.statusLabel, resolution.reasonSummary, StatusCoral)
      is UpdateResolution.UpToDate ->
        Triple("UP TO DATE", "Simulator build '${resolution.currentIncremental}' matches target.", StatusEmerald)
      is UpdateResolution.NoUpdateAvailable ->
        Triple("BLOCKED IN PREVIEW", resolution.reason, StatusCoral)
    }

  LiquidGlassSurface(
    shape = ForgeShapeTokens.Medium,
    cornerRadius = ForgeCornerRadius.Medium,
    glowColor = color,
    accentHighlighted = true,
    contentPadding = 12.dp,
    modifier = Modifier.fillMaxWidth().testTag("live_eligibility_preview_banner"),
  ) {
    Row(
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Visibility,
        contentDescription = null,
        tint = color,
        modifier = Modifier.size(18.dp),
      )
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        StatusBadge(text = label, color = color)
        Text(text = detail, style = MaterialTheme.typography.bodySmall)
      }
    }
  }
}
