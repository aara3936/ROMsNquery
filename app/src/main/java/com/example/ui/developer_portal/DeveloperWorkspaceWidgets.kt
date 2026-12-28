package com.example.ui.developer_portal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.json.OtaJsonSchemaValidator
import com.example.data.model.OtaRelease
import com.example.data.model.ReleaseStatus
import com.example.ui.StagedManifest
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.util.Formatters

/**
 * Compact persistent KPI + GitHub sync status bar mounted inside DeveloperPortalShell.
 * Keeps key numbers and sync drift state visible across every Developer workspace tab.
 */
@Composable
internal fun DevWorkspaceStatusStrip(
  palette: DevWorkspacePalette,
  devicesCount: Int,
  openTracksCount: Int,
  pendingBetaCount: Int,
  unsavedManifestsCount: Int,
  hasSavedToken: Boolean,
  isConnected: Boolean,
  lastCommitLabel: String?,
  modifier: Modifier = Modifier,
) {
  val syncColor =
    when {
      unsavedManifestsCount > 0 -> StatusAmber
      isConnected -> StatusEmerald
      else -> palette.onSurfaceMuted
    }
  val syncLabel =
    when {
      unsavedManifestsCount > 0 && hasSavedToken -> "$unsavedManifestsCount Pending Push"
      unsavedManifestsCount > 0 -> "$unsavedManifestsCount Local Drafts • Read-Only"
      !hasSavedToken -> "Read-Only (PAT Unset)"
      !lastCommitLabel.isNullOrBlank() -> "Synced • $lastCommitLabel"
      isConnected -> "Synced with GitHub"
      else -> "Offline / Local"
    }

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .background(palette.rail.copy(alpha = 0.72f))
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 14.dp, vertical = 7.dp)
        .testTag("dev_workspace_status_strip"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Box(
        modifier = Modifier.size(7.dp).clip(CircleShape).background(syncColor),
      )
      Icon(
        imageVector = if (isConnected && unsavedManifestsCount == 0) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
        contentDescription = null,
        tint = syncColor,
        modifier = Modifier.size(14.dp),
      )
      Text(
        text = syncLabel,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = TABULAR_NUMBERS),
        color = syncColor,
        maxLines = 1,
        softWrap = false,
      )
    }

    DevStripPill(label = "Devices", value = devicesCount.toString(), palette = palette)
    DevStripPill(label = "Open Tracks", value = openTracksCount.toString(), palette = palette, accent = if (openTracksCount > 0) StatusEmerald else palette.onSurfaceMuted)
    DevStripPill(label = "Pending Beta", value = pendingBetaCount.toString(), palette = palette, accent = if (pendingBetaCount > 0) StatusAmber else palette.onSurfaceMuted)
    DevStripPill(label = "Push Queue", value = unsavedManifestsCount.toString(), palette = palette, accent = if (unsavedManifestsCount > 0) StatusAmber else palette.onSurfaceMuted)
  }
}

@Composable
private fun DevStripPill(
  label: String,
  value: String,
  palette: DevWorkspacePalette,
  accent: Color = palette.onSurface,
) {
  Surface(
    shape = ForgeShapeTokens.ExtraSmall,
    color = palette.surface,
    border = BorderStroke(1.dp, palette.hairline),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = palette.onSurfaceMuted,
        maxLines = 1,
        softWrap = false,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = TABULAR_NUMBERS),
        color = accent,
        maxLines = 1,
        softWrap = false,
      )
    }
  }
}

private data class ReadinessCheckItem(
  val title: String,
  val detail: String,
  val passed: Boolean,
  val warning: Boolean = false,
)

