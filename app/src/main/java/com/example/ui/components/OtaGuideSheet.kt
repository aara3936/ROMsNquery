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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
 * Dedicated searchable Guide & Help center covering User Portal usage,
 * Developer Mode 4-tab workflow, and GitHub/OTA troubleshooting.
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
          "• User Portal (/user) is open and read-only for checking updates, downloading ROMs, and verifying SHA-256 checksums.\n" +
            "• Developer Mode (/developer) is protected by your SHA-256 PIN (default 246810, or your custom rotated PIN) with configurable inactivity auto-lock.\n" +
            "• If the Developer Mode card is hidden in Setup & Security, press and hold the OTA Forge brand header on the home screen to unlock it.",
      ),
      GuideItem(
        topic = GuideTopic.WORKFLOW,
        badge = "Developer • Tab 1",
        icon = Icons.Filled.Settings,
        accent = MaterialTheme.colorScheme.primary,
        title = "Setup & Security",
        body =
          "• Verify GitHub Owner, Repository (aara3936/ROMsNquery), Branch (main), and Data Root (releases).\n" +
            "• Save a Fine-Grained Personal Access Token (PAT) with Contents: Read & Write (encrypted via Android Keystore) and run Test Connection to view push rights & API rate limits.\n" +
            "• Rotate your Developer PIN, adjust inactivity auto-lock, check app self-updates (latest-apk), or export/import sanitized config.",
      ),
      GuideItem(
        topic = GuideTopic.WORKFLOW,
        badge = "Developer • Tab 2",
        icon = Icons.Filled.Devices,
        accent = StatusEmerald,
        title = "Devices & Regions",
        body =
          "• Pull or Push releases/registry.json and run Scan Repository (releases/) to discover unlisted device folders or orphan region files on GitHub.\n" +
            "• Configure device profiles including codename, aliases, A/B Virtual vs A-only partition notes, dynamic partitions, and default Carrier SKU / Hardware Rev / NV ID / Bootloader policy.\n" +
            "• Manage active regions and choose one or multiple target regions (with optional per-region URL/size/SHA overrides) before authoring.",
      ),
      GuideItem(
        topic = GuideTopic.WORKFLOW,
        badge = "Developer • Tab 3",
        icon = Icons.Filled.Build,
        accent = MaterialTheme.colorScheme.secondary,
        title = "Author Releases",
        body =
          "• Choose Incremental OTA or Full ROM, set From/To build versions, Min Required Incremental, Force Full ROM fallback, and optional publish_at / expires_at ISO-8601 windows.\n" +
            "• Paste the direct HTTPS artifact link (plus optional mirrors) and run Auto-Hash URL / Hash Local ZIP—or upload binaries directly to GitHub Releases.\n" +
            "• Add categorized changelogs, check the Upgrade Path & Delta Chain Check, and save safely into local Staged Drafts without publishing live.",
      ),
      GuideItem(
        topic = GuideTopic.WORKFLOW,
        badge = "Developer • Tab 4",
        icon = Icons.Filled.RocketLaunch,
        accent = StatusAmber,
        title = "Rollout & Publish",
        body =
          "• Review Fleet Rollout KPIs and Opt-In Telemetry, pick Release Channel and Wave Window presets (0–5%, 5–25%, 25–50%, 50–100%, 0–100%), and run the Eligibility Simulator.\n" +
            "• Inspect the Diff Preview & Raw JSON Editor, validate schema rules, and commit single or multiple staged manifests atomically with [skip ci].\n" +
            "• Promote rollout waves, pause/resume, revert from GitHub Commit History, or trigger Emergency Kill-Switch—including halting a build across all active regions in one tap.",
      ),
      GuideItem(
        topic = GuideTopic.WORKFLOW,
        badge = "Developer • Tab 5",
        icon = Icons.Filled.AutoAwesome,
        accent = MaterialTheme.colorScheme.primary,
        title = "AI Assistant & Gemini API Key",
        body =
          "• Get a Gemini API key from Google AI Studio (aistudio.google.com -> Get API key), paste it in AI Assistant or Setup & Security, and tap Save & Test.\n" +
            "• Use natural language to audit missing fields, compare updated vs. pending regions, edit devices/regions/drafts, check download counts, and save persistent team schedules & reminders.\n" +
            "• Destructive edits, live GitHub commits, and emergency halts always pause for your explicit Confirm & Execute approval.",
      ),
      GuideItem(
        topic = GuideTopic.DEVELOPER,
        badge = "Developer • Controls",
        icon = Icons.Filled.Code,
        accent = StatusCoral,
        title = "Live Rollout Safeguards & Kill-Switch",
        body =
          "• Expand Wave / Promote increments staged waves cleanly without re-authoring artifact links.\n" +
            "• Multi-Region Emergency Halt scans active regions on GitHub for a matching build/release ID and marks every active entry HALTED in a single atomic commit.\n" +
            "• Commit History fetches recent commits for any path so you can inspect historical JSON or stage a one-tap snapshot revert.",
      ),
      GuideItem(
        topic = GuideTopic.USER,
        badge = "User Portal • Check",
        icon = Icons.Filled.SystemUpdate,
        accent = MaterialTheme.colorScheme.primary,
        title = "Checking for Updates & Reading States",
        body =
          "• Select your Device, Region, Current Build ID, and optional Channel, then tap Check for Update.\n" +
            "• States: Update Available (ready to download), Mandatory (critical security), Scheduled (live countdown), Staged Rollout (rolling out in waves—your bucket isn't active yet), Halted, or Up to Date.\n" +
            "• Open Compatibility & Filters to inspect OEM checks or turn on Wi-Fi background alerts.",
      ),
      GuideItem(
        topic = GuideTopic.USER,
        badge = "User Portal • Download",
        icon = Icons.Filled.CloudUpload,
        accent = StatusEmerald,
        title = "Downloading, Verifying SHA-256 & Cleanup",
        body =
          "• Incremental OTA and Full ROM cards download, pause, resume, verify SHA-256, and export to Downloads independently.\n" +
            "• Tap Verify SHA-256 after download—or Verify Local File for any ZIP already on your device—to confirm the 64-char hash.\n" +
            "• Manage or remove cached ZIPs anytime from the Local Package Storage panel.",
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
            "• 404 Not Found: The releases/{device}/{region}.json manifest doesn't exist on GitHub yet. Author and commit it once to create the file automatically.\n" +
            "• Validation Blocked Commit: Confirm URL starts with https://, size > 0 bytes, and SHA-256 is 64 hex chars.",
      ),
      GuideItem(
        topic = GuideTopic.TROUBLESHOOT,
        badge = "Fix • User Portal",
        icon = Icons.Filled.Warning,
        accent = StatusAmber,
        title = "Fixing 'No Update Found' & SHA-256 Mismatches",
        body =
          "• No Update Detected: Verify Device/alias & Region match lowercase paths on GitHub, status is Active, From Build matches (or Full ROM * exists), Rollout Wave covers your bucket (0–99), and OEM rules pass.\n" +
            "• SHA-256 Mismatch: Confirm the URL points directly to the binary ZIP (not an HTML page), re-run Auto-Hash URL in Author Releases, commit, and re-download.\n" +
            "• Direct Repository Commits: OTA Forge writes directly to releases/** on main via GitHub Contents & Git Data APIs (with [skip ci])—no GitHub Actions workflows are required or triggered.",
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
      shape = RoundedCornerShape(20.dp),
      cornerRadius = 20.dp,
      glowColor = MaterialTheme.colorScheme.primary,
      accentHighlighted = true,
      contentPadding = 18.dp,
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
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)),
              modifier = Modifier.size(40.dp),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(8.dp),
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
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(48.dp).testTag("close_guide_dialog"),
          ) {
            Icon(Icons.Filled.Close, contentDescription = "Close guide")
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          label = { Text("Search guide topics, errors, or fields...") },
          leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("guide_search_input"),
        )

        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          GuideTopic.entries.forEach { topic ->
            FilterChip(
              selected = selectedTopic == topic,
              onClick = { selectedTopic = topic },
              label = { Text(topic.label, style = MaterialTheme.typography.labelMedium) },
              modifier = Modifier.testTag("guide_filter_${topic.name.lowercase()}"),
            )
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.30f))
        Spacer(modifier = Modifier.height(10.dp))

        Column(
          modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (onJumpToDeveloperSection != null || onCheckAppUpdate != null) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = "Quick Actions & Copyable Templates",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                if (onJumpToDeveloperSection != null) {
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    DeveloperSection.entries.forEach { sec ->
                      OutlinedButton(
                        onClick = {
                          onDismiss()
                          onJumpToDeveloperSection(sec)
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.height(40.dp).testTag("guide_jump_${sec.name.lowercase()}"),
                      ) {
                        Text("Jump: ${sec.navLabel}")
                      }
                    }
                  }
                }
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  OutlinedButton(
                    onClick = {
                      clipboard.setText(AnnotatedString(sampleManifestTemplate))
                      onCopied("Copied starter manifest JSON")
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.height(40.dp).testTag("guide_copy_manifest_template"),
                  ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy Manifest Template")
                  }
                  OutlinedButton(
                    onClick = {
                      clipboard.setText(AnnotatedString(samplePatScopes))
                      onCopied("Copied Fine-Grained PAT scopes")
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.height(40.dp).testTag("guide_copy_pat_scopes"),
                  ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy PAT Scopes")
                  }
                  if (onCheckAppUpdate != null) {
                    OutlinedButton(
                      onClick = {
                        onDismiss()
                        onCheckAppUpdate()
                      },
                      shape = RoundedCornerShape(10.dp),
                      contentPadding = PaddingValues(horizontal = 10.dp),
                      modifier = Modifier.height(40.dp).testTag("guide_check_app_update"),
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

        Spacer(modifier = Modifier.height(12.dp))
        Button(
          onClick = onDismiss,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp),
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
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = accent.copy(alpha = 0.08f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.16f),
        modifier = Modifier.size(32.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.padding(6.dp),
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
