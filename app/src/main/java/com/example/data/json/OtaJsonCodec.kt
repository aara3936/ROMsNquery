package com.example.data.json

import com.example.data.model.AccessControlBundle
import com.example.data.model.BetaApplication
import com.example.data.model.BetaApplicationStatus
import com.example.data.model.BetaFormSchema
import com.example.data.model.BootloaderRequirement
import com.example.data.model.BuildType
import com.example.data.model.ChangelogSections
import com.example.data.model.DeletedEntityType
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.NetworkPolicy
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.PromotionPipeline
import com.example.data.model.PromotionPipelineMode
import com.example.data.model.PromotionStageStep
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.model.ScheduleMode
import com.example.data.model.TombstoneRecord
import com.example.data.model.TrackControlState
import com.example.data.model.UpgradePolicyTier
import com.example.data.model.SafeJsonGuard
import com.example.data.model.UserDownloadFeed
import com.example.data.model.UserDownloadPackage
import com.example.domain.OtaResolver
import com.example.util.Formatters
import org.json.JSONArray
import org.json.JSONObject

data class SchemaValidationResult(
  val isValid: Boolean,
  val errors: List<String> = emptyList(),
  val warnings: List<String> = emptyList(),
)

object OtaJsonSchemaValidator {

  fun validateManifest(jsonString: String): SchemaValidationResult {
    val trimmed = jsonString.trimStart('\uFEFF').trim()
    if (trimmed.isEmpty()) {
      return SchemaValidationResult(
        isValid = false,
        errors = listOf("Manifest JSON is empty."),
      )
    }
    val guard = SafeJsonGuard.validatePayload(trimmed)
    if (!guard.isSafe) {
      return SchemaValidationResult(
        isValid = false,
        errors = listOf(guard.reason ?: "Manifest failed JSON safety validation."),
      )
    }

    val array: JSONArray =
      try {
        when {
          trimmed.startsWith("[") -> JSONArray(trimmed)
          trimmed.startsWith("{") -> {
            val wrapper = JSONObject(trimmed)
            when {
              wrapper.has("releases") -> wrapper.getJSONArray("releases")
              wrapper.has("response") -> wrapper.getJSONArray("response")
              else -> JSONArray().put(wrapper)
            }
          }
          else -> {
            return SchemaValidationResult(
              isValid = false,
              errors = listOf("Manifest must start with a JSON array '[' or wrapper object '{'."),
            )
          }
        }
      } catch (e: Exception) {
        return SchemaValidationResult(
          isValid = false,
          errors = listOf("Malformed JSON: ${e.message ?: "Syntax error"}"),
        )
      }

    val errors = mutableListOf<String>()
    val decodedReleases = mutableListOf<OtaRelease>()

    for (i in 0 until array.length()) {
      val obj = array.optJSONObject(i)
      if (obj == null) {
        errors += "Entry #$i is not a JSON object."
        continue
      }
      val release = runCatching { OtaJsonCodec.parseSingleRelease(obj) }.getOrNull()
      if (release == null) {
        errors += "Entry #$i could not be decoded as an OTA release."
        continue
      }
      decodedReleases += release
    }

    val listResult = validateReleaseList(decodedReleases)
    val allErrors = errors + listResult.errors
    return SchemaValidationResult(
      isValid = allErrors.isEmpty(),
      errors = allErrors,
      warnings = listResult.warnings,
    )
  }

  fun validateReleaseList(releases: List<OtaRelease>): SchemaValidationResult {
    val errors = mutableListOf<String>()
    val warnings = mutableListOf<String>()
    val seenReleaseIds = mutableSetOf<String>()

    releases.forEachIndexed { i, release ->
      val label = release.releaseId.ifBlank { "Entry #$i" }
      if (release.releaseId.isBlank()) {
        errors += "Entry #$i is missing 'release_id'."
      } else if (!seenReleaseIds.add(release.releaseId)) {
        errors += "Duplicate release_id '${release.releaseId}' detected."
      }

      if (release.device.isBlank()) {
        errors += "$label: missing required 'device' codename."
      }
      if (release.region.isBlank()) {
        errors += "$label: missing required 'region' code."
      }
      if (release.toIncremental.isBlank()) {
        errors += "$label: missing required 'to_incremental' build ID."
      }
      if (release.packageType == PackageType.INCREMENTAL && release.fromIncremental.isBlank()) {
        errors += "$label: incremental OTA must specify 'from_incremental'."
      }
      if (!Formatters.isValidHttpUrl(release.url)) {
        errors += "$label: invalid artifact 'url' (must be a valid https:// or http:// URL with host)."
      } else if (release.url.trim().startsWith("http://", ignoreCase = true)) {
        warnings += "$label: artifact 'url' uses insecure http://; prefer https:// for user downloads."
      }
      if (release.sizeBytes <= 0L) {
        errors += "$label: artifact 'size' must be greater than 0 bytes."
      }
      if (!Formatters.isValidSha256(release.sha256)) {
        errors += "$label: 'sha256' must be a valid 64-character hexadecimal digest (found ${release.sha256.trim().length} chars)."
      }
      val s = release.rolloutSlab.startPercent
      val e = release.rolloutSlab.endPercent
      if (s < 0 || e > 100 || e <= s) {
        errors += "$label: invalid rollout_slab (${s}–${e}%). Must satisfy 0 <= start < end <= 100."
      }
      if (release.batteryMinPercent !in 0..100) {
        errors += "$label: 'battery_min_percent' must be between 0 and 100."
      }
      val publishIso = release.publishAt.trim()
      val expiresIso = release.expiresAt.trim()
      val publishMillis = if (publishIso.isNotEmpty()) OtaResolver.parseIsoMillis(publishIso) else null
      val expiresMillis = if (expiresIso.isNotEmpty()) OtaResolver.parseIsoMillis(expiresIso) else null
      if (publishIso.isNotEmpty() && publishMillis == null) {
        errors += "$label: invalid 'publish_at' ISO-8601 timestamp (expected e.g. 2026-12-15T10:00:00Z)."
      }
      if (expiresIso.isNotEmpty() && expiresMillis == null) {
        errors += "$label: invalid 'expires_at' ISO-8601 timestamp (expected e.g. 2026-12-30T23:59:59Z)."
      }
      if (publishMillis != null && expiresMillis != null && expiresMillis <= publishMillis) {
        errors += "$label: 'expires_at' must be chronologically after 'publish_at'."
      }
      if (release.halted && release.haltReason.isBlank()) {
        warnings += "$label: global kill-switch is active without a descriptive 'halt_reason'."
      }
      val pipeline = release.promotionPipeline
      if (pipeline != null && pipeline.enabled) {
        if (pipeline.steps.isEmpty()) {
          warnings += "$label: auto-promotion pipeline is enabled with 0 steps."
        }
        val startRaw = pipeline.startAtIso.trim()
        if (startRaw.isNotEmpty() && OtaResolver.parseIsoMillis(startRaw) == null) {
          errors += "$label: invalid pipeline 'start_at' ISO-8601 timestamp."
        }
        pipeline.steps.forEachIndexed { idx, step ->
          val stepIso = step.activateAtIso.trim()
          if (stepIso.isNotEmpty() && OtaResolver.parseIsoMillis(stepIso) == null) {
            errors += "$label: pipeline step #${idx + 1} has invalid 'activate_at' ISO-8601 timestamp."
          }
        }
      }
    }

    if (releases.isEmpty()) {
      warnings += "Manifest contains 0 releases ([]). Devices checking this target will receive No Update Available."
    }

    return SchemaValidationResult(
      isValid = errors.isEmpty(),
      errors = errors,
      warnings = warnings,
    )
  }
}

