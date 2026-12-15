package com.smfta.appsbuild.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smfta.appsbuild.core.engine.BrandingConfig
import com.smfta.appsbuild.ui.theme.*
import com.smfta.appsbuild.ui.viewmodel.MainViewModel

@Composable
fun BuildConfigurationScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val ui by vm.ui.collectAsState()
    var appName by remember(ui.buildAppName) { mutableStateOf(ui.buildAppName) }
    var pkgName by remember(ui.buildPackageName) { mutableStateOf(ui.buildPackageName) }
    var verName by remember(ui.buildVersionName) { mutableStateOf(ui.buildVersionName) }
    var verCode by remember(ui.buildVersionCode) { mutableStateOf(ui.buildVersionCode) }
    var selectedType by remember(ui.buildType) { mutableStateOf(ui.buildType) }
    var validationError by remember { mutableStateOf<String?>(null) }

    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
            SmftaTopBar("Build Configuration", ui.selectedRepo?.full_name ?: ui.selectedProject?.name, onBack = onBack)
            LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    NeonSpectrumCard(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(value = appName, onValueChange = { appName = it }, label = { Text("Application Name") }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(value = pkgName, onValueChange = { pkgName = it }, label = { Text("Package / Application ID") }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(value = verName, onValueChange = { verName = it }, label = { Text("Version Name") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = verCode, onValueChange = { verCode = it }, label = { Text("Version Code") }, modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("Output Target", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("debug_apk" to "Debug APK", "release_apk" to "Release APK", "release_aab" to "Play Store .AAB").forEach { (key, label) ->
                                FilterChip(
                                    selected = selectedType == key,
                                    onClick = { selectedType = key },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                        }
                        if (!validationError.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(validationError!!, color = CrimsonError, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(14.dp))
                        GradientButton(
                            text = "Save & Open Build Studio",
                            icon = Icons.Default.RocketLaunch,
                            onClick = {
                                val err = vm.brandingEngine.validateConfig(
                                    BrandingConfig(
                                        appName = appName,
                                        packageName = pkgName,
                                        versionName = verName,
                                        versionCode = verCode.toIntOrNull() ?: 0
                                    )
                                )
                                if (err != null) {
                                    validationError = err
                                } else {
                                    validationError = null
                                    vm.updateBuildConfig(appName, pkgName, verName, verCode, selectedType)
                                    onNavigate("build_apk")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onNavigate("branding_studio") }, modifier = Modifier.weight(1f)) {
                                Text("Branding Studio", color = CyanBlue, fontSize = 12.sp)
                            }
                            OutlinedButton(onClick = {
                                val err = vm.brandingEngine.validateConfig(
                                    BrandingConfig(
                                        appName = appName,
                                        packageName = pkgName,
                                        versionName = verName,
                                        versionCode = verCode.toIntOrNull() ?: 0
                                    )
                                )
                                if (err != null) {
                                    validationError = err
                                } else {
                                    validationError = null
                                    vm.updateBuildConfig(appName, pkgName, verName, verCode, selectedType)
                                    vm.enqueueCurrentBuild()
                                    onNavigate("build_queue")
                                }
                            }, modifier = Modifier.weight(1f)) {
                                Text("Add to Queue", color = ElectricPurple, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BuildApkScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val ui by vm.ui.collectAsState()
    val settings by vm.settings.collectAsState()
    val notifications by vm.notifications.collectAsState()
    val builds by vm.builds.collectAsState()
    var tokenInput by remember { mutableStateOf("") }
    var showRepoDialog by remember { mutableStateOf(false) }
    var showCreateRepoDialog by remember { mutableStateOf(false) }
    var newRepoName by remember { mutableStateOf("") }
    var newRepoPrivate by remember { mutableStateOf(true) }
    var repoSearch by remember { mutableStateOf("") }
    var showAdvanced by remember { mutableStateOf(false) }
    var showInlineLogs by remember { mutableStateOf(false) }
    val isConnected = ui.githubConnected || settings.githubUsername.isNotBlank()
    val hasRepo = ui.selectedRepo != null || !ui.selectedProject?.githubRepo.isNullOrBlank()

    LaunchedEffect(ui.selectedRepo?.full_name, ui.selectedProject?.githubRepo) {
        vm.checkBuildWorkflow()
    }

    val quickChips = listOf(
        Triple("Overview", Icons.Default.Dashboard, "overview"),
        Triple("Import ZIP", Icons.Default.FolderZip, "import_zip"),
        Triple("APK Tools", Icons.Default.Build, "apk_tools"),
        Triple("Cloud Build", Icons.Default.Cloud, "build_apk"),
        Triple("AI Fixer", Icons.Default.AutoFixHigh, "ai_fixer")
    )

    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
            SmftaBrandHeader(
                userInitial = settings.userDisplayName.ifBlank { settings.githubUsername.ifBlank { "S" } },
                notificationCount = notifications.count { !it.isRead },
                onNotificationsClick = { onNavigate("notifications") },
                onProfileClick = { onNavigate("user_profile") }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Horizontal quick pills matching Image 1
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quickChips) { (label, icon, route) ->
                            val selected = route == "build_apk"
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) Color.White else CardDark.copy(alpha = 0.85f))
                                    .border(1.dp, if (selected) Color.White else BorderSubtle, RoundedCornerShape(50))
                                    .clickable { if (!selected) onNavigate(route) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(icon, contentDescription = null, tint = if (selected) GraphiteBlack else TextPrimary, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (selected) GraphiteBlack else TextPrimary)
                            }
                        }
                    }
                }

                // Live Connection Status Strip (real state only, never fake)
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            StatusBadge(
                                label = if (isConnected) "GitHub • ACTIVE" else "GitHub • OFFLINE",
                                color = if (isConnected) EmeraldGreen else AmberWarning
                            )
                        }
                        item {
                            StatusBadge(
                                label = if (hasRepo) "Repository • CONNECTED" else "Repo • UNSELECTED",
                                color = if (hasRepo) CyanBlue else TextSecondary
                            )
                        }
                        item {
                            StatusBadge(
                                label = if (ui.workflowInstalled == true) "Build Engine • ACTIVE" else "Engine • CHECK",
                                color = if (ui.workflowInstalled == true) EmeraldGreen else AmberWarning
                            )
                        }
                        item {
                            StatusBadge(
                                label = if (settings.driveEmail.isNotBlank()) "Drive • CONNECTED" else "Drive • OPTIONAL",
                                color = if (settings.driveEmail.isNotBlank()) ElectricPurple else TextSecondary
                            )
                        }
                    }
                }

                // 1. GitHub Connection Card (Single-page, never auto-jumps to repos!)
                item {
                    NeonSpectrumCard(
                        startColor = if (isConnected) EmeraldGreen else NeonOrangeGlow,
                        endColor = ElectricPurple,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(CardDark)
                                        .border(1.dp, BorderSubtle, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Key, contentDescription = null, tint = if (isConnected) EmeraldGreen else NeonOrangeGlow, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text("GitHub Connection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (isConnected) "Saved permanently on this device" else "Paste PAT to connect directly",
                                        fontSize = 11.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                            StatusBadge(
                                label = if (isConnected) "● ACTIVE" else "OFFLINE",
                                color = if (isConnected) EmeraldGreen else AmberWarning
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        if (isConnected) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF151926))
                                    .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color.White),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            settings.userDisplayName.ifBlank { settings.githubUsername.ifBlank { "GH" } }.take(2).uppercase(),
                                            color = GraphiteBlack,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            settings.userDisplayName.ifBlank { settings.githubUsername.ifBlank { "GitHub User" } },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            if (settings.githubUsername.isNotBlank()) "@${settings.githubUsername}" else "Connected",
                                            fontSize = 11.sp,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { vm.logout() },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.65f))
                                ) {
                                    Icon(Icons.Default.LinkOff, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Disconnect", color = CrimsonError, fontSize = 11.sp)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            // Inline Repository Selector (opens modal dialog, never navigates away)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF101420))
                                    .border(1.dp, CyanBlue.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (ui.repos.isEmpty()) vm.loadRepositories()
                                        showRepoDialog = true
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Target Repository", fontSize = 10.sp, color = TextSecondary)
                                    Text(
                                        ui.selectedRepo?.let { "${it.full_name} (${ui.selectedBranch})" }
                                            ?: ui.selectedProject?.githubRepo?.takeIf { it.isNotBlank() }?.let { "$it (${ui.selectedBranch})" }
                                            ?: "Tap to select repository (${ui.repos.size})",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (ui.selectedRepo != null) CyanBlue else NeonOrangeGlow,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(Icons.Default.UnfoldMore, contentDescription = "Select repo", tint = CyanBlue)
                            }
                        } else {
                            OutlinedTextField(
                                value = tokenInput,
                                onValueChange = { tokenInput = it },
                                label = { Text("GitHub Token (PAT)") },
                                placeholder = { Text("ghp_... or github_pat_...") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            GradientButton(
                                text = if (ui.isBusy) "Connecting..." else "Connect GitHub",
                                icon = Icons.Default.Link,
                                enabled = !ui.isBusy && tokenInput.isNotBlank(),
                                onClick = {
                                    vm.connectGitHub(tokenInput) { tokenInput = "" }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // 2. Build Studio Card (EXACT layout from Image 1)
                item {
                    NeonSpectrumCard(
                        startColor = NeonOrangeGlow,
                        endColor = NeonMagenta,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(CardDark)
                                        .border(1.dp, BorderSubtle, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Cloud, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text("Build Studio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        ui.selectedProject?.name ?: "Import a ZIP or HTML project first",
                                        fontSize = 11.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                            StatusBadge(if (ui.aiAutoHealEnabled) "Auto-Heal" else "Manual", if (ui.aiAutoHealEnabled) EmeraldGreen else TextSecondary)
                        }

                        Spacer(Modifier.height(14.dp))
                        // Segmented Selector: Debug APK | Release APK | Play Store .AAB
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0A0C14))
                                .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                                .padding(3.dp)
                        ) {
                            listOf("debug_apk" to "Debug APK", "release_apk" to "Release APK", "release_aab" to "Play Store .AAB").forEach { (key, label) ->
                                val selected = ui.buildType == key
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) Color.White else Color.Transparent)
                                        .clickable {
                                            vm.updateBuildConfig(
                                                ui.buildAppName,
                                                ui.buildPackageName,
                                                ui.buildVersionName,
                                                ui.buildVersionCode,
                                                key
                                            )
                                        }
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) GraphiteBlack else TextSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("AI Auto-Heal", style = MaterialTheme.typography.titleMedium, fontSize = 14.sp)
                                Text("Auto-fix build errors with configured AI", fontSize = 11.sp, color = TextSecondary)
                            }
                            Switch(
                                checked = ui.aiAutoHealEnabled,
                                onCheckedChange = { vm.toggleAiAutoHeal(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = NeonOrange
                                )
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        GradientButton(
                            text = if (ui.isBusy) "AUTO-BUILDING..." else "GENERATE APK (AUTO)",
                            icon = Icons.Default.RocketLaunch,
                            enabled = !ui.isBusy,
                            accentStart = NeonOrangeGlow,
                            accentEnd = ElectricPurple,
                            onClick = {
                                vm.setupWorkflowAndTriggerBuild {
                                    vm.startBuildPolling()
                                    // Stay on Build Studio with live status card visible inline!
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Inline Active Build Status Card (Progress %, Stage, Logs, Error, Download — single page!)
                ui.activeBuild?.let { bld ->
                    item {
                        val st = bld.status.uppercase()
                        val statusColor = when (st) {
                            "SUCCESS" -> EmeraldGreen
                            "FAILURE" -> CrimsonError
                            "CANCELLED" -> AmberWarning
                            else -> CyanBlue
                        }
                        val stageText = when (st) {
                            "SUCCESS" -> "Build Verified • Ready to Download"
                            "FAILURE" -> "Build Failed • Review Error or Auto-Fix"
                            "CANCELLED" -> "Build Cancelled"
                            "IN_PROGRESS" -> "Compiling on GitHub Actions…"
                            "QUEUED" -> "Queued for Cloud Runner…"
                            else -> st
                        }
                        val lastErrLine = remember(ui.activeBuildLogs, st) {
                            if (st != "FAILURE") "" else ui.activeBuildLogs.lineSequence()
                                .lastOrNull { it.contains("ERROR", true) || it.contains("FAILURE", true) || it.contains("Exception", true) }
                                ?.trim()?.take(180) ?: "Build failed. Expand logs or run AI Auto-Fix."
                        }
                        NeonSpectrumCard(
                            startColor = statusColor,
                            endColor = ElectricPurple,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Active Build #${bld.github_run_id}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("${bld.github_repo} • ${bld.github_branch}", fontSize = 11.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                StatusBadge(if (st == "SUCCESS") "● SUCCESS" else st, statusColor)
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stageText, fontSize = 11.sp, color = statusColor, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text(
                                    when (st) {
                                        "SUCCESS" -> "100%"
                                        "FAILURE" -> "FAILED"
                                        "CANCELLED" -> "STOPPED"
                                        else -> "LIVE"
                                    },
                                    fontSize = 11.sp,
                                    color = if (st == "FAILURE") CrimsonError else NeonGold,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            if (st in setOf("IN_PROGRESS", "QUEUED")) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                                    color = NeonOrangeGlow,
                                    trackColor = Color(0xFF1A1D2B)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(if (st == "SUCCESS") EmeraldGreen else if (st == "FAILURE") CrimsonError else AmberWarning)
                                )
                            }
                            if (lastErrLine.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(CrimsonError.copy(alpha = 0.14f))
                                        .border(1.dp, CrimsonError.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                        .padding(10.dp)
                                ) {
                                    Text(lastErrLine, color = CrimsonError, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                            if (showInlineLogs) {
                                Spacer(Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(TerminalBlack)
                                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                        .padding(10.dp)
                                ) {
                                    val snippet = ui.activeBuildLogs.lines().filter { it.isNotBlank() }.takeLast(8).joinToString("\n")
                                        .ifBlank { "Waiting for GitHub Actions logs..." }
                                    Text(snippet, color = EmeraldGreen, fontSize = 10.sp, fontFamily = FontFamily.Monospace, lineHeight = 14.sp)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { showInlineLogs = !showInlineLogs },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (showInlineLogs) "Hide Logs" else "Inline Logs", color = CyanBlue, fontSize = 11.sp, maxLines = 1)
                                }
                                if (st == "FAILURE") {
                                    GradientButton(
                                        text = "AI Auto-Fix",
                                        icon = Icons.Default.AutoFixHigh,
                                        accentStart = NeonOrangeGlow,
                                        accentEnd = ElectricPurple,
                                        onClick = { onNavigate("ai_fixer") },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else if (st == "SUCCESS") {
                                    val firstApk = ui.activeArtifacts.firstOrNull { it.name.contains("apk", true) } ?: ui.activeArtifacts.firstOrNull()
                                    GradientButton(
                                        text = if (firstApk != null) "Download APK" else "Results / APK",
                                        icon = Icons.Default.Download,
                                        accentStart = EmeraldGreen,
                                        accentEnd = CyanBlue,
                                        onClick = {
                                            if (firstApk != null) vm.downloadVerifiedArtifact(firstApk)
                                            onNavigate("build_results")
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    GradientButton(
                                        text = "Refresh",
                                        icon = Icons.Default.Refresh,
                                        accentStart = NeonOrange,
                                        accentEnd = CyanBlue,
                                        onClick = { vm.refreshActiveBuild() },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // 10-Stage Master Build Pipeline Stepper
                item {
                    MasterPipelineCard(ui = ui)
                }

                // Local Gradle Source Push Card when a local ZIP/Web project is selected
                val selectedLocalProject = ui.selectedProject
                if (selectedLocalProject != null && selectedLocalProject.sourceType != "github" && selectedLocalProject.isGradleProject) {
                    item {
                        NeonGlowCard(glowColor = ElectricPurple, modifier = Modifier.fillMaxWidth()) {
                            Text("Local Gradle Source Ready", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Push '${selectedLocalProject.name}' (${selectedLocalProject.fileCount} files) to your selected repo's android/ folder before building.",
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                            Spacer(Modifier.height(8.dp))
                            GradientButton(
                                text = if (ui.isBusy) "Pushing..." else "Push Local Project to GitHub",
                                icon = Icons.Default.CloudUpload,
                                enabled = !ui.isBusy,
                                accentStart = ElectricPurple,
                                accentEnd = CyanBlue,
                                onClick = { vm.pushSelectedProjectToGitHub() },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { onNavigate("file_explorer") },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, tint = CyanBlue, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Browse Project Files", color = CyanBlue, fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (ui.statusMessage.isNotBlank()) {
                    item {
                        GlassCard(accentColor = EmeraldGreen, modifier = Modifier.fillMaxWidth()) {
                            Text(ui.statusMessage, color = EmeraldGreen, fontSize = 12.sp)
                        }
                    }
                }
                if (ui.errorMessage.isNotBlank()) {
                    item {
                        GlassCard(accentColor = CrimsonError, modifier = Modifier.fillMaxWidth()) {
                            Text(ui.errorMessage, color = CrimsonError, fontSize = 12.sp)
                        }
                    }
                }

                // Workflow check / repair card
                item {
                    NeonGlowCard(glowColor = CyanBlue, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Build Workflow", style = MaterialTheme.typography.titleMedium)
                            val workflowState = ui.workflowInstalled
                            StatusBadge(
                                when (workflowState) {
                                    true -> "Installed"
                                    false -> "Missing"
                                    else -> "Unchecked"
                                },
                                when (workflowState) {
                                    true -> EmeraldGreen
                                    false -> CrimsonError
                                    else -> TextSecondary
                                }
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Auto-installed/repaired on build. Requires .github/workflows/smfta-android-build.yml at repo root.",
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { vm.checkBuildWorkflow() }, enabled = !ui.isBusy, modifier = Modifier.weight(1f)) {
                                Text("Check", color = CyanBlue)
                            }
                            GradientButton(
                                text = if (ui.isBusy) "Installing…" else "Install / Repair",
                                enabled = !ui.isBusy,
                                accentStart = CyanBlue,
                                accentEnd = ElectricPurple,
                                onClick = { vm.installBuildWorkflow() },
                                modifier = Modifier.weight(1.5f)
                            )
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onNavigate("live_build_logs") }, modifier = Modifier.weight(1f)) {
                            Text("Live Logs", color = CyanBlue)
                        }
                        OutlinedButton(onClick = { onNavigate("build_results") }, modifier = Modifier.weight(1f)) {
                            Text("Results", color = EmeraldGreen)
                        }
                        OutlinedButton(onClick = { onNavigate("build_config") }, modifier = Modifier.weight(1f)) {
                            Text("Config", color = NeonOrangeGlow)
                        }
                    }
                }

                // Inline Build History & Previous Builds Card (single-page dashboard)
                if (builds.isNotEmpty()) {
                    item {
                        NeonSpectrumCard(
                            startColor = NeonOrange,
                            endColor = ElectricPurple,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Recent Builds (${builds.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "View All →",
                                    color = NeonOrangeGlow,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { onNavigate("build_history") }
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            builds.take(4).forEach { hist ->
                                val hc = when (hist.status.uppercase()) {
                                    "SUCCESS" -> EmeraldGreen
                                    "FAILURE" -> CrimsonError
                                    "CANCELLED" -> AmberWarning
                                    else -> CyanBlue
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(CardDark.copy(alpha = 0.85f))
                                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                        .clickable { onNavigate("build_history") }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(hist.projectName.ifBlank { hist.githubRepo }, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${hist.buildType} • ${hist.githubBranch} • #${hist.githubRunId}", fontSize = 10.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    StatusBadge(hist.status.uppercase(), hc)
                                }
                            }
                        }
                    }
                }

                item {
                    NeonGlowCard(glowColor = ElectricPurple, onClick = { showAdvanced = !showAdvanced }, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("More Build Tools", style = MaterialTheme.typography.titleMedium)
                            Text(if (showAdvanced) "Hide ▲" else "Expand ▼", fontSize = 12.sp, color = ElectricPurple)
                        }
                        if (showAdvanced) {
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = { onNavigate("build_queue") }) { Text("• Build Queue (${ui.buildQueue.size})", color = TextPrimary) }
                            TextButton(onClick = { onNavigate("branding_studio") }) { Text("• Branding Studio", color = TextPrimary) }
                            TextButton(onClick = { onNavigate("system_diagnostics") }) { Text("• Build Diagnostics", color = TextPrimary) }
                            TextButton(onClick = { onNavigate("build_history") }) { Text("• Build History", color = TextPrimary) }
                        }
                    }
                }
            }
        }
    }

    if (showRepoDialog) {
        val filtered = ui.repos.filter {
            repoSearch.isBlank() || it.full_name.contains(repoSearch.trim(), ignoreCase = true)
        }
        AlertDialog(
            containerColor = SurfaceDark,
            onDismissRequest = { showRepoDialog = false },
            title = { Text("Select Repository", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = repoSearch,
                        onValueChange = { repoSearch = it },
                        placeholder = { Text("Search owner/repo...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (ui.isBusy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = NeonOrange)
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered) { repo ->
                            val selected = ui.selectedRepo?.full_name == repo.full_name
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) EmeraldGreen.copy(alpha = 0.16f) else CardDark)
                                    .border(1.dp, if (selected) EmeraldGreen else BorderSubtle, RoundedCornerShape(10.dp))
                                    .clickable {
                                        vm.selectRepoAndLoadBranches(repo)
                                        vm.importGitHubRepoAsProject(repo, repo.default_branch)
                                        showRepoDialog = false
                                    }
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(repo.full_name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                    Text("${if (repo.isPrivate) "Private" else "Public"} • ${repo.default_branch}", fontSize = 11.sp, color = TextSecondary)
                                }
                                if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldGreen, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRepoDialog = false }) { Text("Close", color = NeonOrangeGlow) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRepoDialog = false
                    newRepoName = ui.selectedProject?.name?.lowercase()?.replace(Regex("[^a-z0-9-]"), "-")?.trim('-').orEmpty()
                    showCreateRepoDialog = true
                }) { Text("+ Create New Repo", color = EmeraldGreen) }
            }
        )
    }

    if (showCreateRepoDialog) {
        AlertDialog(
            containerColor = SurfaceDark,
            onDismissRequest = { showCreateRepoDialog = false },
            title = { Text("Create GitHub Repository", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newRepoName,
                        onValueChange = { newRepoName = it },
                        label = { Text("Repository Name") },
                        placeholder = { Text("my-android-app") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Private repository", color = TextPrimary, fontSize = 13.sp)
                        Switch(checked = newRepoPrivate, onCheckedChange = { newRepoPrivate = it })
                    }
                    Text(
                        "The new repository is initialized automatically and selected for your next APK build.",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !ui.isBusy && newRepoName.isNotBlank(),
                    onClick = {
                        vm.createGitHubRepository(newRepoName, newRepoPrivate) {
                            showCreateRepoDialog = false
                        }
                    }
                ) { Text("Create & Select", color = EmeraldGreen, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateRepoDialog = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }
}

@Composable
fun LiveBuildLogsScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val ui by vm.ui.collectAsState()
    val settings by vm.settings.collectAsState()
    val notifications by vm.notifications.collectAsState()
    val bld = ui.activeBuild
    val clipboard = LocalClipboardManager.current
    val status = bld?.status?.uppercase() ?: "IDLE"
    val statusColor = when (status) {
        "SUCCESS" -> EmeraldGreen
        "FAILURE" -> CrimsonError
        "CANCELLED" -> AmberWarning
        "IN_PROGRESS", "QUEUED" -> NeonOrangeGlow
        else -> CyanBlue
    }
    val isRunning = status in setOf("IN_PROGRESS", "QUEUED")
    val progressLabel = when (status) {
        "SUCCESS" -> "100%"
        "FAILURE" -> "FAILED"
        "CANCELLED" -> "STOPPED"
        "IN_PROGRESS" -> "LIVE"
        "QUEUED" -> "QUEUED"
        else -> "IDLE"
    }

    val elapsedText = remember(bld?.started_at, bld?.completed_at, status) {
        val start = bld?.started_at ?: 0L
        if (start <= 0L) "00:00" else {
            val end = if (bld?.completed_at ?: 0L > start && status in setOf("SUCCESS", "FAILURE", "CANCELLED")) bld!!.completed_at else System.currentTimeMillis()
            val sec = ((end - start) / 1000L).coerceAtLeast(0L)
            "%02d:%02d".format(sec / 60L, sec % 60L)
        }
    }

    val logLines = remember(ui.activeBuildLogs) {
        ui.activeBuildLogs.lines().filter { it.isNotBlank() }.takeLast(120)
    }

    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
            SmftaBrandHeader(
                userInitial = settings.userDisplayName.ifBlank { settings.githubUsername.ifBlank { "S" } },
                notificationCount = notifications.count { !it.isRead },
                onNotificationsClick = { onNavigate("notifications") },
                onProfileClick = { onNavigate("user_profile") }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live 10-Stage Pipeline Tracker with expandable GitHub Actions steps
                item {
                    MasterPipelineCard(ui = ui)
                }

                // Hero Live Build Progress Card (Image 3)
                item {
                    NeonSpectrumCard(
                        startColor = NeonOrangeGlow,
                        endColor = ElectricPurple,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(Brush.radialGradient(listOf(NeonOrange.copy(alpha = 0.35f), CardDark)))
                                        .border(2.dp, Brush.linearGradient(listOf(NeonOrangeGlow, NeonMagenta, ElectricPurple)), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.RocketLaunch, contentDescription = null, tint = NeonOrangeGlow, modifier = Modifier.size(28.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(statusColor))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Live Build Logs", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
                                    }
                                    Text(
                                        bld?.let { "Building ${it.project_name} • ${it.github_branch}" } ?: "No active build selected",
                                        fontSize = 12.sp,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            StatusBadge(
                                label = when (status) {
                                    "IN_PROGRESS" -> "⚡ Running"
                                    "SUCCESS" -> "✓ Done"
                                    "FAILURE" -> "✗ Failed"
                                    else -> status
                                },
                                color = statusColor
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Build Progress", fontSize = 13.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                            Text(progressLabel, fontSize = 15.sp, color = if (status == "FAILURE") CrimsonError else NeonGold, fontWeight = FontWeight.ExtraBold)
                        }
                        Spacer(Modifier.height(6.dp))
                        if (isRunning) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
                                color = NeonOrangeGlow,
                                trackColor = Color(0xFF1A1D2B)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when (status) {
                                            "SUCCESS" -> Brush.horizontalGradient(listOf(EmeraldGreen, CyanBlue))
                                            "FAILURE" -> Brush.horizontalGradient(listOf(CrimsonError, NeonOrange))
                                            "CANCELLED" -> Brush.horizontalGradient(listOf(AmberWarning, NeonOrange))
                                            else -> Brush.horizontalGradient(listOf(Color(0xFF1A1D2B), Color(0xFF1A1D2B)))
                                        }
                                    )
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                            MetricMini(Icons.Default.Schedule, "Elapsed", elapsedText, CyanBlue)
                            MetricMini(Icons.Default.Layers, "Run ID", bld?.github_run_id?.takeIf { it > 0 }?.toString() ?: "—", ElectricPurple)
                            MetricMini(Icons.Default.Bolt, "Target", bld?.build_type?.uppercase()?.replace("_", " ") ?: "APK", NeonGold)
                        }
                    }
                }

                // Terminal Log Card (Image 3)
                item {
                    NeonSpectrumCard(
                        startColor = CyanBlue,
                        endColor = ElectricPurple,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CyanBlue.copy(alpha = 0.16f))
                                        .border(1.dp, CyanBlue.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Terminal, contentDescription = null, tint = CyanBlue, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(8.dp))
                                Text("Terminal Log", style = MaterialTheme.typography.titleMedium, color = CyanBlue, fontWeight = FontWeight.Bold)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusBadge(if (status in setOf("IN_PROGRESS", "QUEUED")) "● Live" else status, if (status in setOf("IN_PROGRESS", "QUEUED")) EmeraldGreen else statusColor)
                                IconButton(onClick = { vm.startBuildPolling() }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = TextPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 140.dp, max = 260.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(TerminalBlack)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            if (logLines.isEmpty()) {
                                Text(
                                    "Waiting for GitHub Actions output…\nTap refresh or start a build in Build Studio.",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = TextSecondary
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    logLines.takeLast(14).forEach { line ->
                                        val color = when {
                                            line.contains("error", true) || line.contains("failed", true) -> CrimsonError
                                            line.contains("success", true) || line.contains("built", true) -> EmeraldGreen
                                            line.contains("compiling", true) || line.contains("task", true) -> NeonGold
                                            else -> TextPrimary
                                        }
                                        Text(
                                            text = line,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.5.sp,
                                            color = color,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2x2 Info Grid (Image 3)
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        InfoMiniCard(
                            icon = Icons.Default.Inventory2,
                            label = "Build ID",
                            value = bld?.id?.take(12) ?: "#none",
                            tint = CyanBlue,
                            onCopy = bld?.id?.let { id -> { clipboard.setText(AnnotatedString(id)) } },
                            modifier = Modifier.weight(1f)
                        )
                        InfoMiniCard(
                            icon = Icons.Default.Layers,
                            label = "Branch",
                            value = bld?.github_branch ?: ui.selectedBranch,
                            tint = ElectricPurple,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        InfoMiniCard(
                            icon = Icons.Default.Commit,
                            label = "Commit",
                            value = bld?.commit_sha?.take(8)?.ifBlank { "pending" } ?: "—",
                            tint = NeonOrangeGlow,
                            onCopy = bld?.commit_sha?.takeIf { it.isNotBlank() }?.let { sha -> { clipboard.setText(AnnotatedString(sha)) } },
                            modifier = Modifier.weight(1f)
                        )
                        InfoMiniCard(
                            icon = Icons.Default.Shield,
                            label = "Status",
                            value = status,
                            tint = statusColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Status waveform banner (Image 3)
                item {
                    NeonSpectrumCard(
                        startColor = NeonOrangeGlow,
                        endColor = NeonMagenta,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.RocketLaunch, contentDescription = null, tint = NeonGold, modifier = Modifier.size(26.dp))
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        when (status) {
                                            "SUCCESS" -> "Build completed successfully!"
                                            "FAILURE" -> "Build failed — run AI Fixer!"
                                            "IN_PROGRESS", "QUEUED" -> "Build is running smoothly!"
                                            else -> "Ready to track live builds"
                                        },
                                        fontWeight = FontWeight.Bold,
                                        color = NeonGold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        if (status == "FAILURE") "Tap AI Auto-Heal below to diagnose." else "Streaming updates from GitHub Actions",
                                        fontSize = 11.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Canvas(modifier = Modifier.width(68.dp).height(26.dp)) {
                                val bars = listOf(0.35f, 0.7f, 0.45f, 0.9f, 0.6f, 1f, 0.5f, 0.75f, 0.4f)
                                val bw = size.width / (bars.size * 1.8f)
                                bars.forEachIndexed { idx, frac ->
                                    val bh = size.height * frac
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(listOf(NeonGold, NeonMagenta)),
                                        topLeft = Offset(idx * bw * 1.8f, (size.height - bh) / 2f),
                                        size = Size(bw, bh),
                                        cornerRadius = CornerRadius(4f, 4f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Action buttons
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onNavigate("ai_fixer") }, modifier = Modifier.weight(1f).height(48.dp)) {
                            Text("AI Auto-Heal", color = ElectricPurple, fontWeight = FontWeight.Bold)
                        }
                        GradientButton(
                            text = "Verify & APK",
                            icon = Icons.Default.Download,
                            onClick = {
                                vm.verifyActiveBuild()
                                onNavigate("build_results")
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { vm.cancelActiveBuild() },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.2.dp, CrimsonError.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(Icons.Default.Block, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cancel Build", color = CrimsonError, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun MetricMini(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, fontSize = 11.sp, color = TextSecondary)
        }
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1)
    }
}

@Composable
private fun InfoMiniCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    tint: Color,
    onCopy: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    NeonGlowCard(glowColor = tint, modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(label, fontSize = 11.sp, color = TextSecondary)
                }
                Spacer(Modifier.height(4.dp))
                Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (onCopy != null) {
                IconButton(onClick = onCopy, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = TextSecondary, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

@Composable
fun BuildResultsScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val ui by vm.ui.collectAsState()
    val ver = ui.verificationResult
    val isVerified = ver?.verified == true

    LaunchedEffect(ui.activeBuild?.github_run_id, ui.activeBuild?.status, ui.activeArtifacts.size) {
        if (ui.activeBuild?.status == "SUCCESS" && ver == null && ui.activeArtifacts.isNotEmpty() && !ui.isBusy) {
            vm.verifyActiveBuild()
        }
    }

    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
            SmftaTopBar("Build Results", ui.activeBuild?.project_name ?: "Verification", onBack = onBack)
            LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    NeonSpectrumCard(
                        startColor = if (isVerified) EmeraldGreen else CrimsonError,
                        endColor = ElectricPurple,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isVerified) {
                            StatusBadge(
                                if (ui.activeArtifacts.firstOrNull()?.artifact_type.equals("aab", true))
                                    "BUILD SUCCESSFUL • VERIFIED AAB READY"
                                else "BUILD SUCCESSFUL • VERIFIED APK READY",
                                EmeraldGreen
                            )
                            Spacer(Modifier.height(8.dp))
                            Text("SHA-256: ${ver?.sha256}", fontSize = 11.sp, color = CyanBlue)
                            Text("Signing: ${ver?.signing_status} • Size: ${(ver?.size_bytes ?: 0L) / 1024} KB", fontSize = 12.sp, color = TextSecondary)
                        } else {
                            StatusBadge(ver?.verification_status ?: "UNVERIFIED", CrimsonError)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                ver?.reason ?: ui.errorMessage.ifBlank { "Artifact has not passed strict verification yet. Download is disabled." },
                                color = CrimsonError,
                                fontSize = 13.sp
                            )
                            Spacer(Modifier.height(10.dp))
                            GradientButton(
                                text = if (ui.isBusy) "Verifying..." else "Run Strict Verification",
                                enabled = !ui.isBusy,
                                onClick = { vm.verifyActiveBuild() },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                if (isVerified) {
                    items(ui.activeArtifacts.filter { it.verified }) { art ->
                        NeonGlowCard(glowColor = NeonOrange, modifier = Modifier.fillMaxWidth()) {
                            Text(art.name, style = MaterialTheme.typography.titleMedium)
                            Text("Type: ${art.artifact_type.uppercase()} • ${art.size_bytes / 1024} KB", style = MaterialTheme.typography.bodyMedium)
                            if (ui.downloadProgress > 0f && ui.downloadProgress < 1f) {
                                Spacer(Modifier.height(8.dp))
                                LinearProgressIndicator(progress = { ui.downloadProgress }, modifier = Modifier.fillMaxWidth(), color = NeonOrange)
                            }
                            Spacer(Modifier.height(10.dp))
                            GradientButton(
                                text = if (art.artifact_type == "aab") "DOWNLOAD AAB" else "DOWNLOAD APK",
                                icon = Icons.Default.Download,
                                enabled = !ui.isBusy,
                                onClick = { vm.downloadVerifiedArtifact(art) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                ui.downloadedApkFile?.let { file ->
                    item {
                        NeonGlowCard(glowColor = EmeraldGreen, modifier = Modifier.fillMaxWidth()) {
                            Text("Saved: ${file.absolutePath}", fontSize = 12.sp, color = EmeraldGreen)
                            if (file.extension.equals("apk", ignoreCase = true)) {
                                Spacer(Modifier.height(8.dp))
                                GradientButton(
                                    text = "Install APK on Device",
                                    icon = Icons.Default.InstallMobile,
                                    accentStart = EmeraldGreen,
                                    accentEnd = CyanBlue,
                                    onClick = { vm.installDownloadedApk(file) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                item {
                    OutlinedButton(onClick = { onNavigate("apk_library") }, modifier = Modifier.fillMaxWidth()) {
                        Text("Open APK Library", color = TextPrimary)
                    }
                }
            }
        }
    }
}
