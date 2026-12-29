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

  fun palette(isDark: Boolean): DevWorkspacePalette =
    if (isDark) {
      DevWorkspacePalette(
        canvas = Color(0xFF070C16),
        rail = Color(0xFF0C1423),
        topBar = Color(0xFF0B1220),
        surface = Color(0xFF10192B),
        surfaceMuted = Color(0xFF162238),
        hairline = Color(0xFF22314A),
        activeTint = Color(0xFF152946),
        activeBorder = Color(0xFF38BDF8),
        accent = Color(0xFF38BDF8),
        onSurface = Color(0xFFF1F5F9),
        onSurfaceMuted = Color(0xFF94A3B8),
      )
    } else {
      DevWorkspacePalette(
        canvas = Color(0xFFF2F5FA),
        rail = Color(0xFFFFFFFF),
        topBar = Color(0xFFFFFFFF),
        surface = Color(0xFFFFFFFF),
        surfaceMuted = Color(0xFFEBF0F7),
        hairline = Color(0xFFD2DCEB),
        activeTint = Color(0xFFE0F2FE),
        activeBorder = Color(0xFF0284C7),
        accent = Color(0xFF0284C7),
        onSurface = Color(0xFF0F172A),
        onSurfaceMuted = Color(0xFF475569),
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
          Surface(
            shape = DevWorkspaceTokens.BadgeCorner,
            color = StatusAmber.copy(alpha = 0.18f),
          ) {
            Text(
              text = if (badgeCount > 99) "99+" else badgeCount.toString(),
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
              color = StatusAmber,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
      }
    }
  }
}

/**
 * Thumb-friendly 5-tab bottom navigation bar for compact phones, honoring system navigation bar insets.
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
                .clip(RoundedCornerShape(14.dp))
                .background(pillBg)
                .padding(horizontal = 14.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
          ) {
            Box(contentAlignment = Alignment.TopEnd) {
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
                  modifier = Modifier.padding(start = 14.dp),
                ) {
                  Text(
                    text = if (item.badgeCount > 9) "9+" else item.badgeCount.toString(),
                    style =
                      MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                      ),
                    color = Color(0xFF0F172A),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.dp),
                  )
                }
              }
            }
          }
          Spacer(modifier = Modifier.height(2.dp))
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
 * Clean segmented sub-tab bar displayed under the top bar for grouped tabs (Releases & Hub).
 */
@Composable
internal fun DevWorkspaceSubTabBar(
  items: List<DevNavItemSpec>,
  palette: DevWorkspacePalette,
  modifier: Modifier = Modifier,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  Surface(
    shape = DevWorkspaceTokens.ItemCorner,
    color = palette.surfaceMuted,
    border = BorderStroke(1.dp, palette.hairline),
    modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      items.forEach { item ->
        val bg by
          animateColorAsState(
            targetValue = if (item.selected) palette.surface else Color.Transparent,
            animationSpec = forgeSnappySpring(reducedMotion),
            label = "dev_subtab_bg_${item.key}",
          )
        val border =
          if (item.selected) BorderStroke(1.dp, palette.activeBorder.copy(alpha = 0.5f)) else null
        Surface(
          shape = RoundedCornerShape(9.dp),
          color = bg,
          border = border,
          modifier =
            Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(9.dp))
              .clickable(onClick = item.onClick)
              .testTag(item.testTag),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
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
                MaterialTheme.typography.labelMedium.copy(
                  fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium,
                ),
              color = if (item.selected) palette.onSurface else palette.onSurfaceMuted,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (item.badgeCount != null && item.badgeCount > 0) {
              Spacer(modifier = Modifier.width(5.dp))
              Text(
                text = "(${item.badgeCount})",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = palette.accent,
                maxLines = 1,
              )
            }
          }
        }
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
