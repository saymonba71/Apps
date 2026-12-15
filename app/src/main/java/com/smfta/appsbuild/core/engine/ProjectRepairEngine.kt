package com.smfta.appsbuild.core.engine

import android.content.Context
import java.io.File
import java.util.UUID

data class ProjectRepairReport(
    val projectRoot: File,
    val checkedItems: List<String>,
    val repairedFiles: List<String>,
    val isReadyForBuild: Boolean,
    val summary: String
)

/**
 * Safely inspects and repairs missing Gradle configuration files in imported ZIP projects
 * without overwriting existing user Kotlin/Java source files. Also bundles offline HTML
 * files/folders into a self-contained WebView Android project.
 */
class ProjectRepairEngine(private val context: Context) {

    fun inspectAndRepair(projectRoot: File, appName: String, packageName: String): Result<ProjectRepairReport> = runCatching {
        val root = if (File(projectRoot, "android").isDirectory &&
            !File(projectRoot, "settings.gradle.kts").exists() &&
            !File(projectRoot, "settings.gradle").exists()
        ) {
            File(projectRoot, "android")
        } else {
            projectRoot
        }
        require(root.isDirectory) { "Project directory does not exist." }

        val safePkg = sanitizePackageName(packageName)
        val safeName = appName.trim().ifBlank { "SMFTA App" }
        val checked = mutableListOf<String>()
        val repaired = mutableListOf<String>()

        // 1. settings.gradle(.kts)
        val hasSettings = File(root, "settings.gradle.kts").isFile || File(root, "settings.gradle").isFile
        if (!hasSettings) {
            val safeRootName = safeName.replace(Regex("[^A-Za-z0-9_-]"), "").ifBlank { "SmftaApp" }
            File(root, "settings.gradle.kts").writeText(
                """
                pluginManagement {
                    repositories {
                        google()
                        mavenCentral()
                        gradlePluginPortal()
                    }
                }
                dependencyResolutionManagement {
                    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                    repositories {
                        google()
                        mavenCentral()
                    }
                }
                rootProject.name = "$safeRootName"
                include(":app")
                """.trimIndent()
            )
            repaired += "settings.gradle.kts"
        } else {
            checked += "settings.gradle(.kts) OK"
        }

        // 2. gradle.properties
        val gradleProps = File(root, "gradle.properties")
        if (!gradleProps.isFile) {
            gradleProps.writeText(
                """
                org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
                android.useAndroidX=true
                android.nonTransitiveRClass=true
                kotlin.code.style=official
                """.trimIndent()
            )
            repaired += "gradle.properties"
        } else {
            val text = gradleProps.readText()
            if (!text.contains("android.useAndroidX=")) {
                gradleProps.appendText("\nandroid.useAndroidX=true\n")
                repaired += "gradle.properties (added useAndroidX)"
            } else {
                checked += "gradle.properties OK"
            }
        }

        // 3. Root build.gradle(.kts)
        val hasRootGradle = File(root, "build.gradle.kts").isFile || File(root, "build.gradle").isFile
        if (!hasRootGradle) {
            File(root, "build.gradle.kts").writeText(
                """
                plugins {
                    id("com.android.application") version "8.7.2" apply false
                    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
                }
                """.trimIndent()
            )
            repaired += "build.gradle.kts"
        } else {
            checked += "Root build.gradle(.kts) OK"
        }

        // 4. app/build.gradle(.kts) check (only create if missing — never overwrite existing)
        val appDir = File(root, "app").apply { mkdirs() }
        val hasAppGradle = File(appDir, "build.gradle.kts").isFile || File(appDir, "build.gradle").isFile
        if (!hasAppGradle) {
            File(appDir, "build.gradle.kts").writeText(
                """
                plugins {
                    id("com.android.application")
                    id("org.jetbrains.kotlin.android")
                }

                android {
                    namespace = "$safePkg"
                    compileSdk = 35

                    defaultConfig {
                        applicationId = "$safePkg"
                        minSdk = 24
                        targetSdk = 35
                        versionCode = 1
                        versionName = "1.0.0"
                    }

                    compileOptions {
                        sourceCompatibility = JavaVersion.VERSION_17
                        targetCompatibility = JavaVersion.VERSION_17
                    }
                    kotlinOptions {
                        jvmTarget = "17"
                    }
                }

                dependencies {
                    implementation("androidx.core:core-ktx:1.15.0")
                    implementation("androidx.appcompat:appcompat:1.7.0")
                }
                """.trimIndent()
            )
            repaired += "app/build.gradle.kts"
        } else {
            checked += "app/build.gradle(.kts) OK"
        }

        // 5. AndroidManifest.xml
        val manifestFile = File(appDir, "src/main/AndroidManifest.xml")
        if (!manifestFile.isFile) {
            manifestFile.parentFile?.mkdirs()
            manifestFile.writeText(
                """
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <uses-permission android:name="android.permission.INTERNET" />
                    <application
                        android:allowBackup="true"
                        android:label="@string/app_name"
                        android:supportsRtl="true"
                        android:theme="@style/Theme.AppCompat.DayNight.NoActionBar">
                        <activity
                            android:name=".MainActivity"
                            android:exported="true">
                            <intent-filter>
                                <action android:name="android.intent.action.MAIN" />
                                <category android:name="android.intent.category.LAUNCHER" />
                            </intent-filter>
                        </activity>
                    </application>
                </manifest>
                """.trimIndent()
            )
            repaired += "app/src/main/AndroidManifest.xml"
        } else {
            checked += "AndroidManifest.xml OK"
        }

        // 6. strings.xml fallback
        val stringsFile = File(appDir, "src/main/res/values/strings.xml")
        if (!stringsFile.isFile) {
            stringsFile.parentFile?.mkdirs()
            val escaped = safeName.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;")
            stringsFile.writeText(
                """
                <resources>
                    <string name="app_name">$escaped</string>
                </resources>
                """.trimIndent()
            )
            repaired += "app/src/main/res/values/strings.xml"
        } else {
            checked += "strings.xml OK"
        }

        val ready = (File(root, "settings.gradle.kts").isFile || File(root, "settings.gradle").isFile) &&
            (File(appDir, "build.gradle.kts").isFile || File(appDir, "build.gradle").isFile) &&
            manifestFile.isFile

        val summary = if (repaired.isEmpty()) {
            "Project passed all checks. Ready to build APK."
        } else {
            "Repaired ${repaired.size} missing file(s): ${repaired.joinToString(", ")}."
        }

        ProjectRepairReport(
            projectRoot = root,
            checkedItems = checked,
            repairedFiles = repaired,
            isReadyForBuild = ready,
            summary = summary
        )
    }

