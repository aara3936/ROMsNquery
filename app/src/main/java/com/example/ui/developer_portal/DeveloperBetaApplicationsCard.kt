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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Input
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BetaApplication
import com.example.data.model.BetaApplicationStatus
import com.example.ui.components.ChannelBadge
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeIconButton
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
import com.example.ui.theme.SystemFontCaption

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DeveloperBetaApplicationsCard(
  applications: List<BetaApplication>,
  applicationsFilePath: String,
  isSyncingApplications: Boolean,
  onReviewApplication: (String, BetaApplicationStatus, String) -> Unit,
  onImportApplicationRequest: (String) -> Boolean,
  onSyncApplications: (Boolean) -> Unit,
) {
  var statusFilter by remember { mutableStateOf<BetaApplicationStatus?>(null) }
  var showImportDialog by remember { mutableStateOf(false) }
  var declineTarget by remember { mutableStateOf<BetaApplication?>(null) }

  if (showImportDialog) {
    ImportApplicantCodeDialog(
      onDismiss = { showImportDialog = false },
      onImport = { raw ->
        if (onImportApplicationRequest(raw)) {
          showImportDialog = false
        }
      },
    )
  }

  declineTarget?.let { target ->
    DeclineApplicantNoteDialog(
      application = target,
      onDismiss = { declineTarget = null },
      onConfirmDecline = { note ->
        onReviewApplication(target.applicationId, BetaApplicationStatus.DECLINED, note)
        declineTarget = null
      },
    )
  }

  val pendingCount = applications.count { it.status == BetaApplicationStatus.PENDING }
  val approvedCount = applications.count { it.status == BetaApplicationStatus.APPROVED }
  val declinedCount = applications.count { it.status == BetaApplicationStatus.DECLINED }

  val filteredApps =
    remember(applications, statusFilter) {
      if (statusFilter == null) applications else applications.filter { it.status == statusFilter }
    }

  SectionCard(
    title = "Beta & CB Tester Applications (${applications.size})",
    subtitle = "Approve or decline who gets Beta or CB updates. Approved people unlock the download.",
    badges = {
      if (pendingCount > 0) StatusBadge("$pendingCount Pending", StatusAmber)
      if (approvedCount > 0) StatusBadge("$approvedCount Approved", StatusEmerald)
    },
    trailing = {
      Icon(Icons.Filled.GroupAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    },
  ) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ForgeOutlinedButton(
        onClick = { showImportDialog = true },
        modifier = Modifier.testTag("dev_import_beta_request_button"),
      ) {
        Icon(Icons.AutoMirrored.Filled.Input, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Paste Request Code")
      }
      ForgeOutlinedButton(
        onClick = { onSyncApplications(false) },
        enabled = !isSyncingApplications,
        modifier = Modifier.testTag("dev_pull_applications_button"),
      ) {
        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Pull Online")
      }
      ForgeButton(
        onClick = { onSyncApplications(true) },
        enabled = !isSyncingApplications,
        modifier = Modifier.testTag("dev_push_applications_button"),
      ) {
        Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Save Approvals Online")
      }
    }

    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = "Online file: $applicationsFilePath (direct push to branch main)",
      style = SystemFontCaption.copy(fontFamily = MonoFontFamily),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(10.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ForgeFilterChip(
        selected = statusFilter == null,
        onClick = { statusFilter = null },
        label = { Text("All (${applications.size})") },
      )
      ForgeFilterChip(
        selected = statusFilter == BetaApplicationStatus.PENDING,
        onClick = { statusFilter = BetaApplicationStatus.PENDING },
        label = { Text("Pending ($pendingCount)") },
        glowColor = StatusAmber,
      )
      ForgeFilterChip(
        selected = statusFilter == BetaApplicationStatus.APPROVED,
        onClick = { statusFilter = BetaApplicationStatus.APPROVED },
        label = { Text("Approved ($approvedCount)") },
        glowColor = StatusEmerald,
      )
      ForgeFilterChip(
        selected = statusFilter == BetaApplicationStatus.DECLINED,
        onClick = { statusFilter = BetaApplicationStatus.DECLINED },
        label = { Text("Declined ($declinedCount)") },
        glowColor = StatusCoral,
      )
    }

    Spacer(modifier = Modifier.height(10.dp))
    if (filteredApps.isEmpty()) {
      Text(
        text =
          if (applications.isEmpty()) {
            "No Beta or CB applications yet. When a user fills out the form in User Mode or you paste their request code here, you can choose who to approve."
          } else {
            "No applications match this status filter."
          },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        filteredApps.forEach { app ->
          val statusColor =
            when (app.status) {
              BetaApplicationStatus.APPROVED -> StatusEmerald
              BetaApplicationStatus.PENDING -> StatusAmber
              BetaApplicationStatus.DECLINED -> StatusCoral
            }
          Surface(
            shape = ForgeShapeTokens.Small,
            color = statusColor.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.34f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                  Text(
                    text = app.applicantName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = app.applicantEmail,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  ChannelBadge(channel = app.track)
                  StatusBadge(text = app.status.label, color = statusColor)
                }
              }

              Text(
                text =
                  buildString {
                    append("Phone: ${app.device.ifBlank { "any" }} (${app.region.ifBlank { "all" }.uppercase()})")
                    if (app.currentBuild.isNotBlank()) append(" • Build ${app.currentBuild}")
                    if (app.submittedAt.isNotBlank()) append(" • ${app.submittedAt.take(10)}")
                  },
                style = SystemFontCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )

              if (app.note.isNotBlank()) {
                Text(
                  text = "\"${app.note}\"",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
              if (app.reviewNote.isNotBlank()) {
                Text(
                  text = "Developer note: ${app.reviewNote}",
                  style = SystemFontCaption,
                  color = statusColor,
                )
              }

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                if (app.status != BetaApplicationStatus.APPROVED) {
                  ForgeButton(
                    onClick = { onReviewApplication(app.applicationId, BetaApplicationStatus.APPROVED, "") },
                    glowColor = StatusEmerald,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("dev_approve_app_${app.applicationId}"),
                  ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Approve")
                  }
                }
                if (app.status != BetaApplicationStatus.DECLINED) {
                  ForgeOutlinedButton(
                    onClick = { declineTarget = app },
                    glowColor = StatusCoral,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("dev_decline_app_${app.applicationId}"),
                  ) {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Decline")
                  }
                }
                if (app.status != BetaApplicationStatus.PENDING) {
                  ForgeOutlinedButton(
                    onClick = { onReviewApplication(app.applicationId, BetaApplicationStatus.PENDING, "") },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                  ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Set Pending")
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

@Composable
private fun ImportApplicantCodeDialog(
  onDismiss: () -> Unit,
  onImport: (String) -> Unit,
) {
  var rawText by remember { mutableStateOf("") }
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    LiquidGlassSurface(
      shape = ForgeShapeTokens.Large,
      cornerRadius = ForgeCornerRadius.Large,
      glowColor = MaterialTheme.colorScheme.primary,
      accentHighlighted = true,
      isModalBackdrop = true,
      contentPadding = 20.dp,
      modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 500.dp).heightIn(max = 560.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Paste Applicant Request Code",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          )
          ForgeIconButton(onClick = onDismiss) {
            Icon(Icons.Filled.Close, contentDescription = "Close dialog")
          }
        }
        Text(
          text = "Paste the JSON code copied from a user's Pending screen so you can approve or decline them and push to GitHub.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ForgeTextField(
          value = rawText,
          onValueChange = { rawText = it },
          label = { Text("Request JSON") },
          minLines = 4,
          maxLines = 8,
          textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
          modifier = Modifier.fillMaxWidth().testTag("import_beta_request_input"),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          ForgeOutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
            Text("Cancel")
          }
          ForgeButton(
            onClick = { onImport(rawText) },
            enabled = rawText.isNotBlank(),
            modifier = Modifier.weight(1f).testTag("import_beta_request_confirm"),
          ) {
            Text("Add Applicant")
          }
        }
      }
    }
  }
}

@Composable
private fun DeclineApplicantNoteDialog(
  application: BetaApplication,
  onDismiss: () -> Unit,
  onConfirmDecline: (String) -> Unit,
) {
  var note by remember { mutableStateOf("") }
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    LiquidGlassSurface(
      shape = ForgeShapeTokens.Large,
      cornerRadius = ForgeCornerRadius.Large,
      glowColor = StatusCoral,
      accentHighlighted = true,
      isModalBackdrop = true,
      contentPadding = 20.dp,
      modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 460.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text = "Decline ${application.applicantName}?",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
        Text(
          text = "They will remain unable to download ${application.track.label} builds and will be advised to use Stable updates.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ForgeTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text("Optional Note for Applicant") },
          placeholder = { Text("e.g., First wave is full, try next build") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          ForgeOutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
            Text("Cancel")
          }
          ForgeButton(
            onClick = { onConfirmDecline(note) },
            glowColor = StatusCoral,
            modifier = Modifier.weight(1f),
          ) {
            Text("Decline")
          }
        }
      }
    }
  }
}
