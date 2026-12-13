package com.example.ui.developer_portal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.TraceStep
import com.example.domain.UpdateResolution
import com.example.ui.InspectorSimulatorState
import com.example.ui.components.StatusBadge
import com.example.ui.components.TraceStepRow
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusSlate
import com.example.ui.theme.TABULAR_NUMBERS
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperSimulatorContent(
  sim: InspectorSimulatorState,
  stagedCount: Int,
  onUpdateInspector: ((InspectorSimulatorState) -> InspectorSimulatorState) -> Unit,
  onRunSimulator: () -> Unit,
  currentUtcIso: (Long) -> String,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = sim.device,
        onValueChange = { v -> onUpdateInspector { it.copy(device = v) } },
        label = { Text("Device") },
        singleLine = true,
        modifier = Modifier.weight(1f).testTag("sim_device_input"),
      )
      OutlinedTextField(
        value = sim.region,
        onValueChange = { v -> onUpdateInspector { it.copy(region = v) } },
        label = { Text("Region") },
        singleLine = true,
        modifier = Modifier.weight(0.75f).testTag("sim_region_input"),
      )
      OutlinedTextField(
        value = sim.currentIncremental,
        onValueChange = { v -> onUpdateInspector { it.copy(currentIncremental = v) } },
        label = { Text("Build ID") },
        singleLine = true,
        modifier = Modifier.weight(0.85f).testTag("sim_incremental_input"),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = sim.currentOsVersion,
        onValueChange = { v -> onUpdateInspector { it.copy(currentOsVersion = v) } },
        label = { Text("Android OS") },
        singleLine = true,
        modifier = Modifier.weight(0.7f).testTag("sim_os_input"),
      )
      OutlinedTextField(
        value = sim.carrierSku,
        onValueChange = { v -> onUpdateInspector { it.copy(carrierSku = v) } },
        label = { Text("Carrier SKU") },
        singleLine = true,
        modifier = Modifier.weight(1f).testTag("sim_carrier_input"),
      )
      OutlinedTextField(
        value = sim.hardwareRevision,
        onValueChange = { v -> onUpdateInspector { it.copy(hardwareRevision = v) } },
        label = { Text("HW Rev") },
        singleLine = true,
        modifier = Modifier.weight(0.8f).testTag("sim_hw_input"),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = sim.nvId,
        onValueChange = { v -> onUpdateInspector { it.copy(nvId = v) } },
        label = { Text("NV ID") },
        singleLine = true,
        modifier = Modifier.weight(1f),
      )
      OutlinedTextField(
        value = sim.batteryPercent.toString(),
        onValueChange = { v ->
          val parsed = v.toIntOrNull()?.coerceIn(0, 100) ?: 0
          onUpdateInspector { it.copy(batteryPercent = parsed) }
        },
        label = { Text("Battery %") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.weight(0.7f).testTag("sim_battery_input"),
      )
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      FilterChip(
        selected = sim.isBootloaderLocked,
        onClick = { onUpdateInspector { it.copy(isBootloaderLocked = !it.isBootloaderLocked) } },
        label = { Text(if (sim.isBootloaderLocked) "Bootloader: Locked" else "Bootloader: Unlocked") },
      )
      FilterChip(
        selected = sim.isWifiConnected,
        onClick = { onUpdateInspector { it.copy(isWifiConnected = !it.isWifiConnected) } },
        label = { Text(if (sim.isWifiConnected) "Network: Wi-Fi" else "Network: Cellular") },
      )
    }

    Text(
      text = "Simulated Rollout Bucket: ${sim.bucket}",
      style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
    )
    Slider(
      value = sim.bucket.toFloat(),
      onValueChange = { v -> onUpdateInspector { it.copy(bucket = v.roundToInt()) } },
      valueRange = 0f..99f,
      modifier = Modifier.testTag("sim_bucket_slider"),
    )

    OutlinedTextField(
      value = sim.simulatedTimeIso,
      onValueChange = { v -> onUpdateInspector { it.copy(simulatedTimeIso = v) } },
      label = { Text("Simulated Time (UTC ISO-8601)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton(
        shape = RoundedCornerShape(10.dp),
        onClick = { onUpdateInspector { it.copy(simulatedTimeIso = currentUtcIso(0L)) } },
      ) { Text("Now") }
      OutlinedButton(
        shape = RoundedCornerShape(10.dp),
        onClick = { onUpdateInspector { it.copy(simulatedTimeIso = currentUtcIso(24L)) } },
      ) { Text("+24h") }
      OutlinedButton(
        shape = RoundedCornerShape(10.dp),
        onClick = { onUpdateInspector { it.copy(simulatedTimeIso = currentUtcIso(168L)) } },
      ) { Text("+7d") }
    }

    Button(
      onClick = onRunSimulator,
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_simulator_button"),
    ) {
      Icon(Icons.Filled.PlayArrow, contentDescription = null)
      Spacer(modifier = Modifier.width(6.dp))
      Text("Run OEM Query Simulation ($stagedCount Staged)", maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

    if (sim.result != null) {
      SimulatorOutcomeBox(sim.result)
    }
  }
}

private data class SimulatorOutcomeDisplay(
  val label: String,
  val color: Color,
  val summary: String,
  val trace: List<TraceStep>,
)

@Composable
private fun SimulatorOutcomeBox(resolution: UpdateResolution) {
  val outcome =
    when (resolution) {
      is UpdateResolution.UpdateAvailable ->
        SimulatorOutcomeDisplay(
          label = "MATCH: ${resolution.primaryRelease.toIncremental}",
          color = StatusEmerald,
          summary = resolution.matchReason,
          trace = resolution.trace,
        )
      is UpdateResolution.ScheduledComingSoon ->
        SimulatorOutcomeDisplay(
          label = "SCHEDULED",
          color = StatusAmber,
          summary = resolution.reasonSummary,
          trace = resolution.trace,
        )
      is UpdateResolution.StagedNotInSlab ->
        SimulatorOutcomeDisplay(
          label = "HELD IN SLAB",
          color = StatusAmber,
          summary = resolution.reasonSummary,
          trace = resolution.trace,
        )
      is UpdateResolution.BuildHalted ->
        SimulatorOutcomeDisplay(
          label = resolution.statusLabel,
          color = StatusCoral,
          summary = resolution.reasonSummary,
          trace = resolution.trace,
        )
      is UpdateResolution.UpToDate ->
        SimulatorOutcomeDisplay(
          label = "UP TO DATE",
          color = StatusEmerald,
          summary = "Already on ${resolution.currentIncremental}.",
          trace = resolution.trace,
        )
      is UpdateResolution.NoUpdateAvailable ->
        SimulatorOutcomeDisplay(
          label = "NO MATCH",
          color = StatusSlate,
          summary = resolution.reason,
          trace = resolution.trace,
        )
    }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = outcome.color.copy(alpha = 0.1f),
    border = BorderStroke(1.dp, outcome.color.copy(alpha = 0.4f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      StatusBadge(text = outcome.label, color = outcome.color)
      Text(text = outcome.summary, style = MaterialTheme.typography.bodySmall)
      outcome.trace.forEach { step -> TraceStepRow(step) }
    }
  }
}
