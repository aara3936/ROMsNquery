package com.example.data.json

import com.example.data.model.BuildType
import com.example.data.model.ChangelogSections
import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.RegionRegistryEntry
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.data.model.ScheduleMode
import org.json.JSONArray
import org.json.JSONObject

object OtaJsonCodec {

  fun parseReleases(jsonString: String): Result<List<OtaRelease>> = runCatching {
    val trimmed = jsonString.trim()
    if (trimmed.isEmpty()) return@runCatching emptyList()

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

  private fun parseSingleRelease(obj: JSONObject): OtaRelease {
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
      val mirrorsArray = downloadObj?.optJSONArray("mirrors") ?: obj.optJSONArray("mirrors")
      if (mirrorsArray != null) {
        for (m in 0 until mirrorsArray.length()) {
          val entry = mirrorsArray.optString(m).trim()
          if (entry.isNotEmpty()) add(entry)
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
      status = ReleaseStatus.fromWire(obj.optString("status")),
      minRequiredIncremental = obj.optString("min_required_incremental"),
      forceFullRom = obj.optBoolean("force_full_rom", false),
      url = url,
      sizeBytes = sizeBytes.coerceAtLeast(0L),
      sha256 = sha256,
      md5 = md5,
      gpgSignature = gpgSignature,
      mirrorUrls = mirrors,
      changelog = changelog,
      changelogSections = changelogSections,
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

      array.put(obj)
    }
    return array.toString(2)
  }

  fun serializeRegistry(
    devices: List<DeviceRegistryEntry>,
    regions: List<RegionRegistryEntry>,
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
        }
      )
    }
    root.put("devices", devArr)
    root.put("regions", regArr)
    return root.toString(2)
  }

  fun parseRegistry(jsonString: String): Result<Pair<List<DeviceRegistryEntry>, List<RegionRegistryEntry>>> =
    runCatching {
      val root = JSONObject(jsonString)
      val devArr = root.optJSONArray("devices") ?: JSONArray()
      val regArr = root.optJSONArray("regions") ?: JSONArray()
      val devices = buildList {
        for (i in 0 until devArr.length()) {
          val o = devArr.optJSONObject(i) ?: continue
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
            )
          )
        }
      }
      devices to regions
    }
}
