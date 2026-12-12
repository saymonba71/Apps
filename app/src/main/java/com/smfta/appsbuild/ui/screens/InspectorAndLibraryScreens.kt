package com.smfta.appsbuild.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smfta.appsbuild.ui.theme.*
import com.smfta.appsbuild.ui.viewmodel.MainViewModel

@Composable
fun ApkInspectorScreen(vm: MainViewModel, onBack: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val report = ui.inspectionReport
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFile(uri, null)
    }

    Column(modifier = Modifier.fillMaxSize().background(GraphiteBlack)) {
        SmftaTopBar("APK Inspector", report?.fileName ?: "Select APK / AAB", onBack = onBack) {
            IconButton(onClick = { picker.launch(arrayOf("*/*")) }) {
                Icon(Icons.Default.FileOpen, contentDescription = "Open APK", tint = CyanBlue)
            }
        }
        LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (report == null) {
                item {
                    GlassCard(accentColor = CyanBlue, modifier = Modifier.fillMaxWidth()) {
                        Text("Tap the folder icon above to inspect any .apk or .aab file.")
                    }
                }
            } else {
                item {
                    GlassCard(accentColor = CyanBlue, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            report.appIcon?.let { bmp ->
                                Image(bmp.asImageBitmap(), contentDescription = "App Icon", modifier = Modifier.size(56.dp))
                                Spacer(Modifier.width(12.dp))
                            }
                            Column {
                                Text(report.appLabel, style = MaterialTheme.typography.titleLarge)
                                Text(report.packageName, style = MaterialTheme.typography.bodyMedium)
                                Text("v${report.versionName} (${report.versionCode}) • ${report.fileSizeBytes / 1024} KB", fontSize = 12.sp, color = TextSecondary)
                            }
                        }
                    }
                }
                item {
                    GlassCard(accentColor = if (report.isSigned) EmeraldGreen else AmberWarning, modifier = Modifier.fillMaxWidth()) {
                        StatusBadge(if (report.isSigned) "Signed Package" else "Unsigned / Bundle", if (report.isSigned) EmeraldGreen else AmberWarning)
                        Spacer(Modifier.height(8.dp))
                        Text("Certificate: ${report.certificateSubject}", fontSize = 12.sp, color = TextPrimary)
                        Text("SHA-256: ${report.sha256Fingerprint}", fontSize = 11.sp, color = TextSecondary)
                        Text("SDK: min ${report.minSdk} / target ${report.targetSdk} • ZIP entries: ${report.entriesCount}", fontSize = 12.sp, color = TextSecondary)
                    }
                }
                item {
                    GlassCard(accentColor = ElectricPurple, modifier = Modifier.fillMaxWidth()) {
                        Text(if (report.isAab) "Bundle Entries (${report.permissions.size})" else "Permissions (${report.permissions.size})", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        report.permissions.take(30).forEach { perm ->
                            Text("• $perm", fontSize = 11.sp, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ApkToolsScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxSize().background(GraphiteBlack)) {
        SmftaTopBar("APK Tools", "Package Analysis & Utilities", onBack = onBack)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassCard(accentColor = CyanBlue, onClick = { onNavigate("apk_inspector") }, modifier = Modifier.fillMaxWidth()) {
                Text("Inspect Manifest, Permissions & Certificates", style = MaterialTheme.typography.titleMedium)
                Text("Reads real PackageManager metadata and X.509 SHA-256 fingerprints.", style = MaterialTheme.typography.bodyMedium)
            }
            GlassCard(accentColor = NeonOrange, onClick = { onNavigate("import_apk") }, modifier = Modifier.fillMaxWidth()) {
                Text("Import & Verify APK Signature", style = MaterialTheme.typography.titleMedium)
                Text("Validates ZIP/APK PK header and extracts app icon & SDK targets.", style = MaterialTheme.typography.bodyMedium)
            }
            GlassCard(accentColor = ElectricPurple, onClick = { onNavigate("import_aab") }, modifier = Modifier.fillMaxWidth()) {
                Text("Inspect Android App Bundle (.aab)", style = MaterialTheme.typography.titleMedium)
                Text("Examines bundle modules and metadata entries.", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
fun ProjectLibraryScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val projects by vm.projects.collectAsState()
    var query by remember { mutableStateOf("") }
    val filteredProjects = remember(projects, query) {
        val needle = query.trim()
        if (needle.isEmpty()) projects else projects.filter {
            it.name.contains(needle, ignoreCase = true) ||
                it.packageName.contains(needle, ignoreCase = true) ||
                it.sourceType.contains(needle, ignoreCase = true)
        }
    }
    var renameTargetId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().background(GraphiteBlack)) {
        SmftaTopBar("Project Library", "${filteredProjects.size} of ${projects.size} Projects", onBack = onBack) {
            IconButton(onClick = { onNavigate("import_project") }) {
                Icon(Icons.Default.Add, contentDescription = "Import", tint = NeonOrange)
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Search name, package, or source") },
            label = { Text("Search projects") }
        )
        if (filteredProjects.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (projects.isEmpty()) "No projects yet. Import a project to get started." else "No projects match ‘$query’.", color = TextSecondary)
            }
        } else LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(filteredProjects) { project ->
                GlassCard(
                    accentColor = NeonOrange,
                    onClick = {
                        vm.selectProject(project)
                        onNavigate("build_config")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(project.name, style = MaterialTheme.typography.titleMedium)
                            Text("${project.sourceType.uppercase()} • ${project.packageName}", fontSize = 12.sp, color = TextSecondary)
                        }
                        Row {
                            IconButton(onClick = {
                                renameTargetId = project.id
                                renameText = project.name
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Rename", tint = CyanBlue)
                            }
                            IconButton(onClick = { vm.deleteProject(project.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = CrimsonError)
                            }
                        }
                    }
                }
            }
        }
    }

    if (renameTargetId != null) {
        AlertDialog(
            onDismissRequest = { renameTargetId = null },
            title = { Text("Rename Project") },
            text = { OutlinedTextField(value = renameText, onValueChange = { renameText = it }) },
            confirmButton = {
                TextButton(onClick = {
                    renameTargetId?.let { vm.renameProject(it, renameText) }
                    renameTargetId = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTargetId = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun ApkLibraryScreen(vm: MainViewModel, onBack: () -> Unit) {
    val artifacts by vm.artifacts.collectAsState()
    var query by remember { mutableStateOf("") }
    var verifiedOnly by remember { mutableStateOf(false) }
    val filteredArtifacts = remember(artifacts, query, verifiedOnly) {
        val needle = query.trim()
        artifacts.filter { artifact ->
            (!verifiedOnly || artifact.verified) && (needle.isEmpty() ||
                artifact.name.contains(needle, ignoreCase = true) ||
                artifact.artifactType.contains(needle, ignoreCase = true) ||
                artifact.signingStatus.contains(needle, ignoreCase = true))
        }
    }
    Column(modifier = Modifier.fillMaxSize().background(GraphiteBlack)) {
        SmftaTopBar("APK / AAB Library", "${artifacts.count { it.verified }} Verified • ${artifacts.size} Total", onBack = onBack)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Search artifacts") },
            label = { Text("Search APK / AAB") }
        )
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = verifiedOnly, onClick = { verifiedOnly = !verifiedOnly }, label = { Text("Verified only") })
            Spacer(Modifier.width(8.dp))
            Text("${filteredArtifacts.size} shown", color = TextSecondary, fontSize = 12.sp)
        }
        if (filteredArtifacts.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (artifacts.isEmpty()) "No APK or AAB artifacts saved yet." else "No artifacts match these filters.", color = TextSecondary)
            }
        } else LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(filteredArtifacts) { art ->
                GlassCard(accentColor = EmeraldGreen, modifier = Modifier.fillMaxWidth()) {
                    Text(art.name, style = MaterialTheme.typography.titleMedium)
                    Text("${art.artifactType.uppercase()} • ${art.sizeBytes / 1024} KB", style = MaterialTheme.typography.bodyMedium)
                    StatusBadge(if (art.verified) "VERIFIED • ${art.signingStatus}" else "NOT VERIFIED", if (art.verified) EmeraldGreen else AmberWarning)
                    if (art.sha256.isNotBlank()) Text("SHA-256: ${art.sha256}", fontSize = 10.sp, color = CyanBlue)
                    if (art.localPath.isNotBlank()) Text("Saved: ${art.localPath}", fontSize = 10.sp, color = TextSecondary)
                }
            }
        }
    }
}

@Composable
fun BuildHistoryScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val builds by vm.builds.collectAsState()
    var query by remember { mutableStateOf("") }
    var selectedStatus by remember { mutableStateOf("ALL") }
    val statuses = listOf("ALL", "RUNNING", "SUCCESS", "FAILURE", "CANCELLED")
    val filteredBuilds = remember(builds, query, selectedStatus) {
        val needle = query.trim()
        val activeStatuses = setOf("QUEUED", "IN_PROGRESS", "REQUESTED", "WAITING", "PENDING", "RUNNING")
        builds.filter { build ->
            (selectedStatus == "ALL" || build.status.equals(selectedStatus, ignoreCase = true) ||
                (selectedStatus == "RUNNING" && build.status.uppercase() in activeStatuses)) &&
                (needle.isEmpty() || build.projectName.contains(needle, ignoreCase = true) ||
                    build.githubRepo.contains(needle, ignoreCase = true) ||
                    build.githubBranch.contains(needle, ignoreCase = true) ||
                    build.buildType.contains(needle, ignoreCase = true))
        }
    }
    LaunchedEffect(Unit) { vm.refreshBuildHistory() }
    Column(modifier = Modifier.fillMaxSize().background(GraphiteBlack)) {
        SmftaTopBar("Build History", "${filteredBuilds.size} of ${builds.size} Builds", onBack = onBack) {
            IconButton(onClick = { vm.refreshBuildHistory() }) { Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = NeonOrange) }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Search project, repo, branch, or build type") },
            label = { Text("Search build history") }
        )
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            statuses.forEach { status ->
                FilterChip(selected = selectedStatus == status, onClick = { selectedStatus = status }, label = { Text(status) })
            }
        }
        if (filteredBuilds.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (builds.isEmpty()) "No builds recorded yet." else "No builds match these filters.", color = TextSecondary)
            }
        } else LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(filteredBuilds) { b ->
                val color = when (b.status.uppercase()) {
                    "SUCCESS" -> EmeraldGreen
                    "FAILURE", "CANCELLED" -> CrimsonError
                    else -> AmberWarning
                }
                GlassCard(accentColor = color, onClick = { vm.selectBuild(b); onNavigate("live_build_logs") }, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(b.projectName, style = MaterialTheme.typography.titleMedium)
                        StatusBadge(b.status, color)
                    }
                    Text("${b.buildType} • ${b.githubRepo} (${b.githubBranch})", style = MaterialTheme.typography.bodyMedium)
                    Text("GitHub run: ${b.githubRunId}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            }
        }
    }
}

@Composable
fun SecurityCenterScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val ui by vm.ui.collectAsState()
    val report = ui.inspectionReport
    Column(modifier = Modifier.fillMaxSize().background(GraphiteBlack)) {
        SmftaTopBar("Security Center", "APK Scanner, Signing & Privacy", onBack = onBack)
        LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                NeonGlowCard(glowColor = CyanBlue, modifier = Modifier.fillMaxWidth()) {
                    StatusBadge("Screenshots Allowed", CyanBlue)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Standard Android screenshots and screen recording are enabled as requested. Stored tokens and API keys remain encrypted with Android Keystore AES-256-GCM.",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }
            }
            item {
                NeonGlowCard(glowColor = CyanBlue, onClick = { onNavigate("apk_inspector") }, modifier = Modifier.fillMaxWidth()) {
                    Text("APK Security Scanner & Permission Analysis", style = MaterialTheme.typography.titleMedium)
                    Text(
                        report?.let { "${it.packageName} • ${it.permissions.size} permissions • ${if (it.isSigned) "Signed" else "Unsigned"}" }
                            ?: "Tap to inspect an APK/AAB for permissions, manifest, and certificate",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            item {
                NeonGlowCard(glowColor = NeonOrange, onClick = { onNavigate("signing_manager") }, modifier = Modifier.fillMaxWidth()) {
                    Text("Signing Manager & Keystore", style = MaterialTheme.typography.titleMedium)
                    Text("Manage release keystores, certificate info & secure backup", style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                NeonGlowCard(glowColor = ElectricPurple, onClick = { onNavigate("security_privacy") }, modifier = Modifier.fillMaxWidth()) {
                    Text("Credential & Privacy Protection", style = MaterialTheme.typography.titleMedium)
                    Text("Android Keystore AES-256-GCM & log secret redaction", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
