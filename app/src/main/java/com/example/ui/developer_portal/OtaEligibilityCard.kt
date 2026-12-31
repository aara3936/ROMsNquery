package com.example.ui.developer_portal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.OtaEligibilityReport
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

/**
 * Compact card explaining why a device gets or skips a specific OTA release.
 */
@Composable
fun OtaEligibilityCard(
  releaseLabel: String,
  targetLabel: String,
  report: OtaEligibilityReport,
  modifier: Modifier = Modifier,
) {
  val accent = if (report.eligible) StatusEmerald else StatusCoral
  SectionCard(
    title = "Eligibility Evaluator",
    subtitle = "$releaseLabel • $targetLabel",
    trailing = {
      StatusBadge(
        text = report.verdict,
        color = accent,
        modifier = Modifier.testTag("eligibility_verdict_badge"),
      )
    },
    modifier = modifier.fillMaxWidth().testTag("eligibility_evaluator_card"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = report.summary,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurface,
      )
      report.checks.forEach { check ->
        val checkColor = if (check.passed) StatusEmerald else StatusCoral
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = if (check.passed) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
            contentDescription = if (check.passed) "Passed" else "Failed",
            tint = checkColor,
            modifier = Modifier.size(16.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = check.label,
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = check.detail,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(modifier = Modifier.width(2.dp))
        }
      }
    }
  }
}
