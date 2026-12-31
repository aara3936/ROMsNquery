package com.example.ui.developer_portal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.OtaRelease
import com.example.data.model.PromotionPipelineMode
import com.example.data.model.PromotionStageStep
import com.example.data.model.ReleaseChannel
import com.example.data.model.RolloutSlab
import com.example.domain.PromotionPipelineEngine
import com.example.domain.ReadinessGrade
import com.example.domain.ReleaseReadinessReport
import com.example.ui.ReleaseBuilderState
import com.example.ui.components.CollapsibleSection
import com.example.ui.components.ForgeFilterChip
import com.example.ui.components.ForgeIconButton
import com.example.ui.components.ForgeOutlinedButton
import com.example.ui.components.ForgeSwitch
import com.example.ui.components.ForgeTextField
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.TABULAR_NUMBERS

/**
 * Single-Release Auto-Promotion Pipeline Editor for Build Authoring.
 * Lets the admin configure ONE build to auto-graduate across Beta -> Early Access -> Stable
 * (or EA -> Stable, Beta -> Stable, Direct to Stable, or a custom step order) and auto-expand
 * batches on a schedule—no delete/re-create loop required.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PromotionPipelineEditorCard(
  builder: ReleaseBuilderState,
  soakDaysPerWave: Int,
  allStagedReleases: List<OtaRelease>,
  currentUtcIso: (Long) -> String,
  onUpdateBuilder: ((ReleaseBuilderState) -> ReleaseBuilderState) -> Unit,
  modifier: Modifier = Modifier,
) {
  val previewRelease =
    remember(builder) {
      val firstRegion = builder.selectedRegions.firstOrNull().orEmpty().ifBlank { "global" }
      builder.buildReleaseForRegion(firstRegion)
    }
  val readiness =
    remember(previewRelease, allStagedReleases) {
      PromotionPipelineEngine.evaluateReadinessScore(previewRelease, allStagedReleases)
    }
  val readinessColor = readinessGradeColor(readiness.grade)

  Column(modifier = modifier) {
  CollapsibleSection(
    title = "Auto-Promotion Pipeline (One Release, All Tracks)",
    subtitle =
      if (builder.autoPipelineEnabled)
        "${builder.pipelineMode.label} • ${builder.pipelineSteps.size} scheduled step(s)"
      else "Promote a single build through Beta → Early Access → Stable automatically",
    badgeText = if (builder.autoPipelineEnabled) "AUTO • ${readiness.score}%" else "${readiness.score}% READY",
    badgeColor = if (builder.autoPipelineEnabled) StatusEmerald else readinessColor,
    initiallyExpanded = builder.autoPipelineEnabled,
    testTag = "author_auto_pipeline_toggle",
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            "Enable One-Release Auto-Promotion",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          )
          Text(
            "Keep one build ID — automatically expand batches and graduate tracks on schedule.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        ForgeSwitch(
          checked = builder.autoPipelineEnabled,
          onCheckedChange = { enabled ->
            onUpdateBuilder { cur ->
              val nextSteps =
                if (enabled && cur.pipelineSteps.isEmpty()) {
                  PromotionPipelineEngine.buildPresetSteps(cur.pipelineMode, soakDaysPerWave)
                } else {
                  cur.pipelineSteps
                }
              val firstStep = nextSteps.firstOrNull()
              cur.copy(
                autoPipelineEnabled = enabled,
                pipelineStartAtIso =
                  if (enabled && cur.pipelineStartAtIso.isBlank()) currentUtcIso(0L)
                  else cur.pipelineStartAtIso,
                pipelineSteps = nextSteps,
                channel = if (enabled && firstStep != null) firstStep.channel else cur.channel,
                slabStart = if (enabled && firstStep != null) firstStep.slab.startPercent else cur.slabStart,
                slabEnd = if (enabled && firstStep != null) firstStep.slab.endPercent else cur.slabEnd,
              )
            }
          },
          glowColor = StatusEmerald,
          modifier = Modifier.testTag("pipeline_enabled_switch"),
        )
      }

      ReadinessSummaryBanner(readiness = readiness)

      if (builder.autoPipelineEnabled) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        Text("Promotion Pathway", style = MaterialTheme.typography.labelLarge)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          PromotionPipelineMode.entries.forEach { mode ->
            ForgeFilterChip(
              selected = builder.pipelineMode == mode,
              onClick = {
                onUpdateBuilder { cur ->
                  val preset = PromotionPipelineEngine.buildPresetSteps(mode, soakDaysPerWave)
                  val first = preset.firstOrNull()
                  cur.copy(
                    pipelineMode = mode,
                    pipelineSteps = preset,
                    channel = first?.channel ?: cur.channel,
                    slabStart = first?.slab?.startPercent ?: cur.slabStart,
                    slabEnd = first?.slab?.endPercent ?: cur.slabEnd,
                  )
                }
              },
              label = { Text(mode.shortLabel) },
              modifier = Modifier.testTag("pipeline_mode_${mode.wireValue}"),
            )
          }
        }
        Text(
          text = builder.pipelineMode.description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        ForgeTextField(
          value = builder.pipelineStartAtIso,
          onValueChange = { v -> onUpdateBuilder { it.copy(pipelineStartAtIso = v) } },
          label = { Text("Pipeline Start Time (UTC ISO-8601)") },
          singleLine = true,
          textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
          modifier = Modifier.fillMaxWidth().testTag("pipeline_start_at_input"),
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          ForgeOutlinedButton(onClick = { onUpdateBuilder { it.copy(pipelineStartAtIso = currentUtcIso(0L)) } }) {
            Text("Start Now")
          }
          ForgeOutlinedButton(onClick = { onUpdateBuilder { it.copy(pipelineStartAtIso = currentUtcIso(1L)) } }) {
            Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("+1h")
          }
          ForgeOutlinedButton(onClick = { onUpdateBuilder { it.copy(pipelineStartAtIso = currentUtcIso(24L)) } }) {
            Text("+24h")
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Auto-advance by schedule", style = MaterialTheme.typography.bodyMedium)
            Text(
              "Updater checks automatically move to the next track/batch once each time passes.",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          ForgeSwitch(
            checked = builder.pipelineAutoAdvanceByTime,
            onCheckedChange = { checked -> onUpdateBuilder { it.copy(pipelineAutoAdvanceByTime = checked) } },
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Safety health gate", style = MaterialTheme.typography.bodyMedium)
            Text(
              "Pause promotion automatically whenever a build is halted or fails checksum validation.",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          ForgeSwitch(
            checked = builder.pipelineRequireHealthGate,
            onCheckedChange = { checked -> onUpdateBuilder { it.copy(pipelineRequireHealthGate = checked) } },
          )
        }

        Spacer(modifier = Modifier.height(2.dp))
        Text(
          "Scheduled Stages (${builder.pipelineSteps.size})",
          style = MaterialTheme.typography.labelLarge,
        )

        builder.pipelineSteps.forEachIndexed { idx, step ->
          LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = ForgeShapeTokens.Small,
            cornerRadius = ForgeCornerRadius.Small,
            glowColor = trackColor(step.channel),
            contentPadding = 10.dp,
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  modifier = Modifier.weight(1f),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  StatusBadge(text = "#${idx + 1}", color = MaterialTheme.colorScheme.primary)
                  StatusBadge(text = step.channel.label, color = trackColor(step.channel))
                  Text(
                    text = step.slab.formattedWindow(),
                    style =
                      MaterialTheme.typography.labelMedium.copy(
                        fontFamily = MonoFontFamily,
                        fontFeatureSettings = TABULAR_NUMBERS,
                        fontWeight = FontWeight.SemiBold,
                      ),
                    maxLines = 1,
                  )
                }
                StatusBadge(
                  text = PromotionPipelineEngine.formatOffsetLabel(step.offsetHours),
                  color = MaterialTheme.colorScheme.secondary,
                )
                if (builder.pipelineSteps.size > 1) {
                  ForgeIconButton(
                    onClick = {
                      onUpdateBuilder { cur ->
                        val updated = cur.pipelineSteps.filterIndexed { i, _ -> i != idx }
                        cur.copy(pipelineMode = PromotionPipelineMode.CUSTOM, pipelineSteps = updated)
                      }
                    },
                  ) {
                    Icon(
                      Icons.Filled.Delete,
                      contentDescription = "Remove pipeline step ${idx + 1}",
                      tint = StatusCoral,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                listOf(ReleaseChannel.BETA, ReleaseChannel.STAGED, ReleaseChannel.STABLE).forEach { ch ->
                  ForgeFilterChip(
                    selected = step.channel == ch,
                    onClick = {
                      onUpdateBuilder { cur ->
                        val updated =
                          cur.pipelineSteps.toMutableList().apply {
                            this[idx] =
                              step.copy(
                                channel = ch,
                                label = "${ch.label} (${step.slab.formattedWindow()})",
                              )
                          }
                        val first = updated.firstOrNull()
                        cur.copy(
                          pipelineMode = PromotionPipelineMode.CUSTOM,
                          pipelineSteps = updated,
                          channel = first?.channel ?: cur.channel,
                        )
                      }
                    },
                    label = { Text(ch.label, style = MaterialTheme.typography.labelSmall) },
                  )
                }
                listOf(
                  RolloutSlab(0, 5),
                  RolloutSlab(0, 10),
                  RolloutSlab(0, 25),
                  RolloutSlab(0, 50),
                  RolloutSlab.FULL_0_100,
                ).forEach { presetSlab ->
                  ForgeFilterChip(
                    selected =
                      step.slab.startPercent == presetSlab.startPercent &&
                        step.slab.endPercent == presetSlab.endPercent,
                    onClick = {
                      onUpdateBuilder { cur ->
                        val updated =
                          cur.pipelineSteps.toMutableList().apply {
                            this[idx] =
                              step.copy(
                                slab = presetSlab,
                                label = "${step.channel.label} (${presetSlab.formattedWindow()})",
                              )
                          }
                        cur.copy(pipelineMode = PromotionPipelineMode.CUSTOM, pipelineSteps = updated)
                      }
                    },
                    label = { Text(presetSlab.formattedWindow(), style = MaterialTheme.typography.labelSmall) },
                  )
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                ForgeTextField(
                  value = step.offsetHours.toString(),
                  onValueChange = { raw ->
                    val parsed = raw.filter(Char::isDigit).toIntOrNull()?.coerceIn(0, 2160) ?: 0
                    onUpdateBuilder { cur ->
                      val updated =
                        cur.pipelineSteps.toMutableList().apply {
                          this[idx] = step.copy(offsetHours = parsed)
                        }
                      cur.copy(pipelineMode = PromotionPipelineMode.CUSTOM, pipelineSteps = updated)
                    }
                  },
                  label = { Text("Wait Hours from Start") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                  modifier = Modifier.weight(1f),
                )
                ForgeOutlinedButton(
                  onClick = {
                    onUpdateBuilder { cur ->
                      val updated =
                        cur.pipelineSteps.toMutableList().apply {
                          this[idx] = step.copy(offsetHours = (step.offsetHours + 24).coerceAtMost(2160))
                        }
                      cur.copy(pipelineMode = PromotionPipelineMode.CUSTOM, pipelineSteps = updated)
                    }
                  },
                ) { Text("+1d") }
              }
            }
          }
        }

        ForgeOutlinedButton(
          onClick = {
            onUpdateBuilder { cur ->
              val last = cur.pipelineSteps.lastOrNull()
              val nextHours = (last?.offsetHours ?: 0) + (soakDaysPerWave.coerceAtLeast(1) * 24)
              val nextStep =
                PromotionStageStep(
                  id = "step_custom_${cur.pipelineSteps.size + 1}",
                  channel = ReleaseChannel.STABLE,
                  slab = RolloutSlab.FULL_0_100,
                  offsetHours = nextHours,
                  label = "Stable (0–100%)",
                )
              cur.copy(
                pipelineMode = PromotionPipelineMode.CUSTOM,
                pipelineSteps = cur.pipelineSteps + nextStep,
              )
            }
          },
          modifier = Modifier.fillMaxWidth().testTag("pipeline_add_step_button"),
        ) {
          Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Add Pipeline Step")
        }
      }
    }
  }
  }
}

/**
 * Compact status & readiness strip shown inside each Staged Release card in Rollout.
 * Clearly shows the current active stage, next automatic promotion countdown, and
 * 0–100% readiness grade.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PromotionPipelineStatusStrip(
  release: OtaRelease,
  allReleasesInManifest: List<OtaRelease>,
  nowMillis: Long = System.currentTimeMillis(),
  modifier: Modifier = Modifier,
) {
  val pipelineState =
    remember(release, nowMillis) {
      PromotionPipelineEngine.resolveEffectiveState(release, nowMillis)
    }
  val readiness =
    remember(release, allReleasesInManifest) {
      PromotionPipelineEngine.evaluateReadinessScore(release, allReleasesInManifest)
    }
  val gradeColor = readinessGradeColor(readiness.grade)

  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      StatusBadge(
        text = "Readiness ${readiness.score}% (${readiness.grade.label})",
        color = gradeColor,
      )
      if (pipelineState.isPipelineActive) {
        StatusBadge(
          text = "Auto-Pipeline: ${release.promotionPipeline?.mode?.shortLabel ?: "Active"}",
          color = MaterialTheme.colorScheme.primary,
        )
        pipelineState.countdownLabel?.let { cd ->
          StatusBadge(text = "Next in $cd", color = StatusAmber)
        }
      }
    }

    if (pipelineState.isPipelineActive && pipelineState.resolvedSteps.isNotEmpty()) {
      val completedOrActive =
        pipelineState.resolvedSteps.count { it.isCompleted || it.isActive }.toFloat()
      val totalSteps = pipelineState.resolvedSteps.size.coerceAtLeast(1).toFloat()
      LinearProgressIndicator(
        progress = { (completedOrActive / totalSteps).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(5.dp).clip(ForgeShapeTokens.Small),
        color = StatusEmerald,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        pipelineState.resolvedSteps.forEachIndexed { idx, rs ->
          val chipColor =
            when {
              rs.isActive -> StatusEmerald
              rs.isCompleted -> MaterialTheme.colorScheme.primary
              else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
          StatusBadge(
            text = "${rs.step.channel.label} ${rs.step.slab.endPercent}%",
            color = chipColor,
          )
          if (idx < pipelineState.resolvedSteps.lastIndex) {
            Icon(
              Icons.AutoMirrored.Filled.ArrowForward,
              contentDescription = null,
              modifier = Modifier.size(12.dp).align(Alignment.CenterVertically),
              tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
          }
        }
      }
      Text(
        text = pipelineState.summary,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    } else if (readiness.grade != ReadinessGrade.READY) {
      Text(
        text = readiness.summary,
        style = MaterialTheme.typography.labelSmall,
        color = gradeColor,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun ReadinessSummaryBanner(readiness: ReleaseReadinessReport) {
  val color = readinessGradeColor(readiness.grade)
  LiquidGlassSurface(
    modifier = Modifier.fillMaxWidth(),
    shape = ForgeShapeTokens.Small,
    cornerRadius = ForgeCornerRadius.Small,
    glowColor = color,
    contentPadding = 10.dp,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector =
              when (readiness.grade) {
                ReadinessGrade.READY -> Icons.Filled.VerifiedUser
                ReadinessGrade.CAUTION -> Icons.Filled.AutoAwesome
                ReadinessGrade.BLOCKED -> Icons.Filled.Warning
              },
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp),
          )
          Text(
            "Promotion Readiness Score",
            style = MaterialTheme.typography.labelLarge,
          )
        }
        StatusBadge(text = "${readiness.score}/100 • ${readiness.grade.label}", color = color)
      }
      LinearProgressIndicator(
        progress = { (readiness.score / 100f).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(ForgeShapeTokens.Small),
        color = color,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
      )
      Text(
        text = readiness.summary,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

private fun readinessGradeColor(grade: ReadinessGrade): Color =
  when (grade) {
    ReadinessGrade.READY -> StatusEmerald
    ReadinessGrade.CAUTION -> StatusAmber
    ReadinessGrade.BLOCKED -> StatusCoral
  }

@Composable
private fun trackColor(channel: ReleaseChannel): Color =
  when (channel) {
    ReleaseChannel.CANARY, ReleaseChannel.CB, ReleaseChannel.BETA -> StatusAmber
    ReleaseChannel.STAGED -> StatusEmerald
    ReleaseChannel.STABLE -> MaterialTheme.colorScheme.primary
    ReleaseChannel.HOTFIX -> StatusCoral
  }
