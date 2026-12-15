package com.smfta.appsbuild.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smfta.appsbuild.R

val SmftaOrangePurpleBrush: Brush
    get() = Brush.horizontalGradient(listOf(NeonOrangeGlow, NeonOrange, NeonMagenta, ElectricPurple))

val SmftaSpectrumBorderBrush: Brush
    get() = Brush.linearGradient(listOf(NeonOrangeGlow, NeonOrange.copy(alpha = 0.7f), ElectricPurple, CyanBlue.copy(alpha = 0.6f)))

@Composable
fun NeonWaveBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(GraphiteBlack)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_neon_header_wave),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .align(Alignment.TopCenter)
                .alpha(0.55f)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            GraphiteBlack.copy(alpha = 0.65f),
                            GraphiteBlack
                        )
                    )
                )
        )
        content()
    }
}

@Composable
fun SmftaBrandHeader(
    userInitial: String = "S",
    notificationCount: Int = 0,
    onNotificationsClick: () -> Unit,
    onProfileClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF0A1D2B), Color(0xFF150F20))))
                .border(1.2.dp, Brush.linearGradient(listOf(CyanBlue, ElectricPurple)), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Cloud, contentDescription = null, tint = CyanBlue, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.ExtraBold)) { append("SMFTA ") }
                    withStyle(SpanStyle(color = NeonOrangeGlow, fontWeight = FontWeight.ExtraBold)) { append("Apps ") }
                    withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.ExtraBold)) { append("Build") }
                },
                fontSize = 18.sp
            )
            Text("Build • Deploy • Grow", fontSize = 11.sp, color = TextSecondary)
        }
        Box(modifier = Modifier.size(48.dp)) {
            IconButton(
                onClick = onNotificationsClick,
                modifier = Modifier
                    .size(44.dp)
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .background(CardDark.copy(alpha = 0.85f))
                    .border(1.dp, BorderSubtle, CircleShape)
            ) {
                Icon(Icons.Default.Notifications, contentDescription = "Notifications", tint = TextPrimary, modifier = Modifier.size(20.dp))
            }
            if (notificationCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-1).dp, y = 1.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(CrimsonError),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (notificationCount > 9) "9+" else notificationCount.toString(),
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(CyanBlue, ElectricPurple, NeonMagenta)))
                .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                .clickable(onClick = onProfileClick),
            contentAlignment = Alignment.Center
        ) {
            Text(
                userInitial.take(1).uppercase().ifBlank { "S" },
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp
            )
        }
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    accentColor: Color = BorderSubtle,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val borderBrush = Brush.linearGradient(
        listOf(
            accentColor.copy(alpha = 0.72f),
            BorderSubtle,
            ElectricPurple.copy(alpha = 0.38f)
        )
    )
    Surface(
        modifier = modifier
            .clip(shape)
            .border(1.1.dp, borderBrush, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = CardGlass
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accentColor.copy(alpha = 0.11f),
                            CardDark.copy(alpha = 0.94f)
                        )
                    )
                )
                .padding(16.dp),
            content = content
        )
    }
}

@Composable
fun NeonSpectrumCard(
    modifier: Modifier = Modifier,
    startColor: Color = NeonOrangeGlow,
    endColor: Color = ElectricPurple,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF161422), Color(0xFF0D0F18), Color(0xFF141022)),
                    start = Offset(0f, 0f),
                    end = Offset(600f, 500f)
                )
            )
            .border(
                width = 1.3.dp,
                brush = Brush.linearGradient(
                    listOf(startColor.copy(alpha = 0.85f), startColor.copy(alpha = 0.25f), endColor.copy(alpha = 0.85f))
                ),
                shape = shape
            )
            .drawBehind {
                drawRoundRect(
                    brush = Brush.radialGradient(
                        listOf(startColor.copy(alpha = 0.20f), Color.Transparent),
                        center = Offset(size.width * 0.08f, size.height * 0.12f),
                        radius = size.width * 0.55f
                    ),
                    cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx())
                )
                drawRoundRect(
                    brush = Brush.radialGradient(
                        listOf(endColor.copy(alpha = 0.18f), Color.Transparent),
                        center = Offset(size.width * 0.92f, size.height * 0.88f),
                        radius = size.width * 0.55f
                    ),
                    cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx())
                )
            }
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding)
    ) {
        Column(content = content)
    }
}

