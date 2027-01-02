package com.example.data.download

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.example.data.background.OtaNotificationHelper
import com.example.data.model.LocalPackageFileInfo
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseStatus
import com.example.data.model.SafeJsonGuard
import com.example.util.Formatters
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

enum class DownloadStatus {
  IDLE,
  DOWNLOADING,
  PAUSED,
  COMPLETED,
  VERIFYING,
  VERIFIED_OK,
  VERIFIED_MISMATCH,
  FAILED,
  CANCELLED,
}

data class DownloadSlotState(
  val packageType: PackageType,
  val release: OtaRelease? = null,
  val status: DownloadStatus = DownloadStatus.IDLE,
  val downloadedBytes: Long = 0L,
  val totalBytes: Long = 0L,
  val speedBytesPerSec: Long = 0L,
  val supportsResume: Boolean = true,
  val localFilePath: String? = null,
  val computedSha256: String? = null,
  val statusMessage: String = "",
) {
  val progressFraction: Float
    get() =
      if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
      else 0f
}

data class DownloadHistoryItem(
  val id: String,
  val packageType: PackageType,
  val releaseId: String,
  val routeLabel: String,
  val fileName: String,
  val sizeBytes: Long,
  val status: DownloadStatus,
  val computedSha256: String?,
  val expectedSha256: String,
  val timestampLabel: String,
)

data class DownloadManagerState(
  val incrementalSlot: DownloadSlotState = DownloadSlotState(PackageType.INCREMENTAL),
  val fullSlot: DownloadSlotState = DownloadSlotState(PackageType.FULL),
  val incrementalHistory: List<DownloadHistoryItem> = emptyList(),
  val fullHistory: List<DownloadHistoryItem> = emptyList(),
)

class MismatchExportBlockedException(message: String) : IllegalStateException(message)

