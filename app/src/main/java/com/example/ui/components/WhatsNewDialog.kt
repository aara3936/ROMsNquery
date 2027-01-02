package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.OtaV5Version
import com.example.ui.NextOsUiState
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.adaptiveSemanticInk
import com.example.ui.theme.forgeSnappySpring

data class WhatsNewEntry(
  val version: String,
  val title: String,
  val badge: String,
  val accent: Color,
  val highlights: List<String>,
)

object AppChangelog {
  val entries: List<WhatsNewEntry> =
    listOf(
      WhatsNewEntry(
        version = OtaV5Version.RELEASE_LABEL,
        title = "NextOS Prism Glass 1.2.0-canary.3",
        badge = "BUILD 122",
        accent = Color(0xFF2DD4BF),
        highlights =
          listOf(
            "Developer Mode defaults directly to GitHub Setup with a streamlined 4-tab layout (Setup, Devices, Releases, Tools) and no stacked navigation bars.",
            "Live Staged Rollout batch progress: view the active wave percentage, device bucket inclusion, and next scheduled expansion time directly in the updater.",
            "Hardened link and redirect checks: strict HTTPS sanitization, HTTPS-to-HTTP downgrade blocking, and clean MediaStore failure cleanup.",
            "Build-time PBKDF2-SHA256 verification accepts both hex and strict Base64 hashes with clear missing vs. invalid diagnostics (no bypasses).",
          ),
      ),
      WhatsNewEntry(
        version = "1.2.0-canary.2",
        title = "NextOS GlassOS 1.2.0-canary.2",
        badge = "BUILD 121",
        accent = Color(0xFF34D399),
        highlights =
          listOf(
            "Consistent BuildConfig & CI auth keys: unified NEXTOS_DEV_CODE_HASH and NEXTOS_DEV_RECOVERY_HASH across build-apk.yml, Gradle BuildConfig, and DeveloperAccessConfig.",
            "Fail-closed Developer Mode: opens PIN verification UI when NEXTOS_DEV_CODE_HASH is provisioned, and shows explicit UNPROVISIONED LOCKED state only when missing or invalid.",
            "Zero bypasses: removed first-time PIN setup (TOFU), plaintext default passcodes, and biometric/screen-lock bypasses; kept constant-time salted PBKDF2-SHA256 verification.",
            "Updated internal versionCode to 121 and external SemVer version to 1.2.0-canary.2 (1.2 Canary 2).",
          ),
      ),
      WhatsNewEntry(
        version = "1.2.0-canary.1",
        title = "NextOS GlassOS 1.2.0-canary.1",
        badge = "BUILD 120",
        accent = Color(0xFF2DD4BF),
        highlights =
          listOf(
            "Single-Release Auto-Promotion Pipeline: author one build and automatically progress it across Beta → Early Access → Stable (or Direct to Stable / custom schedule) with batch expansion.",
            "Release Readiness Score (0–100%): automatic pre-promotion safety checks for HTTPS URL, SHA-256, package size, Full ROM (*) fallback, halt state, changelog, and rollout guardrails.",
            "NextOS Release Atlas: Upgrade Policy tiers, Region Offsets & Carrier Certs, Region Fleet Breakdown, Channel Funnel, Device × Region Matrix, Cycle Timeline Gantt, filtered Action Queue, and Edit Region flow.",
            "Stability & Admin Refactor: deterministic 3-section Admin workspace, single-source-of-truth release mutations with SHA-conflict blocking, User Portal download gating, and eligibility evaluator.",
          ),
      ),
      WhatsNewEntry(
        version = "1.1.0-canary.1",
        title = "NextOS GlassOS 1.1.0-canary.1",
        badge = "GLASSOS",
        accent = Color(0xFFA78BFA),
        highlights =
          listOf(
            "NextOS GlassOS interface: translucent frosted glass surfaces in Dark and Day modes with balanced depth and crisp readability.",
            "Clean slate registry: removed preset device/region samples so your workspace starts strictly with your own targets.",
            "Hardened security layer: AES-GCM Keystore encryption (nextos_pat_aes_key), updated backup exclusions (nextos_prefs), HTTPS-only + SHA-256 enforcement, and fail-closed validation.",
            "5-tab Developer Studio (Releases, Devices, Beta, Check, Hub) with phone bottom nav, collapsible tablet rail, and overflow menu.",
            "Smart AI Studio defaulting directly to the official Gemini endpoint with Gemini 3.5 Flashlight (default), Gemini 4 Hydrogen, and Gemini 4 Helium plus Auto/Manual routing.",
            "Added in-app About NextOS panel with verified signature, security architecture checklist, and one-tap summary copy.",
          ),
      ),
    )
}

