package com.example.data

import android.content.Context
import com.example.data.ai.GeminiAgentClient
import com.example.data.diagnostics.OtaDiagnosticLogger
import com.example.data.download.DownloadHistoryItem
import com.example.data.download.DownloadStatus
import com.example.data.download.IndependentDownloadManager
import com.example.data.model.OtaRelease
import com.example.data.network.GitHubOtaClient
import com.example.data.security.SecureConfigStore

object OtaServiceLocator {
  @Volatile private var gitHubClientInstance: GitHubOtaClient? = null
  @Volatile private var geminiAgentClientInstance: GeminiAgentClient? = null
  @Volatile private var secureStoreInstance: SecureConfigStore? = null
  @Volatile private var downloadManagerInstance: IndependentDownloadManager? = null
  @Volatile private var diagnosticLoggerInstance: OtaDiagnosticLogger? = null

  fun diagnosticLogger(): OtaDiagnosticLogger {
    return diagnosticLoggerInstance
      ?: synchronized(this) {
        diagnosticLoggerInstance ?: OtaDiagnosticLogger().also { diagnosticLoggerInstance = it }
      }
  }

  fun gitHubClient(): GitHubOtaClient {
    return gitHubClientInstance
      ?: synchronized(this) {
        gitHubClientInstance
          ?: GitHubOtaClient(diagnosticLogger = diagnosticLogger()).also {
            gitHubClientInstance = it
          }
      }
  }

  fun geminiAgentClient(): GeminiAgentClient {
    return geminiAgentClientInstance
      ?: synchronized(this) {
        geminiAgentClientInstance
          ?: GeminiAgentClient(gitHubClient().okHttpClient).also { geminiAgentClientInstance = it }
      }
  }

  fun secureStore(context: Context): SecureConfigStore {
    val appCtx = context.applicationContext
    return secureStoreInstance
      ?: synchronized(this) {
        secureStoreInstance ?: SecureConfigStore(appCtx).also { secureStoreInstance = it }
      }
  }

  fun downloadManager(
    context: Context,
    onHistoryPersisted: ((List<DownloadHistoryItem>, List<DownloadHistoryItem>) -> Unit)? = null,
    onVerificationOutcome: ((OtaRelease, DownloadStatus) -> Unit)? = null,
  ): IndependentDownloadManager {
    val appCtx = context.applicationContext
    val existing = downloadManagerInstance
    if (existing != null) {
      if (onHistoryPersisted != null) existing.setHistoryPersistListener(onHistoryPersisted)
      if (onVerificationOutcome != null) existing.setVerificationOutcomeListener(onVerificationOutcome)
      return existing
    }
    return synchronized(this) {
      downloadManagerInstance
        ?: IndependentDownloadManager(
            context = appCtx,
            okHttpClient = gitHubClient().okHttpClient,
            onHistoryPersisted = onHistoryPersisted,
            onVerificationOutcome = onVerificationOutcome,
          )
          .also { downloadManagerInstance = it }
    }
  }
}
