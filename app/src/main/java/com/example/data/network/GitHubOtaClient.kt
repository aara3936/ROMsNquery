package com.example.data.network

import android.util.Base64
import com.example.data.diagnostics.DiagnosticSeverity
import com.example.data.diagnostics.OtaDiagnosticLogger
import com.example.data.diagnostics.SecretMasker
import com.example.data.json.OtaJsonCodec
import com.example.data.model.AccessControlBundle
import com.example.data.model.AppSelfUpdateInfo
import com.example.data.model.AtomicFileWrite
import com.example.data.model.BetaApplication
import com.example.data.model.BetaFormSchema
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.GitHubCommitBatchResult
import com.example.data.model.GitHubConfig
import com.example.data.model.GitHubReleaseAssetInfo
import com.example.data.model.GitHubReleaseSummary
import com.example.data.model.OtaRelease
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.RemoteDigestProbeResult
import com.example.data.model.RepoTreeScanResult
import com.example.data.model.TombstoneRecord
import com.example.data.model.TrackControlState
import com.example.data.model.UserDownloadFeed
import com.example.util.Formatters
import java.io.IOException
import java.io.InputStream
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import okio.source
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
  val rateLimitRemaining: Int? = null,
  val rateLimitLimit: Int? = null,
  val rateLimitResetEpochSec: Long? = null,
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
      .build(),
  private val apiBaseUrl: String = DEFAULT_API_BASE_URL,
  private val rawBaseUrl: String = DEFAULT_RAW_BASE_URL,
  val diagnosticLogger: OtaDiagnosticLogger? = null,
) {

  data class CachedSnapshotInfo(
    val cacheKey: String,
    val etag: String?,
    val lastModified: String?,
    val body: String,
    val savedAtMillis: Long,
  )

  private data class CachedHttpPayload(
    val cacheKey: String,
    val etag: String?,
    val lastModified: String?,
    val body: String,
    val savedAtMillis: Long,
  )

  private val rawEtagCache = ConcurrentHashMap<String, CachedHttpPayload>()
  private val staleFallbackKeys = ConcurrentHashMap.newKeySet<String>()
  private val inFlightFetches =
    ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<Result<String>>>()

  private fun putCachedPayload(payload: CachedHttpPayload) {
    rawEtagCache[payload.cacheKey] = payload
    val maxEntries = com.example.data.model.OtaV5RuntimeConfig.FROZEN_DEFAULT.maxEtagCacheEntries
    if (rawEtagCache.size > maxEntries) {
      val oldest =
        rawEtagCache.entries
          .sortedBy { it.value.savedAtMillis }
          .take(rawEtagCache.size - maxEntries)
      oldest.forEach {
        rawEtagCache.remove(it.key)
        staleFallbackKeys.remove(it.key)
      }
    }
  }

  fun cachedEntryCount(): Int = rawEtagCache.size

  fun inFlightFetchCount(): Int = inFlightFetches.size

  fun cancelInFlightFetches() {
    val snapshot = inFlightFetches.entries.toList()
    snapshot.forEach { (key, deferred) ->
      deferred.cancel()
      inFlightFetches.remove(key, deferred)
    }
  }

  fun getCachedSnapshot(cacheKey: String): CachedSnapshotInfo? =
    rawEtagCache[cacheKey]?.let {
      CachedSnapshotInfo(
        cacheKey = it.cacheKey,
        etag = it.etag,
        lastModified = it.lastModified,
        body = it.body,
        savedAtMillis = it.savedAtMillis,
      )
    }

  fun getCachedSnapshotForPath(config: GitHubConfig, path: String): CachedSnapshotInfo? =
    getCachedSnapshot(buildRawFileUrl(config, path))

  fun isStaleFallbackActive(cacheKey: String): Boolean =
    staleFallbackKeys.contains(cacheKey)

  fun evictCacheMatchingPath(pathFragment: String) {
    val clean = pathFragment.trim().trimStart('/').lowercase(Locale.US)
    if (clean.isEmpty()) return
    rawEtagCache.keys.filter { it.lowercase(Locale.US).contains(clean) }.forEach {
      rawEtagCache.remove(it)
      staleFallbackKeys.remove(it)
    }
  }

  fun evictCacheForDevice(deviceCode: String) {
    val clean = deviceCode.trim().lowercase(Locale.US)
    if (clean.isEmpty()) return
    evictCacheMatchingPath("/$clean/")
    evictCacheMatchingPath("registry.json")
    evictCacheMatchingPath("applications.json")
  }

  fun evictCacheForRegion(regionCode: String) {
    val clean = regionCode.trim().lowercase(Locale.US)
    if (clean.isEmpty()) return
    evictCacheMatchingPath("/$clean.json")
    evictCacheMatchingPath("registry.json")
    evictCacheMatchingPath("applications.json")
  }

  fun clearReadCache() {
    rawEtagCache.clear()
    staleFallbackKeys.clear()
  }

  suspend fun fetchRawManifest(
    config: GitHubConfig,
    device: String,
    region: String,
    cacheBust: Boolean,
    readOnlyToken: String = "",
  ): Result<Pair<String, List<OtaRelease>>> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(config.isValidRepoConfig()) { "GitHub owner, repository, and branch are required." }
        val cleanDevice = device.trim().lowercase()
        val cleanRegion = region.trim().lowercase()
        require(cleanDevice.isNotBlank() && cleanRegion.isNotBlank()) {
          "Device codename and region code are required."
        }
        val manifestPath = config.manifestPath(cleanDevice, cleanRegion)
        val notFoundMsg =
          "No OTA manifest published yet at '$manifestPath' for $cleanDevice (${cleanRegion.uppercase()})."

        val body =
          fetchRepoJsonWithFallback(
            config = config,
            path = manifestPath,
            cacheBust = cacheBust,
            readOnlyToken = readOnlyToken,
            notFoundMessage = notFoundMsg,
            errorPrefix = "Checking update feed ($manifestPath)",
            stepLabel = "MANIFEST",
            bodyValidator = { raw ->
              OtaJsonCodec.parseReleases(raw).getOrElse { parseErr ->
                throw IOException(
                  "Invalid OTA manifest JSON at '$manifestPath': ${parseErr.message ?: "Syntax error"}"
                )
              }
            },
          )
        val parsed =
          OtaJsonCodec.parseReleases(body).getOrElse { parseErr ->
            throw IOException(
              "Invalid OTA manifest JSON at '$manifestPath': ${parseErr.message ?: "Syntax error"}"
            )
          }
        body to parsed
      }
    }

  suspend fun fetchUserDownloadFeed(
    config: GitHubConfig,
    device: String,
    region: String,
    cacheBust: Boolean,
    readOnlyToken: String = "",
  ): Result<UserDownloadFeed> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(config.isValidRepoConfig()) { "GitHub owner, repository, and branch are required." }
        val cleanDevice = device.trim().lowercase()
        val cleanRegion = region.trim().lowercase()
        require(cleanDevice.isNotBlank() && cleanRegion.isNotBlank()) {
          "Device codename and region code are required."
        }
        val feedPath = config.userDownloadsPath(cleanDevice, cleanRegion)
        val notFoundMsg =
          "No user download feed published yet at '$feedPath' for $cleanDevice (${cleanRegion.uppercase()})."

        val body =
          fetchRepoJsonWithFallback(
            config = config,
            path = feedPath,
            cacheBust = cacheBust,
            readOnlyToken = readOnlyToken,
            notFoundMessage = notFoundMsg,
            errorPrefix = "Fetching user download feed ($feedPath)",
            stepLabel = "USER_DOWNLOADS_FEED",
            bodyValidator = { raw ->
              OtaJsonCodec.parseUserDownloadFeed(raw).getOrElse { parseErr ->
                throw IOException(
                  "Invalid user download JSON at '$feedPath': ${parseErr.message ?: "Syntax error"}"
                )
              }
            },
          )
        OtaJsonCodec.parseUserDownloadFeed(body).getOrElse { parseErr ->
          throw IOException(
            "Invalid user download JSON at '$feedPath': ${parseErr.message ?: "Syntax error"}"
          )
        }
      }
    }

  suspend fun fetchPublicRegistry(
    config: GitHubConfig,
    cacheBust: Boolean = true,
    readOnlyToken: String = "",
  ): Result<Pair<List<DeviceRegistryEntry>, List<RegionRegistryEntry>>> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(config.isValidRepoConfig()) { "GitHub owner, repository, and branch are required." }
        val regPath = config.registryPath()
        val notFoundMsg = "Registry file not found at '$regPath'."

        val body =
          fetchRepoJsonWithFallback(
            config = config,
            path = regPath,
            cacheBust = cacheBust,
            readOnlyToken = readOnlyToken,
            notFoundMessage = notFoundMsg,
            errorPrefix = "Fetching registry ($regPath)",
            stepLabel = "REGISTRY",
            bodyValidator = { raw ->
              OtaJsonCodec.parseRegistry(raw).getOrElse { parseErr ->
                throw IOException(
                  "Invalid registry JSON at '$regPath': ${parseErr.message ?: "Syntax error"}"
                )
              }
            },
          )
        OtaJsonCodec.parseRegistry(body).getOrElse { parseErr ->
          throw IOException(
            "Invalid registry JSON at '$regPath': ${parseErr.message ?: "Syntax error"}"
          )
        }
      }
    }

  suspend fun fetchAccessControlBundle(
    config: GitHubConfig,
    cacheBust: Boolean = true,
    readOnlyToken: String = "",
  ): Result<AccessControlBundle> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(config.isValidRepoConfig()) { "GitHub owner, repository, and branch are required." }
        val appPath = config.applicationsPath()
        val body =
          fetchRepoJsonWithFallback(
            config = config,
            path = appPath,
            cacheBust = cacheBust,
            readOnlyToken = readOnlyToken,
            notFoundMessage = "No beta applications roster at '$appPath' yet.",
            errorPrefix = "Fetching access controls ($appPath)",
            stepLabel = "ACCESS_CONTROLS",
            bodyValidator = { raw ->
              OtaJsonCodec.parseAccessControlBundle(raw).getOrElse { parseErr ->
                throw IOException(
                  "Invalid access control JSON at '$appPath': ${parseErr.message ?: "Syntax error"}"
                )
              }
            },
          )
        OtaJsonCodec.parseAccessControlBundle(body).getOrElse { AccessControlBundle() }
      }
    }

  suspend fun commitAccessControlBundle(
    config: GitHubConfig,
    token: String,
    applications: List<BetaApplication>,
    trackControls: List<TrackControlState>,
    updatedAtIso: String,
    commitMessage: String,
    deletedIds: Set<String> = emptySet(),
    tombstones: List<TombstoneRecord> = emptyList(),
    betaFormSchema: BetaFormSchema = BetaFormSchema(),
  ): Result<GitHubCommitResult> =
    withContext(Dispatchers.IO) {
      runCatching {
        val path = config.applicationsPath()
        val remoteMeta = fetchRawContentsAtPath(config, path, token, parseAsReleases = false).getOrNull()
        val json =
          OtaJsonCodec.serializeAccessControlBundle(
            bundle =
              AccessControlBundle(
                applications = applications,
                trackControls = trackControls,
                deletedIds = deletedIds,
                tombstones = tombstones,
                betaFormSchema = betaFormSchema,
                updatedAt = updatedAtIso,
              ),
            updatedAtIso = updatedAtIso,
          )
        when (
          val res =
            commitContentsFile(
              config = config,
              path = path,
              jsonContent = json,
              sha = remoteMeta?.sha,
              commitMessage = commitMessage.ifBlank { "Update Early Access & Closed Beta controls" },
              token = token,
            )
        ) {
          is GitHubCommitResult.Success -> res
          is GitHubCommitResult.Failure -> throw IOException(res.message)
          is GitHubCommitResult.ShaConflict ->
            throw IOException("Conflict saving access controls: ${res.message}. Pull online and try again.")
        }
      }
    }

  suspend fun fetchBetaApplications(
    config: GitHubConfig,
    cacheBust: Boolean = true,
    readOnlyToken: String = "",
  ): Result<List<BetaApplication>> =
    fetchAccessControlBundle(config, cacheBust, readOnlyToken).map { it.applications }

  suspend fun commitBetaApplications(
    config: GitHubConfig,
    token: String,
    applications: List<BetaApplication>,
    updatedAtIso: String,
    commitMessage: String,
  ): Result<GitHubCommitResult> =
    commitAccessControlBundle(
      config = config,
      token = token,
      applications = applications,
      trackControls = emptyList(),
      updatedAtIso = updatedAtIso,
      commitMessage = commitMessage,
    )

  private suspend fun fetchRepoJsonWithFallback(
    config: GitHubConfig,
    path: String,
    cacheBust: Boolean,
    readOnlyToken: String,
    notFoundMessage: String,
    errorPrefix: String,
    stepLabel: String = "FETCH",
    bodyValidator: ((String) -> Unit)? = null,
  ): String {
    val cacheKey = buildRawFileUrl(config, path)
    val dedupKey = "$cacheKey|auth=${readOnlyToken.isNotBlank()}"
    val existing = inFlightFetches[dedupKey]
    if (existing != null) {
      return existing.await().getOrThrow()
    }
    val deferred = kotlinx.coroutines.CompletableDeferred<Result<String>>()
    val raced = inFlightFetches.putIfAbsent(dedupKey, deferred)
    if (raced != null) {
      return raced.await().getOrThrow()
    }
    return try {
      val result =
        if (readOnlyToken.isNotBlank()) {
          fetchContentsJsonWithToken(
            config = config,
            path = path,
            token = readOnlyToken,
            notFoundMessage = notFoundMessage,
            cacheKey = cacheKey,
            cacheBust = cacheBust,
            stepLabel = "$stepLabel • API_AUTH",
            bodyValidator = bodyValidator,
          )
        } else {
          val url =
            if (cacheBust) "$cacheKey?t=${System.currentTimeMillis()}&_cb=${System.nanoTime()}"
            else cacheKey
          try {
            fetchRawTextWithEtagCache(
              cacheKey = cacheKey,
              url = url,
              cacheBust = cacheBust,
              notFoundMessage = notFoundMessage,
              errorPrefix = errorPrefix,
              stepLabel = "$stepLabel • RAW_CDN",
              bodyValidator = bodyValidator,
            )
          } catch (e: HttpStatusException) {
            if (e.code == 404) {
              // Fallback to public GitHub Contents API in case raw CDN caches a stale 404 for newly committed files.
              fetchContentsJsonWithToken(
                config = config,
                path = path,
                token = "",
                notFoundMessage = notFoundMessage,
                cacheKey = cacheKey,
                cacheBust = cacheBust,
                stepLabel = "$stepLabel • API_FALLBACK",
                bodyValidator = bodyValidator,
              )
            } else if (com.example.data.model.SyncBackoffPolicy.isRetryableStatus(e.code)) {
              delay(com.example.data.model.SyncBackoffPolicy.delayMillisForAttempt(0))
              fetchRawTextWithEtagCache(
                cacheKey = cacheKey,
                url = url,
                cacheBust = true,
                notFoundMessage = notFoundMessage,
                errorPrefix = errorPrefix,
                stepLabel = "$stepLabel • RAW_RETRY",
                bodyValidator = bodyValidator,
              )
            } else {
              throw e
            }
          }
        }
      deferred.complete(Result.success(result))
      result
    } catch (t: Throwable) {
      deferred.complete(Result.failure(t))
      throw t
    } finally {
      inFlightFetches.remove(dedupKey, deferred)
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
      val url = "$apiBaseUrl/repos/$owner/$repo"
      val req =
        apiRequestBuilder(url = url, token = token, forceNetwork = true).build()

      try {
        executeWithRetry(req) { resp ->
          val body = resp.body?.string().orEmpty()
          val rateRemaining = resp.header("X-RateLimit-Remaining")?.trim()?.toIntOrNull()
          val rateLimit = resp.header("X-RateLimit-Limit")?.trim()?.toIntOrNull()
          val rateReset = resp.header("X-RateLimit-Reset")?.trim()?.toLongOrNull()
          if (!resp.isSuccessful) {
            val apiMsg = runCatching { JSONObject(body).optString("message") }.getOrNull().orEmpty()
            val hint =
              when (resp.code) {
                401 -> "Token is invalid or expired."
                403 -> "Token lacks repository access or rate limit exceeded."
                404 -> "Repository not found (or private repo without token access)."
                429 -> "GitHub API rate limit exceeded. Wait a moment and retry."
                else -> apiMsg.ifBlank { resp.message }
              }
            return@executeWithRetry RepoConnectionStatus(
              ok = false,
              message = "GET $url -> HTTP ${resp.code}: $hint",
              rateLimitRemaining = rateRemaining,
              rateLimitLimit = rateLimit,
              rateLimitResetEpochSec = rateReset,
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
            rateLimitRemaining = rateRemaining,
            rateLimitLimit = rateLimit,
            rateLimitResetEpochSec = rateReset,
          )
        }
      } catch (e: Exception) {
        RepoConnectionStatus(
          ok = false,
          message = "GET $url -> ${e.message ?: "Network error"}",
        )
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
        val url = buildContentsUrl(config = config, path = path, ref = config.branch.trim())
        val req = apiRequestBuilder(url = url, token = token, forceNetwork = true).build()

        executeWithRetry(req) { resp ->
          val body = resp.body?.string().orEmpty()
          if (resp.code == 404) {
            return@executeWithRetry ContentsFetchResult(
              path = path,
              sha = null,
              rawJson = if (parseAsReleases) "[]\n" else "{}\n",
              releases = emptyList(),
              existedOnGitHub = false,
            )
          }
          if (!resp.isSuccessful) {
            val apiMsg =
              runCatching { JSONObject(body).optString("message") }.getOrNull()?.ifBlank { null }
                ?: resp.message
            throw HttpStatusException(
              resp.code,
              "GET $url -> HTTP ${resp.code}: $apiMsg",
            )
          }
          val json = JSONObject(body)
          val sha = json.optString("sha").ifBlank { null }
          val decoded =
            decodeContentsPayload(
              json = json,
              path = path,
              token = token,
              fallbackEmpty = if (parseAsReleases) "[]\n" else "{}\n",
            )
          val releases =
            if (parseAsReleases) {
              OtaJsonCodec.parseReleases(decoded).getOrElse { parseErr ->
                throw IOException(
                  "Malformed manifest JSON at '$path': ${parseErr.message ?: "Syntax error"}"
                )
              }
            } else {
              emptyList()
            }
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

  suspend fun fetchRemoteFileSha(
    config: GitHubConfig,
    path: String,
    token: String,
  ): String? =
    withContext(Dispatchers.IO) {
      val url = buildContentsUrl(config = config, path = path, ref = config.branch.trim())
      val req = apiRequestBuilder(url = url, token = token, forceNetwork = true).build()
      executeWithRetry(req) { resp ->
        val body = resp.body?.string().orEmpty()
        when {
          resp.code == 404 -> null
          !resp.isSuccessful -> {
            val apiMsg =
              runCatching { JSONObject(body).optString("message") }.getOrNull() ?: resp.message
            throw HttpStatusException(resp.code, apiMsg)
          }
          else -> JSONObject(body).optString("sha").ifBlank { null }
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
    autoResolveSha: Boolean = true,
  ): GitHubCommitResult =
    withContext(Dispatchers.IO) {
      if (token.isBlank()) {
        return@withContext GitHubCommitResult.Failure(
          httpCode = 401,
          message = "Fine-Grained GitHub Personal Access Token is required to commit.",
          hint = "Save a PAT with Repository Contents: Read and write permission in Setup & Connection.",
        )
      }
      if (!config.isValidRepoConfig()) {
        return@withContext GitHubCommitResult.Failure(
          httpCode = 400,
          message = "Invalid GitHub configuration.",
          hint = "Verify Owner, Repository, and Branch.",
        )
      }

      val normalizedPath = path.trim().trimStart('/')
      if (normalizedPath.isEmpty()) {
        return@withContext GitHubCommitResult.Failure(
          httpCode = 400,
          message = "Target repository file path is empty.",
          hint = "Ensure device codename and region code are populated.",
        )
      }
      if (!config.isDirectRepoWriteAllowed(normalizedPath)) {
        return@withContext GitHubCommitResult.Failure(
          httpCode = 400,
          message = "Blocked write to '$normalizedPath': direct file commits are restricted to '${config.dataRoot.trim().trim('/').ifEmpty { "releases" }}/**' (GitHub Actions workflows are prohibited).",
          hint = "All OTA manifests and user download feeds must be written directly under ${config.dataRoot}/** on ${config.branch}.",
        )
      }

      val normalizedJson = normalizeUtf8JsonWithTrailingNewline(jsonContent)
      val safeCommitMessage = ensureSkipCiCommitMessage(commitMessage, normalizedPath)

      val initialSha =
        if (autoResolveSha) {
          try {
            fetchRemoteFileSha(config, normalizedPath, token)
          } catch (hse: HttpStatusException) {
            return@withContext failureFromHttpCode(
              code = hse.code,
              path = normalizedPath,
              apiMsg = hse.message ?: "HTTP ${hse.code}",
              owner = config.owner.trim(),
              repo = config.repo.trim(),
            )
          } catch (_: Exception) {
            sha?.takeIf { it.isNotBlank() }
          }
        } else {
          sha?.takeIf { it.isNotBlank() }
        }

      val firstAttempt =
        executePutContents(
          config = config,
          path = normalizedPath,
          jsonContent = normalizedJson,
          sha = initialSha,
          commitMessage = safeCommitMessage,
          token = token,
        )

      val shouldRetryConflict =
        firstAttempt is GitHubCommitResult.ShaConflict ||
          (firstAttempt is GitHubCommitResult.Failure && firstAttempt.httpCode == 422)

      if (shouldRetryConflict) {
        val refreshedSha =
          runCatching { fetchRemoteFileSha(config, normalizedPath, token) }.getOrNull()
        if (refreshedSha != initialSha || (firstAttempt is GitHubCommitResult.Failure && refreshedSha != null)) {
          return@withContext executePutContents(
            config = config,
            path = normalizedPath,
            jsonContent = normalizedJson,
            sha = refreshedSha,
            commitMessage = safeCommitMessage,
            token = token,
          )
        }
      }

      firstAttempt
    }

  suspend fun deleteContentsFile(
    config: GitHubConfig,
    path: String,
    sha: String?,
    commitMessage: String,
    token: String,
  ): GitHubCommitResult =
    withContext(Dispatchers.IO) {
      val normalizedPath = path.trim().trimStart('/')
      if (token.isBlank()) {
        return@withContext GitHubCommitResult.Failure(
          httpCode = 401,
          message = "GitHub token required to delete remote files.",
          hint = "Add a token in Setup & Logs, or keep the tombstone locally until synced.",
        )
      }
      if (!config.isValidRepoConfig() || normalizedPath.isEmpty()) {
        return@withContext GitHubCommitResult.Failure(400, "Invalid repository or file path.", null)
      }
      if (!config.isDirectRepoWriteAllowed(normalizedPath)) {
        return@withContext GitHubCommitResult.Failure(
          400,
          "Blocked delete outside '${config.dataRoot.trim().trim('/').ifEmpty { "releases" }}/**'.",
          null,
        )
      }
      val resolvedSha =
        sha?.takeIf { it.isNotBlank() }
          ?: runCatching { fetchRemoteFileSha(config, normalizedPath, token) }.getOrNull()
      if (resolvedSha.isNullOrBlank()) {
        evictCacheMatchingPath(normalizedPath)
        return@withContext GitHubCommitResult.Success(normalizedPath, null, null)
      }
      val owner = encodeSegment(config.owner.trim())
      val repo = encodeSegment(config.repo.trim())
      val encodedPath = normalizedPath.split('/').filter { it.isNotEmpty() }.joinToString("/") { encodeSegment(it) }
      val url = "$apiBaseUrl/repos/$owner/$repo/contents/$encodedPath"
      val payload =
        JSONObject().apply {
          put("message", ensureSkipCiCommitMessage(commitMessage, normalizedPath))
          put("sha", resolvedSha)
          put("branch", config.branch.trim())
        }
      val req =
        apiRequestBuilder(url = url, token = token, forceNetwork = true)
          .delete(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
          .build()
      try {
        executeWithRetry(req) { resp ->
          val body = resp.body?.string().orEmpty()
          val json = runCatching { JSONObject(body) }.getOrNull()
          val apiMsg = json?.optString("message")?.ifBlank { null } ?: resp.message
          when {
            resp.isSuccessful || resp.code == 404 -> {
              evictCacheMatchingPath(normalizedPath)
              val commitObj = json?.optJSONObject("commit")
              GitHubCommitResult.Success(
                path = normalizedPath,
                newSha = null,
                commitUrl = commitObj?.optString("html_url")?.ifBlank { null },
              )
            }
            resp.code == 409 -> GitHubCommitResult.ShaConflict(normalizedPath, apiMsg)
            else -> failureFromHttpCode(resp.code, normalizedPath, "DELETE $url -> $apiMsg", owner, repo)
          }
        }
      } catch (e: Exception) {
        GitHubCommitResult.Failure(0, e.message ?: "Delete failed", null)
      }
    }

  private suspend fun executePutContents(
    config: GitHubConfig,
    path: String,
    jsonContent: String,
    sha: String?,
    commitMessage: String,
    token: String,
  ): GitHubCommitResult {
    val owner = encodeSegment(config.owner.trim())
    val repo = encodeSegment(config.repo.trim())
    val encodedPath = path.split('/').filter { it.isNotEmpty() }.joinToString("/") { encodeSegment(it) }
    val url = "$apiBaseUrl/repos/$owner/$repo/contents/$encodedPath"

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
      apiRequestBuilder(url = url, token = token, forceNetwork = true)
        .put(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        .build()

    return try {
      executeWithRetry(req) { resp ->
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
              message = "PUT $url -> HTTP 409 conflict on $path ($apiMsg). Remote file changed concurrently.",
            )
          }
          else -> failureFromHttpCode(resp.code, path, "PUT $url -> $apiMsg", owner, repo)
        }
      }
    } catch (e: Exception) {
      GitHubCommitResult.Failure(
        0,
        "PUT $url -> ${e.message ?: "Network error"}",
        "Check internet connectivity and retry.",
      )
    }
  }

  private fun failureFromHttpCode(
    code: Int,
    path: String,
    apiMsg: String,
    owner: String,
    repo: String,
  ): GitHubCommitResult.Failure {
    val hint =
      when (code) {
        401 -> "Check that your GitHub PAT is valid and not expired."
        403 ->
          "Token lacks 'Contents: Read and write' permission on $owner/$repo, or branch is protected."
        404 ->
          "Repository/branch not found, or Fine-Grained PAT does not grant Contents access to this repo."
        422 ->
          "GitHub rejected update payload for $path ($apiMsg). Retry or Refresh SHA."
        429 -> "GitHub API rate limit exceeded. Wait a moment and retry."
        else -> null
      }
    return GitHubCommitResult.Failure(code, apiMsg, hint)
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
          "$apiBaseUrl/repos/$owner/$repo/commits?sha=$branch&per_page=15$pathQuery"

        val req = apiRequestBuilder(url = url, token = token, forceNetwork = true).build()

        executeWithRetry(req) { resp ->
          val body = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            val apiMsg =
              runCatching { JSONObject(body).optString("message") }.getOrNull()?.ifBlank { null }
                ?: resp.message
            throw IOException("GET $url -> HTTP ${resp.code}: $apiMsg")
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
        val url = buildContentsUrl(config = config, path = path, ref = commitSha.trim())
        val req = apiRequestBuilder(url = url, token = token, forceNetwork = true).build()

        executeWithRetry(req) { resp ->
          val body = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            val apiMsg =
              runCatching { JSONObject(body).optString("message") }.getOrNull()?.ifBlank { null }
                ?: resp.message
            throw IOException("GET $url -> HTTP ${resp.code}: $apiMsg")
          }
          val json = JSONObject(body)
          val decoded =
            decodeContentsPayload(
              json = json,
              path = path,
              token = token,
              fallbackEmpty = "[]\n",
            )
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

  private suspend fun decodeContentsPayload(
    json: JSONObject,
    path: String,
    token: String,
    fallbackEmpty: String,
  ): String {
    val encoding = json.optString("encoding")
    val contentBase64 = json.optString("content").replace("\n", "").replace("\r", "")
    if (encoding.equals("base64", ignoreCase = true) && contentBase64.isNotEmpty()) {
      return String(Base64.decode(contentBase64, Base64.DEFAULT), Charsets.UTF_8)
    }
    val downloadUrl = json.optString("download_url")
    if (downloadUrl.isNotBlank()) {
      val sep = if ('?' in downloadUrl) "&" else "?"
      return fetchTextWithRetry(
        url = "$downloadUrl${sep}_cb=${System.nanoTime()}",
        cacheBust = true,
        notFoundMessage = "No OTA update manifest found (HTTP 404) at '$path'.",
        errorPrefix = "Downloading manifest ($path)",
        authToken = token,
      )
    }
    return fallbackEmpty
  }

  private suspend fun fetchContentsJsonWithToken(
    config: GitHubConfig,
    path: String,
    token: String,
    notFoundMessage: String,
    cacheKey: String = buildRawFileUrl(config, path),
    cacheBust: Boolean = true,
    stepLabel: String = "GITHUB_API",
    bodyValidator: ((String) -> Unit)? = null,
  ): String {
    val cached = rawEtagCache[cacheKey]
    val url = buildContentsUrl(config = config, path = path, ref = config.branch.trim())
    val reqBuilder = apiRequestBuilder(url = url, token = token, forceNetwork = cacheBust)
    if (!cacheBust && cached != null) {
      cached.etag?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("If-None-Match", it) }
      cached.lastModified?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("If-Modified-Since", it) }
    }
    val request = reqBuilder.build()
    val reqCacheHdr = formatRequestCacheHeaders(request)
    val authMasked = SecretMasker.describeAuthHeader(token, "Read-Only Token")
    val startedAt = System.currentTimeMillis()
    var lastRespCode: Int? = null
    var lastRespCacheHdr = ""
    var lastRateLimit = ""
    return try {
      executeWithRetry(request) { resp ->
        lastRespCode = resp.code
        lastRespCacheHdr = formatResponseCacheHeaders(resp)
        lastRateLimit = formatRateLimitHeaders(resp)
        val elapsedMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
        if (resp.code == 304 && cached != null) {
          staleFallbackKeys.remove(cacheKey)
          diagnosticLogger?.record(
            step = stepLabel,
            method = "GET",
            url = url,
            authModeMasked = authMasked,
            requestCacheHeaders = reqCacheHdr,
            responseCode = 304,
            responseCacheHeaders = lastRespCacheHdr,
            rateLimitInfo = lastRateLimit,
            durationMs = elapsedMs,
            schemaValid = true,
            snippet = "304 Not Modified — reusing verified cached payload (${cached.body.length} chars)",
            severity = DiagnosticSeverity.OK,
            fromEtagCache304 = true,
          )
          return@executeWithRetry cached.body
        }
        val body = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
          val apiMsg =
            runCatching { JSONObject(body).optString("message") }.getOrNull()?.ifBlank { null }
              ?: resp.message
          val errMsg = if (resp.code == 404) notFoundMessage else apiMsg
          diagnosticLogger?.record(
            step = stepLabel,
            method = "GET",
            url = url,
            authModeMasked = authMasked,
            requestCacheHeaders = reqCacheHdr,
            responseCode = resp.code,
            responseCacheHeaders = lastRespCacheHdr,
            rateLimitInfo = lastRateLimit,
            durationMs = elapsedMs,
            schemaValid = false,
            snippet = body,
            failureReason = errMsg,
            severity = if (resp.code == 404) DiagnosticSeverity.WARN else DiagnosticSeverity.ERROR,
          )
          throw HttpStatusException(resp.code, errMsg)
        }
        val json = JSONObject(body)
        val decoded =
          decodeContentsPayload(
            json = json,
            path = path,
            token = token,
            fallbackEmpty = "",
          )
        if (decoded.isBlank()) {
          throw IOException("Empty contents payload returned for '$path'.")
        }
        try {
          bodyValidator?.invoke(decoded)
        } catch (schemaErr: IOException) {
          diagnosticLogger?.record(
            step = stepLabel,
            method = "GET",
            url = url,
            authModeMasked = authMasked,
            requestCacheHeaders = reqCacheHdr,
            responseCode = resp.code,
            responseCacheHeaders = lastRespCacheHdr,
            rateLimitInfo = lastRateLimit,
            durationMs = elapsedMs,
            schemaValid = false,
            snippet = decoded,
            failureReason = schemaErr.message ?: "Schema validation failed",
            severity = DiagnosticSeverity.ERROR,
          )
          throw schemaErr
        }
        putCachedPayload(
          CachedHttpPayload(
            cacheKey = cacheKey,
            etag = resp.header("ETag")?.trim()?.ifBlank { null } ?: cached?.etag,
            lastModified = resp.header("Last-Modified")?.trim()?.ifBlank { null } ?: cached?.lastModified,
            body = decoded,
            savedAtMillis = System.currentTimeMillis(),
          )
        )
        staleFallbackKeys.remove(cacheKey)
        diagnosticLogger?.record(
          step = stepLabel,
          method = "GET",
          url = url,
          authModeMasked = authMasked,
          requestCacheHeaders = reqCacheHdr,
          responseCode = resp.code,
          responseCacheHeaders = lastRespCacheHdr,
          rateLimitInfo = lastRateLimit,
          durationMs = elapsedMs,
          schemaValid = true,
          snippet = decoded,
          severity = DiagnosticSeverity.OK,
        )
        decoded
      }
    } catch (e: IOException) {
      val elapsedMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
      if (cached != null && isTransientOrCorruptFallbackEligible(e)) {
        staleFallbackKeys.add(cacheKey)
        diagnosticLogger?.record(
          step = "$stepLabel • STALE_FALLBACK",
          method = "GET",
          url = url,
          authModeMasked = authMasked,
          requestCacheHeaders = reqCacheHdr,
          responseCode = (e as? HttpStatusException)?.code ?: lastRespCode,
          responseCacheHeaders = lastRespCacheHdr,
          rateLimitInfo = lastRateLimit,
          durationMs = elapsedMs,
          schemaValid = true,
          snippet = "Served stale verified snapshot (${cached.body.length} chars)",
          failureReason = e.message ?: "Transient error — fell back to cache",
          severity = DiagnosticSeverity.WARN,
          usedStaleCache = true,
        )
        cached.body
      } else {
        if (lastRespCode == null) {
          diagnosticLogger?.record(
            step = stepLabel,
            method = "GET",
            url = url,
            authModeMasked = authMasked,
            requestCacheHeaders = reqCacheHdr,
            responseCode = (e as? HttpStatusException)?.code,
            responseCacheHeaders = lastRespCacheHdr,
            rateLimitInfo = lastRateLimit,
            durationMs = elapsedMs,
            failureReason = e.message ?: "Network error",
            severity = DiagnosticSeverity.ERROR,
          )
        }
        throw e
      }
    }
  }

  private suspend fun fetchRawTextWithEtagCache(
    cacheKey: String,
    url: String,
    cacheBust: Boolean,
    notFoundMessage: String,
    errorPrefix: String,
    stepLabel: String = "RAW_CDN",
    bodyValidator: ((String) -> Unit)? = null,
  ): String {
    val cached = rawEtagCache[cacheKey]
    val requestBuilder =
      Request.Builder()
        .url(url)
        .header("Accept", "application/json")
        .header("User-Agent", "OTA-Forge-Android/1.0")
    if (cacheBust) {
      requestBuilder
        .cacheControl(CacheControl.FORCE_NETWORK)
        .header("Cache-Control", "no-cache, no-store, max-age=0")
        .header("Pragma", "no-cache")
    } else if (cached != null) {
      cached.etag?.takeIf { it.isNotBlank() }?.let {
        requestBuilder.header("If-None-Match", it)
      }
      cached.lastModified?.takeIf { it.isNotBlank() }?.let {
        requestBuilder.header("If-Modified-Since", it)
      }
    }

    val request = requestBuilder.build()
    val reqCacheHdr = formatRequestCacheHeaders(request)
    val startedAt = System.currentTimeMillis()
    var lastRespCode: Int? = null
    var lastRespCacheHdr = ""
    var lastRateLimit = ""

    return try {
      executeWithRetry(request) { response ->
        lastRespCode = response.code
        lastRespCacheHdr = formatResponseCacheHeaders(response)
        lastRateLimit = formatRateLimitHeaders(response)
        val elapsedMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
        if (response.code == 304 && cached != null) {
          staleFallbackKeys.remove(cacheKey)
          diagnosticLogger?.record(
            step = stepLabel,
            method = "GET",
            url = url,
            authModeMasked = "NONE (public raw CDN)",
            requestCacheHeaders = reqCacheHdr,
            responseCode = 304,
            responseCacheHeaders = lastRespCacheHdr,
            rateLimitInfo = lastRateLimit,
            durationMs = elapsedMs,
            schemaValid = true,
            snippet = "304 Not Modified — reusing cached payload (${cached.body.length} chars)",
            severity = DiagnosticSeverity.OK,
            fromEtagCache304 = true,
          )
          return@executeWithRetry cached.body
        }
        val body = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          val errMsg =
            if (response.code == 404) notFoundMessage
            else "$errorPrefix failed (HTTP ${response.code}): ${response.message}"
          diagnosticLogger?.record(
            step = stepLabel,
            method = "GET",
            url = url,
            authModeMasked = "NONE (public raw CDN)",
            requestCacheHeaders = reqCacheHdr,
            responseCode = response.code,
            responseCacheHeaders = lastRespCacheHdr,
            rateLimitInfo = lastRateLimit,
            durationMs = elapsedMs,
            schemaValid = false,
            snippet = body,
            failureReason = errMsg,
            severity = if (response.code == 404) DiagnosticSeverity.WARN else DiagnosticSeverity.ERROR,
          )
          throw HttpStatusException(response.code, errMsg)
        }
        if (body.isBlank()) {
          throw IOException("$errorPrefix returned an empty response body.")
        }
        try {
          bodyValidator?.invoke(body)
        } catch (schemaErr: IOException) {
          diagnosticLogger?.record(
            step = stepLabel,
            method = "GET",
            url = url,
            authModeMasked = "NONE (public raw CDN)",
            requestCacheHeaders = reqCacheHdr,
            responseCode = response.code,
            responseCacheHeaders = lastRespCacheHdr,
            rateLimitInfo = lastRateLimit,
            durationMs = elapsedMs,
            schemaValid = false,
            snippet = body,
            failureReason = schemaErr.message ?: "Schema validation failed",
            severity = DiagnosticSeverity.ERROR,
          )
          throw schemaErr
        }
        val newEtag = response.header("ETag")?.trim()?.ifBlank { null }
        val newLastModified = response.header("Last-Modified")?.trim()?.ifBlank { null }
        putCachedPayload(
          CachedHttpPayload(
            cacheKey = cacheKey,
            etag = newEtag ?: cached?.etag,
            lastModified = newLastModified ?: cached?.lastModified,
            body = body,
            savedAtMillis = System.currentTimeMillis(),
          )
        )
        staleFallbackKeys.remove(cacheKey)
        diagnosticLogger?.record(
          step = stepLabel,
          method = "GET",
          url = url,
          authModeMasked = "NONE (public raw CDN)",
          requestCacheHeaders = reqCacheHdr,
          responseCode = response.code,
          responseCacheHeaders = lastRespCacheHdr,
          rateLimitInfo = lastRateLimit,
          durationMs = elapsedMs,
          schemaValid = true,
          snippet = body,
          severity = DiagnosticSeverity.OK,
        )
        body
      }
    } catch (e: IOException) {
      val elapsedMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
      if (cached != null && isTransientOrCorruptFallbackEligible(e)) {
        staleFallbackKeys.add(cacheKey)
        diagnosticLogger?.record(
          step = "$stepLabel • STALE_FALLBACK",
          method = "GET",
          url = url,
          authModeMasked = "NONE (public raw CDN)",
          requestCacheHeaders = reqCacheHdr,
          responseCode = (e as? HttpStatusException)?.code ?: lastRespCode,
          responseCacheHeaders = lastRespCacheHdr,
          rateLimitInfo = lastRateLimit,
          durationMs = elapsedMs,
          schemaValid = true,
          snippet = "Served stale verified snapshot (${cached.body.length} chars)",
          failureReason = e.message ?: "Transient error — fell back to cache",
          severity = DiagnosticSeverity.WARN,
          usedStaleCache = true,
        )
        cached.body
      } else {
        if (lastRespCode == null) {
          diagnosticLogger?.record(
            step = stepLabel,
            method = "GET",
            url = url,
            authModeMasked = "NONE (public raw CDN)",
            requestCacheHeaders = reqCacheHdr,
            responseCode = (e as? HttpStatusException)?.code,
            responseCacheHeaders = lastRespCacheHdr,
            rateLimitInfo = lastRateLimit,
            durationMs = elapsedMs,
            failureReason = e.message ?: "Network error",
            severity = DiagnosticSeverity.ERROR,
          )
        }
        throw e
      }
    }
  }

  private fun formatRequestCacheHeaders(request: Request): String =
    buildList {
      request.header("Cache-Control")?.takeIf { it.isNotBlank() }?.let { add("Cache-Control: $it") }
      request.header("If-None-Match")?.takeIf { it.isNotBlank() }?.let { add("If-None-Match: $it") }
      request.header("If-Modified-Since")?.takeIf { it.isNotBlank() }?.let { add("If-Modified-Since: $it") }
    }.joinToString(" | ")

  private fun formatResponseCacheHeaders(response: Response): String =
    buildList {
      response.header("ETag")?.takeIf { it.isNotBlank() }?.let { add("ETag: $it") }
      response.header("Last-Modified")?.takeIf { it.isNotBlank() }?.let { add("Last-Modified: $it") }
      response.header("Cache-Control")?.takeIf { it.isNotBlank() }?.let { add("Cache-Control: $it") }
      response.header("X-Cache")?.takeIf { it.isNotBlank() }?.let { add("X-Cache: $it") }
      response.header("Age")?.takeIf { it.isNotBlank() }?.let { add("Age: ${it}s") }
    }.joinToString(" | ")

  private fun formatRateLimitHeaders(response: Response): String =
    buildList {
      val rem = response.header("X-RateLimit-Remaining")?.trim()?.ifBlank { null }
      val lim = response.header("X-RateLimit-Limit")?.trim()?.ifBlank { null }
      val reset = response.header("X-RateLimit-Reset")?.trim()?.ifBlank { null }
      val retryAfter = response.header("Retry-After")?.trim()?.ifBlank { null }
      if (rem != null) add("remaining=$rem")
      if (lim != null) add("limit=$lim")
      if (reset != null) add("reset=$reset")
      if (retryAfter != null) add("retryAfter=${retryAfter}s")
    }.joinToString(" | ")

  private fun isTransientOrCorruptFallbackEligible(error: IOException): Boolean {
    if (error is HttpStatusException) {
      return error.code in TRANSIENT_HTTP_CODES || error.code == 408 || error.code in 500..599
    }
    return true
  }

  suspend fun scanReleaseTree(
    config: GitHubConfig,
    token: String,
    registeredDevices: List<DeviceRegistryEntry>,
  ): Result<RepoTreeScanResult> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(config.isValidRepoConfig()) {
          "GitHub Owner, Repository, and Branch are required."
        }
        val owner = encodeSegment(config.owner.trim())
        val repo = encodeSegment(config.repo.trim())
        val branch = encodeSegment(config.branch.trim().ifEmpty { "main" })
        val url = "$apiBaseUrl/repos/$owner/$repo/git/trees/$branch?recursive=1"
        val req = apiRequestBuilder(url = url, token = token, forceNetwork = true).build()

        executeWithRetry(req) { resp ->
          val body = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            val apiMsg =
              runCatching { JSONObject(body).optString("message") }.getOrNull()?.ifBlank { null }
                ?: resp.message
            throw IOException("GET $url -> HTTP ${resp.code}: $apiMsg")
          }
          val rootJson = JSONObject(body)
          val treeArr = rootJson.optJSONArray("tree") ?: JSONArray()
          val cleanRoot = config.dataRoot.trim().trim('/')
          val prefix = if (cleanRoot.isEmpty()) "" else "$cleanRoot/"
          val regPath = config.registryPath()

          val deviceRegions = linkedMapOf<String, MutableList<String>>()
          val orphanManifests = mutableListOf<String>()
          var totalManifestFiles = 0
          val registeredSet = registeredDevices.map { it.codename.trim().lowercase(Locale.US) }.toSet()

          for (i in 0 until treeArr.length()) {
            val item = treeArr.optJSONObject(i) ?: continue
            if (item.optString("type") != "blob") continue
            val path = item.optString("path").trim()
            if (prefix.isNotEmpty() && !path.startsWith(prefix)) continue
            if (path.equals(regPath, ignoreCase = true)) continue
            if (!path.endsWith(".json", ignoreCase = true)) continue

            val rel = if (prefix.isEmpty()) path else path.removePrefix(prefix)
            val segments = rel.split('/').filter { it.isNotEmpty() }
            if (segments.size == 3 && segments[0].equals("downloads", ignoreCase = true)) {
              // Paired user download feed (releases/downloads/{device}/{region}.json): valid dual representation, not an orphan device folder.
              continue
            }
            totalManifestFiles++
            if (segments.size == 2) {
              val dev = segments[0].trim().lowercase(Locale.US)
              val reg = segments[1].removeSuffix(".json").trim().lowercase(Locale.US)
              if (dev.isNotEmpty() && reg.isNotEmpty()) {
                val list = deviceRegions.getOrPut(dev) { mutableListOf() }
                if (reg !in list) list += reg
                if (dev !in registeredSet) {
                  orphanManifests += path
                }
              } else {
                orphanManifests += path
              }
            } else {
              orphanManifests += path
            }
          }

          val discoveredDevices = deviceRegions.keys.sorted()
          val unlistedDevices = discoveredDevices.filter { it !in registeredSet }
          RepoTreeScanResult(
            scannedBranch = config.branch.trim().ifEmpty { "main" },
            totalManifestFiles = totalManifestFiles,
            discoveredDevices = discoveredDevices,
            deviceRegionsMap = deviceRegions.mapValues { it.value.sorted() },
            unlistedDevices = unlistedDevices,
            orphanManifests = orphanManifests.sorted(),
            registryDevicesCount = registeredSet.size,
          )
        }
      }
    }

  suspend fun commitFilesAtomically(
    config: GitHubConfig,
    writes: List<AtomicFileWrite>,
    commitMessage: String,
    token: String,
  ): Result<GitHubCommitBatchResult> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(token.isNotBlank()) {
          "Fine-Grained GitHub PAT with Contents: Read and write is required."
        }
        require(config.isValidRepoConfig()) {
          "GitHub Owner, Repository, and Branch are required."
        }
        require(writes.isNotEmpty()) { "No files supplied for atomic commit." }
        for (write in writes) {
          val normalized = write.path.trim().trimStart('/')
          require(config.isDirectRepoWriteAllowed(normalized)) {
            "Blocked atomic write to '$normalized': direct file commits are restricted to '${config.dataRoot.trim().trim('/').ifEmpty { "releases" }}/**' (GitHub Actions workflows are prohibited)."
          }
        }

        val owner = encodeSegment(config.owner.trim())
        val repo = encodeSegment(config.repo.trim())
        val branchClean = config.branch.trim().ifEmpty { "main" }
        val encodedBranch = encodePathSegments(branchClean)
        val safeMessage = ensureSkipCiCommitMessage(commitMessage, "atomic-ota-sync")

        var lastError: Exception? = null
        for (attempt in 1..2) {
          try {
            // 1. Resolve branch head commit SHA
            val refUrl = "$apiBaseUrl/repos/$owner/$repo/git/ref/heads/$encodedBranch"
            val baseCommitSha =
              executeWithRetry(apiRequestBuilder(refUrl, token, forceNetwork = true).build()) { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                  throw HttpStatusException(resp.code, "GET ref -> HTTP ${resp.code}: ${extractApiMsg(body, resp.message)}")
                }
                JSONObject(body).getJSONObject("object").getString("sha")
              }

            // 2. Resolve base tree SHA
            val commitUrl = "$apiBaseUrl/repos/$owner/$repo/git/commits/$baseCommitSha"
            val baseTreeSha =
              executeWithRetry(apiRequestBuilder(commitUrl, token, forceNetwork = true).build()) { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                  throw HttpStatusException(resp.code, "GET commit -> HTTP ${resp.code}: ${extractApiMsg(body, resp.message)}")
                }
                JSONObject(body).getJSONObject("tree").getString("sha")
              }

            // 3. Create UTF-8 blobs for each target file
            val treeArray = JSONArray()
            val blobShasByPath = mutableMapOf<String, String>()
            for (write in writes) {
              val cleanPath = write.path.trim().trimStart('/')
              val normalizedText = normalizeUtf8JsonWithTrailingNewline(write.utf8Content)
              val blobPayload =
                JSONObject().apply {
                  put("content", normalizedText)
                  put("encoding", "utf-8")
                }
              val blobUrl = "$apiBaseUrl/repos/$owner/$repo/git/blobs"
              val blobReq =
                apiRequestBuilder(blobUrl, token, forceNetwork = true)
                  .post(blobPayload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                  .build()
              val blobSha =
                executeWithRetry(blobReq) { resp ->
                  val body = resp.body?.string().orEmpty()
                  if (!resp.isSuccessful) {
                    throw HttpStatusException(resp.code, "POST blob ($cleanPath) -> HTTP ${resp.code}: ${extractApiMsg(body, resp.message)}")
                  }
                  JSONObject(body).getString("sha")
                }
              blobShasByPath[cleanPath] = blobSha

              treeArray.put(
                JSONObject().apply {
                  put("path", cleanPath)
                  put("mode", "100644")
                  put("type", "blob")
                  put("sha", blobSha)
                }
              )
            }

            // 4. Create combined Git tree
            val treePayload =
              JSONObject().apply {
                put("base_tree", baseTreeSha)
                put("tree", treeArray)
              }
            val treeUrl = "$apiBaseUrl/repos/$owner/$repo/git/trees"
            val treeReq =
              apiRequestBuilder(treeUrl, token, forceNetwork = true)
                .post(treePayload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            val newTreeSha =
              executeWithRetry(treeReq) { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                  throw HttpStatusException(resp.code, "POST tree -> HTTP ${resp.code}: ${extractApiMsg(body, resp.message)}")
                }
                JSONObject(body).getString("sha")
              }

            // 5. Create atomic commit object
            val commitPayload =
              JSONObject().apply {
                put("message", safeMessage)
                put("tree", newTreeSha)
                put("parents", JSONArray().put(baseCommitSha))
              }
            val createCommitUrl = "$apiBaseUrl/repos/$owner/$repo/git/commits"
            val createCommitReq =
              apiRequestBuilder(createCommitUrl, token, forceNetwork = true)
                .post(commitPayload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            val (newCommitSha, newCommitHtmlUrl) =
              executeWithRetry(createCommitReq) { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                  throw HttpStatusException(resp.code, "POST commit -> HTTP ${resp.code}: ${extractApiMsg(body, resp.message)}")
                }
                val j = JSONObject(body)
                j.getString("sha") to j.optString("html_url")
              }

            // 6. Fast-forward branch ref
            val patchRefUrl = "$apiBaseUrl/repos/$owner/$repo/git/refs/heads/$encodedBranch"
            val patchPayload =
              JSONObject().apply {
                put("sha", newCommitSha)
                put("force", false)
              }
            val patchReq =
              apiRequestBuilder(patchRefUrl, token, forceNetwork = true)
                .patch(patchPayload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            val patchCode =
              executeWithRetry(patchReq) { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                  200
                } else if ((resp.code == 409 || resp.code == 422) && attempt == 1) {
                  resp.code
                } else {
                  throw HttpStatusException(resp.code, "PATCH ref -> HTTP ${resp.code}: ${extractApiMsg(body, resp.message)}")
                }
              }

            if (patchCode == 200) {
              return@runCatching GitHubCommitBatchResult(
                commitSha = newCommitSha,
                commitUrl = newCommitHtmlUrl.ifBlank {
                  "https://github.com/${config.owner.trim()}/${config.repo.trim()}/commit/$newCommitSha"
                },
                filesCommitted = writes.size,
                usedAtomicTreeApi = true,
                message = "Committed ${writes.size} file(s) atomically (${newCommitSha.take(7)}).",
                fileBlobShas = blobShasByPath.toMap(),
              )
            }
          } catch (e: Exception) {
            lastError = e
            if (attempt >= 2) throw e
          }
        }
        throw lastError ?: IOException("Atomic Git Data API commit failed.")
      }
    }

  suspend fun probeRemoteDigest(
    url: String,
    onProgress: (Long, Long?) -> Unit = { _, _ -> },
  ): Result<RemoteDigestProbeResult> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(Formatters.isValidHttpUrl(url)) { "URL must start with https:// or http://" }
        coroutineContext.ensureActive()

        // 1. Lightweight HEAD for Content-Length
        val headReq =
          Request.Builder()
            .url(url.trim())
            .head()
            .header("User-Agent", "OTA-Forge-Android/1.0")
            .build()
        val headLength =
          runCatching {
            okHttpClient.newCall(headReq).execute().use { resp ->
              if (resp.isSuccessful) {
                resp.header("Content-Length")?.trim()?.toLongOrNull()?.takeIf { it > 0L }
              } else {
                null
              }
            }
          }.getOrNull()

        coroutineContext.ensureActive()

        // 2. Check lightweight .sha256 sidecar first
        val sidecarUrl = "${url.trim()}.sha256"
        val sidecarReq =
          Request.Builder()
            .url(sidecarUrl)
            .header("User-Agent", "OTA-Forge-Android/1.0")
            .build()
        val sidecarSha =
          runCatching {
            okHttpClient.newCall(sidecarReq).execute().use { resp ->
              if (resp.isSuccessful) {
                val text = resp.body?.string().orEmpty()
                Regex("\\b([0-9a-fA-F]{64})\\b").find(text)?.groupValues?.getOrNull(1)?.lowercase(Locale.US)
              } else {
                null
              }
            }
          }.getOrNull()

        if (sidecarSha != null && Formatters.isValidSha256(sidecarSha)) {
          val resolvedLength = headLength ?: 0L
          onProgress(resolvedLength, resolvedLength.takeIf { it > 0L })
          return@runCatching RemoteDigestProbeResult(
            sizeBytes = resolvedLength,
            sha256 = sidecarSha,
            usedSidecar = true,
          )
        }

        // 3. Fallback: stream artifact with cooperative cancellation & progress
        val probeClient =
          okHttpClient
            .newBuilder()
            .readTimeout(10, TimeUnit.MINUTES)
            .build()
        val getReq =
          Request.Builder()
            .url(url.trim())
            .header("User-Agent", "OTA-Forge-Android/1.0")
            .build()
        probeClient.newCall(getReq).execute().use { response ->
          if (!response.isSuccessful) {
            throw IOException("HTTP ${response.code}: ${response.message}")
          }
          val body = response.body ?: throw IOException("Empty response body from URL")
          val totalKnown =
            body.contentLength().takeIf { it > 0L } ?: headLength
          val digest = MessageDigest.getInstance("SHA-256")
          val buffer = ByteArray(65536)
          var totalBytes = 0L
          var lastReportMs = 0L
          onProgress(0L, totalKnown)

          body.byteStream().use { input ->
            while (true) {
              coroutineContext.ensureActive()
              val read = input.read(buffer)
              if (read <= 0) break
              digest.update(buffer, 0, read)
              totalBytes += read
              val now = System.currentTimeMillis()
              if (now - lastReportMs >= 200L) {
                lastReportMs = now
                onProgress(totalBytes, totalKnown)
              }
            }
          }
          onProgress(totalBytes, totalKnown ?: totalBytes)
          val shaHex = digest.digest().joinToString("") { "%02x".format(it) }
          RemoteDigestProbeResult(
            sizeBytes = totalBytes,
            sha256 = shaHex,
            usedSidecar = false,
          )
        }
      }
    }

  suspend fun listGitHubReleases(
    config: GitHubConfig,
    token: String,
  ): Result<List<GitHubReleaseSummary>> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(config.isValidRepoConfig()) { "GitHub Owner, Repository, and Branch are required." }
        val owner = encodeSegment(config.owner.trim())
        val repo = encodeSegment(config.repo.trim())
        val url = "$apiBaseUrl/repos/$owner/$repo/releases?per_page=20"
        val req = apiRequestBuilder(url = url, token = token, forceNetwork = true).build()
        executeWithRetry(req) { resp ->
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

        val owner = encodeSegment(config.owner.trim())
        val repo = encodeSegment(config.repo.trim())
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
          apiRequestBuilder(url = url, token = token, forceNetwork = true)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        executeWithRetry(req) { resp ->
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
        val targetUrl = "$baseUpload?name=${encodeSegment(fileName.trim())}"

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
            .header("User-Agent", "OTA-Forge-Android/1.0")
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
        val owner = encodeSegment(config.owner.trim())
        val repo = encodeSegment(config.repo.trim())
        val url = "$apiBaseUrl/repos/$owner/$repo/releases/tags/latest-apk"
        val req = apiRequestBuilder(url = url, token = token, forceNetwork = true).build()
        executeWithRetry(req) { resp ->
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
            Regex("v?(\\d+(?:\\.\\d+)+)").find("${summary.name} ${summary.body}")?.groupValues?.getOrNull(1)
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
                "Latest CI build '${apkAsset.name}' published ${summary.publishedAt.ifBlank { "recently" }}. Installed app: v$currentVersionName ($currentVersionCode)."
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
            .header("User-Agent", "OTA-Forge-Android/1.0")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        telemetryClient.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) {
            throw IOException("Telemetry webhook returned HTTP ${resp.code}")
          }
        }
      }
    }

  private fun parseReleaseSummary(obj: JSONObject): GitHubReleaseSummary {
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

  private fun extractApiMsg(body: String, fallback: String): String =
    runCatching { JSONObject(body).optString("message") }.getOrNull()?.ifBlank { null } ?: fallback

  private fun compareVersionStrings(left: String, right: String): Int {
    val lParts = Regex("\\d+").findAll(left).map { it.value.toInt() }.toList()
    val rParts = Regex("\\d+").findAll(right).map { it.value.toInt() }.toList()
    if (lParts.isEmpty() || rParts.isEmpty()) return left.compareTo(right, ignoreCase = true)
    val maxLen = maxOf(lParts.size, rParts.size)
    for (i in 0 until maxLen) {
      val lv = lParts.getOrElse(i) { 0 }
      val rv = rParts.getOrElse(i) { 0 }
      if (lv != rv) return lv.compareTo(rv)
    }
    return 0
  }

  private suspend fun fetchTextWithRetry(
    url: String,
    cacheBust: Boolean,
    notFoundMessage: String,
    errorPrefix: String,
    authToken: String = "",
  ): String {
    val requestBuilder =
      Request.Builder()
        .url(url)
        .header("Accept", "application/json")
        .header("User-Agent", "OTA-Forge-Android/1.0")
    if (authToken.isNotBlank()) {
      requestBuilder.header("Authorization", "Bearer ${authToken.trim()}")
    }
    if (cacheBust) {
      requestBuilder
        .cacheControl(CacheControl.FORCE_NETWORK)
        .header("Cache-Control", "no-cache, no-store, max-age=0")
        .header("Pragma", "no-cache")
    }
    return executeWithRetry(requestBuilder.build()) { response ->
      val body = response.body?.string().orEmpty()
      if (!response.isSuccessful) {
        if (response.code == 404) {
          throw HttpStatusException(404, notFoundMessage)
        }
        throw HttpStatusException(
          response.code,
          "$errorPrefix failed (HTTP ${response.code}): ${response.message}",
        )
      }
      body
    }
  }

  private suspend fun <T> executeWithRetry(
    request: Request,
    maxAttempts: Int = com.example.data.model.OtaV5RuntimeConfig.FROZEN_DEFAULT.maxRetryAttempts + 1,
    block: suspend (Response) -> T,
  ): T {
    var lastException: Exception? = null
    for (attempt in 1..maxAttempts) {
      var retryDelayMs = 400L * attempt
      try {
        okHttpClient.newCall(request).execute().use { response ->
          if (response.code in TRANSIENT_HTTP_CODES && attempt < maxAttempts) {
            val retryAfterSec = response.header("Retry-After")?.trim()?.toLongOrNull()
            if (retryAfterSec != null && retryAfterSec in 1L..3L) {
              retryDelayMs = retryAfterSec * 1000L
            }
            lastException =
              HttpStatusException(response.code, "Transient HTTP ${response.code}: ${response.message}")
          } else {
            return block(response)
          }
        }
      } catch (e: IOException) {
        if (e is HttpStatusException && e.code !in TRANSIENT_HTTP_CODES) {
          throw e
        }
        lastException = e
        if (attempt >= maxAttempts) throw e
      }
      delay(retryDelayMs)
    }
    throw lastException ?: IOException("Network request failed after $maxAttempts attempts")
  }

  private fun apiRequestBuilder(
    url: String,
    token: String,
    forceNetwork: Boolean,
  ): Request.Builder =
    Request.Builder()
      .url(url)
      .header("Accept", "application/vnd.github+json")
      .header("X-GitHub-Api-Version", "2022-11-28")
      .header("User-Agent", "OTA-Forge-Android/1.0")
      .apply {
        if (forceNetwork) {
          cacheControl(CacheControl.FORCE_NETWORK)
          header("Cache-Control", "no-cache, no-store, max-age=0")
        }
        if (token.isNotBlank()) {
          header("Authorization", "Bearer ${token.trim()}")
        }
      }

  private fun buildContentsUrl(
    config: GitHubConfig,
    path: String,
    ref: String,
  ): String {
    val owner = encodeSegment(config.owner.trim())
    val repo = encodeSegment(config.repo.trim())
    val encodedPath = encodePathSegments(path)
    val encodedRef = encodeSegment(ref.trim())
    return "$apiBaseUrl/repos/$owner/$repo/contents/$encodedPath?ref=$encodedRef"
  }

  internal fun buildRawFileUrl(config: GitHubConfig, path: String): String {
    val owner = encodeSegment(config.owner.trim())
    val repo = encodeSegment(config.repo.trim())
    val branch = encodePathSegments(config.branch.trim().ifEmpty { "main" })
    val cleanPath = encodePathSegments(path.trimStart('/'))
    return "$rawBaseUrl/$owner/$repo/$branch/$cleanPath"
  }

  private class HttpStatusException(val code: Int, message: String) : IOException(message)

  companion object {
    const val DEFAULT_API_BASE_URL = "https://api.github.com"
    const val DEFAULT_RAW_BASE_URL = "https://raw.githubusercontent.com"
    private val TRANSIENT_HTTP_CODES = setOf(429, 500, 502, 503, 504)

    internal fun encodeSegment(segment: String): String =
      URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

    internal fun encodePathSegments(path: String): String =
      path.split('/').filter { it.isNotEmpty() }.joinToString("/") { encodeSegment(it) }

    fun normalizeUtf8JsonWithTrailingNewline(rawJson: String): String =
      rawJson.trimStart('\uFEFF').trimEnd() + "\n"

    fun ensureSkipCiCommitMessage(message: String, path: String): String {
      val clean = message.trim().ifEmpty { "Update $path" }
      return if (
        clean.contains("[skip ci]", ignoreCase = true) ||
          clean.contains("[ci skip]", ignoreCase = true)
      ) {
        clean
      } else {
        "$clean [skip ci]"
      }
    }
  }
}
