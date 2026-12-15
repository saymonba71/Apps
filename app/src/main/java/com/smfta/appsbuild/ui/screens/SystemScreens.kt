package com.smfta.appsbuild.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smfta.appsbuild.BuildConfig
import com.smfta.appsbuild.ui.theme.*
import com.smfta.appsbuild.ui.viewmodel.MainViewModel

@Composable
fun NotificationsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val items by vm.notifications.collectAsState()
    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
            SmftaTopBar("Notifications", "${items.size} Alerts", onBack = onBack) {
                TextButton(onClick = { vm.markNotificationsRead() }) {
                    Text("Mark Read", color = NeonOrangeGlow, fontWeight = FontWeight.Bold)
                }
            }
            if (items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    NeonSpectrumCard(startColor = NeonOrange, endColor = ElectricPurple, modifier = Modifier.padding(24.dp)) {
                        Text("All caught up!", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("No build alerts or notifications right now.", fontSize = 12.sp, color = TextSecondary)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items) { n ->
                        NeonSpectrumCard(
                            startColor = if (n.isRead) BorderSubtle else NeonOrangeGlow,
                            endColor = if (n.isRead) BorderSubtle else ElectricPurple,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(n.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Spacer(Modifier.height(4.dp))
                            Text(n.message, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UserProfileScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val settings by vm.settings.collectAsState()
    val ui by vm.ui.collectAsState()
    val builds by vm.builds.collectAsState()
    val projects by vm.projects.collectAsState()

    val displayName = settings.githubUsername.ifBlank { "SMFTA Developer" }
    val emailLine = settings.driveEmail.ifBlank { "Local Workspace • v${BuildConfig.VERSION_NAME}" }
    val initial = displayName.firstOrNull()?.uppercase() ?: "S"
    val totalBuilds = builds.size
    val successBuilds = builds.count { it.status.equals("SUCCESS", true) }
    val successRate = if (totalBuilds > 0) "${"%.1f".format(successBuilds * 100f / totalBuilds)}%" else "—"

    NeonWaveBackdrop {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .displayCutoutPadding(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CardDark.copy(alpha = 0.9f))
                            .border(1.dp, NeonOrangeGlow.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Profile", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Your Account & Profile Info", color = TextSecondary, fontSize = 11.sp)
                    }
                    IconButton(
                        onClick = { onNavigate("settings") },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(CardDark.copy(alpha = 0.9f))
                            .border(1.dp, BorderSubtle, CircleShape)
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = TextPrimary)
                    }
                }
            }

            // Hero Profile Card
            item {
                NeonSpectrumCard(
                    startColor = NeonOrangeGlow,
                    endColor = NeonMagenta,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size(72.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(70.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(NeonOrangeGlow, NeonMagenta, ElectricPurple)))
                                    .padding(3.dp)
                                    .clip(CircleShape)
                                    .background(CardDark),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(initial, color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .align(Alignment.BottomEnd)
                                    .clip(CircleShape)
                                    .background(CardDark)
                                    .border(1.dp, BorderSubtle, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(13.dp))
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(displayName, color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(emailLine, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(6.dp))
                            val verified = ui.githubConnected || settings.githubUsername.isNotBlank()
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = (if (verified) EmeraldGreen else CyanBlue).copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, (if (verified) EmeraldGreen else CyanBlue).copy(alpha = 0.6f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        if (verified) Icons.Default.CheckCircle else Icons.Default.Devices,
                                        contentDescription = null,
                                        tint = if (verified) EmeraldGreen else CyanBlue,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        if (verified) "GitHub Verified" else "Local Workspace",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (verified) EmeraldGreen else CyanBlue
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Bolt, contentDescription = null, tint = NeonGold, modifier = Modifier.size(32.dp))
                            Text("SMFTA", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            Text("Apps Build", color = NeonOrangeGlow, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 4-Column Stats Row
            item {
                NeonSpectrumCard(
                    startColor = NeonOrange,
                    endColor = ElectricPurple,
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 8.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        ProfileStatTile(Icons.Default.RocketLaunch, "$totalBuilds", "Total Builds", NeonOrangeGlow)
                        ProfileStatTile(Icons.Default.CheckCircle, successRate, "Success Rate", EmeraldGreen)
                        ProfileStatTile(Icons.Default.FolderOpen, "${projects.size}", "Projects", CyanBlue)
                        ProfileStatTile(
                            Icons.Default.CloudDone,
                            if (ui.githubConnected) "On" else "Off",
                            "GitHub",
                            if (ui.githubConnected) NeonGold else TextSecondary
                        )
                    }
                }
            }

            // Vibrant Menu Rows
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProfileMenuRow(
                        icon = Icons.Default.Person,
                        accent = CrimsonError,
                        title = "GitHub Connection",
                        subtitle = if (ui.githubConnected) "Connected as @${settings.githubUsername}" else "Connect with Personal Access Token",
                        onClick = { onNavigate("github_connect") }
                    )
                    ProfileMenuRow(
                        icon = Icons.Default.Shield,
                        accent = NeonMagenta,
                        title = "Security & Privacy",
                        subtitle = "Android Keystore AES-256-GCM encryption",
                        onClick = { onNavigate("security_privacy") }
                    )
                    ProfileMenuRow(
                        icon = Icons.Default.Notifications,
                        accent = NeonOrangeGlow,
                        title = "Notifications",
                        subtitle = "Get build alerts and status updates",
                        onClick = { onNavigate("notifications") }
                    )
                    ProfileMenuRow(
                        icon = Icons.Default.SmartToy,
                        accent = ElectricPurple,
                        title = "AI Providers",
                        subtitle = "${settings.aiProvider.uppercase()} • ${settings.aiModelName}",
                        onClick = { onNavigate("ai_provider_settings") }
                    )
                    ProfileMenuRow(
                        icon = Icons.Default.Palette,
                        accent = EmeraldGreen,
                        title = "Branding Studio",
                        subtitle = "Customize app icon, name & splash screen",
                        onClick = { onNavigate("branding_studio") }
                    )
                    ProfileMenuRow(
                        icon = Icons.Default.Storage,
                        accent = CyanBlue,
                        title = "Google Drive Backup",
                        subtitle = settings.driveEmail.ifBlank { "Back up projects & metadata to Drive" },
                        onClick = { onNavigate("settings") }
                    )
                }
            }

            // Gold Status Banner
            item {
                NeonSpectrumCard(
                    startColor = NeonGold,
                    endColor = NeonOrange,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(NeonGold.copy(alpha = 0.16f))
                                .border(1.dp, NeonGold, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = NeonGold, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SMFTA Workspace", color = NeonGold, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                            Text("Manage cloud & AI connections", color = TextSecondary, fontSize = 11.sp)
                        }
                        Button(
                            onClick = { onNavigate("settings") },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonGold, contentColor = Color(0xFF1A1200)),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text("Manage", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Quick Actions 4-Tile Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Bolt, contentDescription = null, tint = NeonGold, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Quick Actions", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Text(
                            "Settings >",
                            color = NeonOrangeGlow,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { onNavigate("settings") }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickActionTile(Icons.Default.Sync, "Diagnostics", EmeraldGreen, Modifier.weight(1f)) {
                            onNavigate("system_diagnostics")
                        }
                        QuickActionTile(Icons.Default.CloudUpload, "Backup", ElectricPurple, Modifier.weight(1f)) {
                            vm.backupToDrive()
                        }
                        QuickActionTile(Icons.Default.AutoFixHigh, "AI Fixer", NeonOrangeGlow, Modifier.weight(1f)) {
                            onNavigate("ai_fixer")
                        }
                        QuickActionTile(Icons.Default.Info, "About", CyanBlue, Modifier.weight(1f)) {
                            onNavigate("about")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileStatTile(icon: ImageVector, value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(4.dp))
        Text(value, color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        Text(label, color = TextSecondary, fontSize = 9.sp)
    }
}

@Composable
private fun ProfileMenuRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(accent.copy(alpha = 0.16f), CardDark.copy(alpha = 0.94f))
                )
            )
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.22f))
                .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextSecondary)
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit, onConnectDrive: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val ui by vm.ui.collectAsState()
    val builds by vm.builds.collectAsState()
    val projects by vm.projects.collectAsState()
    val notifications by vm.notifications.collectAsState()

    val unreadCount = remember(notifications) { notifications.count { !it.isRead } }
    val displayName = settings.githubUsername.ifBlank { "Local Workspace" }
    val initial = displayName.firstOrNull()?.uppercase() ?: "S"
    val totalBuilds = builds.size
    val successBuilds = builds.count { it.status.equals("SUCCESS", true) }
    val successRate = if (totalBuilds > 0) "${"%.1f".format(successBuilds * 100f / totalBuilds)}%" else "—"

    LaunchedEffect(Unit) { vm.refreshStorageStats() }

    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
            SmftaBrandHeader(
                userInitial = initial,
                notificationCount = unreadCount,
                onNotificationsClick = { onNavigate("notifications") },
                onProfileClick = { onNavigate("user_profile") }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 2.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Title Row
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = NeonOrangeGlow, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Settings", color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Configure your build environment", color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                }

                // Profile Hero Card
                item {
                    NeonSpectrumCard(
                        startColor = NeonOrangeGlow,
                        endColor = NeonMagenta,
                        onClick = { onNavigate("user_profile") },
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(CyanBlue, ElectricPurple, NeonMagenta)))
                                    .border(2.dp, NeonOrangeGlow.copy(alpha = 0.7f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(initial, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(displayName, color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    settings.driveEmail.ifBlank { if (ui.githubConnected) "GitHub Connected" else "Local Device Storage" },
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusBadge(
                                if (ui.githubConnected) "● Online" else "● Local",
                                if (ui.githubConnected) EmeraldGreen else CyanBlue
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = BorderSubtle)
                        Spacer(Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            SettingsHeroStat(Icons.Default.RocketLaunch, "Total Builds", "$totalBuilds", NeonOrangeGlow)
                            SettingsHeroStat(Icons.Default.CheckCircle, "Success Rate", successRate, EmeraldGreen)
                            SettingsHeroStat(Icons.Default.FolderOpen, "Projects", "${projects.size}", CyanBlue)
                        }
                    }
                }

                // App Preferences Group
                item {
                    NeonSpectrumCard(
                        startColor = NeonOrangeGlow,
                        endColor = ElectricPurple,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        SettingsGroupHeader(Icons.Default.Bolt, "App Preferences", NeonOrangeGlow)
                        SettingsRowItem(Icons.Default.Apps, "All Systems Hub", "30+ Tools") { onNavigate("systems_hub") }
                        SettingsRowItem(Icons.Default.Palette, "Branding Studio", "Icon & Splash") { onNavigate("branding_studio") }
                        SettingsRowItem(Icons.Default.Queue, "Build Queue", "${ui.buildQueue.size} Queued") { onNavigate("build_queue") }
                        SettingsRowItem(Icons.Default.Notifications, "Notifications", if (unreadCount > 0) "$unreadCount Unread" else "Alerts") { onNavigate("notifications") }
                    }
                }

                // AI & Build Engine Group
                item {
                    NeonSpectrumCard(
                        startColor = CyanBlue,
                        endColor = ElectricPurple,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        SettingsGroupHeader(Icons.Default.SmartToy, "AI & Build Engine", NeonOrangeGlow)
                        SettingsRowItem(
                            Icons.Default.Memory,
                            "Default AI Model",
                            settings.aiModelName.ifBlank { "Configure" }
                        ) { onNavigate("ai_provider_settings") }
                        SettingsRowItem(Icons.Default.Cloud, "Build Engine Settings", "Cloud Build") { onNavigate("build_apk") }
                        SettingsRowItem(
                            Icons.Default.VerifiedUser,
                            "Auto Fix Settings",
                            if (ui.aiAutoHealEnabled) "Enabled" else "Manual"
                        ) { onNavigate("ai_fixer") }
                    }
                }

                // GitHub & Google Drive Card
                item {
                    NeonSpectrumCard(
                        startColor = NeonOrange,
                        endColor = CyanBlue,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        SettingsGroupHeader(Icons.Default.CloudSync, "GitHub & Cloud Drive", CyanBlue)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("GitHub Account", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(
                                    if (ui.githubConnected) "@${settings.githubUsername}" else "Not connected",
                                    color = if (ui.githubConnected) EmeraldGreen else TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            TextButton(onClick = { onNavigate("github_connect") }) {
                                Text(if (ui.githubConnected) "Manage" else "Connect", color = NeonOrangeGlow, fontWeight = FontWeight.Bold)
                            }
                        }
                        HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 6.dp))
                        Text("Google Drive Backup", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(
                            settings.driveEmail.ifBlank { "Not connected • Daily metadata snapshots & manual full backup" },
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        GradientButton(
                            text = if (settings.driveEmail.isBlank()) "Connect Google Drive" else "Reconnect Google Drive",
                            icon = Icons.Default.AddToDrive,
                            accentStart = CyanBlue,
                            accentEnd = ElectricPurple,
                            onClick = onConnectDrive,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { vm.backupToDrive() },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Back Up", color = CyanBlue, fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = { vm.restoreLatestDriveBackup() },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Restore", color = ElectricPurple, fontSize = 11.sp)
                            }
                        }
                        if (settings.driveEmail.isNotBlank()) {
                            TextButton(onClick = { vm.disconnectDrive() }, modifier = Modifier.align(Alignment.End)) {
                                Text("Disconnect Drive", color = CrimsonError, fontSize = 11.sp)
                            }
                        }
                        if (ui.isBusy) {
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CyanBlue)
                        }
                        if (ui.statusMessage.isNotBlank()) Text(ui.statusMessage, color = EmeraldGreen, fontSize = 11.sp)
                        if (ui.errorMessage.isNotBlank()) Text(ui.errorMessage, color = CrimsonError, fontSize = 11.sp)
                    }
                }

                // Privacy & Security Group
                item {
                    NeonSpectrumCard(
                        startColor = NeonOrangeGlow,
                        endColor = NeonMagenta,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        SettingsGroupHeader(Icons.Default.Lock, "Privacy & Security", NeonGold)
                        SettingsRowItem(Icons.Default.Security, "Security & Encryption", "AES-256") { onNavigate("security_privacy") }
                        SettingsRowItem(Icons.Default.MonitorHeart, "System Diagnostics", "Verify") { onNavigate("system_diagnostics") }
                        SettingsRowItem(Icons.Default.Person, "User Profile", "Manage") { onNavigate("user_profile") }
                    }
                }

                // Storage & Cache Manager
                item {
                    NeonSpectrumCard(
                        startColor = CyanBlue,
                        endColor = EmeraldGreen,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        SettingsGroupHeader(Icons.Default.Storage, "Storage & Cache Manager", CyanBlue)
                        val projMb = "%.2f MB".format(ui.projectsDiskBytes / (1024f * 1024f))
                        val artMb = "%.2f MB".format(ui.artifactsDiskBytes / (1024f * 1024f))
                        val cacheKb = "${ui.tempCacheBytes / 1024} KB"
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            SettingsHeroStat(Icons.Default.FolderZip, "Projects", projMb, NeonOrangeGlow)
                            SettingsHeroStat(Icons.Default.Inventory2, "APKs", artMb, EmeraldGreen)
                            SettingsHeroStat(Icons.Default.Cached, "Temp Cache", cacheKb, CyanBlue)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { vm.refreshStorageStats() },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Refresh", color = CyanBlue, fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = { vm.clearTempCache() },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Clear Temp Cache", color = NeonOrangeGlow, fontSize = 11.sp)
                            }
                        }
                    }
                }

                // About Group
                item {
                    NeonSpectrumCard(
                        startColor = NeonGold,
                        endColor = ElectricPurple,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        SettingsGroupHeader(Icons.Default.Info, "About", NeonGold)
                        SettingsRowItem(Icons.Default.Bolt, "App Information", "v${BuildConfig.VERSION_NAME}") { onNavigate("about") }
                    }
                }

                // Bottom Gradient Action Button: Real GitHub APK Update Checker
                item {
                    GradientButton(
                        text = if (ui.isBusy) "Checking GitHub for APK…" else "Check for App Updates (GitHub)",
                        icon = Icons.Default.SystemUpdate,
                        enabled = !ui.isBusy,
                        accentStart = NeonOrangeGlow,
                        accentEnd = ElectricPurple,
                        onClick = { vm.checkForAppUpdates() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsHeroStat(icon: ImageVector, label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Column {
            Text(label, color = TextSecondary, fontSize = 9.sp)
            Text(value, color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
        }
    }
}

@Composable
private fun SettingsGroupHeader(icon: ImageVector, title: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, color = NeonOrangeGlow, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
private fun SettingsRowItem(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(title, color = TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun SecurityPrivacyScreen(vm: MainViewModel, onBack: () -> Unit) {
    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
            SmftaTopBar("Security & Privacy", "Hardware-Backed Protection", onBack = onBack)
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                NeonSpectrumCard(startColor = EmeraldGreen, endColor = CyanBlue, modifier = Modifier.fillMaxWidth()) {
                    Text("Protection Guarantees", style = MaterialTheme.typography.titleMedium, color = EmeraldGreen)
                    Spacer(Modifier.height(8.dp))
                    Text("• Tokens & AI API keys encrypted with Android Keystore AES-256-GCM.", fontSize = 13.sp, color = TextSecondary)
                    Spacer(Modifier.height(4.dp))
                    Text("• GitHub PAT and AI keys are sent only to their selected services; they are never sent to a SMFTA backend.", fontSize = 13.sp, color = TextSecondary)
                    Spacer(Modifier.height(4.dp))
                    Text("• ZIP extraction blocks path traversal (Zip-Slip).", fontSize = 13.sp, color = TextSecondary)
                    Spacer(Modifier.height(4.dp))
                    Text("• File uploads validate extension, PK header, and 50 MB size cap.", fontSize = 13.sp, color = TextSecondary)
                }
                OutlinedButton(
                    onClick = { vm.wipeCredentials() },
                    border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Wipe Stored Encrypted Credentials", color = CrimsonError, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
            SmftaTopBar("About SMFTA Apps Build", "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", onBack = onBack)
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                NeonSpectrumCard(startColor = NeonOrangeGlow, endColor = ElectricPurple, modifier = Modifier.fillMaxWidth()) {
                    Text("SMFTA Apps Build", style = MaterialTheme.typography.headlineMedium, color = NeonOrangeGlow)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Android Application Builder powered by Kotlin, Jetpack Compose, Room, Android Keystore, direct GitHub Actions builds, direct AI providers, and Google Drive backup.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}
