package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.ui.DeveloperSection
import com.example.ui.theme.ForgeMotionTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusSlate
import com.example.ui.theme.StatusViolet
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.forgeAnimateSize
import com.example.ui.theme.forgePressScale
import com.example.ui.theme.forgeSnappySpring
import com.example.ui.theme.forgeSpatialSpring
import com.example.ui.theme.forgeTween

/**
 * Crisp scalable vector brand emblem for OTA Forge headers and lock screens,
 * mirroring the adaptive launcher icon's rounded-hex glass aesthetic and upward OTA chevron + arcs.
 */
@Composable
fun OtaForgeBrandMark(
  modifier: Modifier = Modifier,
  size: Dp = 40.dp,
) {
  val corner = size * 0.24f
  Surface(
    modifier = modifier.size(size),
    shape = RoundedCornerShape(corner),
    color = Color(0xFF0F1A2E),
    border =
      BorderStroke(
        width = 1.dp,
        brush =
          Brush.linearGradient(
            colors = listOf(Color(0xFF94A3B8).copy(alpha = 0.65f), Color(0xFF38BDF8).copy(alpha = 0.50f))
          ),
      ),
    tonalElevation = 2.dp,
  ) {
    Canvas(modifier = Modifier.size(size).padding(size * 0.16f)) {
      val w = this.size.width
      val h = this.size.height
      val cx = w / 2f

      drawRoundRect(
        brush =
          Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
          ),
        topLeft = Offset.Zero,
        size = Size(w, h * 0.5f),
        cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
      )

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
    shape = RoundedCornerShape(7.dp),
    color = color.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.36f)),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(5.dp)
            .clip(CircleShape)
            .background(color),
      )
      Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SectionCard(
  title: String,
  subtitle: String? = null,
  trailing: (@Composable () -> Unit)? = null,
  badges: (@Composable () -> Unit)? = null,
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
    modifier = modifier.fillMaxWidth().forgeAnimateSize(),
    shape = RoundedCornerShape(18.dp),
    cornerRadius = 18.dp,
    glowColor = effectiveGlow,
    accentHighlighted = isUrgentAccent,
    contentPadding = 16.dp,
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
      if (badges != null) {
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          badges()
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
      content()
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CollapsibleSection(
  title: String,
  subtitle: String? = null,
  badgeText: String? = null,
  badgeColor: Color = MaterialTheme.colorScheme.primary,
  initiallyExpanded: Boolean = false,
  expandedOverride: Boolean? = null,
  onExpandedChange: ((Boolean) -> Unit)? = null,
  testTag: String? = null,
  content: @Composable () -> Unit,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  var internalExpanded by remember(initiallyExpanded) { mutableStateOf(initiallyExpanded) }
  val expanded = expandedOverride ?: internalExpanded
  val toggleExpanded: () -> Unit = {
    val next = !expanded
    internalExpanded = next
    onExpandedChange?.invoke(next)
  }
  val shape = RoundedCornerShape(14.dp)
  val borderColor by
    animateColorAsState(
      targetValue =
        if (expanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.48f)
        else MaterialTheme.colorScheme.outline.copy(alpha = 0.34f),
      animationSpec = forgeSnappySpring(reducedMotion),
      label = "collapsible_border",
    )

  Surface(
    shape = shape,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f),
    border = BorderStroke(if (expanded) 1.25.dp else 1.dp, borderColor),
    modifier = Modifier.fillMaxWidth().clip(shape),
  ) {
    Column {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clickable { toggleExpanded() }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = title,
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.align(Alignment.CenterVertically),
            )
            if (!badgeText.isNullOrBlank()) {
              StatusBadge(text = badgeText, color = badgeColor)
            }
          }
          if (!subtitle.isNullOrBlank()) {
            Text(
              text = subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
          imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
          contentDescription = if (expanded) "Collapse $title" else "Expand $title",
          tint = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      AnimatedVisibility(
        visible = expanded,
        enter =
          fadeIn(forgeSnappySpring(reducedMotion)) +
            expandVertically(forgeSpatialSpring(reducedMotion)),
        exit =
          fadeOut(forgeTween(ForgeMotionTokens.FAST_MS, reducedMotion)) +
            shrinkVertically(forgeSpatialSpring(reducedMotion)),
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
    shape = RoundedCornerShape(14.dp),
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
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.26f)),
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
        textAlign = TextAlign.Center,
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      if (!actionLabel.isNullOrBlank() && onAction != null) {
        Spacer(modifier = Modifier.height(2.dp))
        OutlinedButton(onClick = onAction, modifier = Modifier.height(48.dp)) {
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
    shape = RoundedCornerShape(12.dp),
    color = accent.copy(alpha = 0.12f),
    border =
      BorderStroke(
        width = 1.dp,
        brush = Brush.linearGradient(colors = listOf(accent.copy(alpha = 0.45f), accent.copy(alpha = 0.18f))),
      ),
  ) {
    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
      Box(
        modifier =
          Modifier
            .width(24.dp)
            .height(2.5.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(accent),
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = value,
        style =
          MaterialTheme.typography.headlineMedium.copy(
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = TABULAR_NUMBERS,
          ),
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
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
    border =
      BorderStroke(
        width = 1.dp,
        brush =
          Brush.linearGradient(
            colors = listOf(Color.White.copy(alpha = 0.22f), MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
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
          style =
            MaterialTheme.typography.labelMedium.copy(
              fontFamily = MonoFontFamily,
              fontFeatureSettings = TABULAR_NUMBERS,
            ),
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
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)),
  ) {
    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = value,
        style =
          MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = TABULAR_NUMBERS,
          ),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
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
    border = BorderStroke(1.dp, color.copy(alpha = 0.25f)),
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

/**
 * Interactive 4-step geometric workflow banner for the Developer Portal,
 * showing current stage, prerequisites, and one-tap navigation across Setup -> Devices -> Author -> Rollout.
 */
@Composable
fun WorkflowStepBanner(
  currentSection: DeveloperSection,
  isConnected: Boolean,
  hasDevicesAndRegions: Boolean,
  hasStagedManifests: Boolean,
  onSelectSection: (DeveloperSection) -> Unit,
  modifier: Modifier = Modifier,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  val sections =
    listOf(
      DeveloperSection.SETUP,
      DeveloperSection.DEVICES,
      DeveloperSection.AUTHORING,
      DeveloperSection.ROLLOUT,
    )
  val completedMap =
    mapOf(
      DeveloperSection.SETUP to isConnected,
      DeveloperSection.DEVICES to hasDevicesAndRegions,
      DeveloperSection.AUTHORING to hasStagedManifests,
      DeveloperSection.ROLLOUT to false,
    )

  LiquidGlassSurface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    cornerRadius = 14.dp,
    glowColor = MaterialTheme.colorScheme.primary,
    accentHighlighted = false,
    contentPadding = 10.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      sections.forEachIndexed { index, sec ->
        val selected = sec == currentSection
        val done = completedMap[sec] == true && !selected
        val accent =
          when {
            selected -> MaterialTheme.colorScheme.primary
            done -> StatusEmerald
            else -> MaterialTheme.colorScheme.onSurfaceVariant
          }
        val bg by
          animateColorAsState(
            targetValue =
              when {
                selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                done -> StatusEmerald.copy(alpha = 0.12f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f)
              },
            animationSpec = forgeSnappySpring(reducedMotion),
            label = "workflow_step_bg_${sec.name}",
          )
        val interactionSource = remember { MutableInteractionSource() }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = bg,
          border =
            BorderStroke(
              width = if (selected) 1.25.dp else 1.dp,
              color =
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                else if (done) StatusEmerald.copy(alpha = 0.38f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
            ),
          modifier =
            Modifier
              .weight(1f)
              .height(48.dp)
              .forgePressScale(interactionSource)
              .clip(RoundedCornerShape(10.dp))
              .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { onSelectSection(sec) },
              )
              .testTag("workflow_step_${sec.name.lowercase()}"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = accent.copy(alpha = if (selected || done) 0.22f else 0.12f),
              modifier = Modifier.size(20.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                if (done) {
                  Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = StatusEmerald,
                    modifier = Modifier.size(13.dp),
                  )
                } else {
                  Text(
                    text = "${index + 1}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                  )
                }
              }
            }
            Spacer(modifier = Modifier.width(5.dp))
            Text(
              text = sec.navLabel,
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
              color = if (selected) MaterialTheme.colorScheme.onSurface else accent,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

/**
 * Clean geometric footer CTA guiding the user to the next step in the OTA Forge workflow.
 */
@Composable
fun NextStepActionBar(
  stepHint: String,
  buttonLabel: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  testTag: String? = null,
) {
  val interactionSource = remember { MutableInteractionSource() }
  LiquidGlassSurface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    cornerRadius = 14.dp,
    glowColor = MaterialTheme.colorScheme.primary,
    accentHighlighted = true,
    contentPadding = 14.dp,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = stepHint,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Button(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
        interactionSource = interactionSource,
        modifier =
          Modifier
            .fillMaxWidth()
            .height(48.dp)
            .forgePressScale(interactionSource)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
      ) {
        Text(
          text = buttonLabel,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
      }
    }
  }
}
