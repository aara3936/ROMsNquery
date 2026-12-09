package com.example.ui.developer_portal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.data.model.PackageType
import com.example.ui.DeltaChainValidation
import com.example.ui.DeveloperSection
import com.example.ui.OtaForgeUiState
import com.example.ui.ReleaseBuilderState
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.util.Formatters

@Composable
fun DeveloperBuildsAndChainsScreen(
  uiState: OtaForgeUiState,
  chainValidations: List<DeltaChainValidation>,
  onUpdateBuilder: ((ReleaseBuilderState) -> ReleaseBuilderState) -> Unit,
  onStageAndInspect: (DeveloperSection) -> Unit,
  modifier: Modifier = Modifier,
) {
  val admin = uiState.admin
  val b = admin.builder

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item {
      Column(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
        SectionCard(
          title = "ROM Build & Artifact Registry",
          subtitle = "Configure build metadata, package type, and delta incremental chain",
          trailing = { StatusBadge(b.packageType.badgeLabel, MaterialTheme.colorScheme.primary) },
        ) {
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
          Spacer(modifier = Modifier.height(8.dp))

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

    item {
      Column(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
        SectionCard(
          title = "Mirror & Checksum Manager",
          subtitle = "Primary URL, backup mirrors, byte size, SHA-256, MD5, and GPG signature",
        ) {
          OutlinedTextField(
            value = b.url,
            onValueChange = { v -> onUpdateBuilder { it.copy(url = v) } },
            label = { Text("Primary Download URL (https://...)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("builder_url_input"),
          )
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = b.mirrorsInput,
            onValueChange = { v -> onUpdateBuilder { it.copy(mirrorsInput = v) } },
            label = { Text("Backup Mirror URLs (comma-separated)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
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
            label = { Text("SHA-256 Digest") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("builder_sha_input"),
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

    item {
      Column(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
        SectionCard(
          title = "Categorized Changelog & Release Notes",
          subtitle = "Structured notes displayed cleanly in the consumer User Portal",
        ) {
          OutlinedTextField(
            value = b.changelog,
            onValueChange = { v -> onUpdateBuilder { it.copy(changelog = v) } },
            label = { Text("Summary Headline / General Notes") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(modifier = Modifier.height(8.dp))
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

          Spacer(modifier = Modifier.height(12.dp))
          Button(
            onClick = { onStageAndInspect(DeveloperSection.INSPECTOR_SYNC) },
            enabled = !admin.isSyncingGitHub,
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("stage_release_button"),
          ) {
            if (admin.isSyncingGitHub) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Staging Releases...")
            } else {
              Icon(Icons.Filled.Publish, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Stage Build for Selected Regions (${b.selectedRegions.size})")
            }
          }
        }
      }
    }

    item {
      Column(modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
        SectionCard(
          title = "Delta Chain Validator",
          subtitle = "Verifies that every incremental OTA has a valid base and Full ROM (*) fallback",
          trailing = { Icon(Icons.Filled.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        ) {
          if (chainValidations.isEmpty()) {
            Text(
              text = "Stage or pull incremental releases to validate delta chains and '*' fallbacks.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              chainValidations.forEach { item ->
                val ok = item.hasFullFallback && item.hasBaseOrTargetValid
                val color = if (ok) StatusEmerald else StatusAmber
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = color.copy(alpha = 0.12f),
                  border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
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
