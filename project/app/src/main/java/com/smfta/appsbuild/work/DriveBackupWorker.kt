package com.smfta.appsbuild.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.smfta.appsbuild.core.security.SettingsDataStore
import com.smfta.appsbuild.data.drive.GoogleDriveAuth
import com.smfta.appsbuild.data.drive.GoogleDriveClient
import com.smfta.appsbuild.data.local.SmftaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class DriveBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val account = GoogleSignIn.getLastSignedInAccount(applicationContext) ?: return@withContext Result.failure()
            val androidAccount = account.account ?: return@withContext Result.failure()
            val token = GoogleAuthUtil.getToken(applicationContext, androidAccount, "oauth2:${GoogleDriveAuth.DRIVE_SCOPE_FILE} ${GoogleDriveAuth.DRIVE_SCOPE_APPDATA}")
            val db = SmftaDatabase.getInstance(applicationContext)
            val settings = SettingsDataStore(applicationContext).settingsFlow
            val s = settings.first()
            val snapshot = JSONObject()
                .put("schemaVersion", 1)
                .put("createdAt", System.currentTimeMillis())
                .put("projects", JSONArray().apply { db.projectDao().getAllOnce().forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("sourceType", it.sourceType).put("packageName", it.packageName).put("localPath", it.localPath).put("githubRepo", it.githubRepo).put("githubBranch", it.githubBranch).put("isGradleProject", it.isGradleProject).put("isHtmlProject", it.isHtmlProject).put("sizeBytes", it.sizeBytes).put("createdAt", it.createdAt)) } })
                .put("builds", JSONArray().apply { db.buildDao().getAllOnce().forEach { put(JSONObject().put("id", it.id).put("projectId", it.projectId).put("projectName", it.projectName).put("buildType", it.buildType).put("githubRepo", it.githubRepo).put("githubBranch", it.githubBranch).put("githubRunId", it.githubRunId).put("status", it.status).put("logs", it.logs).put("errorSummary", it.errorSummary).put("startedAt", it.startedAt).put("completedAt", it.completedAt)) } })
                .put("artifacts", JSONArray().apply { db.artifactDao().getAllOnce().forEach { put(JSONObject().put("id", it.id).put("buildId", it.buildId).put("name", it.name).put("artifactType", it.artifactType).put("downloadUrl", it.downloadUrl).put("localPath", it.localPath).put("sizeBytes", it.sizeBytes).put("createdAt", it.createdAt).put("verified", it.verified).put("sha256", it.sha256).put("signingStatus", it.signingStatus)) } })
                .put("notifications", JSONArray().apply { db.notificationDao().getAllOnce().forEach { put(JSONObject().put("id", it.id).put("title", it.title).put("message", it.message).put("category", it.category).put("isRead", it.isRead).put("createdAt", it.createdAt)) } })
                .put("queue", JSONArray().apply { db.buildQueueDao().getAllOnce().forEach { put(JSONObject().put("id", it.id).put("projectId", it.projectId).put("projectName", it.projectName).put("buildType", it.buildType).put("githubRepo", it.githubRepo).put("githubBranch", it.githubBranch).put("appName", it.appName).put("packageName", it.packageName).put("versionName", it.versionName).put("versionCode", it.versionCode).put("status", it.status).put("runId", it.runId).put("errorMessage", it.errorMessage).put("createdAt", it.createdAt).put("updatedAt", it.updatedAt)) } })
                .put("settings", JSONObject().put("aiProvider", s.aiProvider).put("aiEndpointUrl", s.aiEndpointUrl).put("aiModelName", s.aiModelName).put("aiProviderId", s.aiProviderId).put("notificationsEnabled", s.notificationsEnabled).put("userDisplayName", s.userDisplayName))
                .put("aiProviders", JSONArray().apply { db.aiProviderDao().getAllOnce().forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("providerType", it.providerType).put("baseUrl", it.baseUrl).put("modelName", it.modelName).put("createdAt", it.createdAt)) } })
            val file = File(applicationContext.cacheDir, "smfta-auto-backup-${System.currentTimeMillis()}.json")
            file.writeText(snapshot.toString())
            GoogleDriveClient().upload(token, file, "smfta-metadata-backup.json", "appDataFolder", "application/json")
            file.delete()
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
