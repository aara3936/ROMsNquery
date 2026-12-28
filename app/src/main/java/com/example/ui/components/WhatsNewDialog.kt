package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NewReleases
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.OtaForgeUiState
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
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
        version = "v${OtaForgeUiState.CURRENT_APP_UPDATE_VERSION}",
        title = "Service Pack 2 — Polish, Coherence & Clarity",
        badge = "LATEST",
        accent = Color(0xFF56CCF2),
        highlights =
          listOf(
            "Configurable Service Pack version schema (v5.SP2 / versionCode 502) synced across app, tests, and release portal.",
            "Track mismatch banner in User Portal offers a one-tap switch when Closed Beta or Early Access has active builds.",
            "Read-Only mode clarity: when no token is saved, top-bar Push switches to Export Patch (JSON clipboard) without contradicting Read-Only.",
            "Opaque modal & menu surfaces eliminate card bleed-through; pinned header/footer prevents bottom clipping on compact screens.",
            "Mutually exclusive Closed Beta access modes (Gated Allowlist vs. Open CB Direct) with confirmation dialog before opening access.",
            "Authoritative Upgrade Path checks flag missing Full ROM (*) fallbacks with a one-tap Add Full ROM Fallback action and unified commit validation.",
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
            "PAT-free public downloads: User Portal checks and downloads work with zero token, while admin writes show a clear Read-Only notice if unset.",
            "True permanent purge for devices, regions, and manifests with purgeEpoch tracking, zero local residue, and redacted Admin Purge Receipts.",
            "Single-flight sync consolidation cancels superseded or background requests cleanly on tab switch or teardown.",
            "Fail-closed pre-publish integrity & leak gate, safe JSON prototype-pollution guard, and export-safe v5 Diagnostic Bundle.",
            "Localization & RTL support for English, Urdu (RTL), and Chinese with optional battery-friendly ambient light adaptation (off by default).",
          ),
      ),
      WhatsNewEntry(
        version = "v2.0",
        title = "UI/UX & Workflow Rewrite",
        badge = "PRIOR",
        accent = StatusViolet,
        highlights =
          listOf(
            "High-contrast Soft-Glass surfaces across cards, top bars, and channel headings.",
            "Zero-truncation navigation: Setup, Devices, Build, Release and bottom tabs Devices, Beta, Releases.",
            "4-step Beta & Early Access workflow with start/stop applications and live approved count.",
          ),
      ),
      WhatsNewEntry(
        version = "v1.4",
        title = "Lifecycle, Privacy & Release Controls",
        badge = "PRIOR",
        accent = StatusEmerald,
        highlights =
          listOf(
            "Permanent delete with persistent tombstone sync so refreshes never resurrect removed devices or files.",
            "Open CB vs. application-gated Closed Beta toggle with customizable user signup fields.",
            "Developer-only masked Live Logs & Root Cause diagnostics kept strictly out of the User Portal.",
          ),
      ),
    )
}

/**
 * Compact translucent side pill button giving instant access to the What's New changelog dialog.
 * Preserves a >= 48.dp interactive touch target and high WCAG AA contrast.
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
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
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
        contentDescription = "Open What's New",
        tint = accent,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = "What's New",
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
  val reducedMotion = LocalPrefersReducedMotion.current
  var dontShowAgain by remember(initiallyDontShowAgain) { mutableStateOf(initiallyDontShowAgain) }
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
    if (isDarkBackdrop) Color(0xFF0B1324).copy(alpha = 0.97f)
    else Color(0xFFF8FAFF).copy(alpha = 0.98f)
  val modalBorderColor =
    if (isDarkBackdrop) Color.White.copy(alpha = 0.16f)
    else Color(0xFF0F172A).copy(alpha = 0.12f)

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
          .widthIn(max = 500.dp)
          .fillMaxHeight(0.86f)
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
                text = "What's New (v${OtaForgeUiState.CURRENT_APP_UPDATE_VERSION})",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Recent improvements & release highlights",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          ForgeIconButton(
            onClick = { onDismiss(dontShowAgain) },
            modifier = Modifier.testTag("whats_new_close_button"),
          ) {
            Icon(Icons.Filled.Close, contentDescription = "Close What's New")
          }
        }

        Column(
          modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          AppChangelog.entries.forEach { entry ->
            val cardAccent = if (entry.badge == "LATEST") MaterialTheme.colorScheme.primary else StatusViolet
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
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
              text = "Don't show again",
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "You can reopen this anytime via What's New",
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
          Text("Got It")
        }
      }
    }
  }
}
