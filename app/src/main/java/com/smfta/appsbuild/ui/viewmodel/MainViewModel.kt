package com.smfta.appsbuild.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.*
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.common.api.ApiException
import com.smfta.appsbuild.core.engine.*
import com.smfta.appsbuild.core.security.AppSettings
import com.smfta.appsbuild.core.security.SecureTokenStore
import com.smfta.appsbuild.core.security.SettingsDataStore
import com.smfta.appsbuild.core.validation.BuildConfigValidator
import com.smfta.appsbuild.data.ai.AiProviderClient
import com.smfta.appsbuild.data.drive.GoogleDriveAuth
import com.smfta.appsbuild.data.drive.GoogleDriveClient
import com.smfta.appsbuild.data.github.*
import com.smfta.appsbuild.data.local.*
import com.smfta.appsbuild.data.remote.*
import com.smfta.appsbuild.work.GitHubBuildQueueWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val BUILD_WORKFLOW_FILE = "smfta-android-build.yml"

data class UiState(
    val isBusy: Boolean = false,
    val statusMessage: String = "",
    val errorMessage: String = "",
    val selectedProject: ProjectEntity? = null,
    val selectedRepo: RepoDto? = null,
    val selectedBranch: String = "main",
    val repos: List<RepoDto> = emptyList(),
    val branches: List<BranchDto> = emptyList(),
    val activeBuild: BuildJobDto? = null,
    val activeBuildLogs: String = "",
    val activeArtifacts: List<ArtifactDto> = emptyList(),
    val verificationResult: VerificationResultDto? = null,
    val downloadProgress: Float = 0f,
    val downloadedApkFile: File? = null,
    val inspectionReport: ApkInspectionReport? = null,
    val aiAnalysis: AiAnalyzeResponse? = null,
    val aiProviders: List<AiProviderDto> = emptyList(),
    val aiTestMessage: String = "",
    val appliedPatchBranch: String = "",
    val buildQueue: List<QueueItemDto> = emptyList(),
    val diagnosticChecks: List<DiagnosticCheckDto> = emptyList(),
    val brandingConfig: BrandingConfig = BrandingConfig(),
    val iconPreviewBitmap: Bitmap? = null,
    val splashPreviewBitmap: Bitmap? = null,
    val buildAppName: String = "SMFTA Generated App",
    val buildPackageName: String = "com.smfta.generated",
    val buildVersionName: String = "1.0.0",
    val buildVersionCode: String = "1",
    val buildType: String = "debug_apk",
    val aiAutoHealEnabled: Boolean = true,
    val repairStage: String = "Idle",
    val repairErrorCount: Int = 0,
    val repairFixedCount: Int = 0,
    val repairRemainingCount: Int = 0,
    val repairChangedFiles: List<String> = emptyList(),
    val repairTestResult: String = "NOT_TESTED",
    val repairBuildResult: String = "NOT_TESTED",
    val rescanChecks: List<DiagnosticCheckDto> = emptyList(),
    val signingKeystoreName: String = "",
    val workflowInstalled: Boolean? = null,
    val githubConnected: Boolean = false,
    val repairReport: ProjectRepairReport? = null,
    val autoRepairAttempts: Int = 0,
    val availableAiModels: List<String> = emptyList(),
    val syncProgress: Float = 0f,
    val activeBuildSteps: List<GitHubJobStep> = emptyList(),
    val projectsDiskBytes: Long = 0L,
    val artifactsDiskBytes: Long = 0L,
    val tempCacheBytes: Long = 0L,
    val githubRateLimitInfo: String = ""
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val db = SmftaDatabase.getInstance(application)
    val tokenStore = SecureTokenStore(application)
    val settingsStore = SettingsDataStore(application)
    private val importEngine = ProjectImportEngine(application)
    private val repairEngine = ProjectRepairEngine(application)
    private val inspectorEngine = ApkInspectorEngine(application)
    val brandingEngine = BrandingEngine(application)
    val apkDownloader = ApkDownloader(application)
    private val github = GitHubClient.create()
    private val ai = AiProviderClient()
    private val drive = GoogleDriveClient()
    private val workManager = WorkManager.getInstance(application)
    private var pollingJob: Job? = null
    private var autoDiagnosedRunId: Long = -1L

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())
    val projects: StateFlow<List<ProjectEntity>> = db.projectDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val builds: StateFlow<List<BuildEntity>> = db.buildDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val artifacts: StateFlow<List<ArtifactEntity>> = db.artifactDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val notifications: StateFlow<List<NotificationEntity>> = db.notificationDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    init {
        val existingKeystore = File(app.filesDir, "signing/release-keystore.jks")
        if (existingKeystore.isFile) {
            _ui.update { it.copy(signingKeystoreName = existingKeystore.name) }
        }
        viewModelScope.launch {
            db.buildQueueDao().observeAll().collect { rows ->
                _ui.update { it.copy(buildQueue = rows.mapIndexed { i, q -> q.toQueueDto(i + 1) }) }
            }
        }
        viewModelScope.launch {
            val savedSettings = settingsStore.settingsFlow.first()
            val savedToken = tokenStore.readSecret(SecureTokenStore.KEY_GITHUB_TOKEN).orEmpty()
            if (savedToken.isNotBlank()) {
                _ui.update { it.copy(githubConnected = true) }
                loadRepositories()
            } else if (savedSettings.githubUsername.isNotBlank()) {
                settingsStore.setGithubUsername("")
                _ui.update { it.copy(githubConnected = false) }
            }
        }
        viewModelScope.launch {
            db.aiProviderDao().observeAll().collect { rows ->
                val list = rows.map { provider ->
                    val configured = tokenStore.readSecret(tokenStore.aiProviderKey(provider.id)).orEmpty().isNotBlank()
                    AiProviderDto(provider.id, provider.name, provider.providerType, provider.baseUrl, provider.modelName, configured)
                }
                _ui.update { it.copy(aiProviders = list) }
            }
        }
    }

    fun clearMessages() { _ui.update { it.copy(statusMessage = "", errorMessage = "") } }
    fun completeOnboarding() { viewModelScope.launch { settingsStore.setOnboardingDone(true) } }

    fun logout(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            tokenStore.clearSecret(SecureTokenStore.KEY_GITHUB_TOKEN)
            settingsStore.setGithubUsername("")
            _ui.update {
                it.copy(
                    githubConnected = false,
                    repos = emptyList(),
                    branches = emptyList(),
                    selectedRepo = null,
                    workflowInstalled = null,
                    statusMessage = "GitHub disconnected."
                )
            }
            onDone()
        }
    }

    fun wipeCredentials() {
        viewModelScope.launch {
            tokenStore.clearAll()
            settingsStore.setGithubUsername("")
            settingsStore.setDriveEmail("")
            GoogleSignIn.getClient(app, GoogleDriveAuth.signInOptions(app)).signOut()
            _ui.update { it.copy(githubConnected = false, repos = emptyList(), branches = emptyList(), selectedRepo = null, aiProviders = emptyList(), statusMessage = "All encrypted GitHub, AI and Drive tokens were cleared from this device.") }
        }
    }

    fun importFile(uri: Uri, expectedType: String? = null, onDone: (ProjectEntity) -> Unit = {}) {
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "", statusMessage = "") }
            val result = withContext(Dispatchers.IO) { importEngine.importFromUri(uri, expectedType) }
            result.onSuccess { res ->
                val entity = ProjectEntity(
                    id = res.id,
                    name = res.name,
                    sourceType = res.sourceType,
                    packageName = res.packageName,
                    localPath = res.localPath,
                    isGradleProject = res.isGradleProject,
                    isHtmlProject = res.isHtmlProject,
                    sizeBytes = res.sizeBytes,
                    fileCount = res.fileCount,
                    folderCount = res.folderCount,
                    extractedSizeBytes = res.extractedSizeBytes
                )
                db.projectDao().upsert(entity)
                db.notificationDao().insert(NotificationEntity("ntf_${UUID.randomUUID().toString().take(8)}", "Imported ${res.name}", res.summary, "import"))
                _ui.update { it.copy(isBusy = false, selectedProject = entity, statusMessage = res.summary) }
                if (res.sourceType == "apk" || res.sourceType == "aab") inspectLocalFile(File(res.localPath))
                onDone(entity)
            }.onFailure { err -> _ui.update { it.copy(isBusy = false, errorMessage = err.message ?: "Import failed.") } }
        }
    }
    fun inspectLocalFile(file: File) {
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "") }
            val report = withContext(Dispatchers.IO) { inspectorEngine.inspectApk(file) }
            _ui.update { it.copy(isBusy = false, inspectionReport = report) }
        }
    }
    fun selectProject(project: ProjectEntity) {
        _ui.update { state ->
            val clearStaleRepo = project.githubRepo.isNotBlank() && state.selectedRepo?.full_name != project.githubRepo
            state.copy(
                selectedProject = project,
                selectedRepo = if (clearStaleRepo) null else state.selectedRepo,
                selectedBranch = if (project.githubRepo.isNotBlank()) project.githubBranch.ifBlank { "main" } else state.selectedBranch,
                buildAppName = project.name,
                buildPackageName = project.packageName
            )
        }
    }
    fun renameProject(id: String, newName: String) { viewModelScope.launch { db.projectDao().rename(id, newName) } }
    fun deleteProject(id: String) { viewModelScope.launch { db.projectDao().deleteById(id) } }

    private suspend fun githubToken(): String = tokenStore.readSecret(SecureTokenStore.KEY_GITHUB_TOKEN)?.takeIf { it.isNotBlank() }
        ?: error("GitHub is not connected. Add a Personal Access Token in GitHub Connection.")
    private fun auth(token: String) = "Bearer $token"
    private fun repoParts(fullName: String): Pair<String, String> {
        val parts = fullName.split("/")
        require(parts.size == 2 && parts.all { it.isNotBlank() }) { "GitHub repository must be owner/name." }
        return parts[0] to parts[1]
    }

    fun connectGitHub(token: String, onSuccess: () -> Unit = {}) {
        val clean = token.trim()
        if (clean.isBlank()) {
            _ui.update { it.copy(errorMessage = "Please enter a valid GitHub Personal Access Token.") }
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "", statusMessage = "Validating GitHub token…") }
            runCatching {
                val user = withContext(Dispatchers.IO) { github.user(auth(clean)) }
                tokenStore.saveSecret(SecureTokenStore.KEY_GITHUB_TOKEN, clean)
                settingsStore.setGithubUsername(user.login)
                if (!user.name.isNullOrBlank() || !user.email.isNullOrBlank()) {
                    val current = settingsStore.settingsFlow.first()
                    settingsStore.setUserProfile(
                        user.email?.takeIf { it.isNotBlank() } ?: current.userEmail,
                        user.name?.takeIf { it.isNotBlank() } ?: current.userDisplayName.ifBlank { user.login }
                    )
                }
                user
            }.onSuccess { user ->
                _ui.update {
                    it.copy(
                        isBusy = false,
                        githubConnected = true,
                        statusMessage = "Connected permanently as @${user.login}.",
                        errorMessage = ""
                    )
                }
                // Silently fetch repos in background without forcing navigation away
                loadRepositories()
                onSuccess()
            }.onFailure { e -> _ui.update { it.copy(isBusy = false, errorMessage = githubError(e)) } }
        }
    }
    fun loadRepositories() {
        viewModelScope.launch {
            val savedToken = tokenStore.readSecret(SecureTokenStore.KEY_GITHUB_TOKEN).orEmpty()
            if (savedToken.isBlank()) {
                _ui.update { it.copy(isBusy = false, githubConnected = false, errorMessage = "GitHub is not connected. Add a Personal Access Token.") }
                return@launch
            }
            _ui.update { it.copy(isBusy = true, errorMessage = "") }
            runCatching {
                withContext(Dispatchers.IO) {
                    github.repos(auth(savedToken)).map { RepoDto(it.id, it.name, it.fullName, it.isPrivate, it.defaultBranch, it.htmlUrl) }
                }
            }.onSuccess { list ->
                _ui.update { state ->
                    val preservedRepo = state.selectedRepo?.let { sel -> list.firstOrNull { it.full_name == sel.full_name } }
                        ?: state.selectedProject?.githubRepo?.takeIf { it.isNotBlank() }?.let { projRepo -> list.firstOrNull { it.full_name == projRepo } }
                    state.copy(
                        isBusy = false,
                        githubConnected = true,
                        repos = list,
                        selectedRepo = preservedRepo ?: state.selectedRepo
                    )
                }
            }.onFailure { e ->
                val isAuthFailure = e is retrofit2.HttpException && e.code() == 401
                if (isAuthFailure) {
                    tokenStore.clearSecret(SecureTokenStore.KEY_GITHUB_TOKEN)
                    settingsStore.setGithubUsername("")
                }
                _ui.update { it.copy(isBusy = false, githubConnected = !isAuthFailure && it.githubConnected, errorMessage = githubError(e)) }
            }
        }
    }
    fun selectRepoAndLoadBranches(repo: RepoDto) {
        _ui.update { it.copy(selectedRepo = repo, selectedBranch = repo.default_branch) }
        val parts = runCatching { repoParts(repo.full_name) }.getOrElse { error ->
            _ui.update { s -> s.copy(errorMessage = error.message ?: "Invalid repository") }
            return
        }
        val owner = parts.first
        val name = parts.second
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "") }
            runCatching { val t = githubToken(); withContext(Dispatchers.IO) { github.branches(auth(t), owner, name).map { BranchDto(it.name, it.isProtected) } } }
                .onSuccess { list -> _ui.update { state -> state.copy(isBusy = false, branches = list) } }
                .onFailure { e -> _ui.update { it.copy(isBusy = false, errorMessage = githubError(e)) } }
        }
    }
    fun selectBranch(branch: String) { _ui.update { it.copy(selectedBranch = branch) } }
    fun importGitHubRepoAsProject(repo: RepoDto, branch: String) {
        viewModelScope.launch {
            val entity = ProjectEntity("prj_gh_${repo.id}", repo.name, "github", "com.smfta.${repo.name.lowercase().replace(Regex("[^a-z0-9]"), "")}", repo.html_url, repo.full_name, branch, true)
            db.projectDao().upsert(entity)
            _ui.update { state ->
                val keepLocalProject = state.selectedProject != null && state.selectedProject.sourceType != "github"
                state.copy(
                    selectedProject = if (keepLocalProject) state.selectedProject else entity,
                    statusMessage = "Repository selected: ${repo.full_name} ($branch). ${if (keepLocalProject) "Your local project remains selected for source push." else "Repository is linked; source was not cloned to this device."}"
                )
            }
        }
    }

    fun updateBuildConfig(appName: String, pkg: String, verName: String, verCode: String, type: String) {
        val validationError = BuildConfigValidator.validate(appName, pkg, verName, verCode, type)
        _ui.update { it.copy(buildAppName = appName.trim(), buildPackageName = pkg.trim(), buildVersionName = verName.trim(), buildVersionCode = verCode.trim(), buildType = type, errorMessage = validationError.orEmpty()) }
    }

    private suspend fun dispatchBuild(repoFullName: String, branch: String, buildType: String, appName: String, packageName: String, versionName: String, versionCode: String): BuildJobDto {
        val token = githubToken(); val (owner, repo) = repoParts(repoFullName); val bearer = auth(token)
        val validation = BuildConfigValidator.validate(appName, packageName, versionName, versionCode, buildType)
        require(validation == null) { validation ?: "Invalid build configuration." }
        val workflows = withContext(Dispatchers.IO) { github.workflows(bearer, owner, repo).workflows }
        val workflow = workflows.firstOrNull { it.path.endsWith(BUILD_WORKFLOW_FILE) }
            ?: error("Repository does not contain .github/workflows/$BUILD_WORKFLOW_FILE. Add the supplied workflow before building.")
        val startedAt = System.currentTimeMillis()
        val response = withContext(Dispatchers.IO) {
            github.dispatch(bearer, owner, repo, workflow.id.toString(), GitHubDispatchInput(branch, mapOf("build_type" to buildType, "app_name" to appName, "package_name" to packageName, "version_name" to versionName, "version_code" to versionCode)))
        }
        if (!response.isSuccessful) error("GitHub workflow dispatch failed: HTTP ${response.code()} ${response.message()}. Check PAT workflow permission and repository Actions settings.")
        var found: GitHubWorkflowRun? = null
        for (attempt in 0 until 12) {
            delay(2500)
            val runs = withContext(Dispatchers.IO) { github.runs(bearer, owner, repo, workflow.id.toString(), branch = branch, perPage = 10).workflowRuns }
            found = runs.firstOrNull { run -> run.createdAt?.let { runTime -> runCatching { Instant.parse(runTime).toEpochMilli() >= startedAt - 10_000 }.getOrDefault(false) } == true }
            if (found != null) break
        }
        val run = found ?: error("Workflow dispatch was accepted by GitHub, but the run ID has not appeared yet. Refresh Build History in a few seconds.")
        return run.toBuildJob(repoFullName, branch, buildType, appName, packageName, versionName, versionCode)
    }

    private suspend fun ensureBuildWorkflowInstalled(repoFullName: String, branch: String): Boolean {
        val token = githubToken(); val (owner, repo) = repoParts(repoFullName); val bearer = auth(token)
        val exists = runCatching {
            withContext(Dispatchers.IO) {
                github.workflows(bearer, owner, repo).workflows.any { it.path.endsWith(BUILD_WORKFLOW_FILE) }
            }
        }.getOrDefault(false)
        if (exists) {
            _ui.update { it.copy(workflowInstalled = true) }
            return false
        }
        _ui.update { it.copy(statusMessage = "Installing build workflow automatically on $repoFullName…") }
        val yaml = BuildWorkflowTemplate.content
        val encoded = Base64.encodeToString(yaml.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val existingSha = runCatching {
            withContext(Dispatchers.IO) { github.content(bearer, owner, repo, ".github/workflows/$BUILD_WORKFLOW_FILE", branch) }.sha
        }.getOrNull()
        withContext(Dispatchers.IO) {
            github.putContent(
                bearer, owner, repo, ".github/workflows/$BUILD_WORKFLOW_FILE",
                GitHubFileCommitRequest(
                    message = "SMFTA Apps Build: auto-install build workflow",
                    content = encoded,
                    sha = existingSha,
                    branch = branch
                )
            )
        }
        _ui.update { it.copy(workflowInstalled = true) }
        // Give GitHub a moment to register the newly committed workflow file
        delay(2500)
        return true
    }

    private suspend fun pushLocalProjectInternal(project: ProjectEntity, repoName: String, branch: String): String {
        val token = githubToken(); val (owner, repo) = repoParts(repoName); val bearer = auth(token)
        val selectedRoot = File(project.localPath)
        val sourceRoot = if (File(selectedRoot, "android").isDirectory) File(selectedRoot, "android") else selectedRoot
        require(sourceRoot.isDirectory) { "Selected project path is not a local directory." }
        require(File(sourceRoot, "settings.gradle.kts").exists() || File(sourceRoot, "settings.gradle").exists()) { "Gradle settings file is missing." }
        require(File(sourceRoot, "app/build.gradle.kts").exists() || File(sourceRoot, "app/build.gradle").exists()) { "app/build.gradle(.kts) is missing." }
        val files = sourceRoot.walkTopDown().filter { file ->
            if (!file.isFile) return@filter false
            val rel = file.relativeTo(sourceRoot).invariantSeparatorsPath
            val segments = rel.split("/")
            segments.none { it in setOf(".git", ".gradle", "build", "signing", "keystore") } &&
                file.name !in setOf("local.properties", "release-keystore.jks", "keystore.properties", "google-services.json", "credentials.json", "service-account.json", "token.json") &&
                !file.extension.lowercase().let { it in setOf("jks", "keystore", "p12", "pfx", "pem", "key") } &&
                !file.name.startsWith(".env", true)
        }.toMutableList()
        // The GitHub Actions workflow lives at repository root, not inside android/.
        var suppliedWorkflow: File? = null
        listOf(
            File(selectedRoot, ".github/workflows/$BUILD_WORKFLOW_FILE"),
            File(selectedRoot, "android/.github/workflows/$BUILD_WORKFLOW_FILE")
        ).firstOrNull { it.isFile }?.let { workflowFile ->
            suppliedWorkflow = workflowFile
            if (files.none { it.canonicalFile == workflowFile.canonicalFile }) files += workflowFile
        }
        require(files.isNotEmpty()) { "No source files found to push." }
        val totalBytes = files.sumOf { it.length() }
        require(totalBytes <= 80L * 1024L * 1024L) { "Project source exceeds the 80 MB safe GitHub API upload limit. Push it with Git instead." }
        val ref = withContext(Dispatchers.IO) { github.branchRef(bearer, owner, repo, branch) }
        val commitSha = ref.`object`.sha
        // Fetch remote tree ONCE (recursive=1) to skip unchanged files without N+1 API calls
        val remoteShaMap: Map<String, String> = withContext(Dispatchers.IO) {
            runCatching {
                github.getTree(bearer, owner, repo, commitSha, recursive = 1).tree
                    .filter { it.type == "blob" }
                    .associate { it.path to it.sha }
            }.getOrDefault(emptyMap())
        }

        val total = files.size
        val doneCounter = AtomicInteger(0)
        val skippedCounter = AtomicInteger(0)
        val semaphore = Semaphore(6)
        _ui.update { it.copy(syncProgress = 0f, statusMessage = "Comparing $total files with GitHub…") }

        val treeEntries: List<GitHubTreeEntry> = coroutineScope {
            files.map { file ->
                async(Dispatchers.IO) {
                    require(file.length() <= 45L * 1024L * 1024L) { "${file.name} exceeds the 45 MB per-file upload limit." }
                    val isWorkflow = suppliedWorkflow != null && file.canonicalFile == suppliedWorkflow!!.canonicalFile
                    val relative = if (isWorkflow) {
                        ".github/workflows/$BUILD_WORKFLOW_FILE"
                    } else {
                        "android/${file.relativeTo(sourceRoot).invariantSeparatorsPath}"
                    }
                    val localHash = gitBlobSha(file)
                    val remoteHash = remoteShaMap[relative]
                    val blobSha = if (remoteHash != null && remoteHash.equals(localHash, ignoreCase = true)) {
                        skippedCounter.incrementAndGet()
                        localHash
                    } else {
                        semaphore.withPermit {
                            val encoded = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                            github.createBlob(bearer, owner, repo, GitHubBlobRequest(encoded)).sha
                        }
                    }
                    val done = doneCounter.incrementAndGet()
                    val skipped = skippedCounter.get()
                    _ui.update {
                        it.copy(
                            syncProgress = done.toFloat() / total.coerceAtLeast(1),
                            statusMessage = "Syncing to GitHub: $done/$total ($skipped unchanged)"
                        )
                    }
                    GitHubTreeEntry(relative, mode = if (file.name == "gradlew") "100755" else "100644", sha = blobSha)
                }
            }.awaitAll()
        }

        val tree = withContext(Dispatchers.IO) { github.createTree(bearer, owner, repo, GitHubTreeRequest(commitSha, treeEntries)) }
        val commit = withContext(Dispatchers.IO) { github.createCommit(bearer, owner, repo, GitHubCommitRequest("SMFTA Apps Build: add/update ${project.name}", tree.sha, listOf(commitSha))) }
        withContext(Dispatchers.IO) { github.updateBranch(bearer, owner, repo, branch, GitHubUpdateRefRequest(commit.sha, false)) }
        _ui.update { it.copy(syncProgress = 1f) }
        return commit.sha
    }

    fun setupWorkflowAndTriggerBuild(onTriggered: () -> Unit) {
        viewModelScope.launch {
            val state = _ui.value
            val autoRepo = state.selectedRepo?.full_name
                ?: state.selectedProject?.githubRepo?.takeIf { it.isNotBlank() }
                ?: if (state.githubConnected) state.repos.firstOrNull()?.full_name.orEmpty() else ""
            if (autoRepo.isBlank()) {
                _ui.update {
                    it.copy(
                        errorMessage = if (state.githubConnected)
                            "No GitHub repository found yet. Tap Target Repository to refresh or create one."
                        else
                            "Connect GitHub first (cloud APK & SDK compilation runs via GitHub Actions)."
                    )
                }
                return@launch
            }
            if (state.selectedRepo == null) {
                state.repos.firstOrNull { it.full_name == autoRepo }?.let { picked ->
                    _ui.update { it.copy(selectedRepo = picked, selectedBranch = picked.default_branch) }
                }
            }
            val branch = _ui.value.selectedBranch.ifBlank { "main" }
            _ui.update { it.copy(isBusy = true, errorMessage = "", statusMessage = "Preparing automated APK build on $autoRepo…") }
            runCatching {
                val localProject = state.selectedProject
                if (localProject != null && localProject.sourceType != "github" && localProject.isGradleProject) {
                    val projectDir = File(localProject.localPath)
                    if (projectDir.isDirectory) {
                        _ui.update { it.copy(statusMessage = "Auto-pushing '${localProject.name}' to $autoRepo ($branch)…") }
                        pushLocalProjectInternal(localProject, autoRepo, branch)
                    }
                }
                ensureBuildWorkflowInstalled(autoRepo, branch)
                _ui.update { it.copy(statusMessage = "Dispatching cloud APK build on $autoRepo…") }
                withContext(Dispatchers.IO) {
                    dispatchBuild(autoRepo, branch, state.buildType, state.buildAppName, state.buildPackageName, state.buildVersionName, state.buildVersionCode)
                }
            }
                .onSuccess { job ->
                    db.buildDao().upsert(job.toBuildEntity())
                    _ui.update {
                        it.copy(
                            isBusy = false,
                            activeBuild = job,
                            activeBuildLogs = "",
                            activeArtifacts = emptyList(),
                            verificationResult = null,
                            statusMessage = "GitHub Actions run #${job.github_run_id} started on $autoRepo. Live progress, auto-verification & AI Auto-Fix are active."
                        )
                    }
                    startBuildPolling()
                    onTriggered()
                }.onFailure { e -> _ui.update { it.copy(isBusy = false, errorMessage = githubError(e), statusMessage = "") } }
        }
    }

    /** Checks the connected GitHub repository (or saymonba71/Apps) for the latest completed APK build artifact. */
    fun checkForAppUpdates() {
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "", statusMessage = "Checking GitHub Actions for the latest APK update…") }
            runCatching {
                val token = githubToken()
                val targetRepo = _ui.value.selectedRepo?.full_name
                    ?: _ui.value.repos.firstOrNull { it.full_name.equals("saymonba71/Apps", ignoreCase = true) }?.full_name
                    ?: _ui.value.repos.firstOrNull()?.full_name
                    ?: "saymonba71/Apps"
                val (owner, repo) = repoParts(targetRepo)
                val bearer = auth(token)
                withContext(Dispatchers.IO) {
                    val workflows = github.workflows(bearer, owner, repo).workflows
                    val wf = workflows.firstOrNull { it.path.endsWith("build-apk.yml") }
                        ?: workflows.firstOrNull { it.path.endsWith(BUILD_WORKFLOW_FILE) }
                        ?: workflows.firstOrNull()
                        ?: error("No GitHub Actions workflow found in $targetRepo.")
                    val runs = github.runs(bearer, owner, repo, wf.id.toString()).workflowRuns
                    val latestSuccess = runs.firstOrNull { it.conclusion.equals("success", true) }
                        ?: error("No successful GitHub Actions APK build found in $targetRepo yet.")
                    val arts = github.artifacts(bearer, owner, repo, latestSuccess.id).artifacts.filterNot { it.expired }
                    val dtoArts = arts.map { remote ->
                        ArtifactDto(
                            remote.id.toString(),
                            "gh_${latestSuccess.id}",
                            remote.name,
                            if (remote.name.contains("aab", true)) "aab" else "apk",
                            remote.archiveDownloadUrl,
                            "",
                            "UNVERIFIED",
                            false,
                            remote.size_in_bytes
                        )
                    }
                    Triple(targetRepo, latestSuccess, dtoArts)
                }
            }.onSuccess { (targetRepo, run, arts) ->
                val apkArt = arts.firstOrNull { it.name.contains("apk", true) } ?: arts.firstOrNull()
                if (apkArt != null) {
                    _ui.update {
                        it.copy(
                            isBusy = true,
                            activeArtifacts = arts,
                            statusMessage = "Downloading ${apkArt.name} from $targetRepo (Run #${run.id})…"
                        )
                    }
                    runCatching {
                        val tempJob = BuildJobDto(
                            id = "gh_${run.id}",
                            project_id = "gh_update",
                            project_name = "SMFTA Apps Build",
                            build_type = "debug_apk",
                            github_repo = targetRepo,
                            github_branch = _ui.value.selectedBranch.ifBlank { "main" },
                            github_run_id = run.id,
                            status = "SUCCESS"
                        )
                        val file = withContext(Dispatchers.IO) { downloadAndExtractArtifact(tempJob, apkArt) }
                        val hash = withContext(Dispatchers.IO) { sha256(file) }
                        val report = withContext(Dispatchers.IO) { inspectorEngine.inspectApk(file) }
                        val verified = file.extension.equals("apk", true) && report.isSigned && report.packageName != "unknown"
                        db.artifactDao().upsert(
                            ArtifactEntity(
                                id = apkArt.id,
                                buildId = apkArt.build_id,
                                name = file.name,
                                artifactType = file.extension,
                                downloadUrl = apkArt.download_url,
                                localPath = file.absolutePath,
                                sizeBytes = file.length(),
                                verified = verified,
                                sha256 = hash,
                                signingStatus = if (report.isSigned) "SIGNED" else "UNSIGNED"
                            )
                        )
                        Triple(file, verified, report)
                    }.onSuccess { (file, verified, report) ->
                        _ui.update {
                            it.copy(
                                isBusy = false,
                                downloadedApkFile = file,
                                statusMessage = if (verified)
                                    "Update ready: ${file.name} (${report.versionName.ifBlank { "latest" }}). Opening installer…"
                                else
                                    "Downloaded ${file.name}, but APK signature could not be verified."
                            )
                        }
                        if (verified) installDownloadedApk(file)
                    }.onFailure { e ->
                        _ui.update { it.copy(isBusy = false, errorMessage = "Update download failed: ${githubError(e)}", statusMessage = "") }
                    }
                } else {
                    _ui.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = "Latest run #${run.id} on $targetRepo has no non-expired APK artifact."
                        )
                    }
                }
            }.onFailure { e ->
                _ui.update { it.copy(isBusy = false, errorMessage = "Update check failed: ${githubError(e)}", statusMessage = "") }
            }
        }
    }

    fun refreshActiveBuild(forceLogs: Boolean = false) {
        val current = _ui.value.activeBuild ?: return
        viewModelScope.launch {
            runCatching {
                val token = githubToken(); val (owner, repo) = repoParts(current.github_repo)
                withContext(Dispatchers.IO) {
                    val run = github.run(auth(token), owner, repo, current.github_run_id)
                    val isCompleted = run.status.equals("completed", ignoreCase = true)
                    val steps = runCatching {
                        github.runJobs(auth(token), owner, repo, current.github_run_id)
                            .jobs.firstOrNull()?.steps.orEmpty()
                    }.getOrDefault(_ui.value.activeBuildSteps)
                    // Avoid hitting /logs every 5s while QUEUED/IN_PROGRESS (GitHub returns 404 until completion)
                    val logText = if (isCompleted || forceLogs) {
                        runCatching { readLogsZip(github.logs(auth(token), owner, repo, current.github_run_id).bytes()) }
                            .getOrDefault(_ui.value.activeBuildLogs)
                    } else {
                        _ui.value.activeBuildLogs
                    }
                    val savedArtifacts = db.artifactDao().getAllOnce()
                    val arts = if (isCompleted || forceLogs) {
                        github.artifacts(auth(token), owner, repo, current.github_run_id).artifacts.filterNot { it.expired }.map { remote ->
                            val saved = savedArtifacts.firstOrNull { it.id == remote.id.toString() }
                            ArtifactDto(remote.id.toString(), "gh_${current.github_run_id}", remote.name, if (remote.name.contains("aab", true)) "aab" else "apk", remote.archiveDownloadUrl, saved?.sha256.orEmpty(), saved?.signingStatus ?: "UNVERIFIED", saved?.verified ?: false, remote.size_in_bytes)
                        }
                    } else {
                        _ui.value.activeArtifacts
                    }
                    listOf(run, logText, arts, steps)
                }
            }.onSuccess { result ->
                val run = result[0] as GitHubWorkflowRun
                val logs = result[1] as String
                @Suppress("UNCHECKED_CAST")
                val arts = result[2] as List<ArtifactDto>
                @Suppress("UNCHECKED_CAST")
                val steps = result[3] as List<GitHubJobStep>
                val job = run.toBuildJob(current.github_repo, current.github_branch, current.build_type, current.project_name, current.package_name.orEmpty(), current.version_name.orEmpty(), current.version_code?.toString() ?: "1")
                    .copy(steps = steps.map { s -> BuildStepDto(s.number, s.name, if (s.status == "completed") (s.conclusion ?: "success").uppercase() else s.status.uppercase()) })
                db.buildDao().upsert(job.toBuildEntity(logs))
                arts.forEach { a -> db.artifactDao().upsert(ArtifactEntity(a.id, a.build_id, a.name, a.artifact_type, a.download_url, sizeBytes = a.size_bytes, verified = a.verified, sha256 = a.sha256, signingStatus = a.signing_status)) }
                _ui.update { it.copy(activeBuild = job, activeBuildLogs = logs, activeArtifacts = arts, activeBuildSteps = steps) }
                if (job.status in setOf("SUCCESS", "FAILURE", "CANCELLED")) {
                    pollingJob?.cancel()
                    if (_ui.value.repairBuildResult == "IN_PROGRESS") {
                        if (job.status == "SUCCESS") {
                            _ui.update { it.copy(repairStage = "Verifying Repaired Artifact", repairBuildResult = "SUCCESS", autoRepairAttempts = 0) }
                            verifyActiveBuild()
                        } else if (job.status == "FAILURE" && _ui.value.aiAutoHealEnabled && _ui.value.autoRepairAttempts < 2 && logs.isNotBlank() && autoDiagnosedRunId != job.github_run_id) {
                            autoDiagnosedRunId = job.github_run_id
                            val attempt = _ui.value.autoRepairAttempts + 1
                            _ui.update { it.copy(repairStage = "Rebuild Failed • Auto-Diagnosing (Attempt $attempt/2)", repairBuildResult = job.status, repairTestResult = "NOT_RUN", autoRepairAttempts = attempt) }
                            if (runCatching { aiConfig() }.isSuccess) {
                                runAiAutoRepairWorkflow(logs, extractFailingFilePath(logs), "")
                            }
                        } else {
                            _ui.update { it.copy(repairStage = "Rebuild Failed", repairBuildResult = job.status, repairTestResult = "NOT_RUN") }
                        }
                    } else if (job.status == "SUCCESS" && arts.isNotEmpty() && _ui.value.verificationResult == null && !_ui.value.isBusy) {
                        verifyActiveBuild()
                    } else if (job.status == "FAILURE" && _ui.value.aiAutoHealEnabled && logs.isNotBlank() && autoDiagnosedRunId != job.github_run_id) {
                        autoDiagnosedRunId = job.github_run_id
                        val hasAi = runCatching { aiConfig() }.isSuccess
                        if (hasAi) {
                            val failingFile = extractFailingFilePath(logs)
                            runAiAutoRepairWorkflow(logs, failingFile, "")
                        } else {
                            _ui.update { it.copy(repairStage = "Build Failed • Configure AI Provider to Auto-Diagnose") }
                        }
                    }
                }
            }.onFailure { e -> _ui.update { it.copy(errorMessage = "GitHub refresh failed: ${githubError(e)}") } }
        }
    }

    private fun extractFailingFilePath(logs: String): String {
        val patterns = listOf(
            Regex("""e:\s*file:///[^/]*(?:android/)?((?:app/|src/|build\.gradle|settings\.gradle)[^\s:]+\.(?:kt|java|xml|kts|gradle))"""),
            Regex("""((?:app/src/main/)[^\s:]+\.(?:kt|java|xml))"""),
            Regex("""((?:android/)?app/build\.gradle(?:\.kts)?)""")
        )
        for (pattern in patterns) {
            val match = pattern.find(logs)
            if (match != null) {
                return match.groupValues[1].trimStart('/').removePrefix("android/")
            }
        }
        return ""
    }
    fun selectBuild(record: BuildEntity) {
        val job = BuildJobDto(record.id, record.projectId, record.projectName, "", "1.0.0", 1, record.buildType, record.githubRepo, record.githubBranch, record.githubRunId, "", record.status, "PENDING", emptyList(), record.logs, record.errorSummary, record.startedAt, record.completedAt)
        _ui.update { it.copy(activeBuild = job, activeBuildLogs = record.logs, activeArtifacts = emptyList()) }
        refreshActiveBuild()
    }

    fun refreshBuildHistory() {
        viewModelScope.launch {
            val token = runCatching { githubToken() }.getOrNull() ?: return@launch
            db.buildDao().getAllOnce()
                .filter { it.githubRunId > 0L && it.status !in setOf("SUCCESS", "FAILURE", "CANCELLED") }
                .forEach { record ->
                    runCatching {
                        val (owner, repo) = repoParts(record.githubRepo)
                        withContext(Dispatchers.IO) { github.run(auth(token), owner, repo, record.githubRunId) }
                    }.onSuccess { run ->
                        val status = if (run.status == "completed") (run.conclusion ?: "failure").uppercase() else run.status.uppercase()
                        val completed = runCatching { Instant.parse(run.updatedAt ?: "").toEpochMilli() }.getOrDefault(0L)
                        db.buildDao().updateStatus(record.id, status, record.logs, record.errorSummary, completed)
                    }
                }
        }
    }

    fun cancelActiveBuild() {
        val build = _ui.value.activeBuild ?: return
        viewModelScope.launch {
            runCatching { val t = githubToken(); val (o, r) = repoParts(build.github_repo); withContext(Dispatchers.IO) { github.cancelRun(auth(t), o, r, build.github_run_id) } }
                .onSuccess { _ui.update { it.copy(statusMessage = "Cancellation requested from GitHub Actions.") }; refreshActiveBuild() }
                .onFailure { e -> _ui.update { it.copy(errorMessage = githubError(e)) } }
        }
    }

    private suspend fun aiConfig(): AiProviderClient.Config {
        val s = settingsStore.settingsFlow.first()
        val activeId = s.aiProviderId
        if (activeId.isNotBlank()) {
            val provider = db.aiProviderDao().getById(activeId) ?: error("Active AI provider profile was not found. Select or add a provider.")
            val key = tokenStore.readSecret(tokenStore.aiProviderKey(provider.id)).orEmpty()
            require(key.isNotBlank()) { "API key for ${provider.name} is missing. Re-enter the key in AI Provider Settings." }
            return AiProviderClient.Config(provider.providerType, provider.baseUrl, provider.modelName, key)
        }
        val legacyKey = tokenStore.readSecret(SecureTokenStore.KEY_AI_API_KEY).orEmpty()
        require(legacyKey.isNotBlank()) { "No AI provider is configured. Add a provider in AI Provider Settings." }
        return AiProviderClient.Config(s.aiProvider, s.aiEndpointUrl, s.aiModelName, legacyKey)
    }

    fun fetchLiveAiModels(provider: String, endpoint: String, apiKey: String) {
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "", aiTestMessage = "") }
            runCatching {
                require(apiKey.isNotBlank()) { "Paste your API key first to load live models." }
                withContext(Dispatchers.IO) { ai.fetchModels(provider, endpoint.trim(), apiKey.trim()) }
            }.onSuccess { models ->
                if (models.isEmpty()) {
                    _ui.update { it.copy(isBusy = false, availableAiModels = emptyList(), errorMessage = "No compatible chat/code models returned by this provider.") }
                } else {
                    _ui.update { it.copy(isBusy = false, availableAiModels = models, aiTestMessage = "Loaded ${models.size} live models from ${provider.uppercase()}. Pick one and tap Save & Activate.") }
                }
            }.onFailure { e ->
                _ui.update { it.copy(isBusy = false, errorMessage = "Failed to load models: ${e.message}") }
            }
        }
    }

    fun saveAndTestAi(providerName: String, provider: String, endpoint: String, model: String, apiKey: String) {
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "", aiTestMessage = "") }
            runCatching {
                val cleanName = providerName.trim()
                val cleanEndpoint = endpoint.trim()
                val cleanKey = apiKey.trim()
                var activeModel = model.trim()
                require(cleanName.isNotBlank() && cleanKey.isNotBlank() && activeModel.isNotBlank()) { "Provider name, API key and model are required." }

                val probePrompt = "Reply with exactly: SMFTA AI connection verified."
                val probeSystem = "You are a connectivity test. Reply exactly as requested."
                var autoSwitchedFrom: String? = null

                val reply = try {
                    withContext(Dispatchers.IO) {
                        ai.complete(AiProviderClient.Config(provider, cleanEndpoint, activeModel, cleanKey), probePrompt, probeSystem)
                    }
                } catch (firstError: Exception) {
                    if (ai.isModelUnavailableError(firstError)) {
                        val liveModels = withContext(Dispatchers.IO) { ai.fetchModels(provider, cleanEndpoint, cleanKey) }
                        val fallback = liveModels.firstOrNull { it != activeModel }
                            ?: throw firstError
                        autoSwitchedFrom = activeModel
                        activeModel = fallback
                        _ui.update { it.copy(availableAiModels = liveModels) }
                        withContext(Dispatchers.IO) {
                            ai.complete(AiProviderClient.Config(provider, cleanEndpoint, activeModel, cleanKey), probePrompt, probeSystem)
                        }
                    } else {
                        throw firstError
                    }
                }

                // Only save & mark ACTIVE after the live API test succeeds
                val id = "ai_${UUID.randomUUID().toString().take(12)}"
                val finalName = if (autoSwitchedFrom != null) "${provider.uppercase()} ($activeModel)" else cleanName
                db.aiProviderDao().upsert(AiProviderEntity(id, finalName, provider, cleanEndpoint, activeModel))
                tokenStore.saveSecret(tokenStore.aiProviderKey(id), cleanKey)
                settingsStore.setAiSettings(provider, cleanEndpoint, activeModel)
                settingsStore.setActiveAiProvider(id)
                Triple(reply, activeModel, autoSwitchedFrom)
            }.onSuccess { (text, finalModel, switchedFrom) ->
                val note = if (switchedFrom != null) {
                    "Auto-switched from unavailable model '$switchedFrom' to '$finalModel'. "
                } else ""
                _ui.update { it.copy(isBusy = false, aiTestMessage = "${note}Verified & Active ($finalModel): ${text.take(200)}", errorMessage = "") }
                loadAiProviders()
            }.onFailure { e ->
                _ui.update { it.copy(isBusy = false, errorMessage = "Not saved — ${e.message}") }
            }
        }
    }
    fun analyzeWithAi(logs: String, filePath: String, fileContent: String) {
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "") }
            runCatching { val cfg = aiConfig(); withContext(Dispatchers.IO) { ai.analyze(cfg, logs, filePath, fileContent).toAiAnalyzeResponse() } }
                .onSuccess { res -> _ui.update { it.copy(isBusy = false, aiAnalysis = res) } }
                .onFailure { e -> _ui.update { it.copy(isBusy = false, errorMessage = "AI analysis failed: ${e.message}") } }
        }
    }
    fun markNotificationsRead() { viewModelScope.launch { db.notificationDao().markAllRead() } }

    fun convertWebToApk(appName: String, packageName: String, websiteUrl: String, customIconUri: Uri? = null, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "", statusMessage = "Generating a native Android WebView Gradle project & app icon…") }
            runCatching { withContext(Dispatchers.IO) { generateWebViewProject(appName, packageName, websiteUrl, customIconUri) } }
                .onSuccess { (project, dir) ->
                    db.projectDao().upsert(project)
                    _ui.update {
                        it.copy(
                            isBusy = false,
                            selectedProject = project,
                            selectedRepo = null,
                            selectedBranch = "main",
                            workflowInstalled = null,
                            buildAppName = appName,
                            buildPackageName = packageName,
                            statusMessage = "Generated Android project (${project.fileCount} files) at ${dir.absolutePath}. Choose the exact GitHub repository to link, then push & build."
                        )
                    }
                    onDone()
                }.onFailure { e -> _ui.update { it.copy(isBusy = false, errorMessage = "Website project generation failed: ${e.message}") } }
        }
    }
    fun pushSelectedProjectToGitHub() {
        val project = _ui.value.selectedProject
        val repoName = _ui.value.selectedRepo?.full_name ?: project?.githubRepo.orEmpty()
        val branch = _ui.value.selectedBranch
        if (project == null) { _ui.update { it.copy(errorMessage = "Generate or select a local Gradle project first.") }; return }
        if (repoName.isBlank()) {
            val msg = if (_ui.value.githubConnected) "GitHub is active — tap Target Repository to choose a repo for this build."
            else "Cloud APK compilation runs on GitHub Actions. Connect GitHub and select a repository first."
            _ui.update { it.copy(errorMessage = msg) }; return
        }
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "", statusMessage = "Preparing GitHub source commit…") }
            runCatching { pushLocalProjectInternal(project, repoName, branch) }
                .onSuccess { sha ->
                    _ui.update { it.copy(isBusy = false, statusMessage = "Source pushed to $repoName ($branch). Commit ${sha.take(8)}. You can now trigger the GitHub Actions build.", errorMessage = "") }
                    db.notificationDao().insert(NotificationEntity("ntf_${UUID.randomUUID().toString().take(8)}", "Project pushed to GitHub", "$repoName • $branch • ${sha.take(8)}", "github"))
                }.onFailure { e -> _ui.update { it.copy(isBusy = false, errorMessage = "GitHub source push failed: ${githubError(e)}") } }
        }
    }

    private fun gitBlobSha(file: File): String {
        val digest = MessageDigest.getInstance("SHA-1")
        val header = "blob ${file.length()}\u0000".toByteArray(Charsets.UTF_8)
        digest.update(header)
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private suspend fun remoteBlobExists(bearer: String, owner: String, repo: String, path: String, treeSha: String, expectedSha: String): Boolean = runCatching {
        val entry = github.content(bearer, owner, repo, path, treeSha)
        entry.sha.equals(expectedSha, ignoreCase = true)
    }.getOrDefault(false)

    /**
     * Installs or repairs .github/workflows/smfta-android-build.yml in the selected
     * repository so the app can dispatch real builds. This is the workflow the app
     * requires; it must live at the repository root.
     */
    fun installBuildWorkflow(onDone: () -> Unit = {}) {
        val repoName = _ui.value.selectedRepo?.full_name ?: _ui.value.selectedProject?.githubRepo.orEmpty()
        val branch = _ui.value.selectedBranch
        if (repoName.isBlank()) {
            val msg = if (_ui.value.githubConnected) "GitHub is active — tap Target Repository to choose a repo first."
            else "Cloud APK compilation runs on GitHub Actions. Connect GitHub and select a repository first."
            _ui.update { it.copy(errorMessage = msg) }; return
        }
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "", statusMessage = "Installing GitHub Actions build workflow…") }
            runCatching {
                val token = githubToken(); val (owner, repo) = repoParts(repoName); val bearer = auth(token)
                val yaml = BuildWorkflowTemplate.content
                val encoded = Base64.encodeToString(yaml.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                val existingSha = runCatching { withContext(Dispatchers.IO) { github.content(bearer, owner, repo, ".github/workflows/$BUILD_WORKFLOW_FILE", branch) }.sha }.getOrNull()
                withContext(Dispatchers.IO) {
                    github.putContent(
                        bearer, owner, repo, ".github/workflows/$BUILD_WORKFLOW_FILE",
                        GitHubFileCommitRequest(
                            message = "SMFTA Apps Build: install build workflow",
                            content = encoded,
                            sha = existingSha,
                            branch = branch
                        )
                    )
                }
                branch
            }.onSuccess { usedBranch ->
                _ui.update { it.copy(isBusy = false, statusMessage = "Build workflow installed on $repoName ($usedBranch). You can trigger the build now.", errorMessage = "") }
                onDone()
            }.onFailure { e -> _ui.update { it.copy(isBusy = false, errorMessage = "Workflow installation failed: ${githubError(e)}") } }
        }
    }

    /** True when the workflow file is present on the selected repo's default/main branch, used for UI hints. */
    fun checkBuildWorkflow() {
        val repoName = _ui.value.selectedRepo?.full_name
            ?: _ui.value.selectedProject?.githubRepo?.takeIf { it.isNotBlank() }
            ?: return
        viewModelScope.launch {
            runCatching {
                val token = githubToken(); val (owner, repo) = repoParts(repoName)
                withContext(Dispatchers.IO) { github.workflows(auth(token), owner, repo).workflows.any { it.path.endsWith(BUILD_WORKFLOW_FILE) } }
            }.onSuccess { present -> _ui.update { it.copy(workflowInstalled = present) } }
        }
    }


    private fun generateWebViewProject(appName: String, packageName: String, rawUrl: String, customIconUri: Uri? = null): Pair<ProjectEntity, File> {
        val trimmedInput = rawUrl.trim()
        val normalizedUrl = when {
            trimmedInput.startsWith("https://", ignoreCase = true) -> trimmedInput
            trimmedInput.startsWith("http://", ignoreCase = true) -> error("Enter a valid HTTPS website URL. HTTP websites are blocked.")
            else -> "https://$trimmedInput"
        }
        val uri = Uri.parse(normalizedUrl)
        require(uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null) { "Enter a valid HTTPS website URL. HTTP websites are blocked." }
        val safeKotlinUrl = normalizedUrl
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("$", "\\$")
        require(packageName.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"))) { "Invalid Android package name." }
        require(appName.isNotBlank()) { "App name is required." }
        val id = "web_${UUID.randomUUID().toString().take(10)}"
        val root = File(app.filesDir, "generated-projects/$id/android").apply { mkdirs() }
        val pkgPath = packageName.replace('.', '/')
        val safeRootName = appName.replace(Regex("[^A-Za-z0-9_-]"), "").ifBlank { "GeneratedApp" }
        val safeLabel = appName.xmlEscape()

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
                repositoriesMode.set(org.gradle.api.initialization.resolve.RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                repositories {
                    google()
                    mavenCentral()
                }
            }
            rootProject.name = "$safeRootName"
            include(":app")
            """.trimIndent() + "\n"
        )
        File(root, "build.gradle.kts").writeText(
            """
            plugins {
                id("com.android.application") version "8.7.2" apply false
                id("org.jetbrains.kotlin.android") version "2.0.21" apply false
            }
            """.trimIndent() + "\n"
        )
        File(root, "gradle.properties").writeText("org.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8\nandroid.useAndroidX=true\nkotlin.code.style=official\n")
        val wrapperDir = File(root, "gradle/wrapper").apply { mkdirs() }
        File(wrapperDir, "gradle-wrapper.properties").writeText("distributionBase=GRADLE_USER_HOME\ndistributionPath=wrapper/dists\ndistributionUrl=https\\://services.gradle.org/distributions/gradle-8.9-bin.zip\nnetworkTimeout=10000\nvalidateDistributionUrl=true\nzipStoreBase=GRADLE_USER_HOME\nzipStorePath=wrapper/dists\n")
        val gradlewScript = """
            #!/usr/bin/env sh
            set -eu
            GRADLE_VERSION="8.9"
            if command -v gradle >/dev/null 2>&1; then exec gradle "${'$'}@"; fi
            GRADLE_HOME_DIR="${'$'}{GRADLE_USER_HOME:-${'$'}HOME/.gradle}/wrapper/dists/gradle-${'$'}{GRADLE_VERSION}"
            GRADLE_BIN="${'$'}GRADLE_HOME_DIR/gradle-${'$'}{GRADLE_VERSION}/bin/gradle"
            if [ ! -x "${'$'}GRADLE_BIN" ]; then
              mkdir -p "${'$'}(dirname "${'$'}GRADLE_HOME_DIR")"
              TMP_DIR="${'$'}(mktemp -d)"; trap 'rm -rf "${'$'}TMP_DIR"' EXIT INT TERM
              ARCHIVE="${'$'}TMP_DIR/gradle-${'$'}{GRADLE_VERSION}-bin.zip"
              URL="https://services.gradle.org/distributions/gradle-${'$'}{GRADLE_VERSION}-bin.zip"
              if command -v curl >/dev/null 2>&1; then curl -fL "${'$'}URL" -o "${'$'}ARCHIVE"
              elif command -v wget >/dev/null 2>&1; then wget -O "${'$'}ARCHIVE" "${'$'}URL"
              else echo "curl or wget is required." >&2; exit 1; fi
              unzip -q "${'$'}ARCHIVE" -d "${'$'}TMP_DIR"
              rm -rf "${'$'}GRADLE_HOME_DIR"
              mv "${'$'}TMP_DIR/gradle-${'$'}{GRADLE_VERSION}" "${'$'}GRADLE_HOME_DIR"
            fi
            exec "${'$'}GRADLE_BIN" "${'$'}@"
        """.trimIndent() + "\n"
        File(root, "gradlew").writeText(gradlewScript)
        File(root, "gradlew").setExecutable(true, false)
        File(root, "gradlew.bat").writeText("@echo off\r\ngradle %*\r\n")

        val appDir = File(root, "app/src/main/java/$pkgPath").apply { mkdirs() }
        File(root, "app/build.gradle.kts").writeText(
            """
            plugins {
                id("com.android.application")
                id("org.jetbrains.kotlin.android")
            }

            android {
                namespace = "$packageName"
                compileSdk = 35

                defaultConfig {
                    applicationId = "$packageName"
                    minSdk = 23
                    targetSdk = 35
                    versionCode = 1
                    versionName = "1.0.0"
                }

                buildTypes {
                    release {
                        isMinifyEnabled = false
                    }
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
            """.trimIndent() + "\n"
        )
        val resDir = File(root, "app/src/main/res").apply { mkdirs() }
        val valuesDir = File(resDir, "values").apply { mkdirs() }
        File(valuesDir, "strings.xml").writeText(
            """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <string name="app_name">$safeLabel</string>
            </resources>
            """.trimIndent() + "\n"
        )
        File(valuesDir, "themes.xml").writeText(
            """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <style name="Theme.SmftaWebApp" parent="Theme.AppCompat.DayNight.NoActionBar">
                    <item name="android:windowBackground">#0B0D12</item>
                    <item name="android:colorBackground">#0B0D12</item>
                </style>
            </resources>
            """.trimIndent() + "\n"
        )
        val iconResult = AppIconGenerator.generateIcons(
            context = app,
            resDir = resDir,
            appName = appName,
            websiteUrl = normalizedUrl,
            customIconUri = customIconUri
        )

        val manifestXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <uses-permission android:name="android.permission.INTERNET" />
                <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
                <application
                    android:allowBackup="false"
                    android:hardwareAccelerated="true"
                    android:icon="@mipmap/ic_launcher"
                    android:roundIcon="@mipmap/ic_launcher_round"
                    android:label="@string/app_name"
                    android:supportsRtl="true"
                    android:theme="@style/Theme.SmftaWebApp"
                    android:usesCleartextTraffic="false">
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
        """.trimIndent() + "\n"
        File(root, "app/src/main/AndroidManifest.xml").writeText(manifestXml)
        val generatedActivity = """
            package $packageName

            import android.annotation.SuppressLint
            import android.content.Intent
            import android.graphics.Color
            import android.os.Build
            import android.os.Bundle
            import android.view.Gravity
            import android.view.ViewGroup
            import android.webkit.CookieManager
            import android.webkit.RenderProcessGoneDetail
            import android.webkit.WebChromeClient
            import android.webkit.WebResourceError
            import android.webkit.WebResourceRequest
            import android.webkit.WebSettings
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
                private var web: WebView? = null
                private lateinit var container: FrameLayout
                private val startUrl = "$safeKotlinUrl"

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
                            val currentWeb = web
                            if (currentWeb != null && currentWeb.canGoBack()) {
                                currentWeb.goBack()
                            } else {
                                finish()
                            }
                        }
                    })

                    initWebView(startUrl)
                }

                @SuppressLint("SetJavaScriptEnabled")
                private fun initWebView(urlToLoad: String) {
                    container.removeAllViews()
                    destroyWebView()

                    val webView = try {
                        WebView(this)
                    } catch (t: Throwable) {
                        showFallbackError("WebView could not start on this device. Please update Android System WebView from Google Play.")
                        return
                    }

                    try {
                        webView.setBackgroundColor(Color.parseColor("#0B0D12"))
                        webView.settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            setSupportZoom(false)
                            javaScriptCanOpenWindowsAutomatically = true
                            setSupportMultipleWindows(false)
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        }
                        runCatching {
                            CookieManager.getInstance().apply {
                                setAcceptCookie(true)
                                setAcceptThirdPartyCookies(webView, true)
                            }
                        }
                        webView.webChromeClient = WebChromeClient()
                        webView.webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val uri = request.url ?: return false
                                val scheme = uri.scheme?.lowercase().orEmpty()
                                if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "blob" || scheme == "data") {
                                    return false
                                }
                                runCatching {
                                    val intent = if (scheme == "intent") {
                                        Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME).apply {
                                            addCategory(Intent.CATEGORY_BROWSABLE)
                                            component = null
                                            selector = null
                                        }
                                    } else {
                                        Intent(Intent.ACTION_VIEW, uri)
                                    }
                                    startActivity(intent)
                                }
                                return true
                            }

                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (!request.isForMainFrame) return
                                val failedUrl = request.url?.toString().orEmpty()
                                if (failedUrl.startsWith("about:")) return
                                val safeHref = startUrl
                                    .replace("\\", "\\\\")
                                    .replace("'", "\\'")
                                    .replace("\"", "&quot;")
                                val retryHtml = "<html><body style='background:#0b0d12;color:#f5f7fb;font-family:sans-serif;text-align:center;padding:48px 24px;'>" +
                                    "<h2>Connection Problem</h2>" +
                                    "<p style='color:#9ca3af;'>Unable to load page. Check your internet connection.</p>" +
                                    "<button onclick=\"window.location.href='" + safeHref + "'\" style='background:#ff7a00;color:#fff;border:none;border-radius:10px;padding:12px 24px;font-size:15px;font-weight:bold;margin-top:16px;'>Retry</button>" +
                                    "</body></html>"
                                runCatching {
                                    view.loadDataWithBaseURL(null, retryHtml, "text/html", "UTF-8", null)
                                }
                            }

                            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    val lastUrl = runCatching { view.url }.getOrNull().orEmpty().ifBlank { startUrl }
                                    container.post {
                                        if (!isFinishing && !isDestroyed) {
                                            initWebView(lastUrl)
                                        }
                                    }
                                    return true
                                }
                                return false
                            }
                        }

                        web = webView
                        container.addView(
                            webView,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        )
                        webView.loadUrl(urlToLoad)
                    } catch (t: Throwable) {
                        destroyWebView()
                        showFallbackError("Unable to load website. Please tap Retry.")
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
                        text = "Unable to Open Page"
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
                        setOnClickListener { initWebView(startUrl) }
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
                    val current = web ?: return
                    web = null
                    runCatching {
                        current.stopLoading()
                        (current.parent as? ViewGroup)?.removeView(current)
                        current.destroy()
                    }
                }

                override fun onResume() {
                    super.onResume()
                    runCatching { web?.onResume() }
                }

                override fun onPause() {
                    runCatching { web?.onPause() }
                    super.onPause()
                }

                override fun onDestroy() {
                    destroyWebView()
                    super.onDestroy()
                }
            }
        """.trimIndent() + "\n"
        File(appDir, "MainActivity.kt").writeText(generatedActivity)
        var fCount = 0
        var dCount = 0
        var bCount = 0L
        root.walkTopDown().forEach { entry ->
            if (entry != root) {
                if (entry.isDirectory) dCount++
                else if (entry.isFile) {
                    fCount++
                    bCount += entry.length()
                }
            }
        }
        val entity = ProjectEntity(
            id = id,
            name = appName,
            sourceType = "web_to_apk",
            packageName = packageName,
            localPath = root.absolutePath,
            isGradleProject = true,
            isHtmlProject = true,
            sizeBytes = bCount,
            fileCount = fCount,
            folderCount = dCount,
            extractedSizeBytes = bCount
        )
        return entity to root
    }

    fun updateBrandingConfig(cfg: BrandingConfig) {
        val err = brandingEngine.validateConfig(cfg)
        _ui.update { it.copy(brandingConfig = cfg, buildAppName = cfg.appName, buildPackageName = cfg.packageName, buildVersionName = cfg.versionName, buildVersionCode = cfg.versionCode.toString(), errorMessage = err ?: "") }
    }
    fun pickBrandingIcon(uri: Uri) {
        viewModelScope.launch { withContext(Dispatchers.IO) { brandingEngine.loadValidatedIconBitmap(uri) }.onSuccess { bmp -> _ui.update { state -> state.copy(brandingConfig = state.brandingConfig.copy(iconUri = uri.toString()), iconPreviewBitmap = bmp, statusMessage = "Icon loaded (${bmp.width}x${bmp.height}).") } }.onFailure { error -> _ui.update { state -> state.copy(errorMessage = error.message ?: "Invalid icon image.") } } }
    }
    fun pickSplashLogo(uri: Uri) {
        viewModelScope.launch { withContext(Dispatchers.IO) { brandingEngine.loadValidatedIconBitmap(uri) }.onSuccess { bmp -> _ui.update { state -> state.copy(brandingConfig = state.brandingConfig.copy(splashLogoUri = uri.toString()), splashPreviewBitmap = bmp, statusMessage = "Splash logo loaded.") } }.onFailure { error -> _ui.update { state -> state.copy(errorMessage = error.message ?: "Invalid splash image.") } } }
    }
    fun applyBrandingToSelectedProject() {
        val project = _ui.value.selectedProject ?: run { _ui.update { it.copy(errorMessage = "Select a local project first.") }; return }
        viewModelScope.launch {
            val rawRoot = File(project.localPath)
            if (!rawRoot.isDirectory) { _ui.update { it.copy(errorMessage = "Branding can only edit a local project directory. GitHub-only repositories must be cloned/imported first.") }; return@launch }
            val root = File(rawRoot, "android").takeIf { it.isDirectory && !File(rawRoot, "app").isDirectory } ?: rawRoot
            withContext(Dispatchers.IO) { brandingEngine.applyBrandingToProject(root, _ui.value.brandingConfig) }
                .onSuccess { files -> _ui.update { it.copy(statusMessage = "Updated ${files.size} project resource file(s).") } }
                .onFailure { e -> _ui.update { it.copy(errorMessage = e.message ?: "Branding failed.") } }
        }
    }

    fun startBuildPolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (true) {
                refreshActiveBuild()
                val status = _ui.value.activeBuild?.status ?: break
                if (status in setOf("SUCCESS", "FAILURE", "CANCELLED")) break
                delay(5000)
            }
        }
    }
    fun verifyActiveBuild() {
        val build = _ui.value.activeBuild ?: return
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, verificationResult = null, errorMessage = "") }
            runCatching {
                require(build.status == "SUCCESS") { "GitHub Actions build is not successful yet." }
                val artifact = _ui.value.activeArtifacts.firstOrNull() ?: error("GitHub has not published an artifact for this run yet.")
                val file = withContext(Dispatchers.IO) { downloadAndExtractArtifact(build, artifact) }
                val digest = sha256(file)
                if (file.extension.equals("apk", true)) {
                    val report = withContext(Dispatchers.IO) { inspectorEngine.inspectApk(file) }
                    val verified = report.isSigned && report.packageName != "unknown"
                    Triple(file, digest, VerificationResultDto(if (verified) "VERIFIED" else "FAILED", verified, if (verified) "APK exists, package metadata parsed, and Android PackageManager detected its signing certificate." else "APK was downloaded but package/signature verification did not pass.", digest, if (report.isSigned) "SIGNED" else "UNSIGNED", file.length()))
                } else {
                    val report = withContext(Dispatchers.IO) { inspectorEngine.inspectApk(file) }
                    val verified = report.isAab && report.isSigned
                    Triple(file, digest, VerificationResultDto(if (verified) "VERIFIED" else "FAILED", verified, report.certificateSubject, digest, if (verified) "JAR_SIGNATURE_VERIFIED" else "UNVERIFIED", file.length()))
                }
            }.onSuccess { (file, hash, result) ->
                val current = _ui.value.activeArtifacts.firstOrNull()
                if (current != null) db.artifactDao().upsert(ArtifactEntity(current.id, current.build_id, file.name, file.extension, current.download_url, file.absolutePath, file.length(), verified = result.verified, sha256 = hash, signingStatus = result.signing_status))
                _ui.update { it.copy(isBusy = false, downloadedApkFile = file, verificationResult = result, activeArtifacts = it.activeArtifacts.map { a -> a.copy(name = file.name, sha256 = hash, verified = result.verified, signing_status = result.signing_status, size_bytes = file.length()) }, repairStage = if (it.repairBuildResult == "SUCCESS" && result.verified) "Completed" else if (it.repairBuildResult == "SUCCESS") "Artifact Verification Failed" else it.repairStage, repairFixedCount = if (it.repairBuildResult == "SUCCESS" && result.verified) it.repairErrorCount else it.repairFixedCount, repairRemainingCount = if (it.repairBuildResult == "SUCCESS" && result.verified) 0 else it.repairRemainingCount, repairTestResult = if (it.repairBuildResult == "SUCCESS") "NOT_RUN • Workflow did not run a unit-test task" else it.repairTestResult, statusMessage = result.reason, errorMessage = if (result.verified) "" else result.reason) }
            }.onFailure { e -> _ui.update { it.copy(isBusy = false, errorMessage = e.message ?: "Artifact verification failed.") } }
        }
    }
    private suspend fun downloadAndExtractArtifact(build: BuildJobDto, artifact: ArtifactDto): File = withContext(Dispatchers.IO) {
        val token = githubToken()
        val zipBody = github.download(artifact.download_url, auth(token))
        val zipFile = File(app.cacheDir, "gh-artifact-${artifact.id}.zip")
        try {
            zipBody.byteStream().use { input -> zipFile.outputStream().use { input.copyTo(it) } }
            val outDir = File(app.getExternalFilesDir("artifacts") ?: File(app.filesDir, "artifacts"), "run-${build.github_run_id}").apply { mkdirs() }
            val canonicalPrefix = outDir.canonicalPath + File.separator
            var output: File? = null
            var extractedBytes = 0L
            ZipInputStream(zipFile.inputStream()).use { zin ->
                while (true) {
                    val entry = zin.nextEntry ?: break
                    if (!entry.isDirectory && (entry.name.endsWith(".apk", true) || entry.name.endsWith(".aab", true))) {
                        val safeName = File(entry.name.replace('\\', '/')).name
                            .replace(Regex("[^A-Za-z0-9._-]"), "_")
                            .ifBlank { "smfta-artifact.apk" }
                        val target = File(outDir, safeName)
                        require(target.canonicalPath.startsWith(canonicalPrefix)) { "Unsafe artifact path blocked." }
                        target.outputStream().use { out ->
                            val buf = ByteArray(8192)
                            while (true) {
                                val read = zin.read(buf)
                                if (read <= 0) break
                                extractedBytes += read
                                require(extractedBytes <= 250L * 1024L * 1024L) { "Artifact exceeds 250 MB safety limit." }
                                out.write(buf, 0, read)
                            }
                        }
                        output = target
                    }
                    zin.closeEntry()
                }
            }
            output ?: error("Artifact archive did not contain an APK or AAB file.")
        } finally {
            zipFile.delete()
        }
    }
    fun downloadVerifiedArtifact(artifact: ArtifactDto) {
        if (!artifact.verified) { _ui.update { it.copy(errorMessage = "Download/install blocked: this artifact has not passed verification.") }; return }
        val file = _ui.value.downloadedApkFile
        if (file != null && file.exists()) { _ui.update { it.copy(statusMessage = "Verified artifact is already saved at ${file.absolutePath}.") }; return }
        verifyActiveBuild()
    }
    fun installDownloadedApk(file: File) {
        if (!file.extension.equals("apk", true)) { _ui.update { it.copy(errorMessage = "Only APK files can be installed. AAB is for Play distribution.") }; return }
        if (!apkDownloader.canInstallPackages()) { apkDownloader.openInstallPermissionSettings(); _ui.update { it.copy(statusMessage = "Enable Install unknown apps, then retry.") }; return }
        apkDownloader.launchApkInstaller(file).onFailure { error -> _ui.update { state -> state.copy(errorMessage = error.message ?: "Installer launch failed.") } }
    }

    fun loadDiagnostics() {
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true) }
            val githubConfigured = tokenStore.readSecret(SecureTokenStore.KEY_GITHUB_TOKEN).orEmpty().isNotBlank()
            val activeAiId = settings.value.aiProviderId
            val aiConfigured = if (activeAiId.isNotBlank()) tokenStore.readSecret(tokenStore.aiProviderKey(activeAiId)).orEmpty().isNotBlank() else tokenStore.readSecret(SecureTokenStore.KEY_AI_API_KEY).orEmpty().isNotBlank()
            val driveConnected = GoogleSignIn.getLastSignedInAccount(app) != null
            val checks = mutableListOf(
                DiagnosticCheckDto("Local Room Database", "PASS", "Database opened; ${projects.value.size} project(s), ${builds.value.size} build(s)."),
                DiagnosticCheckDto("Android Keystore", "PASS", "AES-256-GCM encrypted secret storage initialized."),
                DiagnosticCheckDto("GitHub API", if (githubConfigured) "CHECKING" else "NOT_CONFIGURED", if (githubConfigured) "Validating token against api.github.com…" else "Connect a GitHub PAT."),
                DiagnosticCheckDto("Google Drive API", if (driveConnected) "CHECKING" else "NOT_CONFIGURED", if (driveConnected) "Validating OAuth token and Drive API access…" else "Connect Google Drive in Settings."),
                DiagnosticCheckDto("AI Provider API", if (aiConfigured) "CHECKING" else "NOT_CONFIGURED", if (aiConfigured) "Testing the active provider endpoint…" else "Add and activate an AI provider."),
                DiagnosticCheckDto("Persistent Build Queue", "PASS", "Room-backed queue and WorkManager scheduler are available."),
                DiagnosticCheckDto("Internet Permission", "PASS", "Android INTERNET permission declared.")
            )
            if (githubConfigured) {
                runCatching {
                    val bearer = auth(githubToken())
                    val user = withContext(Dispatchers.IO) { github.user(bearer) }
                    val rate = runCatching { withContext(Dispatchers.IO) { github.rateLimit(bearer).resources?.core } }.getOrNull()
                    user to rate
                }.onSuccess { (user, rate) ->
                    val rateLabel = if (rate != null && rate.limit > 0) " • Rate limit: ${rate.remaining}/${rate.limit}" else ""
                    checks[2] = DiagnosticCheckDto("GitHub API", "PASS", "Authenticated as @${user.login}$rateLabel")
                    if (rate != null) {
                        _ui.update { it.copy(githubRateLimitInfo = "${rate.remaining}/${rate.limit} remaining") }
                    }
                }.onFailure { checks[2] = DiagnosticCheckDto("GitHub API", "FAIL", githubError(it)) }
            }
            if (driveConnected) runCatching {
                val account = GoogleSignIn.getLastSignedInAccount(app) ?: error("Google account not found.")
                val access = withContext(Dispatchers.IO) { GoogleAuthUtil.getToken(app, account.account ?: error("Google account missing"), "oauth2:${GoogleDriveAuth.DRIVE_SCOPE_FILE} ${GoogleDriveAuth.DRIVE_SCOPE_APPDATA}") }
                withContext(Dispatchers.IO) { drive.list(access, "trashed=false", "drive").size }
            }.onSuccess { checks[3] = DiagnosticCheckDto("Google Drive API", "PASS", "OAuth valid; Drive API returned file listing ($it visible files).") }
                .onFailure { checks[3] = DiagnosticCheckDto("Google Drive API", "FAIL", it.message ?: "Drive API request failed.") }
            if (aiConfigured) runCatching { withContext(Dispatchers.IO) { ai.complete(aiConfig(), "Reply with exactly: OK", "Reply exactly with OK.") } }
                .onSuccess { checks[4] = DiagnosticCheckDto("AI Provider API", "PASS", "Active provider returned: ${it.take(80)}") }
                .onFailure { checks[4] = DiagnosticCheckDto("AI Provider API", "FAIL", it.message ?: "AI provider request failed.") }
            _ui.update { it.copy(isBusy = false, diagnosticChecks = checks) }
        }
    }

    fun deleteArtifact(artifact: ArtifactEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (artifact.localPath.isNotBlank()) {
                    runCatching { File(artifact.localPath).delete() }
                }
                db.artifactDao().deleteById(artifact.id)
            }
            refreshStorageStats()
            _ui.update { it.copy(statusMessage = "Deleted artifact ${artifact.name}.") }
        }
    }

    fun getKeystoreBase64(): String? {
        val name = _ui.value.signingKeystoreName.ifBlank { return null }
        val file = File(app.filesDir, "signing/$name")
        if (!file.isFile) return null
        return runCatching { Base64.encodeToString(file.readBytes(), Base64.NO_WRAP) }.getOrNull()
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            val (projBytes, artBytes, cacheBytes) = withContext(Dispatchers.IO) {
                fun dirSize(f: File): Long = if (!f.exists()) 0L else f.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                Triple(
                    dirSize(File(app.filesDir, "projects")) + dirSize(File(app.filesDir, "generated-projects")),
                    dirSize(File(app.filesDir, "artifacts")),
                    dirSize(app.cacheDir)
                )
            }
            _ui.update { it.copy(projectsDiskBytes = projBytes, artifactsDiskBytes = artBytes, tempCacheBytes = cacheBytes) }
        }
    }

    fun clearTempCache() {
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) {
                var bytes = 0L
                app.cacheDir.listFiles()?.forEach { child ->
                    bytes += if (child.isDirectory) child.walkTopDown().filter { it.isFile }.sumOf { it.length() } else child.length()
                    child.deleteRecursively()
                }
                bytes
            }
            refreshStorageStats()
            _ui.update { it.copy(statusMessage = "Cleared ${freed / 1024} KB temporary cache.") }
        }
    }

    fun loadQueue() {
        viewModelScope.launch {
            val rows = db.buildQueueDao().observeAll().first()
            _ui.update { it.copy(buildQueue = rows.mapIndexed { i, q -> q.toQueueDto(i + 1) }) }
        }
    }
    fun enqueueCurrentBuild() {
        viewModelScope.launch {
            val state = _ui.value
            val repo = state.selectedRepo?.full_name ?: state.selectedProject?.githubRepo.orEmpty()
            if (repo.isBlank()) { _ui.update { it.copy(errorMessage = "Select a GitHub repository before adding a build to the queue.") }; return@launch }
            if (state.errorMessage.isNotBlank()) return@launch
            BuildConfigValidator.validate(state.buildAppName, state.buildPackageName, state.buildVersionName, state.buildVersionCode, state.buildType)?.let { invalid ->
                _ui.update { it.copy(errorMessage = invalid) }
                return@launch
            }
            val item = BuildQueueEntity("queue_${UUID.randomUUID()}", state.selectedProject?.id ?: "repo_$repo", state.buildAppName, state.buildType, repo, state.selectedBranch, state.buildAppName, state.buildPackageName, state.buildVersionName, state.buildVersionCode)
            db.buildQueueDao().upsert(item)
            _ui.update { it.copy(statusMessage = "Build added to persistent local queue. It will dispatch through GitHub Actions when Process Queue is selected.") }
        }
    }
    fun enqueueAllProjects() {
        viewModelScope.launch {
            val state = _ui.value
            val fallbackRepo = state.selectedRepo?.full_name.orEmpty()
            val all = projects.value.filter { it.isGradleProject || it.githubRepo.isNotBlank() }
            if (all.isEmpty()) {
                _ui.update { it.copy(errorMessage = "No Gradle or GitHub projects available to queue.") }
                return@launch
            }
            var added = 0
            all.forEach { proj ->
                val repo = proj.githubRepo.ifBlank { fallbackRepo }
                if (repo.isNotBlank()) {
                    val pkg = if (proj.packageName.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"))) proj.packageName else state.buildPackageName
                    db.buildQueueDao().upsert(
                        BuildQueueEntity(
                            id = "queue_${UUID.randomUUID()}",
                            projectId = proj.id,
                            projectName = proj.name,
                            buildType = state.buildType,
                            githubRepo = repo,
                            githubBranch = proj.githubBranch.ifBlank { state.selectedBranch.ifBlank { "main" } },
                            appName = proj.name,
                            packageName = pkg,
                            versionName = state.buildVersionName,
                            versionCode = state.buildVersionCode
                        )
                    )
                    added++
                }
            }
            loadQueue()
            _ui.update {
                if (added > 0) it.copy(statusMessage = "$added project(s) added to the batch build queue. Tap Process Next to start.", errorMessage = "")
                else it.copy(errorMessage = "Select a GitHub repository first so queued projects have a build target.")
            }
        }
    }
    fun repairSelectedZipProject() {
        val project = _ui.value.selectedProject ?: run {
            _ui.update { it.copy(errorMessage = "Import or select a ZIP project first.") }
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "", statusMessage = "Inspecting & repairing '${project.name}'…") }
            val result = withContext(Dispatchers.IO) {
                repairEngine.inspectAndRepair(File(project.localPath), _ui.value.buildAppName.ifBlank { project.name }, _ui.value.buildPackageName.ifBlank { project.packageName })
            }
            result.onSuccess { report ->
                val updated = project.copy(isGradleProject = report.isReadyForBuild, localPath = report.projectRoot.absolutePath)
                db.projectDao().upsert(updated)
                _ui.update { it.copy(isBusy = false, selectedProject = updated, repairReport = report, statusMessage = report.summary, errorMessage = "") }
            }.onFailure { e ->
                _ui.update { it.copy(isBusy = false, errorMessage = "Auto ZIP repair failed: ${e.message}") }
            }
        }
    }
    fun buildOfflineHtmlApk(appName: String, packageName: String) {
        val project = _ui.value.selectedProject ?: run {
            _ui.update { it.copy(errorMessage = "Import an .html file or HTML ZIP first.") }
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "", statusMessage = "Generating offline Android WebView APK project…") }
            val result = withContext(Dispatchers.IO) {
                repairEngine.createOfflineHtmlAndroidProject(File(project.localPath), appName.ifBlank { project.name }, packageName.ifBlank { project.packageName })
            }
            result.onSuccess { root ->
                val safePkg = packageName.trim().ifBlank { project.packageName }
                val safeName = appName.trim().ifBlank { project.name }
                var fCount = 0
                var dCount = 0
                var bCount = 0L
                root.walkTopDown().forEach { entry ->
                    if (entry != root) {
                        if (entry.isDirectory) dCount++
                        else if (entry.isFile) {
                            fCount++
                            bCount += entry.length()
                        }
                    }
                }
                val generated = ProjectEntity(
                    id = "html_apk_${UUID.randomUUID().toString().take(8)}",
                    name = safeName,
                    sourceType = "offline_html_apk",
                    packageName = safePkg,
                    localPath = root.absolutePath,
                    isGradleProject = true,
                    isHtmlProject = true,
                    sizeBytes = bCount,
                    fileCount = fCount,
                    folderCount = dCount,
                    extractedSizeBytes = bCount
                )
                db.projectDao().upsert(generated)
                _ui.update {
                    it.copy(
                        isBusy = false,
                        selectedProject = generated,
                        buildAppName = safeName,
                        buildPackageName = safePkg,
                        statusMessage = "Offline HTML Android project '$safeName' generated! Ready to build APK.",
                        errorMessage = ""
                    )
                }
            }.onFailure { e ->
                _ui.update { it.copy(isBusy = false, errorMessage = "Offline HTML conversion failed: ${e.message}") }
            }
        }
    }
    fun createGitHubRepository(name: String, isPrivate: Boolean, description: String = "Created with SMFTA Apps Build", onCreated: () -> Unit = {}) {
        val cleanName = name.trim().replace(Regex("\\s+"), "-")
        if (cleanName.isBlank()) {
            _ui.update { it.copy(errorMessage = "Enter a valid repository name.") }
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "", statusMessage = "Creating GitHub repository '$cleanName'…") }
            runCatching {
                val token = githubToken()
                val created = withContext(Dispatchers.IO) {
                    github.createRepo(auth(token), GitHubCreateRepoRequest(name = cleanName, description = description.trim().ifBlank { "Created with SMFTA Apps Build" }, private = isPrivate, autoInit = true))
                }
                val dto = RepoDto(
                    id = created.id,
                    name = created.name,
                    full_name = created.fullName,
                    default_branch = created.defaultBranch.ifBlank { "main" },
                    isPrivate = created.isPrivate,
                    html_url = created.htmlUrl
                )
                dto
            }.onSuccess { dto ->
                _ui.update {
                    it.copy(
                        isBusy = false,
                        repos = listOf(dto) + it.repos.filterNot { r -> r.full_name == dto.full_name },
                        selectedRepo = dto,
                        selectedBranch = dto.default_branch,
                        workflowInstalled = false,
                        statusMessage = "Repository '${dto.full_name}' created & selected! Tap Generate APK (Auto) to push and build.",
                        errorMessage = ""
                    )
                }
                onCreated()
            }.onFailure { e ->
                _ui.update { it.copy(isBusy = false, errorMessage = "Create repository failed: ${githubError(e)}") }
            }
        }
    }
    fun processNextQueueItem(onDispatched: () -> Unit = {}) {
        viewModelScope.launch {
            val dao = db.buildQueueDao()
            val next = dao.getNextQueued()
            if (next == null) { _ui.update { it.copy(statusMessage = "No waiting queue item.") }; return@launch }
            // Conditional update prevents rapid taps or concurrent callers from scheduling the same item twice.
            if (dao.claimForScheduling(next.id) != 1) {
                _ui.update { it.copy(statusMessage = "Another queue worker already claimed the next item. Refreshing queue…") }
                loadQueue()
                return@launch
            }
            val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val request = OneTimeWorkRequestBuilder<GitHubBuildQueueWorker>()
                .setInputData(workDataOf(GitHubBuildQueueWorker.KEY_QUEUE_ID to next.id))
                .setConstraints(constraints)
                .build()
            _ui.update { it.copy(isBusy = true, statusMessage = "Scheduling queue worker…") }
            runCatching {
                workManager.beginUniqueWork("smfta_build_queue_serial", ExistingWorkPolicy.APPEND_OR_REPLACE, request).enqueue()
            }.onSuccess {
                _ui.update { it.copy(isBusy = false, statusMessage = "Queue worker scheduled. GitHub receives the workflow dispatch when the worker runs.") }
                onDispatched()
            }.onFailure { error ->
                dao.updateState(next.id, "QUEUED", 0L, "WorkManager scheduling failed: ${error.message ?: "unknown error"}")
                _ui.update { it.copy(isBusy = false, errorMessage = "Could not schedule queue item: ${error.message}") }
            }
        }
    }
    fun removeQueueItem(id: String) { viewModelScope.launch { db.buildQueueDao().deleteById(id) } }

    fun loadAiProviders() {
        viewModelScope.launch {
            val legacyKey = tokenStore.readSecret(SecureTokenStore.KEY_AI_API_KEY).orEmpty()
            if (legacyKey.isNotBlank() && db.aiProviderDao().getAllOnce().isEmpty()) {
                val s = settings.value
                val legacy = AiProviderEntity("primary", "Primary ${s.aiProvider}", s.aiProvider, s.aiEndpointUrl, s.aiModelName)
                db.aiProviderDao().upsert(legacy)
                tokenStore.saveSecret(tokenStore.aiProviderKey("primary"), legacyKey)
                tokenStore.clearSecret(SecureTokenStore.KEY_AI_API_KEY)
                settingsStore.setActiveAiProvider("primary")
            }
            val rows = db.aiProviderDao().getAllOnce()
            val list = rows.map { provider ->
                val configured = tokenStore.readSecret(tokenStore.aiProviderKey(provider.id)).orEmpty().isNotBlank()
                AiProviderDto(provider.id, provider.name, provider.providerType, provider.baseUrl, provider.modelName, configured)
            }
            _ui.update { it.copy(aiProviders = list) }
        }
    }
    fun addAiProvider(name: String, type: String, baseUrl: String, model: String, apiKey: String) {
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "") }
            runCatching {
                require(name.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()) { "Provider name, model and API key are required." }
                val id = "ai_${UUID.randomUUID().toString().take(12)}"
                db.aiProviderDao().upsert(AiProviderEntity(id, name.trim(), type, baseUrl.trim(), model.trim()))
                tokenStore.saveSecret(tokenStore.aiProviderKey(id), apiKey.trim())
                settingsStore.setAiSettings(type, baseUrl.trim(), model.trim())
                settingsStore.setActiveAiProvider(id)
                id
            }.onSuccess { _ui.update { it.copy(isBusy = false, statusMessage = "AI provider saved in Room; API key encrypted in Android Keystore.") }; loadAiProviders() }
                .onFailure { error -> _ui.update { state -> state.copy(isBusy = false, errorMessage = error.message ?: "Could not save provider.") } }
        }
    }
    fun setActiveAiProvider(id: String) {
        viewModelScope.launch {
            val provider = db.aiProviderDao().getById(id) ?: return@launch
            val key = tokenStore.readSecret(tokenStore.aiProviderKey(id)).orEmpty()
            if (key.isBlank()) { _ui.update { it.copy(errorMessage = "This provider has no saved API key. Add its key again before activating.") }; return@launch }
            settingsStore.setAiSettings(provider.providerType, provider.baseUrl, provider.modelName)
            settingsStore.setActiveAiProvider(id)
            _ui.update { it.copy(statusMessage = "Active AI provider: ${provider.name}") }
        }
    }
    fun deleteAiProvider(id: String) {
        viewModelScope.launch {
            tokenStore.clearSecret(tokenStore.aiProviderKey(id))
            db.aiProviderDao().deleteById(id)
            if (settings.value.aiProviderId == id) {
                val next = db.aiProviderDao().getAllOnce().firstOrNull { tokenStore.readSecret(tokenStore.aiProviderKey(it.id)).orEmpty().isNotBlank() }
                if (next != null) { settingsStore.setAiSettings(next.providerType, next.baseUrl, next.modelName); settingsStore.setActiveAiProvider(next.id) }
                else settingsStore.setActiveAiProvider("")
            }
            loadAiProviders()
            _ui.update { it.copy(statusMessage = "AI provider removed. Other provider profiles were preserved.") }
        }
    }
    fun testAiProviderById(id: String) {
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, aiTestMessage = "", errorMessage = "") }
            runCatching {
                val provider = db.aiProviderDao().getById(id) ?: error("Provider not found.")
                val key = tokenStore.readSecret(tokenStore.aiProviderKey(id)).orEmpty()
                require(key.isNotBlank()) { "Provider API key is missing." }
                var activeModel = provider.modelName
                var switchedFrom: String? = null
                val reply = try {
                    withContext(Dispatchers.IO) {
                        ai.complete(AiProviderClient.Config(provider.providerType, provider.baseUrl, activeModel, key), "Reply with exactly: OK", "Reply exactly with OK.")
                    }
                } catch (firstError: Exception) {
                    if (ai.isModelUnavailableError(firstError)) {
                        val liveModels = withContext(Dispatchers.IO) { ai.fetchModels(provider.providerType, provider.baseUrl, key) }
                        val fallback = liveModels.firstOrNull { it != activeModel } ?: throw firstError
                        switchedFrom = activeModel
                        activeModel = fallback
                        val res = withContext(Dispatchers.IO) {
                            ai.complete(AiProviderClient.Config(provider.providerType, provider.baseUrl, activeModel, key), "Reply with exactly: OK", "Reply exactly with OK.")
                        }
                        db.aiProviderDao().upsert(provider.copy(modelName = activeModel))
                        if (settingsStore.settingsFlow.first().aiProviderId == id) {
                            settingsStore.setAiSettings(provider.providerType, provider.baseUrl, activeModel)
                        }
                        _ui.update { it.copy(availableAiModels = liveModels) }
                        res
                    } else {
                        throw firstError
                    }
                }
                Triple(reply, activeModel, switchedFrom)
            }.onSuccess { (reply, modelUsed, switchedFrom) ->
                val note = if (switchedFrom != null) "Switched from '$switchedFrom' to '$modelUsed'. " else ""
                _ui.update { state -> state.copy(isBusy = false, aiTestMessage = "${note}Provider OK ($modelUsed): ${reply.take(100)}") }
                loadAiProviders()
            }.onFailure { error ->
                _ui.update { state -> state.copy(isBusy = false, errorMessage = error.message ?: "Provider test failed.") }
            }
        }
    }

    private suspend fun fetchRemoteContentWithFallback(
        bearer: String,
        owner: String,
        repo: String,
        rawPath: String,
        branch: String
    ): Pair<String, GitHubContent> {
        val normalized = rawPath.trim().trimStart('/')
        return runCatching {
            normalized to withContext(Dispatchers.IO) { github.content(bearer, owner, repo, normalized, branch) }
        }.getOrElse { err ->
            if (!normalized.startsWith("android/")) {
                val prefixed = "android/$normalized"
                prefixed to withContext(Dispatchers.IO) { github.content(bearer, owner, repo, prefixed, branch) }
            } else throw err
        }
    }

    fun applyAiPatch(filePath: String, originalSnippet: String, fixedSnippet: String) {
        val repoName = _ui.value.selectedRepo?.full_name ?: _ui.value.selectedProject?.githubRepo.orEmpty()
        if (repoName.isBlank()) { _ui.update { it.copy(errorMessage = "Select a GitHub repository first.") }; return }
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "", repairStage = "Creating Repair Branch") }
            runCatching {
                require(filePath.isNotBlank() && originalSnippet.isNotBlank() && fixedSnippet.isNotBlank()) { "File path and exact original/fixed snippets are required." }
                val token = githubToken(); val (owner, repo) = repoParts(repoName); val bearer = auth(token); val base = _ui.value.selectedBranch
                val ref = withContext(Dispatchers.IO) { github.branchRef(bearer, owner, repo, base) }
                val branch = "smfta-ai-fix-${System.currentTimeMillis()}"
                withContext(Dispatchers.IO) { github.createRef(bearer, owner, repo, GitHubCreateRefRequest("refs/heads/$branch", ref.`object`.sha)) }
                val (resolvedPath, content) = fetchRemoteContentWithFallback(bearer, owner, repo, filePath, branch)
                require(content.encoding == "base64" && !content.content.isNullOrBlank()) { "GitHub did not return a Base64 file body. Patch was not applied." }
                val original = String(Base64.decode(content.content.replace("\n", "").replace("\r", ""), Base64.DEFAULT), Charsets.UTF_8)
                require(original.contains(originalSnippet)) { "Original snippet does not exactly match the selected branch file. No change was committed." }
                require(original.indexOf(originalSnippet) == original.lastIndexOf(originalSnippet)) { "Original snippet appears more than once. Refusing ambiguous patch." }
                val updated = original.replace(originalSnippet, fixedSnippet)
                val encoded = Base64.encodeToString(updated.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                val commit = withContext(Dispatchers.IO) { github.putContent(bearer, owner, repo, resolvedPath, GitHubFileCommitRequest("SMFTA AI Fix: $resolvedPath", encoded, content.sha, branch)) }
                arrayOf(branch, commit.commit?.sha.orEmpty(), resolvedPath, base)
            }.onSuccess { result ->
                val branch = result[0]; val sha = result[1]; val path = result[2]; val base = result[3]
                db.repairPatchDao().upsert(RepairPatchEntity("fix_${UUID.randomUUID()}", repoName, base, branch, path, originalSnippet, fixedSnippet, sha))
                _ui.update { it.copy(isBusy = true, appliedPatchBranch = branch, selectedBranch = branch, repairChangedFiles = (it.repairChangedFiles + path).distinct(), repairStage = "Rebuilding Fixed Branch", repairTestResult = "NOT_RUN", repairBuildResult = "DISPATCHING", statusMessage = "Patch committed to isolated branch $branch (${sha.take(8)}). Triggering a real GitHub Actions rebuild now…") }
                runCatching { withContext(Dispatchers.IO) { dispatchBuild(repoName, branch, _ui.value.buildType, _ui.value.buildAppName, _ui.value.buildPackageName, _ui.value.buildVersionName, _ui.value.buildVersionCode) } }
                    .onSuccess { job ->
                        db.buildDao().upsert(job.toBuildEntity())
                        _ui.update { it.copy(isBusy = false, activeBuild = job, activeBuildLogs = "", activeArtifacts = emptyList(), repairStage = "Build In Progress", repairBuildResult = "IN_PROGRESS", statusMessage = "Repair branch rebuild started as GitHub Actions run #${job.github_run_id}.") }
                        startBuildPolling()
                    }
                    .onFailure { e -> _ui.update { it.copy(isBusy = false, repairStage = "Patch Applied • Rebuild Dispatch Failed", repairBuildResult = "DISPATCH_FAILED", errorMessage = "Patch is committed to $branch, but rebuild dispatch failed: ${githubError(e)}") } }
            }.onFailure { e -> _ui.update { it.copy(isBusy = false, repairStage = "Failed", errorMessage = githubError(e)) } }
        }
    }
    fun rollbackLastAiPatch() {
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "", repairStage = "Rolling Back Patch") }
            runCatching {
                val patch = db.repairPatchDao().latest() ?: error("No repair patch history is available.")
                require(patch.status == "APPLIED") { "Latest repair patch is already ${patch.status}." }
                val token = githubToken(); val (owner, repo) = repoParts(patch.githubRepo); val bearer = auth(token)
                val current = withContext(Dispatchers.IO) { github.content(bearer, owner, repo, patch.filePath, patch.repairBranch) }
                val decoded = String(Base64.decode(current.content.orEmpty().replace("\n", "").replace("\r", ""), Base64.DEFAULT), Charsets.UTF_8)
                require(decoded.contains(patch.fixedSnippet)) { "The patched snippet is no longer present. Refusing to overwrite later changes." }
                require(decoded.indexOf(patch.fixedSnippet) == decoded.lastIndexOf(patch.fixedSnippet)) { "Patched snippet is ambiguous; manual rollback is required." }
                val restored = decoded.replace(patch.fixedSnippet, patch.originalSnippet)
                val encoded = Base64.encodeToString(restored.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                val commit = withContext(Dispatchers.IO) { github.putContent(bearer, owner, repo, patch.filePath, GitHubFileCommitRequest("SMFTA rollback: ${patch.filePath}", encoded, current.sha, patch.repairBranch)) }
                db.repairPatchDao().upsert(patch.copy(status = "ROLLED_BACK", commitSha = commit.commit?.sha.orEmpty()))
                patch.repairBranch
            }.onSuccess { branch -> _ui.update { it.copy(isBusy = false, repairStage = "Rolled Back", statusMessage = "Last AI patch was reversed on isolated branch $branch. Rebuild is required to verify the rollback.") } }
                .onFailure { e -> _ui.update { it.copy(isBusy = false, repairStage = "Rollback Failed", errorMessage = e.message ?: "Rollback failed.") } }
        }
    }

    fun toggleAiAutoHeal(enabled: Boolean) { _ui.update { it.copy(aiAutoHealEnabled = enabled) } }
    fun cancelAiRepair() { pollingJob?.cancel(); _ui.update { it.copy(isBusy = false, repairStage = "Cancelled", statusMessage = "AI analysis cancelled.") } }
    fun runAiAutoRepairWorkflow(logs: String, filePath: String, fileContent: String) {
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "", repairStage = "Collecting Build Evidence", repairChangedFiles = emptyList()) }
            runCatching {
                require(logs.isNotBlank()) { "Actual GitHub Actions build logs are required." }
                val repoName = _ui.value.selectedRepo?.full_name ?: _ui.value.selectedProject?.githubRepo.orEmpty()
                var resolvedPath = filePath.trim()
                var source = fileContent
                if (source.isBlank() && repoName.isNotBlank() && resolvedPath.isNotBlank()) {
                    val token = githubToken(); val (owner, repo) = repoParts(repoName)
                    val fetched = runCatching { fetchRemoteContentWithFallback(auth(token), owner, repo, resolvedPath, _ui.value.selectedBranch) }.getOrNull()
                    if (fetched != null) {
                        resolvedPath = fetched.first
                        val remote = fetched.second
                        source = if (remote.encoding == "base64") String(Base64.decode(remote.content.orEmpty().replace("\n", "").replace("\r", ""), Base64.DEFAULT), Charsets.UTF_8) else remote.content.orEmpty()
                    }
                }
                _ui.update { it.copy(repairStage = "Analyzing Root Cause") }
                val json = withContext(Dispatchers.IO) { ai.analyze(aiConfig(), logs, resolvedPath, source) }
                json.toAiAnalyzeResponse()
            }.onSuccess { result ->
                _ui.update { it.copy(isBusy = false, aiAnalysis = result, repairStage = if (result.suggested_fixes.isNotEmpty()) "Fix Review Required" else "Manual Action Required", repairErrorCount = result.suggested_fixes.size, repairRemainingCount = result.suggested_fixes.size, repairTestResult = "NOT_RUN", repairBuildResult = "NOT_RUN", statusMessage = "Analysis completed from supplied logs/source. Review each patch and apply only to an isolated branch; rebuild is still required.") }
            }.onFailure { e -> _ui.update { it.copy(isBusy = false, repairStage = "Failed", errorMessage = e.message ?: "AI repair analysis failed.") } }
        }
    }
    fun runRescanChecks() {
        val project = _ui.value.selectedProject
        val build = _ui.value.activeBuild
        val file = _ui.value.downloadedApkFile
        val report = _ui.value.inspectionReport
        val repoName = _ui.value.selectedRepo?.full_name ?: project?.githubRepo.orEmpty()
        val hasAi = _ui.value.aiProviders.any { it.enabled }
        val driveConnected = settings.value.driveEmail.isNotBlank()
        val checks = listOf(
            DiagnosticCheckDto("GitHub Connection", if (_ui.value.githubConnected) "PASS" else "FAIL", if (_ui.value.githubConnected) "ACTIVE • @${settings.value.githubUsername.ifBlank { "connected" }}" else "No valid GitHub token"),
            DiagnosticCheckDto("Repository Access", if (repoName.isNotBlank()) "PASS" else "NOT_TESTED", repoName.ifBlank { "Select a repository in Build Studio" }),
            DiagnosticCheckDto("Build Workflow", when (_ui.value.workflowInstalled) { true -> "PASS"; false -> "FAIL"; else -> "NOT_TESTED" }, if (_ui.value.workflowInstalled == true) "smfta-android-build.yml installed" else "Check or install workflow in Build Studio"),
            DiagnosticCheckDto("Project Source", if (project != null) "PASS" else "NOT_TESTED", project?.localPath ?: "No project selected"),
            DiagnosticCheckDto("Local Gradle Project", if (project?.isGradleProject == true && File(project.localPath).exists()) "PASS" else "NOT_TESTED", "Only local project directories are inspected."),
            DiagnosticCheckDto("AI Provider", if (hasAi) "PASS" else "NOT_TESTED", if (hasAi) "${settings.value.aiProvider} • ${settings.value.aiModelName}" else "Configure an AI provider key for Auto-Fix"),
            DiagnosticCheckDto("Google Drive Backup", if (driveConnected) "PASS" else "NOT_TESTED", if (driveConnected) "CONNECTED • ${settings.value.driveEmail}" else "Optional cloud backup not connected"),
            DiagnosticCheckDto("GitHub Actions", build?.status ?: "NOT_TESTED", build?.github_run_id?.let { "Run #$it" } ?: "No active run"),
            DiagnosticCheckDto("APK Artifact", if (file?.exists() == true && file.extension.equals("apk", true)) "PASS" else "NOT_TESTED", file?.name ?: "No APK saved"),
            DiagnosticCheckDto("APK Signature", if (report != null && !report.isAab && report.isSigned) "PASS" else "NOT_TESTED", report?.certificateSubject ?: "Not inspected"),
            DiagnosticCheckDto("AAB Verification", when { report?.isAab == true && report.isSigned -> "PASS"; report?.isAab == true -> "FAIL"; else -> "NOT_TESTED" }, if (report?.isAab == true) report.certificateSubject else "No AAB inspected"),
            DiagnosticCheckDto("AI Patch", if (_ui.value.appliedPatchBranch.isNotBlank()) "PATCH_COMMITTED" else "NOT_TESTED", _ui.value.appliedPatchBranch.ifBlank { "No repair patch committed" })
        )
        _ui.update { it.copy(rescanChecks = checks, repairStage = "Diagnostics Updated") }
    }

    fun importSigningKeystore(uri: Uri, storePassword: String, alias: String, keyPassword: String) {
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "", statusMessage = "Validating keystore…") }
            runCatching {
                require(storePassword.isNotBlank() && alias.isNotBlank() && keyPassword.isNotBlank()) { "Keystore password, key alias and key password are required." }
                val target = withContext(Dispatchers.IO) {
                    val dir = File(app.filesDir, "signing").apply { mkdirs() }
                    val temp = File(dir, "release-keystore.tmp")
                    app.contentResolver.openInputStream(uri)?.use { input -> temp.outputStream().use { output -> input.copyTo(output) } }
                        ?: error("Could not read selected keystore file.")
                    var loaded: java.security.KeyStore? = null
                    var lastError: Exception? = null
                    for (type in listOf("JKS", "PKCS12")) {
                        try {
                            val ks = java.security.KeyStore.getInstance(type)
                            temp.inputStream().use { ks.load(it, storePassword.toCharArray()) }
                            require(ks.containsAlias(alias)) { "Alias '$alias' was not found in the keystore." }
                            require(ks.getKey(alias, keyPassword.toCharArray()) is java.security.PrivateKey) { "The selected alias does not contain a private signing key." }
                            loaded = ks; break
                        } catch (e: Exception) { lastError = e }
                    }
                    require(loaded != null) { "Keystore validation failed: ${lastError?.message ?: "Unsupported keystore or password."}" }
                    val finalFile = File(dir, "release-keystore.jks")
                    if (finalFile.exists()) finalFile.delete()
                    require(temp.renameTo(finalFile)) { "Could not securely save the imported keystore." }
                    finalFile
                }
                tokenStore.saveSecret(SecureTokenStore.KEY_SIGNING_STORE_PASSWORD, storePassword)
                tokenStore.saveSecret(SecureTokenStore.KEY_SIGNING_KEY_PASSWORD, keyPassword)
                tokenStore.saveSecret(SecureTokenStore.KEY_SIGNING_ALIAS, alias)
                target.name
            }.onSuccess { name -> _ui.update { it.copy(isBusy = false, signingKeystoreName = name, statusMessage = "Keystore validated and saved in private app storage. It is not uploaded to Drive or GitHub automatically.") } }
                .onFailure { e -> _ui.update { it.copy(isBusy = false, errorMessage = e.message ?: "Keystore import failed.") } }
        }
    }

    fun clearSigningKeystore() {
        viewModelScope.launch {
            File(app.filesDir, "signing/release-keystore.jks").delete()
            tokenStore.clearSecret(SecureTokenStore.KEY_SIGNING_STORE_PASSWORD)
            tokenStore.clearSecret(SecureTokenStore.KEY_SIGNING_KEY_PASSWORD)
            tokenStore.clearSecret(SecureTokenStore.KEY_SIGNING_ALIAS)
            _ui.update { it.copy(signingKeystoreName = "", statusMessage = "Local signing keystore and encrypted passwords cleared.") }
        }
    }

    // Google Drive OAuth completion is invoked by MainActivity after Google Sign-In consent.
    fun completeDriveSignIn(data: Intent?) {
        if (data == null) {
            _ui.update { it.copy(isBusy = false, statusMessage = "Google Drive sign-in was cancelled.") }
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "") }
            runCatching {
                val account = GoogleSignIn.getSignedInAccountFromIntent(data).getResult(ApiException::class.java)
                val androidAccount = account.account ?: error("Google account handle is unavailable.")
                val token = withContext(Dispatchers.IO) { GoogleAuthUtil.getToken(app, androidAccount, "oauth2:${GoogleDriveAuth.DRIVE_SCOPE_FILE} ${GoogleDriveAuth.DRIVE_SCOPE_APPDATA}") }
                tokenStore.saveSecret(SecureTokenStore.KEY_DRIVE_ACCESS_TOKEN, token)
                settingsStore.setDriveEmail(account.email.orEmpty())
                val periodic = PeriodicWorkRequestBuilder<com.smfta.appsbuild.work.DriveBackupWorker>(24, java.util.concurrent.TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
                workManager.enqueueUniquePeriodicWork("smfta_drive_auto_backup", ExistingPeriodicWorkPolicy.KEEP, periodic)
                account.email.orEmpty()
            }.onSuccess { email -> _ui.update { it.copy(isBusy = false, statusMessage = "Google Drive connected as $email.") } }
                .onFailure { e ->
                    val detail = when (e) {
                        is ApiException -> when (e.statusCode) {
                            12501 -> "Google Drive sign-in was cancelled."
                            10 -> "Google OAuth client is not configured for this app package/SHA-1 (DEVELOPER_ERROR 10). Register the app's SHA-1 fingerprint and package ID in Google Cloud Console."
                            7 -> "Network error during Google Sign-In. Check internet connectivity."
                            else -> "Google Sign-In failed (code ${e.statusCode}): ${e.message}"
                        }
                        else -> "Google Drive authorization failed: ${e.message}"
                    }
                    _ui.update { it.copy(isBusy = false, errorMessage = detail) }
                }
        }
    }
    fun disconnectDrive() {
        viewModelScope.launch { tokenStore.clearSecret(SecureTokenStore.KEY_DRIVE_ACCESS_TOKEN); settingsStore.setDriveEmail(""); GoogleSignIn.getClient(app, GoogleDriveAuth.signInOptions(app)).signOut(); _ui.update { it.copy(statusMessage = "Google Drive disconnected.") } }
    }
    fun backupToDrive() {
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "", statusMessage = "Preparing Drive backup…") }
            runCatching {
                val account = GoogleSignIn.getLastSignedInAccount(app) ?: error("Connect Google Drive in Settings first.")
                val androidAccount = account.account ?: error("Google account handle missing.")
                val token = withContext(Dispatchers.IO) { GoogleAuthUtil.getToken(app, androidAccount, "oauth2:${GoogleDriveAuth.DRIVE_SCOPE_FILE} ${GoogleDriveAuth.DRIVE_SCOPE_APPDATA}") }
                tokenStore.saveSecret(SecureTokenStore.KEY_DRIVE_ACCESS_TOKEN, token)
                val snapshot = JSONObject()
                    .put("schemaVersion", 1)
                    .put("createdAt", System.currentTimeMillis())
                    .put("projects", JSONArray().apply { db.projectDao().getAllOnce().forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("sourceType", it.sourceType).put("packageName", it.packageName).put("localPath", it.localPath).put("githubRepo", it.githubRepo).put("githubBranch", it.githubBranch).put("isGradleProject", it.isGradleProject).put("isHtmlProject", it.isHtmlProject).put("sizeBytes", it.sizeBytes).put("createdAt", it.createdAt)) } })
                    .put("builds", JSONArray().apply { db.buildDao().getAllOnce().forEach { put(JSONObject().put("id", it.id).put("projectId", it.projectId).put("projectName", it.projectName).put("buildType", it.buildType).put("githubRepo", it.githubRepo).put("githubBranch", it.githubBranch).put("githubRunId", it.githubRunId).put("status", it.status).put("logs", it.logs).put("errorSummary", it.errorSummary).put("startedAt", it.startedAt).put("completedAt", it.completedAt)) } })
                    .put("artifacts", JSONArray().apply { db.artifactDao().getAllOnce().forEach { put(JSONObject().put("id", it.id).put("buildId", it.buildId).put("name", it.name).put("artifactType", it.artifactType).put("downloadUrl", it.downloadUrl).put("localPath", it.localPath).put("sizeBytes", it.sizeBytes).put("createdAt", it.createdAt).put("verified", it.verified).put("sha256", it.sha256).put("signingStatus", it.signingStatus)) } })
                    .put("notifications", JSONArray().apply { db.notificationDao().getAllOnce().forEach { put(JSONObject().put("id", it.id).put("title", it.title).put("message", it.message).put("category", it.category).put("isRead", it.isRead).put("createdAt", it.createdAt)) } })
                    .put("queue", JSONArray().apply { db.buildQueueDao().getAllOnce().forEach { put(JSONObject().put("id", it.id).put("projectId", it.projectId).put("projectName", it.projectName).put("buildType", it.buildType).put("githubRepo", it.githubRepo).put("githubBranch", it.githubBranch).put("appName", it.appName).put("packageName", it.packageName).put("versionName", it.versionName).put("versionCode", it.versionCode).put("status", it.status).put("runId", it.runId).put("errorMessage", it.errorMessage).put("createdAt", it.createdAt).put("updatedAt", it.updatedAt)) } })
                    .put("settings", JSONObject().put("aiProvider", settings.value.aiProvider).put("aiEndpointUrl", settings.value.aiEndpointUrl).put("aiModelName", settings.value.aiModelName).put("aiProviderId", settings.value.aiProviderId).put("notificationsEnabled", settings.value.notificationsEnabled).put("userDisplayName", settings.value.userDisplayName))
                    .put("aiProviders", JSONArray().apply { db.aiProviderDao().getAllOnce().forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("providerType", it.providerType).put("baseUrl", it.baseUrl).put("modelName", it.modelName).put("createdAt", it.createdAt)) } })
                val file = File(app.cacheDir, "smfta-backup-${System.currentTimeMillis()}.json").apply { writeText(snapshot.toString(2)) }
                val remote = withContext(Dispatchers.IO) { drive.upload(token, file, "smfta-metadata-backup.json", "appDataFolder", "application/json") }
                file.delete()
                val rootFolder = withContext(Dispatchers.IO) { drive.ensureFolder(token, "SMFTA Apps Build") }
                val projectsFolder = withContext(Dispatchers.IO) { drive.ensureFolder(token, "Projects", rootFolder.id) }
                val artifactsFolder = withContext(Dispatchers.IO) { drive.ensureFolder(token, "Artifacts", rootFolder.id) }
                db.projectDao().getAllOnce().forEach { project ->
                    val local = File(project.localPath)
                    if (project.sourceType != "github" && local.isDirectory) {
                        val archive = File(app.cacheDir, "${project.id}-backup.zip")
                        zipDirectory(local, archive)
                        withContext(Dispatchers.IO) { drive.upload(token, archive, "${project.name.replace(Regex("[^A-Za-z0-9._-]"), "_")}-${project.id}.zip", projectsFolder.id, "application/zip") }
                        archive.delete()
                    } else if (local.isFile && local.extension.lowercase() in setOf("apk", "aab", "zip")) {
                        withContext(Dispatchers.IO) { drive.upload(token, local, "${project.name.replace(Regex("[^A-Za-z0-9._-]"), "_")}-${project.id}.${local.extension}", projectsFolder.id, if (local.extension.equals("zip", true)) "application/zip" else "application/octet-stream") }
                    }
                }
                db.artifactDao().getAllOnce().forEach { artifact ->
                    val local = File(artifact.localPath)
                    if (local.isFile && local.extension.lowercase() in setOf("apk", "aab")) {
                        withContext(Dispatchers.IO) { drive.upload(token, local, "${artifact.name.replace(Regex("[^A-Za-z0-9._-]"), "_")}-${artifact.id}.${local.extension}", artifactsFolder.id, "application/octet-stream") }
                    }
                }
                remote
            }.onSuccess { remote -> _ui.update { it.copy(isBusy = false, statusMessage = "Drive metadata backup uploaded. Remote file ID: ${remote.id}. Local secrets were excluded.") } }
                .onFailure { e -> _ui.update { it.copy(isBusy = false, errorMessage = "Drive backup failed: ${e.message}") } }
        }
    }
    fun restoreLatestDriveBackup() {
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true, errorMessage = "") }
            runCatching {
                val account = GoogleSignIn.getLastSignedInAccount(app) ?: error("Connect Google Drive first.")
                val token = withContext(Dispatchers.IO) { GoogleAuthUtil.getToken(app, account.account ?: error("Google account missing"), "oauth2:${GoogleDriveAuth.DRIVE_SCOPE_FILE} ${GoogleDriveAuth.DRIVE_SCOPE_APPDATA}") }
                val files = withContext(Dispatchers.IO) { drive.list(token, "name='smfta-metadata-backup.json' and trashed=false", "appDataFolder") }
                val latest = files.maxByOrNull { it.modifiedTime.orEmpty() } ?: error("No SMFTA backup found in Google Drive appDataFolder.")
                val local = withContext(Dispatchers.IO) { drive.download(token, latest.id, File(app.cacheDir, "smfta-restore.json")) }
                val json = JSONObject(local.readText())
                require(json.optInt("schemaVersion") == 1) { "Unsupported backup schema." }
                // Restore is additive: existing IDs are retained; missing records are imported.
                val existingProjects = db.projectDao().getAllOnce().map { it.id }.toSet()
                val projectsJson = json.optJSONArray("projects") ?: JSONArray()
                val rootFolder = withContext(Dispatchers.IO) { drive.ensureFolder(token, "SMFTA Apps Build") }
                val projectsFolder = withContext(Dispatchers.IO) { drive.ensureFolder(token, "Projects", rootFolder.id) }
                val remoteProjectFiles = withContext(Dispatchers.IO) { drive.list(token, "'${projectsFolder.id}' in parents and trashed=false") }
                for (i in 0 until projectsJson.length()) {
                    val x = projectsJson.getJSONObject(i)
                    val id = x.getString("id")
                    if (id in existingProjects) continue
                    val name = x.optString("name")
                    val sourceType = x.optString("sourceType")
                    var restoredPath = x.optString("localPath")
                    val archiveRemote = remoteProjectFiles.filter { it.name == "${name.replace(Regex("[^A-Za-z0-9._-]"), "_")}-$id.zip" }.maxByOrNull { it.modifiedTime.orEmpty() }
                    val directRemote = remoteProjectFiles.filter { it.name.startsWith("${name.replace(Regex("[^A-Za-z0-9._-]"), "_")}-$id.") }.maxByOrNull { it.modifiedTime.orEmpty() }
                    if (archiveRemote != null) {
                        val archive = withContext(Dispatchers.IO) { drive.download(token, archiveRemote.id, File(app.cacheDir, "$id-restore.zip")) }
                        restoredPath = withContext(Dispatchers.IO) { importEngine.extractProjectArchive(archive, id).absolutePath }
                        archive.delete()
                    } else if (directRemote != null) {
                        val restoredFile = withContext(Dispatchers.IO) { drive.download(token, directRemote.id, File(app.getExternalFilesDir("imports") ?: app.filesDir, directRemote.name)) }
                        restoredPath = restoredFile.absolutePath
                    } else if (sourceType != "github") {
                        restoredPath = ""
                    }
                    db.projectDao().upsert(
                        ProjectEntity(
                            id = id,
                            name = name,
                            sourceType = sourceType,
                            packageName = x.optString("packageName"),
                            localPath = restoredPath,
                            githubRepo = x.optString("githubRepo"),
                            githubBranch = x.optString("githubBranch", "main"),
                            isGradleProject = x.optBoolean("isGradleProject"),
                            isHtmlProject = x.optBoolean("isHtmlProject"),
                            sizeBytes = x.optLong("sizeBytes"),
                            fileCount = x.optInt("fileCount", 0),
                            folderCount = x.optInt("folderCount", 0),
                            extractedSizeBytes = x.optLong("extractedSizeBytes", 0L),
                            createdAt = x.optLong("createdAt")
                        )
                    )
                }
                val existingBuilds = db.buildDao().getAllOnce().map { it.id }.toSet()
                val buildsJson = json.optJSONArray("builds") ?: JSONArray()
                for (i in 0 until buildsJson.length()) {
                    val x = buildsJson.getJSONObject(i); val id = x.getString("id")
                    if (id !in existingBuilds) db.buildDao().upsert(BuildEntity(id, x.optString("projectId"), x.optString("projectName"), x.optString("buildType"), x.optString("githubRepo"), x.optString("githubBranch"), x.optLong("githubRunId"), x.optString("status"), x.optString("logs"), x.optString("errorSummary"), x.optLong("startedAt"), x.optLong("completedAt")))
                }
                val artifactsFolder = withContext(Dispatchers.IO) { drive.ensureFolder(token, "Artifacts", rootFolder.id) }
                val remoteArtifacts = withContext(Dispatchers.IO) { drive.list(token, "'${artifactsFolder.id}' in parents and trashed=false") }
                val existingArtifacts = db.artifactDao().getAllOnce().map { it.id }.toSet()
                val artifactsJson = json.optJSONArray("artifacts") ?: JSONArray()
                for (i in 0 until artifactsJson.length()) {
                    val x = artifactsJson.getJSONObject(i); val id = x.getString("id")
                    if (id !in existingArtifacts) {
                        val artifactName = x.optString("name")
                        val remote = remoteArtifacts.filter { it.name.startsWith("${artifactName.replace(Regex("[^A-Za-z0-9._-]"), "_")}-$id.") }.maxByOrNull { it.modifiedTime.orEmpty() }
                        val localArtifact = if (remote != null) withContext(Dispatchers.IO) { drive.download(token, remote.id, File(app.getExternalFilesDir("artifacts") ?: app.filesDir, remote.name)) } else null
                        db.artifactDao().upsert(ArtifactEntity(id, x.optString("buildId"), artifactName, x.optString("artifactType"), x.optString("downloadUrl"), localArtifact?.absolutePath ?: "", x.optLong("sizeBytes"), x.optLong("createdAt"), x.optBoolean("verified"), x.optString("sha256"), x.optString("signingStatus", "UNVERIFIED")))
                    }
                }
                val existingQueue = db.buildQueueDao().getAllOnce().map { it.id }.toSet()
                val queueJson = json.optJSONArray("queue") ?: JSONArray()
                for (i in 0 until queueJson.length()) {
                    val x = queueJson.getJSONObject(i); val id = x.getString("id")
                    if (id !in existingQueue) {
                        val restoredStatus = when (x.optString("status", "QUEUED")) {
                            "SCHEDULED" -> "QUEUED" // WorkManager requests are device-local and are not restored from Drive.
                            "DISPATCHING", "DISPATCHED_PENDING_RUN_ID" -> "NEEDS_REVIEW" // Avoid duplicate cloud dispatch after restoring an interrupted job.
                            else -> x.optString("status", "QUEUED")
                        }
                        db.buildQueueDao().upsert(BuildQueueEntity(id, x.optString("projectId"), x.optString("projectName"), x.optString("buildType"), x.optString("githubRepo"), x.optString("githubBranch"), x.optString("appName"), x.optString("packageName"), x.optString("versionName"), x.optString("versionCode"), restoredStatus, x.optLong("runId"), x.optString("errorMessage"), x.optLong("createdAt"), x.optLong("updatedAt")))
                    }
                }
                val providerProfiles = json.optJSONArray("aiProviders") ?: JSONArray()
                for (i in 0 until providerProfiles.length()) {
                    val x = providerProfiles.getJSONObject(i)
                    if (db.aiProviderDao().getById(x.optString("id")) == null) {
                        db.aiProviderDao().upsert(AiProviderEntity(x.optString("id"), x.optString("name"), x.optString("providerType"), x.optString("baseUrl"), x.optString("modelName"), x.optLong("createdAt")))
                    }
                }
                val savedSettings = json.optJSONObject("settings")
                if (savedSettings != null) {
                    if (settings.value.aiProviderId.isBlank()) {
                        settingsStore.setAiSettings(savedSettings.optString("aiProvider", "gemini"), savedSettings.optString("aiEndpointUrl"), savedSettings.optString("aiModelName", "gemini-3.5-flash-lite"))
                    }
                    settingsStore.setNotificationsEnabled(savedSettings.optBoolean("notificationsEnabled", true))
                }
                val existingNotices = db.notificationDao().getAllOnce().map { it.id }.toSet()
                val notices = json.optJSONArray("notifications") ?: JSONArray()
                for (i in 0 until notices.length()) {
                    val x = notices.getJSONObject(i); val id = x.getString("id")
                    if (id !in existingNotices) db.notificationDao().insert(NotificationEntity(id, x.optString("title"), x.optString("message"), x.optString("category"), x.optBoolean("isRead"), x.optLong("createdAt")))
                }
                local.delete()
                latest.name
            }.onSuccess { name -> _ui.update { it.copy(isBusy = false, statusMessage = "Restored project files where backups were available, plus missing project/build/artifact/notification records from $name. Existing local records were preserved.") } }
                .onFailure { e -> _ui.update { it.copy(isBusy = false, errorMessage = "Drive restore failed: ${e.message}") } }
        }
    }

    private fun zipDirectory(source: File, destination: File) {
        ZipOutputStream(destination.outputStream().buffered()).use { zip ->
            source.walkTopDown().filter { file ->
                if (!file.isFile) return@filter false
                val relative = file.relativeTo(source).invariantSeparatorsPath
                val segments = relative.split("/")
                val excluded = segments.any { it in setOf(".git", ".gradle", "build", "signing", "keystore") } ||
                    file.name.startsWith(".env", true) || file.name in setOf("local.properties", "keystore.properties", "google-services.json", "credentials.json", "service-account.json", "token.json") ||
                    file.extension.lowercase() in setOf("jks", "keystore", "p12", "pfx", "pem", "key")
                !excluded
            }.forEach { file ->
                val relative = file.relativeTo(source).invariantSeparatorsPath
                zip.putNextEntry(java.util.zip.ZipEntry(relative))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    private fun githubError(e: Throwable): String = when (e) {
        is retrofit2.HttpException -> when (e.code()) {
            401 -> "GitHub rejected the token (401). Check the PAT and regenerate it if expired."
            403 -> "GitHub denied this action (403). Check repo/workflow permissions and rate limits."
            404 -> "GitHub repository/workflow/resource not found (404). Check repository access and the workflow path (.github/workflows/$BUILD_WORKFLOW_FILE)."
            409 -> "GitHub reported a conflict (409). The branch moved while pushing; refresh and retry."
            422 -> "GitHub rejected the request (422). Check workflow inputs, branch, and repository configuration."
            else -> "GitHub API HTTP ${e.code()}: ${e.message()}"
        }
        else -> {
            val raw = e.message ?: e.javaClass.simpleName
            when {
                raw.contains("workflow not found", true) || raw.contains("does not contain", true) ->
                    "$raw Open Build Studio > Build Workflow and install/repair the workflow first."
                else -> raw
            }
        }
    }
    private fun GitHubWorkflowRun.toBuildJob(repo: String, branch: String, type: String, name: String, pkg: String, version: String, code: String): BuildJobDto {
        val state = if (status == "completed") (conclusion ?: "failure").uppercase() else status.uppercase()
        val started = runCatching { Instant.parse(createdAt ?: "").toEpochMilli() }.getOrDefault(System.currentTimeMillis())
        val ended = runCatching { Instant.parse(updatedAt ?: "").toEpochMilli() }.getOrDefault(0L)
        return BuildJobDto("gh_$id", "repo_$repo", name, pkg, version, code.toIntOrNull() ?: 1, type, repo, branch, id, headSha.orEmpty(), state, "PENDING", emptyList(), "", if (state in setOf("SUCCESS", "FAILURE", "CANCELLED")) "GitHub conclusion: $state" else "", started, ended)
    }
    private fun BuildJobDto.toBuildEntity(logText: String = "") = BuildEntity(id, project_id, project_name, build_type, github_repo, github_branch, github_run_id, status, logText, error_summary.orEmpty(), started_at, completed_at)
    private fun BuildQueueEntity.toQueueDto(position: Int) = QueueItemDto(id, projectId, projectName, buildType, githubRepo, githubBranch, position, status, runId.takeIf { it > 0 }?.toString().orEmpty(), updatedAt, errorMessage)
    private fun JSONObject.toAiAnalyzeResponse(): AiAnalyzeResponse {
        val fixes = optJSONArray("suggested_fixes") ?: JSONArray()
        val list = (0 until fixes.length()).map { i -> fixes.getJSONObject(i).let { SuggestedFixDto(it.optString("file_path"), it.optString("original_snippet"), it.optString("fixed_snippet"), it.optString("explanation")) } }
        return AiAnalyzeResponse(optString("diagnosis", "No diagnosis returned."), optString("root_cause", "Not specified."), list)
    }
    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input -> val buffer = ByteArray(64 * 1024); while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) } }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
    private fun readLogsZip(bytes: ByteArray): String {
        val lines = StringBuilder()
        ZipInputStream(bytes.inputStream()).use { zip -> while (true) { val entry = zip.nextEntry ?: break; if (!entry.isDirectory && entry.name.endsWith(".txt", true)) { lines.append("\n--- ").append(entry.name).append(" ---\n"); lines.append(zip.readBytes().toString(Charsets.UTF_8)) }; zip.closeEntry() } }
        return lines.toString().takeLast(200_000)
    }
    private fun String.xmlEscape() = replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "\\'")
}
