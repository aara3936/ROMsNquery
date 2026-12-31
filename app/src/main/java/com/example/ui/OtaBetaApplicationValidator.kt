package com.example.ui

import com.example.data.model.BetaApplication
import com.example.data.model.BetaApplicationStatus
import com.example.data.model.BetaFormSchema
import com.example.data.model.ReleaseChannel
import java.util.Locale

internal sealed class BetaValidationResult {
  data class Invalid(val message: String) : BetaValidationResult()

  data class Valid(
    val application: BetaApplication,
    val cleanName: String,
    val cleanEmail: String,
    val cleanHandle: String,
    val cleanDevice: String,
    val normalizedTrack: ReleaseChannel,
  ) : BetaValidationResult()
}

/**
 * Pure validator & builder for Closed Beta Type A applications.
 * Enforces structured form schema rules including optional allowed-region restrictions.
 */
internal object OtaBetaApplicationValidator {

  private fun cleanField(raw: String, maxLen: Int): String =
    raw.replace(Regex("[\\u0000-\\u001F\\u007F]"), " ").trim().take(maxLen)

  private val strictEmailRegex =
    Regex("""^[A-Za-z0-9._%+\-]{1,64}@[A-Za-z0-9.\-]{1,120}\.[A-Za-z]{2,24}$""")

  fun validateAndBuild(
    schema: BetaFormSchema,
    track: ReleaseChannel,
    name: String,
    email: String,
    handle: String,
    resolvedDevice: String,
    region: String,
    currentBuild: String,
    note: String,
    submittedAtIso: String,
    nowMillis: Long = System.currentTimeMillis(),
  ): BetaValidationResult {
    val cleanName = cleanField(name, 80)
    val cleanEmail = cleanField(email, 160).lowercase(Locale.US)
    val cleanHandle = cleanField(handle, 64).removePrefix("@")
    val cleanDevice = cleanField(resolvedDevice, 64).lowercase(Locale.US)
    val cleanRegion = cleanField(region, 32).lowercase(Locale.US)
    val cleanBuild = cleanField(currentBuild, 64)
    val cleanNote = cleanField(note, 500)
    val hasValidEmail = cleanEmail.isNotBlank() && strictEmailRegex.matches(cleanEmail)
    val hasValidContact = hasValidEmail || cleanHandle.isNotBlank()

    if (schema.requireDevice && cleanDevice.isBlank()) {
      return BetaValidationResult.Invalid("Please enter your device model.")
    }
    if (schema.requireRegion && cleanRegion.isBlank()) {
      return BetaValidationResult.Invalid("Please enter your region.")
    }
    val allowedRegions =
      schema.allowedRegionsCsv
        .split(",", ";", " ")
        .map { it.trim().lowercase(Locale.US) }
        .filter { it.isNotEmpty() }
    if (allowedRegions.isNotEmpty() && cleanRegion.isNotBlank() && cleanRegion !in allowedRegions) {
      val formattedAllowed = allowedRegions.joinToString(", ") { it.uppercase(Locale.US) }
      return BetaValidationResult.Invalid(
        "Applications are currently open only for region(s): $formattedAllowed."
      )
    }
    if (schema.showCurrentBuild && schema.requireCurrentBuild && cleanBuild.isBlank()) {
      return BetaValidationResult.Invalid("Please enter your current build.")
    }
    if (schema.showName && schema.requireName && cleanName.isBlank()) {
      return BetaValidationResult.Invalid("Please enter your name.")
    }
    if (schema.showContact && schema.requireContact && !hasValidContact) {
      return BetaValidationResult.Invalid("Please enter a valid email or tester ID/handle.")
    }
    if (schema.showNote && schema.requireNote && cleanNote.isBlank()) {
      return BetaValidationResult.Invalid("Please add a short note.")
    }
    if (cleanEmail.isNotBlank() && !hasValidEmail) {
      return BetaValidationResult.Invalid("Please enter a valid email address or leave email blank.")
    }

    val normalizedTrack = if (track == ReleaseChannel.CB) ReleaseChannel.CB else ReleaseChannel.BETA
    val app =
      BetaApplication(
        applicationId = "app-${cleanDevice.ifBlank { "phone" }}-${normalizedTrack.wireValue}-$nowMillis",
        applicantName = cleanName,
        applicantEmail = cleanEmail,
        userHandle = cleanHandle,
        device = cleanDevice,
        region = cleanRegion,
        track = normalizedTrack,
        currentBuild = cleanBuild,
        note = cleanNote,
        status = BetaApplicationStatus.PENDING,
        submittedAt = submittedAtIso,
        consentAccepted = true,
      )
    return BetaValidationResult.Valid(
      application = app,
      cleanName = cleanName,
      cleanEmail = cleanEmail,
      cleanHandle = cleanHandle,
      cleanDevice = cleanDevice,
      normalizedTrack = normalizedTrack,
    )
  }
}
