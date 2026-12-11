package com.smfta.appsbuild.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smfta.appsbuild.ui.theme.*
import com.smfta.appsbuild.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onboardingDone: Boolean,
    hasUser: Boolean,
    onNavigate: (String) -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(if (visible) 1f else 0f, label = "splash")
    LaunchedEffect(Unit) {
        visible = true
        delay(900)
        when {
            !onboardingDone -> onNavigate("onboarding")
            !hasUser -> onNavigate("auth")
            else -> onNavigate("overview")
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(GraphiteBlack),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.alpha(alpha)) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(NeonOrange, ElectricPurple))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Build, contentDescription = null, tint = GraphiteBlack, modifier = Modifier.size(44.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text("SMFTA APPS BUILD", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(6.dp))
            Text("Import • Connect • Build • Ship", fontSize = 13.sp, color = NeonOrange)
        }
    }
}

@Composable
fun OnboardingScreen(
    onFinish: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    val slides = listOf(
        Triple("Real Android Builds", "Connect GitHub Actions free tier to compile real Debug APKs, Release APKs, and AAB bundles.", Icons.Default.RocketLaunch),
        Triple("Multi-Format Import & Inspection", "Import ZIP, HTML, APK, and AAB files with real manifest, permission, and X.509 certificate inspection.", Icons.Default.FolderZip),
        Triple("AI Fixer & Keystore Security", "Analyze Gradle build failures with your own AI provider while tokens stay encrypted in Android Keystore.", Icons.Default.Security)
    )
    val (title, desc, icon) = slides[step]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GraphiteBlack)
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onFinish) { Text("Skip", color = TextSecondary) }
        }
        GlassCard(accentColor = NeonOrange, modifier = Modifier.fillMaxWidth()) {
            Icon(icon, contentDescription = null, tint = NeonOrange, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(20.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(10.dp))
            Text(desc, style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
        }
        Column {
            Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                repeat(slides.size) { i ->
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .size(if (i == step) 10.dp else 8.dp)
                            .clip(CircleShape)
                            .background(if (i == step) NeonOrange else TextMuted)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            GradientButton(
                text = if (step < slides.lastIndex) "Next" else "Get Started",
                onClick = {
                    if (step < slides.lastIndex) step++ else onFinish()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun AuthScreen(
    vm: MainViewModel,
    onAuthenticated: () -> Unit,
    onContinueOffline: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().background(GraphiteBlack).padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Your Local Workspace", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(10.dp))
        Text(
            "SMFTA Apps Build has no account server. Your projects and settings stay on this device. Connect GitHub for cloud builds, Google Drive for backup, and an AI provider with your own key.",
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary
        )
        Spacer(Modifier.height(22.dp))
        GlassCard(accentColor = ElectricPurple, modifier = Modifier.fillMaxWidth()) {
            Text("No registration required", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text("GitHub, Drive and AI connections are configured separately in Settings. Secrets are encrypted locally using Android Keystore.", color = TextSecondary)
            Spacer(Modifier.height(18.dp))
            GradientButton("Open SMFTA Workspace", onClick = onAuthenticated, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onContinueOffline, modifier = Modifier.fillMaxWidth()) { Text("Continue in Local Mode", color = CyanBlue) }
        }
    }
}
