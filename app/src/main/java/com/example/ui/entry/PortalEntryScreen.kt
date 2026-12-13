package com.example.ui.entry

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.GitHubConfig
import com.example.ui.PortalRoute
import com.example.ui.components.FloatingGlassBarSurface
import com.example.ui.components.GlowingRippleOrb
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.OtaForgeBrandMark
import com.example.ui.components.StatusBadge
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.forgePressScale
import com.example.ui.theme.forgeSnappySpring
import com.example.ui.theme.forgeSpring

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun PortalEntryScreen(
  config: GitHubConfig,
  deviceCount: Int,
  regionCount: Int,
  hideDeveloperEntry: Boolean,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  onSelectPortal: (PortalRoute) -> Unit,
  modifier: Modifier = Modifier,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  var visible by remember { mutableStateOf(reducedMotion) }
  LaunchedEffect(Unit) { visible = true }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item {
      Column(
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        FloatingGlassBarSurface(
          shape = RoundedCornerShape(20.dp),
          glowColor = MaterialTheme.colorScheme.primary,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              modifier =
                Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(12.dp))
                  .combinedClickable(
                    onClick = {},
                    onLongClick = { onSelectPortal(PortalRoute.DEVELOPER) },
                  )
                  .testTag("entry_brand_header"),
            ) {
              OtaForgeBrandMark(size = 44.dp)
              Column {
                Text(
                  text = "OTA Forge",
                  style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                  text = "System Update & Release Suite",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            IconButton(
              onClick = onToggleTheme,
              modifier = Modifier.size(48.dp).testTag("entry_toggle_theme"),
            ) {
              Icon(
                imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                contentDescription = "Toggle dark or light theme",
              )
            }
          }
        }

        val serverReady = config.isValidRepoConfig()
        val statusColor = if (serverReady) StatusEmerald else MaterialTheme.colorScheme.primary
        LiquidGlassSurface(
          shape = RoundedCornerShape(16.dp),
          cornerRadius = 16.dp,
          glowColor = statusColor,
          accentHighlighted = serverReady,
          contentPadding = 14.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.CloudDone,
              contentDescription = null,
              tint = statusColor,
              modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  if (serverReady) "OTA Cloud Feed Connected"
                  else "Feed Setup Required",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text =
                  if (serverReady) {
                    "${config.owner}/${config.repo} • $deviceCount device(s) • $regionCount region(s)"
                  } else {
                    "$deviceCount device profile(s) • $regionCount regional channel(s)"
                  },
                style =
                  MaterialTheme.typography.bodySmall.copy(
                    fontFeatureSettings = TABULAR_NUMBERS,
                  ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            StatusBadge(
              text = if (serverReady) "Live" else "Setup",
              color = statusColor,
            )
          }
        }
      }
    }

    item {
      AnimatedVisibility(
        visible = visible,
        enter =
          fadeIn(forgeSnappySpring(reducedMotion)) +
            slideInVertically(forgeSpring(reducedMotion = reducedMotion)) { it / 12 },
      ) {
        Column(
          modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          PortalChoiceCard(
            routeLabel = "/user",
            badgeText = "Public • Read-Only",
            badgeIcon = Icons.Filled.Public,
            title = "User Portal",
            subtitle = "Check for OTA updates, verify package SHA-256 checksums, and download Incremental or Full ROMs.",
            icon = Icons.Filled.SystemUpdate,
            accent = MaterialTheme.colorScheme.primary,
            actionLabel = "Open User Portal",
            onClick = { onSelectPortal(PortalRoute.USER) },
            testTag = "enter_user_portal_card",
          )

          if (!hideDeveloperEntry) {
            PortalChoiceCard(
              routeLabel = "/developer",
              badgeText = "PIN Protected",
              badgeIcon = Icons.Filled.Lock,
              title = "Developer Mode",
              subtitle = "Configure GitHub sync & credentials, manage devices and regions, author releases, and control rollouts.",
              icon = Icons.Filled.Code,
              accent = MaterialTheme.colorScheme.secondary,
              actionLabel = "Open Developer Mode",
              onClick = { onSelectPortal(PortalRoute.DEVELOPER) },
              testTag = "enter_developer_portal_card",
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PortalChoiceCard(
  routeLabel: String,
  badgeText: String,
  badgeIcon: ImageVector,
  title: String,
  subtitle: String,
  icon: ImageVector,
  accent: Color,
  actionLabel: String,
  onClick: () -> Unit,
  testTag: String,
) {
  val shape = RoundedCornerShape(20.dp)
  val interactionSource = remember { MutableInteractionSource() }
  LiquidGlassSurface(
    modifier =
      Modifier
        .fillMaxWidth()
        .forgePressScale(interactionSource)
        .clip(shape)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          onClick = onClick,
        )
        .testTag(testTag),
    shape = shape,
    cornerRadius = 20.dp,
    glowColor = accent,
    accentHighlighted = true,
    contentPadding = 18.dp,
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        GlowingRippleOrb(
          glowColor = accent,
          isActivePulse = true,
          size = 56.dp,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(24.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = routeLabel,
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.align(Alignment.CenterVertically),
            )
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = accent.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, accent.copy(alpha = 0.36f)),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Icon(badgeIcon, contentDescription = null, tint = accent, modifier = Modifier.size(12.dp))
                Text(
                  text = badgeText.uppercase(),
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = accent,
                )
              }
            }
          }
        }
      }

      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.14f),
        border =
          BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(colors = listOf(accent.copy(alpha = 0.55f), accent.copy(alpha = 0.24f))),
          ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = actionLabel,
            style = MaterialTheme.typography.labelLarge,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = actionLabel,
            tint = accent,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}
