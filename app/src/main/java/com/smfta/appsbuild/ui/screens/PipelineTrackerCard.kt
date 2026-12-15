package com.smfta.appsbuild.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smfta.appsbuild.ui.theme.*
import com.smfta.appsbuild.ui.viewmodel.UiState
import java.time.Duration
import java.time.Instant

private enum class StageState { DONE, RUNNING, PENDING, FAILED }

private data class PipelineStage(
    val number: Int,
    val title: String,
    val detail: String,
    val state: StageState
)

private fun formatStepDuration(startedAt: String?, completedAt: String?): String {
    if (startedAt.isNullOrBlank() || completedAt.isNullOrBlank()) return ""
    return runCatching {
        val secs = Duration.between(Instant.parse(startedAt), Instant.parse(completedAt)).seconds
        if (secs < 0) "" else if (secs >= 60) "${secs / 60}m ${secs % 60}s" else "${secs}s"
    }.getOrDefault("")
}

@Composable
fun MasterPipelineCard(ui: UiState, modifier: Modifier = Modifier) {
    var expandCloudSteps by remember { mutableStateOf(true) }

    val project = ui.selectedProject
    val build = ui.activeBuild
    val hasRepo = ui.selectedRepo != null || !project?.githubRepo.isNullOrBlank()
    val isSyncing = ui.syncProgress > 0f && ui.syncProgress < 1f
    val syncDone = ui.syncProgress >= 1f || build != null
    val buildStatus = build?.status?.uppercase().orEmpty()
    val isBuilding = buildStatus in setOf("QUEUED", "IN_PROGRESS", "REQUESTED", "WAITING")
    val buildSucceeded = buildStatus == "SUCCESS"
    val buildFailed = buildStatus in setOf("FAILURE", "FAILED", "CANCELLED")
    val verified = ui.verificationResult?.verified == true

    val stages = listOf(
        PipelineStage(
            1, "Project Imported",
            project?.let { "${it.name} • ${it.fileCount} files" } ?: "Import a ZIP, HTML, or Website project",
            if (project != null) StageState.DONE else StageState.PENDING
        ),
        PipelineStage(
            2, "Structure & Gradle Check",
            ui.repairReport?.summary ?: if (project?.isGradleProject == true) "Gradle structure detected" else "Waiting for Gradle project",
            when {
                ui.repairReport?.isReadyForBuild == true -> StageState.DONE
                project?.isGradleProject == true -> StageState.DONE
                project != null -> StageState.RUNNING
                else -> StageState.PENDING
            }
        ),
        PipelineStage(
            3, "Branding & Build Config",
            "${ui.buildAppName} • v${ui.buildVersionName} (${ui.buildType})",
            if (ui.buildPackageName.contains(".")) StageState.DONE else StageState.PENDING
        ),
        PipelineStage(
            4, "GitHub & Repository",
            if (hasRepo) (ui.selectedRepo?.full_name ?: project?.githubRepo.orEmpty()) else "Connect GitHub & choose repo",
            if (ui.githubConnected && hasRepo) StageState.DONE else StageState.PENDING
        ),
        PipelineStage(
            5, "Parallel Source Sync",
            when {
                isSyncing -> "Uploading ${(ui.syncProgress * 100).toInt()}%"
                syncDone -> "Synced to GitHub"
                else -> "Ready to sync"
            },
            when {
                isSyncing -> StageState.RUNNING
                syncDone -> StageState.DONE
                else -> StageState.PENDING
            }
        ),
        PipelineStage(
            6, "Workflow Verified",
            when (ui.workflowInstalled) {
                true -> "smfta-android-build.yml ready"
                false -> "Will auto-install before build"
                else -> "Not checked yet"
            },
            if (ui.workflowInstalled == true || build != null) StageState.DONE else StageState.PENDING
        ),
        PipelineStage(
            7, "Cloud Build Steps",
            when {
                buildSucceeded -> "Completed (${ui.activeBuildSteps.size} steps)"
                buildFailed -> "Build failed"
                isBuilding -> "Running on GitHub Actions…"
                else -> "Waiting to dispatch"
            },
            when {
                buildSucceeded -> StageState.DONE
                buildFailed -> StageState.FAILED
                isBuilding -> StageState.RUNNING
                else -> StageState.PENDING
            }
        ),
        PipelineStage(
            8, "AI Auto-Heal",
            if (buildFailed) ui.repairStage else "Standby (only if build fails)",
            when {
                buildFailed && ui.repairBuildResult == "IN_PROGRESS" -> StageState.RUNNING
                buildFailed && ui.aiAnalysis != null -> StageState.DONE
                else -> StageState.PENDING
            }
        ),
        PipelineStage(
            9, "Verify Artifact & Signature",
            ui.verificationResult?.verification_status ?: if (buildSucceeded) "Ready to verify" else "Waiting for artifact",
            when {
                verified -> StageState.DONE
                ui.verificationResult?.verification_status == "FAILED" -> StageState.FAILED
                buildSucceeded -> StageState.RUNNING
                else -> StageState.PENDING
            }
        ),
        PipelineStage(
            10, "Ready to Install APK",
            ui.downloadedApkFile?.name ?: if (verified) "Verified & ready" else "Download APK to install",
            if (verified && ui.downloadedApkFile?.exists() == true) StageState.DONE else StageState.PENDING
        )
    )

    NeonSpectrumCard(
        startColor = CyanBlue,
        endColor = ElectricPurple,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Timeline, contentDescription = null, tint = CyanBlue, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("10-Stage Build Pipeline", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            val doneCount = stages.count { it.state == StageState.DONE }
            StatusBadge("$doneCount/10", if (doneCount == 10) EmeraldGreen else CyanBlue)
        }

        if (isSyncing) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { ui.syncProgress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                color = NeonOrangeGlow
            )
        }

        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            stages.forEach { stage ->
                val (color, symbol) = when (stage.state) {
                    StageState.DONE -> EmeraldGreen to "✓"
                    StageState.RUNNING -> CyanBlue to "⟳"
                    StageState.FAILED -> CrimsonError to "✕"
                    StageState.PENDING -> TextMuted to "○"
                }
                val isStep7 = stage.number == 7 && ui.activeBuildSteps.isNotEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .then(if (isStep7) Modifier.clickable { expandCloudSteps = !expandCloudSteps } else Modifier)
                        .padding(vertical = 3.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(color.copy(alpha = 0.16f))
                            .border(1.dp, color.copy(alpha = 0.6f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(symbol, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${stage.number}. ${stage.title}",
                            color = if (stage.state == StageState.PENDING) TextSecondary else TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (stage.state == StageState.RUNNING) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            stage.detail,
                            color = TextMuted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isStep7) {
                        Icon(
                            if (expandCloudSteps) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Toggle GitHub steps",
                            tint = CyanBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (isStep7) {
                    AnimatedVisibility(visible = expandCloudSteps) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 32.dp, top = 2.dp, bottom = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(CardDark.copy(alpha = 0.75f))
                                .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ui.activeBuildSteps.forEach { step ->
                                val st = if (step.status.equals("completed", true)) {
                                    (step.conclusion ?: "success").uppercase()
                                } else step.status.uppercase()
                                val stepColor: Color = when (st) {
                                    "SUCCESS" -> EmeraldGreen
                                    "FAILURE", "CANCELLED" -> CrimsonError
                                    "IN_PROGRESS", "QUEUED" -> CyanBlue
                                    "SKIPPED" -> TextMuted
                                    else -> TextSecondary
                                }
                                val dur = formatStepDuration(step.startedAt, step.completedAt)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${step.number}. ${step.name}",
                                        fontSize = 10.sp,
                                        color = if (st == "SKIPPED") TextMuted else TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (dur.isNotBlank()) {
                                        Text(dur, fontSize = 9.sp, color = TextSecondary, modifier = Modifier.padding(horizontal = 6.dp))
                                    }
                                    Text(st, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = stepColor)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
