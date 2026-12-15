package com.smfta.appsbuild.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.compose.ui.platform.LocalContext
import com.smfta.appsbuild.ui.theme.*
import com.smfta.appsbuild.ui.viewmodel.MainViewModel
import java.io.File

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
    var renameTargetId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().background(GraphiteBlack)) {
        SmftaTopBar("Project Library", "${projects.size} Projects", onBack = onBack) {
            IconButton(onClick = { onNavigate("import_project") }) {
                Icon(Icons.Default.Add, contentDescription = "Import", tint = NeonOrange)
            }
        }
        LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(projects) { project ->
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
                                vm.selectProject(project)
                                onNavigate("file_explorer")
                            }) {
                                Icon(Icons.Default.FolderOpen, contentDescription = "Browse Files", tint = EmeraldGreen)
                            }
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
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize().background(GraphiteBlack)) {
        SmftaTopBar("APK / AAB Library", "${artifacts.count { it.verified }} Verified • ${artifacts.size} Total", onBack = onBack)
        LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(artifacts, key = { it.id }) { art ->
                val localFile = remember(art.localPath) { art.localPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() } }
                GlassCard(accentColor = EmeraldGreen, modifier = Modifier.fillMaxWidth()) {
                    Text(art.name, style = MaterialTheme.typography.titleMedium)
                    Text("${art.artifactType.uppercase()} • ${art.sizeBytes / 1024} KB", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(4.dp))
                    StatusBadge(if (art.verified) "VERIFIED • ${art.signingStatus}" else "NOT VERIFIED", if (art.verified) EmeraldGreen else AmberWarning)
                    if (art.sha256.isNotBlank()) Text("SHA-256: ${art.sha256}", fontSize = 10.sp, color = CyanBlue)
                    if (art.localPath.isNotBlank()) Text("Saved: ${art.localPath}", fontSize = 10.sp, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        if (localFile != null && art.artifactType.equals("apk", true)) {
                            OutlinedButton(
                                onClick = { vm.apkDownloader.launchApkInstaller(localFile) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Install", color = EmeraldGreen, fontSize = 12.sp)
                            }
                        }
                        if (localFile != null) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", localFile)
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/vnd.android.package-archive"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share ${art.name}"))
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Share", color = CyanBlue, fontSize = 12.sp)
                            }
                        }
                        IconButton(onClick = { vm.deleteArtifact(art) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Artifact", tint = CrimsonError)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BuildHistoryScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val builds by vm.builds.collectAsState()
    LaunchedEffect(Unit) { vm.refreshBuildHistory() }
    Column(modifier = Modifier.fillMaxSize().background(GraphiteBlack)) {
        SmftaTopBar("Build History", "${builds.size} Builds Recorded", onBack = onBack) {
            IconButton(onClick = { vm.refreshBuildHistory() }) { Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = NeonOrange) }
        }
        LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(builds) { b ->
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
