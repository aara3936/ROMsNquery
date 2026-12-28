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
    val cleanName = name.trim()
    val cleanEmail = email.trim().lowercase(Locale.US)
    val cleanHandle = handle.trim().removePrefix("@")
    val cleanDevice = resolvedDevice.trim().lowercase(Locale.US)
    val cleanRegion = region.trim().lowercase(Locale.US)
    val cleanBuild = currentBuild.trim()
    val cleanNote = note.trim()
    val hasValidEmail = cleanEmail.isNotBlank() && cleanEmail.contains("@") && cleanEmail.contains(".")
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