class IndependentDownloadManager(
  private val context: Context,
  private val okHttpClient: OkHttpClient,
  onHistoryPersisted: ((List<DownloadHistoryItem>, List<DownloadHistoryItem>) -> Unit)? = null,
  onVerificationOutcome: ((OtaRelease, DownloadStatus) -> Unit)? = null,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val activeJobs = ConcurrentHashMap<PackageType, Job>()
  private val downloadClient: OkHttpClient by lazy {
    okHttpClient
      .newBuilder()
      .followRedirects(true)
      .followSslRedirects(true)
      .addNetworkInterceptor { chain ->
        val req = chain.request()
        val reqUrl = req.url.toString()
        if (!SafeJsonGuard.isSafeHttpsUrl(reqUrl, allowLocalhostForTests = true)) {
          throw IOException("Blocked insecure redirect to non-HTTPS link.")
        }
        chain.proceed(req)
      }
      .connectTimeout(25, TimeUnit.SECONDS)
      .readTimeout(120, TimeUnit.SECONDS)
      .writeTimeout(60, TimeUnit.SECONDS)
      .build()
  }
  @Volatile private var historyPersistListener = onHistoryPersisted
  @Volatile private var verificationOutcomeListener = onVerificationOutcome

  fun setHistoryPersistListener(listener: (List<DownloadHistoryItem>, List<DownloadHistoryItem>) -> Unit) {
    historyPersistListener = listener
  }

  fun setVerificationOutcomeListener(listener: (OtaRelease, DownloadStatus) -> Unit) {
    verificationOutcomeListener = listener
  }

  private val _state = MutableStateFlow(DownloadManagerState())
  val state: StateFlow<DownloadManagerState> = _state.asStateFlow()

  private data class PartMeta(
    val url: String = "",
    val etag: String = "",
    val lastModified: String = "",
    val totalBytes: Long = 0L,
  )

  private fun readPartMeta(metaFile: File): PartMeta? {
    if (!metaFile.exists()) return null
    return runCatching {
      val obj = JSONObject(metaFile.readText(Charsets.UTF_8))
      PartMeta(
        url = obj.optString("url"),
        etag = obj.optString("etag"),
        lastModified = obj.optString("last_modified"),
        totalBytes = obj.optLong("total_bytes", 0L),
      )
    }.getOrNull()
  }

  private fun writePartMeta(metaFile: File, meta: PartMeta) {
    runCatching {
      val obj =
        JSONObject().apply {
          put("url", meta.url)
          if (meta.etag.isNotBlank()) put("etag", meta.etag)
          if (meta.lastModified.isNotBlank()) put("last_modified", meta.lastModified)
          if (meta.totalBytes > 0L) put("total_bytes", meta.totalBytes)
        }
      metaFile.writeText(obj.toString(), Charsets.UTF_8)
    }
  }

  private fun downloadDir(): File {
    val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
    return File(base, "ota_packages").apply { mkdirs() }
  }

  private fun availableFreeBytes(dir: File): Long {
    return runCatching {
      val stat = StatFs(dir.absolutePath)
      stat.availableBytes
    }.getOrDefault(Long.MAX_VALUE)
  }

  private fun sanitizeFileName(release: OtaRelease): String {
    val raw =
      "${release.device}_${release.region}_${release.packageType.wireValue}_${release.fromIncremental.replace("*", "full")}_to_${release.toIncremental}.zip"
    return raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
  }

  fun restoreHistory(
    incremental: List<DownloadHistoryItem>,
    full: List<DownloadHistoryItem>,
  ) {
    _state.update {
      it.copy(
        incrementalHistory = incremental.take(15),
        fullHistory = full.take(15),
      )
    }
  }

  private fun updateSlot(type: PackageType, transform: (DownloadSlotState) -> DownloadSlotState) {
    _state.update { current ->
      when (type) {
        PackageType.INCREMENTAL -> current.copy(incrementalSlot = transform(current.incrementalSlot))
        PackageType.FULL -> current.copy(fullSlot = transform(current.fullSlot))
      }
    }
  }

  private fun addHistory(item: DownloadHistoryItem) {
    var incSnapshot: List<DownloadHistoryItem> = emptyList()
    var fullSnapshot: List<DownloadHistoryItem> = emptyList()
    _state.update { current ->
      val updated =
        when (item.packageType) {
          PackageType.INCREMENTAL ->
            current.copy(incrementalHistory = (listOf(item) + current.incrementalHistory).take(15))
          PackageType.FULL ->
            current.copy(fullHistory = (listOf(item) + current.fullHistory).take(15))
        }
      incSnapshot = updated.incrementalHistory
      fullSnapshot = updated.fullHistory
      updated
    }
    historyPersistListener?.invoke(incSnapshot, fullSnapshot)
  }

  fun attachCandidate(release: OtaRelease) {
    val currentSlot =
      if (release.packageType == PackageType.INCREMENTAL) _state.value.incrementalSlot
      else _state.value.fullSlot

    if (currentSlot.status == DownloadStatus.DOWNLOADING ||
        currentSlot.status == DownloadStatus.VERIFYING) {
      return
    }
    val fileName = sanitizeFileName(release)
    val finalFile = File(downloadDir(), fileName)
    val partFile = File(downloadDir(), "$fileName.part")

    if ((currentSlot.status == DownloadStatus.VERIFIED_OK ||
          currentSlot.status == DownloadStatus.VERIFIED_MISMATCH) &&
        currentSlot.release?.releaseId == release.releaseId &&
        finalFile.exists() &&
        (release.sizeBytes <= 0L || finalFile.length() == release.sizeBytes)) {
      return
    }

    when {
      finalFile.exists() && finalFile.length() > 0L -> {
        val sizeMatches = release.sizeBytes <= 0L || finalFile.length() == release.sizeBytes
        if (sizeMatches) {
          updateSlot(release.packageType) {
            DownloadSlotState(
              packageType = release.packageType,
              release = release,
              status = DownloadStatus.COMPLETED,
              downloadedBytes = finalFile.length(),
              totalBytes = release.sizeBytes.takeIf { it > 0L } ?: finalFile.length(),
              localFilePath = finalFile.absolutePath,
              statusMessage = "Downloaded package ready on device (${finalFile.name}).",
            )
          }
        } else {
          updateSlot(release.packageType) {
            DownloadSlotState(
              packageType = release.packageType,
              release = release,
              status = DownloadStatus.FAILED,
              downloadedBytes = finalFile.length(),
              totalBytes = release.sizeBytes,
              localFilePath = finalFile.absolutePath,
              statusMessage =
                "Incomplete/stale file on disk (${Formatters.formatBytes(finalFile.length())} vs expected ${Formatters.formatBytes(release.sizeBytes)}). Delete or re-download.",
            )
          }
        }
      }
      partFile.exists() && partFile.length() > 0L -> {
        updateSlot(release.packageType) {
          DownloadSlotState(
            packageType = release.packageType,
            release = release,
            status = DownloadStatus.PAUSED,
            downloadedBytes = partFile.length(),
            totalBytes = release.sizeBytes,
            localFilePath = partFile.absolutePath,
            statusMessage = "Paused partial file (${Formatters.formatBytes(partFile.length())}).",
          )
        }
      }
      else -> {
        updateSlot(release.packageType) {
          DownloadSlotState(
            packageType = release.packageType,
            release = release,
            status = DownloadStatus.IDLE,
            downloadedBytes = 0L,
            totalBytes = release.sizeBytes,
            statusMessage = "Ready to download ${release.packageType.badgeLabel}.",
          )
        }
      }
    }
  }

  fun startOrResume(release: OtaRelease) {
    val type = release.packageType
    if (release.halted || release.status != ReleaseStatus.ACTIVE) {
      updateSlot(type) {
        it.copy(
          release = release,
          status = DownloadStatus.FAILED,
          statusMessage =
            release.haltReason.ifBlank { "Blocked: release is halted or not active." },
        )
      }
      return
    }
    if (!Formatters.isValidSha256(release.sha256) || Formatters.isEmptyFileSha256(release.sha256)) {
      updateSlot(type) {
        it.copy(
          release = release,
          status = DownloadStatus.FAILED,
          statusMessage = "Blocked: manifest is missing a valid SHA-256 package checksum.",
        )
      }
      return
    }

    val candidateUrls =
      (listOf(release.url.trim()) + release.mirrorUrls.map { it.trim() })
        .filter { SafeJsonGuard.isSafeHttpsUrl(it, allowLocalhostForTests = true) }
        .distinct()

    if (candidateUrls.isEmpty()) {
      updateSlot(type) {
        it.copy(
          release = release,
          status = DownloadStatus.FAILED,
          statusMessage = "Blocked insecure download URL: ROM packages must use HTTPS.",
        )
      }
      return
    }

    val dir = downloadDir()
    val fileName = sanitizeFileName(release)
    val finalFile = File(dir, fileName)
    val partFile = File(dir, "$fileName.part")
    val metaFile = File(dir, "$fileName.meta")

    // Pre-flight storage check (require release size + 5% safety buffer minus already-downloaded bytes)
    val existingBytes = if (partFile.exists()) partFile.length() else 0L
    if (release.sizeBytes > 0L) {
      val remainingNeeded =
        ((release.sizeBytes - existingBytes).coerceAtLeast(0L) * 1.05).toLong()
      val freeBytes = availableFreeBytes(dir)
      if (freeBytes < remainingNeeded) {
        updateSlot(type) {
          it.copy(
            release = release,
            status = DownloadStatus.FAILED,
            statusMessage =
              "Insufficient storage: need ${Formatters.formatBytes(remainingNeeded)}, only ${Formatters.formatBytes(freeBytes)} free.",
          )
        }
        return
      }
    }

    activeJobs[type]?.cancel()
    updateSlot(type) {
      it.copy(
        release = release,
        status = DownloadStatus.DOWNLOADING,
        downloadedBytes = existingBytes,
        totalBytes = release.sizeBytes,
        speedBytesPerSec = 0L,
        computedSha256 = null,
        statusMessage =
          if (existingBytes > 0L) "Resuming from ${Formatters.formatBytes(existingBytes)}..."
          else "Preparing download...",
      )
    }
    OtaDownloadService.startForegroundMonitor(context, type)

    val job =
      scope.launch {
        try {
          var lastError: Exception? = null
          var succeeded = false

          for ((index, targetUrl) in candidateUrls.withIndex()) {
            if (!isActive) return@launch
            val isMirror = index > 0
            if (isMirror && partFile.exists()) {
              // Avoid Range corruption when switching across mirror CDNs
              partFile.delete()
              metaFile.delete()
            }

            for (attempt in 1..2) {
              if (!isActive || succeeded) break
              try {
                val savedMeta = readPartMeta(metaFile)
                if (savedMeta != null && savedMeta.url.isNotBlank() && savedMeta.url != targetUrl) {
                  partFile.delete()
                  metaFile.delete()
                }
                var existingOffset = if (partFile.exists()) partFile.length() else 0L
                val requestBuilder =
                  Request.Builder()
                    .url(targetUrl)
                    .header("User-Agent", "NextOS-Android/${com.example.data.model.OtaV5Version.APP_VERSION_NAME}")
                    .header("Accept", "*/*")
                if (existingOffset > 0L) {
                  requestBuilder.header("Range", "bytes=$existingOffset-")
                  val ifRangeValidator =
                    savedMeta?.etag?.takeIf { it.isNotBlank() }
                      ?: savedMeta?.lastModified?.takeIf { it.isNotBlank() }
                  if (ifRangeValidator != null) {
                    requestBuilder.header("If-Range", ifRangeValidator)
                  }
                }

                updateSlot(type) {
                  it.copy(
                    release = release,
                    status = DownloadStatus.DOWNLOADING,
                    downloadedBytes = existingOffset,
                    totalBytes = release.sizeBytes,
                    speedBytesPerSec = 0L,
                    computedSha256 = null,
                    statusMessage =
                      when {
                        attempt > 1 -> "Retrying connection (attempt $attempt/2)..."
                        isMirror ->
                          "Primary failed; trying mirror $index/${candidateUrls.size - 1}..."
                        existingOffset > 0L ->
                          "Resuming from ${Formatters.formatBytes(existingOffset)}..."
                        else -> "Connecting to package host..."
                      },
                  )
                }

                downloadClient.newCall(requestBuilder.build()).execute().use { response ->
                  if (!response.isSuccessful && response.code != 206) {
                    if (response.code == 416) {
                      partFile.delete()
                      metaFile.delete()
                      if (existingOffset > 0L) {
                        throw IOException("HTTP 416 Range Not Satisfiable; retrying fresh download")
                      }
                    }
                    val friendly =
                      when (response.code) {
                        403 -> "Host refused access (HTTP 403). Link may be expired or private."
                        404, 410 -> "Package link not found or expired (HTTP ${response.code})."
                        429 -> "Host rate-limited downloads (HTTP 429). Try again shortly."
                        in 500..599 -> "Package host is temporarily down (HTTP ${response.code})."
                        else -> "HTTP ${response.code}: ${response.message}"
                      }
                    if (response.code in 500..599 || response.code == 429) {
                      throw IOException(friendly)
                    }
                    throw IllegalStateException(friendly)
                  }

                  val contentType = response.header("Content-Type").orEmpty()
                  if (contentType.contains("text/html", ignoreCase = true)) {
                    throw IllegalStateException(
                      "Host returned an HTML page instead of a ROM ZIP binary. Verify direct package URL."
                    )
                  }

                  val respEtag = response.header("ETag").orEmpty().trim()
                  val respLastMod = response.header("Last-Modified").orEmpty().trim()
                  val etagChanged =
                    savedMeta?.etag?.isNotBlank() == true &&
                      respEtag.isNotBlank() &&
                      savedMeta.etag != respEtag

                  var isPartial = response.code == 206 && !etagChanged
                  if (!isPartial && existingOffset > 0L) {
                    existingOffset = 0L
                    if (partFile.exists()) partFile.delete()
                  }
                  val contentLength = response.body?.contentLength() ?: -1L
                  val totalExpected =
                    when {
                      isPartial && contentLength > 0L -> existingOffset + contentLength
                      contentLength > 0L -> contentLength
                      release.sizeBytes > 0L -> release.sizeBytes
                      else -> 0L
                    }
                  val acceptsRanges =
                    isPartial ||
                      response.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true

                  writePartMeta(
                    metaFile,
                    PartMeta(
                      url = targetUrl,
                      etag = respEtag.ifBlank { savedMeta?.etag.orEmpty() },
                      lastModified = respLastMod.ifBlank { savedMeta?.lastModified.orEmpty() },
                      totalBytes = totalExpected,
                    ),
                  )

                  val bodyStream = response.body?.byteStream()
                    ?: throw IllegalStateException("Empty response body")

                  var downloaded = existingOffset
                  var windowBytes = 0L
                  var windowStart = System.currentTimeMillis()
                  val buffer = ByteArray(16 * 1024)

                  FileOutputStream(partFile, isPartial).use { out ->
                    bodyStream.use { input ->
                      while (isActive) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                        downloaded += read
                        windowBytes += read

                        val now = System.currentTimeMillis()
                        val elapsed = now - windowStart
                        if (elapsed >= 350L) {
                          val speed = (windowBytes * 1000L) / elapsed.coerceAtLeast(1L)
                          windowBytes = 0L
                          windowStart = now
                          val sourceLabel = if (isMirror) "Mirror $index • " else ""
                          updateSlot(type) {
                            it.copy(
                              status = DownloadStatus.DOWNLOADING,
                              downloadedBytes = downloaded,
                              totalBytes = totalExpected,
                              speedBytesPerSec = speed,
                              supportsResume = acceptsRanges,
                              statusMessage =
                                "${sourceLabel}Downloading ${Formatters.formatBytes(downloaded)}${if (totalExpected > 0L) " / ${Formatters.formatBytes(totalExpected)}" else ""}",
                            )
                          }
                        }
                      }
                    }
                  }

                  if (!isActive) return@launch

                  if (finalFile.exists()) finalFile.delete()
                  if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                  }
                  metaFile.delete()

                  val mirrorSuffix = if (isMirror) " via mirror $index" else ""
                  updateSlot(type) {
                    it.copy(
                      status = DownloadStatus.VERIFYING,
                      downloadedBytes = finalFile.length(),
                      totalBytes = finalFile.length(),
                      speedBytesPerSec = 0L,
                      localFilePath = finalFile.absolutePath,
                      statusMessage =
                        "Download complete$mirrorSuffix (${Formatters.formatBytes(finalFile.length())}). Verifying SHA-256...",
                    )
                  }

                  val computedDigest =
                    runCatching { FileInputStream(finalFile).use { computeSha256(it) } }.getOrNull()
                  applyVerificationResult(
                    type = type,
                    release = release,
                    fileName = finalFile.name,
                    sizeBytes = finalFile.length(),
                    digest = computedDigest,
                  )
                  succeeded = true
                }
                if (succeeded) break
              } catch (ce: CancellationException) {
                throw ce
              } catch (ioe: IOException) {
                lastError = ioe
                if (attempt < 2 && isActive) {
                  delay(450L)
                }
              } catch (err: Exception) {
                lastError = err
                break
              }
            }
          }

          if (!succeeded && isActive) {
            throw lastError ?: IllegalStateException("Download failed across all mirrors")
          }
        } catch (_: CancellationException) {
          // Pause or cancel already updated state
        } catch (e: Exception) {
          val friendlyMsg =
            when (e) {
              is java.net.UnknownHostException -> "Link host could not be reached. Check internet or mirror URL."
              is java.net.SocketTimeoutException -> "Connection timed out while contacting the package host."
              is javax.net.ssl.SSLException -> "Secure HTTPS check failed for this link."
              else -> e.message?.takeIf { it.isNotBlank() } ?: "Download failed"
            }
          updateSlot(type) {
            it.copy(
              status = DownloadStatus.FAILED,
              speedBytesPerSec = 0L,
              statusMessage = friendlyMsg,
            )
          }
          addHistory(
            DownloadHistoryItem(
              id = "${release.releaseId}-${System.currentTimeMillis()}",
              packageType = type,
              releaseId = release.releaseId,
              routeLabel = "${release.fromIncremental} -> ${release.toIncremental}",
              fileName = fileName,
              sizeBytes = release.sizeBytes,
              status = DownloadStatus.FAILED,
              computedSha256 = null,
              expectedSha256 = release.sha256,
              timestampLabel = nowTimeLabel(),
            )
          )
          verificationOutcomeListener?.invoke(release, DownloadStatus.FAILED)
          OtaNotificationHelper.showDownloadStatusNotification(
            context = context,
            title = "${release.packageType.badgeLabel} Failed",
            body = e.message ?: "Download failed",
            isError = true,
          )
        }
      }

    activeJobs[type] = job
  }

  fun pause(type: PackageType) {
    activeJobs[type]?.cancel()
    activeJobs.remove(type)
    updateSlot(type) { current ->
      if (current.status == DownloadStatus.DOWNLOADING) {
        current.copy(
          status = DownloadStatus.PAUSED,
          speedBytesPerSec = 0L,
          statusMessage = "Paused at ${Formatters.formatBytes(current.downloadedBytes)}.",
        )
      } else {
        current
      }
    }
  }

  fun cancel(type: PackageType) {
    activeJobs[type]?.cancel()
    activeJobs.remove(type)
    val release =
      if (type == PackageType.INCREMENTAL) _state.value.incrementalSlot.release
      else _state.value.fullSlot.release
    if (release != null) {
      val name = sanitizeFileName(release)
      File(downloadDir(), "$name.part").delete()
      File(downloadDir(), "$name.meta").delete()
      File(downloadDir(), name).delete()
    }
    updateSlot(type) {
      DownloadSlotState(
        packageType = type,
        release = release,
        status = DownloadStatus.CANCELLED,
        downloadedBytes = 0L,
        totalBytes = release?.sizeBytes ?: 0L,
        statusMessage = "Download cancelled and temporary data cleared.",
      )
    }
  }

  fun verifyDownloadedFile(type: PackageType) {
    val slot =
      if (type == PackageType.INCREMENTAL) _state.value.incrementalSlot else _state.value.fullSlot
    val path = slot.localFilePath ?: return
    val release = slot.release ?: return

    scope.launch {
      updateSlot(type) {
        it.copy(status = DownloadStatus.VERIFYING, statusMessage = "Computing SHA-256 digest...")
      }
      val digest =
        runCatching { FileInputStream(File(path)).use { computeSha256(it) } }.getOrNull()
      applyVerificationResult(type, release, File(path).name, File(path).length(), digest)
    }
  }

  fun verifyLocalUri(type: PackageType, uri: Uri, expectedRelease: OtaRelease) {
    scope.launch {
      updateSlot(type) {
        it.copy(
          release = expectedRelease,
          status = DownloadStatus.VERIFYING,
          statusMessage = "Computing SHA-256 of selected local file...",
        )
      }
      val digest =
        runCatching {
          context.contentResolver.openInputStream(uri)?.use { computeSha256(it) }
        }.getOrNull()
      applyVerificationResult(
        type = type,
        release = expectedRelease,
        fileName = uri.lastPathSegment ?: "local-package.zip",
        sizeBytes = expectedRelease.sizeBytes,
        digest = digest,
      )
    }
  }

  suspend fun exportPackageToPublicDownloads(
    type: PackageType,
    allowMismatchExport: Boolean = false,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val slot =
          if (type == PackageType.INCREMENTAL) _state.value.incrementalSlot else _state.value.fullSlot
        if (slot.status == DownloadStatus.VERIFIED_MISMATCH) {
          throw MismatchExportBlockedException(
            "SHA-256 verification FAILED for this file. Exporting a corrupted ROM risks bootloop or flashing failure."
          )
        }
        if (slot.status != DownloadStatus.VERIFIED_OK) {
          throw IllegalStateException(
            "SHA-256 verification must pass (VERIFIED_OK) before exporting or installing a ROM."
          )
        }
        val path = slot.localFilePath ?: throw IllegalStateException("No downloaded package found.")
        val sourceFile = File(path)
        if (!sourceFile.exists()) throw IllegalStateException("Package file missing on disk.")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val values =
            ContentValues().apply {
              put(MediaStore.Downloads.DISPLAY_NAME, sourceFile.name)
              put(MediaStore.Downloads.MIME_TYPE, "application/zip")
              put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/NextOS")
              put(MediaStore.Downloads.IS_PENDING, 1)
            }
          val resolver = context.contentResolver
          val uri =
            resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
              ?: throw IllegalStateException("Unable to create Downloads entry")
          try {
            resolver.openOutputStream(uri)?.use { out ->
              FileInputStream(sourceFile).use { input -> input.copyTo(out) }
            } ?: throw IllegalStateException("Unable to write to Downloads")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
          } catch (ioErr: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw ioErr
          }
          "Download/NextOS/${sourceFile.name}"
        } else {
          val destDir =
            File(
              Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
              "NextOS",
            ).apply { mkdirs() }
          val destFile = File(destDir, sourceFile.name)
          sourceFile.copyTo(destFile, overwrite = true)
          destFile.absolutePath
        }
      }
    }

  fun listLocalPackages(): List<LocalPackageFileInfo> {
    val dir = downloadDir()
    val files = dir.listFiles().orEmpty()
    val metaNames = files.filter { it.name.endsWith(".meta") }.map { it.name }.toSet()
    return files
      .filter { it.isFile && !it.name.endsWith(".meta") }
      .sortedByDescending { it.lastModified() }
      .map { f ->
        val isPartial = f.name.endsWith(".part")
        val baseZipName = if (isPartial) f.name.removeSuffix(".part") else f.name
        LocalPackageFileInfo(
          fileName = f.name,
          absolutePath = f.absolutePath,
          sizeBytes = f.length(),
          lastModifiedMillis = f.lastModified(),
          isPartial = isPartial,
          hasMetaSidecar = "$baseZipName.meta" in metaNames,
          isZip = f.name.endsWith(".zip", ignoreCase = true),
        )
      }
  }

  fun deleteLocalPackage(fileName: String): Boolean {
    val dir = downloadDir()
    val target = File(dir, fileName)
    if (fileName.endsWith(".part")) {
      File(dir, "${fileName.removeSuffix(".part")}.meta").delete()
    } else {
      File(dir, "$fileName.meta").delete()
    }
    val deleted = target.delete()
    if (deleted) {
      listOf(PackageType.INCREMENTAL, PackageType.FULL).forEach { slotType ->
        val slot =
          if (slotType == PackageType.INCREMENTAL) _state.value.incrementalSlot
          else _state.value.fullSlot
        if (slot.localFilePath == target.absolutePath &&
            slot.status != DownloadStatus.DOWNLOADING &&
            slot.status != DownloadStatus.VERIFYING) {
          updateSlot(slotType) {
            it.copy(
              status = DownloadStatus.IDLE,
              downloadedBytes = 0L,
              localFilePath = null,
              computedSha256 = null,
              statusMessage = "Local file deleted.",
            )
          }
        }
      }
    }
    return deleted
  }

  fun clearDownloadedPackages(includePartial: Boolean): Int {
    var removed = 0
    listLocalPackages().forEach { info ->
      if (!info.isPartial || includePartial) {
        if (deleteLocalPackage(info.fileName)) removed++
      }
    }
    return removed
  }

  private fun applyVerificationResult(
    type: PackageType,
    release: OtaRelease,
    fileName: String,
    sizeBytes: Long,
    digest: String?,
  ) {
    if (digest == null) {
      updateSlot(type) {
        it.copy(
          status = DownloadStatus.FAILED,
          statusMessage = "Unable to read file for SHA-256 verification.",
        )
      }
      return
    }
    val expected = release.sha256.trim().lowercase(Locale.US)
    val matches = expected.isNotEmpty() && digest.equals(expected, ignoreCase = true)
    val newStatus =
      when {
        expected.isEmpty() -> DownloadStatus.COMPLETED
        matches -> DownloadStatus.VERIFIED_OK
        else -> DownloadStatus.VERIFIED_MISMATCH
      }
    val msg =
      when {
        expected.isEmpty() -> "Computed SHA-256: $digest (no expected checksum in manifest)."
        matches -> "SHA-256 verified! Checksum matches manifest."
        else -> "SHA-256 mismatch! Expected ${expected.take(12)}..., got ${digest.take(12)}..."
      }
    updateSlot(type) {
      it.copy(
        status = newStatus,
        computedSha256 = digest,
        statusMessage = msg,
      )
    }
    addHistory(
      DownloadHistoryItem(
        id = "verify-${release.releaseId}-${System.currentTimeMillis()}",
        packageType = type,
        releaseId = release.releaseId,
        routeLabel = "${release.fromIncremental} -> ${release.toIncremental}",
        fileName = fileName,
        sizeBytes = sizeBytes,
        status = newStatus,
        computedSha256 = digest,
        expectedSha256 = release.sha256,
        timestampLabel = nowTimeLabel(),
      )
    )
    verificationOutcomeListener?.invoke(release, newStatus)
    OtaNotificationHelper.showDownloadStatusNotification(
      context = context,
      title = if (matches) "SHA-256 Verified OK" else "Checksum Verification",
      body = "$fileName • $msg",
      isError = newStatus == DownloadStatus.VERIFIED_MISMATCH,
    )
  }

  suspend fun computeRemoteDigest(url: String): Result<Pair<Long, String>> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(SafeJsonGuard.isSafeHttpsUrl(url, allowLocalhostForTests = true)) {
          "Artifact URL must use HTTPS."
        }
        val request =
          Request.Builder()
            .url(url.trim())
            .header("User-Agent", "NextOS-Android/${com.example.data.model.OtaV5Version.APP_VERSION_NAME}")
            .header("Accept", "*/*")
            .build()
        downloadClient.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            throw IllegalStateException("HTTP ${response.code}: ${response.message}")
          }
          val stream = response.body?.byteStream() ?: throw IllegalStateException("Empty body")
          stream.use { computeSizeAndSha256(it) }
        }
      }
    }

  suspend fun computeLocalUriDigest(uri: Uri): Result<Pair<Long, String>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val stream =
          context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open selected test file")
        stream.use { computeSizeAndSha256(it) }
      }
    }

  private fun computeSizeAndSha256(input: InputStream): Pair<Long, String> {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(16 * 1024)
    var totalBytes = 0L
    while (true) {
      val read = input.read(buffer)
      if (read == -1) break
      digest.update(buffer, 0, read)
      totalBytes += read
    }
    val hex = digest.digest().joinToString("") { "%02x".format(Locale.US, it) }
    return totalBytes to hex
  }

  private suspend fun computeSha256(input: InputStream): String =
    withContext(Dispatchers.IO) {
      val digest = MessageDigest.getInstance("SHA-256")
      val buffer = ByteArray(16 * 1024)
      while (true) {
        val read = input.read(buffer)
        if (read == -1) break
        digest.update(buffer, 0, read)
      }
      digest.digest().joinToString("") { "%02x".format(it) }
    }

  private fun nowTimeLabel(): String =
    SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
}
