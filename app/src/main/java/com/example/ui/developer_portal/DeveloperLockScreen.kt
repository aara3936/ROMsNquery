package com.example.ui.developer_portal

import android.app.Activity
import android.app.KeyguardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
  onCreateInitialPin: (String, String) -> Unit = { _, _ -> },
  onRecoverWithOwnerPasscode: (String, String, String) -> Boolean = { _, _, _ -> false },
  onRecoverAfterDeviceCredential: (String, String) -> Boolean = { _, _ -> false },
  onOpenUserPortal: () -> Unit,
  onBackToSwitcher: () -> Unit,
  snackbarHostState: SnackbarHostState,
) {
  val context = androidx.compose.ui.platform.LocalContext.current
  val keyguardManager = remember(context) { context.getSystemService(KeyguardManager::class.java) }
  val isDeviceSecure = remember(keyguardManager) {
    runCatching { keyguardManager?.isDeviceSecure == true }.getOrDefault(false)
  }
  val hasOwnerSecret = remember { DeveloperAccessConfig.hasBuildDefaultPin() }
  val reducedMotion = LocalPrefersReducedMotion.current
  var confirmInitialPin by remember { mutableStateOf("") }
  var showRecoveryPanel by remember { mutableStateOf(false) }
  var deviceCredentialVerified by remember { mutableStateOf(false) }
  var ownerSecretInput by remember { mutableStateOf("") }
  var recoveryNewPin by remember { mutableStateOf("") }
  var recoveryConfirmPin by remember { mutableStateOf("") }
  val deviceCredentialLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      if (result.resultCode == Activity.RESULT_OK) {
        deviceCredentialVerified = true
      }
    }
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
              isActivePulse = !isLockedOut,
              size = 54.dp,
            ) {
              NextOsBrandMark(size = 36.dp)
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  if (admin.isDevPinConfigured) "Developer Mode Locked"
                  else "Create Private Developer PIN",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              )
              Text(
                text =
                  if (admin.isDevPinConfigured)
                    "Enter your Developer Access PIN to manage sync settings, devices, releases, and rollout waves."
                  else
                    "No PIN is stored in public source. Set a private Keystore-encrypted PIN (${DeveloperAccessConfig.MIN_CUSTOM_PIN_LENGTH}+ chars) to lock Developer Mode.",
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
              if (admin.hasCustomPin || !admin.isDevPinConfigured) "PBKDF2 + Keystore" else "Private Build Hash",
              StatusEmerald,
            )
            StatusBadge(
              text =
                if (admin.autoLockMinutes > 0) "Auto-Lock ${admin.autoLockMinutes}m"
                else "Auto-Lock Off",
              color = MaterialTheme.colorScheme.secondary,
            )
          }

          ForgeTextField(
            value = admin.pinInput,
            onValueChange = onPinChange,
            label = {
              Text(
                if (admin.isDevPinConfigured) "Developer Access PIN"
                else "New Private PIN (${DeveloperAccessConfig.MIN_CUSTOM_PIN_LENGTH}+ chars)"
              )
            },
            singleLine = true,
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
                imeAction = if (admin.isDevPinConfigured) ImeAction.Done else ImeAction.Next,
              ),
            keyboardActions =
              KeyboardActions(
                onDone = {
                  if (admin.isDevPinConfigured) onUnlockClick()
                }
              ),
            isError = admin.pinErrorMessage != null,
            glowColor = lockGlow,
            modifier = Modifier.fillMaxWidth().testTag("developer_pin_input"),
          )

          if (!admin.isDevPinConfigured) {
            ForgeTextField(
              value = confirmInitialPin,
              onValueChange = { confirmInitialPin = it },
              label = { Text("Confirm Private PIN") },
              singleLine = true,
              leadingIcon = { Icon(Icons.Filled.Shield, contentDescription = null) },
              visualTransformation =
                if (admin.showPin) VisualTransformation.None else PasswordVisualTransformation(),
              keyboardOptions =
                KeyboardOptions(
                  keyboardType = KeyboardType.Password,
                  imeAction = ImeAction.Done,
                ),
              keyboardActions =
                KeyboardActions(onDone = { onCreateInitialPin(admin.pinInput, confirmInitialPin) }),
              isError = admin.pinErrorMessage != null,
              glowColor = lockGlow,
              modifier = Modifier.fillMaxWidth().testTag("developer_confirm_pin_input"),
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

          ForgeButton(
            onClick = {
              if (admin.isDevPinConfigured) onUnlockClick()
              else onCreateInitialPin(admin.pinInput, confirmInitialPin)
            },
            enabled = !isLockedOut,
            glowColor = lockGlow,
            modifier = Modifier.fillMaxWidth().testTag("unlock_developer_portal_button"),
          ) {
            Icon(Icons.Filled.LockOpen, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text =
                when {
                  isLockedOut -> "Locked (${lockoutRemainingSec}s)"
                  !admin.isDevPinConfigured -> "Save Private PIN & Unlock"
                  else -> "Unlock Developer Mode"
                },
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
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

          if (admin.isDevPinConfigured) {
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
                    text = "Maintainer Recovery (No Public Backdoor)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  )
                  if (isDeviceSecure && !deviceCredentialVerified) {
                    ForgeOutlinedButton(
                      onClick = {
                        @Suppress("DEPRECATION")
                        val intent = keyguardManager?.createConfirmDeviceCredentialIntent(
                          "NextOS Owner Recovery",
                          "Verify your device screen lock to reset the local Developer PIN.",
                        )
                        if (intent != null) {
                          deviceCredentialLauncher.launch(intent)
                        }
                      },
                      glowColor = MaterialTheme.colorScheme.tertiary,
                      modifier = Modifier.fillMaxWidth().testTag("recover_via_device_lock_button"),
                    ) {
                      Text("Verify Device Screen Lock")
                    }
                  }
                  if (deviceCredentialVerified || hasOwnerSecret) {
                    if (hasOwnerSecret && !deviceCredentialVerified) {
                      ForgeTextField(
                        value = ownerSecretInput,
                        onValueChange = { ownerSecretInput = it },
                        label = { Text("Private Build Owner Passcode") },
                        singleLine = true,
                        visualTransformation =
                          if (admin.showPin) VisualTransformation.None else PasswordVisualTransformation(),
                        glowColor = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.fillMaxWidth().testTag("owner_recovery_passcode_input"),
                      )
                    }
                    ForgeTextField(
                      value = recoveryNewPin,
                      onValueChange = { recoveryNewPin = it },
                      label = { Text("New Private PIN (${DeveloperAccessConfig.MIN_CUSTOM_PIN_LENGTH}+ chars)") },
                      singleLine = true,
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
                      visualTransformation =
                        if (admin.showPin) VisualTransformation.None else PasswordVisualTransformation(),
                      glowColor = MaterialTheme.colorScheme.tertiary,
                      modifier = Modifier.fillMaxWidth().testTag("owner_recovery_confirm_pin_input"),
                    )
                    ForgeButton(
                      onClick = {
                        val ok =
                          if (deviceCredentialVerified) {
                            onRecoverAfterDeviceCredential(recoveryNewPin, recoveryConfirmPin)
                          } else {
                            onRecoverWithOwnerPasscode(
                              ownerSecretInput,
                              recoveryNewPin,
                              recoveryConfirmPin,
                            )
                          }
                        if (ok) {
                          ownerSecretInput = ""
                          recoveryNewPin = ""
                          recoveryConfirmPin = ""
                          deviceCredentialVerified = false
                          showRecoveryPanel = false
                        }
                      },
                      enabled = !isLockedOut,
                      glowColor = MaterialTheme.colorScheme.tertiary,
                      modifier = Modifier.fillMaxWidth().testTag("owner_recovery_submit_button"),
                    ) {
                      Text("Reset Local Developer PIN & Unlock")
                    }
                  } else if (!isDeviceSecure) {
                    Text(
                      text = "Set a device screen lock (PIN/pattern/biometric) in Android Settings or sign a build with NEXTOS_DEV_CODE_HASH to enable owner recovery.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }

          Text(
            text = "Salted PBKDF2 / SHA-256 verification. UI unlock never embeds GitHub write credentials; /user portal stays read-only.",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
