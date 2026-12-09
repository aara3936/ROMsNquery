package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.OtaForgeUiState
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

@Composable
fun AdminConnectionTab(
  uiState: OtaForgeUiState,
  onUpdateConfig: (String, String, String, String) -> Unit,
  onTokenChange: (String) -> Unit,
  onToggleShowToken: () -> Unit,
  onSaveToken: () -> Unit,
  onClearToken: () -> Unit,
  onTestConnection: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val config = uiState.gitHubConfig
  val admin = uiState.admin

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item {
      Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
        SectionCard(
          title = "GitHub Repository Backend",
          subtitle = "Source of truth for multi-device, multi-region OTA JSON feeds",
          trailing = {
            StatusBadge(
              text = if (config.isValidRepoConfig()) "Configured" else "Incomplete",
              color = if (config.isValidRepoConfig()) StatusEmerald else StatusAmber,
            )
          },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = config.owner,
              onValueChange = { onUpdateConfig(it, config.repo, config.branch, config.dataRoot) },
              label = { Text("GitHub Owner") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("admin_owner_input"),
            )
            OutlinedTextField(
              value = config.repo,
              onValueChange = { onUpdateConfig(config.owner, it, config.branch, config.dataRoot) },
              label = { Text("Repository Name") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("admin_repo_input"),
            )
          }

          Spacer(modifier = Modifier.height(8.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = config.branch,
              onValueChange = { onUpdateConfig(config.owner, config.repo, it, config.dataRoot) },
              label = { Text("Branch (default: main)") },
              singleLine = true,
              modifier = Modifier.weight(0.9f).testTag("admin_branch_input"),
            )
            OutlinedTextField(
              value = config.dataRoot,
              onValueChange = { onUpdateConfig(config.owner, config.repo, config.branch, it) },
              label = { Text("Data Root Folder") },
              singleLine = true,
              modifier = Modifier.weight(1.1f).testTag("admin_folder_input"),
            )
          }

          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ota-data", "releases").forEach { folder ->
              FilterChip(
                selected = config.dataRoot.equals(folder, ignoreCase = true),
                onClick = { onUpdateConfig(config.owner, config.repo, config.branch, folder) },
                label = { Text(folder, style = MaterialTheme.typography.labelMedium) },
              )
            }
          }
        }
      }
    }

    item {
      Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
        SectionCard(
          title = "Fine-Grained GitHub PAT",
          subtitle = "Encrypted at rest on-device via Android Keystore (AES-GCM)",
          trailing = {
            StatusBadge(
              text = if (admin.hasSavedToken) "Token Saved" else "No Token",
              color = if (admin.hasSavedToken) StatusEmerald else StatusAmber,
            )
          },
        ) {
          OutlinedTextField(
            value = admin.tokenInput,
            onValueChange = onTokenChange,
            label = { Text("Personal Access Token (github_pat_...)") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
            visualTransformation =
              if (admin.showToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              IconButton(
                onClick = onToggleShowToken,
                modifier = Modifier.size(48.dp).testTag("toggle_token_visibility"),
              ) {
                Icon(
                  imageVector =
                    if (admin.showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                  contentDescription = if (admin.showToken) "Hide token" else "Show token",
                )
              }
            },
            modifier = Modifier.fillMaxWidth().testTag("admin_token_input"),
          )

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = onSaveToken,
              modifier = Modifier.weight(1f).height(48.dp).testTag("save_token_button"),
            ) {
              Icon(Icons.Filled.Save, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Save Token")
            }
            OutlinedButton(
              onClick = onClearToken,
              modifier = Modifier.weight(1f).height(48.dp).testTag("clear_token_button"),
            ) {
              Icon(Icons.Filled.DeleteForever, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Clear Token")
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          OutlinedButton(
            onClick = onTestConnection,
            enabled = !admin.isTestingConnection,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("test_connection_button"),
          ) {
            if (admin.isTestingConnection) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Testing GitHub API...")
            } else {
              Icon(Icons.Filled.NetworkCheck, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Test Repository Connection")
            }
          }

          if (admin.connectionStatus != null) {
            Spacer(modifier = Modifier.height(10.dp))
            val status = admin.connectionStatus
            val color = if (status.ok) StatusEmerald else StatusCoral
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = color.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = if (status.ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                  contentDescription = null,
                  tint = color,
                )
                Column {
                  Text(
                    text = status.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  if (status.fullName.isNotBlank()) {
                    Text(
                      text = "Repo: ${status.fullName} • Default branch: ${status.defaultBranch}",
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text =
              "Required Fine-Grained PAT scope: Repository access -> Only select repositories -> Permissions -> Contents: Read and write.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
