package com.example.domain

import com.example.data.model.OtaRelease
import com.example.data.model.OtaV5Version
import com.example.data.security.SecretAndPathLeakGuard
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

enum class InspectorSeverity(val label: String) {
  ERROR("ERROR"),
  WARNING("WARN"),
  PASS("PASS"),
}

data class PreFlightFinding(
  val releaseId: String,
  val targetLabel: String,
  val category: String,
  val severity: InspectorSeverity,
  val message: String,
)

data class UrlProbeResult(
  val releaseId: String,
  val url: String,
  val reachable: Boolean,
  val httpCode: Int?,
  val contentLength: Long?,
  val sizeMatchesDeclared: Boolean?,
  val detail: String,
)

data class PreFlightAuditReport(
  val totalReleases: Int,
  val errorCount: Int,
  val warningCount: Int,
  val passCount: Int,
  val findings: List<PreFlightFinding>,
) {
  val isPublishSafe: Boolean
    get() = errorCount == 0
}

/**
 * Pure, deterministic Phase 2 engine for the Developer Studio upgrade team:
 * - Static pre-flight auditing (HTTPS, SHA-256 format, size, battery floor, duplicate IDs, overlaps)
 * - Optional non-blocking live URL HEAD reachability probing (with Range GET fallback)
 * - Human-readable structured JSON formatting grouped into meta/target/compatibility/integrity/rollout/notes
 */
object ReleaseInspectorEngine {

  private val sha256Regex = Regex("""^[0-9a-fA-F]{64}$""")
  private const val MIN_RECOMMENDED_BATTERY = 30

  private val probeClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(6, TimeUnit.SECONDS)
      .readTimeout(6, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()
  }

