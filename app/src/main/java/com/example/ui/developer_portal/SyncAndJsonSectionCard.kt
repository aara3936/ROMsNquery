package com.example.ui.developer_portal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.json.OtaJsonSchemaValidator
import com.example.ui.StagedManifest
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeTextField
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

/**
 * Dedicated Sync / JSON section card displaying staged manifest selection,
 * remote SHA conflict blocking, raw JSON editor, schema status, and commit actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SyncAndJsonSectionCard(
  stagedManifests: List<StagedManifest>,
  activeManifestPath: String?,
  hasSavedToken: Boolean,
  isSyncing: Boolean,
  onSelectActivePath: (String) -> Unit,
  onUpdateJson: (String, String) -> Unit,
  onUpdateCommitMessage: (String, String) -> Unit,
  onFormatJson: (String) -> Unit,
  onDiscardJson: (String) -> Unit,
  onRefreshSha: (String) -> Unit,
  onCommitManifest: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val activeManifest =
    activeManifestPath?.let { p -> stagedManifests.firstOrNull { it.path == p } }
      ?: stagedManifests.firstOrNull()

  SectionCard(
    title = "Manifest Sync & JSON",
    subtitle = "Releases drive this JSON; remote SHA is verified before every commit",
    trailing = {
      if (activeManifest != null) {
        val statusText =
          when {
            activeManifest.hasShaConflict -> "SHA CONFLICT"
            activeManifest.jsonParseError != null -> "SYNTAX ERROR"
            activeManifest.hasUnsavedChanges -> "UNSAVED"
            else -> "SYNCED"
          }
        val statusColor =
          when {
            activeManifest.hasShaConflict || activeManifest.jsonParseError != null -> StatusCoral
            activeManifest.hasUnsavedChanges -> StatusAmber
            else -> StatusEmerald
          }
        StatusBadge(text = statusText, color = statusColor)
      }
    },
    modifier = modifier.fillMaxWidth().testTag("sync_json_section_card"),
  ) {
    if (activeManifest == null) {
      Text(
        text = "No staged manifest yet. Pull a device/region manifest from Releases or Devices to inspect and edit its JSON here.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      return@SectionCard
    }

    val schema =
      activeManifest.schemaValidation ?: OtaJsonSchemaValidator.validateManifest(activeManifest.editableJson)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      if (stagedManifests.size > 1) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          stagedManifests.forEach { m ->
            ForgeFilterChip(
              selected = m.path == activeManifest.path,
              onClick = { onSelectActivePath(m.path) },
              label = {
                Text(
                  text = "${m.device}/${m.region}${if (m.hasShaConflict) " !" else ""}",
                  style = MaterialTheme.typography.labelMedium,
                )
              },
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = activeManifest.path,
          style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = "SHA: ${activeManifest.remoteSha?.take(7) ?: "new"}",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (activeManifest.hasShaConflict) {
        LiquidGlassSurface(
          shape = ForgeShapeTokens.Small,
          cornerRadius = ForgeCornerRadius.Small,
          glowColor = StatusCoral,
          accentHighlighted = true,
          contentPadding = 12.dp,
          modifier = Modifier.fillMaxWidth().testTag("sync_sha_conflict_banner"),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Icon(
              imageVector = Icons.Filled.Warning,
              contentDescription = "SHA conflict",
              tint = StatusCoral,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Commit blocked: remote file changed on GitHub. Tap Refresh SHA to pull and merge safely before committing.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }

      if (!activeManifest.lastSyncStatus.isNullOrBlank()) {
        Text(
          text = activeManifest.lastSyncStatus,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      ForgeTextField(
        value = activeManifest.commitMessage,
        onValueChange = { onUpdateCommitMessage(activeManifest.path, it) },
        label = { Text("Commit Message") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("sync_commit_message_input"),
      )

      ForgeTextField(
        value = activeManifest.editableJson,
        onValueChange = { onUpdateJson(activeManifest.path, it) },
        label = { Text("Manifest JSON (${activeManifest.releases.size} release(s))") },
        minLines = 6,
        maxLines = 14,
        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
        modifier = Modifier.fillMaxWidth().testTag("sync_editable_json_input"),
      )

      when {
        activeManifest.jsonParseError != null ->
          Text(
            text = "Parse error: ${activeManifest.jsonParseError}",
            style = MaterialTheme.typography.bodySmall,
            color = StatusCoral,
          )
        !schema.isValid ->
          Text(
            text = "Schema error: ${schema.errors.firstOrNull().orEmpty()}",
            style = MaterialTheme.typography.bodySmall,
            color = StatusCoral,
          )
        else ->
          Text(
            text = "Schema valid • ${activeManifest.releases.size} release(s) ready",
            style = MaterialTheme.typography.bodySmall,
            color = StatusEmerald,
          )
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ForgeOutlinedButton(
          onClick = { onRefreshSha(activeManifest.path) },
          enabled = !isSyncing,
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier = Modifier.testTag("sync_refresh_sha_button"),
        ) {
          Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Refresh SHA")
        }
        ForgeOutlinedButton(
          onClick = { onFormatJson(activeManifest.path) },
          enabled = !isSyncing,
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier = Modifier.testTag("sync_format_json_button"),
        ) {
          Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Format JSON")
        }
        ForgeOutlinedButton(
          onClick = { onDiscardJson(activeManifest.path) },
          enabled = !isSyncing && activeManifest.hasUnsavedChanges,
          glowColor = StatusAmber,
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier = Modifier.testTag("sync_discard_json_button"),
        ) {
          Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Discard")
        }
      }

      Spacer(modifier = Modifier.height(2.dp))
      ForgeButton(
        onClick = { onCommitManifest(activeManifest.path) },
        enabled = !isSyncing && hasSavedToken && activeManifest.jsonParseError == null && schema.isValid,
        modifier = Modifier.fillMaxWidth().testTag("sync_commit_manifest_button"),
      ) {
        Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(if (hasSavedToken) "Commit to GitHub" else "Save PAT to Commit")
      }
    }
  }
}
