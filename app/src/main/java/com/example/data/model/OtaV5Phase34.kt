package com.example.data.model

import com.example.data.security.SecretAndPathLeakGuard
import com.example.util.Formatters
import java.net.URI
import java.util.Locale
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single validated, frozen v5 runtime configuration consolidating timeouts, cache caps,
 * payload bounds, and security policy flags across User, Admin, and Developer portals.
 *
 * Replaces scattered per-screen flags and ad-hoc network defaults.
 */
data class OtaV5RuntimeConfig(
  val schemaVersion: Int = OtaV5Version.SCHEMA_VERSION,
  val connectTimeoutSeconds: Long = 15L,
  val readTimeoutSeconds: Long = 30L,
  val writeTimeoutSeconds: Long = 30L,
  val maxEtagCacheEntries: Int = OtaV5Version.MAX_ETAG_CACHE_ENTRIES,
  val maxDiagnosticLogEntries: Int = OtaV5Version.MAX_DIAGNOSTIC_LOG_ENTRIES,
  val maxDownloadHistoryPerChannel: Int = OtaV5Version.MAX_DOWNLOAD_HISTORY_PER_CHANNEL,
  val maxPurgeReceiptsRetained: Int = 25,
  val maxJsonPayloadBytes: Int = 2_097_152,
  val maxRetryAttempts: Int = 2,
  val enforceHttpsForDownloads: Boolean = true,
  val allowPatInUserReads: Boolean = false,
  val blockSecretsOnPublish: Boolean = true,
  val blockInternalPathsOnPublicExport: Boolean = true,
  val defaultAmbientLightEnabled: Boolean = false,
) {
  data class ConfigValidationResult(
    val isValid: Boolean,
    val quarantined: Boolean,
    val errors: List<String>,
    val effectiveConfig: OtaV5RuntimeConfig,
  ) {
    val statusSummary: String
      get() =
        if (isValid) "v${effectiveConfig.schemaVersion} runtime config verified & frozen."
        else "Config quarantined (${errors.size} issue(s)); reverted to safe v${effectiveConfig.schemaVersion} defaults."
  }

  /**
   * Validates bounds and invariants. If malformed or conflicting, returns a quarantined
   * result using safe frozen defaults rather than mutating live release state.
   */
  fun validate(): ConfigValidationResult {
    val errors = buildList {
      if (schemaVersion != OtaV5Version.SCHEMA_VERSION) {
        add("schemaVersion must equal ${OtaV5Version.SCHEMA_VERSION} (got $schemaVersion)")
      }
      if (connectTimeoutSeconds !in 5L..60L) {
        add("connectTimeoutSeconds out of range [5..60]")
      }
      if (readTimeoutSeconds !in 5L..120L) {
        add("readTimeoutSeconds out of range [5..120]")
      }
      if (writeTimeoutSeconds !in 5L..120L) {
        add("writeTimeoutSeconds out of range [5..120]")
      }
      if (maxEtagCacheEntries !in 8..256) {
        add("maxEtagCacheEntries out of range [8..256]")
      }
      if (maxDiagnosticLogEntries !in 20..500) {
        add("maxDiagnosticLogEntries out of range [20..500]")
      }
      if (maxDownloadHistoryPerChannel !in 5..50) {
        add("maxDownloadHistoryPerChannel out of range [5..50]")
      }
      if (maxPurgeReceiptsRetained !in 5..100) {
        add("maxPurgeReceiptsRetained out of range [5..100]")
      }
      if (maxJsonPayloadBytes !in 65_536..10_485_760) {
        add("maxJsonPayloadBytes out of range [64KB..10MB]")
      }
      if (maxRetryAttempts !in 0..4) {
        add("maxRetryAttempts out of range [0..4]")
      }
      if (allowPatInUserReads) {
        add("allowPatInUserReads must remain false in locked builds (PAT-free /user policy)")
      }
      if (!enforceHttpsForDownloads) {
        add("enforceHttpsForDownloads must remain true in locked builds")
      }
      if (!blockSecretsOnPublish) {
        add("blockSecretsOnPublish must remain true in locked builds")
      }
    }
    return if (errors.isEmpty()) {
      ConfigValidationResult(
        isValid = true,
        quarantined = false,
        errors = emptyList(),
        effectiveConfig = this,
      )
    } else {
      ConfigValidationResult(
        isValid = false,
        quarantined = true,
        errors = errors,
        effectiveConfig = FROZEN_DEFAULT,
      )
    }
  }

  companion object {
    val FROZEN_DEFAULT: OtaV5RuntimeConfig = OtaV5RuntimeConfig()
  }
}

