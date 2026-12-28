package com.example.domain

import com.example.data.model.DeviceRegistryEntry
import com.example.data.model.OtaRelease
import com.example.data.model.RegionRegistryEntry

data class MergedRegistry(
  val devices: List<DeviceRegistryEntry>,
  val regions: List<RegionRegistryEntry>,
)

object ManifestSyncMerger {

  /**
   * Non-destructive merge for `releases/registry.json`.
   * Preserves all remote devices/regions that were not explicitly removed locally,
   * applies local edits in-place, and appends newly added local entries.
   */
  fun mergeRegistry(
    remoteDevices: List<DeviceRegistryEntry>,
    localDevices: List<DeviceRegistryEntry>,
    removedDeviceCodenames: Set<String> = emptySet(),
    remoteRegions: List<RegionRegistryEntry>,
    localRegions: List<RegionRegistryEntry>,
    removedRegionCodes: Set<String> = emptySet(),
  ): MergedRegistry {
    val removedDevsNorm = removedDeviceCodenames.map { it.trim().lowercase() }.toSet()
    val localDevByCode = linkedMapOf<String, DeviceRegistryEntry>()
    localDevices.forEach { d ->
      val key = d.codename.trim().lowercase()
      if (key.isNotEmpty()) localDevByCode[key] = d
    }

    val mergedDevs = mutableListOf<DeviceRegistryEntry>()
    val seenDevs = mutableSetOf<String>()

    remoteDevices.forEach { r ->
      val key = r.codename.trim().lowercase()
      if (key.isEmpty() || key in removedDevsNorm) return@forEach
      val chosen = localDevByCode[key] ?: r
      if (seenDevs.add(key)) mergedDevs += chosen
    }
    localDevByCode.forEach { (key, d) ->
      if (key !in removedDevsNorm && seenDevs.add(key)) {
        mergedDevs += d
      }
    }

    val removedRegsNorm = removedRegionCodes.map { it.trim().lowercase() }.toSet()
    val localRegByCode = linkedMapOf<String, RegionRegistryEntry>()
    localRegions.forEach { r ->
      val key = r.code.trim().lowercase()
      if (key.isNotEmpty()) localRegByCode[key] = r
    }

    val mergedRegs = mutableListOf<RegionRegistryEntry>()
    val seenRegs = mutableSetOf<String>()

    remoteRegions.forEach { r ->
      val key = r.code.trim().lowercase()
      if (key.isEmpty() || key in removedRegsNorm) return@forEach
      val chosen = localRegByCode[key] ?: r
      if (seenRegs.add(key)) mergedRegs += chosen
    }
    localRegByCode.forEach { (key, r) ->
      if (key !in removedRegsNorm && seenRegs.add(key)) {
        mergedRegs += r
      }
    }

    return MergedRegistry(devices = mergedDevs, regions = mergedRegs)
  }

  /**
   * Non-destructive merge for `releases/{device}/{region}.json`.
   * Preserves concurrent remote builds added since staging while applying staged edits/additions
   * and respecting explicit deletions.
   */
  fun mergeReleasesNonDestructive(
    remoteReleases: List<OtaRelease>,
    stagedReleases: List<OtaRelease>,
    originalStagedReleases: List<OtaRelease>,
    explicitlyDeletedIds: Set<String> = emptySet(),
  ): List<OtaRelease> {
    if (remoteReleases.isEmpty()) return stagedReleases

    val stagedIds = stagedReleases.map { it.releaseId.trim().lowercase() }.toSet()
    val deletedFromBaseline =
      originalStagedReleases
        .map { it.releaseId.trim().lowercase() }
        .filter { it.isNotEmpty() && it !in stagedIds }
    val deletedNorm =
      (explicitlyDeletedIds.map { it.trim().lowercase() } + deletedFromBaseline)
        .filter { it.isNotEmpty() }
        .toSet()

    val usedStagedIndices = mutableSetOf<Int>()
    val merged = mutableListOf<OtaRelease>()

    remoteReleases.forEach { remote ->
      val remoteId = remote.releaseId.trim().lowercase()
      if (remoteId.isNotEmpty() && remoteId in deletedNorm) {
        return@forEach
      }

      val matchIdx =
        stagedReleases.indexOfFirst { staged ->
          staged.releaseId.trim().equals(remote.releaseId.trim(), ignoreCase = true) ||
            (staged.packageType == remote.packageType &&
              staged.fromIncremental.trim().equals(remote.fromIncremental.trim(), ignoreCase = true) &&
              staged.toIncremental.trim().equals(remote.toIncremental.trim(), ignoreCase = true))
        }

      if (matchIdx >= 0) {
        if (usedStagedIndices.add(matchIdx)) {
          merged += stagedReleases[matchIdx]
        }
      } else {
        merged += remote
      }
    }

    stagedReleases.forEachIndexed { idx, staged ->
      if (idx !in usedStagedIndices) {
        merged += staged
      }
    }

    return merged
  }

  /**
   * 3-way/tombstone-wins merge: persistent tombstones ALWAYS win over stale remote or cached
   * entries so deleted devices, manifests, or releases can never resurrect on refresh.
   */
  fun mergeWithTombstonePrecedence(
    remoteReleases: List<OtaRelease>,
    localReleases: List<OtaRelease>,
    originalReleases: List<OtaRelease>,
    tombstoneIds: Set<String>,
  ): List<OtaRelease> {
    val tombstonesNorm = tombstoneIds.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
    val filteredRemote = remoteReleases.filterNot { it.releaseId.trim().lowercase() in tombstonesNorm }
    val filteredLocal = localReleases.filterNot { it.releaseId.trim().lowercase() in tombstonesNorm }
    return mergeReleasesNonDestructive(
      remoteReleases = filteredRemote,
      stagedReleases = filteredLocal,
      originalStagedReleases = originalReleases,
      explicitlyDeletedIds = tombstonesNorm,
    ).filterNot { it.releaseId.trim().lowercase() in tombstonesNorm }
  }

  data class ManifestDiffSummary(
    val path: String,
    val addedIds: List<String>,
    val updatedIds: List<String>,
    val removedIds: List<String>,
    val hasChanges: Boolean,
  ) {
    fun formatOneLine(): String =
      if (!hasChanges) "No changes vs. remote"
      else buildList {
        if (addedIds.isNotEmpty()) add("+${addedIds.size} added")
        if (updatedIds.isNotEmpty()) add("~${updatedIds.size} updated")
        if (removedIds.isNotEmpty()) add("-${removedIds.size} removed")
      }.joinToString(" • ")
  }

  fun computeDiffPreview(
    path: String,
    beforeReleases: List<OtaRelease>,
    afterReleases: List<OtaRelease>,
  ): ManifestDiffSummary {
    val beforeById = beforeReleases.associateBy { it.releaseId.trim().lowercase() }
    val afterById = afterReleases.associateBy { it.releaseId.trim().lowercase() }
    val added = afterById.keys.filter { it.isNotEmpty() && it !in beforeById }.sorted()
    val removed = beforeById.keys.filter { it.isNotEmpty() && it !in afterById }.sorted()
    val updated =
      afterById.keys
        .filter { it.isNotEmpty() && it in beforeById && beforeById[it] != afterById[it] }
        .sorted()
    return ManifestDiffSummary(
      path = path,
      addedIds = added,
      updatedIds = updated,
      removedIds = removed,
      hasChanges = added.isNotEmpty() || updated.isNotEmpty() || removed.isNotEmpty(),
    )
  }
}
