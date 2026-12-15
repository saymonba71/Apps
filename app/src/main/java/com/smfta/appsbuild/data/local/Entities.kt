package com.smfta.appsbuild.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sourceType: String, // zip, html, apk, aab, github
    val packageName: String,
    val localPath: String,
    val githubRepo: String = "",
    val githubBranch: String = "main",
    val isGradleProject: Boolean = false,
    val isHtmlProject: Boolean = false,
    val sizeBytes: Long = 0L,
    @ColumnInfo(defaultValue = "0") val fileCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val folderCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val extractedSizeBytes: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "builds")
data class BuildEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val projectName: String,
    val buildType: String, // debug_apk, release_apk, release_aab
    val githubRepo: String,
    val githubBranch: String,
    val githubRunId: Long = 0L,
    val status: String, // queued, in_progress, success, failure, cancelled
    val logs: String = "",
    val errorSummary: String = "",
    val startedAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L
)

@Entity(tableName = "artifacts")
data class ArtifactEntity(
    @PrimaryKey val id: String,
    val buildId: String,
    val name: String,
    val artifactType: String, // apk, aab
    val downloadUrl: String,
    val localPath: String = "",
    val sizeBytes: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val verified: Boolean = false,
    @ColumnInfo(defaultValue = "''") val sha256: String = "",
    @ColumnInfo(defaultValue = "'UNVERIFIED'") val signingStatus: String = "UNVERIFIED"
)

@Entity(tableName = "notifications")
data class NotificationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val message: String,
    val category: String, // build, import, ai, security
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "build_queue")
data class BuildQueueEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val projectName: String,
    val buildType: String,
    val githubRepo: String,
    val githubBranch: String,
    val appName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: String,
    val status: String = "QUEUED",
    val runId: Long = 0L,
    val errorMessage: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "repair_patches")
data class RepairPatchEntity(
    @PrimaryKey val id: String,
    val githubRepo: String,
    val baseBranch: String,
    val repairBranch: String,
    val filePath: String,
    val originalSnippet: String,
    val fixedSnippet: String,
    val commitSha: String,
    val status: String = "APPLIED",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ai_providers")
data class AiProviderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val providerType: String,
    val baseUrl: String,
    val modelName: String,
    val createdAt: Long = System.currentTimeMillis()
)
