package com.example.ui.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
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
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusEmerald

@Composable
fun PortalEntryScreen(
  config: GitHubConfig,
  deviceCount: Int,
  regionCount: Int,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  onSelectPortal: (PortalRoute) -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item {
      Column(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          StatusBadge(
            text = "SINGLE REPO • DUAL PORTAL",
            color = MaterialTheme.colorScheme.primary,
          )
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

        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = "OTA Forge",
          style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text =
            "Select a standalone portal below. Both portals share one GitHub backend while keeping consumer updates and release engineering strictly isolated.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(14.dp))
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.CloudSync,
              contentDescription = null,
              tint = if (config.isValidRepoConfig()) StatusEmerald else MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  if (config.isValidRepoConfig())
                    "${config.owner}/${config.repo} @ ${config.branch} (${config.dataRoot})"
                  else "GitHub repository not configured yet",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "$deviceCount registered devices • $regionCount regional ROM variants",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }

    item {
      Column(
        modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        PortalChoiceCard(
          routeLabel = "/user",
          badgeText = "CONSUMER OTA",
          title = "User Portal",
          subtitle = "Flagship Android System Update & Dual ROM Downloader",
          highlights =
            listOf(
              "Clean System Update check with live countdown & rollout slab status",
              "Independent Incremental OTA & Full ROM download cards",
              "One-click SHA-256 copy & client-side local ZIP verification",
            ),
          icon = Icons.Filled.SystemUpdate,
          accent = MaterialTheme.colorScheme.primary,
          onClick = { onSelectPortal(PortalRoute.USER) },
          testTag = "enter_user_portal_card",
        )

        PortalChoiceCard(
          routeLabel = "/developer",
          badgeText = "RELEASE ENGINEERING",
          title = "Developer Portal",
          subtitle = "Multi-Device Release Suite, Delta Chains & GitHub Sync",
          highlights =
            listOf(
              "Telemetry dashboard & live device-by-region release matrix",
              "Bulk clone & batch publisher across 13–40+ regional ROM builds",
              "Slab promotion, emergency halt/rollback, query simulator & JSON diff commit",
            ),
          icon = Icons.Filled.AdminPanelSettings,
          accent = MaterialTheme.colorScheme.secondary,
          onClick = { onSelectPortal(PortalRoute.DEVELOPER) },
          testTag = "enter_developer_portal_card",
        )
      }
    }
  }
}

@Composable
private fun PortalChoiceCard(
  routeLabel: String,
  badgeText: String,
  title: String,
  subtitle: String,
  highlights: List<String>,
  icon: ImageVector,
  accent: Color,
  onClick: () -> Unit,
  testTag: String,
) {
  val shape = RoundedCornerShape(22.dp)
  val borderBrush =
    Brush.linearGradient(
      colors = listOf(accent.copy(alpha = 0.65f), MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    )
  val bgBrush =
    Brush.verticalGradient(
      colors =
        listOf(
          MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
          accent.copy(alpha = 0.08f),
        )
    )

  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(shape)
        .clickable(onClick = onClick)
        .testTag(testTag),
    shape = shape,
    color = Color.Transparent,
    border = BorderStroke(1.2.dp, borderBrush),
    tonalElevation = 4.dp,
  ) {
    Column(
      modifier = Modifier.background(bgBrush).padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = accent.copy(alpha = 0.16f),
            modifier = Modifier.size(48.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(26.dp),
              )
            }
          }
          Column {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              StatusBadge(text = badgeText, color = accent)
              Text(
                text = routeLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = title,
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowForward,
          contentDescription = "Open $title",
          tint = accent,
        )
      }

      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        highlights.forEach { line ->
          Text(
            text = "• $line",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }
  }
}