/**
 * Compact translucent side pill button giving instant access to the in-app Changelogs dialog.
 */
@Composable
fun WhatsNewSideButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interaction = remember { MutableInteractionSource() }
  val accent = MaterialTheme.colorScheme.primary
  Surface(
    shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 8.dp, bottomEnd = 8.dp),
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
    border =
      BorderStroke(
        width = 1.dp,
        brush = Brush.linearGradient(listOf(accent.copy(alpha = 0.65f), Color.White.copy(alpha = 0.25f))),
      ),
    tonalElevation = 2.dp,
    shadowElevation = 6.dp,
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .glowyInteractive(
          interactionSource = interaction,
          shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 8.dp, bottomEnd = 8.dp),
          cornerRadius = 20.dp,
          glowColor = accent,
          isSelected = false,
        )
        .clickable(
          interactionSource = interaction,
          indication = null,
          onClick = onClick,
        )
        .testTag("whats_new_side_button"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.AutoAwesome,
        contentDescription = "Open Changelogs",
        tint = accent,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = "Changelogs",
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhatsNewDialog(
  onDismiss: (dontShowAgain: Boolean) -> Unit,
  initiallyDontShowAgain: Boolean = false,
) {
  val context = LocalContext.current
  val reducedMotion = LocalPrefersReducedMotion.current
  var dontShowAgain by remember(initiallyDontShowAgain) { mutableStateOf(initiallyDontShowAgain) }
  var shaCopied by remember { mutableStateOf(false) }
  var entered by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { entered = true }

  val scale by
    animateFloatAsState(
      targetValue = if (entered || reducedMotion) 1f else 0.94f,
      animationSpec = forgeSnappySpring(reducedMotion),
      label = "whats_new_scale",
    )
  val alpha by
    animateFloatAsState(
      targetValue = if (entered || reducedMotion) 1f else 0f,
      animationSpec = forgeSnappySpring(reducedMotion),
      label = "whats_new_alpha",
    )

  val modalSurfaceColor = MaterialTheme.colorScheme.surface
  val modalBorderColor = MaterialTheme.colorScheme.outline

  Dialog(
    onDismissRequest = { onDismiss(dontShowAgain) },
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    Surface(
      shape = ForgeShapeTokens.Large,
      color = modalSurfaceColor,
      contentColor = MaterialTheme.colorScheme.onSurface,
      border = BorderStroke(1.dp, modalBorderColor),
      shadowElevation = 18.dp,
      tonalElevation = 8.dp,
      modifier =
        Modifier
          .safeDrawingPadding()
          .imePadding()
          .padding(vertical = 12.dp)
          .fillMaxWidth(0.94f)
          .widthIn(max = 540.dp)
          .fillMaxHeight(0.88f)
          .graphicsLayer {
            scaleX = scale
            scaleY = scale
            this.alpha = alpha
          }
          .testTag("whats_new_dialog"),
    ) {
      Column(
        modifier = Modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f).padding(end = 8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.NewReleases,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(26.dp),
            )
            Column {
              Text(
                text = "Changelogs (${OtaV5Version.RELEASE_LABEL})",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Release history & verified build signature",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          ForgeIconButton(
            onClick = { onDismiss(dontShowAgain) },
            modifier = Modifier.testTag("whats_new_close_button"),
          ) {
            Icon(Icons.Filled.Close, contentDescription = "Close Changelogs")
          }
        }

        // Official Verified SHA-256 Signature Card
        Surface(
          shape = ForgeShapeTokens.Medium,
          color = StatusEmerald.copy(alpha = 0.10f),
          border = BorderStroke(1.dp, StatusEmerald.copy(alpha = 0.36f)),
          modifier = Modifier.fillMaxWidth().testTag("official_sha256_card"),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              val isDark = MaterialTheme.colorScheme.background.red < 0.2f
              val emeraldInk = adaptiveSemanticInk(StatusEmerald, isDark)
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.VerifiedUser,
                  contentDescription = null,
                  tint = emeraldInk,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = "Official SHA-256 Signature",
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  color = emeraldInk,
                )
              }
              ForgeOutlinedButton(
                onClick = {
                  val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                  cb?.setPrimaryClip(ClipData.newPlainText("SHA-256", OtaV5Version.OFFICIAL_RELEASE_SHA256))
                  shaCopied = true
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.testTag("copy_official_sha256_button"),
              ) {
                Icon(
                  imageVector = if (shaCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                  contentDescription = null,
                  modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (shaCopied) "Copied" else "Copy", maxLines = 1)
              }
            }
            SelectionContainer {
              Text(
                text = OtaV5Version.OFFICIAL_RELEASE_SHA256,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }

        var activeFilter by remember { mutableStateOf("All") }
        val filters = listOf("All", "Security", "UI", "Workspace", "AI")

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth().testTag("whats_new_filter_row"),
        ) {
          filters.forEach { f ->
            ForgeFilterChip(
              selected = activeFilter == f,
              onClick = { activeFilter = f },
              label = { Text(f) },
            )
          }
        }

        Column(
          modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          AppChangelog.entries.forEach { entry ->
            val filteredHighlights =
              remember(entry, activeFilter) {
                when (activeFilter) {
                  "Security" -> entry.highlights.filter { it.contains("security", true) || it.contains("SHA-256", true) || it.contains("Keystore", true) || it.contains("backup", true) || it.contains("signature", true) }
                  "UI" -> entry.highlights.filter { it.contains("Clean OS", true) || it.contains("icon", true) || it.contains("theme", true) || it.contains("typography", true) || it.contains("About", true) }
                  "Workspace" -> entry.highlights.filter { it.contains("tab", true) || it.contains("registry", true) || it.contains("Device", true) || it.contains("Developer", true) }
                  "AI" -> entry.highlights.filter { it.contains("AI", true) || it.contains("Gemini", true) }
                  else -> entry.highlights
                }.ifEmpty { entry.highlights }
              }
            val cardAccent = if (entry.badge == "LATEST") MaterialTheme.colorScheme.primary else entry.accent
            Surface(
              shape = ForgeShapeTokens.Medium,
              color = cardAccent.copy(alpha = 0.09f),
              border = BorderStroke(1.dp, cardAccent.copy(alpha = 0.34f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "${entry.version} • ${entry.title}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                  )
                  StatusBadge(text = entry.badge, color = cardAccent)
                }
                filteredHighlights.forEach { line ->
                  Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                  ) {
                    Text(
                      text = "•",
                      style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                      color = adaptiveSemanticInk(cardAccent, MaterialTheme.colorScheme.background.red < 0.2f),
                    )
                    Text(
                      text = line,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurface,
                      modifier = Modifier.weight(1f),
                    )
                  }
                }
              }
            }
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.24f))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Don't show again",
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "Reopen anytime via the Changelogs button",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Box(
            modifier = Modifier.widthIn(min = 56.dp),
            contentAlignment = Alignment.CenterEnd,
          ) {
            ForgeSwitch(
              checked = dontShowAgain,
              onCheckedChange = { dontShowAgain = it },
              modifier = Modifier.testTag("whats_new_dont_show_again_switch"),
            )
          }
        }

        ForgeButton(
          onClick = { onDismiss(dontShowAgain) },
          modifier = Modifier.fillMaxWidth().testTag("whats_new_got_it_button"),
        ) {
          Spacer(modifier = Modifier.width(4.dp))
          Text("Done")
        }
      }
    }
  }
}
