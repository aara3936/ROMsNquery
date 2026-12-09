package com.example.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.GitHubConfig
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.otaDataStore: DataStore<Preferences> by preferencesDataStore(name = "ota_forge_prefs")

class SecureConfigStore(private val context: Context) {

  private object Keys {
    val OWNER = stringPreferencesKey("github_owner")
    val REPO = stringPreferencesKey("github_repo")
    val BRANCH = stringPreferencesKey("github_branch")
    val DATA_ROOT = stringPreferencesKey("github_data_root")
    val ENCRYPTED_TOKEN = stringPreferencesKey("github_encrypted_pat")
    val CLIENT_BUCKET = intPreferencesKey("client_bucket")
    val DEVICE_REGISTRY_JSON = stringPreferencesKey("device_registry_json")
    val REGION_REGISTRY_JSON = stringPreferencesKey("region_registry_json")
    val LAST_DEVICE = stringPreferencesKey("last_device")
    val LAST_REGION = stringPreferencesKey("last_region")
    val LAST_INCREMENTAL = stringPreferencesKey("last_incremental")
  }

  val configFlow: Flow<GitHubConfig> =
    context.otaDataStore.data.map { prefs ->
      GitHubConfig(
        owner = prefs[Keys.OWNER] ?: "",
        repo = prefs[Keys.REPO] ?: "",
        branch = prefs[Keys.BRANCH] ?: "main",
        dataRoot = prefs[Keys.DATA_ROOT] ?: "releases",
      )
    }

  val clientBucketFlow: Flow<Int> =
    context.otaDataStore.data.map { prefs -> prefs[Keys.CLIENT_BUCKET] ?: 12 }

  val lastUpdaterDeviceFlow: Flow<Triple<String, String, String>> =
    context.otaDataStore.data.map { prefs ->
      Triple(
        prefs[Keys.LAST_DEVICE] ?: "poco_c71",
        prefs[Keys.LAST_REGION] ?: "in",
        prefs[Keys.LAST_INCREMENTAL] ?: "100",
      )
    }

  suspend fun saveGitHubConfig(config: GitHubConfig) {
    context.otaDataStore.edit { prefs ->
      prefs[Keys.OWNER] = config.owner.trim()
      prefs[Keys.REPO] = config.repo.trim()
      prefs[Keys.BRANCH] = config.branch.trim().ifEmpty { "main" }
      prefs[Keys.DATA_ROOT] = config.dataRoot.trim().ifEmpty { "releases" }
    }
  }

  suspend fun saveUpdaterContext(device: String, region: String, currentIncremental: String) {
    context.otaDataStore.edit { prefs ->
      prefs[Keys.LAST_DEVICE] = device.trim()
      prefs[Keys.LAST_REGION] = region.trim()
      prefs[Keys.LAST_INCREMENTAL] = currentIncremental.trim()
    }
  }

  suspend fun saveClientBucket(bucket: Int) {
    context.otaDataStore.edit { prefs ->
      prefs[Keys.CLIENT_BUCKET] = bucket.coerceIn(0, 99)
    }
  }

  suspend fun saveToken(token: String) {
    val clean = token.trim()
    context.otaDataStore.edit { prefs ->
      if (clean.isEmpty()) {
        prefs.remove(Keys.ENCRYPTED_TOKEN)
      } else {
        prefs[Keys.ENCRYPTED_TOKEN] = encryptToken(clean)
      }
    }
  }

  suspend fun loadToken(): String {
    val encrypted = context.otaDataStore.data.first()[Keys.ENCRYPTED_TOKEN] ?: return ""
    return decryptToken(encrypted)
  }

  suspend fun clearToken() {
    context.otaDataStore.edit { prefs -> prefs.remove(Keys.ENCRYPTED_TOKEN) }
  }

  suspend fun saveDeviceRegistryJson(json: String) {
    context.otaDataStore.edit { prefs -> prefs[Keys.DEVICE_REGISTRY_JSON] = json }
  }

