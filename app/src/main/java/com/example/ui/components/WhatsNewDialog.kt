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
import com.example.ui.OtaForgeUiState
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusViolet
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
        title = "Build 110 — 5-Tab Developer Redesign & Smart AI Routing",
        badge = "LATEST",
        accent = Color(0xFF10B981),
        highlights =
          listOf(
            "Updated internal versionCode to 110 and external release label to V5(SP10) across the app, changelogs, and feeds.",
            "Redesigned Developer Mode into 5 clear tabs (Releases, Devices, Beta, Check, Hub) with a thumb-friendly bottom bar on phones, collapsible side rail with tap ripples on tablets, and EN / Urdu (RTL) / Chinese labels.",
            "Grouped Build & Rollout under Releases and Sync, Logs & AI Helper under Hub, with a clean phone top-bar overflow menu so actions never crowd.",
            "Fixed AI Mode to use the official Gemini API endpoint by default (no backend URL needed) and removed unexpected model switching.",
            "Added Gemini 3.5 Flashlight (default), Gemini 4 Hydrogen, and Gemini 4 Helium with Auto / Manual routing and live working-model status badges.",
          ),
      ),
      WhatsNewEntry(
        version = "v5(SP6)",
        title = "Build 109 — Safety Checks, Lightweight Scheduling & Modular Core",
        badge = "PRIOR",
        accent = Color(0xFF22D3EE),
        highlights =
          listOf(
            "Updated internal versionCode to 109 and external release label to 5(SP6) across the app, dialogs, and feeds.",
            "Added Wi-Fi-only download toggle, direct-to-System-Update startup option, and battery-aware 6h / 12h / 24h background check scheduler.",
            "Added User Portal Free Storage check, Current → Target build diff hero strip, privacy-safe Status Summary copy, and full EN / Urdu (RTL) / Chinese dialogs.",
            "Added Developer Workspace KPI & GitHub Sync status bar, Pending Beta rail badge, Pre-Publish Readiness Gate, and human-readable Pending Push diff summary.",
            "Modularized GitHub Releases/Telemetry, redacted diagnostics, and Beta Type A validation (now enforcing allowedRegionsCsv).",
          ),
      ),
      WhatsNewEntry(
        version = "v5.SP05",
        title = "Total Rebuild — Built-In Beta Service & Verified Signature",
        badge = "PRIOR",
        accent = Color(0xFF38BDF8),
        highlights =
          listOf(
            "Service Pack v5.SP05 (versionCode 505) with embedded verified SHA-256 build signature.",
            "Instant Developer-to-/user live toggles: opening Early Access or Closed Beta takes effect immediately without waiting for manual GitHub push.",
            "Two-mode Closed Beta: Type A (Application-Gated with visual custom-field Form Builder & zero raw JSON) and Type B (Direct Release Gate).",
            "Rebuilt full-width Developer workspace rail covering Sync/Publish, Devices & Regions, Beta Service, Releases, Query & Checker, and embedded masked Logs.",
            "Reflowed /user into 4 crisp blocks with unified 30% Battery + SHA-256 integrity panel, copyable signature, and right-aligned toggle columns.",
            "Rebuilt Required Reading editorial reader with live scroll reading progress bar and full EN / Urdu (RTL) / Chinese typography.",
          ),
      ),
      WhatsNewEntry(
        version = "v5.SP3",
        title = "Workspace Shell & Editorial Reader",
        badge = "PRIOR",
        accent = Color(0xFF56CCF2),
        highlights =
          listOf(
            "Replaced legacy floating Developer bars with a dedicated full-width workspace shell and fixed navigation rail.",
            "Rebuilt Required Reading from scratch as an editorial reader with scroll-driven progress tracking.",
            "Consolidated User Portal layout into four responsive sections with zero duplicate language selectors.",
          ),
      ),
      WhatsNewEntry(
        version = "v5.SP2",
        title = "Service Pack 2 — Polish, Coherence & Clarity",
        badge = "PRIOR",
        accent = Color(0xFF56CCF2),
        highlights =
          listOf(
            "Track mismatch banner in User Portal offers a one-tap switch when Closed Beta or Early Access has active builds.",
            "Read-Only mode clarity: when no token is saved, top-bar Push switches to Export Patch (JSON clipboard).",
            "Opaque modal & menu surfaces eliminate bleed-through; pinned header/footer prevents bottom clipping on compact screens.",
            "Authoritative Upgrade Path checks flag missing Full ROM (*) fallbacks with unified commit validation.",
          ),
      ),
      WhatsNewEntry(
        version = "v5.0",
        title = "Unified v5 Architecture & Hardened Lock",
        badge = "PRIOR",
        accent = StatusViolet,
        highlights =
          listOf(
            "Unified v5 versioning and frozen runtime configuration across app, schemas, cache migration, and release feeds.",
            "PAT-free public downloads: User Portal checks and downloads work with zero token.",
            "True permanent purge for devices, regions, and manifests with persistent tombstones and zero zombie resurrection.",
            "Localization & RTL support for English, Urdu (RTL), and Simplified Chinese.",
          ),
      ),
      WhatsNewEntry(
        version = "v1.4",
        title = "Privacy & Diagnostic Isolation",
        badge = "PRIOR",
        accent = StatusEmerald,
        highlights =
          listOf(
            "Developer-only masked Live Logs & Root Cause diagnostics kept strictly out of the User Portal.",
            "SHA-256 verification and 30% battery floor enforced before every package export or install.",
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

  val isDarkBackdrop = MaterialTheme.colorScheme.surface.luminance() < 0.45f
  val modalSurfaceColor =
    if (isDarkBackdrop) Color(0xFF0B1324).copy(alpha = 0.98f)
    else Color(0xFFF8FAFF).copy(alpha = 0.99f)
  val modalBorderColor =
    if (isDarkBackdrop) Color.White.copy(alpha = 0.16f)
    else Color(0xFF0F172A).copy(alpha = 0.14f)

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
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.VerifiedUser,
                  contentDescription = null,
                  tint = StatusEmerald,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = "Official SHA-256 Signature",
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  color = StatusEmerald,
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

        Column(
          modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          AppChangelog.entries.forEach { entry ->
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
                entry.highlights.forEach { line ->
                  Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                  ) {
                    Text(
                      text = "•",
                      style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                      color = cardAccent,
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
