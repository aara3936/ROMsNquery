package com.example.ui

import com.example.data.model.GitHubConfig
import com.example.data.model.OtaRelease

/**
 * Legacy-compatible manifest & admin UI state wrapper preserved for
 * `com.example.ui.admin` and `com.example.ui.developer_portal` views.
 */
data class OtaForgeUiState(
  val gitHubConfig: GitHubConfig = GitHubConfig(),
  val admin: AdminUiState = AdminUiState(),
  val path: String = "",
  val releases: List<OtaRelease> = emptyList(),
  val editableJson: String = "[]\n",
  val originalJson: String = "[]\n",
  val jsonParseError: String? = null,
  val commitMessage: String = "",
  val hasShaConflict: Boolean = false,
  val remoteSha: String? = null,
  val originalReleases: List<OtaRelease> = emptyList(),
  val lastSyncStatus: String? = null,
) {
  val hasUnsavedChanges: Boolean
    get() = editableJson.trim() != originalJson.trim()

  companion object {
    fun fromNextOsState(state: NextOsUiState): OtaForgeUiState {
      val activePath = state.admin.activeManifestPath
      val staged = activePath?.let { state.admin.stagedManifests[it] }
      return OtaForgeUiState(
        gitHubConfig = state.gitHubConfig,
        admin = state.admin,
        path = staged?.path ?: activePath.orEmpty(),
        releases = staged?.releases ?: emptyList(),
        editableJson = staged?.editableJson ?: "[]\n",
        originalJson = staged?.originalJson ?: "[]\n",
        jsonParseError = staged?.jsonParseError,
        commitMessage = staged?.commitMessage.orEmpty(),
        hasShaConflict = staged?.hasShaConflict ?: false,
        remoteSha = staged?.remoteSha,
        originalReleases = staged?.originalReleases ?: emptyList(),
        lastSyncStatus = staged?.lastSyncStatus ?: state.admin.syncBannerMessage,
      )
    }
  }
}
