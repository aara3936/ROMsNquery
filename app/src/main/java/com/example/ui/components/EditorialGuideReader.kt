package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.OtaV5Version
import com.example.ui.DeveloperSection
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.TABULAR_NUMBERS

/**
 * Isolated editorial design tokens for the rebuilt Required Reading reader.
 * Completely independent from legacy LiquidGlassSurface / GuideStepRow wrappers.
 */
@Immutable
private data class EditorialReaderPalette(
  val paperBg: Color,
  val mastheadBg: Color,
  val sheetSurface: Color,
  val ruleLine: Color,
  val inkPrimary: Color,
  val inkSecondary: Color,
  val accent: Color,
  val onAccent: Color,
  val chipSelectedBg: Color,
  val chipIdleBg: Color,
  val progressTrack: Color,
)

private object EditorialReaderTokens {
  val ReaderShape = RoundedCornerShape(16.dp)
  val ChapterCardShape = RoundedCornerShape(12.dp)
  val PillShape = RoundedCornerShape(999.dp)
  val ActionShape = RoundedCornerShape(10.dp)

  fun paletteFor(isDark: Boolean): EditorialReaderPalette =
    if (isDark) {
      EditorialReaderPalette(
        paperBg = Color(0xFF0B111E),
        mastheadBg = Color(0xFF0F172A),
        sheetSurface = Color(0xFF131C31),
        ruleLine = Color(0xFF25324C),
        inkPrimary = Color(0xFFF1F5F9),
        inkSecondary = Color(0xFFB4C2D6),
        accent = Color(0xFF38BDF8),
        onAccent = Color(0xFF061321),
        chipSelectedBg = Color(0xFF38BDF8).copy(alpha = 0.18f),
        chipIdleBg = Color(0xFF162038),
        progressTrack = Color(0xFF1E293B),
      )
    } else {
      EditorialReaderPalette(
        paperBg = Color(0xFFFAFBFD),
        mastheadBg = Color(0xFFFFFFFF),
        sheetSurface = Color(0xFFF3F6FA),
        ruleLine = Color(0xFFD5DFEC),
        inkPrimary = Color(0xFF0F172A),
        inkSecondary = Color(0xFF475569),
        accent = Color(0xFF0284C7),
        onAccent = Color(0xFFFFFFFF),
        chipSelectedBg = Color(0xFF0284C7).copy(alpha = 0.12f),
        chipIdleBg = Color(0xFFEEF2F7),
        progressTrack = Color(0xFFDCE5F0),
      )
    }
}

private enum class EditorialChapterTopic(val label: String, val tagSuffix: String) {
  ALL("All", "all"),
  WORKFLOW("Workflow", "workflow"),
  DEVELOPER("Developer", "developer"),
  USER("User Portal", "user"),
  TROUBLESHOOT("Fixes", "troubleshoot"),
}

private data class EditorialChapter(
  val number: String,
  val topic: EditorialChapterTopic,
  val kicker: String,
  val accent: Color,
  val title: String,
  val summary: String,
  val points: List<String>,
)

