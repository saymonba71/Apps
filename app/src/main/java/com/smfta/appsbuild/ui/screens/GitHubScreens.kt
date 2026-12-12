package com.smfta.appsbuild.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smfta.appsbuild.ui.theme.*
import com.smfta.appsbuild.ui.viewmodel.MainViewModel

@Composable
fun GitHubConnectionScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val ui by vm.ui.collectAsState()
    val settings by vm.settings.collectAsState()
    var tokenInput by remember { mutableStateOf("") }
    val isConnected = ui.githubConnected || settings.githubUsername.isNotBlank()
    val uriHandler = LocalUriHandler.current

    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
            SmftaTopBar("GitHub Connection", "Saved permanently in Android Keystore", onBack = onBack)
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(vertical = 10.dp)
            ) {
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
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(CardDark)
                                        .border(1.dp, if (isConnected) EmeraldGreen.copy(alpha = 0.6f) else NeonOrangeGlow.copy(alpha = 0.6f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Key, contentDescription = null, tint = if (isConnected) EmeraldGreen else NeonOrangeGlow, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text("GitHub Connection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (isConnected) "Saved permanently on this device" else "Enter PAT to connect directly",
                                        fontSize = 11.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                            StatusBadge(
                                label = if (isConnected) "● CONNECTED" else "OFFLINE",
                                color = if (isConnected) EmeraldGreen else AmberWarning
                            )
                        }

                        if (isConnected) {
                            Spacer(Modifier.height(14.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF141824))
                                    .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(Color.White),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            settings.userDisplayName.ifBlank { settings.githubUsername.ifBlank { "GH" } }
                                                .take(2).uppercase(),
                                            color = GraphiteBlack,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            settings.userDisplayName.ifBlank { settings.githubUsername.ifBlank { "GitHub User" } },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            if (settings.githubUsername.isNotBlank()) "@${settings.githubUsername}" else "Authenticated",
                                            fontSize = 12.sp,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { vm.logout() },
                                    shape = RoundedCornerShape(12.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, CrimsonError.copy(alpha = 0.65f))
                                ) {
                                    Icon(Icons.Default.LinkOff, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Disconnect", color = CrimsonError, fontSize = 12.sp)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            GradientButton(
                                text = "Open Build Studio",
                                icon = Icons.Default.RocketLaunch,
                                onClick = { onNavigate("build_apk") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = { tokenInput = it },
                            label = { Text(if (isConnected) "Replace GitHub Token (optional)" else "GitHub Personal Access Token") },
                            placeholder = { Text("ghp_... or github_pat_...") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (ui.statusMessage.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(ui.statusMessage, color = EmeraldGreen, fontSize = 12.sp)
                        }
                        if (ui.errorMessage.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(ui.errorMessage, color = CrimsonError, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        GradientButton(
                            text = if (ui.isBusy) "Validating…" else if (isConnected) "Update Token" else "Connect GitHub",
                            icon = Icons.Default.Link,
                            enabled = !ui.isBusy && tokenInput.isNotBlank(),
                            onClick = {
                                // Stay on this screen after connecting — never force-jump to all repos
                                vm.connectGitHub(tokenInput) {
                                    tokenInput = ""
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { uriHandler.openUri("https://github.com/settings/personal-access-tokens/new") },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Fine-Grained PAT", fontSize = 11.sp, color = CyanBlue)
                            }
                            OutlinedButton(
                                onClick = { uriHandler.openUri("https://github.com/settings/tokens/new") },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Classic PAT", fontSize = 11.sp, color = ElectricPurple)
                            }
                        }
                    }
                }

                if (isConnected) {
                    item {
                        NeonGlowCard(glowColor = CyanBlue, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Repository Selection", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        ui.selectedRepo?.let { "${it.full_name} • ${ui.selectedBranch}" }
                                            ?: "No repository selected yet (${ui.repos.size} available)",
                                        fontSize = 12.sp,
                                        color = TextSecondary
                                    )
                                }
                                OutlinedButton(onClick = {
                                    if (ui.repos.isEmpty()) vm.loadRepositories()
                                    onNavigate("repo_browser")
                                }) {
                                    Text("Choose", color = CyanBlue)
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
fun RepositoryBrowserScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val ui by vm.ui.collectAsState()
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        if (ui.repos.isEmpty()) vm.loadRepositories()
    }
    val filtered = remember(ui.repos, query) {
        if (query.isBlank()) ui.repos
        else ui.repos.filter { it.full_name.contains(query.trim(), ignoreCase = true) }
    }

    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
            SmftaTopBar("Select Repository", "${filtered.size} of ${ui.repos.size} Repositories", onBack = onBack) {
                IconButton(onClick = { vm.loadRepositories() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = NeonOrangeGlow)
                }
            }
            if (ui.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = NeonOrange)
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary) },
                placeholder = { Text("Search repository...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                if (filtered.isEmpty() && !ui.isBusy) {
                    item {
                        GlassCard(accentColor = AmberWarning, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                if (ui.repos.isEmpty()) "No repositories loaded. Check your GitHub token in Connection Settings."
                                else "No repository matches \"$query\"."
                            )
                            if (ui.errorMessage.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(ui.errorMessage, color = CrimsonError, fontSize = 12.sp)
                            }
                        }
                    }
                }
                items(filtered) { repo ->
                    val isSelected = ui.selectedRepo?.full_name == repo.full_name
                    NeonGlowCard(
                        glowColor = when {
                            isSelected -> EmeraldGreen
                            repo.isPrivate -> ElectricPurple
                            else -> CyanBlue
                        },
                        onClick = {
                            vm.selectRepoAndLoadBranches(repo)
                            vm.importGitHubRepoAsProject(repo, repo.default_branch)
                            onBack()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(repo.full_name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            StatusBadge(
                                label = if (isSelected) "Selected" else if (repo.isPrivate) "Private" else "Public",
                                color = if (isSelected) EmeraldGreen else if (repo.isPrivate) ElectricPurple else CyanBlue
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Default branch: ${repo.default_branch}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun BranchSelectionScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val ui by vm.ui.collectAsState()
    val repo = ui.selectedRepo

    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
            SmftaTopBar("Branch Selection", repo?.full_name ?: "Select Repository", onBack = onBack)
            if (ui.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CyanBlue)
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(ui.branches) { branch ->
                    NeonGlowCard(
                        glowColor = if (branch.name == ui.selectedBranch) NeonOrangeGlow else BorderSubtle,
                        onClick = {
                            vm.selectBranch(branch.name)
                            if (repo != null) {
                                vm.importGitHubRepoAsProject(repo, branch.name)
                            }
                            onBack()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(branch.name, style = MaterialTheme.typography.titleMedium)
                            if (branch.isProtected) StatusBadge("Protected", AmberWarning)
                        }
                    }
                }
            }
        }
    }
}
