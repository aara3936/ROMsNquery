package com.example.data.diagnostics

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class DiagnosticSeverity(val label: String) {
  INFO("INFO"),
  OK("OK"),
  WARN("WARN"),
  ERROR("ERROR"),
}

enum class DiagnosticSource(val label: String) {
  USER_PORTAL("User Portal (/user)"),
  ADMIN_TEST_PHONE("Admin • Test a Phone"),
}

enum class RootCauseVerdict(val code: String, val displayTitle: String) {
  HEALTHY("HEALTHY", "No blocking issue detected"),
  GITHUB_ISSUE("GITHUB_ISSUE", "GitHub / Repo Issue"),
  APP_ISSUE("APP_ISSUE", "App / Client Logic Issue"),
  BOTH("BOTH", "Both GitHub & App Issues"),
  UNKNOWN("UNKNOWN", "Insufficient diagnostic data"),
}

data class DiagnosticLogEntry(
  val id: Long,
  val timestampUtc: String,
  val step: String,
  val method: String = "",
  val url: String = "",
  val authModeMasked: String = "NONE",
  val requestCacheHeaders: String = "",
  val responseCode: Int? = null,
  val responseCacheHeaders: String = "",
  val rateLimitInfo: String = "",
  val durationMs: Long? = null,
  val schemaValid: Boolean? = null,
  val snippet: String = "",
  val failureReason: String = "",
  val severity: DiagnosticSeverity = DiagnosticSeverity.INFO,
  val usedStaleCache: Boolean = false,
  val fromEtagCache304: Boolean = false,
)

data class DiagnosticClassification(
  val verdict: RootCauseVerdict,
  val summaryEn: String,
  val summaryUr: String,
  val reasons: List<String> = emptyList(),
  val recommendedFixes: List<String> = emptyList(),
  val source: DiagnosticSource = DiagnosticSource.USER_PORTAL,
  val repoSummary: String = "",
  val querySummary: String = "",
  val checkedAtUtc: String = "",
)

/**
 * Redacts credentials, GitHub PATs, Gemini API keys, Authorization headers, and caller-supplied
 * secrets so sensitive values can never appear in logs, UI drawers, or copied reports.
 */
object SecretMasker {
  private const val REDACTED = "***"

  private val headerSecretRegex =
    Regex(
      pattern = """(?i)\b(authorization|x-goog-api-key|x-api-key|proxy-authorization)\s*[:=]\s*([^\r\n,;]+)""",
    )
  private val bearerRegex =
    Regex(
      pattern = """(?i)\b(bearer|token)\s+[A-Za-z0-9._\-+/=]{8,}""",
    )
  private val githubTokenRegex =
    Regex(
      pattern = """\b(ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{16,}\b|\bgithub_pat_[A-Za-z0-9_]{20,}\b""",
    )
  private val googleKeyRegex =
    Regex(
      pattern = """\bAIza[0-9A-Za-z_\-]{20,}\b|\bAQ\.[0-9A-Za-z_\-]{20,}\b""",
    )
  private val querySecretRegex =
    Regex(
      pattern = """(?i)([?&](?:key|api_key|apikey|token|access_token|auth|pat)=)([^&#\s]+)""",
    )
  private val emailRegex =
    Regex(
      pattern = """\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b""",
    )
  private val phoneRegex =
    Regex(
      pattern = """(?<!\w)(?:\+?\d[\d\s\-()]{8,16}\d)(?!\w)""",
    )
  private val ipv4Regex =
    Regex(
      pattern = """(?<![\d.])(?:(?:25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)\.){3}(?:25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)(?![\d.])""",
    )
  private val rawGithubUrlRegex =
    Regex(
      pattern = """(https?://raw\.githubusercontent\.com/)([^/\s]+)/([^/\s]+)/""",
      option = RegexOption.IGNORE_CASE,
    )
  private val apiGithubRepoRegex =
    Regex(
      pattern = """(https?://api\.github\.com/repos/)([^/\s]+)/([^/\s]+)""",
      option = RegexOption.IGNORE_CASE,
    )
  private val webGithubRepoRegex =
    Regex(
      pattern = """(https?://github\.com/)([^/\s]+)/([^/\s]+)""",
      option = RegexOption.IGNORE_CASE,
    )

