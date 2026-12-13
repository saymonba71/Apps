package com.smfta.appsbuild.core.security

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "smfta_settings")

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val userEmail: String = "",
    val userDisplayName: String = "",
    val githubUsername: String = "",
    val driveEmail: String = "",
    val aiProvider: String = "gemini",
    val aiProviderId: String = "",
    val aiEndpointUrl: String = "",
    val aiModelName: String = "gemini-3.5-flash-lite",
    val notificationsEnabled: Boolean = true
)

class SettingsDataStore(private val context: Context) {

    companion object {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val USER_EMAIL = stringPreferencesKey("user_email")
        val USER_NAME = stringPreferencesKey("user_name")
        val GITHUB_USER = stringPreferencesKey("github_user")
        val DRIVE_EMAIL = stringPreferencesKey("drive_email")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val AI_PROVIDER_ID = stringPreferencesKey("ai_provider_id")
        val AI_ENDPOINT = stringPreferencesKey("ai_endpoint")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { p ->
        AppSettings(
            onboardingCompleted = p[ONBOARDING_DONE] ?: false,
            userEmail = p[USER_EMAIL] ?: "",
            userDisplayName = p[USER_NAME] ?: "",
            githubUsername = p[GITHUB_USER] ?: "",
            driveEmail = p[DRIVE_EMAIL] ?: "",
            aiProvider = p[AI_PROVIDER] ?: "gemini",
            aiProviderId = p[AI_PROVIDER_ID] ?: "",
            aiEndpointUrl = p[AI_ENDPOINT] ?: "",
            aiModelName = p[AI_MODEL] ?: "gemini-3.5-flash-lite",
            notificationsEnabled = p[NOTIFICATIONS_ENABLED] ?: true
        )
    }

    suspend fun setOnboardingDone(done: Boolean) {
        context.settingsDataStore.edit { it[ONBOARDING_DONE] = done }
    }


    suspend fun setUserProfile(email: String, displayName: String) {
        context.settingsDataStore.edit {
            it[USER_EMAIL] = email
            it[USER_NAME] = displayName
        }
    }

    suspend fun setGithubUsername(username: String) {
        context.settingsDataStore.edit { it[GITHUB_USER] = username }
    }

    suspend fun setDriveEmail(email: String) {
        context.settingsDataStore.edit { it[DRIVE_EMAIL] = email }
    }

    suspend fun setAiSettings(provider: String, endpoint: String, model: String) {
        context.settingsDataStore.edit {
            it[AI_PROVIDER] = provider
            it[AI_ENDPOINT] = endpoint
            it[AI_MODEL] = model
        }
    }

    suspend fun setActiveAiProvider(id: String) { context.settingsDataStore.edit { it[AI_PROVIDER_ID] = id } }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[NOTIFICATIONS_ENABLED] = enabled }
    }
}
