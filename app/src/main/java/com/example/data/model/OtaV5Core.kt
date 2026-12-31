package com.example.data.model

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Single source of truth for unified v5 app versioning, internal schema versioning,
 * cache migration versioning, and external release labels.
 */
object OtaV5Version {
  // NextOS clean external version scheme: SemVer 1.2.0-canary.1, internal build 120.
  const val MAJOR_VERSION: Int = 1
  const val SERVICE_PACK: Int = 2
  const val SERVICE_PACK_LABEL: String = "SP2"
  const val APP_VERSION_NAME: String = "1.2.0-canary.1"
  const val SHORT_DISPLAY_VERSION: String = "1.2 Canary 1"
  const val CHANNEL_LABEL: String = "Canary"
  const val APP_VERSION_CODE: Int = 120
  const val DISPLAY_VERSION: String = APP_VERSION_NAME
  const val RELEASE_LABEL: String = DISPLAY_VERSION
  const val OFFICIAL_RELEASE_SHA256: String =
    "f6439402ab78d9613b3da41a7b98cf0218ec2b801afa84b530e381a77282e076"
  const val SCHEMA_VERSION: Int = 5
  const val CACHE_SCHEMA_VERSION: Int = 5
  const val LEGACY_MAX_CACHE_VERSION: Int = 4

  const val SCHEMA_ID_MANIFEST: String = "nextos.manifest.v5"
  const val SCHEMA_ID_REGISTRY: String = "nextos.registry.v5"
  const val SCHEMA_ID_ACCESS: String = "nextos.access.v5"
  const val SCHEMA_ID_HISTORY: String = "nextos.history.v5"

  const val MAX_DIAGNOSTIC_LOG_ENTRIES: Int = 150
  const val MAX_ETAG_CACHE_ENTRIES: Int = 64
  const val MAX_DOWNLOAD_HISTORY_PER_CHANNEL: Int = 20

  fun formatReleaseVersion(
    major: Int = MAJOR_VERSION,
    minor: Int = SERVICE_PACK,
    patch: Int = 0,
    channel: String = "canary",
    preBuild: Int? = 1,
  ): String {
    val base = "${major.coerceAtLeast(0)}.${minor.coerceAtLeast(0)}.${patch.coerceAtLeast(0)}"
    val cleanChannel = channel.trim().lowercase(Locale.ROOT)
    return if (cleanChannel.isBlank() || cleanChannel == "stable") {
      base
    } else if (preBuild != null && preBuild > 0) {
      "$base-$cleanChannel.$preBuild"
    } else {
      "$base-$cleanChannel"
    }
  }

  fun formatServicePackVersion(major: Int = MAJOR_VERSION, servicePack: Int = SERVICE_PACK): String {
    val safeMajor = major.coerceAtLeast(1)
    val safeSp = servicePack.coerceAtLeast(0)
    return if (safeSp == 0) "$safeMajor.0" else "$safeMajor.SP${safeSp.toString().padStart(2, '0')}"
  }

  fun computeVersionCode(major: Int = MAJOR_VERSION, servicePack: Int = SERVICE_PACK): Int =
    major.coerceAtLeast(1) * 100 + servicePack.coerceIn(0, 99)
}

/**
 * Explicit 4-stage lifecycle state machine for Early Access and Closed Beta tracks.
 * Eliminates conflicting combinations of enabled/published/locked/accepting flags.
 */
enum class BetaLifecycleStage(val label: String, val shortLabel: String) {
  DRAFT_OPEN("Draft / Applications Open", "Open"),
  REVIEW_SELECT("Review & Select", "Review"),
  PUBLISHED("Published", "Live"),
  PAUSED_ARCHIVED("Paused / Archived", "Paused");

