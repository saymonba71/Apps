package com.smfta.appsbuild.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.smfta.appsbuild.ui.theme.*
import com.smfta.appsbuild.ui.viewmodel.MainViewModel
import java.io.File

private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "ico")
private val TEXT_EXTENSIONS = setOf(
    "kt", "java", "xml", "gradle", "kts", "json", "html", "htm",
    "css", "js", "ts", "yml", "yaml", "properties", "md", "txt", "pro", "toml", "sh", "bat"
)
private val IGNORED_SEGMENTS = setOf(".git", ".gradle", "build", "signing", "keystore")
private val IGNORED_NAMES = setOf(
    "local.properties", "release-keystore.jks", "keystore.properties",
    "google-services.json", "credentials.json", "service-account.json", "token.json"
)
private val IGNORED_EXTS = setOf("jks", "keystore", "p12", "pfx", "pem", "key")

private data class ExploredFile(
    val file: File,
    val relativePath: String,
    val ext: String,
    val sizeBytes: Long,
    val willPush: Boolean
)

private fun shouldPushFile(relPath: String, file: File): Boolean {
    val segments = relPath.split("/")
    return segments.none { it in IGNORED_SEGMENTS } &&
        file.name !in IGNORED_NAMES &&
        file.extension.lowercase() !in IGNORED_EXTS &&
        !file.name.startsWith(".env", true)
}

private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "%.2f MB".format(bytes / (1024f * 1024f))
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024f)
    else -> "$bytes B"
}