  fun mask(raw: String, explicitSecrets: Collection<String> = emptyList()): String {
    if (raw.isEmpty()) return raw
    var out = raw
    for (secret in explicitSecrets) {
      val trimmed = secret.trim()
      if (trimmed.length >= 4) {
        out = out.replace(trimmed, REDACTED, ignoreCase = true)
      }
    }
    out = querySecretRegex.replace(out) { m -> "${m.groupValues[1]}$REDACTED" }
    out = headerSecretRegex.replace(out) { m -> "${m.groupValues[1]}: $REDACTED" }
    out = bearerRegex.replace(out) { m -> "${m.groupValues[1]} $REDACTED" }
    out = githubTokenRegex.replace(out, REDACTED)
    out = googleKeyRegex.replace(out, REDACTED)
    out = rawGithubUrlRegex.replace(out) { m -> "${m.groupValues[1]}$REDACTED/$REDACTED/" }
    out = apiGithubRepoRegex.replace(out) { m -> "${m.groupValues[1]}$REDACTED/$REDACTED" }
    out = webGithubRepoRegex.replace(out) { m -> "${m.groupValues[1]}$REDACTED/$REDACTED" }
    out = emailRegex.replace(out, REDACTED)
    out = phoneRegex.replace(out) { match ->
      val digitsOnly = match.value.count { it.isDigit() }
      val looksLikeTimestampOrDate =
        Regex("""^\d{4}-\d{2}-\d{2}""").containsMatchIn(match.value) ||
          Regex("""^\d{1,3}\.\d{1,3}\.\d{1,3}""").containsMatchIn(match.value)
      if (digitsOnly in 10..15 && !looksLikeTimestampOrDate) REDACTED else match.value
    }
    out = ipv4Regex.replace(out, REDACTED)
    return out
  }

  fun maskUrl(rawUrl: String, explicitSecrets: Collection<String> = emptyList()): String {
    if (rawUrl.isBlank()) return rawUrl
    return mask(rawUrl, explicitSecrets)
  }

  fun maskRepoSummary(
    owner: String,
    repo: String,
    branch: String,
    dataRoot: String,
    isPrivateOrSensitive: Boolean = true,
  ): String {
    val cleanOwner = if (isPrivateOrSensitive || owner.isBlank()) REDACTED else owner.trim()
    val cleanRepo = if (isPrivateOrSensitive || repo.isBlank()) REDACTED else repo.trim()
    val cleanBranch = branch.trim().ifBlank { "main" }
    val cleanRoot = dataRoot.trim().trim('/')
    return if (cleanRoot.isEmpty()) "$cleanOwner/$cleanRepo@$cleanBranch"
    else "$cleanOwner/$cleanRepo@$cleanBranch ($cleanRoot/)"
  }

  fun maskSnippet(
    raw: String,
    maxLength: Int = 260,
    explicitSecrets: Collection<String> = emptyList(),
  ): String {
    if (raw.isBlank()) return ""
    val collapsed = raw.replace(Regex("""\s+"""), " ").trim()
    val masked = mask(collapsed, explicitSecrets)
    return if (masked.length > maxLength) masked.take(maxLength) + "…" else masked
  }

  fun describeAuthHeader(token: String, label: String = "TOKEN"): String {
    val clean = token.trim()
    if (clean.isEmpty()) return "NONE (public unauthenticated)"
    val kind =
      when {
        clean.startsWith("github_pat_") -> "Fine-grained PAT"
        clean.startsWith("ghp_") -> "Classic PAT"
        else -> label
      }
    return "Authorization: Bearer $REDACTED ($kind, len=${clean.length})"
  }
}

/**
 * Thread-safe bounded ring buffer capturing live OTA fetch, cache, header, validation,
 * and resolution diagnostics. All text fields are masked before storage and again on export.
 */
