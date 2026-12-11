package com.smfta.appsbuild.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.smfta.appsbuild.core.security.SecureTokenStore
import com.smfta.appsbuild.data.github.GitHubClient
import com.smfta.appsbuild.data.local.BuildEntity
import com.smfta.appsbuild.data.local.SmftaDatabase
import kotlinx.coroutines.delay
import java.time.Instant

class GitHubBuildQueueWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val queueId = inputData.getString(KEY_QUEUE_ID) ?: return Result.failure()
        val db = SmftaDatabase.getInstance(applicationContext)
        val dao = db.buildQueueDao()
        val item = dao.getById(queueId) ?: return Result.failure()
        if (item.status == "DISPATCHED") return Result.success()
        if (item.status == "DISPATCHING" || item.status == "DISPATCH_UNCERTAIN" || item.status == "NEEDS_REVIEW") {
            dao.updateState(queueId, "NEEDS_REVIEW", item.runId, "A previous worker stopped during the dispatch request. Check GitHub Actions before manually retrying; automatic redispatch is blocked to prevent duplicates.")
            return Result.failure()
        }

        val token = SecureTokenStore(applicationContext).readSecret(SecureTokenStore.KEY_GITHUB_TOKEN)
            ?: run { dao.updateState(queueId, "BLOCKED", 0L, "GitHub PAT is not configured."); return Result.failure() }
        val auth = "Bearer $token"
        val parts = item.githubRepo.split("/")
        if (parts.size != 2) { dao.updateState(queueId, "FAILED", 0L, "Repository must be owner/name."); return Result.failure() }
        val api = GitHubClient.create()

        // Recover a dispatch accepted by GitHub before a previous worker was interrupted.
        if (item.status == "DISPATCHED_PENDING_RUN_ID") {
            val runId = findRunId(api, auth, parts[0], parts[1], item, item.updatedAt - 20_000)
            if (runId == null) {
                if (runAttemptCount < 5) return Result.retry()
                dao.updateState(queueId, "NEEDS_REVIEW", 0L, "GitHub may have accepted the dispatch, but the workflow run ID could not be confirmed after repeated checks. Verify GitHub Actions before retrying.")
                return Result.failure()
            }
            persistRun(db, api, auth, parts[0], parts[1], item, runId)
            dao.updateState(queueId, "DISPATCHED", runId, "")
            scheduleNextIfQueued(dao)
            return Result.success()
        }

        var dispatchStarted = false
        try {
            val workflows = api.workflows(auth, parts[0], parts[1]).workflows
            val workflow = workflows.firstOrNull { it.path.endsWith("smfta-android-build.yml") }
                ?: error("smfta-android-build.yml workflow was not found in this repository's default branch.")
            val dispatchAt = System.currentTimeMillis()
            dao.updateState(queueId, "DISPATCHING", 0L, "")
            dispatchStarted = true
            val response = api.dispatch(
                auth, parts[0], parts[1], workflow.id.toString(),
                com.smfta.appsbuild.data.github.GitHubDispatchInput(
                    ref = item.githubBranch,
                    inputs = mapOf(
                        "build_type" to item.buildType,
                        "app_name" to item.appName,
                        "package_name" to item.packageName,
                        "version_name" to item.versionName,
                        "version_code" to item.versionCode
                    )
                )
            )
            if (!response.isSuccessful) error("GitHub workflow dispatch failed: HTTP ${response.code()} ${response.message()}.")
            dao.updateState(queueId, "DISPATCHED_PENDING_RUN_ID", 0L, "GitHub accepted dispatch; waiting for run ID.")
            val runId = findRunId(api, auth, parts[0], parts[1], item, dispatchAt - 10_000)
            if (runId == null) {
                return if (runAttemptCount < 5) Result.retry() else {
                    dao.updateState(queueId, "NEEDS_REVIEW", 0L, "GitHub accepted the dispatch, but the run ID could not be confirmed. Verify Actions before retrying.")
                    Result.failure()
                }
            }
            persistRun(db, api, auth, parts[0], parts[1], item, runId)
            dao.updateState(queueId, "DISPATCHED", runId, "")
            scheduleNextIfQueued(dao)
            return Result.success()
        } catch (e: Exception) {
            if (dispatchStarted) {
                dao.updateState(queueId, "NEEDS_REVIEW", 0L, "Dispatch may have reached GitHub. Check Actions before retrying to avoid a duplicate build. ${e.message ?: ""}")
                return Result.failure()
            }
            dao.updateState(queueId, "FAILED", 0L, e.message ?: "Queue dispatch failed.")
            return if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    private suspend fun scheduleNextIfQueued(dao: com.smfta.appsbuild.data.local.BuildQueueDao) {
        val next = dao.getNextQueued() ?: return
        val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val request = OneTimeWorkRequestBuilder<GitHubBuildQueueWorker>()
            .setInputData(workDataOf(KEY_QUEUE_ID to next.id))
            .setConstraints(constraints)
            .build()
        if (dao.claimForScheduling(next.id) != 1) return
        runCatching {
            WorkManager.getInstance(applicationContext)
                .beginUniqueWork("smfta_build_queue_serial", ExistingWorkPolicy.APPEND, request)
                .enqueue()
        }.onFailure { error ->
            dao.updateState(next.id, "QUEUED", 0L, "Could not append next queue worker: ${error.message ?: "unknown error"}")
        }
    }

    private suspend fun findRunId(
        api: com.smfta.appsbuild.data.github.GitHubApi,
        auth: String,
        owner: String,
        repo: String,
        item: com.smfta.appsbuild.data.local.BuildQueueEntity,
        earliest: Long
    ): Long? {
        repeat(12) {
            delay(2500)
            val workflows = api.workflows(auth, owner, repo).workflows
            val workflow = workflows.firstOrNull { it.path.endsWith("smfta-android-build.yml") } ?: return null
            val runs = api.runs(auth, owner, repo, workflow.id.toString(), branch = item.githubBranch, perPage = 10).workflowRuns
            val found = runs.firstOrNull { run -> run.createdAt?.let { value ->
                runCatching { Instant.parse(value).toEpochMilli() >= earliest }.getOrDefault(false)
            } == true }
            if (found != null) return found.id
        }
        return null
    }

    private suspend fun persistRun(
        db: SmftaDatabase,
        api: com.smfta.appsbuild.data.github.GitHubApi,
        auth: String,
        owner: String,
        repo: String,
        item: com.smfta.appsbuild.data.local.BuildQueueEntity,
        runId: Long
    ) {
        val run = api.run(auth, owner, repo, runId)
        val status = if (run.status == "completed") (run.conclusion ?: "failure").uppercase() else run.status.uppercase()
        val start = runCatching { Instant.parse(run.createdAt ?: "").toEpochMilli() }.getOrDefault(System.currentTimeMillis())
        val end = runCatching { Instant.parse(run.updatedAt ?: "").toEpochMilli() }.getOrDefault(0L)
        db.buildDao().upsert(BuildEntity("gh_$runId", item.projectId, item.projectName, item.buildType, item.githubRepo, item.githubBranch, runId, status, startedAt = start, completedAt = end))
    }

    companion object { const val KEY_QUEUE_ID = "queue_id" }
}
