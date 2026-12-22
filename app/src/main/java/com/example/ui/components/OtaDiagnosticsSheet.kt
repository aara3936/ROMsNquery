package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.diagnostics.DiagnosticClassification
import com.example.data.diagnostics.DiagnosticLogEntry
import com.example.data.diagnostics.DiagnosticSeverity
import com.example.data.diagnostics.RootCauseVerdict
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusSlate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OtaDiagnosticsSheet(
  classification: DiagnosticClassification?,
  logs: List<DiagnosticLogEntry>,
  onBuildReport: () -> String,
  onClearLogs: () -> Unit,
  onDismiss: () -> Unit,
  onMessage: (String) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val clipboard = LocalClipboardManager.current
  val context = LocalContext.current

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = ForgeShapeTokens.SheetTop,
    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
    modifier = Modifier.testTag("diagnostics_sheet"),
  ) {
    val sheetLight = rememberLiveLightState()
    CompositionLocalProvider(LocalLiveLightState provides sheetLight) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .observeGlobalLiveLight(sheetLight)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp),
      ) {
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
          Icon(
            imageVector = Icons.Filled.BugReport,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Column {
            Text(
              text = "Live Logs & Root Cause",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "Tokens, PATs & local API keys are automatically masked",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        ForgeIconButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("diagnostics_close_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = "Close diagnostics",
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ForgeButton(
          onClick = {
            val report = onBuildReport()
            clipboard.setText(AnnotatedString(report))
            onMessage("Diagnostic report copied (secrets masked).")
          },
          modifier = Modifier.testTag("diagnostics_copy_report_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.ContentCopy,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Copy Diagnostic Report")
        }

        ForgeOutlinedButton(
          onClick = {
            val report = onBuildReport()
            val sendIntent =
              Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "OTA Forge Diagnostic Report")
                putExtra(Intent.EXTRA_TEXT, report)
              }
            context.startActivity(Intent.createChooser(sendIntent, "Share Diagnostic Report"))
          },
          modifier = Modifier.testTag("diagnostics_share_report_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Share,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Export")
        }

        ForgeOutlinedButton(
          onClick = {
            onClearLogs()
            onMessage("Diagnostic logs cleared.")
          },
          modifier = Modifier.testTag("diagnostics_clear_logs_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.DeleteOutline,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Clear")
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      LazyColumn(
        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item(key = "diag_verdict_card") {
          VerdictCard(classification = classification)
        }

        item(key = "diag_trace_header") {
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Live Check Pipeline (${logs.size})",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Security,
                contentDescription = null,
                tint = StatusEmerald,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = "Masked",
                style = MaterialTheme.typography.labelSmall,
                color = StatusEmerald,
              )
            }
          }
        }

        if (logs.isEmpty()) {
          item(key = "diag_empty") {
            EmptyStatePanel(
              title = "No live check logs yet",
              message = "Run 'Check for updates' in /user or 'Check What This Phone Gets' in Admin to capture HTTP status, ETag cache, headers, and root cause.",
              icon = Icons.Filled.Info,
            )
          }
        } else {
          items(items = logs, key = { it.id }) { entry ->
            DiagnosticLogRow(entry = entry)
          }
        }
      }
    }
    }
  }
}