  fun auditReleases(releases: List<OtaRelease>): PreFlightAuditReport {
    if (releases.isEmpty()) {
      return PreFlightAuditReport(
        totalReleases = 0,
        errorCount = 0,
        warningCount = 0,
        passCount = 0,
        findings = emptyList(),
      )
    }

    val findings = mutableListOf<PreFlightFinding>()
    val seenIds = mutableMapOf<String, Int>()
    val routeKeys = mutableMapOf<String, MutableList<OtaRelease>>()

    for (rel in releases) {
      val cleanId = rel.releaseId.trim()
      val target = "${rel.device.trim()}/${rel.region.trim().uppercase()}"
      var releaseHasError = false

      if (cleanId.isEmpty()) {
        findings += PreFlightFinding("(blank)", target, "Identity", InspectorSeverity.ERROR, "releaseId is blank.")
        releaseHasError = true
      } else {
        seenIds[cleanId] = (seenIds[cleanId] ?: 0) + 1
      }

      if (rel.device.isBlank() || rel.region.isBlank()) {
        findings += PreFlightFinding(cleanId.ifBlank { "(blank)" }, target, "Target", InspectorSeverity.ERROR, "Device or region is missing.")
        releaseHasError = true
      }

      if (rel.toIncremental.isBlank() || rel.fromIncremental.isBlank()) {
        findings += PreFlightFinding(cleanId.ifBlank { "(blank)" }, target, "Version", InspectorSeverity.ERROR, "fromIncremental or toIncremental is missing.")
        releaseHasError = true
      }

      // HTTPS & URL sanity check
      val urlError = validateHttpsUrl(rel.url)
      if (urlError != null) {
        findings += PreFlightFinding(cleanId.ifBlank { "(blank)" }, target, "HTTPS URL", InspectorSeverity.ERROR, urlError)
        releaseHasError = true
      }

      // SHA-256 format check
      if (!sha256Regex.matches(rel.sha256.trim())) {
        findings += PreFlightFinding(
          cleanId.ifBlank { "(blank)" },
          target,
          "SHA-256",
          InspectorSeverity.ERROR,
          "SHA-256 must be exactly 64 hexadecimal characters.",
        )
        releaseHasError = true
      }

      // Positive package size
      if (rel.sizeBytes <= 0L) {
        findings += PreFlightFinding(
          cleanId.ifBlank { "(blank)" },
          target,
          "Package Size",
          InspectorSeverity.ERROR,
          "Package size must be greater than 0 bytes.",
        )
        releaseHasError = true
      }

      // Safety battery floor warning
      if (rel.batteryMinPercent < MIN_RECOMMENDED_BATTERY) {
        findings += PreFlightFinding(
          cleanId.ifBlank { "(blank)" },
          target,
          "Battery Safety",
          InspectorSeverity.WARNING,
          "Battery floor is ${rel.batteryMinPercent}% (recommended minimum is ${MIN_RECOMMENDED_BATTERY}%).",
        )
      }

      // Rollout sanity warning
      if (rel.rolloutSlab.startPercent > rel.rolloutSlab.endPercent ||
        rel.rolloutSlab.startPercent < 0 || rel.rolloutSlab.endPercent > 100
      ) {
        findings += PreFlightFinding(
          cleanId.ifBlank { "(blank)" },
          target,
          "Rollout Slab",
          InspectorSeverity.ERROR,
          "Invalid rollout range ${rel.rolloutSlab.startPercent}%–${rel.rolloutSlab.endPercent}%.",
        )
        releaseHasError = true
      }

      // Notes readability warning
      if (rel.changelog.isBlank()) {
        findings += PreFlightFinding(
          cleanId.ifBlank { "(blank)" },
          target,
          "Release Notes",
          InspectorSeverity.WARNING,
          "Changelog text is empty — users will have no summary notes.",
        )
      }

      // Track potential overlap key (device|region|channel|fromIncremental)
      val routeKey =
        "${rel.device.trim().lowercase()}|${rel.region.trim().lowercase()}|${rel.channel.name}|${rel.fromIncremental.trim()}"
      routeKeys.getOrPut(routeKey) { mutableListOf() }.add(rel)

      if (!releaseHasError) {
        findings += PreFlightFinding(
          cleanId,
          target,
          "Integrity",
          InspectorSeverity.PASS,
          "HTTPS URL, 64-hex SHA-256, size, and rollout range look valid.",
        )
      }
    }

    // Duplicate IDs
    seenIds.filterValues { it > 1 }.forEach { (id, count) ->
      findings += PreFlightFinding(
        id,
        "Multiple",
        "Duplicate ID",
        InspectorSeverity.ERROR,
        "releaseId '$id' appears $count times across loaded manifests.",
      )
    }

    // Overlapping routes on same channel + fromIncremental
    routeKeys.values.filter { it.size > 1 }.forEach { group ->
      val sample = group.first()
      val target = "${sample.device}/${sample.region.uppercase()}"
      findings += PreFlightFinding(
        sample.releaseId,
        target,
        "Route Overlap",
        InspectorSeverity.WARNING,
        "${group.size} entries share ${sample.channel.name} from '${sample.fromIncremental}' (${group.joinToString(", ") { it.toIncremental }}).",
      )
    }

    val errors = findings.count { it.severity == InspectorSeverity.ERROR }
    val warnings = findings.count { it.severity == InspectorSeverity.WARNING }
    val passes = findings.count { it.severity == InspectorSeverity.PASS }

    return PreFlightAuditReport(
      totalReleases = releases.size,
      errorCount = errors,
      warningCount = warnings,
      passCount = passes,
      findings = findings.sortedBy {
        when (it.severity) {
          InspectorSeverity.ERROR -> 0
          InspectorSeverity.WARNING -> 1
          InspectorSeverity.PASS -> 2
        }
      },
    )
  }

  fun validateHttpsUrl(rawUrl: String): String? {
    val clean = rawUrl.trim()
    if (clean.isEmpty()) return "Download URL is blank."
    val uri =
      runCatching { URI(clean) }.getOrElse {
        return "Download URL is malformed."
      }
    val scheme = uri.scheme?.lowercase().orEmpty()
    if (scheme != "https") return "Download URL must use HTTPS (found '${scheme.ifBlank { "none" }}')."
    if (uri.host.isNullOrBlank()) return "Download URL is missing a valid host."
    return null
  }

