package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusSlate
import com.example.ui.theme.StatusViolet
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.adaptiveSemanticInk
import com.example.ui.theme.forgeAnimateSize
import com.example.ui.theme.forgeCollapseExit
import com.example.ui.theme.forgeExpandEnter
import com.example.ui.theme.forgeSnappySpring

/**
 * Crisp minimal NextOS geometric mark matching flagship OS updater restraint.
 */
@Composable
fun NextOsBrandMark(
  modifier: Modifier = Modifier,
  size: Dp = 40.dp,
  onClick: (() -> Unit)? = null,
) {
  val corner = size * 0.28f
  val reducedMotion = LocalPrefersReducedMotion.current
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val isHovered by interactionSource.collectIsHoveredAsState()
  val scale by
    animateFloatAsState(
      targetValue =
        when {
          reducedMotion || onClick == null -> 1f
          isPressed -> 0.94f
          isHovered -> 1.04f
          else -> 1f
        },
      animationSpec = forgeSnappySpring(reducedMotion),
      label = "brand_mark_scale",
    )

  Surface(
    modifier =
      modifier
        .size(size)
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
        }
        .then(
          if (onClick != null) {
            Modifier.clickable(
              interactionSource = interactionSource,
              indication = null,
              onClick = onClick,
            )
          } else {
            Modifier
          },
        ),
    shape = RoundedCornerShape(corner),
    color = Color(0xFF12141E),
    contentColor = Color.White,
    border =
      BorderStroke(
        width = 1.dp,
        brush =
          Brush.linearGradient(
            listOf(
              Color.White.copy(alpha = 0.42f),
              MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
              MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f),
            ),
          ),
      ),
    tonalElevation = 0.dp,
  ) {
    val primaryTint = MaterialTheme.colorScheme.primary
    val secondaryTint = MaterialTheme.colorScheme.secondary
    Canvas(modifier = Modifier.size(size).padding(size * 0.21f)) {
      val w = this.size.width
      val h = this.size.height
      if (w <= 1f || h <= 1f) return@Canvas
      val strokePx = (w * 0.20f).coerceAtLeast(2f)
      val leftX = w * 0.18f
      val rightX = w * 0.82f
      val topY = h * 0.14f
      val bottomY = h * 0.86f

      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(primaryTint.copy(alpha = 0.28f), Color.Transparent),
            center = Offset(w * 0.5f, h * 0.5f),
            radius = w * 0.56f,
          ),
        radius = w * 0.56f,
        center = Offset(w * 0.5f, h * 0.5f),
      )
      drawLine(
        brush =
          Brush.linearGradient(
            colors = listOf(primaryTint, Color.White, secondaryTint),
            start = Offset(leftX, topY),
            end = Offset(rightX, bottomY),
          ),
        start = Offset(leftX, topY),
        end = Offset(rightX, bottomY),
        strokeWidth = strokePx * 0.90f,
        cap = StrokeCap.Round,
      )
      drawLine(
        color = Color.White,
        start = Offset(leftX, topY),
        end = Offset(leftX, bottomY),
        strokeWidth = strokePx,
        cap = StrokeCap.Round,
      )
      drawLine(
        color = secondaryTint,
        start = Offset(rightX, topY),
        end = Offset(rightX, bottomY),
        strokeWidth = strokePx,
        cap = StrokeCap.Round,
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
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val inkColor = adaptiveSemanticInk(color, isDark)
  Surface(
    modifier = modifier,
    shape = ForgeShapeTokens.ExtraSmall,
    color = color.copy(alpha = if (isDark) 0.14f else 0.11f),
    border =
      BorderStroke(
        width = 1.dp,
        brush =
          Brush.linearGradient(
            listOf(
              Color.White.copy(alpha = if (isDark) 0.34f else 0.85f),
              inkColor.copy(alpha = 0.32f),
            ),
          ),
      ),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(6.dp)
            .clip(CircleShape)
            .background(inkColor),
      )
      Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = inkColor,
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
      ReleaseChannel.CB -> StatusViolet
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
    shape = ForgeShapeTokens.Medium,
    cornerRadius = ForgeCornerRadius.Medium,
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
      if (badges != null) {
        Spacer(modifier = Modifier.height(10.dp))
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
  val headerInteraction = remember { MutableInteractionSource() }

  LiquidGlassSurface(
    shape = ForgeShapeTokens.Medium,
    cornerRadius = ForgeCornerRadius.Medium,
    glowColor = if (expanded) badgeColor else MaterialTheme.colorScheme.primary,
    accentHighlighted = expanded,
    modifier = Modifier.fillMaxWidth().forgeAnimateSize(),
  ) {
    Column {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .glowyInteractive(
              interactionSource = headerInteraction,
              shape = ForgeShapeTokens.Medium,
              cornerRadius = ForgeCornerRadius.Medium,
              glowColor = if (expanded) badgeColor else MaterialTheme.colorScheme.primary,
              isSelected = expanded,
            )
            .clickable(
              interactionSource = headerInteraction,
              indication = null,
              onClick = toggleExpanded,
            )
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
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
        enter = forgeExpandEnter(reducedMotion),
        exit = forgeCollapseExit(reducedMotion),
      ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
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
  LiquidGlassSurface(
    modifier = modifier.fillMaxWidth(),
    shape = ForgeShapeTokens.Medium,
    cornerRadius = ForgeCornerRadius.Medium,
    glowColor = MaterialTheme.colorScheme.primary,
    contentPadding = 18.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        shape = ForgeShapeTokens.ExtraSmall,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        modifier = Modifier.size(46.dp),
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
        ForgeOutlinedButton(onClick = onAction) {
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
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val inkAccent = adaptiveSemanticInk(accent, isDark)
  LiquidGlassSurface(
    modifier = modifier,
    shape = ForgeShapeTokens.Medium,
    cornerRadius = ForgeCornerRadius.Medium,
    glowColor = accent,
    accentHighlighted = true,
    contentPadding = 14.dp,
  ) {
    Column {
      Box(
        modifier =
          Modifier
            .width(26.dp)
            .height(3.dp)
            .clip(CircleShape)
            .background(inkAccent),
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = value,
        style =
          MaterialTheme.typography.headlineMedium.copy(
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = TABULAR_NUMBERS,
          ),
        color = inkAccent,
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
  LiquidGlassSurface(
    shape = ForgeShapeTokens.Small,
    cornerRadius = ForgeCornerRadius.Small,
    glowColor = MaterialTheme.colorScheme.primary,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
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
      ForgeIconButton(
        onClick = {
          if (sha256.isNotBlank()) {
            clipboard.setText(AnnotatedString(sha256))
            onCopied("SHA-256 copied to clipboard")
          }
        },
        modifier = Modifier.testTag(testTag),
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
  LiquidGlassSurface(
    modifier = modifier,
    shape = ForgeShapeTokens.ExtraSmall,
    cornerRadius = ForgeCornerRadius.ExtraSmall,
    glowColor = MaterialTheme.colorScheme.primary,
    contentPadding = 10.dp,
  ) {
    Column {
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
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val isBlocked = step.reason.startsWith("Blocked", ignoreCase = true)
  val rawColor =
    when {
      step.passed -> StatusEmerald
      isBlocked -> StatusCoral
      else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
  val color =
    if (step.passed || isBlocked) adaptiveSemanticInk(rawColor, isDark)
    else rawColor
  LiquidGlassSurface(
    shape = ForgeShapeTokens.Small,
    cornerRadius = ForgeCornerRadius.Small,
    glowColor = rawColor,
    accentHighlighted = isBlocked || step.passed,
    contentPadding = 12.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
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
          if (check.startsWith("Pass", ignoreCase = true)) adaptiveSemanticInk(StatusEmerald, isDark)
          else if (check.startsWith("Blocked", ignoreCase = true)) adaptiveSemanticInk(StatusCoral, isDark)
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
    shape = ForgeShapeTokens.Medium,
    cornerRadius = ForgeCornerRadius.Medium,
    glowColor = MaterialTheme.colorScheme.primary,
    accentHighlighted = false,
    contentPadding = 10.dp,
  ) {
    val scrollState = rememberScrollState()
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .horizontalScroll(scrollState),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                done -> StatusEmerald.copy(alpha = 0.14f)
                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f)
              },
            animationSpec = forgeSnappySpring(reducedMotion),
            label = "workflow_step_bg_${sec.name}",
          )
        val interactionSource = remember { MutableInteractionSource() }
        Surface(
          shape = ForgeShapeTokens.ExtraSmall,
          color = bg,
          border =
            BorderStroke(
              width = if (selected) 1.25.dp else 1.dp,
              color =
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                else if (done) StatusEmerald.copy(alpha = 0.44f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.22f),
            ),
          modifier =
            Modifier
              .widthIn(min = 88.dp)
              .height(48.dp)
              .glowyInteractive(
                interactionSource = interactionSource,
                shape = ForgeShapeTokens.ExtraSmall,
                cornerRadius = ForgeCornerRadius.ExtraSmall,
                glowColor = accent,
                isSelected = selected,
              )
              .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { onSelectSection(sec) },
              )
              .testTag("workflow_step_${sec.name.lowercase()}"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp),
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
                    tint = adaptiveSemanticInk(StatusEmerald, MaterialTheme.colorScheme.background.red < 0.2f),
                    modifier = Modifier.size(12.dp),
                  )
                } else {
                  Text(
                    text = "${index + 1}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                    maxLines = 1,
                    softWrap = false,
                  )
                }
              }
            }
            Spacer(modifier = Modifier.width(6.dp))
            val stepLabel =
              when (sec) {
                DeveloperSection.SETUP -> "Setup"
                DeveloperSection.DEVICES -> "Devices"
                DeveloperSection.AUTHORING -> "Build"
                DeveloperSection.ROLLOUT -> "Release"
                else -> sec.navLabel
              }
            Text(
              text = stepLabel,
              style =
                MaterialTheme.typography.labelMedium.copy(
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
              color = if (selected) MaterialTheme.colorScheme.onSurface else accent,
              maxLines = 1,
              softWrap = false,
            )
          }
        }
      }
    }
  }
}

/**
 * Clean geometric footer CTA guiding the user to the next step in the NextOS workflow.
 */
@Composable
fun NextStepActionBar(
  stepHint: String,
  buttonLabel: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  testTag: String? = null,
) {
  LiquidGlassSurface(
    modifier = modifier.fillMaxWidth(),
    shape = ForgeShapeTokens.Medium,
    cornerRadius = ForgeCornerRadius.Medium,
    glowColor = MaterialTheme.colorScheme.primary,
    accentHighlighted = true,
    contentPadding = 16.dp,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = stepHint,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      ForgeButton(
        onClick = onClick,
        modifier =
          Modifier
            .fillMaxWidth()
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
