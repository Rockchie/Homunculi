package com.aisandbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aisandbox.data.db.ProjectEntity
import com.aisandbox.di.AppContainer
import com.aisandbox.ui.projects.ProjectListViewModel
import com.aisandbox.ui.settings.ProviderConfigScreen
import com.aisandbox.ui.workspace.WorkspaceScreen

enum class RailSection { CHAT, PROJECTS, ARTIFACTS, SETTINGS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNav(container: AppContainer) {
    val projectVm: ProjectListViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return ProjectListViewModel(container.projectRepo) as T
            }
        }
    )
    val projects by projectVm.items.collectAsState()
    val widthDp = LocalConfiguration.current.screenWidthDp
    val isWide = widthDp >= 720

    var section by remember { mutableStateOf(RailSection.PROJECTS) }
    var activeProjectId by remember { mutableStateOf<String?>(null) }
    var sidebarVisible by remember { mutableStateOf(isWide) }
    var showNewProjectDialog by remember { mutableStateOf(false) }

    var sidebarWidthDp by remember { mutableStateOf(300f) }
    var splitFraction by remember { mutableStateOf(0.65f) }

    Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Persistent left icon rail
        Surface(
            modifier = Modifier.fillMaxHeight().width(64.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        ) {
            Column(
                Modifier.fillMaxSize().padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    modifier = Modifier.size(44.dp).clip(CircleShape).clickable {
                        showNewProjectDialog = true
                    },
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("+", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(Modifier.height(4.dp))

                RailButton("💬", "Chat", section == RailSection.CHAT) {
                    section = RailSection.CHAT
                    if (!sidebarVisible && isWide) sidebarVisible = true
                }
                RailButton("📁", "Projects", section == RailSection.PROJECTS) {
                    section = RailSection.PROJECTS
                    if (!sidebarVisible && isWide) sidebarVisible = true
                }
                RailButton("🧩", "Artifacts", section == RailSection.ARTIFACTS) {
                    section = RailSection.ARTIFACTS
                    sidebarVisible = false
                }
                RailButton("⚙", "Settings", section == RailSection.SETTINGS) {
                    section = RailSection.SETTINGS
                    sidebarVisible = false
                }

                Spacer(Modifier.weight(1f))

                RailButton(
                    icon = if (sidebarVisible) "◀" else "▶",
                    label = "Sidebar",
                    selected = sidebarVisible,
                ) {
                    sidebarVisible = !sidebarVisible
                }
            }
        }

        // Resizable Projects sidebar
        if (sidebarVisible && (section == RailSection.PROJECTS || section == RailSection.CHAT)) {
            Box(Modifier.fillMaxHeight().width(sidebarWidthDp.dp)) {
                SidebarPane(
                    title = if (section == RailSection.CHAT) "Recent chats" else "Projects",
                    projects = projects,
                    selectedId = activeProjectId,
                    onSelect = {
                        activeProjectId = it
                        section = RailSection.PROJECTS
                    },
                    onNewProject = { showNewProjectDialog = true },
                    modifier = Modifier.fillMaxSize(),
                )
                VerticalResizeHandle(
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(10.dp),
                    onDrag = { deltaPx ->
                        val density = 2f
                        sidebarWidthDp = (sidebarWidthDp + deltaPx / density).coerceIn(200f, 420f)
                    },
                )
            }
        }

        // Main content: split workspace or full-page settings/artifacts
        Box(Modifier.weight(1f).fillMaxHeight()) {
            when (section) {
                RailSection.SETTINGS -> ProviderConfigScreen(
                    container = container,
                    onBack = { section = RailSection.PROJECTS },
                )

                RailSection.ARTIFACTS -> ArtifactsOverview(
                    projects = projects,
                    onOpen = {
                        activeProjectId = it
                        section = RailSection.PROJECTS
                    },
                )

                RailSection.PROJECTS, RailSection.CHAT -> {
                    val pid = activeProjectId
                    if (pid == null) {
                        EmptyWorkspace(
                            onSelectProject = { activeProjectId = it },
                            onNewProject = { showNewProjectDialog = true },
                        )
                    } else if (isWide) {
                        Row(Modifier.fillMaxSize()) {
                            val total = 1f
                            val leftWeight = splitFraction.coerceIn(0.35f, 0.75f)
                            val rightWeight = (total - leftWeight).coerceIn(0.25f, 0.65f)
                            Box(Modifier.weight(leftWeight).fillMaxHeight()) {
                                WorkspaceScreen(
                                    projectId = pid,
                                    onBack = { activeProjectId = null },
                                    container = container,
                                    paneMode = WorkspacePaneMode.CHAT_ONLY,
                                )
                            }
                            VerticalResizeHandle(
                                modifier = Modifier.fillMaxHeight().width(10.dp),
                                onDrag = { deltaPx ->
                                    val approxWidthPx = 2400f
                                    splitFraction = (splitFraction + deltaPx / approxWidthPx)
                                        .coerceIn(0.35f, 0.75f)
                                },
                            )
                            Box(Modifier.weight(rightWeight).fillMaxHeight()) {
                                WorkspaceScreen(
                                    projectId = pid,
                                    onBack = { activeProjectId = null },
                                    container = container,
                                    paneMode = WorkspacePaneMode.PREVIEW_AND_FILES,
                                )
                            }
                        }
                    } else {
                        WorkspaceScreen(
                            projectId = pid,
                            onBack = { activeProjectId = null },
                            container = container,
                            paneMode = WorkspacePaneMode.FULL,
                        )
                    }
                }
            }
        }
    }

    if (showNewProjectDialog) {
        NewProjectDialog(
            onDismiss = { showNewProjectDialog = false },
            onCreate = { name, instructions ->
                projectVm.create(name, instructions) { id ->
                    activeProjectId = id
                    section = RailSection.PROJECTS
                    showNewProjectDialog = false
                }
            },
        )
    }
}

@Composable
private fun RailButton(
    icon: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(icon, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun SidebarPane(
    title: String,
    projects: List<ProjectEntity>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onNewProject: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
    ) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onNewProject) { Text("+ New") }
            }

            if (projects.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        "No projects yet",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(projects, key = { it.id }) { p ->
                        val selected = p.id == selectedId
                        Surface(
                            onClick = { onSelect(p.id) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.secondaryContainer
                            else Color.Transparent,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "📄",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        p.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        if (p.folderUri == null) "No folder" else "Folder granted",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyWorkspace(
    onSelectProject: (String) -> Unit,
    onNewProject: () -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp),
        ) {
            Text("Select a project", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                "Pick a project on the left, or create a new one.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onNewProject) { Text("+ New project") }
        }
    }
}

@Composable
private fun ArtifactsOverview(
    projects: List<ProjectEntity>,
    onOpen: (String) -> Unit,
) {
    Box(Modifier.fillMaxSize().padding(24.dp)) {
        Column {
            Text("Artifacts", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                "Files and previews across your projects. Open a project to inspect artifacts.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(projects, key = { it.id }) { p ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onOpen(p.id) }
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (p.folderUri == null) "No folder granted" else "Folder granted",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New project") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("Instructions (optional)") },
                    maxLines = 3,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onCreate(name.trim(), instructions.trim()) },
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
