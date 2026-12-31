package com.aisandbox.ui.threads

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aisandbox.data.db.ProjectEntity
import com.aisandbox.data.db.ThreadEntity
import com.aisandbox.data.db.ThreadKind
import com.aisandbox.data.db.ThreadStatus
import com.aisandbox.di.AppContainer
import com.aisandbox.ui.projects.ProjectListViewModel
import com.aisandbox.ui.workspace.WorkspacePaneMode
import com.aisandbox.ui.workspace.WorkspaceScreen
import design.forge.forgeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadsScreen(container: AppContainer) {
    var projectId by remember { mutableStateOf<String?>(null) }
    var threadId by remember { mutableStateOf<String?>(null) }

    val projectVm: ProjectListViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return ProjectListViewModel(container.projectRepo) as T
            }
        }
    )
    val projects by projectVm.items.collectAsState()

    val pid = projectId
    val tid = threadId

    /* Back gesture: thread -> thread tree -> project picker, then out. The
       open chat registers its own handler later and wins while it is showing. */
    BackHandler(enabled = tid != null) { threadId = null }
    BackHandler(enabled = pid != null && tid == null) { projectId = null }

    if (pid == null) {
        ThreadProjectPicker(
            projects = projects,
            onSelect = { projectId = it },
        )
        return
    }

    if (tid != null) {
        WorkspaceScreen(
            projectId = pid,
            threadId = tid,
            onBack = { threadId = null },
            container = container,
            paneMode = WorkspacePaneMode.CHAT_ONLY,
        )
        return
    }

    val project = projects.firstOrNull { it.id == pid }
    if (project == null) {
        projectId = null
        return
    }

    ThreadTreeContent(
        project = project,
        container = container,
        onSelectThread = { threadId = it },
        onBack = { projectId = null },
    )
}

@Composable
private fun ThreadProjectPicker(
    projects: List<ProjectEntity>,
    onSelect: (String) -> Unit,
) {
    val c = forgeColors
    Column(
        Modifier
            .fillMaxSize()
            .background(c.surfacePage)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Threads",
                style = MaterialTheme.typography.title,
                color = c.text,
                modifier = Modifier.weight(1f),
            )
        }
        HorizontalDivider(color = c.border)

        if (projects.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Text("No projects yet", style = MaterialTheme.typography.title, color = c.text)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Create a project and start a chat first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textMuted,
                    )
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(projects, key = { it.id }) { p ->
                    Surface(
                        onClick = { onSelect(p.id) },
                        shape = RoundedCornerShape(20.dp),
                        color = c.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.AccountTree,
                                contentDescription = null,
                                tint = c.textMuted,
                                modifier = Modifier.padding(end = 12.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    p.name,
                                    style = MaterialTheme.typography.title,
                                    color = c.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "Tap to view its threads",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textMuted,
                                )
                            }
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = c.textMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreadTreeContent(
    project: ProjectEntity,
    container: AppContainer,
    onSelectThread: (String) -> Unit,
    onBack: () -> Unit,
) {
    val c = forgeColors
    val threads by container.database.threadDao()
        .observeAllForProject(project.id)
        .collectAsState(initial = emptyList())

    /* Live run state, not the persisted status column. A thread killed by
       process death mid-run stays RUNNING in the DB, which would leave a
       spinner (and the blue dot) turning forever; the in-memory run state is
       the truth about what is running right now. */
    val runStates by container.orchestrator.runStates.collectAsState()

    Column(
        Modifier
            .fillMaxSize()
            .background(c.surfacePage)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = c.text)
            }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(
                    project.name,
                    style = MaterialTheme.typography.title,
                    color = c.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val workerCount = threads.count { it.kind == ThreadKind.WORKER }
                Text(
                    if (workerCount == 0) "Root thread only"
                    else "Root thread + $workerCount worker${if (workerCount == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted,
                )
            }
        }
        HorizontalDivider(color = c.border)

        if (threads.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No threads yet",
                    style = MaterialTheme.typography.body,
                    color = c.textMuted,
                )
            }
        } else {
            val tree = remember(threads) { buildThreadTree(threads) }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(tree, key = { it.first.id }) { (thread, depth) ->
                    ThreadTreeItem(
                        thread = thread,
                        depth = depth,
                        running = runStates[thread.id]?.isRunning == true,
                        onClick = { onSelectThread(thread.id) },
                    )
                }
            }
        }
    }
}

private fun buildThreadTree(threads: List<ThreadEntity>): List<Pair<ThreadEntity, Int>> {
    val byParent = threads.groupBy { it.parentThreadId }
    val result = mutableListOf<Pair<ThreadEntity, Int>>()
    fun visit(parentId: String?, depth: Int) {
        byParent[parentId]?.sortedBy { it.createdAt }?.forEach { t ->
            result.add(t to depth)
            visit(t.id, depth + 1)
        }
    }
    visit(null, 0)
    return result
}

@Composable
private fun ThreadTreeItem(
    thread: ThreadEntity,
    depth: Int,
    running: Boolean,
    onClick: () -> Unit,
) {
    val c = forgeColors
    val indent = (depth * 20).dp

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = c.surface,
        modifier = Modifier.fillMaxWidth().padding(start = indent),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(8.dp)
                        .background(
                            when (thread.status) {
                                ThreadStatus.RUNNING -> c.primary
                                ThreadStatus.DONE -> c.textMuted
                                ThreadStatus.FAILED -> c.danger
                                ThreadStatus.WAITING_ON_YOU -> c.warning
                                ThreadStatus.CANCELLED -> c.textSubtle
                                else -> c.border
                            },
                            CircleShape,
                        )
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    when (thread.kind) {
                        ThreadKind.ROOT -> Icons.Rounded.Chat
                        ThreadKind.WORKER -> Icons.Rounded.SubdirectoryArrowRight
                        ThreadKind.CHANNEL -> Icons.Rounded.Chat
                    },
                    contentDescription = null,
                    tint = c.textMuted,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    thread.title,
                    style = MaterialTheme.typography.title,
                    color = c.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                // Working spinner: driven by the orchestrator's live run state
                // per threadId, so a worker spawned mid-run spins here without
                // opening it — and a finishing worker cannot clear its parent's.
                if (running) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = c.primary,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    thread.status.name.lowercase().replaceFirstChar { it.titlecase() },
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textMuted,
                )
            }

            if (thread.kind == ThreadKind.WORKER && !thread.task.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Task: ${thread.task}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!thread.report.isNullOrBlank() && thread.status == ThreadStatus.DONE) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Report: ${thread.report.take(150)}${if (thread.report.length > 150) "…" else ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