object OtaJsonCodec {

  private val UNESCAPED_SLASH_REGEX = Regex("(?<!\\\\)\\\\/")

  internal fun normalizePrettyJson(raw: String): String =
    raw.replace(UNESCAPED_SLASH_REGEX, "/").trimEnd() + "\n"

  fun formatPrettyJson(rawJson: String): Result<String> = runCatching {
    val trimmed = rawJson.trimStart('\uFEFF').trim()
    when {
      trimmed.startsWith("[") -> normalizePrettyJson(JSONArray(trimmed).toString(2))
      trimmed.startsWith("{") -> normalizePrettyJson(JSONObject(trimmed).toString(2))
      else -> throw IllegalArgumentException("JSON must begin with '[' or '{'.")
    }
  }

  fun parseReleases(jsonString: String): Result<List<OtaRelease>> = runCatching {
    val trimmed = jsonString.trimStart('\uFEFF').trim()
    if (trimmed.isEmpty()) return@runCatching emptyList()
    val guard = SafeJsonGuard.validatePayload(trimmed)
    require(guard.isSafe) { guard.reason ?: "Rejected unsafe JSON payload." }

    val array =
      when {
        trimmed.startsWith("[") -> JSONArray(trimmed)
        trimmed.startsWith("{") -> {
          val wrapper = JSONObject(trimmed)
          when {
            wrapper.has("releases") -> wrapper.getJSONArray("releases")
            wrapper.has("response") -> wrapper.getJSONArray("response")
            else -> JSONArray().put(wrapper)
          }
        }
        else -> throw IllegalArgumentException("Manifest must be a JSON array or object")
      }

    buildList {
      for (i in 0 until array.length()) {
        val obj = array.optJSONObject(i) ?: continue
        add(parseSingleRelease(obj))
      }
    }
  }

  internal fun parseSingleRelease(obj: JSONObject): OtaRelease {
    val downloadObj = obj.optJSONObject("download")
    val slabObj = obj.optJSONObject("rollout_slab")
    val sectionsObj = obj.optJSONObject("changelog_sections")

    val rawType = obj.optString("package_type").ifBlank { obj.optString("type") }
    val packageType = PackageType.fromWire(rawType)

    val fromInc = obj.optString("from_incremental").ifBlank { "*" }
    val toInc = obj.optString("to_incremental")
    val device = obj.optString("device")
    val region = obj.optString("region")

    val releaseId =
      obj.optString("release_id").ifBlank {
        "${device.ifBlank { "dev" }}-${region.ifBlank { "reg" }}-${packageType.wireValue}-$fromInc-to-$toInc"
      }

    val url =
      downloadObj?.optString("url")?.ifBlank { null }
        ?: obj.optString("url")

    val sizeBytes =
      when {
        downloadObj != null && downloadObj.has("size") -> downloadObj.optLong("size", 0L)
        downloadObj != null && downloadObj.has("size_bytes") -> downloadObj.optLong("size_bytes", 0L)
        obj.has("size") -> obj.optLong("size", 0L)
        else -> obj.optLong("size_bytes", 0L)
      }

    val sha256 =
      downloadObj?.optString("sha256")?.ifBlank { null }
        ?: obj.optString("sha256")

    val md5 =
      downloadObj?.optString("md5")?.ifBlank { null }
        ?: obj.optString("md5")

    val gpgSignature =
      downloadObj?.optString("gpg_signature")?.ifBlank { null }
        ?: obj.optString("gpg_signature")

    val changelog =
      downloadObj?.optString("changelog")?.ifBlank { null }
        ?: obj.optString("changelog")

    val mirrors = buildList {
      val candidateArrays =
        listOfNotNull(
          downloadObj?.optJSONArray("mirrors"),
          downloadObj?.optJSONArray("mirror_urls"),
          obj.optJSONArray("mirrors"),
          obj.optJSONArray("mirror_urls"),
        )
      candidateArrays.forEach { arr ->
        for (m in 0 until arr.length()) {
          val entry = arr.optString(m).trim()
          if (entry.isNotEmpty() && entry !in this) add(entry)
        }
      }
    }

    val targetAndroidVersions = buildList {
      val arr = obj.optJSONArray("target_android_versions")
      if (arr != null) {
        for (i in 0 until arr.length()) {
          val v = arr.optString(i).trim()
          if (v.isNotEmpty()) add(v)
        }
      } else {
        val csv = obj.optString("target_android_versions").trim()
        if (csv.isNotEmpty()) {
          csv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(it) }
        }
      }
    }

