package com.example.ui.developer_portal

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.RegionRegistryEntry
import com.example.ui.DeveloperSection
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeTextField
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.forgeTabTransition

private val slugRegex = Regex("""^[a-z0-9][a-z0-9_-]{1,31}$""")

/**
 * Clean 3-step onboarding wizard for starting from an empty registry or adding a new
 * device + region pair and jumping straight to release authoring.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceOnboardingWizardCard(
  existingDeviceCount: Int,
  existingRegionCount: Int,
  isSyncing: Boolean,
  onSaveDevice: (DeviceRegistryEntry) -> Unit,
  onSaveRegion: (RegionRegistryEntry) -> Unit,
  onSelectBuilderDevice: (String) -> Unit,
  onSelectBuilderRegion: (String) -> Unit,
  onPushRegistry: () -> Unit,
  onNavigateSection: (DeveloperSection) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  var step by remember { mutableIntStateOf(if (existingDeviceCount == 0) 0 else if (existingRegionCount == 0) 1 else 2) }

  var codename by remember { mutableStateOf("") }
  var displayName by remember { mutableStateOf("") }
  var soc by remember { mutableStateOf("") }
  var deviceError by remember { mutableStateOf<String?>(null) }

  var regionCode by remember { mutableStateOf("global") }
  var carrierTag by remember { mutableStateOf("Open Market") }
  var regionError by remember { mutableStateOf<String?>(null) }

  var createdDevice by remember { mutableStateOf<String?>(null) }
  var createdRegion by remember { mutableStateOf<String?>(null) }

  val progress = (step + 1) / 3f

  SectionCard(
    title = "Device Onboarding Wizard",
    subtitle = "Step ${step + 1} of 3 • Set up a clean target device, region, and first manifest",
    trailing = {
      ForgeIconButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("wizard_dismiss_button"),
      ) {
        Icon(Icons.Filled.Close, contentDescription = "Close Onboarding Wizard")
      }
    },
    modifier = modifier.testTag("device_onboarding_wizard_card"),
  ) {
    LinearProgressIndicator(
      progress = { progress },
      color = MaterialTheme.colorScheme.primary,
      trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
      modifier = Modifier.fillMaxWidth().height(6.dp).clip(ForgeShapeTokens.Small),
    )
    Spacer(modifier = Modifier.height(10.dp))

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      StatusBadge(
        text = "1. Device",
        color = if (step >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
      )
      StatusBadge(
        text = "2. Region",
        color = if (step >= 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
      )
      StatusBadge(
        text = "3. Ready",
        color = if (step >= 2) StatusEmerald else MaterialTheme.colorScheme.outline,
      )
    }

    Spacer(modifier = Modifier.height(12.dp))

    AnimatedContent(
      targetState = step,
      transitionSpec = { forgeTabTransition(reducedMotion) },
      label = "onboarding_wizard_step",
    ) { currentStep ->
      when (currentStep) {
        0 -> {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Filled.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
              Text(
                text = "Define your target device codename",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              ForgeTextField(
                value = codename,
                onValueChange = {
                  codename = it.trim().lowercase()
                  deviceError = null
                },
                label = { Text("Codename (e.g. device1)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                modifier = Modifier.weight(1f).testTag("wizard_device_codename_input"),
              )
              ForgeTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Display Name") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("wizard_device_name_input"),
              )
            }
            ForgeTextField(
              value = soc,
              onValueChange = { soc = it },
              label = { Text("SoC / Platform (optional)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("wizard_device_soc_input"),
            )
            deviceError?.let {
              Text(it, style = MaterialTheme.typography.bodySmall, color = StatusCoral)
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (existingDeviceCount > 0) {
                ForgeOutlinedButton(
                  onClick = { step = 1 },
                  modifier = Modifier.weight(0.8f),
                ) {
                  Text("Skip")
                }
              }
              ForgeButton(
                onClick = {
                  val normalized = codename.trim().lowercase()
                  if (!slugRegex.matches(normalized)) {
                    deviceError = "Use 2-32 lowercase letters, digits, '_' or '-' (e.g. next_phone1)."
                  } else {
                    onSaveDevice(
                      DeviceRegistryEntry(
                        codename = normalized,
                        displayName = displayName.trim().ifBlank { normalized.uppercase() },
                        soc = soc.trim().ifBlank { "Standard Android" },
                        partitionNotes = "A/B Virtual",
                        dynamicPartitions = true,
                        buildTags = "release-keys",
                        defaultFallbackToFull = true,
                      )
                    )
                    onSelectBuilderDevice(normalized)
                    createdDevice = normalized
                    step = 1
                  }
                },
                modifier = Modifier.weight(1f).testTag("wizard_save_device_next_button"),
              ) {
                Text("Save & Next")
                Spacer(modifier = Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
              }
            }
          }
        }

        1 -> {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Filled.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
              Text(
                text = "Add a release region / market",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              )
            }
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              listOf("global" to "Global Open", "eu" to "EEA / Europe", "in" to "India Open", "pk" to "Pakistan").forEach { (code, label) ->
                ForgeFilterChip(
                  selected = regionCode == code,
                  onClick = {
                    regionCode = code
                    carrierTag = label
                    regionError = null
                  },
                  label = { Text(code.uppercase()) },
                )
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              ForgeTextField(
                value = regionCode,
                onValueChange = {
                  regionCode = it.trim().lowercase()
                  regionError = null
                },
                label = { Text("Region Code") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                modifier = Modifier.weight(0.9f).testTag("wizard_region_code_input"),
              )
              ForgeTextField(
                value = carrierTag,
                onValueChange = { carrierTag = it },
                label = { Text("Carrier / Tag") },
                singleLine = true,
                modifier = Modifier.weight(1.1f).testTag("wizard_region_carrier_input"),
              )
            }
            regionError?.let {
              Text(it, style = MaterialTheme.typography.bodySmall, color = StatusCoral)
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ForgeOutlinedButton(
                onClick = { step = 0 },
                modifier = Modifier.weight(0.75f),
              ) {
                Text("Back")
              }
              ForgeButton(
                onClick = {
                  val normalized = regionCode.trim().lowercase()
                  if (!slugRegex.matches(normalized)) {
                    regionError = "Use 2-32 lowercase letters or digits (e.g. global, eu, pk)."
                  } else {
                    onSaveRegion(
                      RegionRegistryEntry(
                        code = normalized,
                        carrierTag = carrierTag.trim().ifBlank { normalized.uppercase() },
                        isActive = true,
                      )
                    )
                    onSelectBuilderRegion(normalized)
                    createdRegion = normalized
                    step = 2
                  }
                },
                modifier = Modifier.weight(1.25f).testTag("wizard_save_region_next_button"),
              ) {
                Text("Save Region & Finish")
                Spacer(modifier = Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
              }
            }
          }
        }

        else -> {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
              shape = ForgeShapeTokens.Medium,
              color = StatusEmerald.copy(alpha = 0.09f),
              border = BorderStroke(1.dp, StatusEmerald.copy(alpha = 0.34f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StatusEmerald, modifier = Modifier.size(20.dp))
                Column {
                  Text(
                    text = "Target setup is ready",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = StatusEmerald,
                  )
                  Text(
                    text = buildString {
                      append("$existingDeviceCount device(s) • $existingRegionCount region(s)")
                      if (createdDevice != null || createdRegion != null) {
                        append(" (last added: ${createdDevice ?: "—"} / ${createdRegion?.uppercase() ?: "—"})")
                      }
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ForgeOutlinedButton(
                onClick = onPushRegistry,
                enabled = !isSyncing,
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.weight(1f).testTag("wizard_push_registry_button"),
              ) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Push Registry", maxLines = 1)
              }
              ForgeButton(
                onClick = { onNavigateSection(DeveloperSection.AUTHORING) },
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.weight(1f).testTag("wizard_open_authoring_button"),
              ) {
                Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("New Release", maxLines = 1)
              }
            }
          }
        }
      }
    }
  }
}
