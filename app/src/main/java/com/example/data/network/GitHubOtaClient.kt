package com.example.data.network

import android.util.Base64
import com.example.data.json.OtaJsonCodec
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubConfig
import com.example.data.model.OtaRelease
import com.example.data.model.RegionRegistryEntry
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class ContentsFetchResult(
  val path: String,
  val sha: String?,
  val rawJson: String,
  val releases: List<OtaRelease>,
  val existedOnGitHub: Boolean,
)

sealed class GitHubCommitResult {
  data class Success(val path: String, val newSha: String?, val commitUrl: String?) :
    GitHubCommitResult()

  data class ShaConflict(val path: String, val message: String) : GitHubCommitResult()

  data class Failure(val httpCode: Int, val message: String, val hint: String?) :
    GitHubCommitResult()
}

data class RepoConnectionStatus(
  val ok: Boolean,
  val fullName: String = "",
  val defaultBranch: String = "",
  val canPush: Boolean = false,
  val message: String = "",
)

data class GitHubCommitEntry(
  val sha: String,
  val shortSha: String,
  val message: String,
  val authorName: String,
  val dateIso: String,
  val htmlUrl: String = "",
)

class GitHubOtaClient(
  val okHttpClient: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(30, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .build()
) {

  suspend fun fetchRawManifest(
    config: GitHubConfig,
    device: String,
    region: String,
    cacheBust: Boolean,
  ): Result<Pair<String, List<OtaRelease>>> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(config.isValidRepoConfig()) { "GitHub owner, repository, and branch are required." }
        require(device.isNotBlank() && region.isNotBlank()) {
          "Device codename and region code are required."
        }
        val baseUrl = config.rawUrl(device, region)
        val url =
          if (cacheBust) "$baseUrl?t=${System.currentTimeMillis()}" else baseUrl

        val requestBuilder =
          Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "OTA-Forge-Android/1.0")
        if (cacheBust) {
          requestBuilder.cacheControl(CacheControl.FORCE_NETWORK)
        }

        okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
          val body = response.body?.string().orEmpty()
          if (!response.isSuccessful) {
            if (response.code == 404) {
              throw IOException(
                "No OTA update manifest published yet (HTTP 404) for $device (${region.uppercase()})."
              )
            }
            throw IOException("HTTP ${response.code} checking update feed: ${response.message}")
          }
          val parsed = OtaJsonCodec.parseReleases(body).getOrThrow()
          body to parsed
        }
      }
    }

  suspend fun fetchPublicRegistry(
    config: GitHubConfig,
    cacheBust: Boolean = true,
  ): Result<Pair<List<DeviceRegistryEntry>, List<RegionRegistryEntry>>> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(config.isValidRepoConfig()) { "GitHub owner, repository, and branch are required." }
        val baseUrl = config.rawRegistryUrl()
        val url = if (cacheBust) "$baseUrl?t=${System.currentTimeMillis()}" else baseUrl
        val requestBuilder =
          Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "OTA-Forge-Android/1.0")
        if (cacheBust) {
          requestBuilder.cacheControl(CacheControl.FORCE_NETWORK)
        }
        okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
          val body = response.body?.string().orEmpty()
          if (!response.isSuccessful) {
            throw IOException("HTTP ${response.code} fetching public registry")
          }
          OtaJsonCodec.parseRegistry(body).getOrThrow()
        }
      }
    }

  suspend fun testConnection(
    config: GitHubConfig,
    token: String,
  ): RepoConnectionStatus =
    withContext(Dispatchers.IO) {
      if (!config.isValidRepoConfig()) {
        return@withContext RepoConnectionStatus(
          ok = false,
          message = "Enter GitHub Owner, Repository, and Branch first.",
        )
      }
      val owner = encodeSegment(config.owner.trim())
      val repo = encodeSegment(config.repo.trim())
      val url = "https://api.github.com/repos/$owner/$repo"
      val req =
        Request.Builder()
          .url(url)
          .header("Accept", "application/vnd.github+json")
          .header("X-GitHub-Api-Version", "2022-11-28")
          .header("User-Agent", "OTA-Forge-Android/1.0")
          .apply {
            if (token.isNotBlank()) header("Authorization", "Bearer ${token.trim()}")
          }
          .build()

      try {
        okHttpClient.newCall(req).execute().use { resp ->
          val body = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            val hint =
              when (resp.code) {
                401 -> "Token is invalid or expired."
                403 -> "Token lacks repository access or rate limit exceeded."
                404 -> "Repository not found (or private repo without token access)."
                else -> resp.message
              }
            return@withContext RepoConnectionStatus(
              ok = false,
              message = "HTTP ${resp.code}: $hint",
            )
          }
          val json = JSONObject(body)
          val fullName = json.optString("full_name")
          val defaultBranch = json.optString("default_branch", "main")
          val permissions = json.optJSONObject("permissions")
          val canPush = permissions?.optBoolean("push", false) ?: false
          val msg =
            when {
              token.isBlank() -> "Public read verified ($fullName). Add a PAT for write sync."
              canPush -> "Connected to $fullName with Contents write access."
              else ->
                "Connected to $fullName, but token may lack push/Contents write permission."
            }
          RepoConnectionStatus(
            ok = true,
            fullName = fullName,
            defaultBranch = defaultBranch,
            canPush = canPush,
            message = msg,
          )
        }
      } catch (e: Exception) {
        RepoConnectionStatus(ok = false, message = e.message ?: "Network error")
      }
    }

  suspend fun fetchContentsFile(
    config: GitHubConfig,
    device: String,
    region: String,
    token: String,
  ): Result<ContentsFetchResult> =
    fetchRawContentsAtPath(
      config = config,
      path = config.manifestPath(device, region),
      token = token,
      parseAsReleases = true,
    )

  suspend fun fetchRawContentsAtPath(
    config: GitHubConfig,
    path: String,
    token: String,
    parseAsReleases: Boolean = true,
  ): Result<ContentsFetchResult> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(config.isValidRepoConfig()) { "GitHub Owner, Repository, and Branch are required." }
        val owner = encodeSegment(config.owner.trim())
        val repo = encodeSegment(config.repo.trim())
        val encodedPath = path.split('/').joinToString("/") { encodeSegment(it) }
        val branch = URLEncoder.encode(config.branch.trim(), "UTF-8")
        val url = "https://api.github.com/repos/$owner/$repo/contents/$encodedPath?ref=$branch"

        val req =
          Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "OTA-Forge-Android/1.0")
            .apply {
              if (token.isNotBlank()) header("Authorization", "Bearer ${token.trim()}")
            }
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
          val body = resp.body?.string().orEmpty()
          if (resp.code == 404) {
            return@runCatching ContentsFetchResult(
              path = path,
              sha = null,
              rawJson = if (parseAsReleases) "[]" else "{}",
              releases = emptyList(),
              existedOnGitHub = false,
            )
          }
          if (!resp.isSuccessful) {
            val apiMsg =
              runCatching { JSONObject(body).optString("message") }.getOrNull() ?: resp.message
            throw IOException("GitHub Contents GET failed (HTTP ${resp.code}): $apiMsg")
          }
          val json = JSONObject(body)
          val sha = json.optString("sha").ifBlank { null }
          val contentBase64 = json.optString("content").replace("\n", "").replace("\r", "")
          val decoded =
            if (contentBase64.isEmpty()) (if (parseAsReleases) "[]" else "{}")
            else String(Base64.decode(contentBase64, Base64.DEFAULT), Charsets.UTF_8)
          val releases =
            if (parseAsReleases) OtaJsonCodec.parseReleases(decoded).getOrThrow() else emptyList()
          ContentsFetchResult(
            path = path,
            sha = sha,
            rawJson = decoded,
            releases = releases,
            existedOnGitHub = true,
          )
        }
      }
    }

  suspend fun commitContentsFile(
    config: GitHubConfig,
    path: String,
    jsonContent: String,
    sha: String?,
    commitMessage: String,
    token: String,
  ): GitHubCommitResult =
    withContext(Dispatchers.IO) {
      if (token.isBlank()) {
        return@withContext GitHubCommitResult.Failure(
          httpCode = 401,
          message = "Fine-Grained GitHub Personal Access Token is required to commit.",
          hint = "Save a PAT with Repository Contents: Read and write permission in Connection settings.",
        )
      }
      if (!config.isValidRepoConfig()) {
        return@withContext GitHubCommitResult.Failure(
          httpCode = 400,
          message = "Invalid GitHub configuration.",
          hint = "Verify Owner, Repository, and Branch.",
        )
      }
      val owner = encodeSegment(config.owner.trim())
      val repo = encodeSegment(config.repo.trim())
      val encodedPath = path.split('/').joinToString("/") { encodeSegment(it) }
      val url = "https://api.github.com/repos/$owner/$repo/contents/$encodedPath"

      val encodedBase64 =
        Base64.encodeToString(jsonContent.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

      val payload =
        JSONObject().apply {
          put("message", commitMessage)
          put("content", encodedBase64)
          put("branch", config.branch.trim())
          if (!sha.isNullOrBlank()) {
            put("sha", sha)
          }
        }

      val req =
        Request.Builder()
          .url(url)
          .put(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
          .header("Accept", "application/vnd.github+json")
          .header("X-GitHub-Api-Version", "2022-11-28")
          .header("Authorization", "Bearer ${token.trim()}")
          .header("User-Agent", "OTA-Forge-Android/1.0")
          .build()

      try {
        okHttpClient.newCall(req).execute().use { resp ->
          val body = resp.body?.string().orEmpty()
          val json = runCatching { JSONObject(body) }.getOrNull()
          val apiMsg = json?.optString("message")?.ifBlank { null } ?: resp.message

          when {
            resp.isSuccessful -> {
              val contentObj = json?.optJSONObject("content")
              val commitObj = json?.optJSONObject("commit")
              GitHubCommitResult.Success(
                path = path,
                newSha = contentObj?.optString("sha")?.ifBlank { null },
                commitUrl = commitObj?.optString("html_url")?.ifBlank { null },
              )
            }
            resp.code == 409 -> {
              GitHubCommitResult.ShaConflict(
                path = path,
                message = "SHA conflict on $path ($apiMsg). Remote file changed since last fetch.",
              )
            }
            resp.code == 401 || resp.code == 403 || resp.code == 404 -> {
              val hint =
                when (resp.code) {
                  401 -> "Check that your GitHub PAT is valid and not expired."
                  403 ->
                    "Token lacks 'Contents: Read and write' permission on $owner/$repo, or branch is protected."
                  404 ->
                    "Repository/branch not found, or Fine-Grained PAT does not grant Contents access to this repo."
                  else -> null
                }
              GitHubCommitResult.Failure(resp.code, apiMsg, hint)
            }
            else -> GitHubCommitResult.Failure(resp.code, apiMsg, null)
          }
        }
      } catch (e: Exception) {
        GitHubCommitResult.Failure(0, e.message ?: "Network error", "Check internet connectivity.")
      }
    }

  suspend fun fetchRecentCommits(
    config: GitHubConfig,
    pathFilter: String?,
    token: String,
  ): Result<List<GitHubCommitEntry>> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(config.isValidRepoConfig()) {
          "GitHub Owner, Repository, and Branch are required."
        }
        val owner = encodeSegment(config.owner.trim())
        val repo = encodeSegment(config.repo.trim())
        val branch = URLEncoder.encode(config.branch.trim(), "UTF-8")
        val pathQuery =
          pathFilter?.trim()?.takeIf { it.isNotEmpty() }?.let {
            "&path=${URLEncoder.encode(it, "UTF-8")}"
          } ?: ""
        val url =
          "https://api.github.com/repos/$owner/$repo/commits?sha=$branch&per_page=15$pathQuery"

        val req =
          Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "OTA-Forge-Android/1.0")
            .apply {
              if (token.isNotBlank()) header("Authorization", "Bearer ${token.trim()}")
            }
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
          val body = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            val apiMsg =
              runCatching { JSONObject(body).optString("message") }.getOrNull() ?: resp.message
            throw IOException("GitHub Commits GET failed (HTTP ${resp.code}): $apiMsg")
          }
          val arr = JSONArray(body)
          buildList {
            for (i in 0 until arr.length()) {
              val obj = arr.optJSONObject(i) ?: continue
              val sha = obj.optString("sha")
              val commitObj = obj.optJSONObject("commit")
              val authorObj = commitObj?.optJSONObject("author")
              add(
                GitHubCommitEntry(
                  sha = sha,
                  shortSha = sha.take(7),
                  message = commitObj?.optString("message").orEmpty(),
                  authorName = authorObj?.optString("name").orEmpty().ifBlank { "Maintainer" },
                  dateIso = authorObj?.optString("date").orEmpty(),
                  htmlUrl = obj.optString("html_url").orEmpty(),
                )
              )
            }
          }
        }
      }
    }

  suspend fun fetchManifestAtCommit(
    config: GitHubConfig,
    path: String,
    commitSha: String,
    token: String,
  ): Result<ContentsFetchResult> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(config.isValidRepoConfig()) {
          "GitHub Owner, Repository, and Branch are required."
        }
        val owner = encodeSegment(config.owner.trim())
        val repo = encodeSegment(config.repo.trim())
        val encodedPath = path.split('/').joinToString("/") { encodeSegment(it) }
        val ref = URLEncoder.encode(commitSha.trim(), "UTF-8")
        val url = "https://api.github.com/repos/$owner/$repo/contents/$encodedPath?ref=$ref"

        val req =
          Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "OTA-Forge-Android/1.0")
            .apply {
              if (token.isNotBlank()) header("Authorization", "Bearer ${token.trim()}")
            }
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
          val body = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            val apiMsg =
              runCatching { JSONObject(body).optString("message") }.getOrNull() ?: resp.message
            throw IOException("Snapshot fetch failed (HTTP ${resp.code}): $apiMsg")
          }
          val json = JSONObject(body)
          val contentBase64 = json.optString("content").replace("\n", "").replace("\r", "")
          val decoded =
            if (contentBase64.isEmpty()) "[]"
            else String(Base64.decode(contentBase64, Base64.DEFAULT), Charsets.UTF_8)
          val releases = OtaJsonCodec.parseReleases(decoded).getOrThrow()
          ContentsFetchResult(
            path = path,
            sha = json.optString("sha").ifBlank { null },
            rawJson = decoded,
            releases = releases,
            existedOnGitHub = true,
          )
        }
      }
    }

  private fun encodeSegment(segment: String): String =
    URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
}