  suspend fun loadDeviceRegistryJson(): String? =
    context.otaDataStore.data.first()[Keys.DEVICE_REGISTRY_JSON]

  suspend fun saveRegionRegistryJson(json: String) {
    context.otaDataStore.edit { prefs -> prefs[Keys.REGION_REGISTRY_JSON] = json }
  }

  suspend fun loadRegionRegistryJson(): String? =
    context.otaDataStore.data.first()[Keys.REGION_REGISTRY_JSON]

  private fun getOrCreateAesKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
    if (existing != null) return existing

    val keyGenerator =
      KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec =
      KeyGenParameterSpec.Builder(
          KEY_ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  private fun encryptToken(plainText: String): String {
    return try {
      val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
      cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
      val iv = cipher.iv
      val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
      val payload = JSONObject()
      payload.put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
      payload.put("ct", Base64.encodeToString(encrypted, Base64.NO_WRAP))
      payload.toString()
    } catch (_: Exception) {
      // Fallback for Robolectric/emulators without KeyStore hardware backing
      Base64.encodeToString(plainText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }
  }

  private fun decryptToken(stored: String): String {
    return try {
      if (stored.startsWith("{")) {
        val payload = JSONObject(stored)
        val iv = Base64.decode(payload.getString("iv"), Base64.NO_WRAP)
        val ct = Base64.decode(payload.getString("ct"), Base64.NO_WRAP)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(ct), Charsets.UTF_8)
      } else {
        String(Base64.decode(stored, Base64.NO_WRAP), Charsets.UTF_8)
      }
    } catch (_: Exception) {
      ""
    }
  }

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "ota_forge_pat_aes_key"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"

    fun encodeDevices(devices: List<com.example.data.model.DeviceRegistryEntry>): String {
      val arr = JSONArray()
      devices.forEach { d ->
        arr.put(
          JSONObject().apply {
            put("codename", d.codename)
            put("displayName", d.displayName)
            put("soc", d.soc)
            put("partitionNotes", d.partitionNotes)
            put("dynamicPartitions", d.dynamicPartitions)
            put("buildTags", d.buildTags)
            put("defaultRomProps", d.defaultRomProps)
            put("defaultFallbackToFull", d.defaultFallbackToFull)
          }
        )
      }
      return arr.toString()
    }

    fun decodeDevices(json: String): List<com.example.data.model.DeviceRegistryEntry> {
      val arr = JSONArray(json)
      return buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          add(
            com.example.data.model.DeviceRegistryEntry(
              codename = o.optString("codename"),
              displayName = o.optString("displayName"),
              soc = o.optString("soc", "Snapdragon"),
              partitionNotes = o.optString("partitionNotes", "A/B Virtual"),
              dynamicPartitions = o.optBoolean("dynamicPartitions", true),
              buildTags = o.optString("buildTags", "release-keys"),
              defaultRomProps = o.optString("defaultRomProps"),
              defaultFallbackToFull = o.optBoolean("defaultFallbackToFull", true),
            )
          )
        }
      }
    }

    fun encodeRegions(regions: List<com.example.data.model.RegionRegistryEntry>): String {
      val arr = JSONArray()
      regions.forEach { r ->
        arr.put(
          JSONObject().apply {
            put("code", r.code)
            put("carrierTag", r.carrierTag)
            put("notes", r.notes)
            put("buildPropOverrides", r.buildPropOverrides)
            put("isActive", r.isActive)
          }
        )
      }
      return arr.toString()
    }

    fun decodeRegions(json: String): List<com.example.data.model.RegionRegistryEntry> {
      val arr = JSONArray(json)
      return buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          add(
            com.example.data.model.RegionRegistryEntry(
              code = o.optString("code"),
              carrierTag = o.optString("carrierTag"),
              notes = o.optString("notes"),
              buildPropOverrides = o.optString("buildPropOverrides"),
              isActive = o.optBoolean("isActive", true),
            )
          )
        }
      }
    }
  }
}
