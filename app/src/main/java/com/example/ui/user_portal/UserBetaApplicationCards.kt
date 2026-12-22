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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HourglassTop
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
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeSwitch
import com.example.ui.components.ForgeTextButton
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

/**
 * Subtle single-line track indicator shown ONLY when Early Access or Beta is actively selected.
 */
@Composable
internal fun ActiveTrackIndicatorBanner(
  activeTrack: ReleaseChannel,
  onSwitchToStable: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val accent =
    if (activeTrack == ReleaseChannel.BETA) MaterialTheme.colorScheme.secondary
    else MaterialTheme.colorScheme.primary
  val displayLabel =
    when (activeTrack) {
      ReleaseChannel.BETA -> "Closed Beta"
      ReleaseChannel.STAGED -> "Early Access"
      else -> activeTrack.label
    }
  Surface(
    shape = ForgeShapeTokens.Small,
    color = accent.copy(alpha = 0.10f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
    modifier = modifier.fillMaxWidth().testTag("user_active_track_indicator"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.Filled.Science,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = "Checking $displayLabel track",
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      ForgeTextButton(
        onClick = onSwitchToStable,
        modifier = Modifier.testTag("user_switch_back_stable_button"),
      ) {
        Text("Use Stable")
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EarlyAccessStatusBannerCard(
  isUnlocked: Boolean,
  gateStatus: com.example.data.model.TrackGateStatus,
  device: String,
  region: String,
  onRefresh: () -> Unit,
  onSwitchToStable: () -> Unit,
) {
  val accent = if (isUnlocked) StatusEmerald else StatusAmber
  SectionCard(
    title = if (isUnlocked) "Early Access Open" else "Early Access Locked",
    subtitle =
      if (isUnlocked) "No application needed — open opt-in for ${device.ifBlank { "your phone" }} (${region.uppercase()})"
      else "Early Access is currently ${gateStatus.label.lowercase()} for this phone.",
    accentColor = accent,
    badges = { StatusBadge(text = if (isUnlocked) "NO APPLICATION" else gateStatus.label.uppercase(), color = accent) },
    trailing = {
      Icon(
        imageVector = if (isUnlocked) Icons.Filled.VerifiedUser else Icons.Filled.Warning,
        contentDescription = null,
        tint = accent,
      )
    },
  ) {
    Text(
      text =
        if (isUnlocked) {
          "Early Access builds are open right now. Check below to download verified releases."
        } else {
          "Early Access will unlock automatically here as soon as a verified release is opened for your phone."
        },
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(10.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ForgeOutlinedButton(
        onClick = onRefresh,
        modifier = Modifier.testTag("refresh_early_access_button"),
      ) {
        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Refresh Status")
      }
      if (!isUnlocked) {
        ForgeButton(onClick = onSwitchToStable) {
          Text("Use Stable")
        }
      }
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
  isAllowlisted: Boolean = false,
  onOpenApplicationForm: (ReleaseChannel) -> Unit,
  onRefreshStatus: () -> Unit,
  onSwitchToStable: () -> Unit,
  onCopied: (String) -> Unit,
) {
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current
  val effectiveApproved =
    application?.status == BetaApplicationStatus.APPROVED ||
      (application == null && isAllowlisted)
  val trackName = if (track == ReleaseChannel.BETA) "Closed Beta" else track.label

  val (title, badgeText, accent, icon) =
    when {
      effectiveApproved ->
        Quad(
          "$trackName Access Approved",
          "APPROVED",
          StatusEmerald,
          Icons.Filled.VerifiedUser,
        )
      application?.status == BetaApplicationStatus.PENDING ->
        Quad(
          "$trackName Application Pending",
          "PENDING REVIEW",
          StatusAmber,
          Icons.Filled.HourglassTop,
        )
      application?.status == BetaApplicationStatus.REVOKED ->
        Quad(
          "$trackName Access Revoked",
          "REVOKED",
          StatusCoral,
          Icons.Filled.Warning,
        )
      application?.status == BetaApplicationStatus.DECLINED ->
        Quad(
          "$trackName Application Rejected",
          "REJECTED",
          StatusCoral,
          Icons.Filled.Warning,
        )
      else ->
        Quad(
          "$trackName — Apply to Join",
          "LOCKED",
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
    when {
      effectiveApproved -> {
        Text(
          text = "Your $trackName access is approved. Eligible downloads are now unlocked below.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      application?.status == BetaApplicationStatus.PENDING -> {
        Text(
          text = "Your application is waiting for review. Downloads remain locked until approved.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = "Copy or share your request code if you are asked to verify your application:",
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
            Text("Refresh Status")
          }
          ForgeOutlinedButton(
            onClick = {
              clipboard.setText(AnnotatedString(requestCode))
              onCopied("Copied $trackName application request code")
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
                  putExtra(Intent.EXTRA_SUBJECT, "$trackName Application (${application.device})")
                  putExtra(Intent.EXTRA_TEXT, requestCode)
                }
              context.startActivity(Intent.createChooser(sendIntent, "Send $trackName Request"))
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
      application?.status == BetaApplicationStatus.REVOKED ||
        application?.status == BetaApplicationStatus.DECLINED -> {
        Text(
          text =
            buildString {
              append(
                if (application.status == BetaApplicationStatus.REVOKED) {
                  "Your access to this $trackName round was revoked. Downloads are locked."
                } else {
                  "Your request was not approved for this $trackName round."
                }
              )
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
      else -> {
        Text(
          text =
            "$trackName is open for applications on this phone. Downloads stay locked until your application is approved.",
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
          Text("Apply for $trackName", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }
}

@Composable
internal fun BetaApplicationFormDialog(
  track: ReleaseChannel,
  initialDevice: String,
  initialRegion: String,
  initialBuild: String,
  initialName: String,
  initialEmail: String,
  initialHandle: String = "",
  onDismiss: () -> Unit,
  onSubmit: (
    track: ReleaseChannel,
    name: String,
    email: String,
    handle: String,
    device: String,
    region: String,
    currentBuild: String,
    note: String,
  ) -> Unit,
) {
  var name by remember(initialName) { mutableStateOf(initialName) }
  var email by remember(initialEmail) { mutableStateOf(initialEmail) }
  var handle by remember(initialHandle) { mutableStateOf(initialHandle) }
  var device by remember(initialDevice) { mutableStateOf(initialDevice) }
  var region by remember(initialRegion) { mutableStateOf(initialRegion) }
  var currentBuild by remember(initialBuild) { mutableStateOf(initialBuild) }
  var note by remember { mutableStateOf("") }
  var acceptedTerms by remember { mutableStateOf(false) }

  val trackName = if (track == ReleaseChannel.BETA) "Closed Beta" else track.label
  val hasValidContact =
    (email.trim().isNotBlank() && email.trim().contains("@") && email.trim().contains(".")) ||
      handle.trim().isNotBlank()
  val canSubmit =
    name.trim().isNotEmpty() &&
      device.trim().isNotEmpty() &&
      region.trim().isNotEmpty() &&
      hasValidContact &&
      acceptedTerms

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
      modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 520.dp).heightIn(max = 720.dp),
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
              text = "$trackName Application",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            Text(
              text = "Downloads unlock only after your request is approved.",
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

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ForgeTextField(
            value = device,
            onValueChange = { device = it },
            label = { Text("Device Model") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("beta_form_device_input"),
          )
          ForgeTextField(
            value = region,
            onValueChange = { region = it },
            label = { Text("Region") },
            singleLine = true,
            modifier = Modifier.weight(0.75f).testTag("beta_form_region_input"),
          )
        }

        ForgeTextField(
          value = currentBuild,
          onValueChange = { currentBuild = it },
          label = { Text("Current Build") },
          placeholder = { Text("e.g., 100") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("beta_form_build_input"),
        )

        ForgeTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Your Name") },
          placeholder = { Text("e.g., Alex Kumar") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("beta_form_name_input"),
        )

        ForgeTextField(
          value = email,
          onValueChange = { email = it },
          label = { Text("Email Address (Optional if handle entered)") },
          placeholder = { Text("you@example.com") },
          singleLine = true,
          isError = email.isNotBlank() && !(email.trim().contains("@") && email.trim().contains(".")),
          modifier = Modifier.fillMaxWidth().testTag("beta_form_email_input"),
        )

        ForgeTextField(
          value = handle,
          onValueChange = { handle = it },
          label = { Text("Tester ID / Handle (Optional if email entered)") },
          placeholder = { Text("@tester_id") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("beta_form_handle_input"),
        )

        ForgeTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text("Optional Note") },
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
              "I understand $trackName software is pre-release and downloads unlock only after approval.",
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
            onClick = {
              onSubmit(track, name, email, handle, device, region, currentBuild, note)
            },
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
