package com.smfta.appsbuild.core.engine

import android.content.Context
import android.graphics.*
import android.net.Uri
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs
import kotlin.math.min

/**
 * Generates mipmap-mdpi..xxxhdpi ic_launcher.png and ic_launcher_round.png assets
 * using a 3-tier strategy:
 *   1. User-selected custom icon image (if provided)
 *   2. Real website icon fetched over HTTPS (apple-touch-icon / favicon / Google s2)
 *   3. Crisp procedural 512x512 gradient icon with the first letter of appName
 */
object AppIconGenerator {

    private val DENSITIES = listOf(
        "mipmap-mdpi" to 48,
        "mipmap-hdpi" to 72,
        "mipmap-xhdpi" to 96,
        "mipmap-xxhdpi" to 144,
        "mipmap-xxxhdpi" to 192
    )

    private val PALETTES = listOf(
        intArrayOf(Color.parseColor("#FF7A00"), Color.parseColor("#7C3AED")),
        intArrayOf(Color.parseColor("#00D4FF"), Color.parseColor("#4F46E5")),
        intArrayOf(Color.parseColor("#10B981"), Color.parseColor("#0284C7")),
        intArrayOf(Color.parseColor("#EC4899"), Color.parseColor("#8B5CF6")),
        intArrayOf(Color.parseColor("#F59E0B"), Color.parseColor("#EF4444")),
        intArrayOf(Color.parseColor("#06B6D4"), Color.parseColor("#10B981")),
        intArrayOf(Color.parseColor("#6366F1"), Color.parseColor("#D946EF"))
    )

    data class IconResult(
        val source: String, // "custom", "website", "generated"
        val writtenFiles: List<String>
    )

    fun generateIcons(
        context: Context,
        resDir: File,
        appName: String,
        websiteUrl: String? = null,
        customIconUri: Uri? = null
    ): IconResult {
        var source = "generated"
        var bitmap: Bitmap? = null

        // Priority 1: User-selected custom icon image
        if (customIconUri != null) {
            bitmap = decodeUriBitmap(context, customIconUri)
            if (bitmap != null) source = "custom"
        }

        // Priority 2: Auto-fetch real website icon over HTTPS
        if (bitmap == null && !websiteUrl.isNullOrBlank() && websiteUrl.startsWith("https://", ignoreCase = true)) {
            bitmap = fetchWebsiteIcon(websiteUrl)
            if (bitmap != null) source = "website"
        }

        // Priority 3: Deterministic procedural gradient icon with first letter
        if (bitmap == null) {
            bitmap = createFallbackIcon(appName)
            source = "generated"
        }

        val square = centerCropSquare(bitmap, 512)
        val round = cropCircle(square)
        val written = mutableListOf<String>()

        for ((folder, size) in DENSITIES) {
            val dir = File(resDir, folder).apply { mkdirs() }
            val launcherFile = File(dir, "ic_launcher.png")
            val scaledSquare = Bitmap.createScaledBitmap(square, size, size, true)
            launcherFile.outputStream().use { scaledSquare.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (scaledSquare !== square) scaledSquare.recycle()
            written += "$folder/ic_launcher.png"

            val roundFile = File(dir, "ic_launcher_round.png")
            val scaledRound = Bitmap.createScaledBitmap(round, size, size, true)
            roundFile.outputStream().use { scaledRound.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (scaledRound !== round) scaledRound.recycle()
            written += "$folder/ic_launcher_round.png"
        }

        if (square !== bitmap) square.recycle()
        round.recycle()
        bitmap.recycle()

        return IconResult(source = source, writtenFiles = written)
    }

    private fun decodeUriBitmap(context: Context, uri: Uri): Bitmap? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val bmp = BitmapFactory.decodeStream(stream)
            bmp?.takeIf { it.width >= 32 && it.height >= 32 }
        }
    }.getOrNull()

