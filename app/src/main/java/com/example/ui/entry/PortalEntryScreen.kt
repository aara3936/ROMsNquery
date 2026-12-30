package com.example.ui.entry

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.GitHubConfig
import com.example.data.model.NextOsConfig
import com.example.ui.PortalRoute
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.NextOsBrandMark
import com.example.ui.components.glowyInteractive
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NextOsUiStyle
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.TABULAR_NUMBERS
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
  uiStyle: NextOsUiStyle = NextOsUiStyle.MONOCHROME,
  onSelectUiStyle: (NextOsUiStyle) -> Unit = {},
  onToggleTheme: () -> Unit,
  onOpenAbout: () -> Unit = {},
  onSelectPortal: (PortalRoute) -> Unit,
  modifier: Modifier = Modifier,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  var visible by remember { mutableStateOf(reducedMotion) }
  LaunchedEffect(Unit) { visible = true }

  val serverReady = config.isValidRepoConfig()

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    item(key = "entry_top_bar") {
      val headerInteraction = remember { MutableInteractionSource() }
      Row(
        modifier =
          Modifier
            .animateItem(
              fadeInSpec = forgeTween(reducedMotion = reducedMotion),
              placementSpec = forgeListPlacementSpring(reducedMotion),
              fadeOutSpec = forgeTween(reducedMotion = reducedMotion),
            )
            .widthIn(max = 680.dp)
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier =
            Modifier
              .weight(1f)
              .clip(ForgeShapeTokens.Small)
              .combinedClickable(
                interactionSource = headerInteraction,
                indication = null,
                onClick = {},
                onLongClick = { onSelectPortal(PortalRoute.DEVELOPER) },
              )
              .padding(vertical = 4.dp)
              .testTag("entry_brand_header"),
        ) {
          NextOsBrandMark(size = 36.dp)
          Text(
            text = NextOsConfig.APP_NAME,
            style =
              MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
              ),
            color = MaterialTheme.colorScheme.onBackground,
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          ForgeIconButton(
            onClick = onOpenAbout,
            modifier = Modifier.testTag("entry_about_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Info,
              contentDescription = "About NextOS",
              modifier = Modifier.size(22.dp),
            )
          }
          ForgeIconButton(
            onClick = onToggleTheme,
            modifier = Modifier.testTag("entry_toggle_theme"),
          ) {
            Icon(
              imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
              contentDescription = "Toggle dark or light theme",
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }
    }

    // Calm flagship OS hero — inspired by One UI, ColorOS, HyperOS, and X
    item(key = "entry_hero") {
      Column(
        modifier =
          Modifier
            .widthIn(max = 680.dp)
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (serverReady) StatusEmerald else MaterialTheme.colorScheme.onSurfaceVariant),
          )
          Text(
            text =
              if (serverReady) "Feed connected • ${config.owner}/${config.repo}"
              else "Setup required",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Text(
          text = "Software\nUpdate Center",
          style =
            MaterialTheme.typography.displaySmall.copy(
              fontWeight = FontWeight.Bold,
              letterSpacing = (-0.8).sp,
              lineHeight = 40.sp,
            ),
          color = MaterialTheme.colorScheme.onBackground,
        )

        Text(
          text = "${com.example.data.model.OtaV5Version.SHORT_DISPLAY_VERSION}  •  ${NextOsConfig.DISPLAY_VERSION} (${NextOsConfig.VERSION_CODE})",
          style =
            MaterialTheme.typography.bodySmall.copy(
              fontFamily = MonoFontFamily,
              fontFeatureSettings = TABULAR_NUMBERS,
            ),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    // Grouped system summary card (Samsung One UI / iOS Settings clarity)
    item(key = "entry_status_group") {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          SummaryRow(
            icon = Icons.Filled.Public,
            title = "Device catalog",
            trailing = "$deviceCount devices • $regionCount regions",
          )
          HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
          )
          SummaryRow(
            icon = Icons.Filled.VerifiedUser,
            title = "Integrity check",
            trailing = "SHA ${NextOsConfig.OFFICIAL_RELEASE_SHA256.take(10)}…",
            trailingColor = StatusEmerald,
            monoTrailing = true,
          )
        }
      }
    }

    // Primary Portal Navigation Group — clean flat grouped rows like One UI / ColorOS / X
    item(key = "entry_portals") {
      AnimatedVisibility(
        visible = visible,
        enter = forgeExpandEnter(reducedMotion),
        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(
            text = "Portals",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
          )

          PortalEntryCard(
            title = "System Update",
            subtitle = "Check releases, verify SHA-256 checksums, join Beta, and download official builds.",
            tag = "Public",
            icon = Icons.Filled.SystemUpdate,
            primary = true,
            onClick = { onSelectPortal(PortalRoute.USER) },
            testTag = "enter_user_portal_card",
          )

          if (!hideDeveloperEntry) {
            PortalEntryCard(
              title = "Developer Studio",
              subtitle = "Manage devices, regions, rollout waves, pre-flight audits, publishing, and AI Studio.",
              tag = "PIN protected",
              icon = Icons.Filled.Code,
              primary = false,
              onClick = { onSelectPortal(PortalRoute.DEVELOPER) },
              testTag = "enter_developer_portal_card",
            )
          }
        }
      }
    }

    // Switchable UI Appearance Selector (Day/Dark + Classic / One UI / Emerald)
    item(key = "entry_appearance") {
      Column(
        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Palette,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = "Appearance",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            NextOsUiStyle.entries.forEach { style ->
              val selected = style == uiStyle
              val swatchColor =
                when (style) {
                  NextOsUiStyle.MONOCHROME ->
                    if (isDarkTheme) Color.White else Color(0xFF111114)
                  NextOsUiStyle.ONE_UI ->
                    if (isDarkTheme) Color(0xFF4E8BFF) else Color(0xFF006CE6)
                  NextOsUiStyle.HYPER ->
                    if (isDarkTheme) Color(0xFF22C55E) else Color(0xFF0D8A4B)
                }
              Surface(
                shape = RoundedCornerShape(12.dp),
                color =
                  if (selected) MaterialTheme.colorScheme.surfaceVariant
                  else Color.Transparent,
                border =
                  if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                  else null,
                modifier =
                  Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectUiStyle(style) }
                    .testTag("ui_style_${style.id}"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Center,
                ) {
                  Box(
                    modifier =
                      Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(swatchColor),
                  )
                  Spacer(modifier = Modifier.size(7.dp))
                  Text(
                    text = style.label,
                    style =
                      MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                      ),
                    color =
                      if (selected) MaterialTheme.colorScheme.onSurface
                      else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "NextOS • Build ${NextOsConfig.VERSION_CODE} • EN / UR / 中文",
          style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.align(Alignment.CenterHorizontally),
        )
      }
    }
  }
}

