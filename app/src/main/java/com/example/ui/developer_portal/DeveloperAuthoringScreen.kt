package com.example.ui.developer_portal

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BuildType
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.domain.DeviceRegionPathMatrix
import com.example.ui.DeltaChainValidation
import com.example.ui.OtaForgeUiState
import com.example.ui.ReleaseBuilderState
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperAuthoringScreen(
  uiState: OtaForgeUiState,
  pathMatrices: List<DeviceRegionPathMatrix>,
  chainValidations: List<DeltaChainValidation>,
  onUpdateBuilder: ((ReleaseBuilderState) -> ReleaseBuilderState) -> Unit,
  onToggleBuilderRegion: (String) -> Unit,
  onCloneRelease: (OtaRelease) -> Unit,
  onProbeRemoteDigest: () -> Unit,
  onProbeLocalFileDigest: (Uri) -> Unit,
  onContinueToRollout: () -> Unit,
  onStageAndOpenRollout: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val admin = uiState.admin
  val b = admin.builder
  val stagedReleases = admin.stagedManifests.values.flatMap { it.releases }
  val hasBrokenGraphs = pathMatrices.any { it.hasBrokenChains }

  val pickLocalRomLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        onProbeLocalFileDigest(uri)
      }
    }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    if (stagedReleases.isNotEmpty()) {
      item {
        Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
          CloneReleasePickerCard(
            stagedReleases = stagedReleases,
            onCloneRelease = onCloneRelease,
          )
        }
      }
    }

    // Step 1: ROM Metadata
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "1. ROM Metadata",
          subtitle = "Target device, regions, package type, and build numbers",
          trailing = { StatusBadge(b.packageType.badgeLabel, MaterialTheme.colorScheme.primary) },
        ) {
          Text("Device", style = MaterialTheme.typography.labelLarge)
          Spacer(modifier = Modifier.height(6.dp))
          if (admin.devices.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              admin.devices.forEach { dev ->
                FilterChip(
                  selected = b.device.equals(dev.codename, ignoreCase = true),
                  onClick = { onUpdateBuilder { it.copy(device = dev.codename) } },
                  label = { Text("${dev.displayName} (${dev.codename})") },
                )
              }
            }
            Spacer(modifier = Modifier.height(6.dp))
          }
          OutlinedTextField(
            value = b.device,
            onValueChange = { v -> onUpdateBuilder { it.copy(device = v) } },
            label = { Text("Device Codename (e.g. your device model)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("builder_device_input"),
          )

          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "Regions (${b.selectedRegions.size} selected)",
            style = MaterialTheme.typography.labelLarge,
          )
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            admin.regions.forEach { reg ->
              FilterChip(
                selected = reg.code in b.selectedRegions,
                onClick = { onToggleBuilderRegion(reg.code) },
                label = { Text(reg.code.uppercase(), style = MaterialTheme.typography.labelMedium) },
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            PackageType.entries.forEach { type ->
              FilterChip(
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
              FilterChip(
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
            OutlinedTextField(
              value = b.fromIncremental,
              onValueChange = { v -> onUpdateBuilder { it.copy(fromIncremental = v) } },
              label = { Text("from_incremental (* = full)") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("builder_from_input"),
            )
            OutlinedTextField(
              value = b.toIncremental,
              onValueChange = { v -> onUpdateBuilder { it.copy(toIncremental = v) } },
              label = { Text("to_incremental") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("builder_to_input"),
            )
          }

          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = b.buildId,
              onValueChange = { v -> onUpdateBuilder { it.copy(buildId = v) } },
              label = { Text("Build ID") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = b.romVersion,
              onValueChange = { v -> onUpdateBuilder { it.copy(romVersion = v) } },
              label = { Text("ROM Version") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }

          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = b.androidVersion,
              onValueChange = { v -> onUpdateBuilder { it.copy(androidVersion = v) } },
              label = { Text("Android Version") },
              singleLine = true,
              modifier = Modifier.weight(0.8f),
            )
            OutlinedTextField(
              value = b.securityPatch,
              onValueChange = { v -> onUpdateBuilder { it.copy(securityPatch = v) } },
              label = { Text("Security Patch") },
              singleLine = true,
              modifier = Modifier.weight(1.2f),
            )
          }
        }
      }
    }

    // Step 2: URL, Byte Size & SHA-256 Checksum
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "2. Package URL, Size & SHA-256",
          subtitle = "Paste download URL or pick a local ZIP to auto-compute exact byte size & digest",
        ) {
          OutlinedTextField(
            value = b.url,
            onValueChange = { v -> onUpdateBuilder { it.copy(url = v) } },
            label = { Text("Primary Download URL (https://...)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("builder_url_input"),
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = onProbeRemoteDigest,
              enabled = !b.isProbingDigest,
              modifier = Modifier.weight(1f).height(48.dp).testTag("auto_digest_url_button"),
            ) {
              if (b.isProbingDigest) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              } else {
                Icon(Icons.Filled.Calculate, contentDescription = null)
              }
              Spacer(modifier = Modifier.width(6.dp))
              Text("Calc URL Digest")
            }
            OutlinedButton(
              onClick = { pickLocalRomLauncher.launch(arrayOf("*/*")) },
              enabled = !b.isProbingDigest,
              modifier = Modifier.weight(1f).height(48.dp).testTag("auto_digest_local_button"),
            ) {
              Icon(Icons.Filled.FolderOpen, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Calc Local File")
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
          OutlinedTextField(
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
            modifier = Modifier.fillMaxWidth().testTag("builder_size_input"),
          )
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = b.sha256,
            onValueChange = { v -> onUpdateBuilder { it.copy(sha256 = v) } },
            label = { Text("SHA-256 Digest (64 hex chars)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("builder_sha_input"),
          )

          Spacer(modifier = Modifier.height(10.dp))
          CollapsibleSection(
            title = "Optional Mirrors, MD5 & GPG Signature",
            subtitle = "Secondary mirror URLs, MD5 hash, and signature ID",
            initiallyExpanded = false,
            testTag = "author_mirrors_optional_toggle",
          ) {
            OutlinedTextField(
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
              OutlinedTextField(
                value = b.md5,
                onValueChange = { v -> onUpdateBuilder { it.copy(md5 = v) } },
                label = { Text("MD5 (optional)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              OutlinedTextField(
                value = b.gpgSignature,
                onValueChange = { v -> onUpdateBuilder { it.copy(gpgSignature = v) } },
                label = { Text("GPG / Signature ID") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }
    }

    // Step 3: Changelog & Optional OEM Targeting
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "3. Changelog & Compatibility",
          subtitle = "Release notes shown in the User Portal and optional hardware/OS gates",
        ) {
          OutlinedTextField(
            value = b.changelog,
            onValueChange = { v -> onUpdateBuilder { it.copy(changelog = v) } },
            label = { Text("Summary Headline / General Notes") },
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
              OutlinedTextField(
                value = b.secSecurity,
                onValueChange = { v -> onUpdateBuilder { it.copy(secSecurity = v) } },
                label = { Text("Security") },
                modifier = Modifier.weight(1f),
              )
              OutlinedTextField(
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
              OutlinedTextField(
                value = b.secUi,
                onValueChange = { v -> onUpdateBuilder { it.copy(secUi = v) } },
                label = { Text("UI & Experience") },
                modifier = Modifier.weight(1f),
              )
              OutlinedTextField(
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
              OutlinedTextField(
                value = b.secPerformance,
                onValueChange = { v -> onUpdateBuilder { it.copy(secPerformance = v) } },
                label = { Text("Performance") },
                modifier = Modifier.weight(1f),
              )
              OutlinedTextField(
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

          Spacer(modifier = Modifier.height(14.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = onContinueToRollout,
              modifier = Modifier.weight(1f).height(48.dp).testTag("continue_to_rollout_button"),
            ) {
              Text("Rollout Options")
              Spacer(modifier = Modifier.width(6.dp))
              Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
            }
            Button(
              onClick = onStageAndOpenRollout,
              enabled = !admin.isSyncingGitHub,
              modifier = Modifier.weight(1.25f).height(48.dp).testTag("stage_release_button"),
            ) {
              if (admin.isSyncingGitHub) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Staging...")
              } else {
                Icon(Icons.Filled.Publish, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Stage (${b.selectedRegions.size})")
              }
            }
          }
        }
      }
    }

    // Upgrade Path Matrix & Delta Chain Validator
    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        UpgradePathMatrixCard(matrices = pathMatrices)
      }
    }

    item {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Delta Chain Validator",
          subtitle = "Verifies base incremental builds & Full ROM (*) fallback paths",
          trailing = { Icon(Icons.Filled.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
          accentColor = if (hasBrokenGraphs) StatusCoral else MaterialTheme.colorScheme.outline,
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
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = color.copy(alpha = 0.12f),
                  border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(10.dp),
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
