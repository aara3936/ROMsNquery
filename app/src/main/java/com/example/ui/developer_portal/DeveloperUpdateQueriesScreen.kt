package com.example.ui.developer_portal

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.OtaRelease
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.domain.IntegrityCheckResult
import com.example.domain.OtaAdminOperations
import com.example.domain.OtaIntegrityGuard
import com.example.domain.OtaResolver
import com.example.domain.TraceStep
import com.example.domain.UpdateQueryFilter
import com.example.domain.UpdateQueryPreset
import com.example.domain.UpdateQuerySort
import com.example.domain.UpdateResolution
import com.example.ui.DeveloperSection
import com.example.ui.NextOsUiState
import com.example.ui.components.ChannelBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ForgeButton
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeTextField
import com.example.ui.components.ReleaseStatusBadge
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.SystemFontCaption
import com.example.ui.theme.TABULAR_NUMBERS
import com.example.ui.theme.adaptiveSemanticInk
import com.example.ui.theme.forgeItemMotion
import com.example.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperUpdateQueriesScreen(
  uiState: NextOsUiState,
  onUpdateQueryFilter: ((UpdateQueryFilter) -> UpdateQueryFilter) -> Unit,
  onEditRelease: (OtaRelease) -> Unit,
  onCloneRelease: (OtaRelease) -> Unit,
  onSetReleaseStatus: (path: String, releaseId: String, status: ReleaseStatus) -> Unit,
  onPromoteSlab: (path: String, releaseId: String) -> Unit,
  onToggleStop: (path: String, releaseId: String, reason: String) -> Unit,
  onLogActivity: (action: String, detail: String, isWarning: Boolean) -> Unit,
  onRunPhoneTestDiagnostics: (device: String, region: String, build: String, bucket: Int, allReleases: List<OtaRelease>, resolution: UpdateResolution) -> Unit = { _, _, _, _, _, _ -> },
  onOpenDiagnostics: () -> Unit = {},
  onNavigateSection: (DeveloperSection) -> Unit,
  onMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current
  val reducedMotion = LocalPrefersReducedMotion.current
  val admin = uiState.admin
  val filter = admin.queryFilter

  val indexedReleases =
    remember(admin.stagedManifests) {
      admin.stagedManifests.entries.flatMap { (path, staged) ->
        staged.releases.map { rel -> rel to path }
      }
    }
  val pathByReleaseId = remember(indexedReleases) { indexedReleases.associate { (rel, path) -> rel.releaseId to path } }
  val allReleases = remember(indexedReleases) { indexedReleases.map { it.first } }
  val filtered = remember(allReleases, filter) { OtaAdminOperations.filterReleasesForQuery(allReleases, filter) }

  val knownDevices =
    remember(admin.devices, allReleases) {
      (admin.devices.map { it.codename.lowercase() } + allReleases.map { it.device.lowercase() })
        .filter { it.isNotBlank() }
        .distinct()
        .sorted()
    }
  val coverageDevice =
    when {
      filter.deviceFilter != "ALL" -> filter.deviceFilter
      knownDevices.isNotEmpty() -> knownDevices.first()
      else -> uiState.updater.device.lowercase()
    }
  val coverageRows =
    remember(coverageDevice, admin.regions, allReleases) {
      if (coverageDevice.isBlank()) emptyList()
      else OtaAdminOperations.computeRegionCoverage(coverageDevice, admin.regions, allReleases)
    }

  var testDevice by remember(coverageDevice) { mutableStateOf(coverageDevice) }
  var testRegion by remember { mutableStateOf(admin.regions.firstOrNull { it.isActive }?.code.orEmpty()) }
  var testBuild by remember { mutableStateOf("100") }
  var testBucketInput by remember { mutableStateOf("12") }
  var compatibilityResult by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
  var compatibilityTrace by remember { mutableStateOf<List<TraceStep>>(emptyList()) }

  fun shareExport(title: String, mimeType: String, body: String) {
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, body)
      }
    runCatching {
      context.startActivity(Intent.createChooser(intent, title))
    }.onFailure {
      clipboard.setText(AnnotatedString(body))
      onMessage("Share sheet unavailable. Copied $title instead.")
    }
  }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    if (coverageDevice.isNotBlank()) {
      item(key = "queries_track_match_reasons") {
        val checkRegion = testRegion.ifBlank { admin.regions.firstOrNull { it.isActive }?.code ?: "global" }
        val devAliases =
          admin.devices
            .firstOrNull { it.codename.equals(coverageDevice, ignoreCase = true) }
            ?.aliases
            .orEmpty()
        val liveAvail =
          remember(allReleases, coverageDevice, checkRegion, devAliases, admin.trackControls) {
            com.example.domain.BetaProgramManager.computeTrackAvailability(
              releases = allReleases,
              device = coverageDevice,
              region = checkRegion,
              aliases = devAliases,
              trackControls = admin.trackControls,
            )
          }
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          SectionCard(
            title = "Live Track Match Reasons (${coverageDevice.uppercase()} • ${checkRegion.uppercase()})",
            subtitle = "Deterministic evaluation combining loaded releases and instant Developer Mode gates",
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              listOf(ReleaseChannel.STABLE, ReleaseChannel.STAGED, ReleaseChannel.BETA).forEach { ch ->
                val isOpen = liveAvail.isTrackOpen(ch)
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.Top,
                ) {
                  StatusBadge(
                    text = if (isOpen) "OPEN" else "GATED",
                    color = if (isOpen) StatusEmerald else StatusAmber,
                  )
                  Text(
                    text = com.example.domain.BetaProgramManager.explainTrackState(liveAvail, ch),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }
          }
        }
      }
    }

    item(key = "queries_search_card") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Query & Update Checker",
          subtitle = "Search, inspect exact match reasons, and manage every loaded release in one place",
          trailing = {
            StatusBadge(
              text = "${filtered.size} shown",
              color = if (filtered.isNotEmpty()) StatusEmerald else StatusAmber,
            )
          },
        ) {
          ForgeTextField(
            value = filter.searchText,
            onValueChange = { txt -> onUpdateQueryFilter { it.copy(searchText = txt) } },
            label = { Text("Search phone, build, notes, or link") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
              if (filter.searchText.isNotEmpty()) {
                ForgeIconButton(
                  onClick = { onUpdateQueryFilter { it.copy(searchText = "") } },
                  modifier = Modifier.testTag("query_clear_search"),
                ) {
                  Icon(Icons.Filled.Close, contentDescription = "Clear search")
                }
              }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("query_search_input"),
          )

          Spacer(modifier = Modifier.height(12.dp))
          Text("Status", style = MaterialTheme.typography.labelLarge)
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            UpdateQueryPreset.entries.forEach { preset ->
              ForgeFilterChip(
                selected = filter.preset == preset,
                onClick = { onUpdateQueryFilter { it.copy(preset = preset) } },
                label = { Text(preset.label) },
                modifier = Modifier.testTag("query_preset_${preset.name.lowercase()}"),
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          Text("Stage", style = MaterialTheme.typography.labelLarge)
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ForgeFilterChip(
              selected = filter.adminChannelFilter == null,
              onClick = { onUpdateQueryFilter { it.copy(adminChannelFilter = null) } },
              label = { Text("All Stages") },
            )
            ReleaseChannel.ADMIN_CHANNELS.forEach { ch ->
              ForgeFilterChip(
                selected = filter.adminChannelFilter == ch,
                onClick = { onUpdateQueryFilter { it.copy(adminChannelFilter = ch) } },
                label = { Text(ch.label) },
                modifier = Modifier.testTag("query_channel_${ch.wireValue}"),
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          Text("Sort By", style = MaterialTheme.typography.labelLarge)
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            UpdateQuerySort.entries.forEach { sort ->
              ForgeFilterChip(
                selected = filter.sortBy == sort,
                onClick = { onUpdateQueryFilter { it.copy(sortBy = sort) } },
                label = { Text(sort.label) },
                modifier = Modifier.testTag("query_sort_${sort.name.lowercase()}"),
              )
            }
          }

          if (knownDevices.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text("Phone", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              ForgeFilterChip(
                selected = filter.deviceFilter == "ALL",
                onClick = { onUpdateQueryFilter { it.copy(deviceFilter = "ALL") } },
                label = { Text("All Phones") },
              )
              knownDevices.forEach { dev ->
                ForgeFilterChip(
                  selected = filter.deviceFilter.equals(dev, ignoreCase = true),
                  onClick = { onUpdateQueryFilter { it.copy(deviceFilter = dev) } },
                  label = { Text(dev) },
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          Text("Region", style = MaterialTheme.typography.labelLarge)
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ForgeFilterChip(
              selected = filter.regionFilter == "ALL",
              onClick = { onUpdateQueryFilter { it.copy(regionFilter = "ALL") } },
              label = { Text("All Regions") },
            )
            admin.regions.filter { it.isActive }.forEach { reg ->
              ForgeFilterChip(
                selected = filter.regionFilter.equals(reg.code, ignoreCase = true),
                onClick = { onUpdateQueryFilter { it.copy(regionFilter = reg.code) } },
                label = { Text(reg.code.uppercase()) },
              )
            }
          }
        }
      }
    }

    item(key = "queries_export_card") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Save & Share Reports",
          subtitle = "Export the ${filtered.size} update(s) shown below as a table, file, or short summary",
        ) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeButton(
              onClick = {
                val csv = OtaAdminOperations.exportReleasesCsv(filtered)
                clipboard.setText(AnnotatedString(csv))
                onLogActivity("Copied spreadsheet", "${filtered.size} row(s)", false)
                onMessage("Copied CSV with ${filtered.size} row(s).")
              },
              enabled = filtered.isNotEmpty(),
              modifier = Modifier.testTag("query_export_csv_copy"),
            ) {
              Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Copy CSV")
            }
            ForgeOutlinedButton(
              onClick = {
                val csv = OtaAdminOperations.exportReleasesCsv(filtered)
                onLogActivity("Shared spreadsheet", "${filtered.size} row(s)", false)
                shareExport("Software Updates CSV", "text/csv", csv)
              },
              enabled = filtered.isNotEmpty(),
              modifier = Modifier.testTag("query_export_csv_share"),
            ) {
              Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Share CSV")
            }
            ForgeOutlinedButton(
              onClick = {
                val json = OtaAdminOperations.exportReleasesJson(filtered)
                clipboard.setText(AnnotatedString(json))
                onLogActivity("Copied JSON", "${filtered.size} item(s)", false)
                onMessage("Copied JSON with ${filtered.size} update(s).")
              },
              enabled = filtered.isNotEmpty(),
              modifier = Modifier.testTag("query_export_json_copy"),
            ) {
              Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Copy JSON")
            }
            ForgeOutlinedButton(
              onClick = {
                val stageText = filter.adminChannelFilter?.label ?: "All Stages"
                val summary = OtaAdminOperations.exportQuerySummaryText(filtered, "${filter.preset.label} • $stageText")
                clipboard.setText(AnnotatedString(summary))
                onLogActivity("Shared summary", "${filtered.size} update(s)", false)
                shareExport("Update Report", "text/plain", summary)
              },
              enabled = filtered.isNotEmpty(),
              modifier = Modifier.testTag("query_export_summary"),
            ) {
              Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Share Summary")
            }
          }
        }
      }
    }

    item(key = "queries_results_list") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        if (allReleases.isEmpty()) {
          EmptyStatePanel(
            icon = Icons.Filled.Search,
            title = "No updates loaded yet",
            message = "Load a phone's update files in Devices or Rollout to search, sort, edit, and export reports.",
            actionLabel = "Go to Devices",
            onAction = { onNavigateSection(DeveloperSection.DEVICES) },
          )
        } else if (filtered.isEmpty()) {
          EmptyStatePanel(
            icon = Icons.Filled.Search,
            title = "No updates match",
            message = "Clear your search or reset your filters to see every update again.",
            actionLabel = "Reset Filters",
            onAction = { onUpdateQueryFilter { UpdateQueryFilter() } },
          )
        } else {
          SectionCard(
            title = "Updates (${filtered.size})",
            subtitle = "Use the quick buttons on any card to edit, copy, pause, expand, or stop it safely",
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              filtered.take(40).forEach { rel ->
                val path = pathByReleaseId[rel.releaseId]
                QueryReleaseCard(
                  release = rel,
                  onEdit = { onEditRelease(rel) },
                  onClone = { onCloneRelease(rel) },
                  onPauseOrResume = {
                    if (path != null) {
                      val next = if (rel.status == ReleaseStatus.ACTIVE) ReleaseStatus.PAUSED else ReleaseStatus.ACTIVE
                      onSetReleaseStatus(path, rel.releaseId, next)
                    }
                  },
                  onPromote = { if (path != null) onPromoteSlab(path, rel.releaseId) },
                  onToggleStop = { if (path != null) onToggleStop(path, rel.releaseId, "Stopped from Update Queries") },
                  canMutate = path != null,
                )
              }
              if (filtered.size > 40) {
                Text(
                  text = "Showing the first 40 of ${filtered.size} updates. Export CSV or JSON to view them all.",
                  style = SystemFontCaption,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }

    if (coverageRows.isNotEmpty()) {
      item(key = "queries_region_coverage") {
        Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
          SectionCard(
            title = "Regions Ready: $coverageDevice",
            subtitle = "See which regions already have a safe download for users",
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              coverageRows.forEach { row ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                      text = row.regionCode.uppercase(),
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                      text = row.detail,
                      style = SystemFontCaption,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  StatusBadge(
                    text = row.statusLabel,
                    color =
                      when {
                        row.isReady -> StatusEmerald
                        row.blockedCount > 0 -> StatusCoral
                        else -> StatusAmber
                      },
                  )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
              }
            }
          }
        }
      }
    }

    item(key = "queries_compatibility_test") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        SectionCard(
          title = "Test a Phone",
          subtitle = "Check what update a user would actually see right now",
          trailing = {
            Icon(Icons.Filled.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeTextField(
              value = testDevice,
              onValueChange = { testDevice = it },
              label = { Text("Phone name") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("compat_device_input"),
            )
            ForgeTextField(
              value = testRegion,
              onValueChange = { testRegion = it },
              label = { Text("Region") },
              singleLine = true,
              modifier = Modifier.weight(0.65f).testTag("compat_region_input"),
            )
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ForgeTextField(
              value = testBuild,
              onValueChange = { testBuild = it },
              label = { Text("Current build") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            ForgeTextField(
              value = testBucketInput,
              onValueChange = { testBucketInput = it.filter { ch -> ch.isDigit() }.take(2) },
              label = { Text("Group (0–99)") },
              singleLine = true,
              modifier = Modifier.weight(0.8f),
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
          ForgeButton(
            onClick = {
              val bucket = testBucketInput.toIntOrNull()?.coerceIn(0, 99) ?: 12
              val raw =
                OtaResolver.resolve(
                  releases = allReleases,
                  device = testDevice.trim().lowercase(),
                  region = testRegion.trim().lowercase(),
                  currentIncremental = testBuild.trim(),
                  channelFilter = null,
                  clientBucket = bucket,
                )
              val guarded = OtaIntegrityGuard.guardUserDownloadResolution(raw)
              val outcome =
                when (guarded) {
                  is UpdateResolution.UpdateAvailable ->
                    "Ready: ${guarded.primaryRelease.fromIncremental} -> ${guarded.primaryRelease.toIncremental} (${guarded.primaryRelease.channel.label}) is safe to download." to true
                  is UpdateResolution.BuildHalted ->
                    "Blocked for safety: ${guarded.reasonSummary}" to false
                  is UpdateResolution.ScheduledComingSoon ->
                    "Opening soon: scheduled for ${guarded.publishAtIso.ifBlank { "later" }}." to false
                  is UpdateResolution.StagedNotInSlab ->
                    "Not open for group $bucket yet." to false
                  is UpdateResolution.UpToDate ->
                    "Already up to date." to true
                  is UpdateResolution.NoUpdateAvailable ->
                    "No update found: ${guarded.reason}" to false
                }
              compatibilityResult = outcome
              compatibilityTrace =
                when (guarded) {
                  is UpdateResolution.UpdateAvailable -> guarded.trace
                  is UpdateResolution.BuildHalted -> guarded.trace
                  is UpdateResolution.ScheduledComingSoon -> guarded.trace
                  is UpdateResolution.StagedNotInSlab -> guarded.trace
                  is UpdateResolution.UpToDate -> guarded.trace
                  is UpdateResolution.NoUpdateAvailable -> guarded.trace
                }
              onRunPhoneTestDiagnostics(
                testDevice.trim(),
                testRegion.trim(),
                testBuild.trim(),
                bucket,
                allReleases,
                guarded,
              )
              onLogActivity("Phone test", "$testDevice/$testRegion ($testBuild): ${outcome.first}", !outcome.second)
            },
            modifier = Modifier.fillMaxWidth().testTag("compat_run_test_button"),
          ) {
            Text("Check What This Phone Gets")
          }
          compatibilityResult?.let { (msg, ok) ->
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                  contentDescription = null,
                  tint = if (ok) StatusEmerald else StatusAmber,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = msg,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
              if (compatibilityTrace.isNotEmpty()) {
                Surface(
                  shape = ForgeShapeTokens.Small,
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                  modifier = Modifier.fillMaxWidth().testTag("compat_decision_trace_box"),
                ) {
                  Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = "Step-by-Step Decision Trace (${compatibilityTrace.size})",
                      style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    compatibilityTrace.take(10).forEachIndexed { idx, step ->
                      Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween,
                          verticalAlignment = Alignment.CenterVertically,
                        ) {
                          Text(
                            text = step.routeLabel,
                            style = SystemFontCaption.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                          )
                          StatusBadge(
                            text = if (step.passed) "MATCH" else "SKIP",
                            color = if (step.passed) StatusEmerald else StatusAmber,
                          )
                        }
                        Text(
                          text = step.reason,
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                      if (idx < compatibilityTrace.take(10).lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                      }
                    }
                  }
                }
              }
              ForgeOutlinedButton(
                onClick = onOpenDiagnostics,
                modifier = Modifier.fillMaxWidth().testTag("compat_open_diagnostics_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.BugReport,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Live Logs & Root Cause")
              }
            }
          }
        }
      }
    }

    item(key = "queries_preflight_inspector") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        PreFlightInspectorCard(
          releases = allReleases,
          onMessage = onMessage,
        )
      }
    }

    item(key = "queries_structured_json_preview") {
      Column(modifier = forgeItemMotion(reducedMotion).widthIn(max = 820.dp).fillMaxWidth()) {
        StructuredJsonPreviewCard(
          releases = filtered.ifEmpty { allReleases },
          onMessage = onMessage,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QueryReleaseCard(
  release: OtaRelease,
  onEdit: () -> Unit,
  onClone: () -> Unit,
  onPauseOrResume: () -> Unit,
  onPromote: () -> Unit,
  onToggleStop: () -> Unit,
  canMutate: Boolean,
) {
  val check = OtaIntegrityGuard.validateReleaseForUserDownload(release)
  val isSafe = check is IntegrityCheckResult.Valid
  val isHalted = release.halted || release.status == ReleaseStatus.HALTED
  val checklist = remember(release) { OtaAdminOperations.diagnoseReleaseChecklist(release) }

  Surface(
    shape = ForgeShapeTokens.Small,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
    border =
      BorderStroke(
        1.dp,
        if (isSafe) StatusEmerald.copy(alpha = 0.35f) else StatusCoral.copy(alpha = 0.35f),
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        StatusBadge(
          text = if (isSafe) "Ready" else "Blocked",
          color = if (isSafe) StatusEmerald else StatusCoral,
        )
        ChannelBadge(release.channel)
        ReleaseStatusBadge(release.status)
      }
      Text(
        text = "${release.device} • ${release.region.uppercase()}  (${release.fromIncremental} -> ${release.toIncremental})",
        style = MaterialTheme.typography.titleSmall.copy(
          fontWeight = FontWeight.SemiBold,
          fontFeatureSettings = TABULAR_NUMBERS,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text =
          "${Formatters.formatBytes(release.sizeBytes)} • Open to ${release.rolloutSlab.formattedWindow()}",
        style = SystemFontCaption,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      val isDarkRow = MaterialTheme.colorScheme.background.red < 0.2f
      if (!isSafe) {
        val issues = checklist.filter { !it.ok }
        if (issues.isNotEmpty()) {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            issues.forEach { issue ->
              Text(
                text = "• Fix ${issue.label}: ${issue.detail}",
                style = SystemFontCaption,
                color = adaptiveSemanticInk(StatusCoral, isDarkRow),
              )
            }
          }
        }
      }
      if (release.releaseId.isNotBlank()) {
        Text(
          text = release.releaseId,
          style = SystemFontCaption.copy(fontFamily = MonoFontFamily),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        ForgeOutlinedButton(
          onClick = onEdit,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          modifier = Modifier.testTag("query_edit_${release.releaseId}"),
        ) {
          Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Edit")
        }
        ForgeOutlinedButton(
          onClick = onClone,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          modifier = Modifier.testTag("query_clone_${release.releaseId}"),
        ) {
          Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Copy")
        }
        if (canMutate) {
          ForgeOutlinedButton(
            onClick = onPauseOrResume,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Icon(
              imageVector = if (release.status == ReleaseStatus.ACTIVE) Icons.Filled.PauseCircle else Icons.Filled.PlayArrow,
              contentDescription = null,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(if (release.status == ReleaseStatus.ACTIVE) "Pause" else "Resume")
          }
          ForgeOutlinedButton(
            onClick = onPromote,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Next Group")
          }
          ForgeOutlinedButton(
            onClick = onToggleStop,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          ) {
            val toggleInk = adaptiveSemanticInk(if (isHalted) StatusEmerald else StatusCoral, isDarkRow)
            Icon(
              imageVector = if (isHalted) Icons.Filled.PlayArrow else Icons.Filled.StopCircle,
              contentDescription = null,
              tint = toggleInk,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(if (isHalted) "Unstop" else "Stop", color = toggleInk)
          }
        }
      }
    }
  }
}
