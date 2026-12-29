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
import com.aisandbox.ui.shell.VerticalResizeHandle
import com.aisandbox.ui.workspace.WorkspacePaneMode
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
    var sidebarWidthDp by remember { mutableStateOf(280f) }
    var fullscreen by remember { mutableStateOf(false) }
    var chatVisible by remember { mutableStateOf(false) }

    if (fullscreen && activeProjectId != null) {
        // Fullscreen preview: no rail, no sidebar; only the preview + exit button
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            WorkspaceScreen(
                projectId = activeProjectId!!,
                onBack = { fullscreen = false },
                container = container,
                paneMode = WorkspacePaneMode.PREVIEW_ONLY,
                chatOpen = false,
                onToggleChat = {},
                onToggleFullscreen = { fullscreen = false },
                fullscreen = true,
            )
        }
    } else {
        Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            // Persistent left icon rail — inset from status bar + nav bar
            Surface(
                modifier = Modifier.fillMaxHeight().width(56.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { showNewProjectDialog = true }
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("+", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }

                    Spacer(Modifier.height(2.dp))

                    RailButton("💬", section == RailSection.CHAT) {
                        section = RailSection.CHAT
                        if (isWide) sidebarVisible = true
                    }
                    RailButton("📁", section == RailSection.PROJECTS) {
                        section = RailSection.PROJECTS
                        if (isWide) sidebarVisible = true
                    }
                    RailButton("🧩", section == RailSection.ARTIFACTS) {
                        section = RailSection.ARTIFACTS
                        sidebarVisible = false
                    }
                    RailButton("⚙", section == RailSection.SETTINGS) {
                        section = RailSection.SETTINGS
                        sidebarVisible = false
                    }

                    Spacer(Modifier.weight(1f))

                    RailButton(
                        icon = if (sidebarVisible) "◀" else "▶",
                        selected = sidebarVisible,
                    ) {
                        sidebarVisible = !sidebarVisible
                    }
                }
            }

            // Project list sidebar (Projects and Chat sections)
            if (sidebarVisible && (section == RailSection.PROJECTS || section == RailSection.CHAT)) {
                Box(Modifier.fillMaxHeight().width(sidebarWidthDp.dp)) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                    ) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .padding(12.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    if (section == RailSection.CHAT) "Chats" else "Projects",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { showNewProjectDialog = true }) { Text("+ New") }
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
                                        val selected = p.id == activeProjectId
                                        Surface(
                                            onClick = { activeProjectId = p.id },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (selected) MaterialTheme.colorScheme.secondaryContainer
                                            else Color.Transparent,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text("📄", modifier = Modifier.padding(end = 8.dp))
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
                    VerticalResizeHandle(
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(10.dp),
                        onDrag = { deltaPx ->
                            sidebarWidthDp = (sidebarWidthDp + deltaPx / 2f).coerceIn(220f, 460f)
                        },
                    )
                }
            }

            // Main content
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (section) {
                    RailSection.SETTINGS -> ProviderConfigScreen(
                        container = container,
                        onBack = { section = RailSection.PROJECTS },
                    )

                    RailSection.ARTIFACTS -> {
                        val pid = activeProjectId
                        if (pid == null) {
                            EmptyWorkspace(
                                onSelectProject = { activeProjectId = it },
                                onNewProject = { showNewProjectDialog = true },
                            )
                        } else {
                            WorkspaceScreen(
                                projectId = pid,
                                onBack = {
                                    section = RailSection.PROJECTS
                                    if (isWide) sidebarVisible = true
                                },
                                container = container,
                                paneMode = WorkspacePaneMode.PREVIEW_ONLY,
                                chatOpen = chatVisible,
                                onToggleChat = { chatVisible = !chatVisible },
                                onToggleFullscreen = { fullscreen = true },
                                fullscreen = false,
                            )
                        }
                    }

                    RailSection.PROJECTS -> {
                        val pid = activeProjectId
                        if (pid == null) {
                            EmptyWorkspace(
                                onSelectProject = { activeProjectId = it },
                                onNewProject = { showNewProjectDialog = true },
                            )
                        } else {
                            WorkspaceScreen(
                                projectId = pid,
                                onBack = { activeProjectId = null },
                                container = container,
                                paneMode = WorkspacePaneMode.PREVIEW_ONLY,
                                chatOpen = chatVisible,
                                onToggleChat = { chatVisible = !chatVisible },
                                onToggleFullscreen = { fullscreen = true },
                                fullscreen = false,
                            )
                        }
                    }

                    RailSection.CHAT -> {
                        val pid = activeProjectId
                        if (pid == null) {
                            EmptyWorkspace(
                                onSelectProject = { activeProjectId = it },
                                onNewProject = { showNewProjectDialog = true },
                            )
                        } else {
                            WorkspaceScreen(
                                projectId = pid,
                                onBack = { activeProjectId = null },
                                container = container,
                                paneMode = WorkspacePaneMode.CHAT_ONLY,
                            )
                        }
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
                    section = RailSection.CHAT
                    showNewProjectDialog = false
                }
            },
        )
    }
}

@Composable
private fun RailButton(
    icon: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).clickable { onClick() },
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
private fun EmptyWorkspace(
    onSelectProject: (String) -> Unit,
    onNewProject: () -> Unit,
) {
    Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.Center) {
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