/**
 * Release Safety Gate shown before publishing staged manifests.
 * Surfaces exact green/amber/red checks without hiding errors behind raw JSON.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PrePublishReadinessChecklist(
  releases: List<OtaRelease>,
  stagedManifests: List<StagedManifest>,
  hasRegisteredDevicesAndRegions: Boolean,
  hasDeltaWithoutFullFallback: Boolean,
  anyManifestInvalid: Boolean,
  modifier: Modifier = Modifier,
) {
  val checks =
    remember(releases, stagedManifests, hasRegisteredDevicesAndRegions, hasDeltaWithoutFullFallback, anyManifestInvalid) {
      val activeReleases = releases.filter { it.status == ReleaseStatus.ACTIVE && !it.halted }
      val pool = activeReleases.ifEmpty { releases }
      val urlsValid = pool.isNotEmpty() && pool.all { Formatters.isValidHttpUrl(it.url) }
      val shasValid = pool.isNotEmpty() && pool.all { Formatters.isValidSha256(it.sha256) }
      val sizesValid = pool.isNotEmpty() && pool.all { it.sizeBytes > 0L }
      val notesPresent = pool.isNotEmpty() && pool.all { it.changelog.isNotBlank() || it.changelogSections.security.isNotBlank() || it.changelogSections.bugFixes.isNotBlank() }

      listOf(
        ReadinessCheckItem(
          title = "Valid HTTPS URLs",
          detail =
            when {
              pool.isEmpty() -> "No releases staged yet"
              urlsValid -> "${pool.size}/${pool.size} download links valid"
              else -> "One or more releases are missing a valid http(s) URL"
            },
          passed = urlsValid,
        ),
        ReadinessCheckItem(
          title = "64-char SHA-256 Checksums",
          detail =
            when {
              pool.isEmpty() -> "Add a release to verify checksums"
              shasValid -> "All active checksums match SHA-256 format"
              else -> "Missing or invalid SHA-256 hash detected"
            },
          passed = shasValid,
        ),
        ReadinessCheckItem(
          title = "Package Size Metadata",
          detail =
            when {
              pool.isEmpty() -> "Waiting for release metadata"
              sizesValid -> "All packages declare byte sizes"
              else -> "Set file size (> 0 bytes) for reliable storage checks"
            },
          passed = sizesValid,
          warning = pool.isNotEmpty() && !sizesValid,
        ),
        ReadinessCheckItem(
          title = "Release Notes / Changelog",
          detail =
            when {
              pool.isEmpty() -> "No changelog entries yet"
              notesPresent -> "Users will see release notes"
              else -> "Optional notes missing on one or more builds"
            },
          passed = notesPresent,
          warning = pool.isNotEmpty() && !notesPresent,
        ),
        ReadinessCheckItem(
          title = "Devices, Regions & Schema",
          detail =
            when {
              anyManifestInvalid -> "Manifest JSON schema validation failed"
              hasDeltaWithoutFullFallback -> "Delta manifest is missing a Full ROM (*) fallback"
              !hasRegisteredDevicesAndRegions -> "Register at least one device & region"
              else -> "Registry targets and JSON schema valid"
            },
          passed = hasRegisteredDevicesAndRegions && !anyManifestInvalid && !hasDeltaWithoutFullFallback,
        ),
      )
    }

  val passedCount = checks.count { it.passed }
  val allReady = passedCount == checks.size
  val headerAccent = if (allReady) StatusEmerald else StatusAmber

  SectionCard(
    title = "Pre-Publish Readiness Gate",
    subtitle = if (allReady) "All $passedCount/${checks.size} safety checks passed" else "$passedCount/${checks.size} checks passed — review before pushing",
    trailing = {
      StatusBadge(
        text = if (allReady) "READY" else "REVIEW",
        color = headerAccent,
      )
    },
    modifier = modifier.testTag("dev_prepublish_checklist"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      checks.forEachIndexed { idx, item ->
        val color =
          when {
            item.passed -> StatusEmerald
            item.warning -> StatusAmber
            else -> StatusCoral
          }
        val icon =
          when {
            item.passed -> Icons.Filled.CheckCircle
            item.warning -> Icons.Filled.Warning
            else -> Icons.Filled.ErrorOutline
          }
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp).padding(top = 1.dp),
          )
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
              text = item.title,
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = item.detail,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        if (idx < checks.lastIndex) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }
      }
    }
  }
}

/**
 * Human-readable diff summary for staged manifests awaiting GitHub push or read-only export.
 * Summarizes added / modified / deleted releases without requiring manual JSON inspection.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StagedChangesSummaryCard(
  stagedManifests: List<StagedManifest>,
  modifier: Modifier = Modifier,
) {
  val pending = remember(stagedManifests) { stagedManifests.filter { it.hasUnsavedChanges } }
  if (pending.isEmpty()) return

  SectionCard(
    title = "Pending Push Summary (${pending.size})",
    subtitle = "Human-readable diff of local edits versus last pulled GitHub state",
    trailing = {
      StatusBadge(text = "UNPUSHED", color = StatusAmber)
    },
    modifier = modifier.testTag("dev_staged_diff_summary"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      pending.forEachIndexed { idx, manifest ->
        val origById = manifest.originalReleases.associateBy { it.releaseId }
        val currById = manifest.releases.associateBy { it.releaseId }
        val addedCount = currById.keys.count { it !in origById }
        val removedCount = origById.keys.count { it !in currById }
        val modifiedCount = currById.count { (id, rel) -> origById[id] != null && origById[id] != rel }
        val schemaValid =
          manifest.jsonParseError == null &&
            (manifest.schemaValidation ?: OtaJsonSchemaValidator.validateManifest(manifest.editableJson)).isValid

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = manifest.path,
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            StatusBadge(
              text = if (schemaValid) "VALID" else "FIX JSON",
              color = if (schemaValid) StatusEmerald else StatusCoral,
            )
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            if (addedCount > 0) StatusBadge(text = "+$addedCount Added", color = StatusEmerald)
            if (modifiedCount > 0) StatusBadge(text = "~$modifiedCount Modified", color = StatusAmber)
            if (removedCount > 0) StatusBadge(text = "-$removedCount Deleted", color = StatusCoral)
            if (addedCount == 0 && modifiedCount == 0 && removedCount == 0) {
              StatusBadge(text = "JSON Reformatted / Edited", color = MaterialTheme.colorScheme.primary)
            }
            if (manifest.deletedReleaseIds.isNotEmpty()) {
              StatusBadge(text = "${manifest.deletedReleaseIds.size} Tombstoned", color = StatusCoral)
            }
          }
          Spacer(modifier = Modifier.width(0.dp))
        }
        if (idx < pending.lastIndex) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }
      }
    }
  }
}