@Composable
private fun VerdictCard(classification: DiagnosticClassification?) {
  val verdict = classification?.verdict ?: RootCauseVerdict.UNKNOWN
  val accent =
    when (verdict) {
      RootCauseVerdict.HEALTHY -> StatusEmerald
      RootCauseVerdict.GITHUB_ISSUE -> StatusCoral
      RootCauseVerdict.APP_ISSUE -> StatusAmber
      RootCauseVerdict.BOTH -> StatusCoral
      RootCauseVerdict.UNKNOWN -> StatusSlate
    }
  val icon =
    when (verdict) {
      RootCauseVerdict.HEALTHY -> Icons.Filled.CheckCircle
      RootCauseVerdict.GITHUB_ISSUE, RootCauseVerdict.BOTH -> Icons.Filled.ErrorOutline
      RootCauseVerdict.APP_ISSUE -> Icons.Filled.Warning
      RootCauseVerdict.UNKNOWN -> Icons.Filled.Info
    }

  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  Surface(
    shape = ForgeShapeTokens.Medium,
    color = accent.copy(alpha = 0.11f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    modifier =
      Modifier
        .fillMaxWidth()
        .liveLightReactivity(
          cornerRadius = ForgeCornerRadius.Medium,
          glowColor = accent,
          isDark = isDark,
          accentHighlighted = true,
          surfaceGlowBoost = 0.85f,
        )
        .testTag("diagnostics_verdict_card"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        StatusBadge(text = verdict.code, color = accent)
        Text(
          text = verdict.displayTitle,
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
        )
      }

      if (classification == null) {
        Text(
          text = "No check run has been classified yet. Trigger 'Check for updates' or Admin 'Test a Phone'.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = "ابھی تک کوئی چیک رن نہیں ہوا — اپ ڈیٹ چیک یا فون ٹیسٹ چلائیں۔",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Text(
          text = classification.summaryEn,
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = classification.summaryUr,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = "${classification.source.label} • ${classification.querySummary}",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (classification.reasons.isNotEmpty()) {
          HorizontalDivider(color = accent.copy(alpha = 0.2f))
          Text(
            text = "Why",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          classification.reasons.forEach { reason ->
            Text(
              text = "• $reason",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
        if (classification.recommendedFixes.isNotEmpty()) {
          Text(
            text = "Next Step",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          classification.recommendedFixes.forEach { fix ->
            Text(
              text = "→ $fix",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiagnosticLogRow(entry: DiagnosticLogEntry) {
  val accent: Color =
    when (entry.severity) {
      DiagnosticSeverity.OK -> StatusEmerald
      DiagnosticSeverity.WARN -> StatusAmber
      DiagnosticSeverity.ERROR -> StatusCoral
      DiagnosticSeverity.INFO -> StatusSlate
    }

  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  Surface(
    shape = ForgeShapeTokens.Small,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.44f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
    modifier =
      Modifier
        .fillMaxWidth()
        .liveLightReactivity(
          cornerRadius = ForgeCornerRadius.Small,
          glowColor = accent,
          isDark = isDark,
          surfaceGlowBoost = 0.65f,
        ),
  ) {
    SelectionContainer {
      Column(
        modifier = Modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          StatusBadge(text = entry.step, color = accent)
          entry.responseCode?.let { code ->
            StatusBadge(text = "HTTP $code", color = if (code in 200..304) StatusEmerald else accent)
          }
          if (entry.fromEtagCache304) {
            StatusBadge(text = "304 CACHE", color = StatusEmerald)
          }
          if (entry.usedStaleCache) {
            StatusBadge(text = "STALE FALLBACK", color = StatusAmber)
          }
          entry.durationMs?.let { ms ->
            Text(
              text = "${ms}ms",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Text(
            text = entry.timestampUtc,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        if (entry.url.isNotBlank()) {
          Text(
            text = "${entry.method} ${entry.url}".trim(),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.primary,
          )
        }
        if (entry.authModeMasked.isNotBlank() && entry.authModeMasked != "NONE") {
          Text(
            text = "Auth: ${entry.authModeMasked}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (entry.requestCacheHeaders.isNotBlank()) {
          Text(
            text = "Req Cache: ${entry.requestCacheHeaders}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (entry.responseCacheHeaders.isNotBlank()) {
          Text(
            text = "Resp Cache: ${entry.responseCacheHeaders}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (entry.rateLimitInfo.isNotBlank()) {
          Text(
            text = "Rate Limit: ${entry.rateLimitInfo}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = if (entry.rateLimitInfo.contains("remaining=0")) StatusCoral else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (entry.schemaValid != null) {
          Text(
            text = "Schema Valid: ${entry.schemaValid}",
            style = MaterialTheme.typography.labelSmall,
            color = if (entry.schemaValid) StatusEmerald else StatusCoral,
          )
        }
        if (entry.snippet.isNotBlank()) {
          Text(
            text = entry.snippet,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier =
              Modifier
                .fillMaxWidth()
                .background(
                  MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                  ForgeShapeTokens.Small,
                )
                .padding(6.dp),
          )
        }
        if (entry.failureReason.isNotBlank()) {
          Text(
            text = "Reason: ${entry.failureReason}",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = accent,
          )
        }
      }
    }
  }
}