@Composable
fun ProjectFileExplorerScreen(vm: MainViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val ui by vm.ui.collectAsState()
    val project = ui.selectedProject
    val context = LocalContext.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }
    var editingFile by remember { mutableStateOf<ExploredFile?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }

    val rootDir = remember(project?.localPath) {
        project?.localPath?.let { path ->
            val raw = File(path)
            if (raw.isFile) raw.parentFile ?: raw else raw
        }
    }

    val scanResult = remember(rootDir, refreshTick) {
        if (rootDir == null || !rootDir.isDirectory) {
            Triple(emptyList<ExploredFile>(), 0, 0L)
        } else {
            val files = mutableListOf<ExploredFile>()
            var folders = 0
            var totalBytes = 0L
            rootDir.walkTopDown().forEach { f ->
                if (f != rootDir) {
                    if (f.isDirectory) {
                        folders++
                    } else if (f.isFile) {
                        val rel = f.relativeTo(rootDir).invariantSeparatorsPath
                        val len = f.length()
                        totalBytes += len
                        files += ExploredFile(
                            file = f,
                            relativePath = rel,
                            ext = f.extension.lowercase(),
                            sizeBytes = len,
                            willPush = shouldPushFile(rel, f)
                        )
                    }
                }
            }
            Triple(files.sortedBy { it.relativePath.lowercase() }, folders, totalBytes)
        }
    }

    val allFiles = scanResult.first
    val folderCount = scanResult.second
    val totalBytes = scanResult.third

    val filters = remember(allFiles) {
        val counts = mutableListOf<Pair<String, Int>>()
        counts += "All" to allFiles.size
        counts += "Will Push" to allFiles.count { it.willPush }
        val ignoredCount = allFiles.count { !it.willPush }
        if (ignoredCount > 0) counts += "Ignored" to ignoredCount
        val ktCount = allFiles.count { it.ext == "kt" || it.ext == "java" }
        if (ktCount > 0) counts += ".kt/.java" to ktCount
        val xmlCount = allFiles.count { it.ext == "xml" }
        if (xmlCount > 0) counts += ".xml" to xmlCount
        val ktsCount = allFiles.count { it.ext == "kts" || it.ext == "gradle" }
        if (ktsCount > 0) counts += "Gradle" to ktsCount
        val webCount = allFiles.count { it.ext in setOf("html", "htm", "css", "js") }
        if (webCount > 0) counts += "Web" to webCount
        val imgCount = allFiles.count { it.ext in IMAGE_EXTENSIONS }
        if (imgCount > 0) counts += "Images" to imgCount
        counts
    }

    val filteredFiles = remember(allFiles, selectedFilter, searchQuery) {
        allFiles.filter { item ->
            val matchesFilter = when (selectedFilter) {
                "All" -> true
                "Will Push" -> item.willPush
                "Ignored" -> !item.willPush
                ".kt/.java" -> item.ext == "kt" || item.ext == "java"
                ".xml" -> item.ext == "xml"
                "Gradle" -> item.ext == "kts" || item.ext == "gradle"
                "Web" -> item.ext in setOf("html", "htm", "css", "js")
                "Images" -> item.ext in IMAGE_EXTENSIONS
                else -> true
            }
            val q = searchQuery.trim()
            val matchesQuery = q.isBlank() || item.relativePath.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    val projectTypeLabel = when {
        project == null -> "No Project"
        project.isGradleProject -> "Android Gradle"
        project.isHtmlProject -> "HTML Web"
        else -> "Partial"
    }
    val projectTypeColor = when {
        project?.isGradleProject == true -> EmeraldGreen
        project?.isHtmlProject == true -> CyanBlue
        else -> AmberWarning
    }

    NeonWaveBackdrop {
        Column(modifier = Modifier.fillMaxSize()) {
            SmftaTopBar(
                title = "File Explorer",
                subtitle = project?.name ?: "Select a project first",
                onBack = onBack
            ) {
                IconButton(onClick = { refreshTick++ }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = CyanBlue)
                }
            }

            if (project == null || rootDir == null || !rootDir.isDirectory) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    NeonSpectrumCard(startColor = AmberWarning, endColor = NeonOrange, modifier = Modifier.fillMaxWidth()) {
                        Text("No local project directory selected.", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text("Import a ZIP, HTML, or Website-to-APK project first to inspect and edit its files.", fontSize = 12.sp, color = TextSecondary)
                        Spacer(Modifier.height(10.dp))
                        GradientButton("Import Project", onClick = { onNavigate("import_project") }, modifier = Modifier.fillMaxWidth())
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Summary Header
                    item {
                        NeonSpectrumCard(startColor = projectTypeColor, endColor = ElectricPurple, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(project.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(project.packageName, fontSize = 11.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                StatusBadge(projectTypeLabel, projectTypeColor)
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                MiniFileStat("Files", allFiles.size.toString(), NeonOrangeGlow)
                                MiniFileStat("Folders", folderCount.toString(), CyanBlue)
                                MiniFileStat("Size", formatFileSize(totalBytes), EmeraldGreen)
                                MiniFileStat("Will Push", allFiles.count { it.willPush }.toString(), ElectricPurple)
                            }
                        }
                    }

                    // Search Bar
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search file name or path…", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CyanBlue) },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Clear, contentDescription = "Clear", tint = TextSecondary)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Extension Filter Chips
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(filters) { (label, count) ->
                                FilterChip(
                                    selected = selectedFilter == label,
                                    onClick = { selectedFilter = label },
                                    label = { Text("$label ($count)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                                )
                            }
                        }
                    }

                    if (filteredFiles.isEmpty()) {
                        item {
                            GlassCard(accentColor = BorderSubtle, modifier = Modifier.fillMaxWidth()) {
                                Text("No files match the current filter/search.", color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                    }

                    items(filteredFiles, key = { it.relativePath }) { item ->
                        val isEditable = item.ext in TEXT_EXTENSIONS && item.sizeBytes <= 512 * 1024
                        val fileIcon = when {
                            item.ext in IMAGE_EXTENSIONS -> Icons.Default.Image
                            item.ext == "kt" || item.ext == "java" -> Icons.Default.Code
                            item.ext == "xml" -> Icons.Default.Description
                            item.ext == "kts" || item.ext == "gradle" -> Icons.Default.Build
                            item.ext in setOf("html", "htm", "css", "js") -> Icons.Default.Language
                            else -> Icons.AutoMirrored.Filled.InsertDriveFile
                        }
                        val iconTint = when {
                            !item.willPush -> TextMuted
                            item.ext == "kt" || item.ext == "java" -> ElectricPurple
                            item.ext == "xml" -> NeonOrangeGlow
                            item.ext == "kts" || item.ext == "gradle" -> EmeraldGreen
                            item.ext in IMAGE_EXTENSIONS -> CyanBlue
                            else -> TextPrimary
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(CardDark.copy(alpha = 0.9f))
                                .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                                .clickable(enabled = isEditable) { editingFile = item }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(fileIcon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.file.name,
                                    color = if (item.willPush) TextPrimary else TextSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    item.relativePath,
                                    color = TextMuted,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(formatFileSize(item.sizeBytes), fontSize = 10.sp, color = TextSecondary)
                                Spacer(Modifier.height(2.dp))
                                StatusBadge(
                                    if (item.willPush) "Will Push" else "Ignored",
                                    if (item.willPush) EmeraldGreen else AmberWarning
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingFile?.let { explored ->
        CodeViewerEditorDialog(
            exploredFile = explored,
            context = context,
            onDismiss = { editingFile = null },
            onSaved = {
                refreshTick++
                editingFile = null
            }
        )
    }
}

@Composable
private fun MiniFileStat(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = color, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        Text(label, color = TextSecondary, fontSize = 10.sp)
    }
}

@Composable
private fun CodeViewerEditorDialog(
    exploredFile: ExploredFile,
    context: Context,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    var content by remember(exploredFile.file.absolutePath) {
        mutableStateOf(runCatching { exploredFile.file.readText(Charsets.UTF_8) }.getOrDefault("// Unable to read file"))
    }
    var isEditing by remember { mutableStateOf(false) }
    var saveMessage by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(12.dp),
            shape = RoundedCornerShape(18.dp),
            color = GraphiteBlack,
            border = androidx.compose.foundation.BorderStroke(1.dp, CyanBlue.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(exploredFile.file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(exploredFile.relativePath, fontSize = 10.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText(exploredFile.file.name, content))
                        saveMessage = "Copied to clipboard"
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = CyanBlue)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = TextPrimary)
                    }
                }
                if (saveMessage.isNotBlank()) {
                    Text(saveMessage, color = EmeraldGreen, fontSize = 11.sp)
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CardDark)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                        .padding(10.dp)
                ) {
                    if (isEditing) {
                        OutlinedTextField(
                            value = content,
                            onValueChange = { content = it },
                            textStyle = LocalTextStyle.current.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = TextPrimary
                            ),
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        val lines = remember(content) { content.lines() }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                        ) {
                            lines.forEachIndexed { idx, line ->
                                Row {
                                    Text(
                                        "${(idx + 1).toString().padStart(4)}  ",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = TextMuted
                                    )
                                    Text(
                                        line,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { isEditing = !isEditing },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(if (isEditing) Icons.Default.Visibility else Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isEditing) "Preview" else "Edit", color = CyanBlue)
                    }
                    GradientButton(
                        text = "Save File",
                        icon = Icons.Default.Save,
                        enabled = isEditing,
                        accentStart = EmeraldGreen,
                        accentEnd = CyanBlue,
                        onClick = {
                            runCatching { exploredFile.file.writeText(content, Charsets.UTF_8) }
                                .onSuccess { onSaved() }
                                .onFailure { e -> saveMessage = "Save failed: ${e.message}" }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
