package com.example.ui.entry

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.GitHubConfig
import com.example.data.model.NextOsConfig
import com.example.ui.PortalRoute
import com.example.ui.components.FloatingGlassBarSurface
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.GlowingRippleOrb
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.NextOsBrandMark
import com.example.ui.components.StatusBadge
import com.example.ui.components.glowyInteractive
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.adaptiveSemanticInk
import com.example.ui.theme.forgeExpandEnter
import com.example.ui.theme.forgeListPlacementSpring
import com.example.ui.theme.forgeTween

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun PortalEntryScreen(
  config: GitHubConfig,
  deviceCount: Int,
  regionCount: Int,
  hideDeveloperEntry: Boolean,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  onOpenAbout: () -> Unit = {},
  onSelectPortal: (PortalRoute) -> Unit,
  modifier: Modifier = Modifier,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  var visible by remember { mutableStateOf(reducedMotion) }
  LaunchedEffect(Unit) { visible = true }

  val serverReady = config.isValidRepoConfig()
  val feedAccent = if (serverReady) StatusEmerald else MaterialTheme.colorScheme.primary

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 84.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item(key = "entry_top_bar") {
      FloatingGlassBarSurface(
        shape = ForgeShapeTokens.Medium,
        glowColor = MaterialTheme.colorScheme.primary,
        modifier =
          Modifier
            .animateItem(
              fadeInSpec = forgeTween(reducedMotion = reducedMotion),
              placementSpec = forgeListPlacementSpring(reducedMotion),
              fadeOutSpec = forgeTween(reducedMotion = reducedMotion),
            )
            .widthIn(max = 720.dp)
            .fillMaxWidth(),
      ) {
        val headerInteraction = remember { MutableInteractionSource() }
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
                .clip(ForgeShapeTokens.ExtraSmall)
                .glowyInteractive(
                  interactionSource = headerInteraction,
                  shape = ForgeShapeTokens.ExtraSmall,
                  cornerRadius = ForgeCornerRadius.ExtraSmall,
                  glowColor = MaterialTheme.colorScheme.primary,
                )
                .combinedClickable(
                  interactionSource = headerInteraction,
                  indication = null,
                  onClick = {},
                  onLongClick = { onSelectPortal(PortalRoute.DEVELOPER) },
                )
                .padding(vertical = 2.dp, horizontal = 4.dp)
                .testTag("entry_brand_header"),
          ) {
            NextOsBrandMark(size = 40.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = NextOsConfig.APP_NAME,
                  style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                  shape = CircleShape,
                  color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)),
                ) {
                  Text(
                    text = NextOsConfig.DISPLAY_VERSION,
                    style =
                      MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                      ),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                  )
                }
              }
              Text(
                text = "Build ${NextOsConfig.VERSION_CODE}  •  GlassOS",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            ForgeIconButton(
              onClick = onOpenAbout,
              glowColor = MaterialTheme.colorScheme.primary,
              modifier = Modifier.testTag("entry_about_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = "About NextOS",
              )
            }
            ForgeIconButton(
              onClick = onToggleTheme,
              glowColor = MaterialTheme.colorScheme.primary,
              modifier = Modifier.testTag("entry_toggle_theme"),
            ) {
              Icon(
                imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                contentDescription = "Toggle dark or light theme",
              )
            }
          }
        }
      }
    }

    // Classy Seasonal Prism Hero Glass Panel
    item(key = "entry_hero") {
      val primaryColor = MaterialTheme.colorScheme.primary
      val secondaryColor = MaterialTheme.colorScheme.secondary
      LiquidGlassSurface(
        shape = ForgeShapeTokens.Large,
        cornerRadius = ForgeCornerRadius.Large,
        glowColor = primaryColor,
        accentHighlighted = true,
        contentPadding = 0.dp,
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
      ) {
        Box(modifier = Modifier.fillMaxWidth()) {
          // Delicate optical glass arcs drawn quietly in the right corner
          Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas
            val anchor = Offset(w * 0.90f, h * 0.16f)
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(primaryColor.copy(alpha = if (isDarkTheme) 0.22f else 0.14f), Color.Transparent),
                  center = anchor,
                  radius = w * 0.56f,
                ),
              radius = w * 0.56f,
              center = anchor,
            )
            listOf(0.28f, 0.42f, 0.56f).forEachIndexed { idx, factor ->
              drawCircle(
                color =
                  (if (idx % 2 == 0) primaryColor else secondaryColor)
                    .copy(alpha = if (isDarkTheme) 0.16f else 0.12f),
                radius = w * factor,
                center = anchor,
                style = Stroke(width = 1.dp.toPx()),
              )
            }
          }

          Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              StatusBadge(
                text = if (serverReady) "Verified Channel" else "Setup Required",
                color = feedAccent,
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.CloudDone,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = if (serverReady) "Public Service Ready" else "Channel Unset",
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "NextOS GlassOS\nUpdate Hub",
                style =
                  MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    lineHeight = 32.sp,
                  ),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Verified packages, staged Canary/Beta channels, and clean hardware gating inside frosted GlassOS layers.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              GlassHeroMetricPill(
                icon = Icons.Filled.Devices,
                label = "$deviceCount device(s)",
                tint = primaryColor,
              )
              GlassHeroMetricPill(
                icon = Icons.Filled.Public,
                label = "$regionCount region(s)",
                tint = secondaryColor,
              )
              GlassHeroMetricPill(
                icon = Icons.Filled.VerifiedUser,
                label = "SHA ${NextOsConfig.OFFICIAL_RELEASE_SHA256.take(8)}…",
                tint = StatusEmerald,
                mono = true,
              )
            }
          }
        }
      }
    }

    item(key = "entry_portals") {
      AnimatedVisibility(
        visible = visible,
        enter = forgeExpandEnter(reducedMotion),
        modifier =
          Modifier.animateItem(
            fadeInSpec = forgeTween(reducedMotion = reducedMotion),
            placementSpec = forgeListPlacementSpring(reducedMotion),
            fadeOutSpec = forgeTween(reducedMotion = reducedMotion),
          ),
      ) {
        Column(
          modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          PortalChoiceCard(
            routeLabel = "/user",
            badgeText = "Public • Verified",
            badgeIcon = Icons.Filled.Public,
            title = "System Update",
            subtitle = "Inspect incoming NextOS builds, verify SHA-256 package signatures, join Early Access or Closed Beta, and manage downloads.",
            icon = Icons.Filled.SystemUpdate,
            accent = MaterialTheme.colorScheme.primary,
            actionLabel = "Open System Update",
            onClick = { onSelectPortal(PortalRoute.USER) },
            testTag = "enter_user_portal_card",
          )

          if (!hideDeveloperEntry) {
            PortalChoiceCard(
              routeLabel = "/developer",
              badgeText = "PIN Protected",
              badgeIcon = Icons.Filled.Lock,
              title = "Developer Studio",
              subtitle = "Author manifests, configure device/region matrices, stage rollout waves, audit commits, and use NextOS AI Studio.",
              icon = Icons.Filled.Code,
              accent = MaterialTheme.colorScheme.secondary,
              actionLabel = "Open Developer Studio",
              onClick = { onSelectPortal(PortalRoute.DEVELOPER) },
              testTag = "enter_developer_portal_card",
            )
          }

          Spacer(modifier = Modifier.height(2.dp))
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier
                  .size(6.dp)
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)),
            )
            Text(
              text = "  NextOS ${NextOsConfig.DISPLAY_VERSION}  •  Build ${NextOsConfig.VERSION_CODE}  •  EN / UR / 中文",
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontFamily = MonoFontFamily,
                  fontFeatureSettings = TABULAR_NUMBERS,
                ),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun GlassHeroMetricPill(
  icon: ImageVector,
  label: String,
  tint: Color,
  mono: Boolean = false,
) {
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val inkTint = adaptiveSemanticInk(tint, isDark)
  Surface(
    shape = CircleShape,
    color =
      if (isDark) tint.copy(alpha = 0.14f)
      else Color.White.copy(alpha = 0.80f),
    border =
      BorderStroke(
        width = 1.dp,
        brush =
          Brush.linearGradient(
            listOf(
              Color.White.copy(alpha = if (isDark) 0.28f else 0.92f),
              inkTint.copy(alpha = 0.34f),
            ),
          ),
      ),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(icon, contentDescription = null, tint = inkTint, modifier = Modifier.size(13.dp))
      Text(
        text = label,
        style =
          MaterialTheme.typography.labelSmall.copy(
            fontFamily = if (mono) MonoFontFamily else MaterialTheme.typography.labelSmall.fontFamily,
            fontWeight = FontWeight.Medium,
          ),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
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
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val inkAccent = adaptiveSemanticInk(accent, isDark)
  val interactionSource = remember { MutableInteractionSource() }
  LiquidGlassSurface(
    modifier =
      Modifier
        .fillMaxWidth()
        .glowyInteractive(
          interactionSource = interactionSource,
          shape = ForgeShapeTokens.Large,
          cornerRadius = ForgeCornerRadius.Large,
          glowColor = accent,
          isPrimaryAction = true,
        )
        .combinedClickable(
          interactionSource = interactionSource,
          indication = null,
          onClick = onClick,
        )
        .testTag(testTag),
    shape = ForgeShapeTokens.Large,
    cornerRadius = ForgeCornerRadius.Large,
    glowColor = accent,
    accentHighlighted = true,
    contentPadding = 20.dp,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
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
            tint = inkAccent,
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
              color = accent.copy(alpha = if (isDark) 0.16f else 0.10f),
              border = BorderStroke(1.dp, inkAccent.copy(alpha = 0.30f)),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Icon(badgeIcon, contentDescription = null, tint = inkAccent, modifier = Modifier.size(12.dp))
                Text(
                  text = badgeText.uppercase(),
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = inkAccent,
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
        shape = ForgeShapeTokens.Small,
        color =
          if (isDark) accent.copy(alpha = 0.16f)
          else accent.copy(alpha = 0.10f),
        border =
          BorderStroke(
            width = 1.dp,
            brush =
              Brush.linearGradient(
                listOf(
                  Color.White.copy(alpha = if (isDark) 0.24f else 0.85f),
                  inkAccent.copy(alpha = 0.42f),
                ),
              ),
          ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = actionLabel,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = inkAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = actionLabel,
            tint = inkAccent,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}
