package com.example

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AiAssistantUiState
import com.example.data.ai.AiChatMessage
import com.example.data.ai.AiChatRole
import com.example.data.ai.AiKeyStatus
import com.example.data.ai.GeminiAgentClient
import com.example.data.download.DownloadHistoryItem
import com.example.data.download.DownloadStatus
import com.example.data.json.ConfigShareCodec
import com.example.data.json.OtaJsonCodec
import com.example.data.model.AtomicFileWrite
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.ShareableOtaConfig
import com.example.data.network.GitHubCommitResult
import com.example.data.network.GitHubOtaClient
import com.example.data.security.SecureConfigStore
import com.example.util.DeviceTelemetryProvider
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

  @Test
  fun `github client creates missing manifest without sha and auto-resolves sha on existing update`() =
    runTest {
      val putBodies = mutableListOf<JSONObject>()
      var remoteExists = false
      var remoteSha = "sha_v1"

      val mockClient =
        OkHttpClient.Builder()
          .addInterceptor(
            Interceptor { chain ->
              val req = chain.request()
              val isContents = req.url.encodedPath.contains("/contents/")
              if (req.method == "GET" && isContents) {
                if (!remoteExists) {
                  Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(404)
                    .message("Not Found")
                    .body("{\"message\":\"Not Found\"}".toResponseBody("application/json".toMediaType()))
                    .build()
                } else {
                  val sampleJson =
                    "[{\"release_id\":\"lava-in-1\",\"device\":\"lava\",\"region\":\"in\",\"package_type\":\"full\",\"from_incremental\":\"*\",\"to_incremental\":\"105\",\"status\":\"active\",\"url\":\"https://cdn.example.org/lava.zip\",\"size\":1024,\"sha256\":\"${"a".repeat(64)}\"}]\n"
                  val b64 = Base64.encodeToString(sampleJson.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
                  val bodyJson =
                    JSONObject().apply {
                      put("sha", remoteSha)
                      put("encoding", "base64")
                      put("content", b64)
                    }
                  Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(bodyJson.toString().toResponseBody("application/json".toMediaType()))
                    .build()
                }
              } else if (req.method == "PUT" && isContents) {
                val buf = Buffer()
                req.body?.writeTo(buf)
                val payload = JSONObject(buf.readUtf8())
                putBodies += payload
                remoteExists = true
                remoteSha = "sha_v2"
                val respJson =
                  JSONObject().apply {
                    put("content", JSONObject().put("sha", remoteSha))
                    put("commit", JSONObject().put("html_url", "https://github.com/aara3936/ROMsNquery/commit/abc"))
                  }
                Response.Builder()
                  .request(req)
                  .protocol(Protocol.HTTP_1_1)
                  .code(201)
                  .message("Created")
                  .body(respJson.toString().toResponseBody("application/json".toMediaType()))
                  .build()
              } else {
                Response.Builder()
                  .request(req)
                  .protocol(Protocol.HTTP_1_1)
                  .code(404)
                  .message("Not Found")
                  .body("{}".toResponseBody("application/json".toMediaType()))
                  .build()
              }
            }
          )
          .build()

      val client = GitHubOtaClient(okHttpClient = mockClient)
      val cfg = GitHubConfig()

      // 1. Brand-new file creation omits sha and appends [skip ci] + trailing newline
      val createRes =
        client.commitContentsFile(
          config = cfg,
          path = "releases/new_dev/in.json",
          jsonContent = "[]",
          sha = null,
          commitMessage = "Create new_dev/in.json",
          token = "pat_test",
        )
      assertTrue(createRes is GitHubCommitResult.Success)
      assertFalse(putBodies[0].has("sha"))
      assertTrue(putBodies[0].getString("message").endsWith("[skip ci]"))

      // 2. Subsequent update automatically fetches latest remote sha (sha_v2) even if caller passed null
      val updateRes =
        client.commitContentsFile(
          config = cfg,
          path = "releases/new_dev/in.json",
          jsonContent = "[]",
          sha = null,
          commitMessage = "Update new_dev/in.json",
          token = "pat_test",
        )
      assertTrue(updateRes is GitHubCommitResult.Success)
      assertEquals("sha_v2", putBodies[1].getString("sha"))

      // 3. Cache-busted fetchRawManifest fetches live Contents JSON without stale raw CDN delay
      val liveFetch = client.fetchRawManifest(cfg, "lava", "in", cacheBust = true)
      assertTrue(liveFetch.isSuccess)
      assertEquals(1, liveFetch.getOrThrow().second.size)
    }

  @Test
  fun `parses both mirrors and mirror_urls arrays seamlessly and formats pretty json`() {
    val jsonMirrors =
      """
      [
        {
          "release_id": "r1",
          "device": "lava",
          "region": "in",
          "from_incremental": "*",
          "to_incremental": "105",
          "package_type": "full",
          "url": "https://cdn.example.org/a.zip",
          "size_bytes": 1234,
          "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
          "mirrors": ["https://m1.example.org/a.zip"]
        },
        {
          "release_id": "r2",
          "device": "lava",
          "region": "in",
          "from_incremental": "*",
          "to_incremental": "106",
          "package_type": "full",
          "url": "https://cdn.example.org/b.zip",
          "size_bytes": 1234,
          "sha256": "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
          "mirror_urls": ["https://m2.example.org/b.zip"]
        }
      ]
      """.trimIndent()
    val parsed = OtaJsonCodec.parseReleases(jsonMirrors).getOrThrow()
    assertEquals(listOf("https://m1.example.org/a.zip"), parsed[0].mirrorUrls)
    assertEquals(listOf("https://m2.example.org/b.zip"), parsed[1].mirrorUrls)

    val formatted = OtaJsonCodec.formatPrettyJson("""[{"a":1,"url":"https:\/\/example.org\/a.zip"}]""").getOrThrow()
    assertTrue(formatted.contains("\n"))
    assertTrue(formatted.endsWith("\n"))
    assertFalse(formatted.contains("\\/"))
  }

  @Test
  fun `round-trips ShareableOtaConfig json and deep link without sensitive fields`() {
    val input =
      ShareableOtaConfig(
        owner = "aara3936",
        repo = "ROMsNquery",
        branch = "main",
        dataRoot = "releases",
        device = "poco_c71",
        region = "global",
        channel = "beta",
      )
    val json = ConfigShareCodec.encodeToJson(input)
    assertFalse(json.contains("token", ignoreCase = true))
    assertFalse(json.contains("pin", ignoreCase = true))
    val fromJson = ConfigShareCodec.parse(json).getOrThrow()
    assertEquals(input, fromJson)

    val link = ConfigShareCodec.encodeToDeepLink(input)
    assertTrue(link.startsWith("otaforge://config?"))
    val fromLink = ConfigShareCodec.parse(link).getOrThrow()
    assertEquals(input, fromLink)

    val noChannel = ConfigShareCodec.parse("""{"owner":"a","repo":"b"}""").getOrThrow()
    assertNull(noChannel.channel)
  }

  @Test
  fun `blocks workflow commits and skips downloads subfolder during repo tree scan`() =
    runTest {
      var networkCalled = false
      val mockClient =
        OkHttpClient.Builder()
          .addInterceptor(
            Interceptor { chain ->
              val req = chain.request()
              if (req.url.encodedPath.contains("/git/trees/")) {
                val treeJson =
                  """
                  {
                    "tree": [
                      {"path": "releases/registry.json", "type": "blob"},
                      {"path": "releases/lava/in.json", "type": "blob"},
                      {"path": "releases/downloads/lava/in.json", "type": "blob"}
                    ]
                  }
                  """.trimIndent()
                Response.Builder()
                  .request(req)
                  .protocol(Protocol.HTTP_1_1)
                  .code(200)
                  .message("OK")
                  .body(treeJson.toResponseBody("application/json".toMediaType()))
                  .build()
              } else {
                networkCalled = true
                Response.Builder()
                  .request(req)
                  .protocol(Protocol.HTTP_1_1)
                  .code(200)
                  .message("OK")
                  .body("{}".toResponseBody("application/json".toMediaType()))
                  .build()
              }
            }
          )
          .build()

      val client = GitHubOtaClient(okHttpClient = mockClient)
      val cfg = GitHubConfig()

      val blockedWorkflow =
        client.commitContentsFile(
          config = cfg,
          path = ".github/workflows/release.yml",
          jsonContent = "name: bad\n",
          sha = null,
          commitMessage = "Attempt workflow write",
          token = "pat_test",
        )
      assertTrue(blockedWorkflow is GitHubCommitResult.Failure)
      assertFalse(networkCalled)

      val blockedAtomic =
        client.commitFilesAtomically(
          config = cfg,
          writes = listOf(AtomicFileWrite(path = ".github/workflows/release.yml", utf8Content = "name: bad\n")),
          commitMessage = "Attempt atomic workflow write",
          token = "pat_test",
        )
      assertTrue(blockedAtomic.isFailure)
      assertFalse(networkCalled)

      val scanResult =
        client
          .scanReleaseTree(
            config = cfg,
            token = "pat_test",
            registeredDevices = listOf(DeviceRegistryEntry(codename = "lava", displayName = "Lava")),
          )
          .getOrThrow()
      assertEquals(1, scanResult.totalManifestFiles)
      assertEquals(listOf("lava"), scanResult.discoveredDevices)
      assertEquals(listOf("in"), scanResult.deviceRegionsMap["lava"])
      assertFalse(scanResult.discoveredDevices.contains("downloads"))
      assertTrue(scanResult.unlistedDevices.isEmpty())
      assertTrue(scanResult.orphanManifests.isEmpty())
    }

  @Test
  fun `serializes dual-format management manifest and direct user download feed`() {
    val activeFull =
      OtaRelease(
        releaseId = "rel-full-106",
        device = "lava",
        region = "in",
        channel = ReleaseChannel.STABLE,
        fromIncremental = "*",
        toIncremental = "106",
        packageType = PackageType.FULL,
        status = ReleaseStatus.ACTIVE,
        url = "https://cdn.example.org/full_106.zip",
        sizeBytes = 2_400_000_000L,
        sha256 = "b".repeat(64),
      )
    val haltedInc =
      OtaRelease(
        releaseId = "rel-inc-100-105",
        device = "lava",
        region = "in",
        channel = ReleaseChannel.STABLE,
        fromIncremental = "100",
        toIncremental = "105",
        packageType = PackageType.INCREMENTAL,
        halted = true,
        url = "https://cdn.example.org/inc_100-105.zip",
        sizeBytes = 120_000_000L,
        sha256 = "a".repeat(64),
      )
    val pausedFull =
      activeFull.copy(releaseId = "rel-full-107", toIncremental = "107", status = ReleaseStatus.PAUSED)

    val managementJson = OtaJsonCodec.serializeReleases(listOf(activeFull, haltedInc, pausedFull))
    assertTrue(managementJson.contains("\"user_download\""))
    assertTrue(managementJson.contains("\"rollout_slab\""))
    assertEquals(3, OtaJsonCodec.parseReleases(managementJson).getOrThrow().size)

    val userFeedJson =
      OtaJsonCodec.serializeUserDownloadFeed(
        device = "lava",
        region = "in",
        releases = listOf(activeFull, haltedInc, pausedFull),
        updatedAtIso = "2026-12-13T12:00:00Z",
      )
    val parsedFeed = OtaJsonCodec.parseUserDownloadFeed(userFeedJson).getOrThrow()
    assertEquals("otaforge.user_downloads.v1", parsedFeed.schema)
    assertEquals("lava", parsedFeed.device)
    assertEquals("in", parsedFeed.region)
    assertEquals(1, parsedFeed.packages.size)
    assertEquals("rel-full-106", parsedFeed.packages.first().releaseId)
    assertEquals(activeFull.url, parsedFeed.packages.first().downloadUrl)
  }

  @Test
  fun `preserves legacy gemini-3_5-flash-lite chat history verbatim while stamping new turns`() {
    val legacyJson =
      """
      [
        {
          "id": "m-old-1",
          "role": "USER",
          "text": "Audit lava in India",
          "timestampLabel": "10:00:00",
          "isLocalFallback": false,
          "toolBadges": ["audit_release_readiness"]
        },
        {
          "id": "m-old-2",
          "role": "ASSISTANT",
          "text": "All clear for lava/in.",
          "timestampLabel": "10:00:05",
          "isLocalFallback": false,
          "toolBadges": ["audit_release_readiness", "get_workspace_overview"]
        }
      ]
      """.trimIndent()

    val decoded = SecureConfigStore.decodeAiChatHistory(legacyJson)
    assertEquals(2, decoded.size)
    assertEquals("m-old-1", decoded[0].id)
    assertEquals(AiChatRole.USER, decoded[0].role)
    assertEquals("Audit lava in India", decoded[0].text)
    assertEquals("10:00:00", decoded[0].timestampLabel)
    assertEquals(listOf("audit_release_readiness"), decoded[0].toolBadges)
    assertFalse(decoded[0].isLocalFallback)
    assertEquals("", decoded[0].modelUsed)

    assertEquals("m-old-2", decoded[1].id)
    assertEquals(AiChatRole.ASSISTANT, decoded[1].role)
    assertEquals("All clear for lava/in.", decoded[1].text)
    assertEquals("10:00:05", decoded[1].timestampLabel)
    assertEquals(listOf("audit_release_readiness", "get_workspace_overview"), decoded[1].toolBadges)
    assertEquals("", decoded[1].modelUsed)

    val newTurn =
      AiChatMessage(
        id = "m-new-3",
        role = AiChatRole.USER,
        text = "Check x9 pk feed",
        timestampLabel = "10:15:00",
        modelUsed = AiAssistantUiState.DEFAULT_GEMINI_MODEL,
      )
    val reEncoded = SecureConfigStore.encodeAiChatHistory(decoded + newTurn)
    val reDecoded = SecureConfigStore.decodeAiChatHistory(reEncoded)

    assertEquals(3, reDecoded.size)
    assertEquals("", reDecoded[0].modelUsed)
    assertEquals("", reDecoded[1].modelUsed)
    assertEquals("Audit lava in India", reDecoded[0].text)
    assertEquals("All clear for lava/in.", reDecoded[1].text)
    assertEquals("gemini-3.5-flash-lite", reDecoded[2].modelUsed)
    assertEquals("Check x9 pk feed", reDecoded[2].text)

    val rawArr = org.json.JSONArray(reEncoded)
    assertFalse(rawArr.getJSONObject(0).has("modelUsed"))
    assertFalse(rawArr.getJSONObject(1).has("modelUsed"))
    assertEquals("gemini-3.5-flash-lite", rawArr.getJSONObject(2).getString("modelUsed"))
  }

  @Test
  fun `gemini agent falls back in Auto mode from flash-lite 404 to hydrogen preserving history`() =
    runTest {
      val requestedPaths = mutableListOf<String>()
      var fallbackContentsJson: org.json.JSONArray? = null

      val mockClient =
        OkHttpClient.Builder()
          .addInterceptor(
            Interceptor { chain ->
              val req = chain.request()
              val path = req.url.encodedPath
              requestedPaths += path

              if (path.contains("/models/gemini-3.5-flash-lite:generateContent")) {
                Response.Builder()
                  .request(req)
                  .protocol(Protocol.HTTP_1_1)
                  .code(404)
                  .message("Not Found")
                  .body(
                    """{"error":{"message":"Model gemini-3.5-flash-lite not found"}}"""
                      .toResponseBody("application/json".toMediaType())
                  )
                  .build()
              } else if (path.contains("/models/gemini-4-hydrogen:generateContent")) {
                val buf = Buffer()
                req.body?.writeTo(buf)
                fallbackContentsJson = JSONObject(buf.readUtf8()).getJSONArray("contents")
                val okBody =
                  """
                  {
                    "candidates": [
                      {
                        "content": {
                          "role": "model",
                          "parts": [{"text": "Fallback reply succeeded."}]
                        }
                      }
                    ]
                  }
                  """.trimIndent()
                Response.Builder()
                  .request(req)
                  .protocol(Protocol.HTTP_1_1)
                  .code(200)
                  .message("OK")
                  .body(okBody.toResponseBody("application/json".toMediaType()))
                  .build()
              } else {
                Response.Builder()
                  .request(req)
                  .protocol(Protocol.HTTP_1_1)
                  .code(500)
                  .message("Unexpected")
                  .body("{}".toResponseBody("application/json".toMediaType()))
                  .build()
              }
            }
          )
          .build()

      val agent = GeminiAgentClient(baseClient = mockClient, baseUrl = "https://mock.gemini.test")
      val priorHistory =
        listOf(
          AiChatMessage("h1", AiChatRole.USER, "Previous 3.5 question", "09:00:00"),
          AiChatMessage("h2", AiChatRole.ASSISTANT, "Previous 3.5 answer", "09:00:02"),
        )

      val result =
        agent.runAgentTurn(
          apiKey = "test-key",
          model = AiAssistantUiState.DEFAULT_GEMINI_MODEL,
          systemInstruction = "System test",
          recentHistory = priorHistory,
          userPrompt = "New hydrogen prompt",
          selectionMode = com.example.data.ai.AiModelSelectionMode.AUTO,
          toolExecutor = { _, _ -> error("No tools expected") },
        )

      assertTrue(result.isSuccess)
      val turn = result.getOrThrow()
      assertTrue(turn.usedFallback)
      assertEquals("gemini-4-hydrogen", turn.modelUsed)
      assertEquals("Fallback reply succeeded.", turn.replyText)
      assertEquals(2, requestedPaths.size)
      assertTrue(requestedPaths[0].contains("gemini-3.5-flash-lite"))
      assertTrue(requestedPaths[1].contains("gemini-4-hydrogen"))

      val contents = fallbackContentsJson!!
      assertEquals(3, contents.length())
      assertEquals("Previous 3.5 question", contents.getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text"))
      assertEquals("Previous 3.5 answer", contents.getJSONObject(1).getJSONArray("parts").getJSONObject(0).getString("text"))
      assertEquals("New hydrogen prompt", contents.getJSONObject(2).getJSONArray("parts").getJSONObject(0).getString("text"))
    }

  @Test
  fun `gemini agent does NOT switch models in Manual mode on HTTP 404`() =
    runTest {
      val requestedPaths = mutableListOf<String>()

      val mockClient =
        OkHttpClient.Builder()
          .addInterceptor(
            Interceptor { chain ->
              val req = chain.request()
              requestedPaths += req.url.encodedPath
              Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(404)
                .message("Not Found")
                .body(
                  """{"error":{"message":"Model not found"}}"""
                    .toResponseBody("application/json".toMediaType())
                )
                .build()
            }
          )
          .build()

      val agent = GeminiAgentClient(baseClient = mockClient, baseUrl = "https://mock.gemini.test")
      val result =
        agent.runAgentTurn(
          apiKey = "test-key",
          model = AiAssistantUiState.MODEL_FLASH_LITE,
          systemInstruction = "System test",
          recentHistory = emptyList(),
          userPrompt = "Ping",
          selectionMode = com.example.data.ai.AiModelSelectionMode.MANUAL,
          toolExecutor = { _, _ -> error("No tools expected") },
        )

      assertTrue(result.isFailure)
      assertEquals(1, requestedPaths.size)
      assertTrue(requestedPaths[0].contains("gemini-3.5-flash-lite"))
    }

  @Test
  fun `gemini agent does not fall back on HTTP 401 auth error`() =
    runTest {
      val requestedPaths = mutableListOf<String>()

      val mockClient =
        OkHttpClient.Builder()
          .addInterceptor(
            Interceptor { chain ->
              val req = chain.request()
              requestedPaths += req.url.encodedPath
              Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(401)
                .message("Unauthorized")
                .body(
                  """{"error":{"message":"API key invalid"}}"""
                    .toResponseBody("application/json".toMediaType())
                )
                .build()
            }
          )
          .build()

      val agent = GeminiAgentClient(baseClient = mockClient, baseUrl = "https://mock.gemini.test")
      val result =
        agent.runAgentTurn(
          apiKey = "bad-key",
          model = AiAssistantUiState.DEFAULT_GEMINI_MODEL,
          systemInstruction = "System test",
          recentHistory = emptyList(),
          userPrompt = "Ping",
          toolExecutor = { _, _ -> error("No tools expected") },
        )

      assertTrue(result.isFailure)
      assertEquals(1, requestedPaths.size)
      assertTrue(requestedPaths[0].contains("gemini-3.5-flash-lite"))
    }

  @Test
  fun `gemini agent fails cleanly with prompt when local key is missing`() =
    runTest {
      var networkCalled = false
      val guardClient =
        OkHttpClient.Builder()
          .addInterceptor(
            Interceptor { chain ->
              networkCalled = true
              Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(500)
                .message("Should not be called")
                .body("{}".toResponseBody("application/json".toMediaType()))
                .build()
            }
          )
          .build()

      val agent = GeminiAgentClient(baseClient = guardClient)

      val missingKeyRes = agent.testApiKey(apiKey = "")
      assertEquals(AiKeyStatus.MISSING, missingKeyRes.status)
      assertTrue(missingKeyRes.message.contains("Enter your Gemini API key"))
      assertFalse(missingKeyRes.message.contains("aistudio.google.com"))

      val turnMissingKey =
        agent.runAgentTurn(
          apiKey = "",
          model = AiAssistantUiState.DEFAULT_GEMINI_MODEL,
          systemInstruction = "System",
          recentHistory = emptyList(),
          userPrompt = "Hello",
          toolExecutor = { _, _ -> error("No tools expected") },
        )
      assertTrue(turnMissingKey.isFailure)
      assertTrue(turnMissingKey.exceptionOrNull()?.message.orEmpty().contains("Enter your key"))
      assertFalse(networkCalled)
    }

  @Test
  fun `gemini agent passes key via header rather than URL query parameter`() =
    runTest {
      var seenHeaderKey: String? = null
      var seenQuery: String? = null

      val mockClient =
        OkHttpClient.Builder()
          .addInterceptor(
            Interceptor { chain ->
              val req = chain.request()
              seenHeaderKey = req.header("x-goog-api-key")
              seenQuery = req.url.encodedQuery
              Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"models":[{"name":"models/gemini-3.5-flash-lite"}]}""".toResponseBody("application/json".toMediaType()))
                .build()
            }
          )
          .build()

      val agent = GeminiAgentClient(baseClient = mockClient, baseUrl = "https://mock.gemini.test")
      val res = agent.testApiKey(apiKey = "unit-local-key", preferredModel = AiAssistantUiState.DEFAULT_GEMINI_MODEL)
      assertEquals(AiKeyStatus.CONNECTED, res.status)
      assertEquals("unit-local-key", seenHeaderKey)
      assertFalse(seenQuery.orEmpty().contains("unit-local-key"))
    }

  @Test
  fun `ai agent handler reads strictly from device-local store and prompts when none saved`() =
    runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val store = SecureConfigStore(context)
      store.clearGeminiApiKey()
      store.clearGeminiBaseUrl()

      var state = com.example.ui.OtaForgeUiState()
      val emitted = mutableListOf<String>()
      val handler =
        com.example.ui.OtaForgeAiAgentHandler(
          scope = this,
          configStore = store,
          gitHubClient = com.example.data.OtaServiceLocator.gitHubClient(),
          geminiClient = GeminiAgentClient(baseClient = OkHttpClient()),
          bridge =
            object : com.example.ui.AiViewModelBridge {
              override fun currentState() = state
              override fun updateAdminState(transform: (com.example.ui.AdminUiState) -> com.example.ui.AdminUiState) {
                state = state.copy(admin = transform(state.admin))
              }
              override fun updateAiState(transform: (AiAssistantUiState) -> AiAssistantUiState) {
                state = state.copy(admin = state.admin.copy(aiAssistant = transform(state.admin.aiAssistant)))
              }
              override fun upsertDevice(entry: DeviceRegistryEntry) {}
              override fun removeDevice(codename: String) {}
              override fun upsertRegion(entry: com.example.data.model.RegionRegistryEntry) {}
              override fun removeRegion(code: String) {}
              override fun updateBuilder(transform: (com.example.ui.ReleaseBuilderState) -> com.example.ui.ReleaseBuilderState) {}
              override fun removeReleaseFromStaged(path: String, releaseId: String) {}
              override fun setReleaseStatus(path: String, releaseId: String, status: ReleaseStatus) {}
              override fun pushRegistryToGitHub() {}
              override fun commitManifest(path: String) {}
              override fun commitAllStagedManifests() {}
              override fun releaseAndCommitFromBuilder(customCommitMessage: String?) {}
              override fun haltBuildAcrossAllRegions(targetIncrementalOrBuild: String, reason: String) {}
              override fun setDeveloperSection(section: com.example.ui.DeveloperSection) {}
              override fun resolveDeviceCodename(input: String) = input
              override fun runSimulator() {}
              override fun persistStagedDrafts() {}
              override fun currentUtcIso(offsetHours: Long) = "2026-12-21T00:00:00Z"
              override fun emitMessage(msg: String) {
                emitted += msg
              }
              override fun touchDeveloperActivity() {}
            },
        )

      handler.restoreInitialAiState()
      assertFalse(state.admin.aiAssistant.hasSavedApiKey)
      assertTrue(state.admin.aiAssistant.hasSavedBaseUrl)
      assertEquals(AiAssistantUiState.DEFAULT_API_BASE_URL, state.admin.aiAssistant.apiBaseUrlInput)
      assertEquals(AiKeyStatus.MISSING, state.admin.aiAssistant.keyStatus)
      assertTrue(state.admin.aiAssistant.keyStatusMessage.contains("No Gemini API key saved"))

      // Typing a key without saving locally must NOT bypass device-local storage requirement
      handler.updateApiKeyInput("unsaved-ui-key")
      handler.sendUserMessage("audit workspace")
      kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        for (attempt in 1..40) {
          if (emitted.isNotEmpty() &&
            state.admin.aiAssistant.messages.any { it.role == AiChatRole.ASSISTANT }
          ) {
            break
          }
          kotlinx.coroutines.delay(50)
        }
      }

      assertTrue(emitted.any { it.contains("Enter & save your Gemini API key") })
      val assistantMsg = state.admin.aiAssistant.messages.lastOrNull { it.role == AiChatRole.ASSISTANT }
      assertTrue(assistantMsg != null)
      assertTrue(assistantMsg!!.toolBadges.contains("Key Required"))
      assertTrue(assistantMsg.text.contains("Enter your Gemini API key"))
    }
}
