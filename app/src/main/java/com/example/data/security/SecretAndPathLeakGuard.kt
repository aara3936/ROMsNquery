package com.example.data.security

/**
 * Scans and sanitizes text exports, diagnostics, READMEs, and static portal payloads so
 * credentials, emails, personal identifiers, private repository URLs, and internal paths
 * cannot leak accidentally.
 */
object SecretAndPathLeakGuard {
  private const val REDACTED = "[REDACTED]"

  enum class LeakKind(val label: String) {
    TOKEN_OR_KEY("Token / API key"),
    EMAIL("Email address"),
    PRIVATE_REPO_URL("Private repository URL"),
    INTERNAL_PATH("Internal manifest path"),
    AUTH_HEADER("Authorization header"),
    PHONE_NUMBER("Phone number"),
    IP_ADDRESS("IP address"),
  }

  data class LeakFinding(
    val kind: LeakKind,
    val count: Int,
  )

  data class LeakScanReport(
    val findings: List<LeakFinding>,
    val sanitizedText: String,
  ) {
    val isClean: Boolean
      get() = findings.isEmpty()

    val summaryLine: String
      get() =
        if (isClean) "No secrets, emails, private repo URLs, or internal paths detected."
        else "Redacted: " + findings.joinToString(", ") { "${it.kind.label} (${it.count})" }
  }

  private val tokenPatterns =
    listOf(
      Regex("""\b(ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{16,}\b"""),
      Regex("""\bgithub_pat_[A-Za-z0-9_]{20,}\b"""),
      Regex("""\bAIza[0-9A-Za-z_\-]{20,}\b"""),
      Regex("""\bAQ\.[0-9A-Za-z_\-]{20,}\b"""),
      Regex("""\bsk-[A-Za-z0-9_\-]{20,}\b"""),
    )

  private val authHeaderRegex =
    Regex("""(?i)\b(authorization|x-goog-api-key|x-api-key|proxy-authorization)\s*[:=]\s*([^\r\n,;]+)""")

  private val bearerRegex =
    Regex("""(?i)\b(bearer|token)\s+[A-Za-z0-9._\-+/=]{8,}""")

  private val privateRepoUrlRegex =
    Regex(
      """https?://(?:raw\.githubusercontent\.com|api\.github\.com/repos|github\.com)/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)""",
      RegexOption.IGNORE_CASE,
    )

  private val internalPathRegex =
    Regex("""(?i)\breleases/[a-z0-9_./*\-]+|\bregistry\.json\b|\bapplications\.json\b""")

  private val emailRegex =
    Regex("""\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b""")

  private val phoneRegex =
    Regex("""(?<!\w)(?:\+?\d[\d\s\-()]{8,16}\d)(?!\w)""")

  private val ipv4Regex =
    Regex("""(?<![\d.])(?:(?:25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)\.){3}(?:25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)(?![\d.])""")

  fun scanAndSanitize(
    input: String,
    redactInternalPaths: Boolean = true,
    redactRepoUrls: Boolean = true,
    explicitSecrets: Collection<String> = emptyList(),
  ): LeakScanReport {
    if (input.isEmpty()) return LeakScanReport(emptyList(), input)

    var out = input
    val counts = linkedMapOf<LeakKind, Int>()

    fun record(kind: LeakKind, n: Int) {
      if (n > 0) counts[kind] = (counts[kind] ?: 0) + n
    }

    for (secret in explicitSecrets) {
      val clean = secret.trim()
      if (clean.length >= 4 && out.contains(clean, ignoreCase = true)) {
        val matches = Regex(Regex.escape(clean), RegexOption.IGNORE_CASE).findAll(out).count()
        record(LeakKind.TOKEN_OR_KEY, matches)
        out = out.replace(clean, REDACTED, ignoreCase = true)
      }
    }

    tokenPatterns.forEach { regex ->
      val hits = regex.findAll(out).count()
      if (hits > 0) {
        record(LeakKind.TOKEN_OR_KEY, hits)
        out = regex.replace(out, REDACTED)
      }
    }

    val authHits = authHeaderRegex.findAll(out).count()
    if (authHits > 0) {
      record(LeakKind.AUTH_HEADER, authHits)
      out = authHeaderRegex.replace(out) { m -> "${m.groupValues[1]}: $REDACTED" }
    }

    val bearerHits = bearerRegex.findAll(out).count()
    if (bearerHits > 0) {
      record(LeakKind.AUTH_HEADER, bearerHits)
      out = bearerRegex.replace(out) { m -> "${m.groupValues[1]} $REDACTED" }
    }

    if (redactRepoUrls) {
      val repoHits = privateRepoUrlRegex.findAll(out).count()
      if (repoHits > 0) {
        record(LeakKind.PRIVATE_REPO_URL, repoHits)
        out = privateRepoUrlRegex.replace(out) { m ->
          val full = m.value
          val hostEnd = full.indexOf('/', startIndex = full.indexOf("://") + 3)
          val prefix = if (hostEnd > 0) full.substring(0, hostEnd) else "https://github.com"
          "$prefix/$REDACTED"
        }
      }
    }

    if (redactInternalPaths) {
      val pathHits = internalPathRegex.findAll(out).count()
      if (pathHits > 0) {
        record(LeakKind.INTERNAL_PATH, pathHits)
        out = internalPathRegex.replace(out, "[internal-feed]")
      }
    }

    val emailHits = emailRegex.findAll(out).count()
    if (emailHits > 0) {
      record(LeakKind.EMAIL, emailHits)
      out = emailRegex.replace(out, REDACTED)
    }

    var phoneHits = 0
    out = phoneRegex.replace(out) { match ->
      val digitsOnly = match.value.count { it.isDigit() }
      val looksLikeDateOrSemver =
        Regex("""^\d{4}-\d{2}-\d{2}""").containsMatchIn(match.value) ||
          Regex("""^\d{1,3}\.\d{1,3}\.\d{1,3}""").containsMatchIn(match.value)
      if (digitsOnly in 10..15 && !looksLikeDateOrSemver) {
        phoneHits += 1
        REDACTED
      } else {
        match.value
      }
    }
    record(LeakKind.PHONE_NUMBER, phoneHits)

    val ipHits = ipv4Regex.findAll(out).count()
    if (ipHits > 0) {
      record(LeakKind.IP_ADDRESS, ipHits)
      out = ipv4Regex.replace(out, REDACTED)
    }

    return LeakScanReport(
      findings = counts.entries.map { (k, v) -> LeakFinding(k, v) },
      sanitizedText = out,
    )
  }

  /**
   * User-portal privacy filter: strips internal paths, repo URLs, headers, branch names,
   * and tokens so consumer messages stay friendly and non-technical.
   */
  fun sanitizeForUserPortal(raw: String, fallback: String): String {
    if (raw.isBlank()) return fallback
    val report = scanAndSanitize(raw, redactInternalPaths = true, redactRepoUrls = true)
    val text = report.sanitizedText
    val leaksTechnicalTerms =
      listOf("rate limit", "x-ratelimit", "etag", "404", "403", "401", "json", "branch", "commit", "sha conflict")
        .any { text.contains(it, ignoreCase = true) }
    return if (!report.isClean || leaksTechnicalTerms) fallback else text.trim()
  }
}