  suspend fun probeReleaseUrl(
    release: OtaRelease,
    client: OkHttpClient = probeClient,
  ): UrlProbeResult = withContext(Dispatchers.IO) {
    val url = release.url.trim()
    val urlError = validateHttpsUrl(url)
    if (urlError != null) {
      return@withContext UrlProbeResult(
        releaseId = release.releaseId,
        url = url,
        reachable = false,
        httpCode = null,
        contentLength = null,
        sizeMatchesDeclared = null,
        detail = urlError,
      )
    }

    runCatching {
      val headReq = Request.Builder().url(url).head().build()
      client.newCall(headReq).execute().use { resp ->
        val finalHttps = resp.request.url.isHttps
        val code = resp.code
        // If HEAD is disallowed (405) or lacks content-length, try single-byte ranged GET
        if (code == 405 || code == 501) {
          val rangeReq = Request.Builder().url(url).header("Range", "bytes=0-0").get().build()
          return@withContext client.newCall(rangeReq).execute().use { rangeResp ->
            val totalFromRange = parseContentRangeTotal(rangeResp.header("Content-Range"))
            val ok = rangeResp.isSuccessful && rangeResp.request.url.isHttps
            val sizeMatch =
              if (totalFromRange != null && release.sizeBytes > 0L) totalFromRange == release.sizeBytes
              else null
            UrlProbeResult(
              releaseId = release.releaseId,
              url = url,
              reachable = ok,
              httpCode = rangeResp.code,
              contentLength = totalFromRange,
              sizeMatchesDeclared = sizeMatch,
              detail = formatProbeDetail(rangeResp.code, rangeResp.request.url.isHttps, totalFromRange, release.sizeBytes),
            )
          }
        }
        val len = resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
        val ok = resp.isSuccessful && finalHttps
        val sizeMatch =
          if (len != null && release.sizeBytes > 0L) len == release.sizeBytes
          else null
        UrlProbeResult(
          releaseId = release.releaseId,
          url = url,
          reachable = ok,
          httpCode = code,
          contentLength = len,
          sizeMatchesDeclared = sizeMatch,
          detail = formatProbeDetail(code, finalHttps, len, release.sizeBytes),
        )
      }
    }.getOrElse { err ->
      UrlProbeResult(
        releaseId = release.releaseId,
        url = url,
        reachable = false,
        httpCode = null,
        contentLength = null,
        sizeMatchesDeclared = null,
        detail = "Probe failed: ${err.message?.take(80) ?: err.javaClass.simpleName}",
      )
    }
  }

  private fun parseContentRangeTotal(header: String?): Long? {
    if (header.isNullOrBlank()) return null
    val totalPart = header.substringAfter('/', missingDelimiterValue = "").trim()
    return totalPart.toLongOrNull()?.takeIf { it > 0L }
  }

  private fun formatProbeDetail(
    httpCode: Int,
    finalHttps: Boolean,
    remoteSize: Long?,
    declaredSize: Long,
  ): String {
    if (!finalHttps) return "HTTP $httpCode — redirected off HTTPS (blocked)."
    if (httpCode !in 200..299) return "HTTP $httpCode — URL not reachable."
    if (remoteSize != null && declaredSize > 0L) {
      return if (remoteSize == declaredSize) "HTTP $httpCode — HTTPS OK & size matches ($remoteSize bytes)."
      else "HTTP $httpCode — size mismatch (remote $remoteSize vs declared $declaredSize bytes)."
    }
    return "HTTP $httpCode — HTTPS reachable (server omitted Content-Length)."
  }

