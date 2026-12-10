package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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

/**
 * Crisp scalable vector brand emblem for OTA Forge headers and lock screens,
 * mirroring the adaptive launcher icon's rounded-hex glass aesthetic and upward OTA chevron + arcs.
 */
@Composable
fun OtaForgeBrandMark(
  modifier: Modifier = Modifier,
  size: Dp = 40.dp,
) {
  val corner = size * 0.28f
  Surface(
    modifier = modifier.size(size),
    shape = RoundedCornerShape(corner),
    color = Color(0xFF0F1A2E),
    border =
      BorderStroke(
        width = 1.dp,
        brush =
          Brush.linearGradient(
            colors = listOf(Color(0xFF94A3B8).copy(alpha = 0.65f), Color(0xFF38BDF8).copy(alpha = 0.45f))
          ),
      ),
    tonalElevation = 2.dp,
  ) {
    Canvas(modifier = Modifier.size(size).padding(size * 0.16f)) {
      val w = this.size.width
      val h = this.size.height
      val cx = w / 2f

      // Subtle inner frosted glass highlight at top edge
      drawRoundRect(
        brush =
          Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
          ),
        topLeft = Offset.Zero,
        size = Size(w, h * 0.5f),
        cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
      )

      // Outer cyan wireless OTA signal arc
      val outerStroke = (w * 0.105f).coerceAtLeast(1.8f)
      drawArc(
        color = Color(0xFF38BDF8),
        startAngle = 205f,
        sweepAngle = 130f,
        useCenter = false,
        topLeft = Offset(w * 0.10f, h * 0.08f),
        size = Size(w * 0.80f, h * 0.80f),
        style = Stroke(width = outerStroke, cap = StrokeCap.Round),
      )

      // Inner crisp white OTA signal arc
      val innerStroke = (w * 0.095f).coerceAtLeast(1.5f)
      drawArc(
        color = Color(0xFFF8FAFC),
        startAngle = 212f,
        sweepAngle = 116f,
        useCenter = false,
        topLeft = Offset(w * 0.22f, h * 0.20f),
        size = Size(w * 0.56f, h * 0.56f),
        style = Stroke(width = innerStroke, cap = StrokeCap.Round),
      )

      // Luminous cyan upper OTA chevron
      val cyanChevron =
        Path().apply {
          moveTo(cx - w * 0.24f, h * 0.71f)
          lineTo(cx, h * 0.43f)
          lineTo(cx + w * 0.24f, h * 0.71f)
        }
      drawPath(
        path = cyanChevron,
        color = Color(0xFF38BDF8),
        style =
          Stroke(
            width = (w * 0.135f).coerceAtLeast(2.2f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
          ),
      )

      // Crisp white lower forge support chevron
      val whiteChevron =
        Path().apply {
          moveTo(cx - w * 0.22f, h * 0.90f)
          lineTo(cx, h * 0.65f)
          lineTo(cx + w * 0.22f, h * 0.90f)
        }
      drawPath(
        path = whiteChevron,
        color = Color(0xFFF8FAFC),
        style =
          Stroke(
            width = (w * 0.125f).coerceAtLeast(2.0f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
          ),
      )
    }
  }
}

@Composable
fun StatusBadge(
  text: String,
  color: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(999.dp),
    color = color.copy(alpha = 0.12f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.32f)),
  ) {
    Text(
      text = text.uppercase(),
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
      color = color,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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
  val isUrgentAccent =
    accentColor == StatusCoral || accentColor == StatusEmerald || accentColor == StatusAmber
  val effectiveGlow =
    if (accentColor == MaterialTheme.colorScheme.outline) MaterialTheme.colorScheme.primary
    else accentColor

  LiquidGlassSurface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
    cornerRadius = 22.dp,
    glowColor = effectiveGlow,
    accentHighlighted = isUrgentAccent,
    contentPadding = 18.dp,
  ) {
    Column {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
              text = subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        if (trailing != null) {
          Spacer(modifier = Modifier.width(10.dp))
          trailing()
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
      content()
    }
  }
}

@Composable
fun CollapsibleSection(
  title: String,
  subtitle: String? = null,
  badgeText: String? = null,
  badgeColor: Color = MaterialTheme.colorScheme.primary,
  initiallyExpanded: Boolean = false,
  testTag: String? = null,
  content: @Composable () -> Unit,
) {
  var expanded by remember(initiallyExpanded) { mutableStateOf(initiallyExpanded) }
  val shape = RoundedCornerShape(18.dp)
  Surface(
    shape = shape,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
    border =
      BorderStroke(
        width = 1.dp,
        brush =
          Brush.linearGradient(
            colors = listOf(Color.White.copy(alpha = 0.22f), MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
          ),
      ),
    modifier = Modifier.fillMaxWidth().clip(shape),
  ) {
    Column {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = title,
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            if (!badgeText.isNullOrBlank()) {
              StatusBadge(text = badgeText, color = badgeColor)
            }
          }
          if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Icon(
          imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
          contentDescription = if (expanded) "Collapse $title" else "Expand $title",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      AnimatedVisibility(
        visible = expanded,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
      ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
          content()
        }
      }
    }
  }
}

@Composable
fun EmptyStatePanel(
  icon: ImageVector,
  title: String,
  message: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
    border =
      BorderStroke(
        width = 1.dp,
        brush =
          Brush.linearGradient(
            colors = listOf(Color.White.copy(alpha = 0.20f), MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
          ),
      ),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
        modifier = Modifier.size(44.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
        }
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (!actionLabel.isNullOrBlank() && onAction != null) {
        Spacer(modifier = Modifier.height(2.dp))
        OutlinedButton(onClick = onAction, modifier = Modifier.height(44.dp)) {
          Text(actionLabel)
        }
      }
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
    color = accent.copy(alpha = 0.13f),
    border =
      BorderStroke(
        width = 1.dp,
        brush = Brush.linearGradient(colors = listOf(Color.White.copy(alpha = 0.30f), accent.copy(alpha = 0.32f))),
      ),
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
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
    border =
      BorderStroke(
        width = 1.dp,
        brush =
          Brush.linearGradient(
            colors = listOf(Color.White.copy(alpha = 0.22f), MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
          ),
      ),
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
          brush =
            Brush.verticalGradient(
              colors =
                listOf(
                  MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                  MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.26f),
                )
            ),
          shape = RoundedCornerShape(12.dp),
        )
        .padding(horizontal = 10.dp, vertical = 8.dp)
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
  val isBlocked = step.reason.startsWith("Blocked", ignoreCase = true)
  val color =
    when {
      step.passed -> StatusEmerald
      isBlocked -> StatusCoral
      else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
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
      step.oemChecks.forEach { check ->
        val checkColor =
          if (check.startsWith("Pass", ignoreCase = true)) StatusEmerald
          else if (check.startsWith("Blocked", ignoreCase = true)) StatusCoral
          else MaterialTheme.colorScheme.onSurfaceVariant
        Text(
          text = "• $check",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = checkColor,
        )
      }
    }
  }
}