    val regionalNotes = buildMap {
      val regObj = sectionsObj?.optJSONObject("regional_notes")
      if (regObj != null) {
        val keys = regObj.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          val v = regObj.optString(k)
          if (v.isNotBlank()) put(k, v)
        }
      }
    }

    val changelogSections =
      if (sectionsObj != null) {
        ChangelogSections(
          security = sectionsObj.optString("security"),
          system = sectionsObj.optString("system"),
          ui = sectionsObj.optString("ui"),
          camera = sectionsObj.optString("camera"),
          performance = sectionsObj.optString("performance"),
          bugFixes = sectionsObj.optString("bug_fixes"),
          regionalNotes = regionalNotes,
        )
      } else {
        ChangelogSections()
      }

    val startPercent = slabObj?.optInt("start_percent", 0) ?: obj.optInt("start_percent", 0)
    val endPercent = slabObj?.optInt("end_percent", 100) ?: obj.optInt("end_percent", 100)
    val status = ReleaseStatus.fromWire(obj.optString("status"))
    val haltedFlag = obj.optBoolean("halted", status == ReleaseStatus.HALTED)

    val pipelineObj = obj.optJSONObject("promotion_pipeline")
    val promotionPipeline =
      if (pipelineObj != null) {
        val stepsArr = pipelineObj.optJSONArray("steps") ?: JSONArray()
        val parsedSteps =
          buildList {
            for (s in 0 until stepsArr.length()) {
              val so = stepsArr.optJSONObject(s) ?: continue
              val stepSlabObj = so.optJSONObject("rollout_slab")
              val stStart = stepSlabObj?.optInt("start_percent", 0) ?: so.optInt("start_percent", 0)
              val stEnd = stepSlabObj?.optInt("end_percent", 100) ?: so.optInt("end_percent", 100)
              add(
                PromotionStageStep(
                  id = so.optString("id").ifBlank { "step_${s + 1}" },
                  channel = ReleaseChannel.fromWire(so.optString("channel")),
                  slab = RolloutSlab(stStart.coerceIn(0, 100), stEnd.coerceIn(0, 100)),
                  offsetHours = so.optInt("offset_hours", 0).coerceAtLeast(0),
                  activateAtIso = so.optString("activate_at"),
                  label = so.optString("label"),
                )
              )
            }
          }
        PromotionPipeline(
          enabled = pipelineObj.optBoolean("enabled", parsedSteps.isNotEmpty()),
          mode = PromotionPipelineMode.fromWire(pipelineObj.optString("mode")),
          startAtIso = pipelineObj.optString("start_at"),
          autoAdvanceByTime = pipelineObj.optBoolean("auto_advance_by_time", true),
          requireHealthGate = pipelineObj.optBoolean("require_health_gate", true),
          steps = parsedSteps,
        )
      } else {
        null
      }

    return OtaRelease(
      releaseId = releaseId,
      buildId = obj.optString("build_id"),
      device = device,
      region = region,
      channel = ReleaseChannel.fromWire(obj.optString("channel")),
      fromIncremental = fromInc,
      toIncremental = toInc,
      packageType = packageType,
      androidVersion = obj.optString("android_version", "15"),
      securityPatch = obj.optString("security_patch", ""),
      romVersion = obj.optString("rom_version", ""),
      buildType = BuildType.fromWire(obj.optString("build_type")),
      rolloutSlab = RolloutSlab(startPercent.coerceIn(0, 100), endPercent.coerceIn(0, 100)),
      scheduleMode = ScheduleMode.fromWire(obj.optString("schedule_mode")),
      publishAt = obj.optString("publish_at"),
      expiresAt = obj.optString("expires_at"),
      status = status,
      minRequiredIncremental = obj.optString("min_required_incremental"),
      forceFullRom = obj.optBoolean("force_full_rom", false),
      targetAndroidVersions = targetAndroidVersions,
      minOsVersion = obj.optString("min_os_version"),
      maxOsVersion = obj.optString("max_os_version"),
      carrierSku = obj.optString("carrier_sku"),
      regionLock = obj.optString("region_lock"),
      hardwareRevision = obj.optString("hardware_revision"),
      nvId = obj.optString("nv_id"),
      bootloaderStatus = BootloaderRequirement.fromWire(obj.optString("bootloader_status")),
      batteryMinPercent = obj.optInt("battery_min_percent", 30).coerceIn(0, 100),
      networkPolicy = NetworkPolicy.fromWire(obj.optString("network_policy")),
      mandatoryUpdate = obj.optBoolean("mandatory_update", false),
      halted = haltedFlag,
      haltReason = obj.optString("halt_reason"),
      url = url,
      sizeBytes = sizeBytes.coerceAtLeast(0L),
      sha256 = sha256,
      md5 = md5,
      gpgSignature = gpgSignature,
      mirrorUrls = mirrors,
      changelog = changelog,
      changelogSections = changelogSections,
      promotionPipeline = promotionPipeline,
    )
  }

  fun serializeReleases(releases: List<OtaRelease>): String {
    val array = JSONArray()
    releases.forEach { release ->
      val obj = JSONObject()
      obj.put("release_id", release.releaseId)
      if (release.buildId.isNotBlank()) obj.put("build_id", release.buildId)
      obj.put("device", release.device)
      obj.put("region", release.region)
      obj.put("channel", release.channel.wireValue)
      obj.put("type", release.packageType.wireValue)
      obj.put("package_type", release.packageType.wireValue)
      obj.put("from_incremental", release.fromIncremental)
      obj.put("to_incremental", release.toIncremental)
      if (release.androidVersion.isNotBlank()) obj.put("android_version", release.androidVersion)
      if (release.securityPatch.isNotBlank()) obj.put("security_patch", release.securityPatch)
      if (release.romVersion.isNotBlank()) obj.put("rom_version", release.romVersion)
      obj.put("build_type", release.buildType.wireValue)

      val slab = JSONObject()
      slab.put("start_percent", release.rolloutSlab.startPercent)
      slab.put("end_percent", release.rolloutSlab.endPercent)
      obj.put("rollout_slab", slab)

      obj.put("schedule_mode", release.scheduleMode.wireValue)
      if (release.publishAt.isNotBlank()) obj.put("publish_at", release.publishAt)
      if (release.expiresAt.isNotBlank()) obj.put("expires_at", release.expiresAt)
      obj.put("status", release.status.wireValue)
      if (release.minRequiredIncremental.isNotBlank()) {
        obj.put("min_required_incremental", release.minRequiredIncremental)
      }
      if (release.forceFullRom) obj.put("force_full_rom", true)

      // Enterprise OEM targeting rules
      if (release.targetAndroidVersions.isNotEmpty()) {
        val arr = JSONArray()
        release.targetAndroidVersions.forEach { arr.put(it) }
        obj.put("target_android_versions", arr)
      }
      if (release.minOsVersion.isNotBlank()) obj.put("min_os_version", release.minOsVersion)
      if (release.maxOsVersion.isNotBlank()) obj.put("max_os_version", release.maxOsVersion)
      if (release.carrierSku.isNotBlank()) obj.put("carrier_sku", release.carrierSku)
      if (release.regionLock.isNotBlank()) obj.put("region_lock", release.regionLock)
      if (release.hardwareRevision.isNotBlank()) obj.put("hardware_revision", release.hardwareRevision)
      if (release.nvId.isNotBlank()) obj.put("nv_id", release.nvId)
      if (release.bootloaderStatus != BootloaderRequirement.ANY) {
        obj.put("bootloader_status", release.bootloaderStatus.wireValue)
      }
      obj.put("battery_min_percent", release.batteryMinPercent)
      obj.put("network_policy", release.networkPolicy.wireValue)
      if (release.mandatoryUpdate) obj.put("mandatory_update", true)

      // Kill-switch flags
      if (release.halted) obj.put("halted", true)
      if (release.haltReason.isNotBlank()) obj.put("halt_reason", release.haltReason)

      obj.put("url", release.url)
      obj.put("size", release.sizeBytes)
      obj.put("sha256", release.sha256)
      if (release.md5.isNotBlank()) obj.put("md5", release.md5)
      if (release.gpgSignature.isNotBlank()) obj.put("gpg_signature", release.gpgSignature)

      val download = JSONObject()
      download.put("url", release.url)
      download.put("size", release.sizeBytes)
      download.put("sha256", release.sha256)
      if (release.md5.isNotBlank()) download.put("md5", release.md5)
      if (release.gpgSignature.isNotBlank()) download.put("gpg_signature", release.gpgSignature)
      if (release.mirrorUrls.isNotEmpty()) {
        val mirrorsArr = JSONArray()
        release.mirrorUrls.forEach { mirrorsArr.put(it) }
        download.put("mirrors", mirrorsArr)
      }
      if (release.changelog.isNotBlank()) {
        download.put("changelog", release.changelog)
      }
      obj.put("download", download)

      val userDownloadObj = JSONObject()
      val isDownloadable = isUserDownloadAvailable(release)
      userDownloadObj.put("available", isDownloadable)
      userDownloadObj.put("title", buildPackageDisplayTitle(release))
      userDownloadObj.put("file_name", derivePackageFileName(release))
      userDownloadObj.put("direct_url", if (isDownloadable) release.url else "")
      userDownloadObj.put("size_bytes", release.sizeBytes)
      userDownloadObj.put("sha256", release.sha256)
      if (!isDownloadable) {
        val reason =
          when {
            release.halted -> release.haltReason.ifBlank { "Build halted by release engineer" }
            release.status != ReleaseStatus.ACTIVE -> "Release status is ${release.status.label}"
            !Formatters.isValidHttpUrl(release.url) -> "Invalid or missing HTTPS download URL"
            release.sizeBytes <= 0L -> "Package size is 0 bytes or missing"
            Formatters.isEmptyFileSha256(release.sha256) -> "Placeholder empty-file SHA-256 (e3b0c442...) rejected"
            else -> "SHA-256 checksum is missing or invalid"
          }
        userDownloadObj.put("unavailable_reason", reason)
      }
      obj.put("user_download", userDownloadObj)

      if (release.changelogSections.hasStructuredEntries()) {
        val sec = JSONObject()
        val s = release.changelogSections
        if (s.security.isNotBlank()) sec.put("security", s.security)
        if (s.system.isNotBlank()) sec.put("system", s.system)
        if (s.ui.isNotBlank()) sec.put("ui", s.ui)
        if (s.camera.isNotBlank()) sec.put("camera", s.camera)
        if (s.performance.isNotBlank()) sec.put("performance", s.performance)
        if (s.bugFixes.isNotBlank()) sec.put("bug_fixes", s.bugFixes)
        if (s.regionalNotes.isNotEmpty()) {
          val regObj = JSONObject()
          s.regionalNotes.forEach { (k, v) -> if (v.isNotBlank()) regObj.put(k, v) }
          sec.put("regional_notes", regObj)
        }
        obj.put("changelog_sections", sec)
      }

      val pipeline = release.promotionPipeline
      if (pipeline != null && pipeline.enabled) {
        val pipeObj = JSONObject()
        pipeObj.put("enabled", true)
        pipeObj.put("mode", pipeline.mode.wireValue)
        if (pipeline.startAtIso.isNotBlank()) pipeObj.put("start_at", pipeline.startAtIso)
        pipeObj.put("auto_advance_by_time", pipeline.autoAdvanceByTime)
        pipeObj.put("require_health_gate", pipeline.requireHealthGate)
        val stepsArr = JSONArray()
        pipeline.steps.forEach { step ->
          val so = JSONObject()
          so.put("id", step.id)
          so.put("channel", step.channel.wireValue)
          val stSlab = JSONObject()
          stSlab.put("start_percent", step.slab.startPercent)
          stSlab.put("end_percent", step.slab.endPercent)
          so.put("rollout_slab", stSlab)
          so.put("offset_hours", step.offsetHours.coerceAtLeast(0))
          if (step.activateAtIso.isNotBlank()) so.put("activate_at", step.activateAtIso)
          if (step.label.isNotBlank()) so.put("label", step.label)
          stepsArr.put(so)
        }
        pipeObj.put("steps", stepsArr)
        obj.put("promotion_pipeline", pipeObj)
      }

      array.put(obj)
    }
    return normalizePrettyJson(array.toString(2))
  }

  fun derivePackageFileName(release: OtaRelease): String {
    val rawUrl = release.url.trim().substringBefore('?').substringBefore('#')
    val urlFile = rawUrl.substringAfterLast('/', "")
    val validExt =
      urlFile.endsWith(".zip", ignoreCase = true) ||
        urlFile.endsWith(".img", ignoreCase = true) ||
        urlFile.endsWith(".tar.gz", ignoreCase = true)
    if (urlFile.isNotBlank() && validExt && !urlFile.contains(' ')) {
      return urlFile.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    }
    val dev = release.device.trim().lowercase().ifEmpty { "device" }
    val reg = release.region.trim().lowercase().ifEmpty { "global" }
    val from = release.fromIncremental.trim().replace("*", "full").replace(Regex("[^a-zA-Z0-9._-]"), "_")
    val to = release.toIncremental.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_")
    return "ota_${dev}_${reg}_${release.packageType.wireValue}_${from}_to_${to}.zip"
  }

  fun buildPackageDisplayTitle(release: OtaRelease): String {
    val osPart = release.romVersion.ifBlank { "System Update" }
    val buildPart = release.toIncremental.ifBlank { release.buildId }
    return "$osPart • $buildPart (${release.packageType.badgeLabel})"
  }

  fun isUserDownloadAvailable(release: OtaRelease): Boolean =
    !release.halted &&
      release.status == ReleaseStatus.ACTIVE &&
      Formatters.isValidHttpUrl(release.url) &&
      release.sizeBytes > 0L &&
      Formatters.isValidSha256(release.sha256) &&
      !Formatters.isEmptyFileSha256(release.sha256)

  fun serializeUserDownloadFeed(
    device: String,
    region: String,
    releases: List<OtaRelease>,
    updatedAtIso: String = "",
  ): String {
    val cleanDev = device.trim().lowercase()
    val cleanReg = region.trim().lowercase()
    val activePackages =
      releases
        .filter { rel -> isUserDownloadAvailable(rel) }
        .sortedWith(
          compareByDescending<OtaRelease> { it.toIncremental.toLongOrNull() ?: 0L }
            .thenBy { it.packageType.ordinal }
        )

    val packagesArr = JSONArray()
    activePackages.forEach { rel ->
      packagesArr.put(
        JSONObject().apply {
          put("release_id", rel.releaseId)
          if (rel.buildId.isNotBlank()) put("build_id", rel.buildId)
          put("available", true)
          put("title", buildPackageDisplayTitle(rel))
          put("device", rel.device.trim().lowercase())
          put("region", rel.region.trim().lowercase())
          put("package_type", rel.packageType.wireValue)
          put("from_incremental", rel.fromIncremental)
          put("to_incremental", rel.toIncremental)
          if (rel.romVersion.isNotBlank()) put("rom_version", rel.romVersion)
          if (rel.androidVersion.isNotBlank()) put("android_version", rel.androidVersion)
          if (rel.securityPatch.isNotBlank()) put("security_patch", rel.securityPatch)
          put("channel", rel.channel.wireValue)
          put("file_name", derivePackageFileName(rel))
          put("url", rel.url)
          if (rel.mirrorUrls.isNotEmpty()) {
            put("mirrors", JSONArray(rel.mirrorUrls))
          }
          put("size_bytes", rel.sizeBytes)
          put("sha256", rel.sha256.trim().lowercase())
          if (rel.md5.isNotBlank()) put("md5", rel.md5)
          if (rel.gpgSignature.isNotBlank()) put("gpg_signature", rel.gpgSignature)
          put("mandatory_update", rel.mandatoryUpdate)
          put("rollout_window", rel.rolloutSlab.formattedWindow())
          put("network_policy", rel.networkPolicy.wireValue)
          put("battery_min_percent", rel.batteryMinPercent)
          if (rel.minRequiredIncremental.isNotBlank()) put("min_required_incremental", rel.minRequiredIncremental)
          if (rel.forceFullRom) put("force_full_rom", true)
          if (rel.publishAt.isNotBlank()) put("publish_at", rel.publishAt)
          if (rel.expiresAt.isNotBlank()) put("expires_at", rel.expiresAt)
          if (rel.targetAndroidVersions.isNotEmpty()) put("target_android_versions", JSONArray(rel.targetAndroidVersions))
          if (rel.minOsVersion.isNotBlank()) put("min_os_version", rel.minOsVersion)
          if (rel.maxOsVersion.isNotBlank()) put("max_os_version", rel.maxOsVersion)
          if (rel.carrierSku.isNotBlank()) put("carrier_sku", rel.carrierSku)
          if (rel.regionLock.isNotBlank()) put("region_lock", rel.regionLock)
          if (rel.hardwareRevision.isNotBlank()) put("hardware_revision", rel.hardwareRevision)
          if (rel.nvId.isNotBlank()) put("nv_id", rel.nvId)
          if (rel.bootloaderStatus != BootloaderRequirement.ANY) put("bootloader_status", rel.bootloaderStatus.wireValue)
          if (rel.changelog.isNotBlank()) put("changelog", rel.changelog)
          if (rel.changelogSections.hasStructuredEntries()) {
            val sec = JSONObject()
            val s = rel.changelogSections
            if (s.security.isNotBlank()) sec.put("security", s.security)
            if (s.system.isNotBlank()) sec.put("system", s.system)
            if (s.ui.isNotBlank()) sec.put("ui", s.ui)
            if (s.camera.isNotBlank()) sec.put("camera", s.camera)
            if (s.performance.isNotBlank()) sec.put("performance", s.performance)
            if (s.bugFixes.isNotBlank()) sec.put("bug_fixes", s.bugFixes)
            if (s.regionalNotes.isNotEmpty()) {
              val regObj = JSONObject()
              s.regionalNotes.forEach { (k, v) -> if (v.isNotBlank()) regObj.put(k, v) }
              sec.put("regional_notes", regObj)
            }
            put("changelog_sections", sec)
          }
        }
      )
    }

    val root =
      JSONObject().apply {
        put("schema", UserDownloadFeed.USER_DOWNLOAD_SCHEMA_V1)
        put("device", cleanDev)
        put("region", cleanReg)
        if (updatedAtIso.isNotBlank()) put("updated_at", updatedAtIso)
        put("package_count", packagesArr.length())
        put("packages", packagesArr)
      }
    return normalizePrettyJson(root.toString(2))
  }

  fun parseUserDownloadFeed(jsonString: String): Result<UserDownloadFeed> = runCatching {
    val trimmed = jsonString.trimStart('\uFEFF').trim()
    val guard = SafeJsonGuard.validatePayload(trimmed)
    require(guard.isSafe) { guard.reason ?: "Rejected unsafe download feed JSON." }
    val root = JSONObject(trimmed)
    val arr = root.optJSONArray("packages") ?: JSONArray()
    val packages = buildList {
      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val isAvailable = if (o.has("available")) o.optBoolean("available", true) else true
        if (!isAvailable) continue
        val mirrorsArr = o.optJSONArray("mirrors")
        val mirrors = buildList {
          if (mirrorsArr != null) {
            for (m in 0 until mirrorsArr.length()) {
              val url = mirrorsArr.optString(m).trim()
              if (url.isNotEmpty()) add(url)
            }
          }
        }
        val targetOsArr = o.optJSONArray("target_android_versions")
        val targetOs = buildList {
          if (targetOsArr != null) {
            for (t in 0 until targetOsArr.length()) {
              val v = targetOsArr.optString(t).trim()
              if (v.isNotEmpty()) add(v)
            }
          }
        }
        val secObj = o.optJSONObject("changelog_sections")
        val sections =
          if (secObj != null) {
            val regNotesObj = secObj.optJSONObject("regional_notes")
            val regNotes = buildMap {
              if (regNotesObj != null) {
                val keys = regNotesObj.keys()
                while (keys.hasNext()) {
                  val k = keys.next()
                  val v = regNotesObj.optString(k).trim()
                  if (v.isNotEmpty()) put(k, v)
                }
              }
            }
            ChangelogSections(
              security = secObj.optString("security"),
              system = secObj.optString("system"),
              ui = secObj.optString("ui"),
              camera = secObj.optString("camera"),
              performance = secObj.optString("performance"),
              bugFixes = secObj.optString("bug_fixes"),
              regionalNotes = regNotes,
            )
          } else {
            ChangelogSections()
          }
        val pkgType = PackageType.fromWire(o.optString("package_type"))
        val relId = o.optString("release_id")
        val downloadUrl = o.optString("url", o.optString("direct_url"))
        add(
          UserDownloadPackage(
            releaseId = relId,
            title = o.optString("title"),
            device = o.optString("device", root.optString("device")),
            region = o.optString("region", root.optString("region")),
            packageType = pkgType,
            fromIncremental = o.optString("from_incremental", "*"),
            toIncremental = o.optString("to_incremental"),
            buildId = o.optString("build_id"),
            romVersion = o.optString("rom_version"),
            androidVersion = o.optString("android_version", "15"),
            securityPatch = o.optString("security_patch"),
            channel = ReleaseChannel.fromWire(o.optString("channel")),
            fileName = o.optString("file_name"),
            downloadUrl = downloadUrl,
            mirrors = mirrors,
            sizeBytes = o.optLong("size_bytes", o.optLong("size", 0L)).coerceAtLeast(0L),
            sha256 = o.optString("sha256"),
            md5 = o.optString("md5"),
            gpgSignature = o.optString("gpg_signature"),
            changelog = o.optString("changelog"),
            changelogSections = sections,
            mandatoryUpdate = o.optBoolean("mandatory_update", false),
            rolloutWindow = o.optString("rollout_window", "0–100%"),
            networkPolicy = NetworkPolicy.fromWire(o.optString("network_policy")),
            batteryMinPercent = o.optInt("battery_min_percent", 30).coerceIn(0, 100),
            minRequiredIncremental = o.optString("min_required_incremental"),
            forceFullRom = o.optBoolean("force_full_rom", false),
            publishAt = o.optString("publish_at"),
            expiresAt = o.optString("expires_at"),
            targetAndroidVersions = targetOs,
            minOsVersion = o.optString("min_os_version"),
            maxOsVersion = o.optString("max_os_version"),
            carrierSku = o.optString("carrier_sku"),
            regionLock = o.optString("region_lock"),
            hardwareRevision = o.optString("hardware_revision"),
            nvId = o.optString("nv_id"),
            bootloaderStatus = BootloaderRequirement.fromWire(o.optString("bootloader_status")),
            available = isAvailable,
          )
        )
      }
    }
    UserDownloadFeed(
      schema = root.optString("schema", UserDownloadFeed.USER_DOWNLOAD_SCHEMA_V1),
      device = root.optString("device"),
      region = root.optString("region"),
      updatedAt = root.optString("updated_at"),
      packages = packages,
    )
  }

  fun serializeRegistry(
    devices: List<DeviceRegistryEntry>,
    regions: List<RegionRegistryEntry>,
    deletedIds: Set<String> = emptySet(),
  ): String {
    val root = JSONObject()
    val devArr = JSONArray()
    devices.forEach { d ->
      devArr.put(
        JSONObject().apply {
          put("codename", d.codename)
          put("display_name", d.displayName)
          put("soc", d.soc)
          put("partition_type", d.partitionNotes)
          put("dynamic_partitions", d.dynamicPartitions)
          put("build_tags", d.buildTags)
          if (d.defaultRomProps.isNotBlank()) put("default_rom_props", d.defaultRomProps)
          put("default_fallback_to_full", d.defaultFallbackToFull)
          if (d.aliases.isNotEmpty()) {
            val aliasArr = JSONArray()
            d.aliases.filter { it.isNotBlank() }.distinct().forEach { aliasArr.put(it.trim()) }
            if (aliasArr.length() > 0) put("aliases", aliasArr)
          }
          if (d.defaultCarrierSku.isNotBlank()) put("default_carrier_sku", d.defaultCarrierSku)
          if (d.defaultHardwareRevision.isNotBlank()) {
            put("default_hardware_revision", d.defaultHardwareRevision)
          }
          if (d.defaultNvId.isNotBlank()) put("default_nv_id", d.defaultNvId)
          if (d.defaultBootloaderStatus != BootloaderRequirement.ANY) {
            put("default_bootloader_status", d.defaultBootloaderStatus.wireValue)
          }
          if (d.policyTier != UpgradePolicyTier.MONTHLY_30) {
            put("policy_tier", d.policyTier.wireValue)
          }
          if (d.cadenceDays != 30) put("cadence_days", d.cadenceDays.coerceIn(7, 365))
          if (d.majorOsSupportCount != 3) put("major_os_support", d.majorOsSupportCount.coerceIn(0, 10))
          if (d.securitySupportYears != 4) put("security_support_years", d.securitySupportYears.coerceIn(0, 10))
          if (d.eolDate.isNotBlank()) put("eol_date", d.eolDate.trim())
          if (d.soakDaysPerWave != 2) put("soak_days_per_wave", d.soakDaysPerWave.coerceIn(0, 30))
          if (d.closedBetaLeadDays != 21) put("closed_beta_lead_days", d.closedBetaLeadDays.coerceIn(0, 90))
          if (d.earlyAccessLeadDays != 10) put("early_access_lead_days", d.earlyAccessLeadDays.coerceIn(0, 60))
          if (d.buildPrepLeadDays != 14) put("build_prep_lead_days", d.buildPrepLeadDays.coerceIn(0, 90))
        }
      )
    }
    val regArr = JSONArray()
    regions.forEach { r ->
      regArr.put(
        JSONObject().apply {
          put("code", r.code)
          put("carrier_tag", r.carrierTag)
          if (r.notes.isNotBlank()) put("notes", r.notes)
          if (r.buildPropOverrides.isNotBlank()) put("build_prop_overrides", r.buildPropOverrides)
          put("active", r.isActive)
          if (r.releaseOffsetDays != 0) put("release_offset_days", r.releaseOffsetDays.coerceIn(0, 90))
          if (r.requiresCarrierCert) put("requires_carrier_cert", true)
          if (r.certBufferDays != 0) put("cert_buffer_days", r.certBufferDays.coerceIn(0, 60))
        }
      )
    }
    root.put("devices", devArr)
    root.put("regions", regArr)
    val cleanDeleted = deletedIds.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().sorted()
    if (cleanDeleted.isNotEmpty()) {
      root.put("deleted_ids", JSONArray(cleanDeleted))
    }
    return normalizePrettyJson(root.toString(2))
  }

  fun parseRegistry(jsonString: String): Result<Pair<List<DeviceRegistryEntry>, List<RegionRegistryEntry>>> =
    runCatching {
      val trimmed = jsonString.trimStart('\uFEFF').trim()
      val guard = SafeJsonGuard.validatePayload(trimmed)
      require(guard.isSafe) { guard.reason ?: "Rejected unsafe registry JSON." }
      val root = JSONObject(trimmed)
      val devArr = root.optJSONArray("devices") ?: JSONArray()
      val regArr = root.optJSONArray("regions") ?: JSONArray()
      val devices = buildList {
        for (i in 0 until devArr.length()) {
          val o = devArr.optJSONObject(i) ?: continue
          val aliases = buildList {
            val aliasArr = o.optJSONArray("aliases")
            if (aliasArr != null) {
              for (j in 0 until aliasArr.length()) {
                val a = aliasArr.optString(j).trim()
                if (a.isNotEmpty() && a !in this) add(a)
              }
            } else {
              val csv = o.optString("aliases").trim()
              if (csv.isNotEmpty()) {
                csv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                  if (it !in this) add(it)
                }
              }
            }
          }
          val policyTier = UpgradePolicyTier.fromWire(o.optString("policy_tier", o.optString("policyTier")))
          add(
            DeviceRegistryEntry(
              codename = o.optString("codename"),
              displayName = o.optString("display_name", o.optString("displayName")),
              soc = o.optString("soc", "Snapdragon"),
              partitionNotes = o.optString("partition_type", o.optString("partitionNotes", "A/B Virtual")),
              dynamicPartitions = o.optBoolean("dynamic_partitions", true),
              buildTags = o.optString("build_tags", o.optString("buildTags", "release-keys")),
              defaultRomProps = o.optString("default_rom_props"),
              defaultFallbackToFull = o.optBoolean("default_fallback_to_full", true),
              aliases = aliases,
              defaultCarrierSku = o.optString("default_carrier_sku", o.optString("defaultCarrierSku")),
              defaultHardwareRevision = o.optString("default_hardware_revision", o.optString("defaultHardwareRevision")),
              defaultNvId = o.optString("default_nv_id", o.optString("defaultNvId")),
              defaultBootloaderStatus =
                BootloaderRequirement.fromWire(
                  o.optString("default_bootloader_status", o.optString("defaultBootloaderStatus"))
                ),
              policyTier = policyTier,
              cadenceDays = o.optInt("cadence_days", o.optInt("cadenceDays", policyTier.defaultCadenceDays)).coerceIn(7, 365),
              majorOsSupportCount = o.optInt("major_os_support", o.optInt("majorOsSupportCount", 3)).coerceIn(0, 10),
              securitySupportYears = o.optInt("security_support_years", o.optInt("securitySupportYears", 4)).coerceIn(0, 10),
              eolDate = o.optString("eol_date", o.optString("eolDate")),
              soakDaysPerWave = o.optInt("soak_days_per_wave", o.optInt("soakDaysPerWave", policyTier.defaultSoakDays)).coerceIn(0, 30),
              closedBetaLeadDays = o.optInt("closed_beta_lead_days", o.optInt("closedBetaLeadDays", 21)).coerceIn(0, 90),
              earlyAccessLeadDays = o.optInt("early_access_lead_days", o.optInt("earlyAccessLeadDays", 10)).coerceIn(0, 60),
              buildPrepLeadDays = o.optInt("build_prep_lead_days", o.optInt("buildPrepLeadDays", 14)).coerceIn(0, 90),
            )
          )
        }
      }
      val regions = buildList {
        for (i in 0 until regArr.length()) {
          val o = regArr.optJSONObject(i) ?: continue
          add(
            RegionRegistryEntry(
              code = o.optString("code"),
              carrierTag = o.optString("carrier_tag", o.optString("carrierTag")),
              notes = o.optString("notes"),
              buildPropOverrides = o.optString("build_prop_overrides"),
              isActive = o.optBoolean("active", o.optBoolean("isActive", true)),
              releaseOffsetDays = o.optInt("release_offset_days", o.optInt("releaseOffsetDays", 0)).coerceIn(0, 90),
              requiresCarrierCert = o.optBoolean("requires_carrier_cert", o.optBoolean("requiresCarrierCert", false)),
              certBufferDays = o.optInt("cert_buffer_days", o.optInt("certBufferDays", 0)).coerceIn(0, 60),
            )
          )
        }
      }
      devices to regions
    }

  fun parseRegistryDeletedIds(jsonString: String): Set<String> =
    runCatching {
      val root = JSONObject(jsonString.trimStart('\uFEFF').trim())
      val arr = root.optJSONArray("deleted_ids") ?: return@runCatching emptySet()
      buildSet {
        for (i in 0 until arr.length()) {
          val id = arr.optString(i).trim().lowercase()
          if (id.isNotBlank()) add(id)
        }
      }
    }.getOrDefault(emptySet())

  private fun applicationToJson(app: BetaApplication): JSONObject =
    JSONObject().apply {
      put("application_id", app.applicationId)
      put("applicant_name", app.applicantName)
      put("applicant_email", app.applicantEmail)
      put("device", app.device.trim().lowercase())
      put("region", app.region.trim().lowercase())
      put("track", app.track.wireValue)
      put("current_build", app.currentBuild)
      put("note", app.note)
      put("status", app.status.wireValue)
      put("submitted_at", app.submittedAt)
      if (app.reviewedAt.isNotBlank()) put("reviewed_at", app.reviewedAt)
      if (app.reviewNote.isNotBlank()) put("review_note", app.reviewNote)
      if (app.userHandle.isNotBlank()) put("user_handle", app.userHandle.trim())
      put("consent_accepted", app.consentAccepted)
    }

  private fun jsonToApplication(o: JSONObject): BetaApplication =
    BetaApplication(
      applicationId = o.optString("application_id", o.optString("applicationId")),
      applicantName = o.optString("applicant_name", o.optString("applicantName")),
      applicantEmail = o.optString("applicant_email", o.optString("applicantEmail")),
      device = o.optString("device").trim().lowercase(),
      region = o.optString("region").trim().lowercase(),
      track = ReleaseChannel.fromWire(o.optString("track", "beta")),
      currentBuild = o.optString("current_build", o.optString("currentBuild")),
      note = o.optString("note"),
      status = BetaApplicationStatus.fromWire(o.optString("status", "pending")),
      submittedAt = o.optString("submitted_at", o.optString("submittedAt")),
      reviewedAt = o.optString("reviewed_at", o.optString("reviewedAt")),
      reviewNote = o.optString("review_note", o.optString("reviewNote")),
      userHandle = o.optString("user_handle", o.optString("userHandle")),
      consentAccepted = o.optBoolean("consent_accepted", o.optBoolean("consentAccepted", true)),
    )

  private fun trackControlToJson(ctrl: TrackControlState): JSONObject =
    JSONObject().apply {
      put("device", ctrl.device.trim().lowercase())
      put("region", ctrl.region.trim().lowercase())
      val earlyObj =
        JSONObject().apply {
          put("enabled", ctrl.earlyAccessEnabled)
          put("published", ctrl.earlyAccessPublished)
          put("locked", ctrl.earlyAccessLocked)
          if (ctrl.earlyAccessReleaseId.isNotBlank()) put("release_id", ctrl.earlyAccessReleaseId)
        }
      val closedObj =
        JSONObject().apply {
          put("enabled", ctrl.closedBetaEnabled)
          put("published", ctrl.closedBetaPublished)
          put("locked", ctrl.closedBetaLocked)
          put("open_mode", ctrl.closedBetaOpenMode)
          put("accepting_applications", ctrl.acceptingApplications)
          if (ctrl.closedBetaReleaseId.isNotBlank()) put("release_id", ctrl.closedBetaReleaseId)
          val allowArr = JSONArray()
          ctrl.closedBetaAllowlist
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase().removePrefix("@") }
            .forEach { allowArr.put(it) }
          put("allowlist", allowArr)
        }
      put("early_access", earlyObj)
      put("closed_beta", closedObj)
      if (ctrl.updatedAt.isNotBlank()) put("updated_at", ctrl.updatedAt)
    }

  private fun jsonToTrackControl(o: JSONObject): TrackControlState {
    val earlyObj = o.optJSONObject("early_access")
    val closedObj = o.optJSONObject("closed_beta")
    val allowArr = closedObj?.optJSONArray("allowlist") ?: o.optJSONArray("closed_beta_allowlist") ?: JSONArray()
    val allowlist =
      buildList {
        for (i in 0 until allowArr.length()) {
          val entry = allowArr.optString(i).trim()
          if (entry.isNotBlank()) add(entry)
        }
      }
    return TrackControlState(
      device = o.optString("device").trim().lowercase(),
      region = o.optString("region").trim().lowercase(),
      earlyAccessEnabled = earlyObj?.optBoolean("enabled", true) ?: o.optBoolean("early_access_enabled", true),
      earlyAccessPublished = earlyObj?.optBoolean("published", false) ?: o.optBoolean("early_access_published", false),
      earlyAccessLocked = earlyObj?.optBoolean("locked", false) ?: o.optBoolean("early_access_locked", false),
      earlyAccessReleaseId = earlyObj?.optString("release_id") ?: o.optString("early_access_release_id"),
      closedBetaEnabled = closedObj?.optBoolean("enabled", true) ?: o.optBoolean("closed_beta_enabled", true),
      closedBetaPublished = closedObj?.optBoolean("published", false) ?: o.optBoolean("closed_beta_published", false),
      closedBetaLocked = closedObj?.optBoolean("locked", true) ?: o.optBoolean("closed_beta_locked", true),
      closedBetaOpenMode = closedObj?.optBoolean("open_mode", false) ?: o.optBoolean("closed_beta_open_mode", false),
      acceptingApplications = closedObj?.optBoolean("accepting_applications", true) ?: o.optBoolean("accepting_applications", true),
      closedBetaReleaseId = closedObj?.optString("release_id") ?: o.optString("closed_beta_release_id"),
      closedBetaAllowlist = allowlist,
      updatedAt = o.optString("updated_at", o.optString("updatedAt")),
    )
  }

  private fun tombstoneToJson(t: TombstoneRecord): JSONObject =
    JSONObject().apply {
      put("id", t.id.trim().lowercase())
      put("type", t.entityType.wireValue)
      put("label", t.label)
      if (t.deletedAt.isNotBlank()) put("deleted_at", t.deletedAt)
      put("synced_to_repo", t.syncedToRepo)
    }

  private fun jsonToTombstone(o: JSONObject): TombstoneRecord =
    TombstoneRecord(
      id = o.optString("id").trim().lowercase(),
      entityType = DeletedEntityType.fromWire(o.optString("type")),
      label = o.optString("label", o.optString("id")),
      deletedAt = o.optString("deleted_at", o.optString("deletedAt")),
      syncedToRepo = o.optBoolean("synced_to_repo", o.optBoolean("syncedToRepo", false)),
    )

  private fun betaFormSchemaToJson(s: BetaFormSchema): JSONObject =
    JSONObject().apply {
      put("title", s.title)
      put("subtitle", s.subtitle)
      put("require_device", s.requireDevice)
      put("require_region", s.requireRegion)
      put("show_current_build", s.showCurrentBuild)
      put("require_current_build", s.requireCurrentBuild)
      put("show_name", s.showName)
      put("require_name", s.requireName)
      put("show_contact", s.showContact)
      put("require_contact", s.requireContact)
      put("contact_label", s.contactLabel)
      put("show_note", s.showNote)
      put("require_note", s.requireNote)
      put("note_label", s.noteLabel)
      put("consent_text", s.consentText)
      put("require_consent", s.requireConsent)
      if (s.allowedRegionsCsv.isNotBlank()) put("allowed_regions_csv", s.allowedRegionsCsv)
      if (s.eligibilityRulesNote.isNotBlank()) put("eligibility_rules_note", s.eligibilityRulesNote)
      if (s.customFields.isNotEmpty()) {
        val arr = JSONArray()
        s.customFields.forEach { f ->
          arr.put(
            JSONObject().apply {
              put("id", f.id)
              put("label", f.label)
              put("placeholder", f.placeholder)
              put("required", f.required)
            }
          )
        }
        put("custom_fields", arr)
      }
      if (s.updatedAt.isNotBlank()) put("updated_at", s.updatedAt)
    }

  private fun jsonToBetaFormSchema(o: JSONObject?): BetaFormSchema {
    if (o == null) return BetaFormSchema()
    val d = BetaFormSchema()
    val customArr = o.optJSONArray("custom_fields")
    val customFields =
      if (customArr == null) emptyList()
      else buildList {
        for (i in 0 until customArr.length()) {
          val fObj = customArr.optJSONObject(i) ?: continue
          val id = fObj.optString("id").trim()
          val label = fObj.optString("label").trim()
          if (id.isNotBlank() && label.isNotBlank()) {
            add(
              com.example.data.model.BetaCustomField(
                id = id,
                label = label,
                placeholder = fObj.optString("placeholder").trim(),
                required = fObj.optBoolean("required", false),
              )
            )
          }
        }
      }
    return BetaFormSchema(
      title = o.optString("title").ifBlank { d.title },
      subtitle = o.optString("subtitle").ifBlank { d.subtitle },
      requireDevice = o.optBoolean("require_device", d.requireDevice),
      requireRegion = o.optBoolean("require_region", d.requireRegion),
      showCurrentBuild = o.optBoolean("show_current_build", d.showCurrentBuild),
      requireCurrentBuild = o.optBoolean("require_current_build", d.requireCurrentBuild),
      showName = o.optBoolean("show_name", d.showName),
      requireName = o.optBoolean("require_name", d.requireName),
      showContact = o.optBoolean("show_contact", d.showContact),
      requireContact = o.optBoolean("require_contact", d.requireContact),
      contactLabel = o.optString("contact_label").ifBlank { d.contactLabel },
      showNote = o.optBoolean("show_note", d.showNote),
      requireNote = o.optBoolean("require_note", d.requireNote),
      noteLabel = o.optString("note_label").ifBlank { d.noteLabel },
      consentText = o.optString("consent_text").ifBlank { d.consentText },
      requireConsent = o.optBoolean("require_consent", d.requireConsent),
      allowedRegionsCsv = o.optString("allowed_regions_csv"),
      eligibilityRulesNote = o.optString("eligibility_rules_note"),
      customFields = customFields,
      updatedAt = o.optString("updated_at", o.optString("updatedAt")),
    )
  }

  fun serializeTombstones(tombstones: List<TombstoneRecord>): String =
    JSONArray().apply { tombstones.forEach { put(tombstoneToJson(it)) } }.toString()

  fun parseTombstones(rawJson: String): List<TombstoneRecord> =
    runCatching {
      val arr = JSONArray(rawJson.trimStart('\uFEFF').trim())
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val t = jsonToTombstone(o)
          if (t.id.isNotBlank()) add(t)
        }
      }
    }.getOrDefault(emptyList())

  fun serializeBetaFormSchema(schema: BetaFormSchema): String =
    betaFormSchemaToJson(schema).toString()

  fun parseBetaFormSchema(rawJson: String): BetaFormSchema =
    runCatching { jsonToBetaFormSchema(JSONObject(rawJson.trimStart('\uFEFF').trim())) }
      .getOrDefault(BetaFormSchema())

  fun serializeAccessControlBundle(
    bundle: AccessControlBundle,
    updatedAtIso: String = bundle.updatedAt,
  ): String {
    val appArr = JSONArray()
    bundle.applications.forEach { appArr.put(applicationToJson(it)) }
    val ctrlArr = JSONArray()
    bundle.trackControls.forEach { ctrlArr.put(trackControlToJson(it)) }
    val tombstoneArr = JSONArray()
    bundle.tombstones.forEach { tombstoneArr.put(tombstoneToJson(it)) }
    val deletedIds =
      (bundle.deletedIds + bundle.tombstones.map { it.normalizedId() })
        .map { it.trim().lowercase() }
        .filter { it.isNotBlank() }
        .distinct()
        .sorted()
    val root =
      JSONObject().apply {
        put("schema", "nextos.beta_applications.v2")
        if (updatedAtIso.isNotBlank()) put("updated_at", updatedAtIso)
        put("track_controls", ctrlArr)
        put("beta_form_schema", betaFormSchemaToJson(bundle.betaFormSchema))
        if (deletedIds.isNotEmpty()) put("deleted_ids", JSONArray(deletedIds))
        if (bundle.tombstones.isNotEmpty()) put("tombstones", tombstoneArr)
        put("applications", appArr)
      }
    return normalizePrettyJson(root.toString(2))
  }

  fun parseAccessControlBundle(rawJson: String): Result<AccessControlBundle> = runCatching {
    val trimmed = rawJson.trimStart('\uFEFF').trim()
    if (trimmed.isEmpty()) return@runCatching AccessControlBundle()
    val guard = SafeJsonGuard.validatePayload(trimmed)
    require(guard.isSafe) { guard.reason ?: "Rejected unsafe access bundle JSON." }
    if (trimmed.startsWith("[")) {
      return@runCatching AccessControlBundle(applications = parseBetaApplications(trimmed).getOrThrow())
    }
    val root = JSONObject(trimmed)
    val appArr = root.optJSONArray("applications") ?: JSONArray()
    val apps =
      buildList {
        for (i in 0 until appArr.length()) {
          val o = appArr.optJSONObject(i) ?: continue
          val parsed = jsonToApplication(o)
          if (parsed.applicationId.isNotBlank() &&
              (parsed.applicantEmail.isNotBlank() || parsed.userHandle.isNotBlank() || parsed.applicantName.isNotBlank())) {
            add(parsed)
          }
        }
      }
    val ctrlArr = root.optJSONArray("track_controls") ?: JSONArray()
    val controls =
      buildList {
        for (i in 0 until ctrlArr.length()) {
          val o = ctrlArr.optJSONObject(i) ?: continue
          val parsed = jsonToTrackControl(o)
          if (parsed.device.isNotBlank() && parsed.region.isNotBlank()) {
            add(parsed)
          }
        }
      }
    val delArr = root.optJSONArray("deleted_ids") ?: JSONArray()
    val deletedIds =
      buildSet {
        for (i in 0 until delArr.length()) {
          val id = delArr.optString(i).trim().lowercase()
          if (id.isNotBlank()) add(id)
        }
      }
    val tombArr = root.optJSONArray("tombstones") ?: JSONArray()
    val tombstones =
      buildList {
        for (i in 0 until tombArr.length()) {
          val o = tombArr.optJSONObject(i) ?: continue
          val t = jsonToTombstone(o)
          if (t.id.isNotBlank()) add(t)
        }
      }
    val allDeleted = deletedIds + tombstones.map { it.normalizedId() }
    val activeApps = apps.filterNot { it.applicationId.trim().lowercase() in allDeleted }
    AccessControlBundle(
      applications = activeApps,
      trackControls = controls,
      deletedIds = allDeleted,
      tombstones = tombstones,
      betaFormSchema = jsonToBetaFormSchema(root.optJSONObject("beta_form_schema")),
      updatedAt = root.optString("updated_at", root.optString("updatedAt")),
    )
  }

  fun serializeBetaApplications(
    applications: List<BetaApplication>,
    updatedAtIso: String = "",
  ): String =
    serializeAccessControlBundle(
      bundle = AccessControlBundle(applications = applications, updatedAt = updatedAtIso),
      updatedAtIso = updatedAtIso,
    )

  fun parseBetaApplications(rawJson: String): Result<List<BetaApplication>> =
    parseAccessControlBundle(rawJson).map { it.applications }

  fun serializeSingleApplication(app: BetaApplication): String =
    normalizePrettyJson(applicationToJson(app).toString(2))

  fun parseSingleApplication(rawJson: String): Result<BetaApplication> = runCatching {
    val trimmed = rawJson.trimStart('\uFEFF').trim()
    if (trimmed.startsWith("[") || trimmed.contains("\"applications\"")) {
      val list = parseBetaApplications(trimmed).getOrThrow()
      require(list.isNotEmpty()) { "No application found in input." }
      return@runCatching list.first()
    }
    val app = jsonToApplication(JSONObject(trimmed))
    require(app.applicantName.isNotBlank() && app.applicantEmail.isNotBlank() && app.device.isNotBlank()) {
      "Application must include name, email, and phone model."
    }
    if (app.applicationId.isBlank()) {
      app.copy(applicationId = "app-${app.device}-${app.track.wireValue}-${System.currentTimeMillis()}")
    } else {
      app
    }
  }
}