class OtaDiagnosticLogger(
  private val maxEntries: Int = 150,
) {
  private val lock = Any()
  private var nextId = 1L
  private val buffer = ArrayDeque<DiagnosticLogEntry>()
  @Volatile private var activeSecretsProvider: () -> Collection<String> = { emptyList() }

  private val _logs = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
  val logs: StateFlow<List<DiagnosticLogEntry>> = _logs.asStateFlow()

  private val _classification = MutableStateFlow<DiagnosticClassification?>(null)
  val classification: StateFlow<DiagnosticClassification?> = _classification.asStateFlow()

  fun setSecretsProvider(provider: () -> Collection<String>) {
    activeSecretsProvider = provider
  }

  fun record(
    step: String,
    method: String = "",
    url: String = "",
    authModeMasked: String = "NONE",
    requestCacheHeaders: String = "",
    responseCode: Int? = null,
    responseCacheHeaders: String = "",
    rateLimitInfo: String = "",
    durationMs: Long? = null,
    schemaValid: Boolean? = null,
    snippet: String = "",
    failureReason: String = "",
    severity: DiagnosticSeverity = DiagnosticSeverity.INFO,
    usedStaleCache: Boolean = false,
    fromEtagCache304: Boolean = false,
  ) {
    val secrets = runCatching { activeSecretsProvider() }.getOrDefault(emptyList())
    val entry =
      synchronized(lock) {
        val item =
          DiagnosticLogEntry(
            id = nextId++,
            timestampUtc = nowUtcIso(),
            step = SecretMasker.mask(step, secrets),
            method = method.uppercase(Locale.US),
            url = SecretMasker.maskUrl(url, secrets),
            authModeMasked = SecretMasker.mask(authModeMasked, secrets),
            requestCacheHeaders = SecretMasker.mask(requestCacheHeaders, secrets),
            responseCode = responseCode,
            responseCacheHeaders = SecretMasker.mask(responseCacheHeaders, secrets),
            rateLimitInfo = SecretMasker.mask(rateLimitInfo, secrets),
            durationMs = durationMs,
            schemaValid = schemaValid,
            snippet = SecretMasker.maskSnippet(snippet, maxLength = 260, explicitSecrets = secrets),
            failureReason = SecretMasker.mask(failureReason, secrets),
            severity = severity,
            usedStaleCache = usedStaleCache,
            fromEtagCache304 = fromEtagCache304,
          )
        buffer.addFirst(item)
        while (buffer.size > maxEntries) {
          buffer.removeLast()
        }
        item
      }
    if (entry.id >= 0) {
      publishLogs()
    }
  }

  fun beginRun(source: DiagnosticSource, repoSummary: String, querySummary: String) {
    record(
      step = "RUN_START • ${source.label}",
      snippet = "Repo: $repoSummary | Query: $querySummary",
      severity = DiagnosticSeverity.INFO,
    )
  }

  fun setClassification(classification: DiagnosticClassification) {
    val secrets = runCatching { activeSecretsProvider() }.getOrDefault(emptyList())
    _classification.value =
      classification.copy(
        summaryEn = SecretMasker.mask(classification.summaryEn, secrets),
        summaryUr = SecretMasker.mask(classification.summaryUr, secrets),
        reasons = classification.reasons.map { SecretMasker.mask(it, secrets) },
        recommendedFixes = classification.recommendedFixes.map { SecretMasker.mask(it, secrets) },
        repoSummary = SecretMasker.mask(classification.repoSummary, secrets),
        querySummary = SecretMasker.mask(classification.querySummary, secrets),
      )
  }

  fun clear() {
    synchronized(lock) {
      buffer.clear()
    }
    _logs.value = emptyList()
    _classification.value = null
  }

  fun snapshotEntries(): List<DiagnosticLogEntry> = synchronized(lock) { buffer.toList() }

  fun formatReport(
    classification: DiagnosticClassification? = _classification.value,
    entries: List<DiagnosticLogEntry> = snapshotEntries(),
    extraSecrets: Collection<String> = emptyList(),
  ): String {
    val secrets =
      buildSet {
        addAll(extraSecrets)
        addAll(runCatching { activeSecretsProvider() }.getOrDefault(emptyList()))
      }
    val sb = StringBuilder()
    sb.appendLine("## NextOS Diagnostic Report")
    sb.appendLine("- **Generated (UTC):** ${nowUtcIso()}")
    if (classification != null) {
      sb.appendLine("- **Source:** ${classification.source.label}")
      sb.appendLine("- **Repository:** ${classification.repoSummary}")
      sb.appendLine("- **Query:** ${classification.querySummary}")
      sb.appendLine("- **Verdict:** `${classification.verdict.code}` (${classification.verdict.displayTitle})")
      sb.appendLine("- **Summary (EN):** ${classification.summaryEn}")
      sb.appendLine("- **Summary (UR):** ${classification.summaryUr}")
      if (classification.reasons.isNotEmpty()) {
        sb.appendLine()
        sb.appendLine("### Detected Reasons")
        classification.reasons.forEach { sb.appendLine("- $it") }
      }
      if (classification.recommendedFixes.isNotEmpty()) {
        sb.appendLine()
        sb.appendLine("### Recommended Fixes")
        classification.recommendedFixes.forEach { sb.appendLine("- $it") }
      }
    } else {
      sb.appendLine("- **Verdict:** `UNKNOWN` (Run an update check or phone test first)")
    }

    sb.appendLine()
    sb.appendLine("### Live Check Trace (${entries.size} events, secrets masked)")
    if (entries.isEmpty()) {
      sb.appendLine("_No diagnostic events recorded yet._")
    } else {
      for (entry in entries.take(80)) {
        val statusPart = entry.responseCode?.let { "HTTP $it" } ?: entry.severity.label
        val cacheFlag =
          when {
            entry.usedStaleCache -> " [STALE_CACHE]"
            entry.fromEtagCache304 -> " [304_CACHE_HIT]"
            else -> ""
          }
        val durPart = entry.durationMs?.let { " (${it}ms)" } ?: ""
        sb.appendLine(
          "- `[${entry.timestampUtc}]` **${entry.step}** — $statusPart$cacheFlag$durPart"
        )
        if (entry.url.isNotBlank()) {
          val verb = if (entry.method.isNotBlank()) "${entry.method} " else ""
          sb.appendLine("  - URL: `$verb${entry.url}`")
        }
        if (entry.authModeMasked.isNotBlank() && entry.authModeMasked != "NONE") {
          sb.appendLine("  - Auth: `${entry.authModeMasked}`")
        }
        if (entry.requestCacheHeaders.isNotBlank()) {
          sb.appendLine("  - Req Cache: `${entry.requestCacheHeaders}`")
        }
        if (entry.responseCacheHeaders.isNotBlank()) {
          sb.appendLine("  - Resp Cache: `${entry.responseCacheHeaders}`")
        }
        if (entry.rateLimitInfo.isNotBlank()) {
          sb.appendLine("  - Rate Limit: `${entry.rateLimitInfo}`")
        }
        if (entry.schemaValid != null) {
          sb.appendLine("  - Schema Valid: `${entry.schemaValid}`")
        }
        if (entry.snippet.isNotBlank()) {
          sb.appendLine("  - Snippet: `${entry.snippet}`")
        }
        if (entry.failureReason.isNotBlank()) {
          sb.appendLine("  - Failure: ${entry.failureReason}")
        }
      }
    }
    sb.appendLine()
    sb.appendLine("_Note: Tokens, PATs, Authorization headers, emails, and local API keys are automatically redacted._")
    val masked = SecretMasker.mask(sb.toString(), secrets)
    return com.example.data.security.SecretAndPathLeakGuard
      .scanAndSanitize(
        input = masked,
        redactInternalPaths = false,
        redactRepoUrls = true,
        explicitSecrets = secrets,
      )
      .sanitizedText
  }

  private fun publishLogs() {
    val copy = synchronized(lock) { buffer.toList() }
    _logs.value = copy
  }

  companion object {
    fun nowUtcIso(): String =
      SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
      }.format(Date())
  }
}