/**
 * Cache-invalidation directive emitted on permanent remote purge so memory caches,
 * local storage, drafts, and stale session bindings for deleted items cannot resurrect.
 */
data class PurgeDirective(
  val purgeEpoch: Long,
  val purgedDeviceCodes: Set<String> = emptySet(),
  val purgedRegionCodes: Set<String> = emptySet(),
  val purgedManifestPaths: Set<String> = emptySet(),
  val issuedAtUtc: String = "",
)

/**
 * Admin-only redacted receipt recording a permanent purge without storing secrets,
 * tokens, emails, personal names, or raw internal repository paths.
 */
data class PurgeReceipt(
  val receiptId: String,
  val entityKind: String,
  val targetLabel: String,
  val remotePurgeStatus: String,
  val purgeEpoch: Long,
  val clearedLocalSlices: List<String>,
  val timestampUtc: String,
) {
  companion object {
    fun createRedacted(
      entityKind: String,
      targetLabel: String,
      remotePurgeStatus: String,
      purgeEpoch: Long,
      clearedLocalSlices: List<String>,
      timestampUtc: String,
    ): PurgeReceipt {
      val safeTarget =
        SecretAndPathLeakGuard.scanAndSanitize(
          input = targetLabel.trim(),
          redactInternalPaths = true,
          redactRepoUrls = true,
        ).sanitizedText.take(80)
      val safeStatus =
        SecretAndPathLeakGuard.scanAndSanitize(
          input = remotePurgeStatus.trim(),
          redactInternalPaths = true,
          redactRepoUrls = true,
        ).sanitizedText.take(120)
      return PurgeReceipt(
        receiptId = "prg_${UUID.randomUUID().toString().replace("-", "").take(10)}",
        entityKind = entityKind.trim().uppercase(Locale.US),
        targetLabel = safeTarget.ifBlank { "[item]" },
        remotePurgeStatus = safeStatus.ifBlank { "Recorded" },
        purgeEpoch = purgeEpoch,
        clearedLocalSlices = clearedLocalSlices.distinct().take(10),
        timestampUtc = timestampUtc,
      )
    }
  }
}

/**
 * Single canonical v5 sync contract bridging Developer, Admin, and User portals so
 * channel states, region availability, Beta gates, and purges converge atomically.
 */
data class OtaV5SyncContract(
  val schemaVersion: Int = OtaV5Version.SCHEMA_VERSION,
  val purgeEpoch: Long = 0L,
  val activeDeviceCodes: Set<String> = emptySet(),
  val activeRegionCodes: Set<String> = emptySet(),
  val trackControls: List<TrackControlState> = emptyList(),
  val tombstoneIds: Set<String> = emptySet(),
  val isReadOnlyAdminMode: Boolean = true,
  val userDownloadsRequirePat: Boolean = false,
  val autoPromotionReleasesCount: Int = 0,
  val activePromotionModes: Set<String> = emptySet(),
) {
  fun isEntityPurged(entityType: DeletedEntityType, identifier: String): Boolean {
    val clean = identifier.trim().lowercase(Locale.US)
    if (clean.isEmpty()) return false
    return "${entityType.wireValue}:$clean" in tombstoneIds
  }

  fun isRegionAvailableForUsers(regionCode: String): Boolean {
    val clean = regionCode.trim().lowercase(Locale.US)
    if (clean.isEmpty()) return false
    if (isEntityPurged(DeletedEntityType.REGION, clean)) return false
    return activeRegionCodes.isEmpty() || clean in activeRegionCodes
  }

  fun isDeviceAvailableForUsers(deviceCode: String): Boolean {
    val clean = deviceCode.trim().lowercase(Locale.US)
    if (clean.isEmpty()) return false
    if (isEntityPurged(DeletedEntityType.DEVICE, clean)) return false
    return activeDeviceCodes.isEmpty() || clean in activeDeviceCodes
  }
}

