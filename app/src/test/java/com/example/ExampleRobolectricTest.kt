package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.download.DownloadHistoryItem
import com.example.data.download.DownloadStatus
import com.example.data.model.PackageType
import com.example.data.security.SecureConfigStore
import com.example.util.DeviceTelemetryProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("OTA Forge", appName)
  }

  @Test
  fun `round trips persistent download history json and reads device telemetry`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val telemetry = DeviceTelemetryProvider.readLiveTelemetry(context)
    assertTrue(telemetry.deviceCodename.isNotBlank())
    assertTrue(telemetry.batteryPercent in 0..100)

    val item =
      DownloadHistoryItem(
        id = "h1",
        packageType = PackageType.INCREMENTAL,
        releaseId = "rel-1",
        routeLabel = "100 -> 105",
        fileName = "test.zip",
        sizeBytes = 1234L,
        status = DownloadStatus.VERIFIED_OK,
        computedSha256 = "abc",
        expectedSha256 = "abc",
        timestampLabel = "12:00:00",
      )
    val encoded = SecureConfigStore.encodeDownloadHistory(listOf(item), emptyList())
    val (decodedInc, decodedFull) = SecureConfigStore.decodeDownloadHistory(encoded)
    assertEquals(1, decodedInc.size)
    assertEquals(0, decodedFull.size)
    assertEquals("rel-1", decodedInc.first().releaseId)
    assertEquals(DownloadStatus.VERIFIED_OK, decodedInc.first().status)
  }
}
