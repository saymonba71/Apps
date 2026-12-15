package com.smfta.appsbuild.core.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream

data class ImportResult(
    val id: String,
    val name: String,
    val sourceType: String,
    val packageName: String,
    val localPath: String,
    val isGradleProject: Boolean,
    val isHtmlProject: Boolean,
    val sizeBytes: Long,
    val summary: String,
    val fileCount: Int = 0,
    val folderCount: Int = 0,
    val extractedSizeBytes: Long = 0L
)

class ProjectImportEngine(private val context: Context) {

    companion object {
        private const val MAX_FILE_BYTES = 50L * 1024L * 1024L
    }

    fun getFileName(uri: Uri): String {
        var name = "imported_file"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                name = cursor.getString(idx) ?: name
            }
        }
        return name
    }

    fun extractProjectArchive(archiveFile: File, projectId: String): File {
        require(archiveFile.isFile && archiveFile.length() in 1..MAX_FILE_BYTES) {
            "Generated project archive is missing, empty, or exceeds 50 MB."
        }
        val root = File(context.filesDir, "projects/$projectId/generated").apply { mkdirs() }
        val canonicalPrefix = root.canonicalPath + File.separator
        var entryCount = 0
        var expandedBytes = 0L
        ZipInputStream(archiveFile.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryCount += 1
                require(entryCount <= 2000) { "Generated ZIP contains too many entries." }
                val normalized = entry.name.replace('\\', '/')
                val pathForCheck = normalized.trimEnd('/')
                require(pathForCheck.isNotBlank() && !normalized.startsWith("/") &&
                    pathForCheck.split('/').none { it == ".." || it.isBlank() }) {
                    "Generated ZIP contains an unsafe path."
                }
                val outputFile = File(root, normalized)
                require(outputFile.canonicalPath.startsWith(canonicalPrefix)) { "Generated ZIP path escaped the project directory." }
                if (entry.isDirectory) {
                    outputFile.mkdirs()
                } else {
                    outputFile.parentFile?.mkdirs()
                    FileOutputStream(outputFile).use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = zis.read(buffer)
                            if (count <= 0) break
                            expandedBytes += count
                            require(expandedBytes <= 100L * 1024L * 1024L) { "Generated ZIP expands beyond 100 MB." }
                            output.write(buffer, 0, count)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        require(entryCount > 0) {
            "Generated archive is empty."
        }
        return resolveProjectRoot(root)
    }

    private fun resolveProjectRoot(extractedDir: File): File {
        fun looksLikeRoot(dir: File): Boolean =
            File(dir, "settings.gradle.kts").isFile ||
                File(dir, "settings.gradle").isFile ||
                File(dir, "build.gradle.kts").isFile ||
                File(dir, "build.gradle").isFile ||
                File(dir, "index.html").isFile

        if (looksLikeRoot(extractedDir)) return extractedDir
        val children = extractedDir.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith("__MACOSX") && !it.name.startsWith(".") }
            .orEmpty()
        for (child in children) {
            if (looksLikeRoot(child) || File(child, "android").isDirectory) return child
        }
        // Check one level deeper (e.g., export/MyAndroidProject/settings.gradle.kts)
        for (child in children) {
            val grandChildren = child.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith("__MACOSX") && !it.name.startsWith(".") }
                .orEmpty()
            for (grandChild in grandChildren) {
                if (looksLikeRoot(grandChild) || File(grandChild, "android").isDirectory) return grandChild
            }
        }
        return extractedDir
    }

    fun importFromUri(uri: Uri, expectedType: String? = null): Result<ImportResult> {
        return runCatching {
            val fileName = getFileName(uri)
            val safeFileName = fileName.substringAfterLast('/').substringAfterLast('\\')
                .replace(Regex("[^A-Za-z0-9._ -]"), "_")
                .ifBlank { "imported_file" }
            val ext = safeFileName.substringAfterLast('.', "").lowercase()
            val allowed = setOf("zip", "html", "htm", "apk", "aab")
            require(ext in allowed) { "Unsupported file type '.$ext'. Allowed: ${allowed.joinToString()}" }
            if (expectedType != null) {
                val matches = when (expectedType) {
                    "html" -> ext == "html" || ext == "htm" || ext == "zip"
                    else -> ext == expectedType
                }
                require(matches) { "Expected a .$expectedType file, but selected '$fileName'." }
            }

            val id = "prj_${UUID.randomUUID().toString().take(8)}"
            val projectsRoot = File(context.filesDir, "projects/$id").apply { mkdirs() }
            val destFile = File(projectsRoot, safeFileName)

            var totalBytes = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        totalBytes += read
                        require(totalBytes <= MAX_FILE_BYTES) {
                            "File exceeds 50 MB import limit."
                        }
                        output.write(buf, 0, read)
                    }
                }
            } ?: error("Unable to open selected file.")

            require(totalBytes > 0L) { "Selected file is empty." }

            if (ext in setOf("zip", "apk", "aab")) {
                val header = destFile.inputStream().use { s ->
                    ByteArray(2).also { s.read(it) }
                }
                require(header.size == 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()) {
                    "Invalid archive: missing ZIP/APK/AAB PK header."
                }
            }

            var isGradle = false
            var hasSettingsGradle = false
            var hasManifest = false
            var hasGradlew = false
            var isHtml = ext == "html" || ext == "htm"
            val safeSlug = fileName.substringBeforeLast('.').lowercase()
                .replace(Regex("[^a-z0-9]"), "")
                .let { if (it.isBlank() || it.first().isDigit()) "app$it" else it }
            var detectedPackage = "com.smfta.$safeSlug"
            var summary = ""

            var resolvedLocalPath = destFile.absolutePath
            if (ext == "zip") {
                val extractedDir = File(projectsRoot, "extracted").apply { mkdirs() }
                val canonicalRoot = extractedDir.canonicalPath
                val canonicalPrefix = canonicalRoot + File.separator
                var entryCount = 0
                var expandedBytes = 0L
                val gradlePkgRegex = Regex("""(?:namespace|applicationId)\s*=\s*["']([a-zA-Z0-9_.]+)["']""")
                ZipInputStream(destFile.inputStream()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        entryCount += 1
                        require(entryCount <= 2000) { "ZIP contains too many entries (maximum 2000)." }
                        val normalizedName = entry.name.replace('\\', '/')
                        val pathForCheck = normalizedName.trimEnd('/')
                        require(pathForCheck.isNotBlank() && !normalizedName.startsWith("/") &&
                            pathForCheck.split('/').none { it == ".." || it.isBlank() }) {
                            "Blocked unsafe ZIP path traversal entry: ${entry.name}"
                        }
                        val out = File(extractedDir, normalizedName)
                        val canonicalOut = out.canonicalPath
                        require(canonicalOut.startsWith(canonicalPrefix)) {
                            "Blocked unsafe ZIP path traversal entry: ${entry.name}"
                        }
                        if (entry.isDirectory) {
                            out.mkdirs()
                        } else {
                            out.parentFile?.mkdirs()
                            FileOutputStream(out).use { fos ->
                                val buffer = ByteArray(8192)
                                while (true) {
                                    val count = zis.read(buffer)
                                    if (count <= 0) break
                                    expandedBytes += count
                                    require(expandedBytes <= 100L * 1024L * 1024L) {
                                        "ZIP expands beyond the allowed 100 MB extraction limit."
                                    }
                                    fos.write(buffer, 0, count)
                                }
                            }
                            val lower = normalizedName.lowercase()
                            val fileBase = lower.substringAfterLast('/')
                            if (fileBase == "build.gradle" || fileBase == "build.gradle.kts") {
                                isGradle = true
                                runCatching {
                                    val text = out.readText()
                                    gradlePkgRegex.find(text)?.groupValues?.getOrNull(1)?.let { pkg ->
                                        if (pkg.isNotBlank()) detectedPackage = pkg
                                    }
                                }
                            }
                            if (fileBase == "settings.gradle" || fileBase == "settings.gradle.kts") {
                                hasSettingsGradle = true
                            }
                            if (fileBase == "androidmanifest.xml") {
                                hasManifest = true
                            }
                            if (fileBase == "gradlew") {
                                hasGradlew = true
                            }
                            if (fileBase == "index.html" || lower.endsWith(".html")) {
                                isHtml = true
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                resolvedLocalPath = resolveProjectRoot(extractedDir).absolutePath
                summary = when {
                    isGradle && hasManifest && hasSettingsGradle ->
                        "Valid Android Gradle project detected ($detectedPackage)" + if (hasGradlew) " • gradlew present" else " • gradlew missing (will bootstrap in CI)"
                    isGradle -> {
                        val missing = buildList {
                            if (!hasSettingsGradle) add("settings.gradle(.kts)")
                            if (!hasManifest) add("AndroidManifest.xml")
                        }
                        "Partial Gradle project detected. Missing: ${missing.joinToString(", ")}."
                    }
                    isHtml -> "Detected HTML web project (use Website/HTML to APK wrapper to build)."
                    else -> "No Android project found in ZIP. Missing build.gradle(.kts), settings.gradle(.kts), and AndroidManifest.xml."
                }
            } else if (ext == "apk" || ext == "aab") {
                summary = "Binary ${ext.uppercase()} package imported for inspection/tools. Note: APK/AAB files are compiled packages, not recoverable source projects."
                if (ext == "apk") {
                    val info = ApkInspectorEngine(context).inspectApk(destFile)
                    if (info.packageName.isNotBlank()) {
                        detectedPackage = info.packageName
                    }
                }
            } else {
                summary = "HTML file imported and ready for Live Preview."
            }

            val stats = if (ext == "zip") {
                val rootDir = File(resolvedLocalPath)
                var fCount = 0
                var dCount = 0
                var bCount = 0L
                if (rootDir.isDirectory) {
                    rootDir.walkTopDown().forEach { entry ->
                        if (entry != rootDir) {
                            if (entry.isDirectory) dCount++
                            else if (entry.isFile) {
                                fCount++
                                bCount += entry.length()
                            }
                        }
                    }
                }
                Triple(fCount, dCount, bCount)
            } else {
                Triple(1, 0, totalBytes)
            }

            ImportResult(
                id = id,
                name = safeFileName.substringBeforeLast('.'),
                sourceType = ext,
                packageName = detectedPackage,
                localPath = resolvedLocalPath,
                isGradleProject = isGradle,
                isHtmlProject = isHtml,
                sizeBytes = totalBytes,
                summary = if (ext == "zip") "$summary • ${stats.first} files, ${stats.second} folders" else summary,
                fileCount = stats.first,
                folderCount = stats.second,
                extractedSizeBytes = stats.third
            )
        }
    }
}
