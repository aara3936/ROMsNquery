package com.example.ui.developer_portal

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.OtaRelease
import com.example.domain.InspectorSeverity
import com.example.domain.ReleaseInspectorEngine
import com.example.domain.UrlProbeResult
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.SystemFontCaption
import kotlinx.coroutines.launch

private enum class FindingFilter(val label: String) {
  ALL("All"),
  ERRORS("Errors"),
  WARNINGS("Warnings"),
}

/**
 * Clean Phase 2 Pre-Flight Release Inspector card for Developer Studio Check tab.
 * Runs deterministic static validation plus optional non-blocking HTTPS HEAD probes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreFlightInspectorCard(
  releases: List<OtaRelease>,
  onMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val clipboard = LocalClipboardManager.current
  val scope = rememberCoroutineScope()
  val report = remember(releases) { ReleaseInspectorEngine.auditReleases(releases) }
  var filter by remember { mutableStateOf(FindingFilter.ALL) }
  var isProbing by remember { mutableStateOf(false) }
  var probeResults by remember(releases) { mutableStateOf<List<UrlProbeResult>>(emptyList()) }

  val visibleFindings =
    remember(report, filter) {
      when (filter) {
        FindingFilter.ALL -> report.findings
        FindingFilter.ERRORS -> report.findings.filter { it.severity == InspectorSeverity.ERROR }
        FindingFilter.WARNINGS -> report.findings.filter { it.severity == InspectorSeverity.WARNING }
      }
    }

  SectionCard(
    title = "Pre-Flight Release Inspector",
    subtitle = "Check HTTPS URLs, SHA-256 hashes, sizes, battery floor, duplicate IDs, and live reachability",
    trailing = {
      StatusBadge(
        text = if (report.totalReleases == 0) "Empty" else if (report.isPublishSafe) "Safe" else "${report.errorCount} Blocking",
        color =
          when {
            report.totalReleases == 0 -> MaterialTheme.colorScheme.outline
            report.isPublishSafe -> StatusEmerald
            else -> StatusCoral
          },
      )
    },
    modifier = modifier.testTag("preflight_inspector_card"),
  ) {
    if (releases.isEmpty()) {
      Text(
        text = "No staged releases loaded yet. Add or pull a device manifest to run pre-flight checks.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      return@SectionCard
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      StatusBadge("${report.errorCount} Errors", if (report.errorCount > 0) StatusCoral else StatusEmerald)
      StatusBadge("${report.warningCount} Warnings", if (report.warningCount > 0) StatusAmber else MaterialTheme.colorScheme.outline)
      StatusBadge("${report.passCount} Pass", StatusEmerald)
    }

    Spacer(modifier = Modifier.height(10.dp))

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      FindingFilter.entries.forEach { f ->
        ForgeFilterChip(
          selected = filter == f,
          onClick = { filter = f },
          label = { Text(f.label) },
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    if (visibleFindings.isEmpty()) {
      Text(
        text = "No findings under this filter.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      Surface(
        shape = ForgeShapeTokens.Small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          visibleFindings.take(15).forEachIndexed { idx, finding ->
            val color =
              when (finding.severity) {
                InspectorSeverity.ERROR -> StatusCoral
                InspectorSeverity.WARNING -> StatusAmber
                InspectorSeverity.PASS -> StatusEmerald
              }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "${finding.targetLabel} • ${finding.category}",
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                  modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                StatusBadge(finding.severity.label, color)
              }
              Text(
                text = finding.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = finding.releaseId,
                style = SystemFontCaption.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (idx < visibleFindings.take(15).lastIndex) {
              HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
            }
          }
          if (visibleFindings.size > 15) {
            Text(
              text = "+ ${visibleFindings.size - 15} more finding(s) — copy the audit summary to view more.",
              style = SystemFontCaption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    if (probeResults.isNotEmpty()) {
      Spacer(modifier = Modifier.height(10.dp))
      Surface(
        shape = ForgeShapeTokens.Small,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "Live URL Reachability Results",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          )
          probeResults.forEach { probe ->
            val ok = probe.reachable && probe.sizeMatchesDeclared != false
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = probe.releaseId,
                  style = SystemFontCaption.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
                  modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                StatusBadge(if (ok) "OK" else "CHECK", if (ok) StatusEmerald else StatusAmber)
              }
              Text(
                text = probe.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ForgeOutlinedButton(
        onClick = {
          if (!isProbing) {
            isProbing = true
            scope.launch {
              val results =
                releases.take(8).map { rel ->
                  ReleaseInspectorEngine.probeReleaseUrl(rel)
                }
              probeResults = results
              isProbing = false
              val okCount = results.count { it.reachable && it.sizeMatchesDeclared != false }
              onMessage("Probed ${results.size} URL(s): $okCount reachable and verified.")
            }
          }
        },
        enabled = !isProbing,
        contentPadding = PaddingValues(horizontal = 10.dp),
        modifier = Modifier.weight(1.1f).testTag("preflight_probe_urls_button"),
      ) {
        if (isProbing) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
          Spacer(modifier = Modifier.width(6.dp))
          Text("Probing...", maxLines = 1)
        } else {
          Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Probe URLs", maxLines = 1)
        }
      }
      ForgeOutlinedButton(
        onClick = {
          val summary = ReleaseInspectorEngine.formatRedactedAuditSummary(report)
          clipboard.setText(AnnotatedString(summary))
          onMessage("Redacted pre-flight audit summary copied.")
        },
        contentPadding = PaddingValues(horizontal = 10.dp),
        modifier = Modifier.weight(0.9f).testTag("preflight_copy_audit_button"),
      ) {
        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Copy Audit", maxLines = 1)
      }
    }
  }
}
