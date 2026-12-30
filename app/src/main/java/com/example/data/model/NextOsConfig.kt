package com.example.data.model

/**
 * Centralized NextOS product branding, endpoint, and user-agent constants.
 */
object NextOsConfig {
  const val APP_NAME: String = "NextOS"
  const val APP_TAGLINE: String = "Clean OS Updater & Release Studio"
  const val AI_AGENT_NAME: String = "NextOS AI Studio"
  const val USER_AGENT: String = "NextOS/${OtaV5Version.DISPLAY_VERSION} (Android)"
  const val DEFAULT_GEMINI_ENDPOINT: String = "https://generativelanguage.googleapis.com"
  const val CONFIG_FILE: String = "nextos.config.json"

  val DISPLAY_VERSION: String
    get() = OtaV5Version.DISPLAY_VERSION

  val VERSION_CODE: Int
    get() = OtaV5Version.APP_VERSION_CODE

  val OFFICIAL_RELEASE_SHA256: String
    get() = OtaV5Version.OFFICIAL_RELEASE_SHA256
}
