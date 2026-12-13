package com.smfta.appsbuild.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.webkit.WebView
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.smfta.appsbuild.BuildConfig
import com.smfta.appsbuild.R
import com.smfta.appsbuild.ui.theme.*
import com.smfta.appsbuild.ui.viewmodel.MainViewModel
import java.io.File
import kotlin.math.roundToInt

@Composable
fun AiFixerScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val ui by vm.ui.collectAsState()
    val settings by vm.settings.collectAsState()
    val builds by vm.builds.collectAsState()
    val notifications by vm.notifications.collectAsState()
    val context = LocalContext.current

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Auto Fix, 1=Diagnostics, 2=Manual Help
    var logsInput by remember(ui.activeBuildLogs) { mutableStateOf(ui.activeBuildLogs) }
    var filePath by remember { mutableStateOf("app/build.gradle.kts") }
    var fileContent by remember { mutableStateOf("") }
    var showChangedFiles by remember { mutableStateOf(false) }

    val unreadCount = remember(notifications) { notifications.count { !it.isRead } }
    val userInitial = remember(settings.githubUsername) {
        settings.githubUsername.firstOrNull()?.uppercase() ?: "S"
    }

    val totalBuilds = builds.size
    val successBuilds = builds.count { it.status.equals("SUCCESS", ignoreCase = true) }
    val successRate = if (totalBuilds > 0) (successBuilds * 100f / totalBuilds) else 0f

    val healthPercent = remember(ui.rescanChecks, successRate, ui.repairErrorCount, ui.workflowInstalled) {
        if (ui.rescanChecks.isNotEmpty()) {
            val passed = ui.rescanChecks.count { it.status == "PASS" }
            ((passed.toFloat() / ui.rescanChecks.size) * 100f).roundToInt()
        } else if (totalBuilds > 0) {
            successRate.roundToInt().coerceIn(0, 100)
        } else {
            val base = (if (ui.githubConnected) 45 else 20) +
                (if (ui.workflowInstalled == true) 30 else 0) +
                (if (ui.aiProviders.any { it.enabled }) 25 else 0)
            base.coerceIn(0, 100)
        }
    }

    val hasIssue = ui.errorMessage.isNotBlank() ||
        ui.repairErrorCount > 0 ||
        ui.activeBuild?.status.equals("FAILURE", ignoreCase = true) ||
        ui.activeBuild?.status.equals("FAILED", ignoreCase = true)

    val errorSummaryText = remember(ui.aiAnalysis, ui.errorMessage, ui.activeBuildLogs, hasIssue) {
        when {
            !ui.aiAnalysis?.diagnosis.isNullOrBlank() -> ui.aiAnalysis!!.diagnosis
            ui.errorMessage.isNotBlank() -> ui.errorMessage
            ui.activeBuildLogs.isNotBlank() -> {
                val errLine = ui.activeBuildLogs.lineSequence()
                    .lastOrNull { it.contains("ERROR", true) || it.contains("FAILURE", true) || it.contains("Exception", true) }
                errLine?.trim()?.take(140) ?: "Build logs loaded. Ready for AI analysis."
            }
            hasIssue -> "Build failure detected. Run Auto Fix Now to inspect logs."
            else -> "No active build errors detected. Run a re-scan or paste logs in Manual Help."
        }
    }

    val activeBuildIdLabel = remember(ui.activeBuild, builds) {
        val runId = ui.activeBuild?.github_run_id ?: builds.firstOrNull()?.githubRunId
        if (runId != null && runId > 0L) "#bld-${runId.toString().takeLast(6)}" else "No build"
    }

    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
            SmftaBrandHeader(
                userInitial = userInitial,
                notificationCount = unreadCount,
                onNotificationsClick = { onNavigate("notifications") },
                onProfileClick = { onNavigate("user_profile") }
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 2.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(CardDark.copy(alpha = 0.9f))
                                .border(1.dp, BorderSubtle, CircleShape)
                                .clickable(onClick = onBack),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.AutoFixHigh,
                                    contentDescription = null,
                                    tint = NeonOrangeGlow,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    buildAnnotatedString {
                                        withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.ExtraBold)) { append("SMFTA ") }
                                        withStyle(SpanStyle(color = NeonOrangeGlow, fontWeight = FontWeight.ExtraBold)) { append("AI Fix") }
                                    },
                                    fontSize = 22.sp
                                )
                            }
                            Text(
                                "Smart Fix Assistant for Build Errors",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = ElectricPurple.copy(alpha = 0.2f),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                Brush.horizontalGradient(listOf(CyanBlue, ElectricPurple))
                            ),
                            modifier = Modifier.clickable { onNavigate("ai_provider_settings") }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Star, contentDescription = null, tint = NeonGold, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("AI Config", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                            }
                        }
                    }
                }

                // 3-tab Segmented Bar
                item {
                    val tabs = listOf(
                        Triple("Auto Fix", Icons.Default.AutoFixHigh, 0),
                        Triple("Diagnostics", Icons.Default.MonitorHeart, 1),
                        Triple("Manual Help", Icons.AutoMirrored.Filled.MenuBook, 2)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(CardDark.copy(alpha = 0.92f))
                            .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        tabs.forEach { (label, icon, index) ->
                            val selected = selectedTab == index
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .then(
                                        if (selected) {
                                            Modifier.background(
                                                Brush.horizontalGradient(listOf(NeonOrange, NeonOrangeGlow))
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable { selectedTab = index }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        icon,
                                        contentDescription = null,
                                        tint = if (selected) Color.White else TextSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) Color.White else TextSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Inline Tab Content
                when (selectedTab) {
                    0 -> {
                        // Build Issue Detected Card
                        item {
                            val badgeColor = when {
                                hasIssue -> CrimsonError
                                ui.repairStage == "Completed" || ui.repairStage == "No Errors Detected" -> EmeraldGreen
                                else -> NeonOrangeGlow
                            }
                            NeonSpectrumCard(
                                startColor = if (hasIssue) NeonOrange else EmeraldGreen,
                                endColor = ElectricPurple,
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
                                            .background(
                                                if (hasIssue) CrimsonError.copy(alpha = 0.16f)
                                                else EmeraldGreen.copy(alpha = 0.16f)
                                            )
                                            .border(
                                                1.5.dp,
                                                if (hasIssue) CrimsonError else EmeraldGreen,
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            if (hasIssue) Icons.Default.Warning else Icons.Default.Check,
                                            contentDescription = null,
                                            tint = if (hasIssue) CrimsonError else EmeraldGreen,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            if (hasIssue) "Build Issue Detected" else "Build Monitor Ready",
                                            color = if (hasIssue) NeonOrangeGlow else EmeraldGreen,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp
                                        )
                                        Text(
                                            if (ui.repairStage != "Idle") "Stage: ${ui.repairStage}" else "Let's fix build errors with AI",
                                            color = TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(CardDark.copy(alpha = 0.85f))
                                            .border(1.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("Priority", fontSize = 9.sp, color = TextSecondary)
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    if (hasIssue) Icons.Default.LocalFireDepartment else Icons.Default.Verified,
                                                    contentDescription = null,
                                                    tint = badgeColor,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Spacer(Modifier.width(3.dp))
                                                Text(
                                                    if (hasIssue) "High" else "Ready",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = badgeColor
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Error Summary Card
                        item {
                            NeonSpectrumCard(
                                startColor = CrimsonError.copy(alpha = 0.8f),
                                endColor = NeonOrange.copy(alpha = 0.7f),
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.Warning,
                                                contentDescription = null,
                                                tint = CrimsonError,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                "Error Summary",
                                                color = TextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp
                                            )
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            errorSummaryText,
                                            color = TextSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = CardDark.copy(alpha = 0.9f),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle),
                                        modifier = Modifier.clickable { onNavigate("live_build_logs") }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Terminal, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("View Logs", fontSize = 11.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(12.dp))
                                        }
                                    }
                                }
                            }
                        }

                        // AI Suggestions Card with Robot Mascot
                        item {
                            val suggestions = remember(ui.aiAnalysis) {
                                val fromAi = ui.aiAnalysis?.suggested_fixes?.map { it.explanation.ifBlank { "Patch ${it.file_path}" } }
                                if (!fromAi.isNullOrEmpty()) fromAi.take(4)
                                else listOf(
                                    "Inspect Gradle & AGP version",
                                    "Check namespace & AndroidManifest",
                                    "Resolve dependency conflicts",
                                    "Re-scan & verify build workflow"
                                )
                            }
                            NeonSpectrumCard(
                                startColor = CyanBlue,
                                endColor = ElectricPurple,
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.SmartToy, contentDescription = null, tint = CyanBlue, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "SMFTA AI Suggestions",
                                            color = CyanBlue,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                    }
                                    StatusBadge("Recommended", EmeraldGreen)
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        suggestions.forEach { tip ->
                                            Row(verticalAlignment = Alignment.Top) {
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = null,
                                                    tint = EmeraldGreen,
                                                    modifier = Modifier
                                                        .size(15.dp)
                                                        .padding(top = 1.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    tip,
                                                    color = TextPrimary,
                                                    fontSize = 12.sp,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(104.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(Color.Black)
                                            .border(
                                                1.dp,
                                                Brush.linearGradient(listOf(CyanBlue.copy(alpha = 0.6f), NeonOrange.copy(alpha = 0.6f))),
                                                RoundedCornerShape(16.dp)
                                            )
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.img_ai_robot),
                                            contentDescription = "SMFTA AI Assistant Mascot",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }

                        // Primary Auto Fix Now Button
                        item {
                            GradientButton(
                                text = if (ui.isBusy) "Analyzing & Fixing..." else "Auto Fix Now",
                                icon = Icons.Default.AutoFixHigh,
                                enabled = !ui.isBusy,
                                accentStart = NeonOrangeGlow,
                                accentEnd = ElectricPurple,
                                onClick = {
                                    if (logsInput.isNotBlank()) {
                                        vm.runAiAutoRepairWorkflow(logsInput, filePath, fileContent)
                                    } else {
                                        vm.runRescanChecks()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // Secondary Action Row
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { selectedTab = 2 },
                                    shape = RoundedCornerShape(14.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, CyanBlue.copy(alpha = 0.7f)),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = CyanBlue.copy(alpha = 0.08f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                ) {
                                    Icon(Icons.Default.Settings, contentDescription = null, tint = CyanBlue, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Apply Manually", fontSize = 11.sp, color = TextPrimary, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { vm.runRescanChecks() },
                                    shape = RoundedCornerShape(14.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonMagenta.copy(alpha = 0.7f)),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = ElectricPurple.copy(alpha = 0.1f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = NeonMagenta, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Re-Scan Project", fontSize = 11.sp, color = TextPrimary, maxLines = 1)
                                }
                            }
                        }

                        // Build Health Card
                        item {
                            val gradleOk = ui.rescanChecks.find { it.name.contains("Gradle", true) || it.name.contains("Workflow", true) }?.status == "PASS" || ui.workflowInstalled == true
                            val depsOk = ui.rescanChecks.find { it.name.contains("GitHub", true) || it.name.contains("Database", true) }?.status == "PASS" || ui.githubConnected
                            val aiOk = ui.aiProviders.any { it.enabled }
                            val readyOk = healthPercent >= 70
                            NeonSpectrumCard(
                                startColor = NeonOrange,
                                endColor = ElectricPurple,
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Shield, contentDescription = null, tint = CyanBlue, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Build Health", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // Circular Ring Gauge
                                    Box(modifier = Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            val strokeWidth = 8.dp.toPx()
                                            drawArc(
                                                color = Color.White.copy(alpha = 0.12f),
                                                startAngle = -90f,
                                                sweepAngle = 360f,
                                                useCenter = false,
                                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                                                size = Size(size.width - strokeWidth, size.height - strokeWidth),
                                                topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                                            )
                                            drawArc(
                                                brush = Brush.sweepGradient(listOf(EmeraldGreen, CyanBlue, EmeraldGreen)),
                                                startAngle = -90f,
                                                sweepAngle = 360f * (healthPercent / 100f),
                                                useCenter = false,
                                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                                                size = Size(size.width - strokeWidth, size.height - strokeWidth),
                                                topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                                            )
                                        }
                                        Text("$healthPercent%", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        HealthCheckRow("Workflow Setup", gradleOk)
                                        HealthCheckRow("GitHub Link", depsOk)
                                        HealthCheckRow("AI Provider", aiOk)
                                        HealthCheckRow("Build Ready", readyOk)
                                    }

                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Success Rate", fontSize = 10.sp, color = TextSecondary)
                                        Text(
                                            if (totalBuilds > 0) "${"%.1f".format(successRate)}%" else "—",
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = EmeraldGreen
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Canvas(modifier = Modifier.width(74.dp).height(26.dp)) {
                                            val pts = if (builds.size >= 2) {
                                                builds.take(7).reversed().map {
                                                    if (it.status.equals("SUCCESS", true)) 0.2f else 0.85f
                                                }
                                            } else listOf(0.6f, 0.5f, 0.45f, 0.35f, 0.25f)
                                            val step = size.width / (pts.size - 1).coerceAtLeast(1)
                                            val path = Path()
                                            pts.forEachIndexed { i, yRatio ->
                                                val x = i * step
                                                val y = yRatio * size.height
                                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                            }
                                            drawPath(path, color = EmeraldGreen, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                                            val lastX = (pts.size - 1) * step
                                            val lastY = pts.last() * size.height
                                            drawCircle(color = EmeraldGreen, radius = 3.dp.toPx(), center = Offset(lastX, lastY))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        // Diagnostics Tab
                        item {
                            val stageColor = when (ui.repairStage) {
                                "Completed", "No Errors Detected" -> EmeraldGreen
                                "Failed", "Manual Action Required" -> CrimsonError
                                "Idle" -> TextSecondary
                                else -> CyanBlue
                            }
                            NeonSpectrumCard(startColor = CyanBlue, endColor = ElectricPurple) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Repair Status", style = MaterialTheme.typography.titleMedium)
                                    StatusBadge(ui.repairStage, stageColor)
                                }
                                Spacer(Modifier.height(12.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    MiniStat("${ui.repairErrorCount}", "Errors", CrimsonError)
                                    MiniStat("${ui.repairFixedCount}", "Fixed", EmeraldGreen)
                                    MiniStat("${ui.repairRemainingCount}", "Remaining", AmberWarning)
                                    MiniStat("${ui.repairChangedFiles.size}", "Files", CyanBlue)
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "Tests: ${ui.repairTestResult} • Build: ${ui.activeBuild?.status ?: ui.repairBuildResult}",
                                    fontSize = 11.sp,
                                    color = TextSecondary
                                )
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GradientButton(
                                        text = if (ui.isBusy) "Scanning..." else "Run Re-Scan",
                                        icon = Icons.Default.Refresh,
                                        enabled = !ui.isBusy,
                                        accentStart = CyanBlue,
                                        accentEnd = ElectricPurple,
                                        onClick = { vm.runRescanChecks() },
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = { onNavigate("system_diagnostics") },
                                        modifier = Modifier.height(50.dp),
                                        shape = RoundedCornerShape(16.dp)
                                    ) {
                                        Text("Full Check", color = NeonOrangeGlow, fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        if (ui.rescanChecks.isNotEmpty()) {
                            val allPassed = ui.rescanChecks.all { it.status == "PASS" }
                            item {
                                NeonGlowCard(glowColor = if (allPassed) EmeraldGreen else AmberWarning, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        if (allPassed) "ALL CHECKS PASSED • BUILD READY" else "Re-Scan Check Results",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (allPassed) EmeraldGreen else AmberWarning
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    ui.rescanChecks.forEach { chk ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(chk.name, fontSize = 12.sp, color = TextPrimary)
                                            StatusBadge(chk.status, if (chk.status == "PASS") EmeraldGreen else AmberWarning)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        // Manual Help Tab
                        item {
                            GlassCard(accentColor = ElectricPurple, modifier = Modifier.fillMaxWidth()) {
                                Text("Manual Error Analysis", style = MaterialTheme.typography.titleMedium, color = NeonOrangeGlow)
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = logsInput,
                                    onValueChange = { logsInput = it },
                                    label = { Text("Build Error Logs") },
                                    minLines = 3,
                                    maxLines = 6,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = filePath,
                                    onValueChange = { filePath = it },
                                    label = { Text("Source File Path (optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = fileContent,
                                    onValueChange = { fileContent = it },
                                    label = { Text("Source Snippet (optional)") },
                                    minLines = 2,
                                    maxLines = 5,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (ui.errorMessage.isNotBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(ui.errorMessage, color = CrimsonError, fontSize = 12.sp)
                                }
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GradientButton(
                                        text = if (ui.isBusy) "Analyzing..." else "Analyze Build Errors",
                                        icon = Icons.Default.AutoFixHigh,
                                        enabled = !ui.isBusy && logsInput.isNotBlank(),
                                        accentStart = NeonOrangeGlow,
                                        accentEnd = ElectricPurple,
                                        onClick = { vm.runAiAutoRepairWorkflow(logsInput, filePath, fileContent) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(onClick = { vm.cancelAiRepair() }, modifier = Modifier.height(50.dp), shape = RoundedCornerShape(16.dp)) {
                                        Text("Cancel", color = CrimsonError)
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { showChangedFiles = !showChangedFiles }, modifier = Modifier.weight(1f)) {
                                        Text("Affected Files", fontSize = 11.sp, color = CyanBlue)
                                    }
                                    OutlinedButton(onClick = { onNavigate("live_build_logs") }, modifier = Modifier.weight(1f)) {
                                        Text("View Logs", fontSize = 11.sp, color = TextPrimary)
                                    }
                                }
                            }
                        }
                    }
                }

                // Shared Changed Files & AI Patch Review Section
                if (showChangedFiles && ui.repairChangedFiles.isNotEmpty()) {
                    item {
                        NeonGlowCard(glowColor = CyanBlue, modifier = Modifier.fillMaxWidth()) {
                            Text("Changed / Affected Files", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            ui.repairChangedFiles.forEach { f ->
                                Text("• $f", fontSize = 12.sp, color = CyanBlue)
                            }
                        }
                    }
                }

                ui.aiAnalysis?.let { analysis ->
                    item {
                        GlassCard(accentColor = CyanBlue, modifier = Modifier.fillMaxWidth()) {
                            Text("Root Cause & Diagnosis", style = MaterialTheme.typography.titleMedium, color = CyanBlue)
                            Spacer(Modifier.height(4.dp))
                            Text(analysis.diagnosis, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Spacer(Modifier.height(6.dp))
                            Text("Root Cause: ${analysis.root_cause}", fontSize = 12.sp, color = TextSecondary)
                        }
                    }
                    items(analysis.suggested_fixes) { fix ->
                        GlassCard(accentColor = EmeraldGreen, modifier = Modifier.fillMaxWidth()) {
                            Text("Fix Preview: ${fix.file_path}", style = MaterialTheme.typography.titleMedium, color = EmeraldGreen)
                            Text(fix.explanation, fontSize = 12.sp, color = TextSecondary)
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(TerminalBlack)
                                    .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                    .padding(8.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    fix.original_snippet.lines().forEach { line ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(CrimsonError.copy(alpha = 0.14f))
                                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                        ) {
                                            Text("- $line", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = CrimsonError)
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    fix.fixed_snippet.lines().forEach { line ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(EmeraldGreen.copy(alpha = 0.14f))
                                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                        ) {
                                            Text("+ $line", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = EmeraldGreen)
                                        }
                                    }
                                }
                            }
                            if (ui.autoRepairAttempts > 0) {
                                Spacer(Modifier.height(4.dp))
                                Text("Auto-rebuild loop attempt: ${ui.autoRepairAttempts}/2", fontSize = 11.sp, color = CyanBlue)
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GradientButton(
                                    text = if (ui.isBusy) "Applying..." else "Approve & Rebuild",
                                    enabled = !ui.isBusy,
                                    accentStart = EmeraldGreen,
                                    accentEnd = CyanBlue,
                                    onClick = { vm.applyAiPatch(fix.file_path, fix.original_snippet, fix.fixed_snippet) },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = { onNavigate("build_apk") },
                                    modifier = Modifier.weight(1f).height(50.dp),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Text("Build Studio", color = NeonOrangeGlow)
                                }
                            }
                        }
                    }
                }

                if (ui.appliedPatchBranch.isNotBlank()) {
                    item {
                        NeonGlowCard(glowColor = EmeraldGreen, modifier = Modifier.fillMaxWidth()) {
                            Text("Patch branch: ${ui.appliedPatchBranch}", color = EmeraldGreen, fontWeight = FontWeight.Bold)
                            Text("Build: ${ui.repairBuildResult} • Tests: ${ui.repairTestResult}", fontSize = 11.sp, color = TextSecondary)
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = { vm.rollbackLastAiPatch() }, modifier = Modifier.fillMaxWidth()) {
                                Text("Rollback Last AI Patch", color = CrimsonError)
                            }
                        }
                    }
                }

                // Footer Meta Row
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(CardDark.copy(alpha = 0.85f))
                            .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FooterMetaItem(Icons.Default.Schedule, "Stage", ui.repairStage, ElectricPurple)
                        FooterMetaItem(Icons.Default.Inventory2, "Version", "v${BuildConfig.VERSION_NAME}", CyanBlue)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Build ID", activeBuildIdLabel))
                            }
                        ) {
                            FooterMetaItem(Icons.Default.Tag, "Build ID", activeBuildIdLabel, NeonOrangeGlow)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Build ID", tint = TextSecondary, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthCheckRow(label: String, passed: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (passed) Icons.Default.Check else Icons.Default.Schedule,
            contentDescription = null,
            tint = if (passed) EmeraldGreen else AmberWarning,
            modifier = Modifier.size(13.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            label,
            fontSize = 11.sp,
            color = if (passed) TextPrimary else AmberWarning,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MiniStat(value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = color)
        Text(label, fontSize = 10.sp, color = TextSecondary)
    }
}

@Composable
private fun FooterMetaItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Column {
            Text(label, fontSize = 9.sp, color = TextMuted)
            Text(value, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1)
        }
    }
}

@Composable
fun AiProviderSettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val ui by vm.ui.collectAsState()

    val defaultModels = remember {
        mapOf(
            "gemini" to "gemini-3.5-flash-lite",
            "groq" to "llama-3.3-70b-versatile",
            "openrouter" to "google/gemini-3.5-flash-lite",
            "openai" to "gpt-4.1-mini",
            "custom" to ""
        )
    }
    var provider by remember(settings.aiProvider) {
        mutableStateOf(settings.aiProvider.ifBlank { "gemini" }.lowercase())
    }
    var endpoint by remember(settings.aiEndpointUrl) { mutableStateOf(settings.aiEndpointUrl) }
    var model by remember(settings.aiModelName, provider) {
        mutableStateOf(
            settings.aiModelName.takeIf { it.isNotBlank() && provider == settings.aiProvider.lowercase() }
                ?: defaultModels[provider]
                ?: "gemini-3.5-flash-lite"
        )
    }
    var apiKey by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.loadAiProviders() }

    val autoProfileName = when (provider) {
        "gemini" -> "Gemini (${model.ifBlank { "gemini-3.5-flash-lite" }})"
        "groq" -> "Groq (${model.ifBlank { "llama-3.3-70b-versatile" }})"
        "openrouter" -> "OpenRouter"
        "openai" -> "OpenAI"
        else -> "Custom Provider"
    }

    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
            SmftaTopBar("AI Setup", "Pick provider & paste API key", onBack = onBack)
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    NeonSpectrumCard(startColor = NeonOrangeGlow, endColor = ElectricPurple, modifier = Modifier.fillMaxWidth()) {
                        Text("Quick Connect AI", style = MaterialTheme.typography.titleMedium, color = NeonOrangeGlow, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf("gemini" to "Gemini", "groq" to "Groq", "openrouter" to "OpenRouter", "openai" to "OpenAI", "custom" to "Custom")) { (p, label) ->
                                FilterChip(
                                    selected = provider == p,
                                    onClick = {
                                        provider = p
                                        if (p != "custom") {
                                            endpoint = ""
                                            model = defaultModels[p] ?: ""
                                        }
                                    },
                                    label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                                )
                            }
                        }
                        if (provider == "gemini") {
                            Spacer(Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(
                                    listOf(
                                        "gemini-3.5-flash-lite" to "3.5 Flash Lite",
                                        "gemini-2.5-flash" to "2.5 Flash",
                                        "gemini-2.5-pro" to "2.5 Pro"
                                    )
                                ) { (m, label) ->
                                    FilterChip(
                                        selected = model == m,
                                        onClick = { model = m },
                                        label = { Text(label, fontSize = 11.sp) }
                                    )
                                }
                            }
                        } else if (provider == "groq") {
                            Spacer(Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(
                                    listOf(
                                        "llama-3.3-70b-versatile" to "Llama 3.3 70B",
                                        "llama-3.1-8b-instant" to "Llama 3.1 8B Fast",
                                        "openai/gpt-oss-120b" to "GPT-OSS 120B"
                                    )
                                ) { (m, label) ->
                                    FilterChip(
                                        selected = model == m,
                                        onClick = { model = m },
                                        label = { Text(label, fontSize = 11.sp) }
                                    )
                                }
                            }
                        } else if (provider == "custom") {
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = endpoint,
                                onValueChange = { endpoint = it },
                                label = { Text("HTTPS Endpoint URL") },
                                placeholder = { Text("https://api.example.com/v1") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (ui.availableAiModels.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("Live Models from API", fontSize = 11.sp, color = CyanBlue, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(ui.availableAiModels) { liveModel ->
                                    FilterChip(
                                        selected = model == liveModel,
                                        onClick = { model = liveModel },
                                        label = { Text(liveModel, fontSize = 11.sp, maxLines = 1) }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = model,
                            onValueChange = { model = it },
                            label = { Text("Model Name (or pick above)") },
                            placeholder = { Text(defaultModels[provider].orEmpty().ifBlank { "e.g. gpt-4o-mini" }) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("Paste API Key") },
                            placeholder = { Text(if (provider == "gemini") "AIza..." else if (provider == "groq") "gsk_..." else "sk-...") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { vm.fetchLiveAiModels(provider, endpoint.trim(), apiKey.trim()) },
                            enabled = !ui.isBusy && apiKey.isNotBlank() && (provider != "custom" || endpoint.startsWith("https://", true)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Fetch Live Models")
                        }
                        if (ui.aiTestMessage.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(ui.aiTestMessage, color = EmeraldGreen, fontSize = 12.sp)
                        }
                        if (ui.errorMessage.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(ui.errorMessage, color = CrimsonError, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        val canSave = !ui.isBusy &&
                            apiKey.isNotBlank() &&
                            model.isNotBlank() &&
                            (provider != "custom" || endpoint.startsWith("https://", true))
                        LaunchedEffect(ui.aiTestMessage) {
                            if (ui.aiTestMessage.contains("Verified & Active")) {
                                apiKey = ""
                            }
                        }
                        GradientButton(
                            text = if (ui.isBusy) "Verifying…" else "Verify & Activate",
                            icon = Icons.Default.CloudDone,
                            enabled = canSave,
                            accentStart = NeonOrangeGlow,
                            accentEnd = ElectricPurple,
                            onClick = {
                                vm.saveAndTestAi(autoProfileName, provider, endpoint.trim(), model.trim(), apiKey.trim())
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                if (ui.aiProviders.isNotEmpty()) {
                    item { Text("Saved Providers", style = MaterialTheme.typography.titleMedium, color = TextPrimary) }
                    items(ui.aiProviders) { profile ->
                        NeonSpectrumCard(
                            startColor = if (settings.aiProviderId == profile.id) EmeraldGreen else CyanBlue,
                            endColor = ElectricPurple,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(profile.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${profile.provider_type.uppercase()} • ${profile.model_name}", color = TextSecondary, fontSize = 11.sp)
                                }
                                StatusBadge(
                                    if (profile.enabled) (if (settings.aiProviderId == profile.id) "ACTIVE" else "READY") else "KEY MISSING",
                                    if (profile.enabled) EmeraldGreen else AmberWarning
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { vm.setActiveAiProvider(profile.id) },
                                    enabled = profile.enabled,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (settings.aiProviderId == profile.id) "Active" else "Use")
                                }
                                OutlinedButton(
                                    onClick = { vm.testAiProviderById(profile.id) },
                                    enabled = profile.enabled && !ui.isBusy,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Test")
                                }
                                IconButton(onClick = { vm.deleteAiProvider(profile.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete provider", tint = CrimsonError)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LivePreviewScreen(vm: MainViewModel, onBack: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val project = ui.selectedProject

    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
            SmftaTopBar("Live Preview", project?.name ?: "No Project Selected", onBack = onBack)
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (project == null) {
                    NeonSpectrumCard(startColor = AmberWarning, endColor = NeonOrange, modifier = Modifier.fillMaxWidth()) {
                        Text("Import an HTML project or APK first to preview it here.", color = TextPrimary)
                    }
                } else if (project.isHtmlProject) {
                    StatusBadge("HTML WebView Preview (Not a Native Android App)", EmeraldGreen)
                    val htmlFile = File(project.localPath).let { f ->
                        when {
                            f.isDirectory -> File(f, "index.html")
                            f.extension.equals("zip", true) -> File(f.parentFile, "extracted/index.html")
                            else -> f
                        }
                    }
                    if (htmlFile.exists()) {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = false
                                    settings.allowFileAccess = true
                                    loadUrl("file://${htmlFile.absolutePath}")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .border(1.dp, BorderSubtle, RoundedCornerShape(18.dp))
                        )
                    } else {
                        NeonSpectrumCard(startColor = AmberWarning, endColor = NeonOrange, modifier = Modifier.fillMaxWidth()) {
                            Text("index.html not found at root of extracted archive.")
                        }
                    }
                } else {
                    StatusBadge("Project & Artifact Metadata Preview", CyanBlue)
                    NeonSpectrumCard(startColor = CyanBlue, endColor = ElectricPurple, modifier = Modifier.fillMaxWidth()) {
                        Text("Name: ${project.name}", style = MaterialTheme.typography.titleMedium)
                        Text("Type: ${project.sourceType.uppercase()}", style = MaterialTheme.typography.bodyMedium)
                        Text("Package: ${project.packageName}", style = MaterialTheme.typography.bodyMedium)
                        Text("Size: ${project.sizeBytes / 1024} KB", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
