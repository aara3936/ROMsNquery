package com.example

import com.example.data.json.OtaJsonCodec
import com.example.data.json.OtaJsonSchemaValidator
import com.example.data.model.AtomicFileWrite
import com.example.data.model.BootloaderRequirement
import com.example.data.model.ChangelogSections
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
import com.example.util.Formatters
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.security.MessageDigest
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * End-to-end autonomous verification of the OTA Forge release-to-download pipeline:
 * 1. Dual-write atomic commit of management manifest, user download feed, and registry.json
 *    with exact post-commit per-file Git blob SHAs (distinct from commit SHA).
 * 2. Strict schema & downloadability gating (HTTPS URL, size > 0, 64-hex SHA-256, active/non-halted).
 * 3. Simulated /user fetch (raw manifest + dedicated user download feed + registry),
 *    case/whitespace normalization, fallback metadata preservation, and OtaResolver eligibility.
 * 4. Negative checks: incomplete/metadata-only build, halted build, invalid/hostless URL,
 *    and missing feed path reporting.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReleaseToDownloadEndToEndTest {

  private lateinit var server: HttpServer
  private lateinit var baseUrl: String
  private lateinit var client: GitHubOtaClient

  private val blobs = mutableMapOf<String, String>()
  private val trees = mutableMapOf<String, Map<String, String>>()
  private val commits = mutableMapOf<String, String>()
  private val repoFiles = mutableMapOf<String, String>()
  private var headCommitSha = "1111111111111111111111111111111111111111"
  private var seq = 1

  private val config =
    GitHubConfig(
      owner = "aara3936",
      repo = "ROMsNquery",
      branch = "main",
      dataRoot = "releases",
    )

  private val validSha256 = "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789"
  private val validHttpsUrl = "https://cdn.example.org/roms/ota_testphone_in_full_105.zip"
  private val validSizeBytes = 2_147_483_648L

  @Before
  fun setUp() {
    blobs.clear()
    trees.clear()
    commits.clear()
    repoFiles.clear()
    seq = 1
    headCommitSha = "1111111111111111111111111111111111111111"
    val initialTreeSha = "2222222222222222222222222222222222222222"
    trees[initialTreeSha] = emptyMap()
    commits[headCommitSha] = initialTreeSha

    server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    baseUrl = "http://127.0.0.1:${server.address.port}"

    server.createContext("/api/") { ex -> handleApiRequest(ex) }
    server.createContext("/raw/") { ex -> handleRawRequest(ex) }
    server.start()

    client =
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
  fun fullReleaseToDownloadPipeline_normalizesPaths_syncsRegistry_returnsBlobShas_andResolvesInUserPortal() =
    runTest {
      // Seed a pre-existing registry without testphone
      val initialRegistry =
        OtaJsonCodec.serializeRegistry(
          devices = listOf(DeviceRegistryEntry(codename = "lava", displayName = "X9", soc = "x9i")),
          regions = listOf(RegionRegistryEntry(code = "pk", carrierTag = "PK-PTA", isActive = true)),
        )
      repoFiles[config.registryPath()] = initialRegistry

      // Normalize messy user/developer input
      val rawDevice = "  TestPhone  "
      val rawRegion = "  IN  "
      val normDevice = rawDevice.trim().lowercase()
      val normRegion = rawRegion.trim().lowercase()
      val mgmtPath = config.manifestPath(rawDevice, rawRegion)
      val feedPath = config.userDownloadsPath(rawDevice, rawRegion)
      val regPath = config.registryPath()

      assertEquals("releases/testphone/in.json", mgmtPath)
      assertEquals("releases/downloads/testphone/in.json", feedPath)

      // Construct a complete downloadable release with OEM targeting and structured changelog
      val release =
        OtaRelease(
          releaseId = "$normDevice-$normRegion-full-full-to-105",
          buildId = "AP3A.261220.001",
          device = normDevice,
          region = normRegion,
          channel = ReleaseChannel.STABLE,
          fromIncremental = "*",
          toIncremental = "105",
          packageType = PackageType.FULL,
          androidVersion = "15",
          securityPatch = "2026-12-05",
          romVersion = "ForgeOS 3.3",
          rolloutSlab = RolloutSlab(0, 100),
          minOsVersion = "14",
          regionLock = "IN",
          bootloaderStatus = BootloaderRequirement.LOCKED,
          batteryMinPercent = 25,
          networkPolicy = NetworkPolicy.WIFI_AND_CELLULAR,
          mandatoryUpdate = true,
          status = ReleaseStatus.ACTIVE,
          halted = false,
          url = validHttpsUrl,
          sizeBytes = validSizeBytes,
          sha256 = validSha256,
          changelog = "Security and stability improvements",
          changelogSections =
            ChangelogSections(
              security = "December 2026 patch",
              bugFixes = "Fixed OTA download visibility",
            ),
        )

      val mgmtJson = OtaJsonCodec.serializeReleases(listOf(release))
      val feedJson =
        OtaJsonCodec.serializeUserDownloadFeed(
          device = normDevice,
          region = normRegion,
          releases = listOf(release),
          updatedAtIso = "2026-12-20T12:00:00Z",
        )

      // Validate manifest schema strictly before commit
      val validation = OtaJsonSchemaValidator.validateManifest(mgmtJson)
      assertTrue("Expected valid manifest schema, got errors=${validation.errors}", validation.isValid)
      assertTrue("Expected release to be marked user-downloadable", OtaJsonCodec.isUserDownloadAvailable(release))

      // Merge registry non-destructively so testphone + in are added without losing lava + pk
      val (remoteDevs, remoteRegs) = OtaJsonCodec.parseRegistry(initialRegistry).getOrThrow()
      val mergedRegistry =
        ManifestSyncMerger.mergeRegistry(
          remoteDevices = remoteDevs,
          localDevices = listOf(DeviceRegistryEntry(codename = normDevice, displayName = "Test Phone")),
          removedDeviceCodenames = emptySet(),
          remoteRegions = remoteRegs,
          localRegions = listOf(RegionRegistryEntry(code = normRegion, carrierTag = "IN-OPEN", isActive = true)),
          removedRegionCodes = emptySet(),
        )
      val regJson = OtaJsonCodec.serializeRegistry(mergedRegistry.devices, mergedRegistry.regions)

      // Commit atomically (direct file writes only, no GitHub Actions workflows)
      val batch =
        client
          .commitFilesAtomically(
            config = config,
            writes =
              listOf(
                AtomicFileWrite(path = mgmtPath, utf8Content = mgmtJson),
                AtomicFileWrite(path = feedPath, utf8Content = feedJson),
                AtomicFileWrite(path = regPath, utf8Content = regJson),
              ),
            commitMessage = "Release $normDevice $normRegion: * -> 105 [skip ci]",
            token = "test-pat-token",
          )
          .getOrThrow()

      assertEquals(3, batch.filesCommitted)
      assertTrue(batch.fileBlobShas.containsKey(mgmtPath))
      assertTrue(batch.fileBlobShas.containsKey(feedPath))
      assertTrue(batch.fileBlobShas.containsKey(regPath))
      // Per-file blob SHAs must match exact Git blob SHA and NEVER equal the commit SHA
      assertNotEquals(batch.commitSha, batch.fileBlobShas[mgmtPath])
      assertEquals(sha1Hex(mgmtJson), batch.fileBlobShas[mgmtPath])

      // Simulate /user registry fetch
      val (fetchedDevs, fetchedRegs) =
        client.fetchPublicRegistry(config, cacheBust = true).getOrThrow()
      assertTrue(fetchedDevs.any { it.codename == "lava" })
      assertTrue(fetchedDevs.any { it.codename == normDevice })
      assertTrue(fetchedRegs.any { it.code == normRegion })

      // Simulate /user management manifest fetch & user download feed fetch
      val (_, fetchedReleases) =
        client.fetchRawManifest(config, rawDevice, rawRegion, cacheBust = true).getOrThrow()
      assertEquals(1, fetchedReleases.size)
      assertEquals(release.releaseId, fetchedReleases.first().releaseId)

      val fetchedFeed =
        client.fetchUserDownloadFeed(config, rawDevice, rawRegion, cacheBust = true).getOrThrow()
      assertEquals(1, fetchedFeed.packages.size)
      val pkg = fetchedFeed.packages.first()
      assertTrue(pkg.available)
      assertEquals(validHttpsUrl, pkg.downloadUrl)
      assertEquals(validSizeBytes, pkg.sizeBytes)
      assertEquals(validSha256, pkg.sha256)
      assertEquals("AP3A.261220.001", pkg.buildId)
      assertEquals("14", pkg.minOsVersion)
      assertEquals("IN", pkg.regionLock)
      assertEquals(BootloaderRequirement.LOCKED, pkg.bootloaderStatus)
      assertEquals("December 2026 patch", pkg.changelogSections.security)

      // Fallback conversion preserves full OEM rules & changelog sections
      val fallbackRelease = pkg.toOtaRelease()
      assertEquals("AP3A.261220.001", fallbackRelease.buildId)
      assertEquals("14", fallbackRelease.minOsVersion)
      assertEquals("IN", fallbackRelease.regionLock)
      assertEquals(BootloaderRequirement.LOCKED, fallbackRelease.bootloaderStatus)
      assertEquals("December 2026 patch", fallbackRelease.changelogSections.security)

      // Resolve in /user with matching device context -> UpdateAvailable
      val resolution =
        OtaResolver.resolve(
          releases = fetchedReleases,
          device = rawDevice,
          region = rawRegion,
          currentIncremental = "100",
          clientBucket = 12,
          deviceContext = DeviceQueryContext(currentOsVersion = "15", isBootloaderLocked = true),
        )
      assertTrue("Expected UpdateAvailable, got $resolution", resolution is UpdateResolution.UpdateAvailable)
      val avail = resolution as UpdateResolution.UpdateAvailable
      assertEquals(release.releaseId, avail.primaryRelease.releaseId)
      assertEquals(validHttpsUrl, avail.primaryRelease.url)

      // Verify fallback path also resolves identically with OEM gate enforced
      val blockedByBootloader =
        OtaResolver.resolve(
          releases = listOf(fallbackRelease),
          device = normDevice,
          region = normRegion,
          currentIncremental = "100",
          clientBucket = 12,
          deviceContext = DeviceQueryContext(currentOsVersion = "15", isBootloaderLocked = false),
        )
      assertTrue(
        "Fallback release must still enforce Bootloader LOCKED rule",
        blockedByBootloader is UpdateResolution.NoUpdateAvailable,
      )
    }

  @Test
  fun incompleteAndHaltedBuilds_areBlockedFromDownloadFeedAndRejectedByValidation() {
    val incomplete =
      OtaRelease(
        releaseId = "poco_c71-in-incremental-100-to-105",
        device = "poco_c71",
        region = "in",
        fromIncremental = "100",
        toIncremental = "105",
        packageType = PackageType.INCREMENTAL,
        status = ReleaseStatus.ACTIVE,
        halted = false,
        url = "",
        sizeBytes = 0L,
        sha256 = "",
      )
    assertFalse(OtaJsonCodec.isUserDownloadAvailable(incomplete))
    val schema = OtaJsonSchemaValidator.validateManifest(OtaJsonCodec.serializeReleases(listOf(incomplete)))
    assertFalse("Incomplete release must fail schema validation", schema.isValid)
    assertTrue(schema.errors.any { it.contains("url") })
    assertTrue(schema.errors.any { it.contains("size") })
    assertTrue(schema.errors.any { it.contains("sha256") })

    val feedJson = OtaJsonCodec.serializeUserDownloadFeed("poco_c71", "in", listOf(incomplete))
    val parsedFeed = OtaJsonCodec.parseUserDownloadFeed(feedJson).getOrThrow()
    assertTrue("Incomplete build must never appear in user download feed", parsedFeed.packages.isEmpty())

    // Halted build with valid URL/size/SHA must also be excluded
    val halted =
      incomplete.copy(
        releaseId = "testphone-in-full-halted",
        packageType = PackageType.FULL,
        fromIncremental = "*",
        status = ReleaseStatus.HALTED,
        halted = true,
        haltReason = "Critical bootloop",
        url = validHttpsUrl,
        sizeBytes = validSizeBytes,
        sha256 = validSha256,
      )
    assertFalse(OtaJsonCodec.isUserDownloadAvailable(halted))
    val haltedFeed =
      OtaJsonCodec.parseUserDownloadFeed(
        OtaJsonCodec.serializeUserDownloadFeed("testphone", "in", listOf(halted))
      ).getOrThrow()
    assertTrue("Halted build must never appear in user download feed", haltedFeed.packages.isEmpty())

    // Hostless / malformed URLs must be rejected
    assertFalse(Formatters.isValidHttpUrl(""))
    assertFalse(Formatters.isValidHttpUrl("https://"))
    assertFalse(Formatters.isValidHttpUrl("https://no-dot-host"))
    assertFalse(Formatters.isValidHttpUrl("https://example.com/has space.zip"))
    assertTrue(Formatters.isValidHttpUrl(validHttpsUrl))
    assertTrue(Formatters.isValidHttpUrl("http://localhost:8080/rom.zip"))
  }

  @Test
  fun missingManifestAndFeed_returnExactMissingRepositoryPaths() = runTest {
    val missingManifest = client.fetchRawManifest(config, "ghostdev", "jp", cacheBust = true)
    assertTrue(missingManifest.isFailure)
    assertTrue(
      missingManifest.exceptionOrNull()?.message.orEmpty().contains("releases/ghostdev/jp.json")
    )

    val missingFeed = client.fetchUserDownloadFeed(config, "ghostdev", "jp", cacheBust = true)
    assertTrue(missingFeed.isFailure)
    assertTrue(
      missingFeed.exceptionOrNull()?.message.orEmpty().contains("releases/downloads/ghostdev/jp.json")
    )
  }

  private fun handleRawRequest(ex: HttpExchange) {
    val prefix = "/raw/aara3936/ROMsNquery/main/"
    val relPath = ex.requestURI.path.removePrefix(prefix)
    val body = repoFiles[relPath]
    if (body == null) {
      sendResponse(ex, 404, "Not Found")
    } else {
      sendResponse(ex, 200, body, "application/json")
    }
  }

  private fun handleApiRequest(ex: HttpExchange) {
    val method = ex.requestMethod
    val path = ex.requestURI.path
    val reqBody = ex.requestBody.bufferedReader().readText()
    when {
      method == "GET" && path.endsWith("/git/ref/heads/main") -> {
        sendResponse(ex, 200, """{"object":{"sha":"$headCommitSha"}}""")
      }
      method == "GET" && path.contains("/git/commits/") -> {
        val sha = path.substringAfterLast('/')
        val treeSha = commits[sha]
        if (treeSha == null) sendResponse(ex, 404, """{"message":"Not Found"}""")
        else sendResponse(ex, 200, """{"sha":"$sha","tree":{"sha":"$treeSha"}}""")
      }
      method == "POST" && path.endsWith("/git/blobs") -> {
        val content = extractJsonString(reqBody, "content")
        val blobSha = sha1Hex(content)
        blobs[blobSha] = content
        sendResponse(ex, 201, """{"sha":"$blobSha"}""")
      }
      method == "POST" && path.endsWith("/git/trees") -> {
        val treeSha = fakeSha("tree-${seq++}")
        val newEntries = mutableMapOf<String, String>()
        val parsed = org.json.JSONObject(reqBody)
        val baseTree = parsed.optString("base_tree")
        trees[baseTree]?.let { newEntries.putAll(it) }
        val treeArr = parsed.optJSONArray("tree")
        if (treeArr != null) {
          for (i in 0 until treeArr.length()) {
            val entry = treeArr.getJSONObject(i)
            newEntries[entry.getString("path")] = entry.getString("sha")
          }
        }
        trees[treeSha] = newEntries
        sendResponse(ex, 201, """{"sha":"$treeSha"}""")
      }
      method == "POST" && path.endsWith("/git/commits") -> {
        val commitSha = fakeSha("commit-${seq++}")
        val treeSha = extractJsonString(reqBody, "tree")
        commits[commitSha] = treeSha
        sendResponse(
          ex,
          201,
          """{"sha":"$commitSha","html_url":"https://github.com/aara3936/ROMsNquery/commit/$commitSha"}""",
        )
      }
      method == "PATCH" && path.endsWith("/git/refs/heads/main") -> {
        val newSha = extractJsonString(reqBody, "sha")
        val treeSha = commits[newSha]
        assertNotNull("Patched commit SHA must exist", treeSha)
        headCommitSha = newSha
        trees[treeSha!!]?.forEach { (filePath, blobSha) ->
          blobs[blobSha]?.let { repoFiles[filePath] = it }
        }
        sendResponse(ex, 200, """{"object":{"sha":"$newSha"}}""")
      }
      method == "GET" && path.contains("/contents/") -> {
        val relPath = path.substringAfter("/contents/")
        val content = repoFiles[relPath]
        if (content == null) {
          sendResponse(ex, 404, """{"message":"Not Found"}""")
        } else {
          val b64 = java.util.Base64.getEncoder().encodeToString(content.toByteArray(Charsets.UTF_8))
          val blobSha = sha1Hex(content)
          sendResponse(
            ex,
            200,
            """{"sha":"$blobSha","encoding":"base64","content":"$b64"}""",
          )
        }
      }
      else -> sendResponse(ex, 404, """{"message":"Unhandled route $method $path"}""")
    }
  }

  private fun sendResponse(
    ex: HttpExchange,
    code: Int,
    body: String,
    contentType: String = "application/json",
  ) {
    val bytes = body.toByteArray(Charsets.UTF_8)
    ex.responseHeaders.add("Content-Type", "$contentType; charset=utf-8")
    ex.sendResponseHeaders(code, bytes.size.toLong())
    ex.responseBody.use { it.write(bytes) }
  }

  private fun extractJsonString(json: String, key: String): String {
    val parsed = org.json.JSONObject(json)
    return parsed.optString(key)
  }

  private fun sha1Hex(text: String): String {
    val digest = MessageDigest.getInstance("SHA-1").digest(text.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
  }

  private fun fakeSha(seed: String): String = sha1Hex(seed)
}
