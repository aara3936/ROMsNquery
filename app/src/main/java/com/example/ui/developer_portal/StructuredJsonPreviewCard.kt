package com.example.ui.developer_portal

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.data.json.OtaJsonCodec
import com.example.data.json.OtaJsonSchemaValidator
import com.example.data.model.OtaRelease
import com.example.domain.ReleaseInspectorEngine
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

private enum class JsonPreviewMode(val label: String) {
  STRUCTURED("Structured View"),
  WIRE("Wire JSON"),
}

/**
 * Clean Phase 2 readable JSON inspector allowing the upgrade team to inspect either
 * grouped NextOS structured preview JSON or exact validated wire JSON.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StructuredJsonPreviewCard(
  releases: List<OtaRelease>,
  onMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val clipboard = LocalClipboardManager.current
  var mode by remember { mutableStateOf(JsonPreviewMode.STRUCTURED) }
  var selectedIndex by remember(releases.size) { mutableIntStateOf(0) }

  SectionCard(
    title = "Structured JSON Inspector",
    subtitle = "Inspect clean grouped release JSON or exact validated wire manifest output",
    trailing = {
      Icon(Icons.Filled.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    },
    modifier = modifier.testTag("structured_json_preview_card"),
  ) {
    if (releases.isEmpty()) {
      Text(
        text = "Load or stage a release to inspect formatted JSON and schema status.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      return@SectionCard
    }

    val safeIndex = selectedIndex.coerceIn(0, releases.lastIndex)
    val selectedRelease = releases[safeIndex]

    val wireJson = remember(releases) { OtaJsonCodec.serializeReleases(releases) }
    val schemaValidation = remember(wireJson) { OtaJsonSchemaValidator.validateManifest(wireJson) }
    val displayJson =
      remember(mode, selectedRelease, wireJson) {
        when (mode) {
          JsonPreviewMode.STRUCTURED -> ReleaseInspectorEngine.formatStructuredReleaseJson(selectedRelease)
          JsonPreviewMode.WIRE -> wireJson
        }
      }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      JsonPreviewMode.entries.forEach { m ->
        ForgeFilterChip(
          selected = mode == m,
          onClick = { mode = m },
          label = { Text(m.label) },
        )
      }
      StatusBadge(
        text = if (schemaValidation.isValid) "Schema Valid" else "${schemaValidation.errors.size} Schema Issue(s)",
        color = if (schemaValidation.isValid) StatusEmerald else StatusCoral,
      )
    }

    if (mode == JsonPreviewMode.STRUCTURED && releases.size > 1) {
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        releases.take(12).forEachIndexed { idx, rel ->
          ForgeFilterChip(
            selected = idx == safeIndex,
            onClick = { selectedIndex = idx },
            label = { Text("${rel.device}/${rel.region.uppercase()} (${rel.toIncremental})", maxLines = 1) },
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    Surface(
      shape = ForgeShapeTokens.Small,
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Box(
        modifier =
          Modifier
            .heightIn(max = 260.dp)
            .verticalScroll(rememberScrollState())
            .horizontalScroll(rememberScrollState())
            .padding(12.dp),
      ) {
        SelectionContainer {
          Text(
            text = displayJson,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }

    if (!schemaValidation.isValid) {
      Spacer(modifier = Modifier.height(8.dp))
      schemaValidation.errors.take(3).forEach { err ->
        Text(
          text = "• $err",
          style = MaterialTheme.typography.bodySmall,
          color = StatusCoral,
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    ForgeOutlinedButton(
      onClick = {
        clipboard.setText(AnnotatedString(displayJson))
        onMessage("${mode.label} copied to clipboard.")
      },
      contentPadding = PaddingValues(horizontal = 12.dp),
      modifier = Modifier.fillMaxWidth().testTag("json_preview_copy_button"),
    ) {
      Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text("Copy ${mode.label}", maxLines = 1)
    }
  }
}
