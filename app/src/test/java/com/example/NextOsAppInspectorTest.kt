package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.NextOsConfig
import com.example.data.security.NextOsAppInspector
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NextOsAppInspectorTest {

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  @Test
  fun licensesAndBackupExclusions_arePopulatedAndMatchNextOsStores() {
    assertTrue(NextOsAppInspector.openSourceLicenses.size >= 8)
    assertTrue(NextOsAppInspector.openSourceLicenses.any { it.name == "Space Grotesk" })
    assertTrue(NextOsAppInspector.backupExcludedStores.any { it.contains("nextos_prefs.xml") })
    assertTrue(NextOsAppInspector.backupExcludedStores.any { it.contains("nextos_secure_prefs.xml") })
  }

  @Test
  fun inspectApkIntegrity_returnsValidReportWithoutCrash() {
    val report = NextOsAppInspector.inspectApkIntegrity(context)
    assertTrue(report.packageName.isNotBlank())
    assertTrue(report.installedVersionCode >= 1L)
  }

  @Test
  fun buildRedactedSecuritySnapshot_redactsSensitivePatternsAndIncludesNextOsMetadata() {
    val snapshot =
      NextOsAppInspector.buildRedactedSecuritySnapshot(
        context = context,
        repoLabel = "ghp_1234567890abcdefghijklmnop",
        branch = "main",
        hasSavedPat = true,
        wifiOnlyEnabled = true,
        aiModelLabel = "Gemini 3.5 Flashlight",
        aiModeLabel = "Auto",
      )
    assertTrue(snapshot.contains("NextOS Security & Network Snapshot"))
    assertTrue(snapshot.contains(NextOsConfig.DEFAULT_GEMINI_ENDPOINT))
    assertTrue(snapshot.contains("Wi-Fi-only=ON"))
    assertFalse(snapshot.contains("ghp_1234567890abcdefghijklmnop"))
  }
}
