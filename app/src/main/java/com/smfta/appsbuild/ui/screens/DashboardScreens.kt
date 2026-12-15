package com.smfta.appsbuild.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smfta.appsbuild.R
import com.smfta.appsbuild.ui.theme.*
import com.smfta.appsbuild.ui.viewmodel.MainViewModel

@Composable
fun OverviewDashboardScreen(
    vm: MainViewModel,
    onNavigate: (String) -> Unit
) {
    val projects by vm.projects.collectAsState()
    val builds by vm.builds.collectAsState()
    val artifacts by vm.artifacts.collectAsState()
    val settings by vm.settings.collectAsState()
    val notifications by vm.notifications.collectAsState()

    val ui by vm.ui.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GraphiteBlack)
    ) {
        SmftaBrandHeader(
            userInitial = settings.githubUsername.ifBlank { "S" },
            notificationCount = notifications.count { !it.isRead },
            onNotificationsClick = { onNavigate("notifications") },
            onProfileClick = { onNavigate("user_profile") }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Active Build Banner
            ui.activeBuild?.let { ab ->
                item {
                    val bColor = when (ab.status.uppercase()) {
                        "SUCCESS" -> EmeraldGreen
                        "FAILURE", "CANCELLED" -> CrimsonError
                        else -> CyanBlue
                    }
                    NeonSpectrumCard(
                        startColor = bColor,
                        endColor = ElectricPurple,
                        onClick = { onNavigate("live_build_logs") },
                        contentPadding = PaddingValues(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.RocketLaunch, contentDescription = null, tint = bColor, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Active Build • ${ab.project_name}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Run #${ab.github_run_id} • ${ab.github_branch}", fontSize = 11.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            StatusBadge(ab.status, bColor)
                        }
                    }
                }
            }

            // Simple Hero Card
            item {
                GlassCard(
                    accentColor = NeonOrange,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "SMFTA App Builder",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Import a ZIP or HTML project, auto-repair, and build an APK in one tap.",
                                fontSize = 12.sp,
                                color = TextSecondary,
                                lineHeight = 16.sp
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        StatusBadge(
                            label = if (settings.githubUsername.isNotBlank()) "GitHub OK" else "Connect GitHub",
                            color = if (settings.githubUsername.isNotBlank()) EmeraldGreen else AmberWarning
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    GradientButton(
                        text = "Import ZIP or HTML Project",
                        icon = Icons.Default.FolderZip,
                        onClick = { onNavigate("import_project") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Quick Resume Card for active or most recent project
            val resumeProject = ui.selectedProject ?: projects.firstOrNull()
            if (resumeProject != null) {
                item {
                    NeonSpectrumCard(
                        startColor = EmeraldGreen,
                        endColor = CyanBlue,
                        contentPadding = PaddingValues(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = EmeraldGreen, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Quick Resume: ${resumeProject.name}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${resumeProject.sourceType.uppercase()} • ${resumeProject.fileCount} files • ${resumeProject.packageName}",
                                    fontSize = 10.sp,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    vm.selectProject(resumeProject)
                                    onNavigate("file_explorer")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, tint = CyanBlue, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Files", color = CyanBlue, fontSize = 12.sp)
                            }
                            GradientButton(
                                text = "Build",
                                icon = Icons.Default.RocketLaunch,
                                accentStart = NeonOrangeGlow,
                                accentEnd = ElectricPurple,
                                onClick = {
                                    vm.selectProject(resumeProject)
                                    onNavigate("build_apk")
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Compact 4-Stat Strip
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    HomeStatCard("Projects", projects.size.toString(), Icons.Default.Folder, NeonOrangeGlow, Modifier.weight(1f)) {
                        onNavigate("project_library")
                    }
                    HomeStatCard("Builds", builds.size.toString(), Icons.Default.RocketLaunch, ElectricPurple, Modifier.weight(1f)) {
                        onNavigate("build_history")
                    }
                    HomeStatCard("APKs", artifacts.count { it.artifactType.equals("apk", true) }.toString(), Icons.Default.Inventory2, EmeraldGreen, Modifier.weight(1f)) {
                        onNavigate("apk_library")
                    }
                    HomeStatCard("Queue", ui.buildQueue.size.toString(), Icons.Default.Queue, CyanBlue, Modifier.weight(1f)) {
                        onNavigate("build_queue")
                    }
                }
            }

            // Clean Primary Actions List
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeFeatureTile("Build Studio (Auto)", "10-stage pipeline, sync & APK build", Icons.Default.CloudUpload, CyanBlue, Modifier.fillMaxWidth()) {
                        onNavigate("build_apk")
                    }
                    HomeFeatureTile("AI Auto-Fixer", "Before/After diff & auto-rebuild", Icons.Default.AutoFixHigh, ElectricPurple, Modifier.fillMaxWidth()) {
                        onNavigate("ai_fixer")
                    }
                    HomeFeatureTile("Website / HTML to APK", "Online URL, custom icon or offline HTML", Icons.Default.Language, EmeraldGreen, Modifier.fillMaxWidth()) {
                        onNavigate("website_to_apk")
                    }
                    HomeFeatureTile("All Systems Hub", "Browse all 30+ tools in one place", Icons.Default.Apps, NeonGold, Modifier.fillMaxWidth()) {
                        onNavigate("systems_hub")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        HomeFeatureTile("APK Library", "Install & share", Icons.Default.Inventory2, NeonMagenta, Modifier.weight(1f)) {
                            onNavigate("apk_library")
                        }
                        HomeFeatureTile("APK Tools", "Inspect cert", Icons.Default.Build, NeonOrangeGlow, Modifier.weight(1f)) {
                            onNavigate("apk_tools")
                        }
                    }
                }
            }

            // Recent Activity Card
            item {
                GlassCard(
                    accentColor = BorderSubtle,
                    onClick = { onNavigate("build_history") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.History, contentDescription = null, tint = NeonOrangeGlow, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Recent Build", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                            val latest = builds.firstOrNull()
                            Text(
                                latest?.let { "${it.projectName} • ${it.status}" }
                                    ?: "No builds yet. Import a project to start.",
                                fontSize = 11.sp,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        CircularArrowButton(NeonOrangeGlow)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeStatCard(label: String, value: String, icon: ImageVector, color: Color, modifier: Modifier, onClick: () -> Unit) {
    NeonSpectrumCard(
        startColor = color,
        endColor = color.copy(alpha = 0.3f),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
        modifier = modifier
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(8.dp))
            Column {
                Text(value, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
                Text(label, fontSize = 10.sp, color = TextSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun HomeFeatureTile(title: String, subtitle: String, icon: ImageVector, color: Color, modifier: Modifier, onClick: () -> Unit) {
    NeonSpectrumCard(
        startColor = color,
        endColor = ElectricPurple.copy(alpha = 0.45f),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
        modifier = modifier
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(color.copy(alpha = 0.16f))
                    .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, fontSize = 9.sp, color = TextSecondary, maxLines = 2, lineHeight = 12.sp)
            }
            CircularArrowButton(color)
        }
    }
}
