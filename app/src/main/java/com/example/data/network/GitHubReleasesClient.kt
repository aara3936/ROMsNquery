package com.example.data.network

import com.example.data.model.AppSelfUpdateInfo
import com.example.data.model.GitHubConfig
import com.example.data.model.GitHubReleaseAssetInfo
import com.example.data.model.GitHubReleaseSummary
import com.example.data.model.OtaV5Version
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject

/** Single source of truth for the outbound HTTP User-Agent header across NextOS clients. */
internal val NEXTOS_USER_AGENT: String = "NextOS-Android/${OtaV5Version.APP_VERSION_NAME}"

/**
 * Focused client for GitHub Releases management, asset uploads, APK self-update checks,
 * and opt-in rollout telemetry webhooks. Extracted from GitHubOtaClient to keep
 * manifest/sync networking isolated from release-asset publishing.
 */
internal class GitHubReleasesClient(
  private val okHttpClient: OkHttpClient,
  private val apiBaseUrl: String,
  private val requestBuilder: (url: String, token: String, forceNetwork: Boolean) -> Request.Builder,
  private val executeWithRetry: suspend (Request, suspend (Response) -> Any?) -> Any?,
) {

  @Suppress("UNCHECKED_CAST")
  private suspend fun <T> runRetried(
    request: Request,
    block: suspend (Response) -> T,
  ): T = executeWithRetry(request) { resp -> block(resp) } as T

  suspend fun listGitHubReleases(
    config: GitHubConfig,
    token: String,
  ): Result<List<GitHubReleaseSummary>> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(config.isValidRepoConfig()) { "GitHub Owner, Repository, and Branch are required." }
        val owner = GitHubOtaClient.encodeSegment(config.owner.trim())
        val repo = GitHubOtaClient.encodeSegment(config.repo.trim())
        val url = "$apiBaseUrl/repos/$owner/$repo/releases?per_page=20"
        val req = requestBuilder(url, token, true).build()
        runRetried(req) { resp ->
          val body = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            throw IOException("GET $url -> HTTP ${resp.code}: ${extractApiMsg(body, resp.message)}")
          }
          val arr = JSONArray(body)
          buildList {
            for (i in 0 until arr.length()) {
              val obj = arr.optJSONObject(i) ?: continue
              add(parseReleaseSummary(obj))
            }
          }
        }
      }
    }

  suspend fun createGitHubRelease(
    config: GitHubConfig,
    tagName: String,
    title: String,
    notes: String,
    token: String,
  ): Result<GitHubReleaseSummary> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(token.isNotBlank()) { "GitHub PAT with Contents: Read and write is required." }
        require(config.isValidRepoConfig()) { "GitHub Owner, Repository, and Branch are required." }
        val cleanTag = tagName.trim()
        require(cleanTag.isNotEmpty()) { "Release tag name is required." }

        val owner = GitHubOtaClient.encodeSegment(config.owner.trim())
        val repo = GitHubOtaClient.encodeSegment(config.repo.trim())
        val url = "$apiBaseUrl/repos/$owner/$repo/releases"
        val payload =
          JSONObject().apply {
            put("tag_name", cleanTag)
            put("target_commitish", config.branch.trim().ifEmpty { "main" })
            put("name", title.trim().ifEmpty { cleanTag })
            put("body", notes.trim())
            put("draft", false)
            put("prerelease", false)
          }
        val req =
          requestBuilder(url, token, true)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        runRetried(req) { resp ->
          val body = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            throw IOException("POST $url -> HTTP ${resp.code}: ${extractApiMsg(body, resp.message)}")
          }
          parseReleaseSummary(JSONObject(body))
        }
      }
    }

  suspend fun uploadReleaseAsset(
    uploadUrlTemplate: String,
    fileName: String,
    contentType: String,
    contentLength: Long,
    openStream: () -> InputStream,
    token: String,
    onProgress: (Long, Long) -> Unit = { _, _ -> },
  ): Result<GitHubReleaseAssetInfo> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(token.isNotBlank()) { "GitHub PAT is required to upload release assets." }
        val baseUpload = uploadUrlTemplate.substringBefore("{").trim()
        require(baseUpload.startsWith("https://")) { "Invalid release upload URL." }
        val targetUrl = "$baseUpload?name=${GitHubOtaClient.encodeSegment(fileName.trim())}"

        val streamBody =
          object : RequestBody() {
            override fun contentType(): MediaType = contentType.toMediaType()
            override fun contentLength(): Long = contentLength
            override fun writeTo(sink: BufferedSink) {
              openStream().use { input ->
                val buffer = ByteArray(65536)
                var uploaded = 0L
                var lastEmit = 0L
                while (true) {
                  val read = input.read(buffer)
                  if (read <= 0) break
                  sink.write(buffer, 0, read)
                  uploaded += read
                  val now = System.currentTimeMillis()
                  if (now - lastEmit >= 200L) {
                    lastEmit = now
                    onProgress(uploaded, contentLength)
                  }
                }
                onProgress(uploaded, contentLength)
              }
            }
          }

        val uploadClient =
          okHttpClient
            .newBuilder()
            .writeTimeout(15, TimeUnit.MINUTES)
            .readTimeout(5, TimeUnit.MINUTES)
            .build()
        val req =
          Request.Builder()
            .url(targetUrl)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", NEXTOS_USER_AGENT)
            .header("Authorization", "Bearer ${token.trim()}")
            .post(streamBody)
            .build()

        uploadClient.newCall(req).execute().use { resp ->
          val body = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            throw IOException("Upload asset failed (HTTP ${resp.code}): ${extractApiMsg(body, resp.message)}")
          }
          val obj = JSONObject(body)
          GitHubReleaseAssetInfo(
            id = obj.optLong("id", 0L),
            name = obj.optString("name", fileName),
            sizeBytes = obj.optLong("size", contentLength),
            downloadUrl = obj.optString("browser_download_url"),
            contentType = obj.optString("content_type", contentType),
            updatedAt = obj.optString("updated_at"),
          )
        }
      }
    }

  suspend fun fetchLatestAppRelease(
    config: GitHubConfig,
    currentVersionName: String,
    currentVersionCode: Long,
    token: String = "",
  ): Result<AppSelfUpdateInfo> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(config.isValidRepoConfig()) { "GitHub Owner and Repository are required." }
        val owner = GitHubOtaClient.encodeSegment(config.owner.trim())
        val repo = GitHubOtaClient.encodeSegment(config.repo.trim())
        val url = "$apiBaseUrl/repos/$owner/$repo/releases/tags/latest-apk"
        val req = requestBuilder(url, token, true).build()
        runRetried(req) { resp ->
          val body = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            throw IOException(
              if (resp.code == 404) {
                "No 'latest-apk' release published yet in ${config.owner}/${config.repo}."
              } else {
                "GET $url -> HTTP ${resp.code}: ${extractApiMsg(body, resp.message)}"
              }
            )
          }
          val summary = parseReleaseSummary(JSONObject(body))
          val apkAsset =
            summary.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
              ?: summary.assets.firstOrNull()
          val tagVersionMatch =
            Regex("v?(\\d+\\.\\d+(?:\\.\\d+)?(?:-[0-9A-Za-z.-]+)?)")
              .find("${summary.name} ${summary.body}")
              ?.groupValues
              ?.getOrNull(1)
          val remoteCodeMatch =
            Regex("(?:versionCode|build)\\s*[:=#]?\\s*(\\d+)", RegexOption.IGNORE_CASE)
              .find("${summary.name} ${summary.body}")
              ?.groupValues
              ?.getOrNull(1)
              ?.toLongOrNull()
          val remoteHasHigherSemver =
            tagVersionMatch != null && compareVersionStrings(tagVersionMatch, currentVersionName) > 0
          val remoteHasHigherCode =
            remoteCodeMatch != null && remoteCodeMatch > currentVersionCode
          val hasNewer = remoteHasHigherSemver || remoteHasHigherCode
          val summaryMsg =
            when {
              hasNewer ->
                "Newer release ${tagVersionMatch ?: "build $remoteCodeMatch"} found on GitHub Releases (installed: $currentVersionName)."
              apkAsset != null ->
                "Latest CI build '${apkAsset.name}' published ${summary.publishedAt.ifBlank { "recently" }}. Installed: NextOS $currentVersionName ($currentVersionCode)."
              else ->
                "Release 'latest-apk' found (${summary.tagName}), but no APK asset is attached."
            }
          AppSelfUpdateInfo(
            currentVersionName = currentVersionName,
            currentVersionCode = currentVersionCode,
            remoteTagName = summary.tagName,
            remoteTitle = summary.name,
            releaseNotes = summary.body,
            releaseHtmlUrl = summary.htmlUrl.ifBlank {
              "https://github.com/${config.owner.trim()}/${config.repo.trim()}/releases/tag/latest-apk"
            },
            apkDownloadUrl = apkAsset?.downloadUrl.orEmpty(),
            apkFileName = apkAsset?.name.orEmpty(),
            apkSizeBytes = apkAsset?.sizeBytes ?: 0L,
            publishedAt = summary.publishedAt,
            hasNewerBuild = hasNewer,
            statusSummary = summaryMsg,
          )
        }
      }
    }

  suspend fun postRolloutTelemetryEvent(
    webhookUrl: String,
    payload: JSONObject,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cleanUrl = webhookUrl.trim()
        require(cleanUrl.startsWith("https://")) {
          "Telemetry webhook URL must use HTTPS."
        }
        val telemetryClient =
          okHttpClient
            .newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .build()
        val req =
          Request.Builder()
            .url(cleanUrl)
            .header("Content-Type", "application/json; charset=utf-8")
            .header("User-Agent", NEXTOS_USER_AGENT)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        telemetryClient.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) {
            throw IOException("Telemetry webhook returned HTTP ${resp.code}")
          }
        }
      }
    }

  companion object {
    internal fun parseReleaseSummary(obj: JSONObject): GitHubReleaseSummary {
      val assetsArr = obj.optJSONArray("assets") ?: JSONArray()
      val assets = buildList {
        for (i in 0 until assetsArr.length()) {
          val a = assetsArr.optJSONObject(i) ?: continue
          add(
            GitHubReleaseAssetInfo(
              id = a.optLong("id", 0L),
              name = a.optString("name"),
              sizeBytes = a.optLong("size", 0L),
              downloadUrl = a.optString("browser_download_url"),
              contentType = a.optString("content_type"),
              updatedAt = a.optString("updated_at"),
              downloadCount = a.optLong("download_count", 0L),
            )
          )
        }
      }
      return GitHubReleaseSummary(
        id = obj.optLong("id", 0L),
        tagName = obj.optString("tag_name"),
        name = obj.optString("name"),
        body = obj.optString("body"),
        htmlUrl = obj.optString("html_url"),
        uploadUrl = obj.optString("upload_url"),
        draft = obj.optBoolean("draft", false),
        prerelease = obj.optBoolean("prerelease", false),
        createdAt = obj.optString("created_at"),
        publishedAt = obj.optString("published_at"),
        assets = assets,
      )
    }

    internal fun extractApiMsg(body: String, fallback: String): String =
      runCatching { JSONObject(body).optString("message") }.getOrNull()?.ifBlank { null } ?: fallback

    internal fun compareVersionStrings(left: String, right: String): Int {
      val cleanLeft = left.trim().removePrefix("v").removePrefix("V").substringBefore('+')
      val cleanRight = right.trim().removePrefix("v").removePrefix("V").substringBefore('+')
      val (leftCore, leftPre) = cleanLeft.split('-', limit = 2).let { it[0] to it.getOrNull(1) }
      val (rightCore, rightPre) = cleanRight.split('-', limit = 2).let { it[0] to it.getOrNull(1) }

      val lParts = Regex("\\d+").findAll(leftCore).map { it.value.toIntOrNull() ?: 0 }.toList()
      val rParts = Regex("\\d+").findAll(rightCore).map { it.value.toIntOrNull() ?: 0 }.toList()
      if (lParts.isEmpty() || rParts.isEmpty()) return cleanLeft.compareTo(cleanRight, ignoreCase = true)

      val maxCoreLen = maxOf(lParts.size, rParts.size)
      for (i in 0 until maxCoreLen) {
        val lv = lParts.getOrElse(i) { 0 }
        val rv = rParts.getOrElse(i) { 0 }
        if (lv != rv) return lv.compareTo(rv)
      }

      // SemVer 2.0 pre-release precedence: stable (no suffix) > pre-release.
      if (leftPre == null && rightPre == null) return 0
      if (leftPre == null) return 1
      if (rightPre == null) return -1

      val lIds = leftPre.split('.')
      val rIds = rightPre.split('.')
      val maxPreLen = maxOf(lIds.size, rIds.size)
      for (i in 0 until maxPreLen) {
        if (i >= lIds.size) return -1
        if (i >= rIds.size) return 1
        val li = lIds[i]
        val ri = rIds[i]
        val lNum = li.toIntOrNull()
        val rNum = ri.toIntOrNull()
        val cmp =
          when {
            lNum != null && rNum != null -> lNum.compareTo(rNum)
            lNum != null -> -1
            rNum != null -> 1
            else -> li.compareTo(ri, ignoreCase = true)
          }
        if (cmp != 0) return cmp
      }
      return 0
    }
  }
}
