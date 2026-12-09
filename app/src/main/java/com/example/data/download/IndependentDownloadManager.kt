package com.example.data.download

import android.content.Context
import android.net.Uri
import android.os.Environment
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.util.Formatters
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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

class IndependentDownloadManager(
  private val context: Context,
  private val okHttpClient: OkHttpClient,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val activeJobs = ConcurrentHashMap<PackageType, Job>()

  private val _state = MutableStateFlow(DownloadManagerState())
  val state: StateFlow<DownloadManagerState> = _state.asStateFlow()

  private fun downloadDir(): File {
    val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
    return File(base, "ota_packages").apply { mkdirs() }
  }

  private fun sanitizeFileName(release: OtaRelease): String {
    val raw =
      "${release.device}_${release.region}_${release.packageType.wireValue}_${release.fromIncremental.replace("*", "full")}_to_${release.toIncremental}.zip"
    return raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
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
    _state.update { current ->
      when (item.packageType) {
        PackageType.INCREMENTAL ->
          current.copy(incrementalHistory = (listOf(item) + current.incrementalHistory).take(15))
        PackageType.FULL ->
          current.copy(fullHistory = (listOf(item) + current.fullHistory).take(15))
      }
    }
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

    when {
      finalFile.exists() && finalFile.length() > 0L -> {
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
    if (!Formatters.isValidHttpUrl(release.url)) {
      updateSlot(type) {
        it.copy(
          release = release,
          status = DownloadStatus.FAILED,
          statusMessage = "Invalid download URL: must begin with https:// or http://",
        )
      }
      return
    }

    activeJobs[type]?.cancel()

    val job =
      scope.launch {
        val fileName = sanitizeFileName(release)
        val finalFile = File(downloadDir(), fileName)
        val partFile = File(downloadDir(), "$fileName.part")

        try {
          var existingOffset = if (partFile.exists()) partFile.length() else 0L
          val requestBuilder =
            Request.Builder()
              .url(release.url.trim())
              .header("User-Agent", "OTA-Forge-Android/1.0")
          if (existingOffset > 0L) {
            requestBuilder.header("Range", "bytes=$existingOffset-")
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
                if (existingOffset > 0L) "Resuming from ${Formatters.formatBytes(existingOffset)}..."
                else "Connecting to package host...",
            )
          }

          okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful && response.code != 206) {
              if (response.code == 416 && partFile.exists()) {
                partFile.delete()
              }
              throw IllegalStateException("HTTP ${response.code}: ${response.message}")
            }

            val isPartial = response.code == 206
            if (!isPartial && existingOffset > 0L) {
              existingOffset = 0L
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
              isPartial || response.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true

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
                    updateSlot(type) {
                      it.copy(
                        status = DownloadStatus.DOWNLOADING,
                        downloadedBytes = downloaded,
                        totalBytes = totalExpected,
                        speedBytesPerSec = speed,
                        supportsResume = acceptsRanges,
                        statusMessage =
                          "Downloading ${Formatters.formatBytes(downloaded)}${if (totalExpected > 0L) " / ${Formatters.formatBytes(totalExpected)}" else ""}",
                      )
                    }
                  }
                }
              }
            }

            if (!isActive) {
              return@launch
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
              partFile.copyTo(finalFile, overwrite = true)
              partFile.delete()
            }

            updateSlot(type) {
              it.copy(
                status = DownloadStatus.COMPLETED,
                downloadedBytes = finalFile.length(),
                totalBytes = finalFile.length(),
                speedBytesPerSec = 0L,
                localFilePath = finalFile.absolutePath,
                statusMessage = "Download complete (${Formatters.formatBytes(finalFile.length())}). Verify SHA-256 below.",
              )
            }

            addHistory(
              DownloadHistoryItem(
                id = "${release.releaseId}-${System.currentTimeMillis()}",
                packageType = type,
                releaseId = release.releaseId,
                routeLabel = "${release.fromIncremental} -> ${release.toIncremental}",
                fileName = finalFile.name,
                sizeBytes = finalFile.length(),
                status = DownloadStatus.COMPLETED,
                computedSha256 = null,
                expectedSha256 = release.sha256,
                timestampLabel = nowTimeLabel(),
              )
            )
          }
        } catch (_: CancellationException) {
          // Pause or cancel already updated state
        } catch (e: Exception) {
          updateSlot(type) {
            it.copy(
              status = DownloadStatus.FAILED,
              speedBytesPerSec = 0L,
              statusMessage = e.message ?: "Download failed",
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
