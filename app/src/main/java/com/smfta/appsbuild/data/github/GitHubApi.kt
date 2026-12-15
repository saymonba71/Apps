package com.smfta.appsbuild.data.github

import com.google.gson.annotations.SerializedName
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*

private const val ACCEPT = "application/vnd.github+json"

data class GitHubUser(val login: String, val name: String? = null, val email: String? = null)
data class GitHubRepo(
    val id: Long,
    val name: String,
    @SerializedName("full_name") val fullName: String,
    @SerializedName("private") val isPrivate: Boolean,
    @SerializedName("default_branch") val defaultBranch: String,
    @SerializedName("html_url") val htmlUrl: String
)
data class GitHubBranch(val name: String, @SerializedName("protected") val isProtected: Boolean = false)
data class GitHubCreateRepoRequest(
    val name: String,
    val description: String = "Created with SMFTA Apps Build",
    val private: Boolean = true,
    @SerializedName("auto_init") val autoInit: Boolean = true
)
data class GitHubDispatchInput(val ref: String, val inputs: Map<String, String>)
data class GitHubWorkflowRun(
    val id: Long,
    val name: String? = null,
    val status: String,
    @SerializedName("conclusion") val conclusion: String? = null,
    @SerializedName("html_url") val htmlUrl: String? = null,
    @SerializedName("run_number") val runNumber: Int? = null,
    @SerializedName("head_sha") val headSha: String? = null,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("updated_at") val updatedAt: String? = null
)
data class GitHubRunsResponse(@SerializedName("workflow_runs") val workflowRuns: List<GitHubWorkflowRun>)
data class GitHubArtifact(
    val id: Long,
    val name: String,
    val size_in_bytes: Long,
    @SerializedName("archive_download_url") val archiveDownloadUrl: String,
    @SerializedName("expired") val expired: Boolean
)
data class GitHubArtifactsResponse(val total_count: Int, val artifacts: List<GitHubArtifact>)
data class GitHubContent(
    val name: String,
    val path: String,
    val sha: String,
    val size: Long,
    val type: String,
    val content: String? = null,
    val encoding: String? = null
)
data class GitHubCreateRef(val ref: String, val `object`: GitHubRefObject)
data class GitHubCreateRefRequest(val ref: String, val sha: String)
data class GitHubFileCommitRequest(val message: String, val content: String, val sha: String? = null, val branch: String)
data class GitHubFileCommitResponse(val content: GitHubContent?, val commit: GitHubCommit?)
data class GitHubCommit(val sha: String)


data class GitHubBlobRequest(val content: String, val encoding: String = "base64")
data class GitHubBlobResponse(val sha: String)
data class GitHubTreeEntry(val path: String, val mode: String = "100644", val type: String = "blob", val sha: String)
data class GitHubTreeRequest(val base_tree: String, val tree: List<GitHubTreeEntry>)
data class GitHubTreeResponse(val sha: String)
data class GitHubRemoteTreeItem(val path: String, val mode: String = "100644", val type: String = "blob", val sha: String, val size: Long = 0L)
data class GitHubRecursiveTreeResponse(val sha: String, val tree: List<GitHubRemoteTreeItem> = emptyList(), val truncated: Boolean = false)
data class GitHubJobsResponse(val total_count: Int = 0, val jobs: List<GitHubJob> = emptyList())
data class GitHubJob(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String? = null,
    @SerializedName("started_at") val startedAt: String? = null,
    @SerializedName("completed_at") val completedAt: String? = null,
    val steps: List<GitHubJobStep> = emptyList()
)
data class GitHubJobStep(
    val name: String,
    val status: String,
    val conclusion: String? = null,
    val number: Int,
    @SerializedName("started_at") val startedAt: String? = null,
    @SerializedName("completed_at") val completedAt: String? = null
)
data class GitHubRateLimitCore(val limit: Int = 0, val remaining: Int = 0, val reset: Long = 0L, val used: Int = 0)
data class GitHubRateLimitResources(val core: GitHubRateLimitCore? = null)
data class GitHubRateLimitResponse(val resources: GitHubRateLimitResources? = null)
data class GitHubCommitRequest(val message: String, val tree: String, val parents: List<String>)
data class GitHubCommitResponse(val sha: String)
data class GitHubUpdateRefRequest(val sha: String, val force: Boolean = false)

