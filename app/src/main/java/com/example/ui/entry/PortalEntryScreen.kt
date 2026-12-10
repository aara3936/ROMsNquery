package com.example.ui.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudDone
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.GitHubConfig
import com.example.ui.PortalRoute
import com.example.ui.components.GlowingRippleOrb
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.OtaForgeBrandMark
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusEmerald

@OptIn(ExperimentalFoundationApi::class)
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
  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item {
      Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
              Modifier
                .clip(RoundedCornerShape(14.dp))
                .combinedClickable(
                  onClick = {},
                  onLongClick = { onSelectPortal(PortalRoute.DEVELOPER) },
                )
                .testTag("entry_brand_header"),
          ) {
            OtaForgeBrandMark(size = 46.dp)
            Column {
              Text(
                text = "OTA Forge",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
              )
              Text(
                text = "Enterprise ROM & Firmware Suite",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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

        Spacer(modifier = Modifier.height(16.dp))
        val serverReady = config.isValidRepoConfig()
        val statusColor = if (serverReady) StatusEmerald else MaterialTheme.colorScheme.primary
        LiquidGlassSurface(
          shape = RoundedCornerShape(18.dp),
          cornerRadius = 18.dp,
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
                  if (serverReady) "OTA Cloud Update Service Ready"
                  else "Update Service Setup Required",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "$deviceCount device profiles • $regionCount regional channels",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            StatusBadge(
              text = if (serverReady) "Online" else "Setup",
              color = statusColor,
            )
          }
        }
      }
    }

    item {
      Column(
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        PortalChoiceCard(
          routeLabel = "/user",
          badgeText = "Public • Read-Only",
          badgeIcon = Icons.Filled.Public,
          title = "User Portal",
          subtitle = "Check for system updates, view compatibility diagnostics, and download OTA or Full ROM ZIPs.",
          highlights =
            listOf(
              "Live system update checker via cloud OTA feeds",
              "Independent Incremental OTA & Full ROM downloaders",
              "SHA-256 checksum & local ZIP file verification",
            ),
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
            title = "Developer Portal",
            subtitle = "Manage remote sync credentials, devices, regions, build authoring, rollout slabs, and emergency controls.",
            highlights =
              listOf(
                "SHA-256 PIN gate with auto-lock & authenticated remote commits",
                "Multi-region cloning, auto-digest, & delta path matrix",
                "Rollout slabs, OEM query simulator, kill-switch & audit log",
              ),
            icon = Icons.Filled.AdminPanelSettings,
            accent = MaterialTheme.colorScheme.secondary,
            actionLabel = "Unlock Developer Console",
            onClick = { onSelectPortal(PortalRoute.DEVELOPER) },
            testTag = "enter_developer_portal_card",
          )
        } else {
          Text(
            text = "Consumer Mode active • Hold the OTA Forge badge above to open Developer Console",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun PortalChoiceCard(
  routeLabel: String,
  badgeText: String,
  badgeIcon: ImageVector,
  title: String,
  subtitle: String,
  highlights: List<String>,
  icon: ImageVector,
  accent: Color,
  actionLabel: String,
  onClick: () -> Unit,
  testTag: String,
) {
  val shape = RoundedCornerShape(24.dp)
  LiquidGlassSurface(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(shape)
        .clickable(onClick = onClick)
        .testTag(testTag),
    shape = shape,
    cornerRadius = 24.dp,
    glowColor = accent,
    accentHighlighted = true,
    contentPadding = 20.dp,
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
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
          Column {
            Text(
              text = title,
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = routeLabel,
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = accent.copy(alpha = 0.12f),
          border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(badgeIcon, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
            Text(
              text = badgeText.uppercase(),
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = accent,
            )
          }
        }
      }

      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        highlights.forEach { line ->
          Text(
            text = "• $line",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.14f),
        border =
          BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(colors = listOf(Color.White.copy(alpha = 0.35f), accent.copy(alpha = 0.35f))),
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
