package com.example.ui.developer_portal

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BootloaderRequirement
import com.example.data.model.NetworkPolicy
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.domain.DeviceRegionPathMatrix
import com.example.ui.ReleaseBuilderState
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeSwitch
import com.example.ui.components.ForgeTextField
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import androidx.compose.foundation.layout.widthIn
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.TABULAR_NUMBERS

@Composable
fun CloneReleasePickerCard(
  stagedReleases: List<OtaRelease>,
  onCloneRelease: (OtaRelease) -> Unit,
) {
  if (stagedReleases.isEmpty()) return
  SectionCard(
    title = "Quick Clone Previous Build",
    subtitle = "Duplicate metadata, OEM gates, and changelog template for fast patches",
    trailing = { StatusBadge("${stagedReleases.size} Ready", MaterialTheme.colorScheme.primary) },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      stagedReleases.forEach { rel ->
        ForgeOutlinedButton(
          onClick = { onCloneRelease(rel) },
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier = Modifier.testTag("clone_build_${rel.releaseId}"),
        ) {
          Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Clone ${rel.region.uppercase()} ${rel.toIncremental}",
            maxLines = 1,
            softWrap = false,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OemTargetingRulesCollapsible(
  builder: ReleaseBuilderState,
  onUpdateBuilder: ((ReleaseBuilderState) -> ReleaseBuilderState) -> Unit,
) {
  CollapsibleSection(
    title = "Optional Device & Compatibility Rules",
    subtitle =
      if (builder.mandatoryUpdate) "Mandatory Update • Min Bat ${builder.batteryMinPercentInput}% • ${builder.networkPolicy.label}"
      else "Min Bat ${builder.batteryMinPercentInput}% • Bootloader: ${builder.bootloaderStatus.label} • ${builder.networkPolicy.label}",
    badgeText = if (builder.mandatoryUpdate) "MANDATORY" else "OPTIONAL",
    badgeColor = if (builder.mandatoryUpdate) StatusCoral else StatusEmerald,
    initiallyExpanded = false,
    testTag = "author_oem_rules_toggle",
  ) {
    ForgeTextField(
      value = builder.targetAndroidVersionsInput,
      onValueChange = { v -> onUpdateBuilder { it.copy(targetAndroidVersionsInput = v) } },
      label = { Text("Allowed Android Versions (e.g. 14, 15)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("builder_target_os_input"),
    )
    Spacer(modifier = Modifier.height(8.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ForgeTextField(
        value = builder.minOsVersion,
        onValueChange = { v -> onUpdateBuilder { it.copy(minOsVersion = v) } },
        label = { Text("Min Android OS") },
        singleLine = true,
        modifier = Modifier.weight(1f).testTag("builder_min_os_input"),
      )
      ForgeTextField(
        value = builder.maxOsVersion,
        onValueChange = { v -> onUpdateBuilder { it.copy(maxOsVersion = v) } },
        label = { Text("Max Android OS") },
        singleLine = true,
        modifier = Modifier.weight(1f).testTag("builder_max_os_input"),
      )
    }
    Spacer(modifier = Modifier.height(8.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ForgeTextField(
        value = builder.carrierSku,
        onValueChange = { v -> onUpdateBuilder { it.copy(carrierSku = v) } },
        label = { Text("Carrier / SKU Tag (e.g. OPEN, JIO)") },
        singleLine = true,
        modifier = Modifier.weight(1f).testTag("builder_carrier_sku_input"),
      )
      ForgeTextField(
        value = builder.regionLock,
        onValueChange = { v -> onUpdateBuilder { it.copy(regionLock = v) } },
        label = { Text("Restrict to Region (e.g. PK, IN)") },
        singleLine = true,
        modifier = Modifier.weight(1f).testTag("builder_region_lock_input"),
      )
    }
    Spacer(modifier = Modifier.height(8.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ForgeTextField(
        value = builder.hardwareRevision,
        onValueChange = { v -> onUpdateBuilder { it.copy(hardwareRevision = v) } },
        label = { Text("Hardware Revision (e.g. EVT2)") },
        singleLine = true,
        modifier = Modifier.weight(1f).testTag("builder_hw_rev_input"),
      )
      ForgeTextField(
        value = builder.nvId,
        onValueChange = { v -> onUpdateBuilder { it.copy(nvId = v) } },
        label = { Text("Modem / Board NV ID (Optional)") },
        singleLine = true,
        modifier = Modifier.weight(1f).testTag("builder_nv_id_input"),
      )
    }
    Spacer(modifier = Modifier.height(8.dp))

    ForgeTextField(
      value = builder.batteryMinPercentInput,
      onValueChange = { v -> onUpdateBuilder { it.copy(batteryMinPercentInput = v) } },
      label = { Text("Minimum Battery % Required (e.g. 30)") },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
      singleLine = true,
      textStyle =
        MaterialTheme.typography.bodyMedium.copy(
          fontFamily = MonoFontFamily,
          fontFeatureSettings = TABULAR_NUMBERS,
        ),
      modifier = Modifier.fillMaxWidth().testTag("builder_battery_min_input"),
    )

    Spacer(modifier = Modifier.height(10.dp))
    Text("Bootloader Requirement", style = MaterialTheme.typography.labelLarge)
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      BootloaderRequirement.entries.forEach { req ->
        ForgeFilterChip(
          selected = builder.bootloaderStatus == req,
          onClick = { onUpdateBuilder { it.copy(bootloaderStatus = req) } },
          label = { Text(req.label) },
        )
      }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Text("Download Network Policy", style = MaterialTheme.typography.labelLarge)
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      NetworkPolicy.entries.forEach { np ->
        ForgeFilterChip(
          selected = builder.networkPolicy == np,
          onClick = { onUpdateBuilder { it.copy(networkPolicy = np) } },
          label = { Text(np.label) },
        )
      }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
        Text(
          text = "Mandatory Critical Update",
          style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
        )
        Text(
          text = "Marks this release as a critical security update in the User Portal",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Box(
        modifier = Modifier.widthIn(min = 56.dp),
        contentAlignment = Alignment.CenterEnd,
      ) {
        ForgeSwitch(
          checked = builder.mandatoryUpdate,
          onCheckedChange = { checked -> onUpdateBuilder { it.copy(mandatoryUpdate = checked) } },
          glowColor = StatusCoral,
          modifier = Modifier.testTag("builder_mandatory_switch"),
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UpgradePathMatrixCard(
  matrices: List<DeviceRegionPathMatrix>,
  onAddFullRomFallback: ((device: String, region: String) -> Unit)? = null,
) {
  SectionCard(
    title = "Upgrade Path & Delta Matrix",
    subtitle = "Visual hop chains (e.g. 100 -> 102 -> 105) & broken chain diagnostics",
    trailing = {
      Icon(
        imageVector = Icons.Filled.AccountTree,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
  ) {
    if (matrices.isEmpty()) {
      EmptyStatePanel(
        icon = Icons.Filled.AccountTree,
        title = "No Delta Graphs Loaded",
        message = "Stage a build or pull a regional manifest to inspect multi-stage upgrade paths and Full ROM (*) fallbacks.",
      )
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        matrices.forEach { matrix ->
          val hasDeltaHops = matrix.hops.any { it.packageType == PackageType.INCREMENTAL }
          val missingFullFallback = hasDeltaHops && matrix.fullFallbackTargets.isEmpty()
          val accent =
            when {
              matrix.hasBrokenChains -> StatusCoral
              missingFullFallback -> StatusAmber
              else -> StatusEmerald
            }
          val statusLabel =
            when {
              matrix.hasBrokenChains -> "BROKEN CHAIN"
              missingFullFallback -> "FALLBACK MISSING"
              else -> "GRAPH HEALTHY"
            }
          LiquidGlassSurface(
            shape = ForgeShapeTokens.Medium,
            cornerRadius = ForgeCornerRadius.Medium,
            glowColor = accent,
            accentHighlighted = true,
            contentPadding = 12.dp,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = "${matrix.device.uppercase()} • ${matrix.region.uppercase()}",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  modifier = Modifier.align(Alignment.CenterVertically),
                )
                StatusBadge(
                  text = statusLabel,
                  color = accent,
                )
              }
              if (missingFullFallback) {
                Text(
                  text = "No Full ROM (*) fallback is staged for this device/region. Devices outside delta bases will have no safe recovery path.",
                  style = MaterialTheme.typography.bodySmall,
                  color = StatusAmber,
                )
                if (onAddFullRomFallback != null) {
                  ForgeOutlinedButton(
                    onClick = { onAddFullRomFallback(matrix.device, matrix.region) },
                    glowColor = StatusAmber,
                    modifier = Modifier.fillMaxWidth().testTag("add_full_rom_fallback_${matrix.device}_${matrix.region}"),
                  ) {
                    Text(
                      text = "Add Full ROM (*) Fallback",
                      color = StatusAmber,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                matrix.orderedChainStrings.forEach { chain ->
                  LiquidGlassSurface(
                    shape = ForgeShapeTokens.ExtraSmall,
                    cornerRadius = ForgeCornerRadius.ExtraSmall,
                    glowColor = MaterialTheme.colorScheme.primary,
                    contentPadding = 8.dp,
                  ) {
                    Text(
                      text = chain,
                      style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                    )
                  }
                }
                if (matrix.fullFallbackTargets.isNotEmpty()) {
                  StatusBadge(
                    text = "FULL * -> ${matrix.fullFallbackTargets.joinToString()}",
                    color = MaterialTheme.colorScheme.secondary,
                  )
                }
              }

              matrix.hops.forEach { hop ->
                val hopColor =
                  when {
                    hop.halted || !hop.isChainHealthy -> StatusCoral
                    else -> StatusEmerald
                  }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector =
                      if (hop.isChainHealthy && !hop.halted) Icons.Filled.CheckCircle
                      else if (hop.halted) Icons.Filled.Error
                      else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = hopColor,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text =
                      "${hop.fromBuild} -> ${hop.toBuild} (${hop.packageType.badgeLabel}, ${hop.slabLabel})" +
                        (if (hop.mandatoryUpdate) " [MANDATORY]" else ""),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = hopColor,
                    modifier = Modifier.weight(1f),
                  )
                }
                if (hop.issueNote != null) {
                  Text(
                    text = "   ⚠ ${hop.issueNote}",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusCoral,
                  )
                }
              }

              if (matrix.brokenReasons.isNotEmpty()) {
                matrix.brokenReasons.forEach { reason ->
                  Text(
                    text = "• $reason",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusCoral,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
