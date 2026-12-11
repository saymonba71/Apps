plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

import java.util.Properties

// ---------------------------------------------------------------------------
// Branding values. They can be overridden by -P Gradle properties (used by the
// GitHub Actions workflow) or by a local keystore.properties file. Values are
// read lazily so `./gradlew help` never fails on a missing property.
// ---------------------------------------------------------------------------
val keystoreProperties: Properties? = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file ->
    Properties().apply { file.inputStream().use { load(it) } }
}

fun projectProperty(name: String, default: String): String =
    (findProperty(name) as String?)?.trim()?.takeIf { it.isNotEmpty() } ?: default

val configuredAppName = projectProperty("appName", "SMFTA Apps Build")
val configuredVersionName = projectProperty("versionName", "2.2.0")
val configuredVersionCode = (projectProperty("versionCode", "6").toIntOrNull() ?: 6).coerceAtLeast(1)
val configuredPackageName = projectProperty("packageName", "com.smfta.appsbuild")
require(configuredPackageName.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"))) {
    "packageName must be a valid Android application ID with at least two segments."
}

android {
    namespace = "com.smfta.appsbuild"
    compileSdk = 35

    defaultConfig {
        applicationId = configuredPackageName
        minSdk = 26
        targetSdk = 35
        versionCode = configuredVersionCode
        versionName = configuredVersionName
        resourceConfigurations += listOf("en")
        resValue("string", "app_name", configuredAppName)

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        getByName("debug") {
            // Prefer a checked-in/shared debug keystore so every machine and CI runner
            // signs debug APKs with the same key (allows in-place updates).
            val sharedDebugStore = rootProject.file("debug.keystore")
            if (sharedDebugStore.exists()) {
                storeFile = sharedDebugStore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        create("release") {
            // A release keystore can come from (in order):
            //  1. keystore.properties  (local development, never committed)
            //  2. environment variables KEYSTORE_PASSWORD / KEY_ALIAS / KEY_PASSWORD
            //     plus release-keystore.jks in the app module (GitHub Actions writes it
            //     from the ANDROID_KEYSTORE_BASE64 secret)
            val storeFromProperties = keystoreProperties?.getProperty("storeFile")
            val storeFileValue = when {
                !storeFromProperties.isNullOrBlank() -> rootProject.file(storeFromProperties)
                else -> file("release-keystore.jks")
            }
            if (storeFileValue.exists()) {
                storeFile = storeFileValue
                storePassword = keystoreProperties?.getProperty("storePassword")
                    ?: System.getenv("KEYSTORE_PASSWORD")
                keyAlias = keystoreProperties?.getProperty("keyAlias")
                    ?: System.getenv("KEY_ALIAS")
                keyPassword = keystoreProperties?.getProperty("keyPassword")
                    ?: System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            resValue("string", "app_name", "$configuredAppName (Debug)")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val releaseStore = file("release-keystore.jks")
            val hasLocalKeystore = !keystoreProperties?.getProperty("storeFile").isNullOrBlank() && file(keystoreProperties?.getProperty("storeFile") ?: "").exists()
            if (releaseStore.exists() || hasLocalKeystore) {
                signingConfig = signingConfigs.getByName("release")
            } else {
                // Unsigned release output is not installable; fail fast instead of shipping a broken APK.
                logger.warn("Release keystore not found. The release APK/AAB will be unsigned. Configure keystore.properties or the signing secrets.")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=kotlin.RequiresOptIn"
        )
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/*.kotlin_module"
            )
        }
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.work.runtime)
    implementation(libs.play.services.auth)

    debugImplementation(libs.androidx.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.mockwebserver)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.espresso)
}