interface GitHubApi {
    @GET("user") suspend fun user(@Header("Authorization") auth: String, @Header("Accept") accept: String = ACCEPT): GitHubUser
    @GET("user/repos") suspend fun repos(@Header("Authorization") auth: String, @Header("Accept") accept: String = ACCEPT, @Query("per_page") perPage: Int = 100, @Query("sort") sort: String = "updated"): List<GitHubRepo>
    @POST("user/repos") suspend fun createRepo(@Header("Authorization") auth: String, @Body body: GitHubCreateRepoRequest, @Header("Accept") accept: String = ACCEPT): GitHubRepo
    @GET("repos/{owner}/{repo}/branches") suspend fun branches(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Header("Accept") accept: String = ACCEPT, @Query("per_page") perPage: Int = 100): List<GitHubBranch>
    @GET("repos/{owner}/{repo}/actions/workflows") suspend fun workflows(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Header("Accept") accept: String = ACCEPT): GitHubWorkflowsResponse
    @POST("repos/{owner}/{repo}/actions/workflows/{workflow_id}/dispatches") suspend fun dispatch(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Path("workflow_id") workflowId: String, @Body body: GitHubDispatchInput, @Header("Accept") accept: String = ACCEPT): Response<Unit>
    @GET("repos/{owner}/{repo}/actions/workflows/{workflow_id}/runs") suspend fun runs(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Path("workflow_id") workflowId: String, @Header("Accept") accept: String = ACCEPT, @Query("branch") branch: String? = null, @Query("per_page") perPage: Int = 20): GitHubRunsResponse
    @GET("repos/{owner}/{repo}/actions/runs/{run_id}") suspend fun run(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Path("run_id") runId: Long, @Header("Accept") accept: String = ACCEPT): GitHubWorkflowRun
    @GET("repos/{owner}/{repo}/actions/runs/{run_id}/jobs") suspend fun runJobs(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Path("run_id") runId: Long, @Header("Accept") accept: String = ACCEPT): GitHubJobsResponse
    @POST("repos/{owner}/{repo}/actions/runs/{run_id}/cancel") suspend fun cancelRun(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Path("run_id") runId: Long, @Header("Accept") accept: String = ACCEPT): Response<Unit>
    @GET("repos/{owner}/{repo}/actions/runs/{run_id}/logs") suspend fun logs(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Path("run_id") runId: Long, @Header("Accept") accept: String = "application/vnd.github+json"): ResponseBody
    @GET("repos/{owner}/{repo}/actions/runs/{run_id}/artifacts") suspend fun artifacts(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Path("run_id") runId: Long, @Header("Accept") accept: String = ACCEPT): GitHubArtifactsResponse
    @GET("rate_limit") suspend fun rateLimit(@Header("Authorization") auth: String, @Header("Accept") accept: String = ACCEPT): GitHubRateLimitResponse
    @GET suspend fun download(@Url url: String, @Header("Authorization") auth: String, @Header("Accept") accept: String = "application/vnd.github+json"): ResponseBody
    @GET("repos/{owner}/{repo}/contents/{path}") suspend fun content(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Path(value="path", encoded=true) path: String, @Query("ref") ref: String? = null, @Header("Accept") accept: String = ACCEPT): GitHubContent
    @PUT("repos/{owner}/{repo}/contents/{path}") suspend fun putContent(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Path(value="path", encoded=true) path: String, @Body body: GitHubFileCommitRequest, @Header("Accept") accept: String = ACCEPT): GitHubFileCommitResponse
    @POST("repos/{owner}/{repo}/git/blobs") suspend fun createBlob(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Body body: GitHubBlobRequest, @Header("Accept") accept: String = ACCEPT): GitHubBlobResponse
    @GET("repos/{owner}/{repo}/git/trees/{tree_sha}") suspend fun getTree(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Path("tree_sha") treeSha: String, @Query("recursive") recursive: Int = 1, @Header("Accept") accept: String = ACCEPT): GitHubRecursiveTreeResponse
    @POST("repos/{owner}/{repo}/git/trees") suspend fun createTree(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Body body: GitHubTreeRequest, @Header("Accept") accept: String = ACCEPT): GitHubTreeResponse
    @POST("repos/{owner}/{repo}/git/commits") suspend fun createCommit(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Body body: GitHubCommitRequest, @Header("Accept") accept: String = ACCEPT): GitHubCommitResponse
    @PATCH("repos/{owner}/{repo}/git/refs/heads/{branch}") suspend fun updateBranch(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Path("branch") branch: String, @Body body: GitHubUpdateRefRequest, @Header("Accept") accept: String = ACCEPT): GitHubCreateRef
    @POST("repos/{owner}/{repo}/git/refs") suspend fun createRef(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Body body: GitHubCreateRefRequest, @Header("Accept") accept: String = ACCEPT): GitHubCreateRef
    @GET("repos/{owner}/{repo}/git/ref/heads/{branch}") suspend fun branchRef(@Header("Authorization") auth: String, @Path("owner") owner: String, @Path("repo") repo: String, @Path("branch") branch: String, @Header("Accept") accept: String = ACCEPT): GitHubRefResponse
}
data class GitHubWorkflowsResponse(val total_count: Int, val workflows: List<GitHubWorkflow>)
data class GitHubWorkflow(val id: Long, val name: String, val path: String, val state: String)
data class GitHubRefResponse(val ref: String, val `object`: GitHubRefObject)
data class GitHubRefObject(val sha: String, val type: String)
