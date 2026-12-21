package com.example.ui.components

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.DeveloperSection
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

private enum class GuideTopic(val label: String) {
  ALL("All Topics"),
  WORKFLOW("Release Steps"),
  DEVELOPER("Developer Mode"),
  USER("User Portal"),
  TROUBLESHOOT("Troubleshooting"),
}

private data class GuideItem(
  val topic: GuideTopic,
  val badge: String,
  val icon: ImageVector,
  val accent: Color,
  val title: String,
  val body: String,
)

/**
 * Searchable Help Guide written in everyday words covering User Mode
 * and the 7-tab Admin workspace.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OtaGuideDialog(
  isDeveloperContext: Boolean,
  onDismiss: () -> Unit,
  onJumpToDeveloperSection: ((DeveloperSection) -> Unit)? = null,
  onCheckAppUpdate: (() -> Unit)? = null,
  onCopied: (String) -> Unit = {},
) {
  val clipboard = LocalClipboardManager.current
  var selectedTopic by remember(isDeveloperContext) {
    mutableStateOf(GuideTopic.ALL)
  }
  var searchQuery by remember { mutableStateOf("") }

  val items =
    listOf(
      GuideItem(
        topic = GuideTopic.DEVELOPER,
        badge = "Portals & Security",
        icon = Icons.Filled.Lock,
        accent = MaterialTheme.colorScheme.secondary,
        title = "Public User Portal vs. Developer Mode",
        body =
          "• User Mode (/user) is open and simple: pick your phone and region to check for safe, ready-to-download updates.\n" +
            "• Developer/Admin Mode (/developer) is locked behind your private access passcode and locks again automatically after you step away.\n" +
            "• If the Admin card is hidden on the home screen, press and hold the OTA Forge title to open it.",
      ),
      GuideItem(
        topic = GuideTopic.WORKFLOW,
        badge = "Admin • Tab 1",
        icon = Icons.Filled.Settings,
        accent = MaterialTheme.colorScheme.primary,
        title = "Setup & Security",
        body =
          "• Check your GitHub repository details (aara3936/ROMsNquery, branch main, folder releases).\n" +
            "• Save an access token with Contents Read & Write permission, then tap Test Connection to confirm you can save updates online.\n" +
            "• Update your passcode, adjust auto-lock timing, check for app updates, or share/import setup settings.",
      ),
      GuideItem(
        topic = GuideTopic.WORKFLOW,
        badge = "Admin • Tab 2",
        icon = Icons.Filled.Devices,
        accent = StatusEmerald,
        title = "Devices & Regions",
        body =
          "• Pull or push your phone list (releases/registry.json) and scan the repository to spot any missing phone or region folders.\n" +
            "• Add phone names, aliases, and supported regions before creating new updates.",
      ),
      GuideItem(
        topic = GuideTopic.WORKFLOW,
        badge = "Admin • Tab 3",
        icon = Icons.Filled.Build,
        accent = MaterialTheme.colorScheme.secondary,
        title = "Author Releases",
        body =
          "• Pick an Incremental or Full update, enter version numbers, and optionally schedule when it opens or ends.\n" +
            "• Paste a verified HTTPS download link and run Auto-Hash to calculate the exact file size and SHA-256 fingerprint.\n" +
            "• Write short, clear release notes and save drafts safely before publishing.",
      ),
      GuideItem(
        topic = GuideTopic.WORKFLOW,
        badge = "Admin • Tab 4",
        icon = Icons.Filled.RocketLaunch,
        accent = StatusAmber,
        title = "Rollout & Publish",
        body =
          "• Pick one Update Stage (Stable, Staged, Beta, or CB), set rollout groups (like 0–5% or 0–100%), and pause, expand, or stop anytime.\n" +
            "• Review changes, run safety checks, and save directly to branch main without needing GitHub Actions.",
      ),
      GuideItem(
        topic = GuideTopic.WORKFLOW,
        badge = "Admin • Tab 5",
        icon = Icons.Filled.Search,
        accent = MaterialTheme.colorScheme.primary,
        title = "Update Queries",
        body =
          "• Search every loaded update and filter by one clean Status row and one clean Stage row (Stable, Staged, Beta, CB).\n" +
            "• Sort by newest build, phone A–Z, file size, problems first, or rollout %.\n" +
            "• Edit, copy, pause, expand to the next group, or stop any update directly — plus test a phone or export CSV, JSON, and summaries.",
      ),
      GuideItem(
        topic = GuideTopic.WORKFLOW,
        badge = "Admin • Tab 6",
        icon = Icons.Filled.HealthAndSafety,
        accent = StatusEmerald,
        title = "Admin & Health",
        body =
          "• Review Beta & CB tester applications and tap Approve or Decline to control who gets test builds.\n" +
            "• Check your live Readiness Score, all-phones overview, duplicate/conflict warnings, upcoming dates, and session activity.\n" +
            "• Run safe bulk controls (pause, resume safe, next group, open to 100%) — files missing HTTPS links, size, or valid fingerprints always stay blocked.\n" +
            "• Automatic local backups are saved before every bulk change so you can restore anytime.",
      ),
      GuideItem(
        topic = GuideTopic.WORKFLOW,
        badge = "Admin • Tab 7",
        icon = Icons.Filled.AutoAwesome,
        accent = MaterialTheme.colorScheme.primary,
        title = "AI Assistant",
        body =
          "• Ask plain questions to spot missing fields, compare updated vs. pending regions, draft releases, or review download health.\n" +
            "• Live GitHub saves, destructive edits, and emergency pauses always wait for your tap to confirm first.",
      ),
      GuideItem(
        topic = GuideTopic.DEVELOPER,
        badge = "Admin • Safety",
        icon = Icons.Filled.Code,
        accent = StatusCoral,
        title = "Automatic Safety Checks & History",
        body =
          "• Every download link must use HTTPS, have a real size above 0 bytes, and carry a valid non-empty SHA-256 fingerprint — otherwise users see it safely paused.\n" +
            "• If GitHub or your connection hiccups, the app keeps showing your last verified snapshot instead of blanking out.",
      ),
      GuideItem(
        topic = GuideTopic.USER,
        badge = "User Mode • Simple",
        icon = Icons.Filled.SystemUpdate,
        accent = MaterialTheme.colorScheme.primary,
        title = "Checking for Updates",
        body =
          "• User Mode checks Stable updates automatically so the main screen stays simple and focused.\n" +
            "• Open the top-right ⋮ menu anytime for Check for updates, Early Access (if available), or Beta (when open, with a quick Application Form for developer approval).",
      ),
      GuideItem(
        topic = GuideTopic.USER,
        badge = "User Mode • Download",
        icon = Icons.Filled.CloudUpload,
        accent = StatusEmerald,
        title = "Downloading & Checking Files",
        body =
          "• Download, pause, resume, check the file fingerprint (SHA-256), and save to your Downloads folder anytime.\n" +
            "• You can also check a ZIP already on your phone or clear old cached downloads to free up space.",
      ),
      GuideItem(
        topic = GuideTopic.TROUBLESHOOT,
        badge = "Fix • GitHub & Sync",
        icon = Icons.Filled.Warning,
        accent = StatusCoral,
        title = "Fixing GitHub 401, 403, 404, 409 & Commit Errors",
        body =
          "• 401 / 403 Permission Denied: Ensure your Fine-Grained PAT has Contents: Read & Write permission and is not expired, then re-save in Setup & Security.\n" +
            "• 409 Conflict: Another commit updated the file concurrently. Tap Refresh SHA in Rollout & Publish and commit again.\n" +
            "• 404 Not Found: The releases/{device}/{region}.json manifest doesn't exist on GitHub yet. Author and commit it once to create the files automatically.\n" +
            "• Validation Blocked Commit: Confirm URL starts with https://, size > 0 bytes, and SHA-256 is 64 hex chars.",
      ),
      GuideItem(
        topic = GuideTopic.TROUBLESHOOT,
        badge = "Fix • User Portal",
        icon = Icons.Filled.Warning,
        accent = StatusAmber,
        title = "Fixing 'No Update Found' & SHA-256 Mismatches",
        body =
          "• No Update Detected: Verify Device/alias & Region match lowercase paths on GitHub, status is Active, Rollout Wave covers active devices, and OEM rules pass.\n" +
            "• SHA-256 Mismatch: Confirm the URL points directly to the binary ZIP (not an HTML page), re-run Auto-Hash URL in Author Releases, commit, and re-download.\n" +
            "• Direct Repository Commits: OTA Forge writes directly to releases/** and releases/downloads/** on main via GitHub Contents & Git Data APIs—no GitHub Actions workflows are required or triggered.",
      ),
    )

  val cleanQuery = searchQuery.trim()
  val visibleItems =
    items.filter { item ->
      val topicMatch = selectedTopic == GuideTopic.ALL || item.topic == selectedTopic
      val queryMatch =
        cleanQuery.isEmpty() ||
          item.title.contains(cleanQuery, ignoreCase = true) ||
          item.body.contains(cleanQuery, ignoreCase = true) ||
          item.badge.contains(cleanQuery, ignoreCase = true)
      topicMatch && queryMatch
    }

  val sampleManifestTemplate =
    """
    [
      {
        "release_id": "device-in-full-105",
        "device": "device",
        "region": "in",
        "channel": "stable",
        "from_incremental": "*",
        "to_incremental": "105",
        "package_type": "full",
        "status": "active",
        "rollout_slab": { "start_percent": 0, "end_percent": 100 },
        "url": "https://github.com/OWNER/REPO/releases/download/v105/rom.zip",
        "size_bytes": 104857600,
        "sha256": "0000000000000000000000000000000000000000000000000000000000000000"
      }
    ]
    """.trimIndent()

  val samplePatScopes =
    "Repository Access: Only select repositories (your OTA repo) -> Permissions: Contents (Read and write), Metadata (Read-only)."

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
      modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 680.dp),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
          ) {
            Surface(
              shape = ForgeShapeTokens.ExtraSmall,
              color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)),
              modifier = Modifier.size(42.dp),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(9.dp),
              )
            }
            Column {
              Text(
                text = "OTA Forge Guide & Help",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              )
              Text(
                text =
                  if (isDeveloperContext) "Developer Mode workflow, tools & troubleshooting"
                  else "Step-by-step instructions & troubleshooting",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          ForgeIconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("close_guide_dialog"),
          ) {
            Icon(Icons.Filled.Close, contentDescription = "Close guide")
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        ForgeTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          label = { Text("Search guide topics, errors, or fields...") },
          leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("guide_search_input"),
        )

        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          GuideTopic.entries.forEach { topic ->
            ForgeFilterChip(
              selected = selectedTopic == topic,
              onClick = { selectedTopic = topic },
              label = { Text(topic.label, style = MaterialTheme.typography.labelMedium) },
              modifier = Modifier.testTag("guide_filter_${topic.name.lowercase()}"),
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
        Spacer(modifier = Modifier.height(10.dp))

        Column(
          modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (onJumpToDeveloperSection != null || onCheckAppUpdate != null) {
            LiquidGlassSurface(
              shape = ForgeShapeTokens.Medium,
              cornerRadius = ForgeCornerRadius.Medium,
              glowColor = MaterialTheme.colorScheme.primary,
              contentPadding = 14.dp,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                  text = "Quick Actions & Copyable Templates",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                if (onJumpToDeveloperSection != null) {
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    DeveloperSection.entries.forEach { sec ->
                      ForgeOutlinedButton(
                        onClick = {
                          onDismiss()
                          onJumpToDeveloperSection(sec)
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("guide_jump_${sec.name.lowercase()}"),
                      ) {
                        Text("Jump: ${sec.navLabel}")
                      }
                    }
                  }
                }
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  ForgeOutlinedButton(
                    onClick = {
                      clipboard.setText(AnnotatedString(sampleManifestTemplate))
                      onCopied("Copied starter manifest JSON")
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("guide_copy_manifest_template"),
                  ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy Manifest Template")
                  }
                  ForgeOutlinedButton(
                    onClick = {
                      clipboard.setText(AnnotatedString(samplePatScopes))
                      onCopied("Copied Fine-Grained PAT scopes")
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("guide_copy_pat_scopes"),
                  ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy PAT Scopes")
                  }
                  if (onCheckAppUpdate != null) {
                    ForgeOutlinedButton(
                      onClick = {
                        onDismiss()
                        onCheckAppUpdate()
                      },
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                      modifier = Modifier.testTag("guide_check_app_update"),
                    ) {
                      Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(14.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("Check App Update")
                    }
                  }
                }
              }
            }
          }

          if (visibleItems.isEmpty()) {
            Text(
              text = "No guide topics match '$searchQuery'. Clear the search filter to view all help cards.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(8.dp),
            )
          } else {
            visibleItems.forEach { item ->
              GuideStepRow(
                badge = item.badge,
                icon = item.icon,
                accent = item.accent,
                title = item.title,
                body = item.body,
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))
        ForgeButton(
          onClick = onDismiss,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("Close Guide")
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuideStepRow(
  badge: String,
  icon: ImageVector,
  accent: Color,
  title: String,
  body: String,
) {
  LiquidGlassSurface(
    shape = ForgeShapeTokens.Medium,
    cornerRadius = ForgeCornerRadius.Medium,
    glowColor = accent,
    accentHighlighted = true,
    contentPadding = 14.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Surface(
        shape = ForgeShapeTokens.ExtraSmall,
        color = accent.copy(alpha = 0.16f),
        modifier = Modifier.size(34.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.padding(7.dp),
        )
      }
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          StatusBadge(text = badge, color = accent)
        }
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = body,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
