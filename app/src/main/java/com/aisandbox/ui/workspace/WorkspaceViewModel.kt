package com.aisandbox.ui.workspace

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aisandbox.WorkSessionService
import com.aisandbox.agent.AgentOrchestrator
import com.aisandbox.agent.CheckpointMeta
import com.aisandbox.agent.CheckpointStore
import com.aisandbox.agent.OrchestratorEvent
import com.aisandbox.agent.PendingApproval
import com.aisandbox.agent.PreferenceDistiller
import com.aisandbox.agent.PreferenceProposal
import com.aisandbox.data.ProjectRepository
import com.aisandbox.data.ThreadRepository
import com.aisandbox.data.db.AppDatabase
import com.aisandbox.data.db.MessageEntity
import com.aisandbox.data.db.ProjectEntity
import com.aisandbox.data.db.ThreadEntity
import com.aisandbox.data.db.UserPreferenceEntity
import com.aisandbox.fs.FileEntry
import com.aisandbox.fs.SafBroker
import com.aisandbox.preview.PreviewManager
import com.aisandbox.tools.builtin.UpdatePreferencesTool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class WorkspaceViewModel(
    private val projectId: String,
    private val requestedThreadId: String = "",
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

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _pendingTool = MutableStateFlow<String?>(null)
    val pendingTool: StateFlow<String?> = _pendingTool.asStateFlow()

    /* The orchestrator's outstanding approval requests, one per gated tool call.
       While one is up the run is suspended — isRunning is still true — so the
       card in the chat stays live, and resolveApproval is the only way it
       answers. */
    val pendingApprovals: StateFlow<Map<String, PendingApproval>> = orchestrator.pendingApprovals

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _consoleLogs = MutableStateFlow<List<String>>(emptyList())
    val consoleLogs: StateFlow<List<String>> = _consoleLogs.asStateFlow()

    private val _refreshTick = MutableStateFlow(0)
    val refreshTick: StateFlow<Int> = _refreshTick.asStateFlow()

    private val _localRunning = MutableStateFlow(false)

    /* Unsent text. Lives in the ViewModel, which the activity-scoped store keeps
       alive across tab switches, so wandering off to another screen and coming
       back still has what you were typing. Nothing is sent on the way out. */
    private val _draft = MutableStateFlow("")
    val draft: StateFlow<String> = _draft.asStateFlow()

    /* Snapshots of the project folder, one taken before each run. The chat
       header lists them and can write one back over the folder. */
    private val checkpointStore = CheckpointStore(appContext)

    private val _checkpoints = MutableStateFlow<List<CheckpointMeta>>(emptyList())
    val checkpoints: StateFlow<List<CheckpointMeta>> = _checkpoints.asStateFlow()

    /* End-of-chat preference distillation. An offer, not a habit: the distiller
       is only called when the user taps Check in the chat, and its answer sits
       here until they Accept or Dismiss it. */
    private val distiller = PreferenceDistiller(db, appContext)

    private val _proposal = MutableStateFlow<PreferenceProposal?>(null)
    val proposal: StateFlow<PreferenceProposal?> = _proposal.asStateFlow()

    private val _distilling = MutableStateFlow(false)
    val distilling: StateFlow<Boolean> = _distilling.asStateFlow()

    private var currentJob: Job? = null

    val messages: StateFlow<List<MessageEntity>> = _thread
        .flatMapLatest { t ->
            if (t == null) flowOf(emptyList())
            else db.messageDao().observeByThread(t.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /* Every thread in this project, for the thread sheet and the sub-agent
       links in the chat. */
    val allThreads: StateFlow<List<ThreadEntity>> = _project
        .flatMapLatest { p ->
            if (p == null) flowOf(emptyList())
            else db.threadDao().observeAllForProject(p.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isRunning: StateFlow<Boolean> =
        combine(_thread, orchestrator.runStates, _localRunning) { t, states, local ->
            local || (t != null && states[t.id]?.isRunning == true)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val previewSession: StateFlow<PreviewManager.PreviewSession?> = previewManager.sessions
        .map { it[projectId] }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setDraft(text: String) { _draft.value = text }
    fun clearDraft() { _draft.value = "" }

    init {
        viewModelScope.launch {
            val p = projects.getById(projectId)
            _project.value = p
            val tid = requestedThreadId.ifEmpty { p?.rootThreadId ?: "" }
            if (tid.isNotEmpty()) {
                /* One synchronous read so the first frame already has a title,
                   then keep watching the row. */
                _thread.value = threads.getById(tid)
                launch {
                    threads.observeById(tid).collect { fresh -> _thread.value = fresh }
                }
            }
            _loaded.value = true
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
        clearDraft()
        currentJob = viewModelScope.launch {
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
                                    "core.append_file",
                                )
                                if (isFileMutation && previewManager.sessions.value[projectId] != null) {
                                    val uri = _project.value?.folderUri
                                    if (uri != null) {
                                        viewModelScope.launch {
                                            try { previewManager.refreshPreview(projectId, uri) } catch (_: Throwable) { }
                                        }
                                    }
                                }
                            }
                        }
                        /* A gated tool has stopped the loop until the user
                           answers. The card above the composer reads
                           pendingApprovals straight off the orchestrator, so
                           here we only keep the pending label right. */
                        is OrchestratorEvent.ApprovalRequested -> _pendingTool.value = event.toolId
                        is OrchestratorEvent.ApprovalResolved -> Unit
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
                if (t !is kotlinx.coroutines.CancellationException) {
                    _error.value = t.message ?: "run failed"
                }
                _pendingTool.value = null
            } finally {
                _localRunning.value = false
                WorkSessionService.stop(appContext)
            }
        }
    }

    /* Re-run the loop on the same history — the cheap "that wasn't right, try
       again" without retyping anything. */
    fun retry() {
        val t = _thread.value ?: return
        if (isRunning.value) return
        _error.value = null
        currentJob = viewModelScope.launch {
            _localRunning.value = true
            WorkSessionService.start(appContext)
            try {
                orchestrator.run(t.id) { event ->
                    when (event) {
                        is OrchestratorEvent.ToolCallStarted -> _pendingTool.value = event.toolId
                        is OrchestratorEvent.ToolCallFinished -> _pendingTool.value = null
                        is OrchestratorEvent.ApprovalRequested -> _pendingTool.value = event.toolId
                        is OrchestratorEvent.ApprovalResolved -> Unit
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
                if (t !is kotlinx.coroutines.CancellationException) {
                    _error.value = t.message ?: "retry failed"
                }
                _pendingTool.value = null
            } finally {
                _localRunning.value = false
                WorkSessionService.stop(appContext)
            }
        }
    }

    fun stop() {
        currentJob?.cancel()
        currentJob = null
        _pendingTool.value = null
    }

    /* Answers an approval card: the orchestrator resumes (or drops) the gated
       tool call and the run carries on. */
    fun resolveApproval(id: String, approved: Boolean) {
        orchestrator.resolveApproval(id, approved)
    }

    fun clearError() { _error.value = null }

    /* "Something to remember from this chat?" — one model call that proposes a
       new master preferences document. Nothing is written here: the proposal
       waits for Accept on the card. NO_CHANGE comes back as a failure, which is
       silence rather than an error. */
    fun proposePreferences() {
        val t = _thread.value ?: return
        if (_distilling.value) return
        _proposal.value = null
        viewModelScope.launch {
            _distilling.value = true
            try {
                _proposal.value = distiller.propose(t.id).getOrNull()
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (_: Throwable) {
                _proposal.value = null
            } finally {
                _distilling.value = false
            }
        }
    }

    /* The only place a distilled document is written: a real upsert of the
       master preferences row, same key core.update_preferences uses, replace
       mode. That row is what the orchestrator injects into every chat. */
    fun acceptProposal() {
        val p = _proposal.value ?: return
        viewModelScope.launch {
            try {
                db.userPreferenceDao().upsert(
                    UserPreferenceEntity(
                        UpdatePreferencesTool.MASTER_PREFERENCES_KEY,
                        p.proposedContent,
                        System.currentTimeMillis(),
                    )
                )
                _proposal.value = null
            } catch (t: Throwable) {
                _error.value = t.message ?: "could not save preferences"
            }
        }
    }

    fun dismissProposal() { _proposal.value = null }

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
            try {
                previewManager.startPreview(projectId, uri)
                    .onFailure { _error.value = it.message ?: "preview failed" }
            } catch (t: Throwable) {
                _error.value = t.message ?: "preview failed"
            }
        }
    }

    fun startPreviewWithEntry(entry: String) {
        val uri = _project.value?.folderUri ?: return
        viewModelScope.launch {
            try {
                previewManager.startPreview(projectId, uri, entry)
                    .onFailure { _error.value = it.message ?: "preview failed" }
            } catch (t: Throwable) {
                _error.value = t.message ?: "preview failed"
            }
        }
    }

    fun setPreviewEntry(path: String) {
        previewManager.setEntry(projectId, path)
    }

    fun stopPreview() {
        previewManager.stopPreview(projectId)
    }

    fun refreshPreview() {
        val uri = _project.value?.folderUri ?: return
        viewModelScope.launch {
            try { previewManager.refreshPreview(projectId, uri) } catch (_: Throwable) { }
        }
    }

    fun refreshFiles() {
        _refreshTick.update { it + 1 }
    }

    fun exportFile(sourceRelativePath: String, destUri: Uri, onDone: (Boolean) -> Unit = {}) {
        val folder = _project.value?.folderUri ?: return
        viewModelScope.launch {
            val ok = safBroker.exportFile(Uri.parse(folder), sourceRelativePath, destUri)
            onDone(ok)
        }
    }

    suspend fun listFiles(uri: Uri, path: String): List<String> = safBroker.listFiles(uri, path)
    suspend fun readFile(uri: Uri, path: String): String? =
        safBroker.readFile(uri, path)?.let { String(it, Charsets.UTF_8) }
    suspend fun writeFile(uri: Uri, path: String, content: String): Boolean =
        safBroker.writeFile(uri, path, content.toByteArray(Charsets.UTF_8))

    suspend fun findRecentFiles(days: Int = 7, limit: Int = 5): List<FileEntry> {
        val folder = _project.value?.folderUri ?: return emptyList()
        val cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
        val all = mutableListOf<FileEntry>()
        val skip = setOf("node_modules", ".git", ".idea", "__macosx")
        suspend fun walk(path: String, depth: Int) {
            if (depth > 4) return
            val entries = try { safBroker.listFilesDetailed(Uri.parse(folder), path) } catch (_: Throwable) { emptyList() }
            for (e in entries) {
                if (e.isDirectory) {
                    if (e.name.lowercase() in skip) continue
                    walk(e.relativePath, depth + 1)
                } else {
                    all += e
                }
            }
        }
        walk("", 0)
        return all.filter { it.lastModified > cutoff }
            .sortedByDescending { it.lastModified }
            .take(limit)
    }

    /* The checkpoints panel reads the store's own list, newest first. */
    fun loadCheckpoints() {
        viewModelScope.launch {
            _checkpoints.value = withContext(Dispatchers.IO) {
                try { checkpointStore.list(projectId) } catch (_: Throwable) { emptyList() }
            }
        }
    }

    /* Writes a snapshot back into the folder, then refreshes the preview if one
       is running so the rolled-back files show up straight away. Nothing is
       restored on its own: this only runs when the user (or the agent) asks. */
    fun restoreCheckpoint(checkpointId: String, onDone: (Boolean, String?) -> Unit = { _, _ -> }) {
        val folder = _project.value?.folderUri
        if (folder == null) {
            _error.value = "Grant a project folder before restoring a checkpoint."
            onDone(false, "No project folder granted")
            return
        }
        viewModelScope.launch {
            val result = checkpointStore.restore(checkpointId, Uri.parse(folder), safBroker)
            result.fold(
                onSuccess = { written ->
                    _refreshTick.update { it + 1 }
                    if (previewManager.sessions.value[projectId] != null) {
                        try { previewManager.refreshPreview(projectId, folder) } catch (_: Throwable) { }
                    }
                    onDone(true, "Restored $written files from the checkpoint")
                },
                onFailure = { t ->
                    val message = t.message ?: "restore failed"
                    _error.value = message
                    onDone(false, message)
                },
            )
        }
    }
}