    private fun fetchWebsiteIcon(websiteUrl: String): Bitmap? = runCatching {
        val parsed = URL(websiteUrl)
        val host = parsed.host ?: return null
        val origin = "${parsed.protocol}://$host"
        val candidates = mutableListOf<String>()

        // Try parsing <link rel="apple-touch-icon"> or <link rel="icon"> from page HTML
        runCatching {
            val html = downloadText(websiteUrl, maxBytes = 128 * 1024)
            if (!html.isNullOrBlank()) {
                val linkRegex = Regex(
                    """<link[^>]*rel\s*=\s*["']([^"']*icon[^"']*)["'][^>]*href\s*=\s*["']([^"']+)["']""",
                    RegexOption.IGNORE_CASE
                )
                val altRegex = Regex(
                    """<link[^>]*href\s*=\s*["']([^"']+)["'][^>]*rel\s*=\s*["']([^"']*icon[^"']*)["']""",
                    RegexOption.IGNORE_CASE
                )
                linkRegex.findAll(html).forEach { match ->
                    resolveIconUrl(origin, websiteUrl, match.groupValues[2])?.let { url ->
                        if (match.groupValues[1].contains("apple-touch", true)) candidates.add(0, url)
                        else candidates.add(url)
                    }
                }
                altRegex.findAll(html).forEach { match ->
                    resolveIconUrl(origin, websiteUrl, match.groupValues[1])?.let { url ->
                        if (match.groupValues[2].contains("apple-touch", true)) candidates.add(0, url)
                        else candidates.add(url)
                    }
                }
            }
        }

        // Direct fallback paths
        candidates += "$origin/apple-touch-icon.png"
        candidates += "https://www.google.com/s2/favicons?domain=$host&sz=256"

        for (candidate in candidates.distinct()) {
            if (!candidate.startsWith("https://", ignoreCase = true)) continue
            val bmp = downloadBitmap(candidate)
            if (bmp != null && bmp.width >= 32 && bmp.height >= 32) {
                return bmp
            }
        }
        null
    }.getOrNull()

    private fun resolveIconUrl(origin: String, baseUrl: String, rawHref: String): String? {
        val href = rawHref.trim()
        if (href.isBlank() || href.startsWith("data:", true)) return null
        return runCatching {
            val resolved = when {
                href.startsWith("https://", true) -> href
                href.startsWith("http://", true) -> href.replaceFirst("http://", "https://", true)
                href.startsWith("//") -> "https:$href"
                href.startsWith("/") -> "$origin$href"
                else -> URL(URL(baseUrl), href).toString()
            }
            if (resolved.startsWith("https://", true)) resolved else null
        }.getOrNull()
    }

    private fun downloadText(urlString: String, maxBytes: Int): String? = runCatching {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Android) SMFTA-Apps-Build")
        }
        try {
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.use { input ->
                val buf = ByteArray(maxBytes)
                var total = 0
                while (total < maxBytes) {
                    val read = input.read(buf, total, maxBytes - total)
                    if (read <= 0) break
                    total += read
                }
                String(buf, 0, total, Charsets.UTF_8)
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun downloadBitmap(urlString: String): Bitmap? = runCatching {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Android) SMFTA-Apps-Build")
        }
        try {
            if (conn.responseCode !in 200..299) return null
            val contentType = conn.contentType.orEmpty().lowercase()
            if (contentType.contains("svg") || contentType.contains("html")) return null
            conn.inputStream.use { input ->
                BitmapFactory.decodeStream(input)
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    fun createFallbackIcon(appName: String): Bitmap {
        val size = 512
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val palette = PALETTES[abs(appName.trim().lowercase().hashCode()) % PALETTES.size]

        val rect = RectF(24f, 24f, size - 24f, size - 24f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(),
                palette[0], palette[1], Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, 112f, 112f, bgPaint)

        // Subtle inner highlight border
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = Color.argb(70, 255, 255, 255)
        }
        canvas.drawRoundRect(RectF(30f, 30f, size - 30f, size - 30f), 106f, 106f, strokePaint)

        // First uppercase letter centered
        val letter = appName.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "A"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 260f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val fontMetrics = textPaint.fontMetrics
        val centerY = size / 2f - (fontMetrics.ascent + fontMetrics.descent) / 2f
        canvas.drawText(letter, size / 2f, centerY, textPaint)
        return bmp
    }

    private fun centerCropSquare(src: Bitmap, targetSize: Int): Bitmap {
        val edge = min(src.width, src.height)
        val x = (src.width - edge) / 2
        val y = (src.height - edge) / 2
        val cropped = Bitmap.createBitmap(src, x, y, edge, edge)
        val scaled = Bitmap.createScaledBitmap(cropped, targetSize, targetSize, true)
        if (cropped !== src && cropped !== scaled) cropped.recycle()
        return scaled
    }

    private fun cropCircle(src: Bitmap): Bitmap {
        val size = min(src.width, src.height)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = Rect(0, 0, size, size)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(src, rect, rect, paint)
        return out
    }
}
