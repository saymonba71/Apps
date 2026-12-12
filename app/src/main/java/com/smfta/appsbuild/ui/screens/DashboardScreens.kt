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

    val quickTabs = listOf(
        Triple("Overview", Icons.Default.Home, "overview"),
        Triple("Import", Icons.Default.Download, "import_project"),
        Triple("Build APK", Icons.Default.RocketLaunch, "build_apk"),
        Triple("AI Fixer", Icons.Default.AutoFixHigh, "ai_fixer"),
        Triple("Library", Icons.Default.Folder, "apk_library")
    )

    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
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
                contentPadding = PaddingValues(top = 4.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Quick Pill Tabs matching reference Home
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quickTabs) { (label, icon, route) ->
                            val active = route == "overview"
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (active) Brush.horizontalGradient(listOf(NeonOrange, NeonOrangeGlow))
                                        else Brush.horizontalGradient(listOf(CardDark.copy(alpha = 0.9f), CardDark.copy(alpha = 0.9f)))
                                    )
                                    .border(1.dp, if (active) NeonGold else BorderSubtle, RoundedCornerShape(50))
                                    .clickable { if (!active) onNavigate(route) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(icon, contentDescription = null, tint = if (active) Color.White else TextSecondary, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(label, fontSize = 12.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, color = if (active) Color.White else TextPrimary)
                                }
                            }
                        }
                    }
                }

                // Hero Banner with 3D Android Mascot
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF141112), Color(0xFF2B1306), Color(0xFF0A0810)),
                                    start = Offset(0f, 0f),
                                    end = Offset(900f, 450f)
                                )
                            )
                            .border(
                                1.5.dp,
                                Brush.linearGradient(listOf(NeonOrangeGlow.copy(alpha = 0.8f), BorderSubtle, NeonOrange)),
                                RoundedCornerShape(22.dp)
                            )
                            .padding(16.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1.3f)) {
                                Text("Build Android Apps.", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
                                Text("Smarter.", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = NeonOrangeGlow)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Turn your ideas into powerful Android apps with SMFTA Apps Build.",
                                    fontSize = 11.sp,
                                    color = TextSecondary,
                                    lineHeight = 15.sp
                                )
                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(Brush.horizontalGradient(listOf(NeonGold, NeonOrange)))
                                            .clickable { onNavigate("import_project") }
                                            .padding(horizontal = 13.dp, vertical = 8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Download, contentDescription = null, tint = GraphiteBlack, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text("Import Project", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = GraphiteBlack)
                                            Spacer(Modifier.width(3.dp))
                                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = GraphiteBlack, modifier = Modifier.size(13.dp))
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(Color(0xAA161B26))
                                            .border(1.dp, BorderSubtle, RoundedCornerShape(50))
                                            .clickable { onNavigate("github_connect") }
                                            .padding(horizontal = 11.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            if (settings.githubUsername.isNotBlank()) "@${settings.githubUsername}" else "GitHub",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Image(
                                painter = painterResource(id = R.drawable.img_android_hero),
                                contentDescription = "Android Builder Mascot",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(112.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            )
                        }
                    }
                }

                // 3 Stat Cards Row
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        HomeStatCard("Projects", projects.size.toString(), Icons.Default.Folder, NeonOrangeGlow, Modifier.weight(1f)) {
                            onNavigate("project_library")
                        }
                        HomeStatCard("Builds", builds.size.toString(), Icons.Default.RocketLaunch, ElectricPurple, Modifier.weight(1f)) {
                            onNavigate("build_history")
                        }
                        HomeStatCard("APKs", artifacts.count { it.artifactType.equals("apk", true) }.toString(), Icons.Default.Inventory2, EmeraldGreen, Modifier.weight(1f)) {
                            onNavigate("apk_library")
                        }
                    }
                }

                // 2x3 Clean Feature Grid matching reference screenshot
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            HomeFeatureTile("Import Project", "ZIP, Gradle, HTML, APK", Icons.Default.Folder, NeonOrangeGlow, Modifier.weight(1f)) {
                                onNavigate("import_project")
                            }
                            HomeFeatureTile("Cloud Build", "Debug • Release • AAB", Icons.Default.CloudUpload, CyanBlue, Modifier.weight(1f)) {
                                onNavigate("build_apk")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            HomeFeatureTile("AI Fixer", "Analyze errors • Auto-heal", Icons.Default.Memory, ElectricPurple, Modifier.weight(1f)) {
                                onNavigate("ai_fixer")
                            }
                            HomeFeatureTile("Website to APK", "Turn any URL into APK", Icons.Default.Language, EmeraldGreen, Modifier.weight(1f)) {
                                onNavigate("website_to_apk")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            HomeFeatureTile("APK Tools", "Inspect manifest & certs", Icons.Default.Build, CyanBlue, Modifier.weight(1f)) {
                                onNavigate("apk_tools")
                            }
                            HomeFeatureTile("Library", "Your projects & APKs", Icons.Default.LibraryBooks, NeonMagenta, Modifier.weight(1f)) {
                                onNavigate("apk_library")
                            }
                        }
                    }
                }

                // Recent Activity Card
                item {
                    NeonSpectrumCard(
                        startColor = NeonOrangeGlow,
                        endColor = NeonOrange,
                        onClick = { onNavigate("build_history") },
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.History, contentDescription = null, tint = NeonOrangeGlow, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Recent Activity", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                val latest = builds.firstOrNull()
                                Text(
                                    latest?.let { "${it.projectName} • ${it.status}" }
                                        ?: "No recent activity yet. Start by importing a project.",
                                    fontSize = 11.sp,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xFF1D2230),
                                border = BorderStroke(1.dp, BorderSubtle)
                            ) {
                                Text("View All →", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }
                        }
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