  /**
   * Formats a single release into a clean, human-readable grouped JSON preview
   * for easier inspection by the software upgrade team. Does not alter wire codecs.
   */
  fun formatStructuredReleaseJson(release: OtaRelease): String {
    val root =
      JSONObject().apply {
        put("schema", "nextos.release.preview.v${OtaV5Version.SCHEMA_VERSION}")
        put(
          "meta",
          JSONObject().apply {
            put("release_id", release.releaseId)
            put("build_id", release.buildId)
            put("rom_version", release.romVersion)
            put("android_version", release.androidVersion)
            put("security_patch", release.securityPatch)
            put("build_type", release.buildType.name)
            put("status", release.status.name)
            put("halted", release.halted)
            if (release.haltReason.isNotBlank()) put("halt_reason", release.haltReason)
          },
        )
        put(
          "target",
          JSONObject().apply {
            put("device", release.device)
            put("region", release.region)
            put("channel", release.channel.name)
            put("package_type", release.packageType.name)
            put("from_incremental", release.fromIncremental)
            put("to_incremental", release.toIncremental)
            if (release.carrierSku.isNotBlank()) put("carrier_sku", release.carrierSku)
            if (release.hardwareRevision.isNotBlank()) put("hardware_revision", release.hardwareRevision)
            if (release.nvId.isNotBlank()) put("nv_id", release.nvId)
          },
        )
        put(
          "compatibility",
          JSONObject().apply {
            put("min_required_incremental", release.minRequiredIncremental)
            put("force_full_rom", release.forceFullRom)
            put("bootloader_policy", release.bootloaderStatus.name)
            put("battery_min_percent", release.batteryMinPercent)
            put("network_policy", release.networkPolicy.name)
            if (release.targetAndroidVersions.isNotEmpty()) {
              put("target_android_versions", JSONArray(release.targetAndroidVersions))
            }
          },
        )
        put(
          "integrity",
          JSONObject().apply {
            put("url", release.url)
            put("https_only", validateHttpsUrl(release.url) == null)
            put("size_bytes", release.sizeBytes)
            put("sha256", release.sha256)
            if (release.mirrorUrls.isNotEmpty()) put("mirror_urls", JSONArray(release.mirrorUrls))
          },
        )
        put(
          "rollout",
          JSONObject().apply {
            put("min_percent", release.rolloutSlab.startPercent)
            put("max_percent", release.rolloutSlab.endPercent)
            put("mandatory", release.mandatoryUpdate)
            put("schedule_mode", release.scheduleMode.name)
            if (release.publishAt.isNotBlank()) put("publish_at", release.publishAt)
            if (release.expiresAt.isNotBlank()) put("expires_at", release.expiresAt)
          },
        )
        put(
          "notes",
          JSONObject().apply {
            put("summary", release.changelog)
          },
        )
      }
    return root.toString(2)
  }

  fun formatStructuredManifestJson(releases: List<OtaRelease>): String {
    val arr = JSONArray()
    releases.forEach { rel ->
      arr.put(JSONObject(formatStructuredReleaseJson(rel)))
    }
    return JSONObject().apply {
      put("schema", "nextos.manifest.preview.v${OtaV5Version.SCHEMA_VERSION}")
      put("release_count", releases.size)
      put("releases", arr)
    }.toString(2)
  }

  fun formatRedactedAuditSummary(report: PreFlightAuditReport): String {
    val raw =
      buildString {
        appendLine("NextOS Pre-Flight Audit Summary")
        appendLine("Releases: ${report.totalReleases} | Errors: ${report.errorCount} | Warnings: ${report.warningCount} | Pass: ${report.passCount}")
        appendLine("Publish Safe: ${if (report.isPublishSafe) "YES" else "NO"}")
        report.findings.take(25).forEach { f ->
          appendLine("[${f.severity.label}] ${f.targetLabel} (${f.category}): ${f.message}")
        }
      }
    return SecretAndPathLeakGuard.scanAndSanitize(
      input = raw,
      redactInternalPaths = true,
      redactRepoUrls = true,
    ).sanitizedText
  }
}
