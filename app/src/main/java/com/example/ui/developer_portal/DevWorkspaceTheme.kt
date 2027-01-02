package com.example.ui.developer_portal

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.adaptiveSemanticInk
import com.example.ui.theme.forgeSnappySpring

/**
 * Dedicated scoped style namespace for the full-width Developer Mode workspace shell.
 * Clean architectural surfaces with high contrast, crisp hairlines, and proper ripples.
 */
@Immutable
data class DevWorkspacePalette(
  val canvas: Color,
  val rail: Color,
  val topBar: Color,
  val surface: Color,
  val surfaceMuted: Color,
  val hairline: Color,
  val activeTint: Color,
  val activeBorder: Color,
  val accent: Color,
  val onSurface: Color,
  val onSurfaceMuted: Color,
)

object DevWorkspaceTokens {
  val RailExpandedWidth = 232.dp
  val RailCollapsedWidth = 74.dp
  val TopBarMinHeight = 60.dp
  val ItemCorner = RoundedCornerShape(12.dp)
  val BadgeCorner = RoundedCornerShape(6.dp)
  val PanelCorner = RoundedCornerShape(14.dp)

  @androidx.compose.runtime.Composable
  fun palette(isDark: Boolean): DevWorkspacePalette {
    val cs = androidx.compose.material3.MaterialTheme.colorScheme
    return DevWorkspacePalette(
      canvas = Color.Transparent,
      rail = if (isDark) Color(0xFF12151E).copy(alpha = 0.84f) else Color.White.copy(alpha = 0.86f),
      topBar = if (isDark) Color(0xFF12151E).copy(alpha = 0.86f) else Color.White.copy(alpha = 0.88f),
      surface = if (isDark) Color(0xFF181C27).copy(alpha = 0.78f) else Color.White.copy(alpha = 0.84f),
      surfaceMuted = if (isDark) Color(0xFF1F2433).copy(alpha = 0.72f) else Color(0xFFECEFF6).copy(alpha = 0.88f),
      hairline = cs.outlineVariant.copy(alpha = if (isDark) 0.55f else 0.70f),
      activeTint = cs.primary.copy(alpha = if (isDark) 0.18f else 0.12f),
      activeBorder = cs.primary,
      accent = cs.primary,
      onSurface = cs.onSurface,
      onSurfaceMuted = cs.onSurfaceVariant,
    )
  }
}

internal data class DevNavItemSpec(
  val key: String,
  val label: String,
  val icon: ImageVector,
  val selectedIcon: ImageVector,
  val selected: Boolean,
  val badgeCount: Int? = null,
  val testTag: String,
  val onClick: () -> Unit,
)

