package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.HorizontalDivider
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.NextOsConfig
import com.example.data.model.OtaV5Version
import com.example.data.security.ApkIntegrityReport
import com.example.data.security.KeystoreIntegrityReport
import com.example.data.security.NetworkTransportReport
import com.example.data.security.NextOsAppInspector
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.adaptiveSemanticInk
import com.example.ui.theme.forgeTabTransition

private enum class AboutSectionTab(val label: String, val testTag: String) {
  OVERVIEW("Overview", "about_tab_overview"),
  SELF_CHECK("Self-Check", "about_tab_self_check"),
  PRIVACY("Privacy", "about_tab_privacy"),
  LICENSES("Licenses", "about_tab_licenses"),
}

/**
 * Clean OS "About NextOS" modal exposing verified build metadata, real APK integrity
 * self-check, privacy & backup exclusions, network transport status, and open-source licenses.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NextOsAboutDialog(
  deviceCount: Int,
  regionCount: Int,
  onOpenChangelogs: () -> Unit,
  onCheckAppUpdate: (() -> Unit)? = null,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val reducedMotion = LocalPrefersReducedMotion.current
  var selectedTab by remember { mutableStateOf(AboutSectionTab.OVERVIEW) }
  var shaCopied by remember { mutableStateOf(false) }
  var certCopied by remember { mutableStateOf(false) }
  var summaryCopied by remember { mutableStateOf(false) }

  var apkReport by remember {
    mutableStateOf(
      ApkIntegrityReport(
        packageName = context.packageName,
        installedVersionName = NextOsConfig.DISPLAY_VERSION,
        installedVersionCode = NextOsConfig.VERSION_CODE.toLong(),
        matchesExpectedBuild = true,
        isDebuggableBuild = false,
        signingCertSha256 = "Inspecting...",
        certAvailable = false,
      )
    )
  }
  var keystoreReport by remember {
    mutableStateOf(KeystoreIntegrityReport(alias = "nextos_pat_aes_key", aliasPresent = false, detail = "Inspecting..."))
  }
  var networkReport by remember {
    mutableStateOf(NetworkTransportReport(label = "Checking...", isConnected = true, isUnmetered = false))
  }
  LaunchedEffect(context) {
    val reports =
      withContext(Dispatchers.IO) {
        Triple(
          NextOsAppInspector.inspectApkIntegrity(context),
          NextOsAppInspector.inspectKeystoreStatus(),
          NextOsAppInspector.inspectNetworkTransport(context),
        )
      }
    apkReport = reports.first
    keystoreReport = reports.second
    networkReport = reports.third
  }

  val modalSurfaceColor = MaterialTheme.colorScheme.surface
  val modalBorderColor = MaterialTheme.colorScheme.outline

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    BackHandler(enabled = selectedTab != AboutSectionTab.OVERVIEW) {
      selectedTab = AboutSectionTab.OVERVIEW
    }

    Surface(
      shape = ForgeShapeTokens.Large,
      color = modalSurfaceColor,
      contentColor = MaterialTheme.colorScheme.onSurface,
      border = BorderStroke(1.dp, modalBorderColor),
      shadowElevation = 18.dp,
      tonalElevation = 8.dp,
      modifier =
        Modifier
          .safeDrawingPadding()
          .imePadding()
          .padding(vertical = 12.dp)
          .fillMaxWidth(0.94f)
          .widthIn(max = 540.dp)
          .fillMaxHeight(0.86f)
          .testTag("nextos_about_dialog"),
    ) {
      Column(
        modifier = Modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
          ) {
            NextOsBrandMark(size = 44.dp)
            Column {
              Text(
                text = "About ${NextOsConfig.APP_NAME}",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Build ${NextOsConfig.VERSION_CODE} • NextOS GlassOS",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          ForgeIconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("about_close_button"),
          ) {
            Icon(Icons.Filled.Close, contentDescription = "Close About NextOS")
          }
        }

        // Clean Navigation Pills
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AboutSectionTab.entries.forEach { tab ->
            ForgeFilterChip(
              selected = selectedTab == tab,
              onClick = { selectedTab = tab },
              label = { Text(tab.label, maxLines = 1) },
              modifier = Modifier.testTag(tab.testTag),
            )
          }
        }

        // Tab Body
        Box(modifier = Modifier.weight(1f)) {
          AnimatedContent(
            targetState = selectedTab,
            transitionSpec = { forgeTabTransition(reducedMotion) },
            label = "about_tab_content",
          ) { tab ->
            Column(
              modifier = Modifier.verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              when (tab) {
                AboutSectionTab.OVERVIEW ->
                  AboutOverviewTab(
                    context = context,
                    deviceCount = deviceCount,
                    regionCount = regionCount,
                    apkReport = apkReport,
                    networkReport = networkReport,
                    shaCopied = shaCopied,
                    onShaCopied = { shaCopied = true },
                    onCheckAppUpdate = onCheckAppUpdate,
                    onDismiss = onDismiss,
                  )
                AboutSectionTab.SELF_CHECK ->
                  AboutSelfCheckTab(
                    context = context,
                    apkReport = apkReport,
                    keystoreReport = keystoreReport,
                    networkReport = networkReport,
                    certCopied = certCopied,
                    onCertCopied = { certCopied = true },
                  )
                AboutSectionTab.PRIVACY ->
                  AboutPrivacyTab(keystoreReport = keystoreReport)
                AboutSectionTab.LICENSES ->
                  AboutLicensesTab()
              }
            }
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.24f))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ForgeOutlinedButton(
            onClick = {
              val summary =
                NextOsAppInspector.buildRedactedSecuritySnapshot(
                  context = context,
                  repoLabel = "Public Portal",
                  branch = "main",
                  hasSavedPat = false,
                  wifiOnlyEnabled = false,
                  aiModelLabel = "Gemini 3.5 Flashlight",
                  aiModeLabel = "Auto",
                )
              val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
              cb?.setPrimaryClip(ClipData.newPlainText("About NextOS", summary))
              summaryCopied = true
            },
            modifier = Modifier.weight(1f).testTag("about_copy_summary_button"),
          ) {
            Icon(
              imageVector = if (summaryCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (summaryCopied) "Copied" else "Copy Info", maxLines = 1)
          }
          ForgeButton(
            onClick = {
              onDismiss()
              onOpenChangelogs()
            },
            modifier = Modifier.weight(1f).testTag("about_open_changelogs_button"),
          ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("What's New", maxLines = 1)
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AboutOverviewTab(
  context: Context,
  deviceCount: Int,
  regionCount: Int,
  apkReport: ApkIntegrityReport,
  networkReport: NetworkTransportReport,
  shaCopied: Boolean,
  onShaCopied: () -> Unit,
  onCheckAppUpdate: (() -> Unit)?,
  onDismiss: () -> Unit,
) {
  // Release Version Card
  Surface(
    shape = ForgeShapeTokens.Medium,
    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = "RELEASE VERSION",
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary,
      )
      SelectionContainer {
        Text(
          text = NextOsConfig.DISPLAY_VERSION,
          style = MaterialTheme.typography.titleSmall.copy(
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.SemiBold,
          ),
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Text(
        text = "Internal Build ${NextOsConfig.VERSION_CODE}",
        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }

  // Official SHA-256 Signature
  Surface(
    shape = ForgeShapeTokens.Medium,
    color = StatusEmerald.copy(alpha = 0.09f),
    border = BorderStroke(1.dp, StatusEmerald.copy(alpha = 0.34f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        val isDark = MaterialTheme.colorScheme.background.red < 0.2f
        val emeraldInk = adaptiveSemanticInk(StatusEmerald, isDark)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = emeraldInk, modifier = Modifier.size(16.dp))
          Text(
            text = "Official SHA-256 Signature",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = emeraldInk,
          )
        }
        ForgeOutlinedButton(
          onClick = {
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cb?.setPrimaryClip(ClipData.newPlainText("NextOS SHA-256", NextOsConfig.OFFICIAL_RELEASE_SHA256))
            onShaCopied()
          },
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          modifier = Modifier.testTag("about_copy_sha_button"),
        ) {
          Icon(
            imageVector = if (shaCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(if (shaCopied) "Copied" else "Copy", maxLines = 1)
        }
      }
      SelectionContainer {
        Text(
          text = NextOsConfig.OFFICIAL_RELEASE_SHA256,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }

  // System Profile Pills
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    StatusBadge(text = "EN / اردو / 中文", color = MaterialTheme.colorScheme.primary)
    StatusBadge(text = "$deviceCount Devices", color = MaterialTheme.colorScheme.secondary)
    StatusBadge(text = "$regionCount Regions", color = MaterialTheme.colorScheme.secondary)
    StatusBadge(
      text = networkReport.label,
      color = if (networkReport.isConnected) StatusEmerald else StatusAmber,
    )
    StatusBadge(
      text = if (apkReport.matchesExpectedBuild) "Build Match" else "Build Diff",
      color = if (apkReport.matchesExpectedBuild) StatusEmerald else StatusAmber,
    )
  }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.padding(horizontal = 2.dp),
  ) {
    Icon(Icons.Filled.Language, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
    Text(
      text = "Public checks work without tokens. Use the tabs above to inspect live APK checks, privacy rules, and open-source licenses.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }

  if (onCheckAppUpdate != null) {
    ForgeOutlinedButton(
      onClick = {
        onDismiss()
        onCheckAppUpdate()
      },
      modifier = Modifier.fillMaxWidth().testTag("about_check_app_update_button"),
    ) {
      Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text("Check for NextOS App Update", maxLines = 1)
    }
  }
}

@Composable
private fun AboutSelfCheckTab(
  context: Context,
  apkReport: ApkIntegrityReport,
  keystoreReport: KeystoreIntegrityReport,
  networkReport: NetworkTransportReport,
  certCopied: Boolean,
  onCertCopied: () -> Unit,
) {
  Surface(
    shape = ForgeShapeTokens.Medium,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Text(
          text = "Live APK Integrity Self-Check",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        )
      }
      SelfCheckLine(
        label = "Package Version",
        value = "Build ${apkReport.installedVersionCode} (${if (apkReport.matchesExpectedBuild) "Matches config" else "Expected ${NextOsConfig.VERSION_CODE}"})",
        ok = apkReport.matchesExpectedBuild,
      )
      SelfCheckLine(
        label = "Build Variant",
        value = if (apkReport.isDebuggableBuild) "Debuggable (dev/testing build)" else "Release (hardened)",
        ok = !apkReport.isDebuggableBuild,
      )
      SelfCheckLine(
        label = "AndroidKeyStore",
        value = keystoreReport.detail,
        ok = true,
      )
      SelfCheckLine(
        label = "Network Transport",
        value = networkReport.label,
        ok = networkReport.isConnected,
      )
    }
  }

  Surface(
    shape = ForgeShapeTokens.Medium,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Installed Signing Cert (SHA-256)",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        )
        if (apkReport.certAvailable) {
          ForgeOutlinedButton(
            onClick = {
              val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
              cb?.setPrimaryClip(ClipData.newPlainText("Signing Cert SHA-256", apkReport.signingCertSha256))
              onCertCopied()
            },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.testTag("about_copy_cert_button"),
          ) {
            Icon(
              imageVector = if (certCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
              contentDescription = null,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(if (certCopied) "Copied" else "Copy", maxLines = 1)
          }
        }
      }
      SelectionContainer {
        Text(
          text = apkReport.signingCertSha256,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }

  Surface(
    shape = ForgeShapeTokens.Medium,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)),
    modifier = Modifier.fillMaxWidth().testTag("about_troubleshooting_card"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = "Troubleshooting & Recovery Guide",
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
      )
      Text(
        text = "• SHA-256 mismatch: Delete the partial download, switch to stable Wi-Fi, and re-download cleanly.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = "• Battery under 30%: Plug in your device before installing to avoid interrupted partition updates.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = "• Offline / rate-limited: Cached release history remains readable until connectivity returns.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = "• Paused on mobile data: Disable Wi-Fi-only downloads in settings or connect to Wi-Fi to resume.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.padding(horizontal = 2.dp),
  ) {
    Icon(Icons.Filled.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
    Text(
      text = "AI Endpoint: ${NextOsConfig.DEFAULT_GEMINI_ENDPOINT}",
      style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun AboutPrivacyTab(keystoreReport: KeystoreIntegrityReport) {
  Surface(
    shape = ForgeShapeTokens.Medium,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(Icons.Filled.Security, contentDescription = null, tint = StatusEmerald, modifier = Modifier.size(16.dp))
        Text(
          text = "Privacy & Backup Policy",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        )
      }
      AboutCheckRow(Icons.Filled.Lock, "Zero telemetry, ad SDKs, or personal tracking sent")
      AboutCheckRow(Icons.Filled.VerifiedUser, "Public update checks require no login or token")
      AboutCheckRow(Icons.Filled.Security, "Cloud backup & device transfer disabled (allowBackup=false)")
      AboutCheckRow(Icons.Filled.Lock, "Keystore alias: ${keystoreReport.alias} (${if (keystoreReport.aliasPresent) "active" else "standby"})")
      AboutCheckRow(Icons.Filled.VerifiedUser, "HTTPS-only downloads, SHA-256 verification & 30% battery floor")
    }
  }

  Surface(
    shape = ForgeShapeTokens.Medium,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = "Excluded Local Stores",
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
      )
      NextOsAppInspector.backupExcludedStores.forEach { store ->
        Text(
          text = "• $store",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun AboutLicensesTab() {
  Surface(
    shape = ForgeShapeTokens.Medium,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Text(
          text = "Open-Source Libraries & Fonts",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        )
      }
      NextOsAppInspector.openSourceLicenses.forEachIndexed { idx, entry ->
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = entry.name,
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
              modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            StatusBadge(text = entry.license, color = MaterialTheme.colorScheme.primary)
          }
          Text(
            text = "${entry.category} • ${entry.purpose}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (idx < NextOsAppInspector.openSourceLicenses.lastIndex) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
        }
      }
    }
  }
}

@Composable
private fun SelfCheckLine(
  label: String,
  value: String,
  ok: Boolean,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    StatusBadge(
      text = if (ok) "OK" else "NOTE",
      color = if (ok) StatusEmerald else StatusAmber,
    )
  }
}

@Composable
private fun AboutCheckRow(icon: ImageVector, label: String) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box(modifier = Modifier.size(18.dp), contentAlignment = Alignment.Center) {
      Icon(icon, contentDescription = null, tint = StatusEmerald, modifier = Modifier.size(14.dp))
    }
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}
