package com.aisandbox.ui.workspace

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aisandbox.WorkSessionService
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
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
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
    private val appContext: Context,
) : ViewModel() {

    private val _project = MutableStateFlow<ProjectEntity?>(null)
    val project: StateFlow<ProjectEntity?> = _project.asStateFlow()

    private val _thread = MutableStateFlow<ThreadEntity?>(null)
    val thread: StateFlow<ThreadEntity?> = _thread.asStateFlow()

    private val _pendingTool = MutableStateFlow<String?>(null)
    val pendingTool: StateFlow<String?> = _pendingTool.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _consoleLogs = MutableStateFlow<List<String>>(emptyList())
    val consoleLogs: StateFlow<List<String>> = _consoleLogs.asStateFlow()

    private val _refreshTick = MutableStateFlow(0)
    val refreshTick: StateFlow<Int> = _refreshTick.asStateFlow()

    private val _localRunning = MutableStateFlow(false)

    val messages: StateFlow<List<MessageEntity>> = _thread
        .flatMapLatest { t ->
            if (t == null) flowOf(emptyList())
            else db.messageDao().observeByThread(t.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isRunning: StateFlow<Boolean> =
        combine(_thread, orchestrator.runStates, _localRunning) { t, states, local ->
            local || (t != null && states[t.id]?.isRunning == true)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val previewSession: StateFlow<PreviewManager.PreviewSession?> = previewManager.sessions
        .map { it[projectId] }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        viewModelScope.launch {
            val p = projects.getById(projectId)
            _project.value = p
            if (p != null) {
                try {
                    db.messageDao().clearHugeToolCalls()
                    db.messageDao().deleteOrphanToolMessages()
                    db.messageDao().deleteOversizedMessages()
                } catch (_: Throwable) { }
                _thread.value = threads.getById(p.rootThreadId)
            }
        }
    }

    fun setFolder(uri: Uri) {
        viewModelScope.launch {
            try {
                safBroker.persistGrant(uri)
                projects.setFolder(projectId, uri.toString())
                _project.value = projects.getById(projectId)
                _refreshTick.update { it + 1 }
            } catch (t: Throwable) {
                _error.value = t.message ?: "Failed to grant folder"
            }
        }
    }

    fun send(text: String) {
        val t = _thread.value ?: return
        if (isRunning.value) return
        _error.value = null
        viewModelScope.launch {
            val defaultAgent = db.agentDao().getDefault()
            if (defaultAgent == null) {
                _error.value = "No agent configured. Open Settings and add a provider first."
                return@launch
            }
            _localRunning.value = true
            WorkSessionService.start(appContext)
            try {
                orchestrator.submitUserMessage(t.id, text) { event ->
                    when (event) {
                        is OrchestratorEvent.ToolCallStarted -> _pendingTool.value = event.toolId
                        is OrchestratorEvent.ToolCallFinished -> {
                            _pendingTool.value = null
                            if (event.success) {
                                _refreshTick.update { it + 1 }
                                val isFileMutation = event.toolId in setOf(
                                    "core.write_file",
                                    "core.edit_file",
                                    "core.create_directory",
                                    "core.delete_file",
                                    "core.unzip",
                                )
                                if (isFileMutation && previewManager.sessions.value[projectId] != null) {
                                    val uri = _project.value?.folderUri
                                    if (uri != null) {
                                        viewModelScope.launch {
                                            previewManager.refreshPreview(projectId, uri)
                                        }
                                    }
                                }
                            }
                        }
                        is OrchestratorEvent.Completed -> {
                            _pendingTool.value = null
                            _refreshTick.update { it + 1 }
                        }
                        is OrchestratorEvent.Error -> {
                            _error.value = event.message
                            _pendingTool.value = null
                        }
                        else -> {}
                    }
                }
            } catch (t: Throwable) {
                _error.value = t.message ?: "run failed"
                _pendingTool.value = null
            } finally {
                _localRunning.value = false
                WorkSessionService.stop(appContext)
            }
        }
    }

    fun clearError() { _error.value = null }

    fun handleConsoleLog(line: String) {
        previewManager.appendConsoleLog(projectId, line)
        _consoleLogs.update { (it + line).takeLast(200) }
    }

    fun clearConsoleLogs() {
        previewManager.getConsoleLogs(projectId, true)
        _consoleLogs.value = emptyList()
    }

    fun startPreview() {
        val uri = _project.value?.folderUri ?: return
        viewModelScope.launch {
            previewManager.startPreview(projectId, uri)
                .onFailure { _error.value = it.message ?: "preview failed" }
        }
    }

    fun stopPreview() {
        previewManager.stopPreview(projectId)
    }

    fun refreshPreview() {
        val uri = _project.value?.folderUri ?: return
        viewModelScope.launch {
            previewManager.refreshPreview(projectId, uri)
        }
    }

    fun refreshFiles() {
        _refreshTick.update { it + 1 }
    }

    suspend fun listFiles(uri: Uri, path: String): List<String> = safBroker.listFiles(uri, path)
    suspend fun readFile(uri: Uri, path: String): String? =
        safBroker.readFile(uri, path)?.let { String(it, Charsets.UTF_8) }
    suspend fun writeFile(uri: Uri, path: String, content: String): Boolean =
        safBroker.writeFile(uri, path, content.toByteArray(Charsets.UTF_8))
}