  fun allowedNextStages(): Set<BetaLifecycleStage> =
    when (this) {
      DRAFT_OPEN -> setOf(REVIEW_SELECT, PUBLISHED, PAUSED_ARCHIVED)
      REVIEW_SELECT -> setOf(DRAFT_OPEN, PUBLISHED, PAUSED_ARCHIVED)
      PUBLISHED -> setOf(REVIEW_SELECT, PAUSED_ARCHIVED)
      PAUSED_ARCHIVED -> setOf(DRAFT_OPEN, REVIEW_SELECT)
    }

  companion object {
    fun inferFromTrackControl(control: TrackControlState): BetaLifecycleStage =
      when {
        !control.closedBetaEnabled -> PAUSED_ARCHIVED
        control.closedBetaPublished && !control.closedBetaLocked -> PUBLISHED
        control.acceptingApplications -> DRAFT_OPEN
        control.closedBetaLocked -> REVIEW_SELECT
        else -> PAUSED_ARCHIVED
      }

    fun applyTransition(
      control: TrackControlState,
      target: BetaLifecycleStage,
      openAccessMode: Boolean = control.closedBetaOpenMode,
    ): TrackControlState =
      when (target) {
        DRAFT_OPEN ->
          control.copy(
            closedBetaEnabled = true,
            closedBetaPublished = false,
            closedBetaLocked = true,
            acceptingApplications = true,
            closedBetaOpenMode = openAccessMode,
          )
        REVIEW_SELECT ->
          control.copy(
            closedBetaEnabled = true,
            closedBetaPublished = false,
            closedBetaLocked = true,
            acceptingApplications = false,
            closedBetaOpenMode = openAccessMode,
          )
        PUBLISHED ->
          control.copy(
            closedBetaEnabled = true,
            closedBetaPublished = true,
            closedBetaLocked = false,
            acceptingApplications = if (openAccessMode) false else control.acceptingApplications,
            closedBetaOpenMode = openAccessMode,
          )
        PAUSED_ARCHIVED ->
          control.copy(
            closedBetaEnabled = false,
            closedBetaPublished = false,
            closedBetaLocked = true,
            acceptingApplications = false,
          )
      }
  }
}

/**
 * Structured fetch outcome distinguishing normal responses, cache hits, stale fallbacks,
 * private-repo 404s, rate limits, and schema errors without leaking internal details to users.
 */
sealed class FetchOutcome<out T> {
  data class Success<T>(val data: T, val fromNetwork: Boolean = true, val etag: String? = null) :
    FetchOutcome<T>()

  data class CacheHit304<T>(val data: T, val etag: String? = null) : FetchOutcome<T>()

  data class StaleFallback<T>(val data: T, val reasonUserSafe: String) : FetchOutcome<T>()

  data class PrivateRepo404(val pathMasked: String = "", val userSafeMessage: String) :
    FetchOutcome<Nothing>()

  data class RateLimited(val retryAfterSeconds: Long? = null, val userSafeMessage: String) :
    FetchOutcome<Nothing>()

  data class NotFound(val userSafeMessage: String) : FetchOutcome<Nothing>()

  data class SchemaInvalid(val errors: List<String>) : FetchOutcome<Nothing>()

  data class NetworkError(val userSafeMessage: String, val httpCode: Int? = null) :
    FetchOutcome<Nothing>()

  val isUsableOffline: Boolean
    get() = this is Success || this is CacheHit304 || this is StaleFallback
}

/**
 * Standardized regional normalization, alias resolution, and deterministic fallback precedence.
 * Precedence order:
 * 1) Exact region code match
 * 2) Normalized alias match (e.g., "row"/"ww"/"gl" -> "global", "india" -> "in")
 * 3) Global fallback (when allowGlobalFallback is true)
 */