@Composable
internal fun DevWorkspaceRailItem(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  expanded: Boolean,
  palette: DevWorkspacePalette,
  badgeCount: Int? = null,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  val bg by
    animateColorAsState(
      targetValue = if (selected) palette.activeTint else Color.Transparent,
      animationSpec = forgeSnappySpring(reducedMotion),
      label = "ws_rail_bg_$label",
    )
  val border = if (selected) BorderStroke(1.dp, palette.activeBorder.copy(alpha = 0.55f)) else null

  Surface(
    shape = DevWorkspaceTokens.ItemCorner,
    color = bg,
    border = border,
    modifier =
      modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(DevWorkspaceTokens.ItemCorner)
        .clickable(onClick = onClick)
        .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = if (expanded) 12.dp else 8.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = if (expanded) Arrangement.spacedBy(10.dp) else Arrangement.Center,
    ) {
      if (selected && expanded) {
        Box(
          modifier =
            Modifier
              .width(3.dp)
              .height(20.dp)
              .clip(RoundedCornerShape(2.dp))
              .background(palette.accent),
        )
      }
      Box(contentAlignment = Alignment.TopEnd) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = if (selected) palette.accent else palette.onSurfaceMuted,
          modifier = Modifier.size(20.dp),
        )
        if (!expanded && badgeCount != null && badgeCount > 0) {
          Box(
            modifier =
              Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(StatusAmber),
          )
        }
      }
      if (expanded) {
        Text(
          text = label,
          style =
            MaterialTheme.typography.labelLarge.copy(
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
          color = if (selected) palette.onSurface else palette.onSurfaceMuted,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        if (badgeCount != null && badgeCount > 0) {
          val isDark = MaterialTheme.colorScheme.background.red < 0.2f
          Surface(
            shape = DevWorkspaceTokens.BadgeCorner,
            color = StatusAmber.copy(alpha = 0.18f),
          ) {
            Text(
              text = if (badgeCount > 99) "99+" else badgeCount.toString(),
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
              color = adaptiveSemanticInk(StatusAmber, isDark),
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
      }
    }
  }
}

/**
 * Clean 4-tab bottom navigation bar for compact phones, honoring system navigation bar insets.
 */
@Composable
internal fun DevWorkspaceBottomNavBar(
  items: List<DevNavItemSpec>,
  palette: DevWorkspacePalette,
  modifier: Modifier = Modifier,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .background(palette.topBar)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .testTag("dev_bottom_nav_bar"),
  ) {
    HorizontalDivider(color = palette.hairline)
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      items.forEach { item ->
        val pillBg by
          animateColorAsState(
            targetValue = if (item.selected) palette.activeTint else Color.Transparent,
            animationSpec = forgeSnappySpring(reducedMotion),
            label = "dev_nav_pill_${item.key}",
          )
        val tint = if (item.selected) palette.accent else palette.onSurfaceMuted
        Column(
          modifier =
            Modifier
              .weight(1f)
              .heightIn(min = 56.dp)
              .clip(DevWorkspaceTokens.ItemCorner)
              .clickable(onClick = item.onClick)
              .padding(vertical = 4.dp)
              .testTag(item.testTag),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Box(
            modifier =
              Modifier
                .clip(RoundedCornerShape(15.dp))
                .background(pillBg)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = if (item.selected) item.selectedIcon else item.icon,
                contentDescription = item.label,
                tint = tint,
                modifier = Modifier.size(22.dp),
              )
              if (item.badgeCount != null && item.badgeCount > 0) {
                Surface(
                  shape = CircleShape,
                  color = StatusAmber,
                  modifier = Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-5).dp),
                ) {
                  Text(
                    text = if (item.badgeCount > 9) "9+" else item.badgeCount.toString(),
                    style =
                      MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                      ),
                    color = Color(0xFF0E0B1A),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                  )
                }
              }
            }
          }
          Spacer(modifier = Modifier.height(3.dp))
          Text(
            text = item.label,
            style =
              MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium,
              ),
            color = if (item.selected) palette.onSurface else palette.onSurfaceMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

/**
 * Lightweight single-line underline sub-tab bar shown only for grouped tabs (Devices, Releases, Tools).
 */
@Composable
internal fun DevWorkspaceSubTabBar(
  items: List<DevNavItemSpec>,
  palette: DevWorkspacePalette,
  modifier: Modifier = Modifier,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .background(palette.topBar),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    items.forEach { item ->
      val indicatorColor by
        animateColorAsState(
          targetValue = if (item.selected) palette.accent else Color.Transparent,
          animationSpec = forgeSnappySpring(reducedMotion),
          label = "dev_subtab_ind_${item.key}",
        )
      Box(
        modifier =
          Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clickable(onClick = item.onClick)
            .testTag(item.testTag),
        contentAlignment = Alignment.Center,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = if (item.selected) item.selectedIcon else item.icon,
            contentDescription = null,
            tint = if (item.selected) palette.accent else palette.onSurfaceMuted,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = item.label,
            style =
              MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium,
              ),
            color = if (item.selected) palette.onSurface else palette.onSurfaceMuted,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (item.badgeCount != null && item.badgeCount > 0) {
            Spacer(modifier = Modifier.width(5.dp))
            Surface(
              shape = DevWorkspaceTokens.BadgeCorner,
              color = palette.activeTint,
            ) {
              Text(
                text = if (item.badgeCount > 99) "99+" else "${item.badgeCount}",
                style =
                  MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                  ),
                color = palette.accent,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
              )
            }
          }
        }
        Box(
          modifier =
            Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth(0.72f)
              .height(2.5.dp)
              .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
              .background(indicatorColor),
        )
      }
    }
  }
}

@Composable
internal fun DevWorkspaceSurfacePanel(
  palette: DevWorkspacePalette,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  Surface(
    shape = DevWorkspaceTokens.PanelCorner,
    color = palette.surface,
    contentColor = palette.onSurface,
    border = BorderStroke(1.dp, palette.hairline),
    modifier = modifier.fillMaxWidth(),
  ) {
    CompositionLocalProvider(LocalContentColor provides palette.onSurface) {
      Box(modifier = Modifier.padding(16.dp)) {
        content()
      }
    }
  }
}

/**
 * Reusable row enforcing a dedicated right-aligned toggle column so labels never collide with switches.
 */
@Composable
internal fun DevWorkspaceToggleRow(
  title: String,
  subtitle: String,
  control: @Composable () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurface,
      )
      if (subtitle.isNotBlank()) {
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Box(
      modifier = Modifier.widthIn(min = 56.dp),
      contentAlignment = Alignment.CenterEnd,
    ) {
      control()
    }
  }
}
