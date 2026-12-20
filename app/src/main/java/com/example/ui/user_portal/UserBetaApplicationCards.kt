package com.example.ui.user_portal

import android.content.Intent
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.json.OtaJsonCodec
import com.example.data.model.BetaApplication
import com.example.data.model.BetaApplicationStatus
import com.example.data.model.ReleaseChannel
import com.example.domain.TrackAvailability
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeSwitch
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
internal fun UserUpdateTrackCard(
  device: String,
  region: String,
  selectedChannel: ReleaseChannel?,
  trackAvailability: TrackAvailability,
  betaApplication: BetaApplication?,
  cbApplication: BetaApplication?,
  onSelectChannel: (ReleaseChannel?) -> Unit,
  onOpenApplicationForm: (ReleaseChannel) -> Unit,
) {
  SectionCard(
    title = "Update Track",
    subtitle = "Stable and Early Access stay ready. Beta and CB open only when an active test update is released for your phone.",
    trailing = {
      Icon(
        imageVector = Icons.Filled.Science,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
  ) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ForgeFilterChip(
        selected = selectedChannel == null,
        onClick = { onSelectChannel(null) },
        label = { Text("Any Safe") },
        modifier = Modifier.testTag("user_track_any"),
      )

      ForgeFilterChip(
        selected = selectedChannel == ReleaseChannel.STABLE,
        onClick = { onSelectChannel(ReleaseChannel.STABLE) },
        label = { Text("Stable") },
        modifier = Modifier.testTag("user_track_stable"),
      )

      ForgeFilterChip(
        selected = selectedChannel == ReleaseChannel.STAGED,
        onClick = { onSelectChannel(ReleaseChannel.STAGED) },
        label = { Text("Early Access") },
        modifier = Modifier.testTag("user_track_staged"),
      )

      val betaOpen = trackAvailability.betaOpen
      val betaChipText =
        when {
          !betaOpen -> "Beta (Closed)"
          betaApplication?.status == BetaApplicationStatus.APPROVED -> "Beta • Approved"
          betaApplication?.status == BetaApplicationStatus.PENDING -> "Beta • Pending"
          betaApplication?.status == BetaApplicationStatus.DECLINED -> "Beta • Declined"
          else -> "Beta • Open (Apply)"
        }
      ForgeFilterChip(
        selected = selectedChannel == ReleaseChannel.BETA,
        enabled = betaOpen,
        onClick = {
          onSelectChannel(ReleaseChannel.BETA)
          if (betaApplication == null) {
            onOpenApplicationForm(ReleaseChannel.BETA)
          }
        },
        leadingIcon = {
          Icon(
            imageVector =
              when {
                !betaOpen -> Icons.Filled.Lock
                betaApplication?.status == BetaApplicationStatus.APPROVED -> Icons.Filled.CheckCircle
                else -> Icons.Filled.PersonAdd
              },
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
        },
        label = { Text(betaChipText) },
        glowColor =
          if (betaApplication?.status == BetaApplicationStatus.APPROVED) StatusEmerald
          else MaterialTheme.colorScheme.secondary,
        modifier = Modifier.testTag("user_track_beta"),
      )

      val cbOpen = trackAvailability.cbOpen
      val cbChipText =
        when {
          !cbOpen -> "CB (Closed)"
          cbApplication?.status == BetaApplicationStatus.APPROVED -> "CB • Approved"
          cbApplication?.status == BetaApplicationStatus.PENDING -> "CB • Pending"
          cbApplication?.status == BetaApplicationStatus.DECLINED -> "CB • Declined"
          else -> "CB • Open (Apply)"
        }
      ForgeFilterChip(
        selected = selectedChannel == ReleaseChannel.CB,
        enabled = cbOpen,
        onClick = {
          onSelectChannel(ReleaseChannel.CB)
          if (cbApplication == null) {
            onOpenApplicationForm(ReleaseChannel.CB)
          }
        },
        leadingIcon = {
          Icon(
            imageVector =
              when {
                !cbOpen -> Icons.Filled.Lock
                cbApplication?.status == BetaApplicationStatus.APPROVED -> Icons.Filled.CheckCircle
                else -> Icons.Filled.PersonAdd
              },
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
        },
        label = { Text(cbChipText) },
        glowColor =
          if (cbApplication?.status == BetaApplicationStatus.APPROVED) StatusEmerald
          else MaterialTheme.colorScheme.secondary,
        modifier = Modifier.testTag("user_track_cb"),
      )
    }

    if (!trackAvailability.betaOpen && !trackAvailability.cbOpen) {
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text =
          "Beta and CB are closed right now because no verified Beta or CB update has been opened for ${device.ifBlank { "this phone" }} (${region.uppercase()}).",
        style = SystemFontCaption,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BetaEnrollmentBannerCard(
  track: ReleaseChannel,
  device: String,
  region: String,
  application: BetaApplication?,
  onOpenApplicationForm: (ReleaseChannel) -> Unit,
  onRefreshStatus: () -> Unit,
  onSwitchToStable: () -> Unit,
  onCopied: (String) -> Unit,
) {
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current

  val (title, badgeText, accent, icon) =
    when (application?.status) {
      BetaApplicationStatus.APPROVED ->
        Quad(
          "${track.label} Access Approved",
          "APPROVED",
          StatusEmerald,
          Icons.Filled.VerifiedUser,
        )
      BetaApplicationStatus.PENDING ->
        Quad(
          "${track.label} Application Pending",
          "WAITING FOR DEVELOPER",
          StatusAmber,
          Icons.Filled.HourglassTop,
        )
      BetaApplicationStatus.DECLINED ->
        Quad(
          "${track.label} Application Not Approved",
          "DECLINED",
          StatusCoral,
          Icons.Filled.Warning,
        )
      null ->
        Quad(
          "${track.label} Is Open — Apply to Join",
          "APPLICATION REQUIRED",
          MaterialTheme.colorScheme.primary,
          Icons.Filled.PersonAdd,
        )
    }

  SectionCard(
    title = title,
    subtitle = "Phone: ${device.ifBlank { "device" }} (${region.uppercase()})",
    accentColor = accent,
    badges = { StatusBadge(text = badgeText, color = accent) },
    trailing = { Icon(imageVector = icon, contentDescription = null, tint = accent) },
  ) {
    when (application?.status) {
      BetaApplicationStatus.APPROVED -> {
        Text(
          text =
            "Approved for ${application.applicantName} (${application.applicantEmail}). Your ${track.label} update and download controls are now unlocked.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      BetaApplicationStatus.PENDING -> {
        Text(
          text =
            "Your request for ${application.applicantName} (${application.applicantEmail}) is waiting for the developer to approve or decline your phone.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = "If the developer reviews requests from another device, copy or share your request code so they can approve you right away:",
          style = SystemFontCaption,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(10.dp))
        val requestCode = remember(application) { OtaJsonCodec.serializeSingleApplication(application) }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ForgeButton(
            onClick = onRefreshStatus,
            glowColor = accent,
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.testTag("refresh_beta_status_button"),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Refresh Approval")
          }
          ForgeOutlinedButton(
            onClick = {
              clipboard.setText(AnnotatedString(requestCode))
              onCopied("Copied ${track.label} application request code")
            },
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.testTag("copy_beta_request_code_button"),
          ) {
            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Copy Request Code")
          }
          ForgeOutlinedButton(
            onClick = {
              val sendIntent =
                Intent(Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(Intent.EXTRA_SUBJECT, "${track.label} Application (${application.device})")
                  putExtra(Intent.EXTRA_TEXT, requestCode)
                }
              context.startActivity(Intent.createChooser(sendIntent, "Send ${track.label} Request"))
            },
            contentPadding = PaddingValues(horizontal = 12.dp),
          ) {
            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Share")
          }
          ForgeOutlinedButton(
            onClick = { onOpenApplicationForm(track) },
            contentPadding = PaddingValues(horizontal = 12.dp),
          ) {
            Text("Edit Form")
          }
        }
      }
      BetaApplicationStatus.DECLINED -> {
        Text(
          text =
            buildString {
              append("The developer did not select your phone for this ${track.label} group.")
              if (application.reviewNote.isNotBlank()) {
                append(" Note: ${application.reviewNote}")
              }
            },
          style = MaterialTheme.typography.bodySmall,
          color = StatusCoral,
        )
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ForgeButton(
            onClick = onSwitchToStable,
            contentPadding = PaddingValues(horizontal = 14.dp),
            modifier = Modifier.testTag("declined_switch_to_stable_button"),
          ) {
            Text("Use Stable Updates")
          }
          ForgeOutlinedButton(
            onClick = { onOpenApplicationForm(track) },
            contentPadding = PaddingValues(horizontal = 12.dp),
          ) {
            Text("Apply Again")
          }
        }
      }
      null -> {
        Text(
          text =
            "The developer opened a ${track.label} release for this phone. Fill in the short application form so they can choose who receives this test download.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(10.dp))
        ForgeButton(
          onClick = { onOpenApplicationForm(track) },
          modifier = Modifier.fillMaxWidth().testTag("open_beta_application_form_button"),
        ) {
          Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Open ${track.label} Application Form", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }
}

@Composable
internal fun BetaApplicationFormDialog(
  track: ReleaseChannel,
  device: String,
  region: String,
  currentIncremental: String,
  initialName: String,
  initialEmail: String,
  onDismiss: () -> Unit,
  onSubmit: (ReleaseChannel, String, String, String) -> Unit,
) {
  var name by remember(initialName) { mutableStateOf(initialName) }
  var email by remember(initialEmail) { mutableStateOf(initialEmail) }
  var note by remember { mutableStateOf("") }
  var acceptedTerms by remember { mutableStateOf(false) }

  val validEmail = email.trim().contains("@") && email.trim().contains(".")
  val canSubmit = name.trim().isNotEmpty() && validEmail && acceptedTerms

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
      modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 520.dp).heightIn(max = 680.dp),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
              text = "${track.label} Program Application",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            Text(
              text = "Your details go to the developer to approve or decline access.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          ForgeIconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("close_beta_application_form"),
          ) {
            Icon(Icons.Filled.Close, contentDescription = "Close application form")
          }
        }

        Surface(
          shape = ForgeShapeTokens.Small,
          color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "Phone & Build Details",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text =
                "Track: ${track.label} • Phone: ${device.ifBlank { "not set" }} • Region: ${region.uppercase()} • Build: ${currentIncremental.ifBlank { "auto" }}",
              style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        ForgeTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Your Full Name") },
          placeholder = { Text("e.g., Alex Kumar") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("beta_form_name_input"),
        )

        ForgeTextField(
          value = email,
          onValueChange = { email = it },
          label = { Text("Email Address") },
          placeholder = { Text("you@example.com") },
          singleLine = true,
          isError = email.isNotBlank() && !validEmail,
          supportingText =
            if (email.isNotBlank() && !validEmail) {
              { Text("Enter a valid email address so the developer can identify you.") }
            } else null,
          modifier = Modifier.fillMaxWidth().testTag("beta_form_email_input"),
        )

        ForgeTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text("Why do you want to test ${track.label}? (Optional)") },
          placeholder = { Text("Daily driver testing, bug reports, battery feedback...") },
          minLines = 2,
          maxLines = 4,
          modifier = Modifier.fillMaxWidth().testTag("beta_form_note_input"),
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text =
              "I understand ${track.label} software is pre-release and downloads unlock only after the developer approves my application.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(end = 10.dp),
          )
          ForgeSwitch(
            checked = acceptedTerms,
            onCheckedChange = { acceptedTerms = it },
            modifier = Modifier.testTag("beta_form_consent_switch"),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          ForgeOutlinedButton(
            onClick = onDismiss,
            modifier = Modifier.weight(1f),
          ) {
            Text("Cancel")
          }
          ForgeButton(
            onClick = { onSubmit(track, name, email, note) },
            enabled = canSubmit,
            modifier = Modifier.weight(1.3f).testTag("beta_form_submit_button"),
          ) {
            Text("Submit Application")
          }
        }
      }
    }
  }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