@Composable
private fun SummaryRow(
  icon: ImageVector,
  title: String,
  trailing: String,
  trailingColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
  monoTrailing: Boolean = false,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = trailing,
      style =
        MaterialTheme.typography.labelMedium.copy(
          fontFamily = if (monoTrailing) MonoFontFamily else MaterialTheme.typography.labelMedium.fontFamily,
          fontFeatureSettings = TABULAR_NUMBERS,
        ),
      color = trailingColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PortalEntryCard(
  title: String,
  subtitle: String,
  tag: String,
  icon: ImageVector,
  primary: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val containerColor =
    if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
  val contentColor =
    if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
  val subtitleColor =
    if (primary) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
    else MaterialTheme.colorScheme.onSurfaceVariant
  val borderColor =
    if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = containerColor,
    contentColor = contentColor,
    border = BorderStroke(1.dp, borderColor),
    modifier =
      Modifier
        .fillMaxWidth()
        .glowyInteractive(
          interactionSource = interactionSource,
          shape = RoundedCornerShape(20.dp),
          cornerRadius = 20.dp,
          isPrimaryAction = primary,
        )
        .combinedClickable(
          interactionSource = interactionSource,
          indication = null,
          onClick = onClick,
        )
        .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color =
          if (primary) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f)
          else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.size(48.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(22.dp),
          )
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Surface(
            shape = RoundedCornerShape(6.dp),
            color =
              if (primary) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f)
              else MaterialTheme.colorScheme.surfaceVariant,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              if (!primary) {
                Icon(
                  imageVector = Icons.Filled.Lock,
                  contentDescription = null,
                  tint = subtitleColor,
                  modifier = Modifier.size(10.dp),
                )
              }
              Text(
                text = tag,
                style = MaterialTheme.typography.labelSmall,
                color = subtitleColor,
                maxLines = 1,
              )
            }
          }
        }
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = subtitleColor,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = title,
        tint = subtitleColor,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}
