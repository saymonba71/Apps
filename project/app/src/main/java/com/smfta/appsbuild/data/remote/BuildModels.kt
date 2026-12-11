package com.smfta.appsbuild.data.remote

import com.google.gson.annotations.SerializedName

data class RepoDto(
    val id: Long,
    val name: String,
    val full_name: String,
    @SerializedName("private") val isPrivate: Boolean,
    val default_branch: String,
    val html_url: String
)
data class BranchDto(val name: String, @SerializedName("protected") val isProtected: Boolean)
data class BuildStepDto(val number: Int = 0, val name: String = "", val status: String = "UNKNOWN")
data class BuildJobDto(
    val id: String,
    val project_id: String,
    val project_name: String,
    val package_name: String? = "",
    val version_name: String? = "1.0.0",
    val version_code: Int? = 1,
    val build_type: String,
    val github_repo: String,
    val github_branch: String,
    val github_run_id: Long,
    val commit_sha: String? = "",
    val status: String,
    val verification_status: String? = "PENDING",
    val steps: List<BuildStepDto>? = emptyList(),
    val logs: String? = "",
    val error_summary: String? = "",
    val started_at: Long = 0L,
    val completed_at: Long = 0L
)
data class ArtifactDto(
    val id: String,
    val build_id: String,
    val name: String,
    val artifact_type: String,
    val download_url: String = "",
    val sha256: String = "",
    val signing_status: String = "UNVERIFIED",
    val verified: Boolean = false,
    val size_bytes: Long
)
data class SuggestedFixDto(val file_path: String, val original_snippet: String, val fixed_snippet: String, val explanation: String)
data class AiAnalyzeResponse(val diagnosis: String, val root_cause: String, val suggested_fixes: List<SuggestedFixDto>)
data class DiagnosticCheckDto(val name: String, val status: String, val detail: String)
data class QueueItemDto(
    val id: String,
    val project_id: String,
    val project_name: String,
    val build_type: String,
    val github_repo: String,
    val github_branch: String,
    val position: Int,
    val status: String,
    val build_id: String? = "",
    val dispatched_at: Long? = 0L,
    val error_message: String? = ""
)
data class AiProviderDto(
    val id: String,
    val name: String,
    val provider_type: String,
    val base_url: String,
    val model_name: String,
    val enabled: Boolean
)
data class VerificationResultDto(
    val verification_status: String,
    val verified: Boolean,
    val reason: String,
    val sha256: String,
    val signing_status: String,
    val size_bytes: Long
)