    /**
     * Converts a local HTML file or folder of web assets into a completely offline
     * Android Gradle WebView project loading from file:///android_asset/www/index.html.
     */
    fun createOfflineHtmlAndroidProject(
        source: File,
        appName: String,
        packageName: String
    ): Result<File> = runCatching {
        require(source.exists()) { "Selected HTML source does not exist." }
        val safePkg = sanitizePackageName(packageName)
        val safeName = appName.trim().ifBlank { "Offline Web App" }
        val safeRootName = safeName.replace(Regex("[^A-Za-z0-9_-]"), "").ifBlank { "OfflineWebApp" }
        val id = "html_${UUID.randomUUID().toString().take(8)}"
        val root = File(context.filesDir, "generated-projects/$id/android").apply { mkdirs() }
        val pkgPath = safePkg.replace('.', '/')

        // Copy web assets into app/src/main/assets/www/
        val wwwDir = File(root, "app/src/main/assets/www").apply { mkdirs() }
        if (source.isFile) {
            source.copyTo(File(wwwDir, "index.html"), overwrite = true)
        } else {
            source.walkTopDown()
                .filter { it.isFile && !it.name.startsWith(".") }
                .forEach { file ->
                    val rel = file.relativeTo(source).invariantSeparatorsPath
                    val target = File(wwwDir, rel)
                    target.parentFile?.mkdirs()
                    file.copyTo(target, overwrite = true)
                }
            if (!File(wwwDir, "index.html").isFile) {
                val firstHtml = wwwDir.walkTopDown().firstOrNull { it.isFile && it.extension.lowercase() in setOf("html", "htm") }
                    ?: error("No .html file found in the selected folder.")
                firstHtml.copyTo(File(wwwDir, "index.html"), overwrite = true)
            }
        }

        File(root, "settings.gradle.kts").writeText(
            """
            pluginManagement {
                repositories {
                    google()
                    mavenCentral()
                    gradlePluginPortal()
                }
            }
            dependencyResolutionManagement {
                repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                repositories {
                    google()
                    mavenCentral()
                }
            }
            rootProject.name = "$safeRootName"
            include(":app")
            """.trimIndent()
        )
        File(root, "build.gradle.kts").writeText(
            """
            plugins {
                id("com.android.application") version "8.7.2" apply false
                id("org.jetbrains.kotlin.android") version "2.0.21" apply false
            }
            """.trimIndent()
        )
        File(root, "gradle.properties").writeText(
            """
            org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
            android.useAndroidX=true
            kotlin.code.style=official
            """.trimIndent()
        )

        val appDir = File(root, "app").apply { mkdirs() }
        File(appDir, "build.gradle.kts").writeText(
            """
            plugins {
                id("com.android.application")
                id("org.jetbrains.kotlin.android")
            }

            android {
                namespace = "$safePkg"
                compileSdk = 35

                defaultConfig {
                    applicationId = "$safePkg"
                    minSdk = 24
                    targetSdk = 35
                    versionCode = 1
                    versionName = "1.0.0"
                }

                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
                kotlinOptions {
                    jvmTarget = "17"
                }
            }

            dependencies {
                implementation("androidx.core:core-ktx:1.15.0")
                implementation("androidx.appcompat:appcompat:1.7.0")
            }
            """.trimIndent()
        )

        val valuesDir = File(appDir, "src/main/res/values").apply { mkdirs() }
        val escapedName = safeName.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;")
        File(valuesDir, "strings.xml").writeText(
            """
            <resources>
                <string name="app_name">$escapedName</string>
            </resources>
            """.trimIndent()
        )

        val resDir = File(appDir, "src/main/res").apply { mkdirs() }
        File(valuesDir, "themes.xml").writeText(
            """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <style name="Theme.SmftaWebApp" parent="Theme.AppCompat.DayNight.NoActionBar">
                    <item name="android:windowBackground">#0B0D12</item>
                    <item name="android:colorBackground">#0B0D12</item>
                </style>
            </resources>
            """.trimIndent()
        )
        AppIconGenerator.generateIcons(
            context = context,
            resDir = resDir,
            appName = safeName,
            websiteUrl = null,
            customIconUri = null
        )

        val manifestDir = File(appDir, "src/main").apply { mkdirs() }
        File(manifestDir, "AndroidManifest.xml").writeText(
            """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <application
                    android:allowBackup="true"
                    android:hardwareAccelerated="true"
                    android:icon="@mipmap/ic_launcher"
                    android:roundIcon="@mipmap/ic_launcher_round"
                    android:label="@string/app_name"
                    android:supportsRtl="true"
                    android:theme="@style/Theme.SmftaWebApp">
                    <activity
                        android:name=".MainActivity"
                        android:exported="true"
                        android:windowSoftInputMode="adjustResize"
                        android:configChanges="orientation|screenSize|keyboardHidden|smallestScreenSize|screenLayout">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
            """.trimIndent()
        )

        val srcDir = File(appDir, "src/main/java/$pkgPath").apply { mkdirs() }
        File(srcDir, "MainActivity.kt").writeText(
            """
            package $safePkg

            import android.annotation.SuppressLint
            import android.graphics.Color
            import android.os.Build
            import android.os.Bundle
            import android.view.Gravity
            import android.view.ViewGroup
            import android.webkit.RenderProcessGoneDetail
            import android.webkit.WebChromeClient
            import android.webkit.WebView
            import android.webkit.WebViewClient
            import android.widget.Button
            import android.widget.FrameLayout
            import android.widget.LinearLayout
            import android.widget.TextView
            import androidx.activity.OnBackPressedCallback
            import androidx.appcompat.app.AppCompatActivity
            import androidx.core.view.ViewCompat
            import androidx.core.view.WindowInsetsCompat

            class MainActivity : AppCompatActivity() {
                private var webView: WebView? = null
                private lateinit var container: FrameLayout

                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    container = FrameLayout(this).apply {
                        setBackgroundColor(Color.parseColor("#0B0D12"))
                    }
                    ViewCompat.setOnApplyWindowInsetsListener(container) { view, insets ->
                        val bars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars() or
                                WindowInsetsCompat.Type.displayCutout() or
                                WindowInsetsCompat.Type.ime()
                        )
                        view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                        insets
                    }
                    setContentView(container)

                    onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
                        override fun handleOnBackPressed() {
                            val current = webView
                            if (current != null && current.canGoBack()) current.goBack() else finish()
                        }
                    })

                    initWebView()
                }

                @SuppressLint("SetJavaScriptEnabled")
                private fun initWebView() {
                    container.removeAllViews()
                    destroyWebView()

                    val view = try {
                        WebView(this)
                    } catch (t: Throwable) {
                        showFallbackError("WebView could not start on this device. Please update Android System WebView from Google Play.")
                        return
                    }

                    try {
                        view.setBackgroundColor(Color.parseColor("#0B0D12"))
                        view.settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            allowFileAccess = true
                            allowContentAccess = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                        }
                        view.webChromeClient = WebChromeClient()
                        view.webViewClient = object : WebViewClient() {
                            override fun onRenderProcessGone(v: WebView, detail: RenderProcessGoneDetail): Boolean {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    container.post {
                                        if (!isFinishing && !isDestroyed) initWebView()
                                    }
                                    return true
                                }
                                return false
                            }
                        }
                        webView = view
                        container.addView(
                            view,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        )
                        view.loadUrl("file:///android_asset/www/index.html")
                    } catch (t: Throwable) {
                        destroyWebView()
                        showFallbackError("Unable to load app content. Please tap Retry.")
                    }
                }

                private fun showFallbackError(message: String) {
                    container.removeAllViews()
                    val box = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setPadding(64, 64, 64, 64)
                    }
                    val title = TextView(this).apply {
                        text = "Unable to Open App"
                        textSize = 20f
                        setTextColor(Color.WHITE)
                        gravity = Gravity.CENTER
                    }
                    val desc = TextView(this).apply {
                        text = message
                        textSize = 14f
                        setTextColor(Color.parseColor("#9CA3AF"))
                        gravity = Gravity.CENTER
                        setPadding(0, 24, 0, 40)
                    }
                    val retry = Button(this).apply {
                        text = "Retry"
                        setTextColor(Color.WHITE)
                        setBackgroundColor(Color.parseColor("#FF7A00"))
                        setOnClickListener { initWebView() }
                    }
                    box.addView(title)
                    box.addView(desc)
                    box.addView(retry)
                    container.addView(
                        box,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        )
                    )
                }

                private fun destroyWebView() {
                    val current = webView ?: return
                    webView = null
                    runCatching {
                        current.stopLoading()
                        (current.parent as? ViewGroup)?.removeView(current)
                        current.destroy()
                    }
                }

                override fun onResume() {
                    super.onResume()
                    runCatching { webView?.onResume() }
                }

                override fun onPause() {
                    runCatching { webView?.onPause() }
                    super.onPause()
                }

                override fun onDestroy() {
                    destroyWebView()
                    super.onDestroy()
                }
            }
            """.trimIndent()
        )

        root
    }

    private fun sanitizePackageName(raw: String): String {
        val trimmed = raw.trim().lowercase()
        val regex = Regex("^[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+$")
        if (regex.matches(trimmed)) return trimmed
        val slug = trimmed.replace(Regex("[^a-z0-9]"), "")
            .let { if (it.isBlank() || it.first().isDigit()) "app$it" else it }
        return "com.smfta.$slug"
    }
}