object RegionalRoutingPolicy {
  private val aliasToCanonical =
    mapOf(
      "gl" to "global",
      "row" to "global",
      "ww" to "global",
      "world" to "global",
      "intl" to "global",
      "international" to "global",
      "global" to "global",
      "india" to "in",
      "in" to "in",
      "pakistan" to "pk",
      "pk" to "pk",
      "europe" to "eu",
      "eea" to "eu",
      "eu" to "eu",
      "indonesia" to "id",
      "id" to "id",
      "turkey" to "tr",
      "tr" to "tr",
      "russia" to "ru",
      "ru" to "ru",
      "taiwan" to "tw",
      "tw" to "tw",
      "korea" to "kr",
      "kr" to "kr",
      "japan" to "jp",
      "jp" to "jp",
      "brazil" to "br",
      "br" to "br",
      "mexico" to "mx",
      "mx" to "mx",
      "philippines" to "ph",
      "ph" to "ph",
      "thailand" to "th",
      "th" to "th",
      "vietnam" to "vn",
      "vn" to "vn",
      "mea" to "mea",
      "mena" to "mea",
    )

  fun normalizeRegion(raw: String): String {
    val clean = raw.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9_-]"), "")
    return aliasToCanonical[clean] ?: clean
  }

  fun fallbackChain(requestedRegion: String, availableRegions: Collection<String>): List<String> {
    val exact = requestedRegion.trim().lowercase(Locale.US)
    val canonical = normalizeRegion(requestedRegion)
    val availableNorm = availableRegions.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()

    return buildList {
      if (exact.isNotEmpty() && exact in availableNorm) add(exact)
      if (canonical.isNotEmpty() && canonical in availableNorm && canonical !in this) add(canonical)
      // Support repos using "gl" instead of "global"
      if (canonical == "global" && "gl" in availableNorm && "gl" !in this) add("gl")
      if (canonical != "global") {
        if ("global" in availableNorm && "global" !in this) add("global")
        if ("gl" in availableNorm && "gl" !in this) add("gl")
      }
      if (isEmpty() && canonical.isNotEmpty()) add(canonical)
    }
  }

  enum class MatchTier {
    EXACT,
    NORMALIZED_ALIAS,
    GLOBAL_FALLBACK,
    NONE,
  }

  data class RegionalMatchResult(
    val requestedRegion: String,
    val resolvedRegion: String,
    val tier: MatchTier,
  )

  fun resolveRegionMatch(
    requestedRegion: String,
    availableRegions: Collection<String>,
  ): RegionalMatchResult {
    val exact = requestedRegion.trim().lowercase(Locale.US)
    val canonical = normalizeRegion(requestedRegion)
    val availableLower = availableRegions.map { it.trim().lowercase(Locale.US) }.toSet()

    return when {
      exact.isNotEmpty() && exact in availableLower ->
        RegionalMatchResult(exact, exact, MatchTier.EXACT)
      canonical.isNotEmpty() && canonical in availableLower ->
        RegionalMatchResult(exact, canonical, MatchTier.NORMALIZED_ALIAS)
      canonical == "global" && "gl" in availableLower ->
        RegionalMatchResult(exact, "gl", MatchTier.NORMALIZED_ALIAS)
      "global" in availableLower ->
        RegionalMatchResult(exact, "global", MatchTier.GLOBAL_FALLBACK)
      "gl" in availableLower ->
        RegionalMatchResult(exact, "gl", MatchTier.GLOBAL_FALLBACK)
      else ->
        RegionalMatchResult(exact, canonical.ifBlank { exact }, MatchTier.NONE)
    }
  }
}

/**
 * Memoized index over an immutable list of [OtaRelease] objects so UI queries filter by
 * device, region, channel, or status in O(1) lookup without re-scanning large manifest trees.
 */
