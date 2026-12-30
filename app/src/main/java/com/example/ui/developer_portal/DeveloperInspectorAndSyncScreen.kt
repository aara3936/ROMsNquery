package com.example.ui.developer_portal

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.OtaRelease
import com.example.ui.OtaForgeUiState
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeTextField
import com.example.ui.components.KeyValueChip
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperInspectorAndSyncScreen(
  uiState: OtaForgeUiState,
  onEditableJsonChange: (String) -> Unit = {},
  onCommitMessageChange: (String) -> Unit = {},
  onPullManifest: () -> Unit = {},
  onPushManifest: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val admin = uiState.admin
  val releases: List<OtaRelease> = uiState.releases
  val originalReleases: List<OtaRelease> = uiState.originalReleases
  val isDirty = uiState.editableJson.trim() != uiState.originalJson.trim()

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item(key = "inspector_sync_header") {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Manifest Inspector & GitHub Sync",
          subtitle = uiState.path.ifBlank { "No manifest path selected" },
          trailing = {
            StatusBadge(
              text = when {
                uiState.hasShaConflict -> "SHA Conflict"
                uiState.jsonParseError != null -> "JSON Error"
                isDirty -> "Unsaved Diff"
                else -> "Clean"
              },
              color = when {
                uiState.hasShaConflict || uiState.jsonParseError != null -> StatusCoral
                isDirty -> StatusAmber
                else -> StatusEmerald
              },
            )
          },
        ) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            KeyValueChip(label = "Releases", value = releases.size.toString())
            KeyValueChip(label = "Baseline", value = originalReleases.size.toString())
            KeyValueChip(
              label = "Remote SHA",
              value = uiState.remoteSha?.take(8) ?: "None",
            )
          }

          if (!uiState.lastSyncStatus.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = uiState.lastSyncStatus,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          if (uiState.hasShaConflict || !uiState.jsonParseError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            LiquidGlassSurface(
              shape = ForgeShapeTokens.Small,
              cornerRadius = ForgeCornerRadius.Small,
              glowColor = StatusCoral,
              contentPadding = 12.dp,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = StatusCoral, modifier = Modifier.size(18.dp))
                Text(
                  text = uiState.jsonParseError
                    ?: "Remote SHA changed on GitHub. Pull before pushing to avoid overwriting commits.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          ForgeTextField(
            value = uiState.editableJson,
            onValueChange = onEditableJsonChange,
            label = { Text("Manifest JSON") },
            minLines = 6,
            maxLines = 16,
            isError = uiState.jsonParseError != null,
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
            modifier = Modifier.fillMaxWidth().testTag("legacy_inspector_json_input"),
          )

          Spacer(modifier = Modifier.height(10.dp))

          ForgeTextField(
            value = uiState.commitMessage,
            onValueChange = onCommitMessageChange,
            label = { Text("Commit Message") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("legacy_inspector_commit_input"),
          )

          Spacer(modifier = Modifier.height(12.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeOutlinedButton(
              onClick = onPullManifest,
              enabled = !admin.isSyncingGitHub,
              modifier = Modifier.weight(1f).testTag("legacy_inspector_pull_button"),
            ) {
              Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Pull")
            }
            ForgeButton(
              onClick = onPushManifest,
              enabled = !admin.isSyncingGitHub && admin.hasSavedToken && uiState.jsonParseError == null,
              modifier = Modifier.weight(1f).testTag("legacy_inspector_push_button"),
            ) {
              Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Push")
            }
          }
        }
      }
    }
  }
}
