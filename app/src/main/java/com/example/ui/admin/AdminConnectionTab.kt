package com.example.ui.admin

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.OtaForgeUiState
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeIconButton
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

@Composable
fun AdminConnectionTab(
  uiState: OtaForgeUiState,
  onUpdateConfig: (String, String, String, String) -> Unit = { _, _, _, _ -> },
  onTokenChange: (String) -> Unit = {},
  onToggleShowToken: () -> Unit = {},
  onSaveToken: () -> Unit = {},
  onClearToken: () -> Unit = {},
  onTestConnection: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val config = uiState.gitHubConfig
  val admin = uiState.admin
  val connection = admin.connectionStatus

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item(key = "admin_connection_repo") {
      Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "GitHub Repository & Token",
          subtitle = "${config.owner}/${config.repo} • branch ${config.branch}",
          trailing = {
            StatusBadge(
              text = if (admin.hasSavedToken) "Token Saved" else "Read-Only",
              color = if (admin.hasSavedToken) StatusEmerald else StatusAmber,
            )
          },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeTextField(
              value = config.owner,
              onValueChange = { owner: String ->
                onUpdateConfig(owner, config.repo, config.branch, config.dataRoot)
              },
              label = { Text("GitHub Owner") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.weight(1f).testTag("legacy_admin_owner_input"),
            )
            ForgeTextField(
              value = config.repo,
              onValueChange = { repo: String ->
                onUpdateConfig(config.owner, repo, config.branch, config.dataRoot)
              },
              label = { Text("Repository") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.weight(1f).testTag("legacy_admin_repo_input"),
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeTextField(
              value = config.branch,
              onValueChange = { branch: String ->
                onUpdateConfig(config.owner, config.repo, branch, config.dataRoot)
              },
              label = { Text("Branch") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.weight(1f).testTag("legacy_admin_branch_input"),
            )
            ForgeTextField(
              value = config.dataRoot,
              onValueChange = { root: String ->
                onUpdateConfig(config.owner, config.repo, config.branch, root)
              },
              label = { Text("Data Root") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              modifier = Modifier.weight(1f).testTag("legacy_admin_dataroot_input"),
            )
          }

          Spacer(modifier = Modifier.height(12.dp))

          ForgeTextField(
            value = admin.tokenInput,
            onValueChange = onTokenChange,
            label = { Text("Personal Access Token (Keystore-encrypted)") },
            singleLine = true,
            visualTransformation =
              if (admin.showToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              ForgeIconButton(onClick = onToggleShowToken) {
                Icon(
                  imageVector =
                    if (admin.showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                  contentDescription = if (admin.showToken) "Hide token" else "Show token",
                )
              }
            },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
            modifier = Modifier.fillMaxWidth().testTag("legacy_admin_token_input"),
          )

          Spacer(modifier = Modifier.height(12.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeButton(
              onClick = onSaveToken,
              enabled = admin.tokenInput.isNotBlank(),
              modifier = Modifier.weight(1f).testTag("legacy_admin_save_token_button"),
            ) {
              Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Save Token")
            }
            ForgeOutlinedButton(
              onClick = onTestConnection,
              enabled = !admin.isTestingConnection,
              modifier = Modifier.weight(1f).testTag("legacy_admin_test_connection_button"),
            ) {
              if (admin.isTestingConnection) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              } else {
                Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
              }
              Spacer(modifier = Modifier.width(6.dp))
              Text("Test Link")
            }
            if (admin.hasSavedToken) {
              ForgeOutlinedButton(
                onClick = onClearToken,
                glowColor = StatusCoral,
                modifier = Modifier.testTag("legacy_admin_clear_token_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.DeleteOutline,
                  contentDescription = "Clear token",
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }

          if (connection != null) {
            Spacer(modifier = Modifier.height(12.dp))
            val statusColor = if (connection.ok) StatusEmerald else StatusCoral
            LiquidGlassSurface(
              shape = ForgeShapeTokens.Small,
              cornerRadius = ForgeCornerRadius.Small,
              glowColor = statusColor,
              contentPadding = 12.dp,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = if (connection.ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = connection.message.ifBlank {
                      if (connection.ok) "Connected to ${connection.fullName}" else "Connection failed"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  KeyValueChip(
                    label = "Push Access",
                    value = if (connection.canPush) "Write" else "Read-Only",
                    modifier = Modifier.weight(1f),
                  )
                  KeyValueChip(
                    label = "Rate Limit",
                    value = connection.rateLimitRemaining?.toString() ?: "Unknown",
                    modifier = Modifier.weight(1f),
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