class OtaIndexedQueryEngine(
  val releases: List<OtaRelease>,
) {
  private val byDevice: Map<String, List<OtaRelease>>
  private val byRegion: Map<String, List<OtaRelease>>
  private val byDeviceAndRegion: Map<Pair<String, String>, List<OtaRelease>>
  private val byChannel: Map<ReleaseChannel, List<OtaRelease>>
  private val byStatus: Map<ReleaseStatus, List<OtaRelease>>

  init {
    byDevice = releases.groupBy { it.device.trim().lowercase(Locale.US) }
    byRegion = releases.groupBy { RegionalRoutingPolicy.normalizeRegion(it.region) }
    byDeviceAndRegion =
      releases.groupBy {
        it.device.trim().lowercase(Locale.US) to RegionalRoutingPolicy.normalizeRegion(it.region)
      }
    byChannel = releases.groupBy { it.channel }
    byStatus = releases.groupBy { it.status }
  }

  fun query(
    device: String? = null,
    region: String? = null,
    channel: ReleaseChannel? = null,
    status: ReleaseStatus? = null,
  ): List<OtaRelease> {
    val devKey = device?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() && it != "all" }
    val regKey =
      region?.trim()?.takeIf { it.isNotEmpty() && !it.equals("all", ignoreCase = true) }?.let {
        RegionalRoutingPolicy.normalizeRegion(it)
      }

    val base: List<OtaRelease> =
      when {
        devKey != null && regKey != null -> byDeviceAndRegion[devKey to regKey].orEmpty()
        devKey != null -> byDevice[devKey].orEmpty()
        regKey != null -> byRegion[regKey].orEmpty()
        channel != null -> byChannel[channel].orEmpty()
        status != null -> byStatus[status].orEmpty()
        else -> releases
      }

    if (base.isEmpty()) return emptyList()
    return base.filter { rel ->
      (channel == null || rel.channel == channel) && (status == null || rel.status == status)
    }
  }

  fun countByChannel(): Map<ReleaseChannel, Int> = byChannel.mapValues { it.value.size }

  fun countByStatus(): Map<ReleaseStatus, Int> = byStatus.mapValues { it.value.size }
}

/**
 * Thread-safe idempotency guard protecting publish, push, and permanent-delete actions
 * against duplicate clicks and overlapping async writes.
 */
class ActionIdempotencyGuard(
  private val cooldownMillis: Long = 1_500L,
  private val clock: () -> Long = { System.currentTimeMillis() },
) {
  private val activeKeys = ConcurrentHashMap<String, Long>()
  private val completedKeys = ConcurrentHashMap<String, Long>()

  fun tryAcquire(actionKey: String): Boolean {
    val now = clock()
    val clean = actionKey.trim().lowercase(Locale.US)
    if (clean.isEmpty()) return false
    val lastCompleted = completedKeys[clean]
    if (lastCompleted != null && now - lastCompleted < cooldownMillis) {
      return false
    }
    return activeKeys.putIfAbsent(clean, now) == null
  }

  fun release(actionKey: String, markCompleted: Boolean = true) {
    val clean = actionKey.trim().lowercase(Locale.US)
    activeKeys.remove(clean)
    if (markCompleted) {
      completedKeys[clean] = clock()
      // Keep bounded memory footprint
      if (completedKeys.size > 100) {
        val cutoff = clock() - cooldownMillis * 4
        completedKeys.entries.removeIf { it.value < cutoff }
      }
    }
  }

  fun isInFlight(actionKey: String): Boolean =
    activeKeys.containsKey(actionKey.trim().lowercase(Locale.US))
}

/**
 * Exponential backoff calculator for transient HTTP 429 / 5xx retries.
 */
object SyncBackoffPolicy {
  fun delayMillisForAttempt(
    attemptIndex: Int,
    retryAfterSeconds: Long? = null,
    baseDelayMs: Long = 400L,
    maxDelayMs: Long = 4_000L,
  ): Long {
    if (retryAfterSeconds != null && retryAfterSeconds > 0) {
      return (retryAfterSeconds * 1_000L).coerceAtMost(maxDelayMs)
    }
    val multiplier = 1L shl attemptIndex.coerceIn(0, 4)
    return (baseDelayMs * multiplier).coerceAtMost(maxDelayMs)
  }

  fun isRetryableStatus(httpCode: Int): Boolean =
    httpCode == 429 || httpCode == 502 || httpCode == 503 || httpCode == 504
}
