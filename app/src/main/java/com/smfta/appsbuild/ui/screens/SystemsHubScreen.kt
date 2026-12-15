package com.smfta.appsbuild.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smfta.appsbuild.ui.theme.*
import com.smfta.appsbuild.ui.viewmodel.MainViewModel

private data class HubItem(
    val title: String,
    val subtitle: String,
    val route: String,
    val icon: ImageVector,
    val accent: Color,
    val status: String,
    val statusColor: Color
)

private data class HubCategory(
    val title: String,
    val accent: Color,
    val items: List<HubItem>
)

@Composable
fun SystemsHubScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val ui by vm.ui.collectAsState()
    val settings by vm.settings.collectAsState()
    val projects by vm.projects.collectAsState()
    val builds by vm.builds.collectAsState()
    val artifacts by vm.artifacts.collectAsState()
    val notifications by vm.notifications.collectAsState()

    var query by remember { mutableStateOf("") }
    val ghConnected = ui.githubConnected || settings.githubUsername.isNotBlank()
    val hasAi = ui.aiProviders.any { it.enabled }

    val categories = remember(projects, builds, artifacts, notifications, ui, settings, ghConnected, hasAi) {
        listOf(
            HubCategory(
                "Import & Project Files",
                NeonOrangeGlow,
                listOf(
                    HubItem("Import Project", "Choose ZIP, HTML, APK, AAB or URL", "import_project", Icons.Default.Download, NeonOrangeGlow, "Ready", EmeraldGreen),
                    HubItem("ZIP Import", "Extract & detect Gradle projects", "import_zip", Icons.Default.FolderZip, NeonOrange, "Ready", EmeraldGreen),
                    HubItem("HTML Import", "Offline HTML or web ZIP bundle", "import_html", Icons.Default.Html, EmeraldGreen, "Ready", EmeraldGreen),
                    HubItem("Website to APK", "HTTPS URL → Android WebView APK", "website_to_apk", Icons.Default.Language, CyanBlue, "Auto Icon", CyanBlue),
                    HubItem("Project File Explorer", "Browse, filter & edit source files", "file_explorer", Icons.Default.FolderOpen, ElectricPurple, ui.selectedProject?.let { "${it.fileCount} files" } ?: "Pick project", if (ui.selectedProject != null) EmeraldGreen else AmberWarning),
                    HubItem("Project Library", "All imported & generated projects", "project_library", Icons.Default.CollectionsBookmark, NeonOrangeGlow, "${projects.size} items", CyanBlue)
                )
            ),
            HubCategory(
                "Cloud Build & CI/CD",
                CyanBlue,
                listOf(
                    HubItem("Build Studio", "Auto-push, workflow & live pipeline", "build_apk", Icons.Default.RocketLaunch, CyanBlue, ui.activeBuild?.status ?: "Ready", if (ui.activeBuild?.status == "FAILURE") CrimsonError else EmeraldGreen),
                    HubItem("Build Configuration", "App name, package, version & target", "build_config", Icons.Default.Tune, NeonOrangeGlow, ui.buildType, CyanBlue),
                    HubItem("Live Build Logs", "Real-time Actions steps & logs", "live_build_logs", Icons.Default.Terminal, ElectricPurple, ui.activeBuild?.let { "Run #${it.github_run_id}" } ?: "Idle", if (ui.activeBuild != null) EmeraldGreen else TextSecondary),
                    HubItem("Build Results", "Verify APK/AAB signature & SHA-256", "build_results", Icons.Default.Verified, EmeraldGreen, ui.verificationResult?.verification_status ?: "Ready", if (ui.verificationResult?.verified == true) EmeraldGreen else TextSecondary),
                    HubItem("Build Queue", "Batch WorkManager build scheduler", "build_queue", Icons.Default.Queue, CyanBlue, "${ui.buildQueue.size} items", if (ui.buildQueue.isNotEmpty()) NeonOrangeGlow else TextSecondary),
                    HubItem("Build History", "Recorded GitHub Actions runs", "build_history", Icons.Default.History, NeonMagenta, "${builds.size} items", CyanBlue)
                )
            ),
            HubCategory(
                "GitHub & Branding",
                EmeraldGreen,
                listOf(
                    HubItem("GitHub Connection", "PAT login & Keystore security", "github_connect", Icons.Default.CloudDone, EmeraldGreen, if (ghConnected) "Connected" else "Needs Setup", if (ghConnected) EmeraldGreen else AmberWarning),
                    HubItem("Repository Browser", "Search, pick or create repos", "repo_browser", Icons.Default.Code, CyanBlue, if (ui.repos.isNotEmpty()) "${ui.repos.size} repos" else "Browse", if (ghConnected) EmeraldGreen else AmberWarning),
                    HubItem("Branch Selection", "Choose target build branch", "branch_select", Icons.Default.AccountTree, ElectricPurple, ui.selectedBranch, CyanBlue),
                    HubItem("Branding Studio", "App icon, splash & identity", "branding_studio", Icons.Default.Palette, NeonOrangeGlow, "Ready", EmeraldGreen),
                    HubItem("Live Preview", "Isolated HTML WebView preview", "live_preview", Icons.Default.Visibility, EmeraldGreen, "Ready", EmeraldGreen)
                )
            ),
            HubCategory(
                "AI & Security",
                ElectricPurple,
                listOf(
                    HubItem("AI Auto-Fixer", "Error diagnosis & diff patches", "ai_fixer", Icons.Default.AutoFixHigh, ElectricPurple, if (hasAi) "Ready" else "Needs Setup", if (hasAi) EmeraldGreen else AmberWarning),
                    HubItem("AI Provider Settings", "Gemini, Groq, OpenAI, OpenRouter", "ai_provider_settings", Icons.Default.SmartToy, NeonOrangeGlow, if (hasAi) settings.aiProvider.uppercase() else "Needs Setup", if (hasAi) EmeraldGreen else AmberWarning),
                    HubItem("APK Inspector", "Manifest, permissions & X.509 cert", "apk_inspector", Icons.AutoMirrored.Filled.ManageSearch, CyanBlue, "Ready", EmeraldGreen),
                    HubItem("APK Tools", "Inspect APK & AAB binaries", "apk_tools", Icons.Default.Build, NeonOrange, "Ready", EmeraldGreen),
                    HubItem("APK Library", "Install, share & delete APKs", "apk_library", Icons.Default.Inventory2, NeonMagenta, "${artifacts.size} items", CyanBlue),
                    HubItem("Security Center", "Scanner, signing & privacy overview", "security_center", Icons.Default.Security, EmeraldGreen, "Protected", EmeraldGreen),
                    HubItem("Signing Manager", "Keystore validation & Base64 copy", "signing_manager", Icons.Default.Key, AmberWarning, if (ui.signingKeystoreName.isBlank()) "Optional" else "Imported", if (ui.signingKeystoreName.isBlank()) TextSecondary else EmeraldGreen)
                )
            ),
            HubCategory(
                "System & Sync",
                NeonGold,
                listOf(
                    HubItem("System Diagnostics", "Live API, DB & rate-limit checks", "system_diagnostics", Icons.Default.MonitorHeart, CyanBlue, "Ready", EmeraldGreen),
                    HubItem("Notifications", "Build & import activity alerts", "notifications", Icons.Default.Notifications, NeonOrangeGlow, "${notifications.count { !it.isRead }} unread", if (notifications.any { !it.isRead }) CrimsonError else EmeraldGreen),
                    HubItem("User Profile", "Workspace stats & connections", "user_profile", Icons.Default.Person, ElectricPurple, if (ghConnected) "@${settings.githubUsername}" else "Local", CyanBlue),
                    HubItem("Settings", "Drive backup, cache & updates", "settings", Icons.Default.Settings, NeonGold, "Ready", EmeraldGreen),
                    HubItem("Security & Privacy", "AES-256-GCM credential wipe", "security_privacy", Icons.Default.Shield, EmeraldGreen, "Active", EmeraldGreen),
                    HubItem("About", "Version & architecture info", "about", Icons.Default.Info, TextSecondary, "Info", TextSecondary)
                )
            )
        )
    }

    val filteredCategories = remember(categories, query) {
        val q = query.trim()
        if (q.isBlank()) categories
        else categories.mapNotNull { cat ->
            val matched = cat.items.filter {
                it.title.contains(q, true) || it.subtitle.contains(q, true) || cat.title.contains(q, true)
            }
            if (matched.isEmpty()) null else cat.copy(items = matched)
        }
    }

    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
            SmftaTopBar("All Systems Hub", "Every module in one place", onBack = onBack)
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search tools, screens, or systems…", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CyanBlue) },
                        trailingIcon = {
                            if (query.isNotBlank()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear", tint = TextSecondary)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                filteredCategories.forEach { category ->
                    item(key = "cat_${category.title}") {
                        Text(
                            category.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = category.accent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(category.items, key = { it.route }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(CardDark.copy(alpha = 0.92f))
                                .border(1.dp, item.accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                                .clickable { onNavigate(item.route) }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(item.accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(item.icon, contentDescription = null, tint = item.accent, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.subtitle, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(8.dp))
                            StatusBadge(item.status, item.statusColor)
                        }
                    }
                }
            }
        }
    }
}
