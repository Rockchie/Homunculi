#!/usr/bin/env bash
set -euo pipefail

mkdir -p app/src/main/java/com/aisandbox/{di,ui/projects,ui/workspace}

cat > app/src/main/java/com/aisandbox/di/AppContainer.kt <<'EOF'
package com.aisandbox.di

import android.app.Application
import com.aisandbox.agent.AgentOrchestrator
import com.aisandbox.agent.ProviderFactory
import com.aisandbox.data.ProjectMemoryRepository
import com.aisandbox.data.ProjectRepository
import com.aisandbox.data.ThreadRepository
import com.aisandbox.data.ToolUsageRepository
import com.aisandbox.data.db.AppDatabase
import com.aisandbox.fs.SafBroker
import com.aisandbox.preview.PreviewManager
import com.aisandbox.security.CredentialStore
import com.aisandbox.tools.ToolRegistry
import com.aisandbox.tools.builtin.*

class AppContainer(private val app: Application) {
    val database: AppDatabase by lazy { AppDatabase.build(app) }
    val safBroker: SafBroker by lazy { SafBroker(app) }
    val credentialStore: CredentialStore by lazy { CredentialStore(app) }
    val providerFactory: ProviderFactory by lazy { ProviderFactory() }
    val previewManager: PreviewManager by lazy { PreviewManager(app, safBroker) }

    val projectRepo by lazy { ProjectRepository(database) }
    val threadRepo by lazy { ThreadRepository(database) }
    val memoryRepo by lazy { ProjectMemoryRepository(database) }
    val usageRepo by lazy { ToolUsageRepository(database) }

    val toolRegistry: ToolRegistry by lazy {
        ToolRegistry().apply {
            register(ListFilesTool()); register(ReadFileTool()); register(WriteFileTool())
            register(EditFileTool()); register(CreateDirectoryTool()); register(DeleteFileTool())
            register(FinishTaskTool()); register(SpawnWorkerTool()); register(RememberTool())
            register(RunPreviewTool()); register(StopPreviewTool())
            register(RefreshPreviewTool()); register(GetConsoleLogsTool())
        }
    }

    val orchestrator: AgentOrchestrator by lazy {
        AgentOrchestrator(
            db = database, tools = toolRegistry, providerFactory = providerFactory,
            credentials = credentialStore, safBroker = safBroker,
            memoryRepo = memoryRepo, usageRepo = usageRepo,
            previewManager = previewManager,
        )
    }
}
EOF

cat > app/src/main/java/com/aisandbox/AiSandboxApp.kt <<'EOF'
package com.aisandbox

import android.app.Application
import com.aisandbox.di.AppContainer

class AiSandboxApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
EOF

cat > app/src/main/java/com/aisandbox/ui/projects/ProjectListViewModel.kt <<'EOF'
package com.aisandbox.ui.projects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aisandbox.data.ProjectRepository
import com.aisandbox.data.db.ProjectEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProjectListViewModel(private val projects: ProjectRepository) : ViewModel() {
    val items: StateFlow<List<ProjectEntity>> = projects.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun create(name: String, instructions: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val p = projects.create(name, instructions)
            onCreated(p.id)
        }
    }
}
EOF

cat > app/src/main/java/com/aisandbox/ui/workspace/WorkspaceViewModel.kt <<'EOF'
package com.aisandbox.ui.workspace

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aisandbox.agent.AgentOrchestrator
import com.aisandbox.agent.OrchestratorEvent
import com.aisandbox.data.ProjectRepository
import com.aisandbox.data.ThreadRepository
import com.aisandbox.data.db.AppDatabase
import com.aisandbox.data.db.MessageEntity
import com.aisandbox.data.db.ProjectEntity
import com.aisandbox.data.db.ThreadEntity
import com.aisandbox.fs.SafBroker
import com.aisandbox.preview.PreviewManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class WorkspaceViewModel(
    private val projectId: String,
    private val projects: ProjectRepository,
    private val threads: ThreadRepository,
    private val orchestrator: AgentOrchestrator,
    private val safBroker: SafBroker,
    private val previewManager: PreviewManager,
    private val db: AppDatabase,
) : ViewModel() {

    private val _project = MutableStateFlow<ProjectEntity?>(null)
    val project: StateFlow<ProjectEntity?> = _project

    private val _thread = MutableStateFlow<ThreadEntity?>(null)
    val thread: StateFlow<ThreadEntity?> = _thread

    private val _pendingTool = MutableStateFlow<String?>(null)
    val pendingTool: StateFlow<String?> = _pendingTool

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    val messages: StateFlow<List<MessageEntity>> = _thread
        .flatMapLatest { t ->
            if (t == null) flowOf(emptyList())
            else db.messageDao().observeByThread(t.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isRunning: StateFlow<Boolean> = combine(_thread, orchestrator.runStates) { t, states ->
        t != null && (states[t.id]?.isRunning == true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val previewSession: StateFlow<PreviewManager.PreviewSession?> = previewManager.sessions
        .map { it[projectId] }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        viewModelScope.launch {
            val p = projects.getById(projectId)
            _project.value = p
            if (p != null) _thread.value = threads.getById(p.rootThreadId)
        }
    }

    fun setFolder(uri: Uri) {
        viewModelScope.launch {
            safBroker.persistGrant(uri)
            projects.setFolder(projectId, uri.toString())
            _project.value = projects.getById(projectId)
        }
    }

    fun send(text: String) {
        val t = _thread.value ?: return
        if (isRunning.value) return
        _error.value = null
        viewModelScope.launch {
            val defaultAgent = db.agentDao().getDefault()
            if (defaultAgent == null) {
                _error.value = "No agent configured. Open Settings, add a provider first."
                return@launch
            }
            try {
                orchestrator.submitUserMessage(t.id, text) { event ->
                    when (event) {
                        is OrchestratorEvent.ToolCallStarted -> _pendingTool.value = event.toolId
                        is OrchestratorEvent.ToolCallFinished -> _pendingTool.value = null
                        is OrchestratorEvent.Completed -> _pendingTool.value = null
                        is OrchestratorEvent.Error -> _error.value = event.message
                        else -> {}
                    }
                }
            } catch (t: Throwable) {
                _error.value = t.message ?: "run failed"
                _pendingTool.value = null
            }
        }
    }

    fun clearError() { _error.value = null }
    fun handleConsoleLog(line: String) = previewManager.appendConsoleLog(projectId, line)

    suspend fun listFiles(uri: Uri, path: String): List<String> = safBroker.listFiles(uri, path)
    suspend fun readFile(uri: Uri, path: String): String? =
        safBroker.readFile(uri, path)?.let { String(it, Charsets.UTF_8) }
    suspend fun writeFile(uri: Uri, path: String, content: String): Boolean =
        safBroker.writeFile(uri, path, content.toByteArray(Charsets.UTF_8))
}
EOF

echo "bootstrap-5 complete."
