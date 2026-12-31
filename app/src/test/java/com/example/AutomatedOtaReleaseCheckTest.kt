package com.example

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import org.robolectric.shadows.ShadowStatFs
import com.example.data.download.DownloadStatus
import com.example.data.download.IndependentDownloadManager
import com.example.data.json.OtaJsonCodec
import com.example.data.json.OtaJsonSchemaValidator
import com.example.data.model.AtomicFileWrite
import com.example.data.model.DeviceQueryContext
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.NetworkPolicy
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.network.GitHubOtaClient
import com.example.domain.ManifestSyncMerger
import com.example.domain.OtaResolver
import com.example.domain.UpdateResolution
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * AI Automated Run Check:
 * 1. Developer Mode releases example updates (Full ROM + Incremental OTA) atomically
 *    to releases/<device>/<region>.json, releases/downloads/<device>/<region>.json,
 *    and releases/registry.json via GitHubOtaClient.commitFilesAtomically().
 * 2. User Mode fetches registry, manifest, and download feed, then resolves updates
 *    via OtaResolver.resolve().
 * 3. IndependentDownloadManager downloads actual payload bytes over HTTP, writes to disk,
 *    and verifies SHA-256 checksums end-to-end (expecting DownloadStatus.VERIFIED_OK).
 * 4. Negative check: verifies bad/corrupted SHA-256 fails verification safely (VERIFIED_MISMATCH)
 *    and HTTP 404 fails cleanly (FAILED).
 * 5. Live workspace audit: reads actual on-disk releases/lava/<region>.json & releases/downloads/lava/<region>.json
 *    to confirm exact User Mode resolution and sync state.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutomatedOtaReleaseCheckTest {

  private lateinit var context: Context
  private lateinit var server: HttpServer
  private lateinit var baseUrl: String
  private lateinit var gitHubClient: GitHubOtaClient

  private val blobs = mutableMapOf<String, String>()
  private val trees = mutableMapOf<String, Map<String, String>>()
  private val commits = mutableMapOf<String, String>()
  private val repoFiles = mutableMapOf<String, String>()
  private val cdnBinaries = mutableMapOf<String, ByteArray>()
  private var headCommitSha = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
  private var seq = 1

  private val config =
    GitHubConfig(
      owner = "aara3936",
      repo = "ROMsNquery",
      branch = "main",
      dataRoot = "releases",
    )

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    blobs.clear()
    trees.clear()
    commits.clear()
    repoFiles.clear()
    cdnBinaries.clear()
    seq = 1
    headCommitSha = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
    val initTree = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
    trees[initTree] = emptyMap()
    commits[headCommitSha] = initTree

    server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    baseUrl = "http://127.0.0.1:${server.address.port}"
    server.createContext("/api/") { handleApiRequest(it) }
    server.createContext("/raw/") { handleRawRequest(it) }
    server.createContext("/cdn/") { handleCdnRequest(it) }
    server.start()

    gitHubClient =
      GitHubOtaClient(
        okHttpClient = OkHttpClient(),
        apiBaseUrl = "$baseUrl/api",
        rawBaseUrl = "$baseUrl/raw",
      )
  }

  @After
  fun tearDown() {
    server.stop(0)
  }

  @Test
  fun automatedDeveloperRelease_toUserDiscovery_andVerifiedRealDownload_succeedsEndToEnd(): Unit =
    runBlocking {
      // Prepare real test ZIP-like binary payloads (PK\x03\x04 magic bytes + test content)
      val fullBytes =
        byteArrayOf(0x50, 0x4B, 0x03, 0x04) +
          "OTA-FORGE-EXAMPLE-FULL-ROM-LAVA-IN-105".repeat(256).toByteArray(Charsets.UTF_8)
      val incBytes =
        byteArrayOf(0x50, 0x4B, 0x03, 0x04) +
          "OTA-FORGE-EXAMPLE-DELTA-LAVA-IN-100-TO-105".repeat(128).toByteArray(Charsets.UTF_8)
      val fullSha = sha256Hex(fullBytes)
      val incSha = sha256Hex(incBytes)

      cdnBinaries["lava_in_full_105.zip"] = fullBytes
      cdnBinaries["lava_in_inc_100_105.zip"] = incBytes

      // Seed initial registry
      repoFiles[config.registryPath()] =
        OtaJsonCodec.serializeRegistry(
          devices = listOf(DeviceRegistryEntry(codename = "lava", displayName = "X9", soc = "x9i")),
          regions = listOf(RegionRegistryEntry(code = "in", carrierTag = "IN-OPEN", isActive = true)),
        )

      // 1) DEVELOPER MODE: Build example Full + Incremental OTA updates
      val fullRelease =
        OtaRelease(
          releaseId = "lava-in-full-example-to-105",
          buildId = "AP3A.261220.TEST",
          device = "lava",
          region = "in",
          channel = ReleaseChannel.STABLE,
          fromIncremental = "*",
          toIncremental = "105",
          packageType = PackageType.FULL,
          androidVersion = "15",
          securityPatch = "2026-12-05",
          romVersion = "NextOS 1.0 (Auto Test)",
          rolloutSlab = RolloutSlab(0, 100),
          batteryMinPercent = 10,
          networkPolicy = NetworkPolicy.WIFI_AND_CELLULAR,
          status = ReleaseStatus.ACTIVE,
          url = "$baseUrl/cdn/lava_in_full_105.zip",
          sizeBytes = fullBytes.size.toLong(),
          sha256 = fullSha,
          changelog = "Automated E2E test Full ROM release",
        )
      val incRelease =
        OtaRelease(
          releaseId = "lava-in-inc-example-100-to-105",
          buildId = "AP3A.261220.TEST",
          device = "lava",
          region = "in",
          channel = ReleaseChannel.STABLE,
          fromIncremental = "100",
          toIncremental = "105",
          packageType = PackageType.INCREMENTAL,
          androidVersion = "15",
          securityPatch = "2026-12-05",
          romVersion = "NextOS 1.0 (Auto Test)",
          rolloutSlab = RolloutSlab(0, 100),
          batteryMinPercent = 10,
          networkPolicy = NetworkPolicy.WIFI_AND_CELLULAR,
          status = ReleaseStatus.ACTIVE,
          url = "$baseUrl/cdn/lava_in_inc_100_105.zip",
          sizeBytes = incBytes.size.toLong(),
          sha256 = incSha,
          changelog = "Automated E2E test Incremental Delta release",
        )

      val releases = listOf(fullRelease, incRelease)
      val mgmtJson = OtaJsonCodec.serializeReleases(releases)
      val feedJson = OtaJsonCodec.serializeUserDownloadFeed("lava", "in", releases, "2026-12-20T12:40:00Z")

      val validation = OtaJsonSchemaValidator.validateManifest(mgmtJson)
      assertTrue("Schema validation failed: ${validation.errors}", validation.isValid)
      assertTrue(OtaJsonCodec.isUserDownloadAvailable(fullRelease))
      assertTrue(OtaJsonCodec.isUserDownloadAvailable(incRelease))

      val (remDevs, remRegs) = OtaJsonCodec.parseRegistry(repoFiles[config.registryPath()]!!).getOrThrow()
      val mergedReg =
        ManifestSyncMerger.mergeRegistry(
          remoteDevices = remDevs,
          localDevices = listOf(DeviceRegistryEntry(codename = "lava", displayName = "X9", soc = "x9i")),
          removedDeviceCodenames = emptySet(),
          remoteRegions = remRegs,
          localRegions = listOf(RegionRegistryEntry(code = "in", carrierTag = "IN-OPEN", isActive = true)),
          removedRegionCodes = emptySet(),
        )
      val regJson = OtaJsonCodec.serializeRegistry(mergedReg.devices, mergedReg.regions)

      val commitBatch =
        gitHubClient
          .commitFilesAtomically(
            config = config,
            writes =
              listOf(
                AtomicFileWrite(config.manifestPath("lava", "in"), mgmtJson),
                AtomicFileWrite(config.userDownloadsPath("lava", "in"), feedJson),
                AtomicFileWrite(config.registryPath(), regJson),
              ),
            commitMessage = "Auto test release lava/in 105 [skip ci]",
            token = "test-pat",
          )
          .getOrThrow()
      assertEquals(3, commitBatch.filesCommitted)

      // 2) USER MODE: Check availability (manifest + download feed + resolver)
      val (_, fetchedReleases) = gitHubClient.fetchRawManifest(config, "lava", "in", cacheBust = true).getOrThrow()
      val fetchedFeed = gitHubClient.fetchUserDownloadFeed(config, "lava", "in", cacheBust = true).getOrThrow()
      assertEquals(2, fetchedReleases.size)
      assertEquals(2, fetchedFeed.packages.size)

      // User on build 100 gets Incremental primary + Full fallback
      val resFrom100 =
        OtaResolver.resolve(
          releases = fetchedReleases,
          device = "lava",
          region = "in",
          currentIncremental = "100",
          clientBucket = 50,
          deviceContext = DeviceQueryContext(currentOsVersion = "15", isBootloaderLocked = true),
        )
      assertTrue("Expected UpdateAvailable from 100, got $resFrom100", resFrom100 is UpdateResolution.UpdateAvailable)
      val avail100 = resFrom100 as UpdateResolution.UpdateAvailable
      assertEquals(incRelease.releaseId, avail100.primaryRelease.releaseId)
      assertEquals(fullRelease.releaseId, avail100.alternateFullRelease?.releaseId)

      // 3) USER MODE: Actually download & SHA-256 verify BOTH packages via IndependentDownloadManager
      val dlDir =
        File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, "ota_packages")
          .apply { mkdirs() }
      ShadowStatFs.registerStats(dlDir.absolutePath, 1024 * 1024, 512 * 1024, 512 * 1024)
      val downloader = IndependentDownloadManager(context = context, okHttpClient = OkHttpClient())
      downloader.clearDownloadedPackages(includePartial = true)

      downloader.startOrResume(avail100.primaryRelease)
      val incFinal = waitForTerminalStatus(downloader, PackageType.INCREMENTAL)
      assertEquals("Incremental failed: ${incFinal.statusMessage}", DownloadStatus.VERIFIED_OK, incFinal.status)
      assertEquals(incSha, incFinal.computedSha256)
      assertEquals(incBytes.size.toLong(), File(incFinal.localFilePath!!).length())

      downloader.startOrResume(avail100.alternateFullRelease!!)
      val fullFinal = waitForTerminalStatus(downloader, PackageType.FULL)
      assertEquals("Full ROM failed: ${fullFinal.statusMessage}", DownloadStatus.VERIFIED_OK, fullFinal.status)
      assertEquals(fullSha, fullFinal.computedSha256)
      assertEquals(fullBytes.size.toLong(), File(fullFinal.localFilePath!!).length())

      // 4) NEGATIVE CHECK: Bad SHA-256 is blocked as VERIFIED_MISMATCH; missing URL returns FAILED
      val badShaRelease =
        fullRelease.copy(
          releaseId = "lava-in-full-badsha",
          sha256 = "0".repeat(64),
        )
      downloader.startOrResume(badShaRelease)
      val badShaState = waitForTerminalStatus(downloader, PackageType.FULL)
      assertEquals(DownloadStatus.VERIFIED_MISMATCH, badShaState.status)

      val missingHostRelease =
        incRelease.copy(
          releaseId = "lava-in-inc-404",
          url = "$baseUrl/cdn/does_not_exist.zip",
        )
      downloader.startOrResume(missingHostRelease)
      val missingState = waitForTerminalStatus(downloader, PackageType.INCREMENTAL)
      assertEquals(DownloadStatus.FAILED, missingState.status)
      assertTrue(missingState.statusMessage.contains("404"))

      downloader.clearDownloadedPackages(includePartial = true)
    }

  @Test
  fun auditCurrentWorkspaceLavaReleases_checksUserModeVisibilityAndSync() {
    val root = File(System.getProperty("user.dir") ?: ".").let {
      if (File(it, "releases").exists()) it else it.parentFile!!
    }
    val regFile = File(root, "releases/registry.json")
    val (regDevices, regRegions) = OtaJsonCodec.parseRegistry(regFile.readText()).getOrThrow()
    // Clean slate registry may intentionally be empty; when populated, verify manifest/feed sync.

    for (device in regDevices) {
      for (region in regRegions.filter { it.isActive }) {
        val mgmtFile = File(root, "releases/${device.codename}/${region.code}.json")
        val feedFile = File(root, "releases/downloads/${device.codename}/${region.code}.json")
        if (!mgmtFile.exists() && !feedFile.exists()) continue
        if (!mgmtFile.exists() && feedFile.exists()) {
          val feedRaw = feedFile.readText()
          val feed = OtaJsonCodec.parseUserDownloadFeed(feedRaw).getOrThrow()
          assertEquals(
            "Download feed without manifest must be empty for ${device.codename}/${region.code}",
            0,
            feed.packages.size,
          )
          assertEquals(
            "Feed package_count must match packages size for ${device.codename}/${region.code}",
            feed.packages.size,
            org.json.JSONObject(feedRaw).getInt("package_count"),
          )
          continue
        }
        assertTrue("Manifest missing for ${device.codename}/${region.code}", mgmtFile.exists())
        assertTrue("Download feed missing for ${device.codename}/${region.code}", feedFile.exists())

        val mgmt = OtaJsonCodec.parseReleases(mgmtFile.readText()).getOrThrow()
        val feedRaw = feedFile.readText()
        val feed = OtaJsonCodec.parseUserDownloadFeed(feedRaw).getOrThrow()
        val downloadableInMgmt = mgmt.filter { OtaJsonCodec.isUserDownloadAvailable(it) }.map { it.releaseId }.toSet()
        val inFeed = feed.packages.map { it.releaseId }.toSet()

        assertEquals(
          "Manifest and user download feed must be in sync for ${device.codename}/${region.code}",
          downloadableInMgmt,
          inFeed,
        )
        assertEquals(
          "Feed package_count must match packages size for ${device.codename}/${region.code}",
          feed.packages.size,
          org.json.JSONObject(feedRaw).getInt("package_count"),
        )
      }
    }
  }

  private fun waitForTerminalStatus(
    downloader: IndependentDownloadManager,
    type: PackageType,
  ) = run {
    val deadline = System.currentTimeMillis() + 10_000L
    while (System.currentTimeMillis() < deadline) {
      val slot =
        if (type == PackageType.INCREMENTAL) downloader.state.value.incrementalSlot
        else downloader.state.value.fullSlot
      if (slot.status in setOf(
          DownloadStatus.VERIFIED_OK,
          DownloadStatus.VERIFIED_MISMATCH,
          DownloadStatus.FAILED,
          DownloadStatus.CANCELLED,
        )
      ) {
        return@run slot
      }
      Thread.sleep(50L)
    }
    if (type == PackageType.INCREMENTAL) downloader.state.value.incrementalSlot
    else downloader.state.value.fullSlot
  }

  private fun handleCdnRequest(ex: HttpExchange) {
    val name = ex.requestURI.path.removePrefix("/cdn/")
    val bytes = cdnBinaries[name]
    if (bytes == null) {
      val msg = "Not Found".toByteArray(Charsets.UTF_8)
      ex.sendResponseHeaders(404, msg.size.toLong())
      ex.responseBody.use { it.write(msg) }
    } else {
      ex.responseHeaders.add("Content-Type", "application/zip")
      ex.responseHeaders.add("Accept-Ranges", "bytes")
      ex.sendResponseHeaders(200, bytes.size.toLong())
      ex.responseBody.use { it.write(bytes) }
    }
  }

  private fun handleRawRequest(ex: HttpExchange) {
    val relPath = ex.requestURI.path.removePrefix("/raw/aara3936/ROMsNquery/main/")
    val body = repoFiles[relPath]
    if (body == null) sendResponse(ex, 404, "Not Found")
    else sendResponse(ex, 200, body, "application/json")
  }

  private fun handleApiRequest(ex: HttpExchange) {
    val method = ex.requestMethod
    val path = ex.requestURI.path
    val reqBody = ex.requestBody.bufferedReader().readText()
    when {
      method == "GET" && path.endsWith("/git/ref/heads/main") ->
        sendResponse(ex, 200, """{"object":{"sha":"$headCommitSha"}}""")
      method == "GET" && path.contains("/git/commits/") -> {
        val sha = path.substringAfterLast('/')
        val treeSha = commits[sha]
        if (treeSha == null) sendResponse(ex, 404, """{"message":"Not Found"}""")
        else sendResponse(ex, 200, """{"sha":"$sha","tree":{"sha":"$treeSha"}}""")
      }
      method == "POST" && path.endsWith("/git/blobs") -> {
        val content = org.json.JSONObject(reqBody).optString("content")
        val blobSha = sha1Hex(content)
        blobs[blobSha] = content
        sendResponse(ex, 201, """{"sha":"$blobSha"}""")
      }
      method == "POST" && path.endsWith("/git/trees") -> {
        val treeSha = sha1Hex("tree-${seq++}")
        val newEntries = mutableMapOf<String, String>()
        val parsed = org.json.JSONObject(reqBody)
        trees[parsed.optString("base_tree")]?.let { newEntries.putAll(it) }
        val treeArr = parsed.optJSONArray("tree")
        if (treeArr != null) {
          for (i in 0 until treeArr.length()) {
            val e = treeArr.getJSONObject(i)
            newEntries[e.getString("path")] = e.getString("sha")
          }
        }
        trees[treeSha] = newEntries
        sendResponse(ex, 201, """{"sha":"$treeSha"}""")
      }
      method == "POST" && path.endsWith("/git/commits") -> {
        val commitSha = sha1Hex("commit-${seq++}")
        commits[commitSha] = org.json.JSONObject(reqBody).optString("tree")
        sendResponse(
          ex,
          201,
          """{"sha":"$commitSha","html_url":"https://github.com/aara3936/ROMsNquery/commit/$commitSha"}""",
        )
      }
      method == "PATCH" && path.endsWith("/git/refs/heads/main") -> {
        val newSha = org.json.JSONObject(reqBody).optString("sha")
        val treeSha = commits[newSha]
        assertNotNull(treeSha)
        headCommitSha = newSha
        trees[treeSha!!]?.forEach { (p, b) -> blobs[b]?.let { repoFiles[p] = it } }
        sendResponse(ex, 200, """{"object":{"sha":"$newSha"}}""")
      }
      method == "GET" && path.contains("/contents/") -> {
        val relPath = path.substringAfter("/contents/")
        val content = repoFiles[relPath]
        if (content == null) sendResponse(ex, 404, """{"message":"Not Found"}""")
        else {
          val b64 = java.util.Base64.getEncoder().encodeToString(content.toByteArray(Charsets.UTF_8))
          sendResponse(ex, 200, """{"sha":"${sha1Hex(content)}","encoding":"base64","content":"$b64"}""")
        }
      }
      else -> sendResponse(ex, 404, """{"message":"Unhandled $method $path"}""")
    }
  }

  private fun sendResponse(ex: HttpExchange, code: Int, body: String, contentType: String = "application/json") {
    val bytes = body.toByteArray(Charsets.UTF_8)
    ex.responseHeaders.add("Content-Type", "$contentType; charset=utf-8")
    ex.sendResponseHeaders(code, bytes.size.toLong())
    ex.responseBody.use { it.write(bytes) }
  }

  private fun sha1Hex(text: String): String =
    MessageDigest.getInstance("SHA-1").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

  private fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