/**
 * Defensive JSON & HTTPS origin guard hardening parsing against oversized payloads,
 * prototype-pollution keys (__proto__, constructor, prototype), and unsafe endpoints.
 */
object SafeJsonGuard {
  private val FORBIDDEN_KEYS = setOf("__proto__", "constructor", "prototype")
  private val ALLOWED_REMOTE_HOSTS_SUFFIXES =
    listOf(
      "github.com",
      "githubusercontent.com",
      "github.io",
      "googleapis.com",
      "sourceforge.net",
      "pixeldrain.com",
      "mediafire.com",
      "archive.org",
    )

  data class PayloadCheckResult(
    val isSafe: Boolean,
    val reason: String? = null,
  )

  fun validatePayload(
    rawJson: String,
    maxBytes: Int = OtaV5RuntimeConfig.FROZEN_DEFAULT.maxJsonPayloadBytes,
  ): PayloadCheckResult {
    val byteLength = rawJson.toByteArray(Charsets.UTF_8).size
    if (byteLength > maxBytes) {
      return PayloadCheckResult(
        isSafe = false,
        reason = "Payload exceeds safety cap (${byteLength} > ${maxBytes} bytes).",
      )
    }
    val trimmed = rawJson.trimStart('\uFEFF').trim()
    if (trimmed.isEmpty()) {
      return PayloadCheckResult(isSafe = true)
    }
    return try {
      when {
        trimmed.startsWith("{") -> {
          val foundKey = findForbiddenKey(JSONObject(trimmed), depth = 0)
          if (foundKey != null) {
            PayloadCheckResult(false, "Rejected unsafe JSON key '$foundKey'.")
          } else {
            PayloadCheckResult(true)
          }
        }
        trimmed.startsWith("[") -> {
          val foundKey = findForbiddenKeyInArray(JSONArray(trimmed), depth = 0)
          if (foundKey != null) {
            PayloadCheckResult(false, "Rejected unsafe JSON key '$foundKey'.")
          } else {
            PayloadCheckResult(true)
          }
        }
        else -> PayloadCheckResult(false, "Payload must start with '{' or '['.")
      }
    } catch (e: Exception) {
      PayloadCheckResult(false, "Malformed JSON rejected by safety guard.")
    }
  }

  private fun findForbiddenKey(obj: JSONObject, depth: Int): String? {
    if (depth > 24) return "excessive_nesting_depth"
    val keys = obj.keys()
    while (keys.hasNext()) {
      val key = keys.next()
      val lower = key.trim().lowercase(Locale.US)
      if (lower in FORBIDDEN_KEYS) return lower
      val child = obj.opt(key)
      when (child) {
        is JSONObject -> findForbiddenKey(child, depth + 1)?.let { return it }
        is JSONArray -> findForbiddenKeyInArray(child, depth + 1)?.let { return it }
      }
    }
    return null
  }

  private fun findForbiddenKeyInArray(arr: JSONArray, depth: Int): String? {
    if (depth > 24) return "excessive_nesting_depth"
    for (i in 0 until arr.length()) {
      val item = arr.opt(i)
      when (item) {
        is JSONObject -> findForbiddenKey(item, depth + 1)?.let { return it }
        is JSONArray -> findForbiddenKeyInArray(item, depth + 1)?.let { return it }
      }
    }
    return null
  }

  fun isSafeHttpsUrl(
    rawUrl: String,
    allowLocalhostForTests: Boolean = false,
  ): Boolean {
    val clean = rawUrl.trim()
    if (clean.isEmpty()) return false
    return runCatching {
      val uri = URI(clean)
      val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
      val host = uri.host?.lowercase(Locale.US).orEmpty()
      if (host.isEmpty()) return@runCatching false
      if (allowLocalhostForTests && (host == "localhost" || host == "127.0.0.1")) {
        return@runCatching scheme == "http" || scheme == "https"
      }
      scheme == "https" && uri.userInfo.isNullOrEmpty()
    }.getOrDefault(false)
  }