@Composable
fun NeonGlowCard(
    modifier: Modifier = Modifier,
    glowColor: Color,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    NeonSpectrumCard(
        modifier = modifier,
        startColor = glowColor,
        endColor = if (glowColor == ElectricPurple) CyanBlue else ElectricPurple,
        onClick = onClick,
        contentPadding = PaddingValues(14.dp),
        content = content
    )
}

@Composable
fun CircularArrowButton(accentColor: Color) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(accentColor.copy(alpha = 0.16f))
            .border(1.dp, accentColor.copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = TextPrimary,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    accentStart: Color = NeonOrangeGlow,
    accentEnd: Color = ElectricPurple,
    textColor: Color = Color.White
) {
    val shape = RoundedCornerShape(16.dp)
    val brush = if (enabled) {
        Brush.horizontalGradient(listOf(accentStart, accentEnd))
    } else {
        Brush.horizontalGradient(listOf(TextMuted.copy(alpha = 0.35f), TextMuted.copy(alpha = 0.35f)))
    }
    Box(
        modifier = modifier
            .height(50.dp)
            .clip(shape)
            .background(brush)
            .border(
                1.dp,
                if (enabled) Color.White.copy(alpha = 0.25f) else BorderSubtle,
                shape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = if (enabled) textColor else TextSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                color = if (enabled) textColor else TextSecondary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StatusBadge(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SmftaTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(CardDark.copy(alpha = 0.9f))
                    .border(1.dp, BorderSubtle, CircleShape)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        actions()
    }
}

@Composable
fun SmftaBottomNavBar(
    currentRoute: String,
    onNavigate: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF07080F))
            .drawBehind {
                drawLine(
                    brush = Brush.horizontalGradient(listOf(NeonOrange.copy(alpha = 0.35f), ElectricPurple.copy(alpha = 0.45f), CyanBlue.copy(alpha = 0.35f))),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavItem("Overview", Icons.Default.Home, currentRoute == "overview") { onNavigate("overview") }
            NavItem("Import", Icons.Default.Download, currentRoute == "import_project") { onNavigate("import_project") }
            NavItem("Build APK", Icons.Default.RocketLaunch, currentRoute == "build_apk", highlightOrange = true) { onNavigate("build_apk") }
            NavItem("AI Fixer", Icons.Default.AutoFixHigh, currentRoute == "ai_fixer") { onNavigate("ai_fixer") }
            NavItem("Settings", Icons.Default.Settings, currentRoute == "settings" || currentRoute == "user_profile") { onNavigate("settings") }
        }
    }
}

@Composable
private fun NavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    highlightOrange: Boolean = false,
    onClick: () -> Unit
) {
    val activeBrush = if (highlightOrange) {
        Brush.verticalGradient(listOf(NeonOrangeGlow.copy(alpha = 0.95f), NeonOrange.copy(alpha = 0.85f)))
    } else {
        Brush.verticalGradient(listOf(NeonOrange.copy(alpha = 0.25f), ElectricPurple.copy(alpha = 0.28f)))
    }
    val tint = when {
        selected && highlightOrange -> Color.White
        selected -> NeonOrangeGlow
        else -> TextSecondary
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .then(
                if (selected) {
                    Modifier
                        .background(activeBrush)
                        .border(1.dp, if (highlightOrange) NeonGold else NeonOrangeGlow.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                } else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 10.sp, color = tint, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
        if (selected && !highlightOrange) {
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .width(22.dp)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(NeonOrangeGlow, ElectricPurple)))
            )
        }
    }
}
