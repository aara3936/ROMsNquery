package com.example.ui.developer_portal

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Input
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BetaApplication
import com.example.data.model.BetaApplicationStatus
import com.example.data.model.BetaFormSchema
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.OtaRelease
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.TrackControlState
import com.example.data.model.TrackGateStatus
import com.example.domain.BetaProgramManager
import com.example.ui.components.ChannelBadge
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeGlassAlertDialog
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
internal fun DeveloperBetaApplicationsCard(
  applications: List<BetaApplication>,
  trackControls: List<TrackControlState> = emptyList(),
  availableReleases: List<OtaRelease> = emptyList(),
  devices: List<DeviceRegistryEntry> = emptyList(),
  regions: List<RegionRegistryEntry> = emptyList(),
  betaFormSchema: BetaFormSchema = BetaFormSchema(),
  defaultDevice: String = "x10",
  defaultRegion: String = "gl",
  applicationsFilePath: String,
  isSyncingApplications: Boolean,
  onReviewApplication: (String, BetaApplicationStatus, String) -> Unit,
  onDeleteApplication: (String) -> Unit = {},
  onUpdateBetaFormSchema: ((BetaFormSchema) -> BetaFormSchema) -> Unit = {},
  onImportApplicationRequest: (String) -> Boolean,
  onSyncApplications: (Boolean) -> Unit,
  onUpdateTrackControl: (String, String, (TrackControlState) -> TrackControlState) -> Unit = { _, _, _ -> },
  onAddAllowlistEntry: (String, String, String) -> Unit = { _, _, _ -> },
  onRemoveAllowlistEntry: (String, String, String) -> Unit = { _, _, _ -> },
) {
  var statusFilter by remember { mutableStateOf<BetaApplicationStatus?>(null) }
  var showImportDialog by remember { mutableStateOf(false) }
  var declineTarget by remember { mutableStateOf<BetaApplication?>(null) }
  var deleteTarget by remember { mutableStateOf<BetaApplication?>(null) }

  var selectedDevice by remember(defaultDevice, devices) {
    mutableStateOf(
      defaultDevice.ifBlank { devices.firstOrNull()?.codename ?: "x10" }.trim().lowercase()
    )
  }
  var selectedRegion by remember(defaultRegion, regions) {
    mutableStateOf(
      defaultRegion.ifBlank { regions.firstOrNull { it.isActive }?.code ?: "gl" }.trim().lowercase()
    )
  }
  var allowlistInput by remember { mutableStateOf("") }

  val activeControl =
    remember(trackControls, selectedDevice, selectedRegion) {
      BetaProgramManager.findTrackControl(trackControls, selectedDevice, selectedRegion)
        ?: TrackControlState(
          device = selectedDevice,
          region = selectedRegion,
          earlyAccessEnabled = true,
          earlyAccessPublished = false,
          earlyAccessLocked = false,
          closedBetaEnabled = true,
          closedBetaPublished = false,
          closedBetaLocked = true,
        )
    }

  val targetAvailability =
    remember(availableReleases, selectedDevice, selectedRegion, trackControls) {
      BetaProgramManager.computeTrackAvailability(
        releases = availableReleases,
        device = selectedDevice,
        region = selectedRegion,
        trackControls = trackControls,
      )
    }

  val earlyReleases =
    remember(availableReleases, selectedDevice, selectedRegion) {
      availableReleases.filter {
        it.channel == ReleaseChannel.STAGED &&
          (it.device.isBlank() || it.device.equals(selectedDevice, ignoreCase = true)) &&
          (it.region.isBlank() || it.region.equals(selectedRegion, ignoreCase = true))
      }
    }
  val closedBetaReleases =
    remember(availableReleases, selectedDevice, selectedRegion) {
      availableReleases.filter {
        it.channel == ReleaseChannel.BETA &&
          (it.device.isBlank() || it.device.equals(selectedDevice, ignoreCase = true)) &&
          (it.region.isBlank() || it.region.equals(selectedRegion, ignoreCase = true))
      }
    }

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

  deleteTarget?.let { target ->
    ForgeGlassAlertDialog(
      onDismissRequest = { deleteTarget = null },
      title = "Delete Application?",
      message =
        "Delete '${target.applicantName.ifBlank { target.applicationId }}' from the applications list? It will be stored in Deleted / Restore so sync will not bring it back.",
      confirmLabel = "Delete",
      onConfirm = {
        onDeleteApplication(target.applicationId)
        deleteTarget = null
      },
      dismissLabel = "Cancel",
      accentColor = StatusCoral,
      confirmTestTag = "confirm_delete_beta_app_button",
    )
  }

  val pendingCount = applications.count { it.status == BetaApplicationStatus.PENDING }
  val approvedCount = applications.count { it.status == BetaApplicationStatus.APPROVED }
  val declinedCount = applications.count { it.status == BetaApplicationStatus.DECLINED }
  val revokedCount = applications.count { it.status == BetaApplicationStatus.REVOKED }

  val filteredApps =
    remember(applications, statusFilter) {
      if (statusFilter == null) applications else applications.filter { it.status == statusFilter }
    }

  val totalApprovedReach = approvedCount + activeControl.closedBetaAllowlist.size

  SectionCard(
    title = "Beta & Early Access Lifecycle",
    subtitle = "4 clear steps: Control -> Submit -> Review -> Publish live to /user.",
    badges = {
      StatusBadge(
        text = if (activeControl.acceptingApplications) "Accepting Apps" else "Apps Paused",
        color = if (activeControl.acceptingApplications) StatusEmerald else StatusAmber,
      )
      if (pendingCount > 0) StatusBadge("$pendingCount Pending", StatusAmber)
      StatusBadge("$totalApprovedReach Approved", if (totalApprovedReach > 0) StatusEmerald else MaterialTheme.colorScheme.primary)
    },
    trailing = {
      Icon(Icons.Filled.GroupAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    },
  ) {
    // 4-Step Visual Lifecycle Strip
    val step1Active = activeControl.acceptingApplications || activeControl.earlyAccessEnabled
    val step2Active = applications.isNotEmpty() || activeControl.acceptingApplications
    val step3Active = totalApprovedReach > 0
    val step4Active =
      (activeControl.earlyAccessPublished && !activeControl.earlyAccessLocked) ||
        (activeControl.closedBetaPublished && !activeControl.closedBetaLocked)
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      LifecycleStepPill("1. Control", step1Active, if (step1Active) StatusEmerald else StatusAmber)
      LifecycleStepPill("2. Submit", step2Active, if (applications.isNotEmpty()) StatusEmerald else MaterialTheme.colorScheme.primary)
      LifecycleStepPill("3. Review", step3Active, if (pendingCount > 0) StatusAmber else StatusEmerald)
      LifecycleStepPill("4. Publish", step4Active, if (step4Active) StatusEmerald else MaterialTheme.colorScheme.onSurfaceVariant)
    }

    Spacer(modifier = Modifier.height(12.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
    Spacer(modifier = Modifier.height(12.dp))

    // Step 1 Header: Explicit 4-Stage Beta Lifecycle State Machine
    Text(
      text = "Step 1 • Beta Lifecycle Stage",
      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
      color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.height(6.dp))
    val currentStage =
      remember(activeControl) {
        com.example.data.model.BetaLifecycleStage.inferFromTrackControl(activeControl)
      }
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      com.example.data.model.BetaLifecycleStage.entries.forEach { stage ->
        ForgeFilterChip(
          selected = currentStage == stage,
          onClick = {
            onUpdateTrackControl(selectedDevice, selectedRegion) { curr ->
              com.example.data.model.BetaLifecycleStage.applyTransition(curr, stage)
            }
          },
          label = { Text(stage.shortLabel) },
          modifier = Modifier.testTag("beta_stage_chip_${stage.name.lowercase()}"),
        )
      }
    }
    Text(
      text = "Current: ${currentStage.label}",
      style = SystemFontCaption,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
    )
    Spacer(modifier = Modifier.height(6.dp))
    Surface(
      shape = ForgeShapeTokens.Small,
      color = (if (activeControl.acceptingApplications) StatusEmerald else StatusAmber).copy(alpha = 0.10f),
      border = BorderStroke(1.dp, (if (activeControl.acceptingApplications) StatusEmerald else StatusAmber).copy(alpha = 0.36f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
          Text(
            text = if (activeControl.acceptingApplications) "Accepting Beta Applications" else "Beta Applications Paused",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text =
              if (activeControl.acceptingApplications) "Users can submit the form in /user right now."
              else "Apply button is paused in /user while you review existing requests.",
            style = SystemFontCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        ForgeSwitch(
          checked = activeControl.acceptingApplications,
          onCheckedChange = { accepting ->
            onUpdateTrackControl(selectedDevice, selectedRegion) { curr ->
              curr.copy(acceptingApplications = accepting)
            }
          },
          glowColor = if (activeControl.acceptingApplications) StatusEmerald else StatusAmber,
          modifier = Modifier.testTag("toggle_accepting_applications"),
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))
    // Live Sync Controls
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
        Text("Pull Live State")
      }
      ForgeButton(
        onClick = { onSyncApplications(true) },
        enabled = !isSyncingApplications,
        modifier = Modifier.testTag("dev_push_applications_button"),
      ) {
        Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Publish Controls Online")
      }
    }

    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = "Synced file: $applicationsFilePath",
      style = SystemFontCaption.copy(fontFamily = MonoFontFamily),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    Spacer(modifier = Modifier.height(12.dp))

    // 2. Device + Region Targeting for Track Controls
    Text(
      text = "Target Device & Region",
      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
      color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ForgeTextField(
        value = selectedDevice,
        onValueChange = { selectedDevice = it.trim().lowercase() },
        label = { Text("Device") },
        singleLine = true,
        modifier = Modifier.weight(1f).testTag("track_control_device_input"),
      )
      ForgeTextField(
        value = selectedRegion,
        onValueChange = { selectedRegion = it.trim().lowercase() },
        label = { Text("Region") },
        singleLine = true,
        modifier = Modifier.weight(0.75f).testTag("track_control_region_input"),
      )
    }
    if (devices.isNotEmpty() || regions.isNotEmpty()) {
      Spacer(modifier = Modifier.height(6.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        devices.take(6).forEach { dev ->
          ForgeFilterChip(
            selected = selectedDevice.equals(dev.codename, ignoreCase = true),
            onClick = { selectedDevice = dev.codename.trim().lowercase() },
            label = { Text(dev.codename) },
          )
        }
        regions.filter { it.isActive }.take(5).forEach { reg ->
          ForgeFilterChip(
            selected = selectedRegion.equals(reg.code, ignoreCase = true),
            onClick = { selectedRegion = reg.code.trim().lowercase() },
            label = { Text(reg.code.uppercase()) },
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(12.dp))

    // 3. Track Release & Toggle Card: Early Access (Non-Application Mode)
    val earlyStatusColor =
      when (targetAvailability.earlyAccessStatus) {
        TrackGateStatus.ACTIVE, TrackGateStatus.OPEN -> StatusEmerald
        TrackGateStatus.LOCKED -> StatusCoral
        else -> StatusAmber
      }
    Surface(
      shape = ForgeShapeTokens.Small,
      color = earlyStatusColor.copy(alpha = 0.08f),
      border = BorderStroke(1.dp, earlyStatusColor.copy(alpha = 0.34f)),
      modifier = Modifier.fillMaxWidth().testTag("admin_early_access_control_card"),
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
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Filled.Science, contentDescription = null, tint = earlyStatusColor, modifier = Modifier.size(18.dp))
            Column {
              Text(
                text = "Open Opt-In (Early Access)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Open opt-in • No application form required",
                style = SystemFontCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          StatusBadge(text = targetAvailability.earlyAccessStatus.label.uppercase(), color = earlyStatusColor)
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text =
              if (activeControl.earlyAccessLocked || !activeControl.earlyAccessEnabled) {
                "Locked in User Portal"
              } else {
                "Unlocked automatically when published"
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
          )
          Box(
            modifier = Modifier.widthIn(min = 56.dp),
            contentAlignment = Alignment.CenterEnd,
          ) {
            ForgeSwitch(
              checked = activeControl.earlyAccessEnabled && !activeControl.earlyAccessLocked,
              onCheckedChange = { unlocked ->
                onUpdateTrackControl(selectedDevice, selectedRegion) { curr ->
                  curr.copy(
                    earlyAccessEnabled = unlocked,
                    earlyAccessLocked = !unlocked,
                    earlyAccessPublished = unlocked || curr.earlyAccessPublished,
                    earlyAccessReleaseId =
                      curr.earlyAccessReleaseId.ifBlank { earlyReleases.firstOrNull()?.releaseId.orEmpty() },
                  )
                }
              },
              modifier = Modifier.testTag("toggle_early_access_unlock"),
            )
          }
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          ForgeOutlinedButton(
            onClick = {
              onUpdateTrackControl(selectedDevice, selectedRegion) { curr ->
                val nextPub = !curr.earlyAccessPublished
                curr.copy(
                  earlyAccessPublished = nextPub,
                  earlyAccessEnabled = nextPub,
                  earlyAccessLocked = !nextPub,
                  earlyAccessReleaseId =
                    if (nextPub) earlyReleases.firstOrNull()?.releaseId ?: curr.earlyAccessReleaseId else "",
                )
              }
            },
            modifier = Modifier.testTag("early_access_publish_toggle_button"),
          ) {
            Icon(
              imageVector = if (activeControl.earlyAccessPublished) Icons.Filled.Lock else Icons.Filled.LockOpen,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (activeControl.earlyAccessPublished) "Unpublish & Lock" else "Publish & Open")
          }
          if (earlyReleases.isNotEmpty()) {
            earlyReleases.take(3).forEach { rel ->
              ForgeFilterChip(
                selected = activeControl.earlyAccessReleaseId == rel.releaseId,
                onClick = {
                  onUpdateTrackControl(selectedDevice, selectedRegion) { curr ->
                    curr.copy(
                      earlyAccessReleaseId = rel.releaseId,
                      earlyAccessPublished = true,
                      earlyAccessEnabled = true,
                      earlyAccessLocked = false,
                    )
                  }
                },
                label = { Text(rel.romVersion.ifBlank { rel.releaseId }) },
              )
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    // 4. Track Release & Toggle Card: Closed Beta (Application-Gated + Allowlist)
    val closedStatusColor =
      when (targetAvailability.closedBetaStatus) {
        TrackGateStatus.OPEN, TrackGateStatus.ACTIVE -> StatusEmerald
        TrackGateStatus.LOCKED -> StatusCoral
        else -> StatusAmber
      }
    Surface(
      shape = ForgeShapeTokens.Small,
      color = closedStatusColor.copy(alpha = 0.08f),
      border = BorderStroke(1.dp, closedStatusColor.copy(alpha = 0.34f)),
      modifier = Modifier.fillMaxWidth().testTag("admin_closed_beta_control_card"),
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
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = closedStatusColor, modifier = Modifier.size(18.dp))
            Column {
              Text(
                text = "Application-Gated (Closed Beta)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Application-gated • Allowlist (${activeControl.closedBetaAllowlist.size} selected)",
                style = SystemFontCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          StatusBadge(text = targetAvailability.closedBetaStatus.label.uppercase(), color = closedStatusColor)
        }
        var showOpenCbConfirmDialog by remember { mutableStateOf(false) }
        if (showOpenCbConfirmDialog) {
          ForgeGlassAlertDialog(
            onDismissRequest = { showOpenCbConfirmDialog = false },
            title = "Switch to Open CB (Direct Access)?",
            message =
              "Open CB gives direct Beta access to every user on ${selectedDevice.uppercase()} (${selectedRegion.uppercase()}) without applying." +
                (if (activeControl.closedBetaAllowlist.isNotEmpty()) {
                  " Your ${activeControl.closedBetaAllowlist.size} allowlisted tester(s) remain saved if you switch back to Application-Gated mode."
                } else {
                  " You can switch back to Application-Gated mode anytime."
                }),
            confirmLabel = "Enable Open CB",
            onConfirm = {
              showOpenCbConfirmDialog = false
              onUpdateTrackControl(selectedDevice, selectedRegion) { curr ->
                curr.copy(
                  closedBetaOpenMode = true,
                  closedBetaEnabled = true,
                  closedBetaLocked = false,
                  acceptingApplications = false,
                )
              }
            },
            dismissLabel = "Keep Gated",
            accentColor = StatusAmber,
            confirmTestTag = "confirm_open_cb_mode_button",
            dismissTestTag = "cancel_open_cb_mode_button",
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text =
              when {
                activeControl.closedBetaLocked || !activeControl.closedBetaEnabled -> "Locked for everyone"
                activeControl.closedBetaOpenMode -> "Open to all users on this device & region"
                else -> "Open for approved/selected users only"
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
          )
          Box(
            modifier = Modifier.widthIn(min = 56.dp),
            contentAlignment = Alignment.CenterEnd,
          ) {
            ForgeSwitch(
              checked = activeControl.closedBetaEnabled && !activeControl.closedBetaLocked,
              onCheckedChange = { open ->
                onUpdateTrackControl(selectedDevice, selectedRegion) { curr ->
                  curr.copy(
                    closedBetaEnabled = open,
                    closedBetaLocked = !open,
                    closedBetaPublished = open || curr.closedBetaPublished,
                    closedBetaReleaseId =
                      curr.closedBetaReleaseId.ifBlank { closedBetaReleases.firstOrNull()?.releaseId.orEmpty() },
                  )
                }
              },
              modifier = Modifier.testTag("toggle_closed_beta_unlock"),
            )
          }
        }
        // Mutually exclusive Beta Access Mode selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Beta Access Mode (Choose One)",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ForgeFilterChip(
              selected = !activeControl.closedBetaOpenMode,
              onClick = {
                if (activeControl.closedBetaOpenMode) {
                  onUpdateTrackControl(selectedDevice, selectedRegion) { curr ->
                    curr.copy(closedBetaOpenMode = false)
                  }
                }
              },
              label = { Text("Application-Gated") },
              modifier = Modifier.testTag("mode_closed_cb_gated"),
            )
            ForgeFilterChip(
              selected = activeControl.closedBetaOpenMode,
              onClick = {
                if (!activeControl.closedBetaOpenMode) {
                  showOpenCbConfirmDialog = true
                }
              },
              label = { Text("Open CB (Direct)") },
              glowColor = StatusAmber,
              modifier = Modifier.testTag("mode_open_cb_direct"),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Text(
                text = if (activeControl.closedBetaOpenMode) "Open CB (Direct Access) Active" else "Closed CB (Application-Gated) Active",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text =
                  if (activeControl.closedBetaOpenMode) {
                    "Anyone on this phone & region can access Beta directly. Allowlist editing is paused while Open CB is active."
                  } else {
                    "Only approved applicants and allowlisted users can access Beta."
                  },
                style = SystemFontCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Box(
              modifier = Modifier.widthIn(min = 56.dp),
              contentAlignment = Alignment.CenterEnd,
            ) {
              ForgeSwitch(
                checked = activeControl.closedBetaOpenMode,
                onCheckedChange = { openMode ->
                  if (openMode && !activeControl.closedBetaOpenMode) {
                    showOpenCbConfirmDialog = true
                  } else if (!openMode && activeControl.closedBetaOpenMode) {
                    onUpdateTrackControl(selectedDevice, selectedRegion) { curr ->
                      curr.copy(closedBetaOpenMode = false)
                    }
                  }
                },
                modifier = Modifier.testTag("toggle_open_cb_mode"),
              )
            }
          }
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          ForgeOutlinedButton(
            onClick = {
              onUpdateTrackControl(selectedDevice, selectedRegion) { curr ->
                val nextPub = !curr.closedBetaPublished
                curr.copy(
                  closedBetaPublished = nextPub,
                  closedBetaEnabled = nextPub,
                  closedBetaLocked = !nextPub,
                  closedBetaReleaseId =
                    if (nextPub) closedBetaReleases.firstOrNull()?.releaseId ?: curr.closedBetaReleaseId else "",
                )
              }
            },
            modifier = Modifier.testTag("closed_beta_publish_toggle_button"),
          ) {
            Icon(
              imageVector = if (activeControl.closedBetaPublished) Icons.Filled.Lock else Icons.Filled.LockOpen,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (activeControl.closedBetaPublished) "Lock & Unpublish" else "Publish for Approved")
          }
          if (closedBetaReleases.isNotEmpty()) {
            closedBetaReleases.take(3).forEach { rel ->
              ForgeFilterChip(
                selected = activeControl.closedBetaReleaseId == rel.releaseId,
                onClick = {
                  onUpdateTrackControl(selectedDevice, selectedRegion) { curr ->
                    curr.copy(
                      closedBetaReleaseId = rel.releaseId,
                      closedBetaPublished = true,
                      closedBetaEnabled = true,
                      closedBetaLocked = false,
                    )
                  }
                },
                label = { Text(rel.romVersion.ifBlank { rel.releaseId }) },
              )
            }
          }
        }

        // Manual Selected Users / Allowlist Manager
        HorizontalDivider(color = closedStatusColor.copy(alpha = 0.2f))
        Text(
          text =
            if (activeControl.closedBetaOpenMode) {
              "Saved Allowlist (${activeControl.closedBetaAllowlist.size} • paused during Open CB)"
            } else {
              "Selected Approved Users (${activeControl.closedBetaAllowlist.size})"
            },
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
          color =
            if (activeControl.closedBetaOpenMode) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurface,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ForgeTextField(
            value = allowlistInput,
            onValueChange = { allowlistInput = it },
            enabled = !activeControl.closedBetaOpenMode,
            label = { Text("Add user ID, @handle, or email") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("closed_beta_allowlist_input"),
          )
          ForgeButton(
            onClick = {
              val clean = allowlistInput.trim()
              if (clean.isNotBlank()) {
                onAddAllowlistEntry(selectedDevice, selectedRegion, clean)
                allowlistInput = ""
              }
            },
            enabled = !activeControl.closedBetaOpenMode && allowlistInput.isNotBlank(),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.testTag("closed_beta_allowlist_add_button"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = "Add user to allowlist", modifier = Modifier.size(18.dp))
          }
        }
        if (activeControl.closedBetaAllowlist.isNotEmpty()) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            activeControl.closedBetaAllowlist.forEach { entry ->
              ForgeFilterChip(
                selected = true,
                onClick = { onRemoveAllowlistEntry(selectedDevice, selectedRegion, entry) },
                label = { Text("$entry  ✕") },
                glowColor = StatusEmerald,
              )
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(14.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    Spacer(modifier = Modifier.height(12.dp))

    // Step 3: Review & Select Queue
    Text(
      text = "Step 3 • Review & Select (${applications.size} apps • $totalApprovedReach approved)",
      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
      color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.height(8.dp))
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
        label = { Text("Rejected ($declinedCount)") },
        glowColor = StatusCoral,
      )
      ForgeFilterChip(
        selected = statusFilter == BetaApplicationStatus.REVOKED,
        onClick = { statusFilter = BetaApplicationStatus.REVOKED },
        label = { Text("Revoked ($revokedCount)") },
        glowColor = StatusCoral,
      )
    }

    Spacer(modifier = Modifier.height(10.dp))
    if (filteredApps.isEmpty()) {
      Text(
        text =
          if (applications.isEmpty()) {
            "No applications yet. Users can apply from Closed Beta in User Mode, or you can add selected tester IDs above."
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
              BetaApplicationStatus.DECLINED, BetaApplicationStatus.REVOKED -> StatusCoral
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
                  val contactLine =
                    listOfNotNull(
                      app.applicantEmail.takeIf { it.isNotBlank() },
                      app.userHandle.takeIf { it.isNotBlank() }?.let { "@${it.removePrefix("@")}" },
                    ).joinToString(" • ")
                  if (contactLine.isNotBlank()) {
                    Text(
                      text = contactLine,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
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
                  text = "Admin note: ${app.reviewNote}",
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
                if (app.status == BetaApplicationStatus.APPROVED) {
                  ForgeOutlinedButton(
                    onClick = { onReviewApplication(app.applicationId, BetaApplicationStatus.REVOKED, "Access revoked by admin") },
                    glowColor = StatusCoral,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("dev_revoke_app_${app.applicationId}"),
                  ) {
                    Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Revoke")
                  }
                }
                if (app.status != BetaApplicationStatus.DECLINED && app.status != BetaApplicationStatus.REVOKED) {
                  ForgeOutlinedButton(
                    onClick = { declineTarget = app },
                    glowColor = StatusCoral,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("dev_decline_app_${app.applicationId}"),
                  ) {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reject")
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
                ForgeOutlinedButton(
                  onClick = { deleteTarget = app },
                  glowColor = StatusCoral,
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                  modifier = Modifier.testTag("dev_delete_app_${app.applicationId}"),
                ) {
                  Icon(Icons.Filled.Delete, contentDescription = null, tint = StatusCoral, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Delete", color = StatusCoral)
                }
              }
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(14.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    Spacer(modifier = Modifier.height(12.dp))

    // Step 2: Configurable User Submission Form Schema
    CollapsibleSection(
      title = "Step 2 • User Submission Form Fields",
      subtitle = "Customize device, region, build, contact, and note fields shown in /user",
      badgeText = "SCHEMA",
      badgeColor = MaterialTheme.colorScheme.primary,
      initiallyExpanded = false,
      testTag = "beta_form_schema_editor_toggle",
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ForgeTextField(
          value = betaFormSchema.title,
          onValueChange = { value -> onUpdateBetaFormSchema { it.copy(title = value) } },
          label = { Text("Form Title") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("schema_title_input"),
        )
        ForgeTextField(
          value = betaFormSchema.subtitle,
          onValueChange = { value -> onUpdateBetaFormSchema { it.copy(subtitle = value) } },
          label = { Text("Form Subtitle") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("schema_subtitle_input"),
        )
        SchemaToggleRow("Require Device Model", betaFormSchema.requireDevice) { v ->
          onUpdateBetaFormSchema { it.copy(requireDevice = v) }
        }
        SchemaToggleRow("Require Region", betaFormSchema.requireRegion) { v ->
          onUpdateBetaFormSchema { it.copy(requireRegion = v) }
        }
        SchemaToggleRow("Show Current Build", betaFormSchema.showCurrentBuild) { v ->
          onUpdateBetaFormSchema { it.copy(showCurrentBuild = v, requireCurrentBuild = if (v) it.requireCurrentBuild else false) }
        }
        if (betaFormSchema.showCurrentBuild) {
          SchemaToggleRow("Require Current Build", betaFormSchema.requireCurrentBuild) { v ->
            onUpdateBetaFormSchema { it.copy(requireCurrentBuild = v) }
          }
        }
        SchemaToggleRow("Show Applicant Name", betaFormSchema.showName) { v ->
          onUpdateBetaFormSchema { it.copy(showName = v, requireName = if (v) it.requireName else false) }
        }
        if (betaFormSchema.showName) {
          SchemaToggleRow("Require Applicant Name", betaFormSchema.requireName) { v ->
            onUpdateBetaFormSchema { it.copy(requireName = v) }
          }
        }
        SchemaToggleRow("Show Contact (Email / Handle)", betaFormSchema.showContact) { v ->
          onUpdateBetaFormSchema { it.copy(showContact = v, requireContact = if (v) it.requireContact else false) }
        }
        if (betaFormSchema.showContact) {
          SchemaToggleRow("Require Contact", betaFormSchema.requireContact) { v ->
            onUpdateBetaFormSchema { it.copy(requireContact = v) }
          }
          ForgeTextField(
            value = betaFormSchema.contactLabel,
            onValueChange = { value -> onUpdateBetaFormSchema { it.copy(contactLabel = value) } },
            label = { Text("Contact Helper Label") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        SchemaToggleRow("Show Note Field", betaFormSchema.showNote) { v ->
          onUpdateBetaFormSchema { it.copy(showNote = v, requireNote = if (v) it.requireNote else false) }
        }
        if (betaFormSchema.showNote) {
          SchemaToggleRow("Require Note Field", betaFormSchema.requireNote) { v ->
            onUpdateBetaFormSchema { it.copy(requireNote = v) }
          }
          ForgeTextField(
            value = betaFormSchema.noteLabel,
            onValueChange = { value -> onUpdateBetaFormSchema { it.copy(noteLabel = value) } },
            label = { Text("Note Field Label") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        SchemaToggleRow("Require Pre-Release Consent", betaFormSchema.requireConsent) { v ->
          onUpdateBetaFormSchema { it.copy(requireConsent = v) }
        }
        if (betaFormSchema.requireConsent) {
          ForgeTextField(
            value = betaFormSchema.consentText,
            onValueChange = { value -> onUpdateBetaFormSchema { it.copy(consentText = value) } },
            label = { Text("Consent Text") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        Text(
          text = "Tap 'Publish Controls Online' above to sync form changes to GitHub.",
          style = SystemFontCaption,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun SchemaToggleRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f).padding(end = 8.dp),
    )
    ForgeSwitch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun LifecycleStepPill(
  label: String,
  active: Boolean,
  accent: androidx.compose.ui.graphics.Color,
) {
  Surface(
    shape = ForgeShapeTokens.ExtraSmall,
    color = if (active) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    border = BorderStroke(1.dp, if (active) accent.copy(alpha = 0.50f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
      color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
    )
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
          text = "Paste the JSON request copied from a user's Pending screen to approve, reject, or revoke access.",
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
          text = "Reject ${application.applicantName}?",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
        Text(
          text = "They will remain locked out of Closed Beta builds and advised to use Stable updates.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ForgeTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text("Optional Note") },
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
            Text("Reject")
          }
        }
      }
    }
  }
}
