package com.example.data.json

import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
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

    val rawType =
      obj.optString("package_type").ifBlank { obj.optString("type") }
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

    val startPercent = slabObj?.optInt("start_percent", 0) ?: obj.optInt("start_percent", 0)
    val endPercent = slabObj?.optInt("end_percent", 100) ?: obj.optInt("end_percent", 100)

    return OtaRelease(
      releaseId = releaseId,
      device = device,
      region = region,
      channel = ReleaseChannel.fromWire(obj.optString("channel")),
      fromIncremental = fromInc,
      toIncremental = toInc,
      packageType = packageType,
      rolloutSlab = RolloutSlab(startPercent.coerceIn(0, 100), endPercent.coerceIn(0, 100)),
      scheduleMode = ScheduleMode.fromWire(obj.optString("schedule_mode")),
      publishAt = obj.optString("publish_at"),
      expiresAt = obj.optString("expires_at"),
      status = ReleaseStatus.fromWire(obj.optString("status")),
      url = url,
      sizeBytes = sizeBytes.coerceAtLeast(0L),
      sha256 = sha256,
      mirrorUrls = mirrors,
      changelog = changelog,
    )
  }

  fun serializeReleases(releases: List<OtaRelease>): String {
    val array = JSONArray()
    releases.forEach { release ->
      val obj = JSONObject()
      obj.put("release_id", release.releaseId)
      obj.put("device", release.device)
      obj.put("region", release.region)
      obj.put("channel", release.channel.wireValue)
      obj.put("type", release.packageType.wireValue)
      obj.put("package_type", release.packageType.wireValue)
      obj.put("from_incremental", release.fromIncremental)
      obj.put("to_incremental", release.toIncremental)

      val slab = JSONObject()
      slab.put("start_percent", release.rolloutSlab.startPercent)
      slab.put("end_percent", release.rolloutSlab.endPercent)
      obj.put("rollout_slab", slab)

      obj.put("schedule_mode", release.scheduleMode.wireValue)
      if (release.publishAt.isNotBlank()) obj.put("publish_at", release.publishAt)
      if (release.expiresAt.isNotBlank()) obj.put("expires_at", release.expiresAt)
      obj.put("status", release.status.wireValue)

      // Top-level flat fields for broad client compatibility + structured download block
      obj.put("url", release.url)
      obj.put("size", release.sizeBytes)
      obj.put("sha256", release.sha256)

      val download = JSONObject()
      download.put("url", release.url)
      download.put("size", release.sizeBytes)
      download.put("sha256", release.sha256)
      if (release.mirrorUrls.isNotEmpty()) {
        val mirrorsArr = JSONArray()
        release.mirrorUrls.forEach { mirrorsArr.put(it) }
        download.put("mirrors", mirrorsArr)
      }
      if (release.changelog.isNotBlank()) {
        download.put("changelog", release.changelog)
      }
      obj.put("download", download)

      array.put(obj)
    }
    return array.toString(2)
  }
}
