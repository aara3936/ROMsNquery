package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusSlate
import com.example.ui.theme.StatusViolet

@Composable
fun StatusBadge(
  text: String,
  color: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(8.dp),
    color = color.copy(alpha = 0.16f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.48f)),
  ) {
    Text(
      text = text.uppercase(),
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
      color = color,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
    )
  }
}

@Composable
fun PackageTypeBadge(type: PackageType, modifier: Modifier = Modifier) {
  val color =
    if (type == PackageType.INCREMENTAL) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.secondary
  StatusBadge(text = type.badgeLabel, color = color, modifier = modifier)
}

@Composable
fun ReleaseStatusBadge(status: ReleaseStatus, modifier: Modifier = Modifier) {
  val color =
    when (status) {
      ReleaseStatus.ACTIVE -> StatusEmerald
      ReleaseStatus.SCHEDULED -> StatusAmber
      ReleaseStatus.PAUSED -> StatusAmber
      ReleaseStatus.HALTED, ReleaseStatus.ROLLED_BACK -> StatusCoral
      ReleaseStatus.DRAFT, ReleaseStatus.EOL -> StatusSlate
      ReleaseStatus.SUPERSEDED -> StatusViolet
    }
  StatusBadge(text = status.label, color = color, modifier = modifier)
}

@Composable
fun ChannelBadge(channel: ReleaseChannel, modifier: Modifier = Modifier) {
  val color =
    when (channel) {
      ReleaseChannel.STABLE -> StatusEmerald
      ReleaseChannel.BETA -> MaterialTheme.colorScheme.primary
      ReleaseChannel.STAGED -> StatusAmber
      ReleaseChannel.CANARY -> StatusViolet
      ReleaseChannel.HOTFIX -> StatusCoral
    }
  StatusBadge(text = channel.label, color = color, modifier = modifier)
}

@Composable
fun SectionCard(
  title: String,
  subtitle: String? = null,
  trailing: (@Composable () -> Unit)? = null,
  accentColor: Color = MaterialTheme.colorScheme.primary,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val shape = RoundedCornerShape(20.dp)
  val borderBrush =
    Brush.linearGradient(
      colors =
        listOf(
          accentColor.copy(alpha = 0.42f),
          MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
          MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
        )
    )
  val surfaceBrush =
    Brush.verticalGradient(
      colors =
        listOf(
          MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
          MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
        )
    )

  Surface(
    modifier = modifier.fillMaxWidth().clip(shape),
    shape = shape,
    color = Color.Transparent,
    border = BorderStroke(1.dp, borderBrush),
    tonalElevation = 2.dp,
  ) {
    Column(
      modifier =
        Modifier
          .background(surfaceBrush)
          .padding(18.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        if (trailing != null) {
          Spacer(modifier = Modifier.width(8.dp))
          trailing()
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
      content()
    }
  }
}

@Composable
fun KpiMetricTile(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    color = accent.copy(alpha = 0.11f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.38f)),
  ) {
    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
      Text(
        text = value,
        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
        color = accent,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun CopyableShaRow(
  label: String,
  sha256: String,
  onCopied: (String) -> Unit,
  testTag: String = "copy_sha_button",
) {
  val clipboard = LocalClipboardManager.current
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = sha256.ifBlank { "No SHA-256 provided" },
          style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      IconButton(
        onClick = {
          if (sha256.isNotBlank()) {
            clipboard.setText(AnnotatedString(sha256))
            onCopied("SHA-256 copied to clipboard")
          }
        },
        modifier = Modifier.size(48.dp).testTag(testTag),
      ) {
        Icon(
          imageVector = Icons.Filled.ContentCopy,
          contentDescription = "Copy SHA-256 checksum",
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
fun KeyValueChip(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .background(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
          shape = RoundedCornerShape(10.dp),
        )
        .padding(horizontal = 10.dp, vertical = 7.dp)
  ) {
    Column {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun TraceStepRow(step: com.example.domain.TraceStep) {
  val color = if (step.passed) StatusEmerald else MaterialTheme.colorScheme.onSurfaceVariant
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Text(
        text = step.routeLabel,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = step.reason,
        style = MaterialTheme.typography.bodySmall,
        color = color,
      )
    }
  }
}