  fun isTrustedGitHubOrigin(rawUrl: String): Boolean {
    val clean = rawUrl.trim()
    return runCatching {
      val uri = URI(clean)
      val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
      val host = uri.host?.lowercase(Locale.US).orEmpty()
      scheme == "https" &&
        uri.userInfo.isNullOrEmpty() &&
        (host == "api.github.com" || host == "raw.githubusercontent.com" || host == "github.com")
    }.getOrDefault(false)
  }

  fun isKnownReleaseHost(rawUrl: String): Boolean =
    runCatching {
      val host = URI(rawUrl.trim()).host?.lowercase(Locale.US).orEmpty()
      ALLOWED_REMOTE_HOSTS_SUFFIXES.any { suffix -> host == suffix || host.endsWith(".$suffix") }
    }.getOrDefault(false)
}

/**
 * Fail-closed pre-publish / pre-export gate blocking tokens, API keys, private repo URLs,
 * internal paths (for public exports), insecure URLs, and invalid SHA-256 digests.
 *
 * Strictly scoped to publish & export paths — never blocks PAT-free public /user downloads.
 */
object FailClosedIntegrityGate {
  data class GateResult(
    val allowed: Boolean,
    val blockers: List<String>,
    val warnings: List<String> = emptyList(),
  ) {
    val summary: String
      get() =
        if (allowed) "Integrity & leak gate passed."
        else "Blocked by integrity gate: ${blockers.joinToString("; ")}"
  }

  fun checkReleasePublish(
    jsonContent: String,
    releases: List<OtaRelease>,
    explicitSecrets: Collection<String> = emptyList(),
    enforceHttps: Boolean = true,
  ): GateResult {
    val blockers = mutableListOf<String>()
    val warnings = mutableListOf<String>()

    val jsonSafety = SafeJsonGuard.validatePayload(jsonContent)
    if (!jsonSafety.isSafe) {
      blockers += jsonSafety.reason ?: "Payload failed JSON safety guard."
    }

    val leakReport =
      SecretAndPathLeakGuard.scanAndSanitize(
        input = jsonContent,
        redactInternalPaths = false,
        redactRepoUrls = false,
        explicitSecrets = explicitSecrets,
      )
    val secretFindings =
      leakReport.findings.filter {
        it.kind == SecretAndPathLeakGuard.LeakKind.TOKEN_OR_KEY ||
          it.kind == SecretAndPathLeakGuard.LeakKind.AUTH_HEADER ||
          it.kind == SecretAndPathLeakGuard.LeakKind.EMAIL
      }
    if (secretFindings.isNotEmpty()) {
      blockers +=
        "Secret/credential leak detected: " +
          secretFindings.joinToString(", ") { "${it.kind.label} (${it.count})" }
    }

    releases.forEach { rel ->
      val label = rel.releaseId.ifBlank { "${rel.device}/${rel.region}" }
      if (rel.url.isNotBlank()) {
        if (enforceHttps && !SafeJsonGuard.isSafeHttpsUrl(rel.url)) {
          blockers += "$label: download URL must use HTTPS without embedded credentials."
        } else if (!Formatters.isValidHttpUrl(rel.url)) {
          blockers += "$label: invalid download URL."
        }
      }
      if (rel.sha256.isNotBlank()) {
        if (!Formatters.isValidSha256(rel.sha256) || Formatters.isEmptyFileSha256(rel.sha256)) {
          blockers += "$label: invalid or empty-file SHA-256 checksum."
        }
      } else if (rel.status == ReleaseStatus.ACTIVE && !rel.halted) {
        blockers += "$label: active release requires a valid 64-char SHA-256 checksum."
      }
      if (rel.url.isNotBlank() && !SafeJsonGuard.isKnownReleaseHost(rel.url)) {
        warnings += "$label: download host is outside standard release mirrors."
      }
      val pipeline = rel.promotionPipeline
      if (pipeline != null && pipeline.enabled) {
        if (pipeline.steps.isEmpty()) {
          blockers += "$label: enabled auto-promotion pipeline must define at least one stage step."
        } else {
          pipeline.steps.forEachIndexed { idx, step ->
            if (step.slab.startPercent !in 0..100 || step.slab.endPercent !in step.slab.startPercent..100 || step.slab.endPercent <= step.slab.startPercent) {
              blockers += "$label: pipeline step ${idx + 1} has invalid rollout bounds (${step.slab.startPercent}-${step.slab.endPercent}%)."
            }
            if (step.offsetHours < 0) {
              blockers += "$label: pipeline step ${idx + 1} cannot have a negative hour offset."
            }
          }
        }
      }
    }

    return GateResult(
      allowed = blockers.isEmpty(),
      blockers = blockers,
      warnings = warnings,
    )
  }

