package com.example.ui.developer_portal

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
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
import com.example.data.security.DeveloperAccessConfig
import com.example.ui.AdminUiState
import com.example.ui.components.FloatingGlassBarSurface
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeGlassBanner
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeTextField
import com.example.ui.components.GlowingRippleOrb
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.NextOsBrandMark
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.forgeCollapseExit
import com.example.ui.theme.forgeExpandEnter
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperLockScreen(
  admin: AdminUiState,
  onPinChange: (String) -> Unit,
  onToggleShowPin: () -> Unit,
  onUnlockClick: () -> Unit,
  onRecoverWithOwnerPasscode: (String, String, String) -> Boolean = { _, _, _ -> false },
  onOpenUserPortal: () -> Unit,
  onBackToSwitcher: () -> Unit,
  snackbarHostState: SnackbarHostState,
) {
  val isProvisioned = DeveloperAccessConfig.hasBuildDefaultPin()
  val hashState = remember { DeveloperAccessConfig.BUILD_DEV_CODE_HASH_STATE }
  val isInvalidFormat = !isProvisioned && hashState == "INVALID_FORMAT"
  val hasDedicatedRecovery = remember { DeveloperAccessConfig.hasDedicatedRecoverySecret() }
  val reducedMotion = LocalPrefersReducedMotion.current
  var showRecoveryPanel by remember { mutableStateOf(false) }
  var ownerSecretInput by remember { mutableStateOf("") }
  var recoveryNewPin by remember { mutableStateOf("") }
  var recoveryConfirmPin by remember { mutableStateOf("") }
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
  val lockGlow =
    when {
      isLockedOut -> StatusCoral
      !isProvisioned -> StatusAmber
      else -> MaterialTheme.colorScheme.secondary
    }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = Color.Transparent,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      Box(modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
        FloatingGlassBarSurface(
          shape = ForgeShapeTokens.Medium,
          glowColor = lockGlow,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            ForgeIconButton(
              onClick = onBackToSwitcher,
              glowColor = lockGlow,
              modifier = Modifier.testTag("lock_back_button"),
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
      modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()),
      contentAlignment = Alignment.Center,
    ) {
      LiquidGlassSurface(
        modifier = Modifier.padding(18.dp).widthIn(max = 440.dp).fillMaxWidth(),
        shape = ForgeShapeTokens.Large,
        cornerRadius = ForgeCornerRadius.Large,
        glowColor = lockGlow,
        accentHighlighted = true,
        contentPadding = 22.dp,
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
              isActivePulse = isProvisioned && !isLockedOut,
              size = 54.dp,
            ) {
              NextOsBrandMark(size = 36.dp)
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  if (isProvisioned) "Developer Mode Locked"
                  else "UNPROVISIONED LOCKED",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              )
              Text(
                text =
                  when {
                    isProvisioned ->
                      "Enter your Developer Access PIN to manage sync settings, devices, releases, and rollout waves."
                    isInvalidFormat ->
                      "NEXTOS_DEV_CODE_HASH was found in this build, but its format is invalid. Developer Mode stays locked."
                    else ->
                      "This APK build has no NEXTOS_DEV_CODE_HASH secret injected. Install a build compiled via GitHub Actions with that secret set."
                  },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            StatusBadge(
              text =
                when {
                  !isProvisioned && isInvalidFormat -> "INVALID HASH FORMAT"
                  !isProvisioned -> "UNPROVISIONED LOCKED"
                  admin.hasCustomPin -> "PBKDF2 + Keystore"
                  else -> "PBKDF2 Build Secret"
                },
              color = if (isProvisioned) StatusEmerald else if (isInvalidFormat) StatusCoral else StatusAmber,
            )
            StatusBadge(
              text =
                if (admin.autoLockMinutes > 0) "Auto-Lock ${admin.autoLockMinutes}m"
                else "Auto-Lock Off",
              color = MaterialTheme.colorScheme.secondary,
            )
          }

          if (!isProvisioned) {
            ForgeGlassBanner(accentColor = if (isInvalidFormat) StatusCoral else StatusAmber) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  Icons.Filled.Lock,
                  contentDescription = null,
                  tint = if (isInvalidFormat) StatusCoral else StatusAmber,
                )
                Text(
                  text =
                    if (isInvalidFormat) {
                      "Regenerate NEXTOS_DEV_CODE_HASH using the updated 'Generate Dev Hash' workflow (salted pbkdf2_sha256, 100k–1M iterations, hex or Base64), update the GitHub Secret, and re-run 'Build NextOS APK'."
                    } else {
                      "First-time PIN setup and biometric bypass are disabled. Set NEXTOS_DEV_CODE_HASH (salted pbkdf2_sha256) in GitHub Repository Secrets, run 'Build NextOS APK', and install that APK."
                    },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          } else {
            ForgeTextField(
              value = admin.pinInput,
              onValueChange = onPinChange,
              label = { Text("Developer Access PIN") },
              singleLine = true,
              enabled = !isLockedOut,
              leadingIcon = { Icon(Icons.Filled.Shield, contentDescription = null) },
              visualTransformation =
                if (admin.showPin) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                ForgeIconButton(
                  onClick = onToggleShowPin,
                  glowColor = lockGlow,
                  modifier = Modifier.testTag("toggle_pin_visibility"),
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
              glowColor = lockGlow,
              modifier = Modifier.fillMaxWidth().testTag("developer_pin_input"),
            )
          }

          AnimatedVisibility(
            visible = admin.pinErrorMessage != null,
            enter = forgeExpandEnter(reducedMotion),
            exit = forgeCollapseExit(reducedMotion),
          ) {
            ForgeGlassBanner(accentColor = StatusCoral) {
              Row(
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

          if (isProvisioned) {
            ForgeButton(
              onClick = onUnlockClick,
              enabled = !isLockedOut,
              glowColor = lockGlow,
              modifier = Modifier.fillMaxWidth().testTag("unlock_developer_portal_button"),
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
          }

          ForgeOutlinedButton(
            onClick = onOpenUserPortal,
            glowColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth().testTag("lock_open_user_portal_button"),
          ) {
            Icon(Icons.Filled.PhoneAndroid, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Open Public User Portal (/user)")
          }

          if (isProvisioned) {
            ForgeOutlinedButton(
              onClick = { showRecoveryPanel = !showRecoveryPanel },
              glowColor = MaterialTheme.colorScheme.tertiary,
              modifier = Modifier.fillMaxWidth().testTag("lock_owner_recovery_toggle"),
            ) {
              Icon(Icons.Filled.Restore, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text(if (showRecoveryPanel) "Hide Owner Recovery" else "Owner Recovery")
            }

            AnimatedVisibility(
              visible = showRecoveryPanel,
              enter = forgeExpandEnter(reducedMotion),
              exit = forgeCollapseExit(reducedMotion),
            ) {
              ForgeGlassBanner(accentColor = MaterialTheme.colorScheme.tertiary) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Text(
                    text = "Non-Biometric Owner Recovery",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  )
                  Text(
                    text =
                      if (hasDedicatedRecovery)
                        "Verify with your build-provisioned recovery secret (NEXTOS_DEV_RECOVERY_HASH) to reset the local Keystore PIN."
                      else
                        "Verify with your build-provisioned owner passcode (NEXTOS_DEV_CODE_HASH) to reset the local Keystore PIN.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  ForgeTextField(
                    value = ownerSecretInput,
                    onValueChange = { ownerSecretInput = it },
                    label = {
                      Text(
                        if (hasDedicatedRecovery) "Build Recovery Secret"
                        else "Build Owner Passcode"
                      )
                    },
                    singleLine = true,
                    enabled = !isLockedOut,
                    visualTransformation =
                      if (admin.showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    glowColor = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.fillMaxWidth().testTag("owner_recovery_passcode_input"),
                  )
                  ForgeTextField(
                    value = recoveryNewPin,
                    onValueChange = { recoveryNewPin = it },
                    label = { Text("New Private PIN (${DeveloperAccessConfig.MIN_CUSTOM_PIN_LENGTH}+ chars)") },
                    singleLine = true,
                    enabled = !isLockedOut,
                    visualTransformation =
                      if (admin.showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    glowColor = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.fillMaxWidth().testTag("owner_recovery_new_pin_input"),
                  )
                  ForgeTextField(
                    value = recoveryConfirmPin,
                    onValueChange = { recoveryConfirmPin = it },
                    label = { Text("Confirm New PIN") },
                    singleLine = true,
                    enabled = !isLockedOut,
                    visualTransformation =
                      if (admin.showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    glowColor = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.fillMaxWidth().testTag("owner_recovery_confirm_pin_input"),
                  )
                  ForgeButton(
                    onClick = {
                      val ok =
                        onRecoverWithOwnerPasscode(
                          ownerSecretInput,
                          recoveryNewPin,
                          recoveryConfirmPin,
                        )
                      if (ok) {
                        ownerSecretInput = ""
                        recoveryNewPin = ""
                        recoveryConfirmPin = ""
                        showRecoveryPanel = false
                      }
                    },
                    enabled = !isLockedOut,
                    glowColor = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.fillMaxWidth().testTag("owner_recovery_submit_button"),
                  ) {
                    Text(
                      if (isLockedOut) "Locked (${lockoutRemainingSec}s)"
                      else "Reset Local Developer PIN & Unlock"
                    )
                  }
                }
              }
            }
          }

          Text(
            text = "Constant-time salted PBKDF2-SHA256 verification (5-attempt / 30s cooldown, no biometric bypass). Write actions require server/workflow auth; /user remains read-only.",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
