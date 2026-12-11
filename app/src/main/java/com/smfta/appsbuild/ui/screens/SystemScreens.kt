package com.smfta.appsbuild.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smfta.appsbuild.ui.theme.*
import com.smfta.appsbuild.ui.viewmodel.MainViewModel

@Composable
fun NotificationsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val items by vm.notifications.collectAsState()
    Column(modifier = Modifier.fillMaxSize().background(GraphiteBlack)) {
        SmftaTopBar("Notifications", "${items.size} Alerts", onBack = onBack) {
            TextButton(onClick = { vm.markNotificationsRead() }) {
                Text("Mark Read", color = NeonOrange)
            }
        }
        LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items) { n ->
                GlassCard(accentColor = if (n.isRead) BorderSubtle else NeonOrange, modifier = Modifier.fillMaxWidth()) {
                    Text(n.title, style = MaterialTheme.typography.titleMedium)
                    Text(n.message, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
fun UserProfileScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val settings by vm.settings.collectAsState()
    Column(modifier = Modifier.fillMaxSize().background(GraphiteBlack)) {
        SmftaTopBar("User Profile", "Local Workspace", onBack = onBack)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassCard(accentColor = NeonOrange, modifier = Modifier.fillMaxWidth()) {
                Text("SMFTA Apps Build", style = MaterialTheme.typography.titleLarge)
                Text("Version ${com.smfta.appsbuild.BuildConfig.VERSION_NAME} • Storage: this device + Google Drive", style = MaterialTheme.typography.bodyMedium)
                Text("GitHub: ${settings.githubUsername.ifBlank { "Not connected" }}", style = MaterialTheme.typography.bodyMedium)
                Text("Google Drive: ${settings.driveEmail.ifBlank { "Not connected" }}", style = MaterialTheme.typography.bodyMedium)
                Text("AI: ${settings.aiProvider} • ${settings.aiModelName}", style = MaterialTheme.typography.bodyMedium)
            }
            GradientButton("Manage Connections", onClick = { onNavigate("settings") }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit, onConnectDrive: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val ui by vm.ui.collectAsState()

    Column(modifier = Modifier.fillMaxSize().background(GraphiteBlack)) {
        SmftaTopBar("Settings", "SMFTA Platform Configuration", onBack = onBack)
        LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                GlassCard(accentColor = NeonOrange, modifier = Modifier.fillMaxWidth()) {
                    Text("GitHub Connection", style = MaterialTheme.typography.titleMedium)
                    Text(settings.githubUsername.ifBlank { "Not connected" }, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    GradientButton("Manage GitHub", onClick = { onNavigate("github_connect") }, modifier = Modifier.fillMaxWidth())
                }
            }
            item {
                GlassCard(accentColor = CyanBlue, modifier = Modifier.fillMaxWidth()) {
                    Text("Google Drive Backup", style = MaterialTheme.typography.titleMedium)
                    Text("Daily metadata snapshots run automatically. Manual backup also copies local project folders and downloaded APK/AAB artifacts. Secrets and keystores are excluded.", fontSize = 11.sp, color = TextSecondary)
                    Text(settings.driveEmail.ifBlank { "Not connected" }, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    GradientButton(if (settings.driveEmail.isBlank()) "Connect Google Drive" else "Reconnect Google Drive", onClick = onConnectDrive, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = { vm.backupToDrive() }, modifier = Modifier.fillMaxWidth()) { Text("Back Up Projects + Metadata Now", color = CyanBlue) }
                    OutlinedButton(onClick = { vm.restoreLatestDriveBackup() }, modifier = Modifier.fillMaxWidth()) { Text("Restore Latest Backup", color = ElectricPurple) }
                    if (settings.driveEmail.isNotBlank()) TextButton(onClick = { vm.disconnectDrive() }) { Text("Disconnect Drive", color = CrimsonError) }
                    if (ui.isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CyanBlue)
                    if (ui.statusMessage.isNotBlank()) Text(ui.statusMessage, color = EmeraldGreen, fontSize = 12.sp)
                    if (ui.errorMessage.isNotBlank()) Text(ui.errorMessage, color = CrimsonError, fontSize = 12.sp)
                }
            }
            item {
                GlassCard(accentColor = CyanBlue, onClick = { onNavigate("system_diagnostics") }, modifier = Modifier.fillMaxWidth()) {
                    Text("System Diagnostics", style = MaterialTheme.typography.titleMedium)
                    Text("Verify local database, GitHub, Google Drive and AI connections", style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                GlassCard(accentColor = NeonOrange, onClick = { onNavigate("branding_studio") }, modifier = Modifier.fillMaxWidth()) {
                    Text("App Branding Studio", style = MaterialTheme.typography.titleMedium)
                    Text("Customize app identity, PNG/WEBP icon & splash screen", style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                GlassCard(accentColor = ElectricPurple, onClick = { onNavigate("build_queue") }, modifier = Modifier.fillMaxWidth()) {
                    Text("Build Queue", style = MaterialTheme.typography.titleMedium)
                    Text("Manage pending and queued cloud builds", style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                GlassCard(accentColor = ElectricPurple, onClick = { onNavigate("ai_provider_settings") }, modifier = Modifier.fillMaxWidth()) {
                    Text("AI Provider Settings", style = MaterialTheme.typography.titleMedium)
                    Text("Provider: ${settings.aiProvider} • Model: ${settings.aiModelName}", style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                GlassCard(accentColor = CyanBlue, onClick = { onNavigate("user_profile") }, modifier = Modifier.fillMaxWidth()) {
                    Text("User Profile", style = MaterialTheme.typography.titleMedium)
                    Text("Local workspace, GitHub and Drive status", style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                GlassCard(accentColor = EmeraldGreen, onClick = { onNavigate("security_privacy") }, modifier = Modifier.fillMaxWidth()) {
                    Text("Security & Privacy", style = MaterialTheme.typography.titleMedium)
                    Text("Android Keystore encryption & secret redaction", style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                GlassCard(accentColor = BorderSubtle, onClick = { onNavigate("about") }, modifier = Modifier.fillMaxWidth()) {
                    Text("About SMFTA Apps Build", style = MaterialTheme.typography.titleMedium)
                    Text("Version ${com.smfta.appsbuild.BuildConfig.VERSION_NAME} • Direct GitHub / AI / Google Drive", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
fun SecurityPrivacyScreen(vm: MainViewModel, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().background(GraphiteBlack)) {
        SmftaTopBar("Security & Privacy", "Hardware-Backed Protection", onBack = onBack)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassCard(accentColor = EmeraldGreen, modifier = Modifier.fillMaxWidth()) {
                Text("Protection Guarantees", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text("• Tokens & AI API keys encrypted with Android Keystore AES-256-GCM.", fontSize = 13.sp, color = TextSecondary)
                Text("• GitHub PAT and AI keys are sent only to their selected services; they are never sent to a SMFTA backend.", fontSize = 13.sp, color = TextSecondary)
                Text("• ZIP extraction blocks path traversal (Zip-Slip).", fontSize = 13.sp, color = TextSecondary)
                Text("• File uploads validate extension, PK header, and 50 MB size cap.", fontSize = 13.sp, color = TextSecondary)
            }
            OutlinedButton(onClick = { vm.wipeCredentials() }, modifier = Modifier.fillMaxWidth()) {
                Text("Wipe Stored Encrypted Credentials", color = CrimsonError)
            }
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().background(GraphiteBlack)) {
        SmftaTopBar("About SMFTA Apps Build", "v${com.smfta.appsbuild.BuildConfig.VERSION_NAME} (${com.smfta.appsbuild.BuildConfig.VERSION_CODE})", onBack = onBack)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassCard(accentColor = NeonOrange, modifier = Modifier.fillMaxWidth()) {
                Text("SMFTA Apps Build", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Android Application Builder powered by Kotlin, Jetpack Compose, Room, Android Keystore, direct GitHub Actions builds, direct AI providers, and Google Drive backup.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