  fun checkPublicExport(
    content: String,
    explicitSecrets: Collection<String> = emptyList(),
  ): GateResult {
    val report =
      SecretAndPathLeakGuard.scanAndSanitize(
        input = content,
        redactInternalPaths = true,
        redactRepoUrls = true,
        explicitSecrets = explicitSecrets,
      )
    return if (report.isClean) {
      GateResult(allowed = true, blockers = emptyList())
    } else {
      GateResult(
        allowed = false,
        blockers = report.findings.map { "${it.kind.label} (${it.count})" },
      )
    }
  }
}

/**
 * Generates an export-safe, redacted diagnostic bundle containing strictly schema/revision
 * metadata, state-machine snapshots, purge epoch, and sanitized error codes.
 */
object RedactedDiagnosticBundle {
  fun buildJson(
    configResult: OtaV5RuntimeConfig.ConfigValidationResult,
    purgeEpoch: Long,
    isReadOnlyAdminMode: Boolean,
    deviceCount: Int,
    activeRegionCount: Int,
    tombstoneCount: Int,
    betaStageCounts: Map<BetaLifecycleStage, Int>,
    recentPurgeReceipts: List<PurgeReceipt>,
    sanitizedErrorCodes: List<String>,
    explicitSecrets: Collection<String> = emptyList(),
  ): String {
    val stageObj = JSONObject()
    BetaLifecycleStage.entries.forEach { stage ->
      stageObj.put(stage.name.lowercase(Locale.US), betaStageCounts[stage] ?: 0)
    }
    val receiptsArr = JSONArray()
    recentPurgeReceipts.take(10).forEach { r ->
      receiptsArr.put(
        JSONObject().apply {
          put("receipt_id", r.receiptId)
          put("entity_kind", r.entityKind)
          put("remote_status", r.remotePurgeStatus)
          put("purge_epoch", r.purgeEpoch)
          put("cleared_slices", JSONArray(r.clearedLocalSlices))
          put("timestamp_utc", r.timestampUtc)
        }
      )
    }
    val codesArr = JSONArray()
    sanitizedErrorCodes.takeLast(20).forEach { code ->
      val clean =
        SecretAndPathLeakGuard.scanAndSanitize(
          input = code,
          redactInternalPaths = true,
          redactRepoUrls = true,
          explicitSecrets = explicitSecrets,
        ).sanitizedText.take(64)
      if (clean.isNotBlank()) codesArr.put(clean)
    }
    val root =
      JSONObject().apply {
        put("bundle_schema", "nextos.diagnostic_bundle.v5")
        put("app_version", OtaV5Version.APP_VERSION_NAME)
        put("schema_version", OtaV5Version.SCHEMA_VERSION)
        put("release_label", OtaV5Version.RELEASE_LABEL)
        put("runtime_config_valid", configResult.isValid)
        put("runtime_config_quarantined", configResult.quarantined)
        put("purge_epoch", purgeEpoch)
        put("admin_read_only_mode", isReadOnlyAdminMode)
        put("user_downloads_require_pat", false)
        put("device_count", deviceCount)
        put("active_region_count", activeRegionCount)
        put("tombstone_count", tombstoneCount)
        put("beta_lifecycle_snapshot", stageObj)
        put("recent_purge_receipts", receiptsArr)
        put("sanitized_error_codes", codesArr)
      }
    return SecretAndPathLeakGuard.scanAndSanitize(
      input = root.toString(2),
      redactInternalPaths = true,
      redactRepoUrls = true,
      explicitSecrets = explicitSecrets,
    ).sanitizedText
  }
}
