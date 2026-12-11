package com.smfta.appsbuild.core.validation

object BuildConfigValidator {
    private val packagePattern = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

    fun validate(appName: String, packageName: String, versionName: String, versionCode: String, buildType: String): String? {
        if (appName.isBlank()) return "App name is required."
        if (!packagePattern.matches(packageName.trim())) return "Package name must contain at least two valid Java/Kotlin identifiers separated by dots."
        if (versionName.isBlank() || versionName.any { it.isWhitespace() }) return "Version name is required and cannot contain whitespace."
        if (versionCode.toIntOrNull()?.let { it > 0 } != true) return "Version code must be a positive integer."
        if (buildType !in setOf("debug_apk", "release_apk", "release_aab")) return "Unsupported build type."
        return null
    }
}