/**
 * Rebuilt Required Reading editorial reader dialog.
 * Keeps the OtaGuideDialog function signature stable for MainActivity callers.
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
  val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val palette = remember(isDark) { EditorialReaderTokens.paletteFor(isDark) }
  val clipboard = LocalClipboardManager.current

  var selectedTopic by remember(isDeveloperContext) { mutableStateOf(EditorialChapterTopic.ALL) }
  var searchQuery by remember { mutableStateOf("") }
  val scrollState = rememberScrollState()

  val readProgress by remember {
    derivedStateOf {
      val max = scrollState.maxValue
      if (max <= 0) 1f else (scrollState.value.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }
  }
  val readPercent = (readProgress * 100f).toInt().coerceIn(0, 100)

  val chapters = remember(palette.accent) {
    listOf(
      EditorialChapter(
        number = "01",
        topic = EditorialChapterTopic.DEVELOPER,
        kicker = "PORTALS & SECURITY",
        accent = palette.accent,
        title = "Public User Portal vs. Developer Workspace",
        summary = "Two isolated surfaces keep everyday updates simple while protecting publishing controls.",
        points = listOf(
          "User Portal stays open and PAT-free: select your device and region to check, verify, and download builds.",
          "Developer Workspace stays behind your access passcode and locks automatically when you step away.",
          "Long-press the app title on the entry screen if the Developer Workspace card is hidden.",
        ),
      ),
      EditorialChapter(
        number = "02",
        topic = EditorialChapterTopic.WORKFLOW,
        kicker = "SYNC • WORKSPACE 1",
        accent = palette.accent,
        title = "Setup, Read-Only Mode & Sync",
        summary = "Configure repository details and check connection status without blocking user downloads.",
        points = listOf(
          "Verify your configured target repository, branch, and release folder before publishing updates.",
          "With no personal access token set, Developer mode clearly displays Read-Only and lets you Export (N) JSON patches.",
          "Update your passcode, auto-lock timer, app update checks, or import/export workspace profiles anytime.",
        ),
      ),
      EditorialChapter(
        number = "03",
        topic = EditorialChapterTopic.WORKFLOW,
        kicker = "PROFILES • WORKSPACE 2",
        accent = StatusEmerald,
        title = "Devices, Regions & Tombstones",
        summary = "Keep device profiles and regional folders synchronized cleanly with zero zombie entries.",
        points = listOf(
          "Pull or push device profiles and scan for missing fallback or region files before building releases.",
          "Define display names, lowercase codenames, aliases, and supported regions in one structured list.",
          "Permanent deletions write persistent tombstones so background refreshes never resurrect removed records.",
        ),
      ),
      EditorialChapter(
        number = "04",
        topic = EditorialChapterTopic.WORKFLOW,
        kicker = "BUILD • WORKSPACE 3",
        accent = Color(0xFF818CF8),
        title = "Authoring Release Packages",
        summary = "Prepare Incremental or Full packages with verified HTTPS links and SHA-256 checksums.",
        points = listOf(
          "Choose package type, increment version numbers, and optionally configure rollout open or end windows.",
          "Paste a direct HTTPS binary URL and run Auto-Hash to populate exact byte size and SHA-256 digest.",
          "Save drafts safely with clear release notes before moving builds into the Release Queue.",
        ),
      ),
      EditorialChapter(
        number = "05",
        topic = EditorialChapterTopic.WORKFLOW,
        kicker = "RELEASE QUEUE • WORKSPACE 4",
        accent = StatusAmber,
        title = "Rollout Waves & Direct Publishing",
        summary = "Control Stable, Early Access, and Closed Beta distribution waves safely.",
        points = listOf(
          "Assign one clear track and rollout slab (for example 0–5% or 0–100%), with instant pause or stop controls.",
          "Inspect the unified publish blocker check before committing so invalid builds never reach users.",
          "Commits write directly to your configured branch with zero required CI workflows.",
        ),
      ),
      EditorialChapter(
        number = "06",
        topic = EditorialChapterTopic.WORKFLOW,
        kicker = "SEARCH • WORKSPACE 5",
        accent = palette.accent,
        title = "Querying & Comparing Updates",
        summary = "Filter every loaded package by status, track, device, size, or readiness problems.",
        points = listOf(
          "Sort by newest build, device A–Z, file size, problems first, or rollout percentage.",
          "Edit, duplicate, pause, expand to the next rollout slab, or simulate a device lookup directly.",
          "Export clean CSV, JSON, or summary snapshots for review outside the app.",
        ),
      ),
      EditorialChapter(
        number = "07",
        topic = EditorialChapterTopic.WORKFLOW,
        kicker = "BETA GATE • WORKSPACE 6",
        accent = StatusEmerald,
        title = "Beta Gate & Readiness Health",
        summary = "Manage tester applications, mutually exclusive Closed Beta modes, and bulk actions.",
        points = listOf(
          "Switch cleanly between Open CB and Application-Gated CB with clear confirmation before changing access.",
          "Approve, reject, or delete tester requests and inspect your live Readiness Score and conflict warnings.",
          "Automatic local backups run before bulk actions; packages missing HTTPS URLs, size, or SHA-256 stay blocked.",
        ),
      ),
      EditorialChapter(
        number = "08",
        topic = EditorialChapterTopic.WORKFLOW,
        kicker = "LOGS & ASSISTANT • WORKSPACE 7",
        accent = Color(0xFF818CF8),
        title = "Masked Diagnostics & Release Assistant",
        summary = "Review root-cause verdicts inside Developer Workspace while keeping secrets redacted.",
        points = listOf(
          "Inspect ETag status, rate-limit headers, root-cause verdicts, and masked log exports solely in Developer mode.",
          "Use the release assistant to spot missing fields, compare region parity, or draft release notes.",
          "Live writes, destructive edits, and emergency pauses always wait for explicit confirmation.",
        ),
      ),
      EditorialChapter(
        number = "09",
        topic = EditorialChapterTopic.DEVELOPER,
        kicker = "SAFETY ARCHITECTURE",
        accent = StatusCoral,
        title = "Automatic Integrity Gates & Offline Snapshots",
        summary = "Safety checks fail closed so corrupted or incomplete files cannot be installed.",
        points = listOf(
          "Every downloadable asset requires an HTTPS URL, byte size above zero, and a 64-character SHA-256 hex digest.",
          "When connectivity drops or API rate limits trigger, the last verified snapshot stays readable offline.",
        ),
      ),
      EditorialChapter(
        number = "10",
        topic = EditorialChapterTopic.USER,
        kicker = "USER GUIDE • TRACKS",
        accent = palette.accent,
        title = "Checking Updates & Switching Tracks",
        summary = "User Portal defaults to Stable and alerts you cleanly when another track is active.",
        points = listOf(
          "Stable checks run automatically once your device and region are configured.",
          "Use the top-right overflow menu to inspect Early Access or Closed Beta when published.",
          "If your current track has no visible release while another track does, use the inline Switch Track banner.",
        ),
      ),
      EditorialChapter(
        number = "11",
        topic = EditorialChapterTopic.USER,
        kicker = "USER GUIDE • DOWNLOADS",
        accent = StatusEmerald,
        title = "Downloading, 30% Battery Floor & SHA-256",
        summary = "Unified protection guards every download, checksum verification, and local ZIP check.",
        points = listOf(
          "Keep battery charge at or above 30% before starting installation.",
          "Pause, resume, verify SHA-256, export to Downloads, or inspect an existing ZIP already stored on the phone.",
          "Clear cached local packages anytime from the storage section inside Download & History.",
        ),
      ),
      EditorialChapter(
        number = "12",
        topic = EditorialChapterTopic.TROUBLESHOOT,
        kicker = "TROUBLESHOOTING • SYNC",
        accent = StatusCoral,
        title = "Resolving 401, 403, 404 & 409 Errors",
        summary = "Targeted fixes for the most common authenticated write and conflict responses.",
        points = listOf(
          "401 / 403 Denied: confirm your fine-grained token is unexpired with Contents Read & Write permission.",
          "409 Conflict: another update landed first—refresh SHA in Release Queue and retry your commit.",
          "404 Missing File: author and publish the initial device/region manifest once to initialize the target path.",
        ),
      ),
      EditorialChapter(
        number = "13",
        topic = EditorialChapterTopic.TROUBLESHOOT,
        kicker = "TROUBLESHOOTING • USER PORTAL",
        accent = StatusAmber,
        title = "Resolving 'No Update Found' & Hash Mismatches",
        summary = "Check track alignment, rollout slabs, and direct binary links.",
        points = listOf(
          "Verify lowercase device/alias and region values, active release status, and rollout slab coverage.",
          "Confirm fallback manifests exist when using regional fallbacks or alternate tracks.",
          "If SHA-256 fails, ensure the URL points directly to the ZIP binary, re-run Auto-Hash, publish, and re-download.",
        ),
      ),
    )
  }

  val cleanQuery = searchQuery.trim()
  val visibleChapters = remember(chapters, selectedTopic, cleanQuery) {
    chapters.filter { ch ->
      val topicMatch = selectedTopic == EditorialChapterTopic.ALL || ch.topic == selectedTopic
      val queryMatch =
        cleanQuery.isEmpty() ||
          ch.title.contains(cleanQuery, ignoreCase = true) ||
          ch.summary.contains(cleanQuery, ignoreCase = true) ||
          ch.kicker.contains(cleanQuery, ignoreCase = true) ||
          ch.points.any { it.contains(cleanQuery, ignoreCase = true) }
      topicMatch && queryMatch
    }
  }

  val sampleManifestTemplate = remember {
    """
    [
      {
        "release_id": "device-region-full-105",
        "device": "device",
        "region": "global",
        "channel": "stable",
        "from_incremental": "*",
        "to_incremental": "105",
        "package_type": "full",
        "status": "active",
        "rollout_slab": { "start_percent": 0, "end_percent": 100 },
        "url": "https://example.org/releases/rom.zip",
        "size_bytes": 104857600,
        "sha256": "0000000000000000000000000000000000000000000000000000000000000000"
      }
    ]
    """.trimIndent()
  }
  val samplePatScopes = remember {
    "Repository Access: Only select repositories -> Permissions: Contents (Read and write), Metadata (Read-only)."
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .safeDrawingPadding()
          .imePadding()
          .padding(horizontal = 14.dp, vertical = 12.dp),
      contentAlignment = Alignment.Center,
    ) {
      Surface(
        shape = EditorialReaderTokens.ReaderShape,
        color = palette.paperBg,
        contentColor = palette.inkPrimary,
        border = BorderStroke(1.dp, palette.ruleLine),
        shadowElevation = 18.dp,
        modifier =
          Modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth()
            .fillMaxHeight(0.92f)
            .testTag("editorial_guide_reader"),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          // ── Pinned Editorial Masthead ──────────────────────────────────────────
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .background(palette.mastheadBg)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.Top,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
              ) {
                Box(
                  modifier =
                    Modifier
                      .size(40.dp)
                      .clip(EditorialReaderTokens.ActionShape)
                      .background(palette.accent.copy(alpha = 0.14f))
                      .border(1.dp, palette.accent.copy(alpha = 0.36f), EditorialReaderTokens.ActionShape),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp),
                  )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = "REQUIRED READING · ${OtaV5Version.RELEASE_LABEL}",
                    style =
                      MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.9.sp,
                        fontFeatureSettings = TABULAR_NUMBERS,
                      ),
                    color = palette.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = if (isDeveloperContext) "Workspace Field Manual" else "Update Safety Handbook",
                    style =
                      MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp,
                        lineHeight = 26.sp,
                      ),
                    color = palette.inkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }

              IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_guide_dialog"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Close,
                  contentDescription = "Close guide",
                  tint = palette.inkSecondary,
                )
              }
            }

            // Reading Progress Indicator
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              LinearProgressIndicator(
                progress = { readProgress },
                color = palette.accent,
                trackColor = palette.progressTrack,
                strokeCap = StrokeCap.Round,
                modifier =
                  Modifier
                    .weight(1f)
                    .height(5.dp)
                    .clip(EditorialReaderTokens.PillShape)
                    .testTag("editorial_reading_progress_bar"),
              )
              Text(
                text = "$readPercent% read",
                style =
                  MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontFeatureSettings = TABULAR_NUMBERS,
                  ),
                color = palette.inkSecondary,
                maxLines = 1,
                softWrap = false,
              )
            }
          }

          HorizontalDivider(color = palette.ruleLine, thickness = 1.dp)

          // ── Editorial Scroll Body ──────────────────────────────────────────────
          Column(
            modifier =
              Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            // Search & Chapter Filter Bar
            OutlinedTextField(
              value = searchQuery,
              onValueChange = { searchQuery = it },
              placeholder = {
                Text(
                  text = "Search chapters, error codes, or safety rules...",
                  color = palette.inkSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              },
              leadingIcon = {
                Icon(
                  imageVector = Icons.Filled.Search,
                  contentDescription = null,
                  tint = palette.inkSecondary,
                )
              },
              singleLine = true,
              shape = EditorialReaderTokens.ActionShape,
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedContainerColor = palette.sheetSurface,
                  unfocusedContainerColor = palette.sheetSurface,
                  focusedBorderColor = palette.accent,
                  unfocusedBorderColor = palette.ruleLine,
                  focusedTextColor = palette.inkPrimary,
                  unfocusedTextColor = palette.inkPrimary,
                  cursorColor = palette.accent,
                ),
              modifier = Modifier.fillMaxWidth().testTag("guide_search_input"),
            )

            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              EditorialChapterTopic.entries.forEach { topic ->
                val selected = selectedTopic == topic
                Box(
                  modifier =
                    Modifier
                      .clip(EditorialReaderTokens.PillShape)
                      .background(if (selected) palette.chipSelectedBg else palette.chipIdleBg)
                      .border(
                        width = 1.dp,
                        color = if (selected) palette.accent else palette.ruleLine,
                        shape = EditorialReaderTokens.PillShape,
                      )
                      .clickable { selectedTopic = topic }
                      .padding(horizontal = 14.dp, vertical = 12.dp)
                      .testTag("guide_filter_${topic.tagSuffix}"),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = topic.label,
                    style =
                      MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                      ),
                    color = if (selected) palette.accent else palette.inkPrimary,
                    maxLines = 1,
                    softWrap = false,
                  )
                }
              }
            }

            // Quick Actions & Copyable Reference Sheet
            if (onJumpToDeveloperSection != null || onCheckAppUpdate != null) {
              EditorialReferenceSheet(
                palette = palette,
                onJumpToDeveloperSection = onJumpToDeveloperSection?.let { jump ->
                  { sec ->
                    onDismiss()
                    jump(sec)
                  }
                },
                onCheckAppUpdate = onCheckAppUpdate?.let { check ->
                  {
                    onDismiss()
                    check()
                  }
                },
                onCopyManifest = {
                  clipboard.setText(AnnotatedString(sampleManifestTemplate))
                  onCopied("Copied starter manifest JSON")
                },
                onCopyPatScopes = {
                  clipboard.setText(AnnotatedString(samplePatScopes))
                  onCopied("Copied fine-grained token scopes")
                },
              )
            }

            // Editorial Chapters Index Count
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "CHAPTERS",
                style =
                  MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    letterSpacing = 1.1.sp,
                  ),
                color = palette.inkSecondary,
              )
              Text(
                text = "${visibleChapters.size} of ${chapters.size} shown",
                style =
                  MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontFeatureSettings = TABULAR_NUMBERS,
                  ),
                color = palette.inkSecondary,
              )
            }

            if (visibleChapters.isEmpty()) {
              Surface(
                shape = EditorialReaderTokens.ChapterCardShape,
                color = palette.sheetSurface,
                border = BorderStroke(1.dp, palette.ruleLine),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = "No chapters match \"$searchQuery\". Clear your search or switch to All.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = palette.inkSecondary,
                  modifier = Modifier.padding(18.dp),
                )
              }
            } else {
              Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                visibleChapters.forEach { chapter ->
                  EditorialChapterBlock(chapter = chapter, palette = palette)
                }
              }
            }

            Spacer(modifier = Modifier.height(6.dp))
          }

          // ── Pinned Editorial Footer ────────────────────────────────────────────
          HorizontalDivider(color = palette.ruleLine, thickness = 1.dp)
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .background(palette.mastheadBg)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text =
                if (readPercent >= 96) "All chapters reviewed"
                else "${visibleChapters.size} chapters • Scroll to read",
              style = MaterialTheme.typography.labelMedium,
              color = if (readPercent >= 96) StatusEmerald else palette.inkSecondary,
              modifier = Modifier.weight(1f).padding(end = 12.dp),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Button(
              onClick = onDismiss,
              shape = EditorialReaderTokens.ActionShape,
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = palette.accent,
                  contentColor = palette.onAccent,
                ),
              contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            ) {
              Text(
                text = "Done Reading",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorialReferenceSheet(
  palette: EditorialReaderPalette,
  onJumpToDeveloperSection: ((DeveloperSection) -> Unit)?,
  onCheckAppUpdate: (() -> Unit)?,
  onCopyManifest: () -> Unit,
  onCopyPatScopes: () -> Unit,
) {
  Surface(
    shape = EditorialReaderTokens.ChapterCardShape,
    color = palette.sheetSurface,
    border = BorderStroke(1.dp, palette.ruleLine),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "QUICK REFERENCE & TEMPLATES",
        style =
          MaterialTheme.typography.labelSmall.copy(
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
          ),
        color = palette.accent,
      )
      if (onJumpToDeveloperSection != null) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          DeveloperSection.entries.forEach { sec ->
            OutlinedButton(
              onClick = { onJumpToDeveloperSection(sec) },
              shape = EditorialReaderTokens.ActionShape,
              border = BorderStroke(1.dp, palette.ruleLine),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
              modifier = Modifier.testTag("guide_jump_${sec.name.lowercase()}"),
            ) {
              Text(
                text = sec.navLabel,
                style = MaterialTheme.typography.labelMedium,
                color = palette.inkPrimary,
                maxLines = 1,
                softWrap = false,
              )
            }
          }
        }
      }
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onCopyManifest,
          shape = EditorialReaderTokens.ActionShape,
          border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          modifier = Modifier.testTag("guide_copy_manifest_template"),
        ) {
          Icon(
            Icons.Filled.ContentCopy,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(15.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Manifest Template", color = palette.inkPrimary, maxLines = 1, softWrap = false)
        }
        OutlinedButton(
          onClick = onCopyPatScopes,
          shape = EditorialReaderTokens.ActionShape,
          border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          modifier = Modifier.testTag("guide_copy_pat_scopes"),
        ) {
          Icon(
            Icons.Filled.ContentCopy,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(15.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Token Scopes", color = palette.inkPrimary, maxLines = 1, softWrap = false)
        }
        if (onCheckAppUpdate != null) {
          OutlinedButton(
            onClick = onCheckAppUpdate,
            shape = EditorialReaderTokens.ActionShape,
            border = BorderStroke(1.dp, palette.ruleLine),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier.testTag("guide_check_app_update"),
          ) {
            Icon(
              Icons.Filled.SystemUpdate,
              contentDescription = null,
              tint = palette.accent,
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Check App Update", color = palette.inkPrimary, maxLines = 1, softWrap = false)
          }
        }
      }
    }
  }
}

@Composable
private fun EditorialChapterBlock(
  chapter: EditorialChapter,
  palette: EditorialReaderPalette,
) {
  Surface(
    shape = EditorialReaderTokens.ChapterCardShape,
    color = palette.sheetSurface,
    border = BorderStroke(1.dp, palette.ruleLine),
    modifier = Modifier.fillMaxWidth().testTag("editorial_chapter_${chapter.number}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = chapter.number,
          style =
            MaterialTheme.typography.titleMedium.copy(
              fontFamily = MonoFontFamily,
              fontWeight = FontWeight.Bold,
              fontFeatureSettings = TABULAR_NUMBERS,
            ),
          color = chapter.accent,
        )
        Box(
          modifier =
            Modifier
              .width(1.dp)
              .height(14.dp)
              .background(palette.ruleLine),
        )
        Text(
          text = chapter.kicker,
          style =
            MaterialTheme.typography.labelSmall.copy(
              fontFamily = MonoFontFamily,
              fontWeight = FontWeight.SemiBold,
              letterSpacing = 0.7.sp,
            ),
          color = palette.inkSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Text(
        text = chapter.title,
        style =
          MaterialTheme.typography.titleMedium.copy(
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.Bold,
          ),
        color = palette.inkPrimary,
      )

      Text(
        text = chapter.summary,
        style = MaterialTheme.typography.bodyMedium,
        color = palette.inkSecondary,
      )

      HorizontalDivider(color = palette.ruleLine.copy(alpha = 0.7f), thickness = 1.dp)

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        chapter.points.forEach { point ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Box(
              modifier =
                Modifier
                  .padding(top = 8.dp)
                  .size(5.dp)
                  .clip(EditorialReaderTokens.PillShape)
                  .background(chapter.accent),
            )
            Text(
              text = point,
              style = MaterialTheme.typography.bodySmall,
              color = palette.inkPrimary.copy(alpha = 0.90f),
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }
}
