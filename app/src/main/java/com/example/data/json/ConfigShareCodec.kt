package com.example.data.json

import android.net.Uri
import com.example.data.model.ShareableOtaConfig
import java.net.URLDecoder
import java.net.URLEncoder
import org.json.JSONObject

object ConfigShareCodec {

  const val DEEP_LINK_SCHEME = "nextos"
  private const val LEGACY_DEEP_LINK_SCHEME = "otaforge"

  fun encodeToJson(config: ShareableOtaConfig): String {
    val obj =
      JSONObject().apply {
        put("format", "nextos-share-v1")
        put("owner", config.owner.trim())
        put("repo", config.repo.trim())
        put("branch", config.branch.trim().ifEmpty { "main" })
        put("data_root", config.dataRoot.trim().ifEmpty { "releases" })
        put("device", config.device.trim().lowercase())
        put("region", config.region.trim().lowercase())
        if (!config.channel.isNullOrBlank()) {
          put("channel", config.channel.trim().lowercase())
        }
      }
    return obj.toString(2)
  }

  fun encodeToDeepLink(config: ShareableOtaConfig): String {
    fun enc(v: String): String = URLEncoder.encode(v.trim(), "UTF-8")
    val base =
      "$DEEP_LINK_SCHEME://config?owner=${enc(config.owner)}&repo=${enc(config.repo)}" +
        "&branch=${enc(config.branch.ifBlank { "main" })}" +
        "&root=${enc(config.dataRoot.ifBlank { "releases" })}" +
        "&device=${enc(config.device.lowercase())}" +
        "&region=${enc(config.region.lowercase())}"
    return if (!config.channel.isNullOrBlank()) {
      "$base&channel=${enc(config.channel.lowercase())}"
    } else {
      base
    }
  }

  private fun isSupportedDeepLink(value: String): Boolean =
    value.startsWith("$DEEP_LINK_SCHEME://", ignoreCase = true) ||
      value.startsWith("$LEGACY_DEEP_LINK_SCHEME://", ignoreCase = true)

  fun parse(rawInput: String): Result<ShareableOtaConfig> = runCatching {
    val trimmed = rawInput.trim()
    require(trimmed.isNotEmpty()) { "Paste a nextos://config link or JSON share snippet." }
    if (isSupportedDeepLink(trimmed)) {
      val query = trimmed.substringAfter("?", "")
      require(query.isNotEmpty()) { "Missing query parameters in NextOS share link." }
      val params =
        query.split("&").mapNotNull { part ->
          val idx = part.indexOf('=')
          if (idx <= 0) null
          else {
            val k = URLDecoder.decode(part.substring(0, idx), "UTF-8")
            val v = URLDecoder.decode(part.substring(idx + 1), "UTF-8")
            k to v
          }
        }.toMap()
      val owner = params["owner"]?.trim().orEmpty()
      val repo = params["repo"]?.trim().orEmpty()
      require(owner.isNotEmpty() && repo.isNotEmpty()) {
        "Share link must include both 'owner' and 'repo'."
      }
      ShareableOtaConfig(
        owner = owner,
        repo = repo,
        branch = params["branch"]?.trim().orEmpty().ifEmpty { "main" },
        dataRoot = (params["root"] ?: params["data_root"])?.trim().orEmpty().ifEmpty { "releases" },
        device = params["device"]?.trim()?.lowercase().orEmpty(),
        region = params["region"]?.trim()?.lowercase().orEmpty().ifEmpty { "in" },
        channel = params["channel"]?.trim()?.lowercase()?.ifEmpty { null },
      )
    } else {
      val obj = JSONObject(trimmed)
      val owner = obj.optString("owner").trim()
      val repo = obj.optString("repo").trim()
      require(owner.isNotEmpty() && repo.isNotEmpty()) {
        "Share JSON must include non-empty 'owner' and 'repo'."
      }
      ShareableOtaConfig(
        owner = owner,
        repo = repo,
        branch = obj.optString("branch", "main").trim().ifEmpty { "main" },
        dataRoot =
          obj.optString("data_root", obj.optString("dataRoot", "releases"))
            .trim()
            .ifEmpty { "releases" },
        device = obj.optString("device").trim().lowercase(),
        region = obj.optString("region", "in").trim().lowercase().ifEmpty { "in" },
        channel = obj.optString("channel").trim().lowercase().ifEmpty { null },
      )
    }
  }

  fun parseAndroidUri(uri: Uri?): Result<ShareableOtaConfig>? {
    val raw = uri?.toString() ?: return null
    if (!isSupportedDeepLink(raw)) return null
    return parse(raw)
  }
}
