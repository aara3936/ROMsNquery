package com.example.ui.developer_portal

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.AdminUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperAuditHistoryContent(
  admin: AdminUiState,
  activeManifestPath: String?,
  onFetchCommits: (String?) -> Unit,
  onInspectCommit: (String, String) -> Unit,
  onClearInspectedSnapshot: () -> Unit,
  onStageRevertFromSnapshot: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    OutlinedButton(
      onClick = { onFetchCommits(activeManifestPath) },
      enabled = !admin.isFetchingCommits,
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier.fillMaxWidth().height(48.dp).testTag("fetch_commit_history_button"),
    ) {
      Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text =
          if (activeManifestPath != null) "Fetch Commits for $activeManifestPath"
          else "Fetch Recent Repository Commits",
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (admin.isFetchingCommits) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        Text("Loading GitHub commit history...", style = MaterialTheme.typography.bodySmall)
      }
    }

    if (admin.commitHistoryError != null) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = StatusCoral.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, StatusCoral.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = admin.commitHistoryError,
          style = MaterialTheme.typography.bodySmall,
          color = StatusCoral,
          modifier = Modifier.padding(10.dp),
        )
      }
    }

    if (admin.commitHistory.isEmpty() && !admin.isFetchingCommits && admin.commitHistoryError == null) {
      EmptyStatePanel(
        icon = Icons.Filled.History,
        title = "No Audit Log Loaded",
        message = "Fetch recent commits from GitHub to inspect past changes or revert a manifest snapshot.",
      )
    } else if (admin.commitHistory.isNotEmpty()) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        admin.commitHistory.forEach { commit ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  StatusBadge(commit.shortSha, MaterialTheme.colorScheme.primary)
                  Text(
                    text = commit.authorName,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.align(Alignment.CenterVertically),
                  )
                }
                Text(
                  text = commit.message.lines().firstOrNull().orEmpty(),
                  style = MaterialTheme.typography.bodySmall,
                )
                if (commit.dateIso.isNotBlank()) {
                  Text(
                    text = commit.dateIso,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              if (activeManifestPath != null) {
                OutlinedButton(
                  onClick = { onInspectCommit(activeManifestPath, commit.sha) },
                  enabled = !admin.isFetchingCommits,
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp),
                  modifier = Modifier.height(48.dp).testTag("inspect_commit_${commit.shortSha}"),
                ) {
                  Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Inspect", maxLines = 1)
                }
              }
            }
          }
        }
      }
    }

    if (admin.inspectedCommitJson != null && admin.inspectedCommitSha != null) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = StatusAmber.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Snapshot @ ${admin.inspectedCommitSha.take(7)} (${admin.inspectedCommitPath})",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = onClearInspectedSnapshot,
              modifier = Modifier.size(48.dp),
            ) {
              Icon(Icons.Filled.Close, contentDescription = "Close snapshot preview")
            }
          }
          Text(
            text = admin.inspectedCommitJson,
            style = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp, lineHeight = 15.sp),
          )
          Button(
            onClick = onStageRevertFromSnapshot,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("stage_revert_commit_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Stage Revert to ${admin.inspectedCommitSha.take(7)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }
  }
}
