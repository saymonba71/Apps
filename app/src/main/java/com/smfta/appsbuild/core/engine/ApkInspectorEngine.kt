package com.smfta.appsbuild.core.engine

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.graphics.drawable.toBitmap
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.zip.ZipFile
import java.util.jar.JarFile
import java.util.jar.JarEntry

data class ApkInspectionReport(
    val fileName: String,
    val fileSizeBytes: Long,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val appLabel: String,
    val minSdk: Int,
    val targetSdk: Int,
    val permissions: List<String>,
    val activities: List<String>,
    val services: List<String> = emptyList(),
    val certificateSubject: String,
    val sha256Fingerprint: String,
    val fileSha256: String = "",
    val isSigned: Boolean,
    val appIcon: Bitmap?,
    val entriesCount: Int,
    val isAab: Boolean = false,
    val isValidZip: Boolean = true,
    val integrityError: String? = null
)

class ApkInspectorEngine(private val context: Context) {

    @Suppress("DEPRECATION")
    fun inspectApk(file: File): ApkInspectionReport {
        if (!file.exists() || !file.isFile || file.length() == 0L) {
            return ApkInspectionReport(
                fileName = file.name,
                fileSizeBytes = 0L,
                packageName = "invalid",
                versionName = "0.0.0",
                versionCode = 0L,
                appLabel = file.nameWithoutExtension,
                minSdk = 0,
                targetSdk = 0,
                permissions = emptyList(),
                activities = emptyList(),
                services = emptyList(),
                certificateSubject = "None",
                sha256Fingerprint = "",
                fileSha256 = "",
                isSigned = false,
                appIcon = null,
                entriesCount = 0,
                isAab = file.extension.equals("aab", ignoreCase = true),
                isValidZip = false,
                integrityError = "File does not exist or is empty"
            )
        }
        if (file.extension.equals("aab", ignoreCase = true)) return inspectAab(file)
        val pm = context.packageManager
        val flags = PackageManager.GET_PERMISSIONS or
            PackageManager.GET_ACTIVITIES or
            PackageManager.GET_SERVICES or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }

        val pkgInfo = pm.getPackageArchiveInfo(file.absolutePath, flags)
        pkgInfo?.applicationInfo?.let { appInfo ->
            appInfo.sourceDir = file.absolutePath
            appInfo.publicSourceDir = file.absolutePath
        }

        val entriesCount = runCatching {
            ZipFile(file).use { it.size() }
        }.getOrDefault(0)

        if (pkgInfo == null) {
            return inspectAabOrFallback(file, entriesCount)
        }

