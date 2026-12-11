package com.smfta.appsbuild.core.config

/**
 * Single source of truth for feature availability and Coming Soon badges.
 * An incomplete feature must never be shown as Active or Connected.
 */
object FeatureFlags {
    const val GITLAB_INTEGRATION_ENABLED = false
    const val TELEGRAM_NOTIFICATIONS_ENABLED = false
    const val ADVANCED_AI_AUTO_FIX_ENABLED = false
    const val AAB_INSPECTOR_ENABLED = false
    const val APK_SECURITY_SCANNER_ENABLED = false
    const val SCHEDULED_CLOUD_BUILDS_ENABLED = false

    enum class FeatureStatus { ACTIVE, COMING_SOON }

    fun statusOf(enabled: Boolean): FeatureStatus =
        if (enabled) FeatureStatus.ACTIVE else FeatureStatus.COMING_SOON
}
