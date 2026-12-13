package com.example.ui.developer_portal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.AdminUiState
import com.example.ui.components.FloatingGlassBarSurface
import com.example.ui.components.GlowingRippleOrb
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.OtaForgeBrandMark
import com.example.ui.components.StatusBadge
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.forgePressScale
import com.example.ui.theme.forgeSnappySpring
import com.example.ui.theme.forgeSpatialSpring
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperLockScreen(
  admin: AdminUiState,
  onPinChange: (String) -> Unit,
  onToggleShowPin: () -> Unit,
  onUnlockClick: () -> Unit,
  onOpenUserPortal: () -> Unit,
  onBackToSwitcher: () -> Unit,
  snackbarHostState: SnackbarHostState,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(admin.lockoutUntilMillis) {
    while (nowMillis < admin.lockoutUntilMillis) {
      delay(1000L)
      nowMillis = System.currentTimeMillis()
    }
  }
  val lockoutRemainingSec =
    ((admin.lockoutUntilMillis - nowMillis) / 1000L).coerceAtLeast(0L)
  val isLockedOut = lockoutRemainingSec > 0L
  val lockGlow = if (isLockedOut) StatusCoral else MaterialTheme.colorScheme.secondary
  val unlockInteraction = remember { MutableInteractionSource() }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = Color.Transparent,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      Box(modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
        FloatingGlassBarSurface(
          shape = RoundedCornerShape(18.dp),
          glowColor = lockGlow,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = onBackToSwitcher,
              modifier = Modifier.size(48.dp).testTag("lock_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back to Portal Switcher",
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Developer Mode",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "/developer • Access Verification",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.Center,
    ) {
      LiquidGlassSurface(
        modifier = Modifier.padding(18.dp).widthIn(max = 440.dp).fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        cornerRadius = 20.dp,
        glowColor = lockGlow,
        accentHighlighted = true,
        contentPadding = 20.dp,
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            GlowingRippleOrb(
              glowColor = lockGlow,
              isActivePulse = !isLockedOut,
              size = 54.dp,
            ) {
              OtaForgeBrandMark(size = 38.dp)
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Developer Mode Locked",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              )
              Text(
                text = "Enter your Developer Access PIN to manage sync settings, devices, releases, and rollout waves.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            StatusBadge("SHA-256 Verified", StatusEmerald)
            StatusBadge(
              text =
                if (admin.autoLockMinutes > 0) "Auto-Lock ${admin.autoLockMinutes}m"
                else "Auto-Lock Off",
              color = MaterialTheme.colorScheme.secondary,
            )
          }

          OutlinedTextField(
            value = admin.pinInput,
            onValueChange = onPinChange,
            label = { Text("Developer Access PIN") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Shield, contentDescription = null) },
            visualTransformation =
              if (admin.showPin) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              IconButton(
                onClick = onToggleShowPin,
                modifier = Modifier.size(48.dp).testTag("toggle_pin_visibility"),
              ) {
                Icon(
                  imageVector =
                    if (admin.showPin) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                  contentDescription =
                    if (admin.showPin) "Hide access code" else "Show access code",
                )
              }
            },
            keyboardOptions =
              KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
              ),
            keyboardActions = KeyboardActions(onDone = { onUnlockClick() }),
            isError = admin.pinErrorMessage != null,
            modifier = Modifier.fillMaxWidth().testTag("developer_pin_input"),
          )

          AnimatedVisibility(
            visible = admin.pinErrorMessage != null,
            enter =
              fadeIn(forgeSnappySpring(reducedMotion)) +
                expandVertically(forgeSpatialSpring(reducedMotion)),
            exit =
              fadeOut(forgeSnappySpring(reducedMotion)) +
                shrinkVertically(forgeSpatialSpring(reducedMotion)),
          ) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = StatusCoral.copy(alpha = 0.12f),
              border = BorderStroke(1.dp, StatusCoral.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = StatusCoral)
                Text(
                  text = admin.pinErrorMessage.orEmpty(),
                  style = MaterialTheme.typography.bodySmall,
                  color = StatusCoral,
                )
              }
            }
          }

          Button(
            onClick = onUnlockClick,
            enabled = !isLockedOut,
            shape = RoundedCornerShape(12.dp),
            interactionSource = unlockInteraction,
            modifier =
              Modifier
                .fillMaxWidth()
                .height(50.dp)
                .forgePressScale(unlockInteraction, enabled = !isLockedOut)
                .testTag("unlock_developer_portal_button"),
          ) {
            Icon(Icons.Filled.LockOpen, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text =
                if (isLockedOut) "Locked (${lockoutRemainingSec}s)"
                else "Unlock Developer Mode",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          OutlinedButton(
            onClick = onOpenUserPortal,
            shape = RoundedCornerShape(12.dp),
            modifier =
              Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("lock_open_user_portal_button"),
          ) {
            Icon(Icons.Filled.PhoneAndroid, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Open Public User Portal (/user)")
          }

          Text(
            text = "Constant-time SHA-256 verification. Public /user portal remains open & read-only.",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
