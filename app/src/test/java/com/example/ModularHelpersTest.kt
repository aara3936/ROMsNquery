package com.example

import com.example.data.model.BetaFormSchema
import com.example.data.model.OtaV5Version
import com.example.data.model.ReleaseChannel
import com.example.data.network.GitHubReleasesClient
import com.example.data.network.OTA_FORGE_USER_AGENT
import com.example.ui.BetaValidationResult
import com.example.ui.OtaBetaApplicationValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModularHelpersTest {

  @Test
  fun userAgentMatchesAppVersion() {
    assertEquals("OTA-Forge-Android/${OtaV5Version.APP_VERSION_NAME}", OTA_FORGE_USER_AGENT)
  }

  @Test
  fun compareVersionStringsOrdersSemverProperly() {
    assertTrue(GitHubReleasesClient.compareVersionStrings("5.10", "5.2") > 0)
    assertTrue(GitHubReleasesClient.compareVersionStrings("5.0.0", "5.0") == 0)
    assertTrue(GitHubReleasesClient.compareVersionStrings("4.9", "5.0") < 0)
  }

  @Test
  fun betaValidatorEnforcesAllowedRegionsCsv() {
    val schema = BetaFormSchema(allowedRegionsCsv = "in, eu")
    val rejected =
      OtaBetaApplicationValidator.validateAndBuild(
        schema = schema,
        track = ReleaseChannel.BETA,
        name = "Tester",
        email = "tester@example.com",
        handle = "",
        resolvedDevice = "x10",
        region = "us",
        currentBuild = "100",
        note = "Testing",
        submittedAtIso = "2026-12-28T00:00:00Z",
        nowMillis = 12345L,
      )
    assertTrue(rejected is BetaValidationResult.Invalid)
    assertTrue((rejected as BetaValidationResult.Invalid).message.contains("IN, EU"))

    val accepted =
      OtaBetaApplicationValidator.validateAndBuild(
        schema = schema,
        track = ReleaseChannel.BETA,
        name = "Tester",
        email = "tester@example.com",
        handle = "",
        resolvedDevice = "x10",
        region = "in",
        currentBuild = "100",
        note = "Testing",
        submittedAtIso = "2026-12-28T00:00:00Z",
        nowMillis = 12345L,
      )
    assertTrue(accepted is BetaValidationResult.Valid)
    val app = (accepted as BetaValidationResult.Valid).application
    assertEquals("in", app.region)
    assertEquals("x10", app.device)
  }

  @Test
  fun schedulerNormalizesIntervalHours() {
    assertEquals(6, com.example.data.background.OtaJobScheduler.normalizeIntervalHours(1))
    assertEquals(6, com.example.data.background.OtaJobScheduler.normalizeIntervalHours(6))
    assertEquals(12, com.example.data.background.OtaJobScheduler.normalizeIntervalHours(15))
    assertEquals(24, com.example.data.background.OtaJobScheduler.normalizeIntervalHours(24))
    assertEquals(24, com.example.data.background.OtaJobScheduler.normalizeIntervalHours(48))
  }
}