        val appLabel = pkgInfo.applicationInfo?.loadLabel(pm)?.toString() ?: file.nameWithoutExtension
        val iconBitmap = runCatching {
            pkgInfo.applicationInfo?.loadIcon(pm)?.toBitmap(96, 96)
        }.getOrNull()

        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            pkgInfo.versionCode.toLong()
        }

        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.signingInfo?.apkContentsSigners
        } else {
            pkgInfo.signatures
        }

        var certSubject = "Unsigned / No X.509 Certificate"
        var sha256 = "N/A"
        var isSigned = false

        if (!signatures.isNullOrEmpty()) {
            isSigned = true
            runCatching {
                val certBytes = signatures[0].toByteArray()
                val cert = CertificateFactory.getInstance("X.509")
                    .generateCertificate(ByteArrayInputStream(certBytes)) as X509Certificate
                certSubject = cert.subjectX500Principal.name
                val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
                sha256 = digest.joinToString(":") { "%02X".format(it) }
            }
        }

        return ApkInspectionReport(
            fileName = file.name,
            fileSizeBytes = file.length(),
            packageName = pkgInfo.packageName ?: "unknown",
            versionName = pkgInfo.versionName ?: "N/A",
            versionCode = versionCode,
            appLabel = appLabel,
            minSdk = pkgInfo.applicationInfo?.minSdkVersion ?: 0,
            targetSdk = pkgInfo.applicationInfo?.targetSdkVersion ?: 0,
            permissions = pkgInfo.requestedPermissions?.toList() ?: emptyList(),
            activities = pkgInfo.activities?.mapNotNull { it.name } ?: emptyList(),
            certificateSubject = certSubject,
            sha256Fingerprint = sha256,
            isSigned = isSigned,
            appIcon = iconBitmap,
            entriesCount = entriesCount,
            isAab = false
        )
    }


    /** Verifies the JAR signature over the actual AAB payload and checks the Android App Bundle structure. */
    private fun inspectAab(file: File): ApkInspectionReport {
        val entryCount = runCatching { ZipFile(file).use { it.size() } }.getOrDefault(0)
        var payloadEntries = 0
        var signedEntries = 0
        var certificate: X509Certificate? = null
        var signatureMetadata = false
        var hasBundleConfig = false
        var hasBaseManifest = false
        val signatureError = runCatching {
            JarFile(file, true).use { jar ->
                val entries = jar.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    if (entry.name.startsWith("META-INF/", ignoreCase = true)) {
                        if (entry.name.endsWith(".SF", true) || entry.name.endsWith(".RSA", true) || entry.name.endsWith(".DSA", true) || entry.name.endsWith(".EC", true)) signatureMetadata = true
                        continue
                    }
                    payloadEntries++
                    if (entry.name == "BundleConfig.pb") hasBundleConfig = true
                    if (entry.name == "base/manifest/AndroidManifest.xml") hasBaseManifest = true
                    jar.getInputStream(entry).use { input ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) { val read = input.read(buffer); if (read < 0) break }
                    }
                    val certs = entry.certificates
                    if (!certs.isNullOrEmpty()) {
                        signedEntries++
                        if (certificate == null) certificate = certs.firstOrNull { it is X509Certificate } as? X509Certificate
                    }
                }
            }
        }
        val cert = certificate
        val valid = signatureError.isSuccess && payloadEntries > 0 && signedEntries == payloadEntries && signatureMetadata && hasBundleConfig && hasBaseManifest && cert != null
        val subject = cert?.subjectX500Principal?.name ?: "No verified X.509 signing certificate"
        val fingerprint = cert?.let { c -> MessageDigest.getInstance("SHA-256").digest(c.encoded).joinToString(":") { b -> "%02X".format(b) } } ?: "N/A"
        val reason = when {
            signatureError.isFailure -> "AAB signature verification failed: ${signatureError.exceptionOrNull()?.message ?: "invalid signature"}"
            !hasBundleConfig || !hasBaseManifest -> "AAB structure is incomplete: BundleConfig.pb or base/manifest/AndroidManifest.xml is missing."
            !signatureMetadata || signedEntries != payloadEntries -> "AAB is not fully signed: $signedEntries of $payloadEntries payload entries have valid signing certificates."
            else -> "AAB structure and JAR signature verified. Package/version metadata still requires bundletool for full decoding."
        }
        return ApkInspectionReport(
            fileName = file.name,
            fileSizeBytes = file.length(),
            packageName = "AAB package metadata requires bundletool",
            versionName = "N/A",
            versionCode = 0L,
            appLabel = file.nameWithoutExtension,
            minSdk = 0,
            targetSdk = 0,
            permissions = listOf("BundleConfig.pb", "base/manifest/AndroidManifest.xml"),
            activities = emptyList(),
            certificateSubject = "$subject • $reason",
            sha256Fingerprint = fingerprint,
            isSigned = valid,
            appIcon = null,
            entriesCount = entryCount,
            isAab = true
        )
    }

    private fun inspectAabOrFallback(file: File, entriesCount: Int): ApkInspectionReport {
        val isAab = file.extension.equals("aab", ignoreCase = true)
        val modules = runCatching {
            ZipFile(file).use { zip ->
                zip.entries().asSequence()
                    .map { it.name }
                    .filter { it.endsWith("AndroidManifest.xml") || it.startsWith("BUNDLE-METADATA/") }
                    .take(20)
                    .toList()
            }
        }.getOrDefault(emptyList())

        return ApkInspectionReport(
            fileName = file.name,
            fileSizeBytes = file.length(),
            packageName = if (isAab) "Android App Bundle (.aab)" else "Unparsed Package",
            versionName = "N/A",
            versionCode = 0L,
            appLabel = file.nameWithoutExtension,
            minSdk = 0,
            targetSdk = 0,
            permissions = modules,
            activities = emptyList(),
            certificateSubject = if (isAab) "Bundle signing verified via jarsigner/Play App Signing" else "Unavailable",
            sha256Fingerprint = "N/A",
            isSigned = false,
            appIcon = null,
            entriesCount = entriesCount,
            isAab = isAab
        )
    }
}
