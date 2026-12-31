package com.aisandbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aisandbox.data.ProjectRepository
import com.aisandbox.data.db.ProjectEntity
import com.aisandbox.di.AppContainer
import com.aisandbox.ui.artifacts.ArtifactsScreen
import com.aisandbox.ui.modules.ModulesScreen
import com.aisandbox.ui.projects.ProjectListViewModel
import com.aisandbox.ui.settings.ProviderConfigScreen
import com.aisandbox.ui.shell.VerticalResizeHandle
import com.aisandbox.ui.workspace.WorkspacePaneMode
import com.aisandbox.ui.workspace.WorkspaceScreen
import design.forge.ForgeBottomNav
import design.forge.ForgeNavItem
import design.forge.ForgeRail
import design.forge.forgeColors

enum class AppTab(val label: String, val icon: ImageVector) {
    CHAT("Chat", Icons.Rounded.Chat),
    PROJECTS("Projects", Icons.Rounded.Folder),
    ARTIFACTS("Artifacts", Icons.Rounded.Extension),
    MODULES("Modules", Icons.Rounded.Widgets),
}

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
    val projectItems by projectVm.projectItems.collectAsState()
    val widthDp = LocalConfiguration.current.screenWidthDp
    val isCompact = widthDp < 600
    val c = forgeColors

    var tab by remember { mutableStateOf(AppTab.CHAT) }
    var activeProjectId by remember { mutableStateOf<String?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    var chatOpen by remember { mutableStateOf(false) }
    var showNewProjectDialog by remember { mutableStateOf(false) }

    val activeProject = projects.firstOrNull { it.id == activeProjectId }

    if (settingsOpen) {
        Box(Modifier.fillMaxSize().background(c.surfacePage)) {
            ProviderConfigScreen(container = container, onBack = { settingsOpen = false })
        }
        return
    }

    if (fullscreen && activeProjectId != null) {
        Box(Modifier.fillMaxSize().background(c.surfacePage)) {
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
        return
    }

    if (isCompact) {
        Column(Modifier.fillMaxSize().background(c.surfacePage)) {
            Box(Modifier.weight(1f)) {
                when (tab) {
                    AppTab.CHAT -> if (activeProject == null) {
                        ChatListScreen(
                            projects = projects,
                            onOpen = { activeProjectId = it },
                            onQuickChat = {
                                projectVm.ensureScratch { id -> activeProjectId = id }
                            },
                            onCreateAndOpen = { text ->
                                val name = text.take(40).ifBlank { "New chat" }
                                projectVm.create(name, "") { id -> activeProjectId = id }
                            },
                            onSettings = { settingsOpen = true },
                        )
                    } else {
                        WorkspaceScreen(
                            projectId = activeProject.id,
                            onBack = { activeProjectId = null },
                            container = container,
                            paneMode = WorkspacePaneMode.CHAT_ONLY,
                        )
                    }
                    AppTab.PROJECTS -> if (activeProject == null) {
                        ProjectListScreen(
                            projects = projectItems,
                            onOpen = { activeProjectId = it },
                            onNewProject = { showNewProjectDialog = true },
                            onSettings = { settingsOpen = true },
                        )
                    } else {
                        WorkspaceScreen(
                            projectId = activeProject.id,
                            onBack = { activeProjectId = null },
                            container = container,
                            paneMode = WorkspacePaneMode.PREVIEW_ONLY,
                            chatOpen = chatOpen,
                            onToggleChat = { chatOpen = !chatOpen },
                            onToggleFullscreen = { fullscreen = true },
                            fullscreen = false,
                        )
                    }
                    AppTab.ARTIFACTS -> if (activeProject == null) {
                        ProjectPickerScreen(
                            title = "Artifacts",
                            projects = projects,
                            onSelect = { activeProjectId = it },
                            onSettings = { settingsOpen = true },
                        )
                    } else {
                        ArtifactsScreen(
                            project = activeProject,
                            container = container,
                            onBack = { activeProjectId = null },
                        )
                    }
                    AppTab.MODULES -> ModulesScreen(container = container)
                }
            }
            ForgeBottomNav(
                items = AppTab.values().map { ForgeNavItem(it.label, it.icon) },
                currentIndex = tab.ordinal,
                onSelect = { idx ->
                    val newTab = AppTab.values()[idx]
                    if (newTab != tab) activeProjectId = null
                    tab = newTab
                },
            )
        }
    } else {
        Row(Modifier.fillMaxSize().background(c.surfacePage)) {
            ForgeRail(
                items = AppTab.values().map { ForgeNavItem(it.label, it.icon) },
                currentIndex = tab.ordinal,
                onSelect = { idx ->
                    val newTab = AppTab.values()[idx]
                    if (newTab != tab) activeProjectId = null
                    tab = newTab
                },
                onSettings = { settingsOpen = true },
                onNew = { showNewProjectDialog = true },
            )
            ExpandedLayout(
                tab = tab,
                projects = projects,
                projectList = projectItems,
                activeProject = activeProject,
                onSelectProject = { activeProjectId = it },
                onNewProject = { showNewProjectDialog = true },
                onQuickChat = { projectVm.ensureScratch { id -> activeProjectId = id } },
                container = container,
                chatOpen = chatOpen,
                onToggleChat = { chatOpen = !chatOpen },
                onToggleFullscreen = { fullscreen = true },
            )
        }
    }

    if (showNewProjectDialog) {
        NewProjectDialog(
            onDismiss = { showNewProjectDialog = false },
            onCreate = { name, instructions ->
                projectVm.create(name, instructions) { id ->
                    activeProjectId = id
                    tab = AppTab.CHAT
                    showNewProjectDialog = false
                }
            },
        )
    }
}

@Composable
private fun ExpandedLayout(
    tab: AppTab,
    projects: List<ProjectEntity>,
    projectList: List<ProjectEntity>,
    activeProject: ProjectEntity?,
    onSelectProject: (String?) -> Unit,
    onNewProject: () -> Unit,
    onQuickChat: () -> Unit,
    container: AppContainer,
    chatOpen: Boolean,
    onToggleChat: () -> Unit,
    onToggleFullscreen: () -> Unit,
) {
    val c = forgeColors

    if (tab == AppTab.MODULES) {
        Box(Modifier.fillMaxSize()) {
            ModulesScreen(container = container)
        }
        return
    }

    var listWidth by remember { mutableFloatStateOf(300f) }
    /* The Projects tab hides the built-in scratch chat; Chat shows every chat. */
    val listItems = if (tab == AppTab.PROJECTS) projectList else projects

    Row(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxHeight().width(listWidth.dp)) {
            Surface(Modifier.fillMaxSize(), color = c.surfacePage) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            when (tab) {
                                AppTab.CHAT -> "Chats"
                                AppTab.PROJECTS -> "Projects"
                                AppTab.ARTIFACTS -> "Artifacts"
                                AppTab.MODULES -> "Modules"
                            },
                            style = MaterialTheme.typography.title,
                            color = c.text,
                            modifier = Modifier.weight(1f),
                        )
                        if (tab == AppTab.PROJECTS) {
                            TextButton(onClick = onNewProject) { Text("+ New", color = c.text) }
                        }
                        if (tab == AppTab.CHAT &&
                            listItems.none { it.id == ProjectRepository.SCRATCH_ID }
                        ) {
                            TextButton(onClick = onQuickChat) { Text("Quick chat", color = c.text) }
                        }
                    }
                    HorizontalDivider(color = c.border)

                    if (listItems.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("No projects yet", style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                        }
                    } else {
                        LazyColumn(
                            Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(listItems, key = { it.id }) { p ->
                                val selected = p.id == activeProject?.id
                                Surface(
                                    onClick = { onSelectProject(p.id) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) c.primarySoft else Color.Transparent,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            when (tab) {
                                                AppTab.CHAT -> Icons.Rounded.Chat
                                                AppTab.PROJECTS -> Icons.Rounded.Folder
                                                AppTab.ARTIFACTS -> Icons.Rounded.Extension
                                                AppTab.MODULES -> Icons.Rounded.Widgets
                                            },
                                            contentDescription = null,
                                            tint = c.textMuted,
                                            modifier = Modifier.padding(end = 10.dp).size(20.dp),
                                        )
                                        Text(
                                            p.name,
                                            style = MaterialTheme.typography.body,
                                            color = c.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            VerticalResizeHandle(
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(10.dp),
                onDrag = { delta ->
                    listWidth = (listWidth + delta / 2f).coerceIn(240f, 440f)
                },
            )
        }

        Box(Modifier.weight(1f).fillMaxHeight()) {
            if (activeProject == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Homunculi", style = MaterialTheme.typography.display, color = c.text)
                        Spacer(Modifier.height(8.dp))
                        Text("Pick a project on the left", style = MaterialTheme.typography.body, color = c.textMuted)
                    }
                }
            } else {
                when (tab) {
                    AppTab.CHAT -> WorkspaceScreen(
                        projectId = activeProject.id,
                        onBack = { onSelectProject(null) },
                        container = container,
                        paneMode = WorkspacePaneMode.CHAT_ONLY,
                    )
                    AppTab.PROJECTS -> WorkspaceScreen(
                        projectId = activeProject.id,
                        onBack = { onSelectProject(null) },
                        container = container,
                        paneMode = WorkspacePaneMode.PREVIEW_ONLY,
                        chatOpen = chatOpen,
                        onToggleChat = onToggleChat,
                        onToggleFullscreen = onToggleFullscreen,
                        fullscreen = false,
                    )
                    AppTab.ARTIFACTS -> ArtifactsScreen(
                        project = activeProject,
                        container = container,
                    )
                    AppTab.MODULES -> { }
                }
            }
        }
    }
}

@Composable
private fun ChatListScreen(
    projects: List<ProjectEntity>,
    onOpen: (String) -> Unit,
    onQuickChat: () -> Unit,
    onCreateAndOpen: (String) -> Unit,
    onSettings: () -> Unit,
) {
    val c = forgeColors
    var composerText by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(c.surfacePage).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Chat",
                style = MaterialTheme.typography.title,
                color = c.text,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            IconButton(onClick = onSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = c.textMuted)
            }
        }
        HorizontalDivider(color = c.border)

        /* Once the project-less chat exists it is just another row in the list below. */
        if (projects.none { it.id == ProjectRepository.SCRATCH_ID }) {
            Surface(
                onClick = onQuickChat,
                shape = RoundedCornerShape(20.dp),
                color = c.surface,
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp),
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = c.textMuted,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Quick chat",
                            style = MaterialTheme.typography.title,
                            color = c.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "No project",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textMuted,
                        )
                    }
                }
            }
        }

        if (projects.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Homunculi", style = MaterialTheme.typography.display, color = c.text)
                    Spacer(Modifier.height(8.dp))
                    Text("Let's build", style = MaterialTheme.typography.headline, color = c.textMuted)
                }
            }
        } else {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(projects, key = { it.id }) { p ->
                    Surface(
                        onClick = { onOpen(p.id) },
                        shape = RoundedCornerShape(20.dp),
                        color = c.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Chat,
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
                                    if (p.folderUri == null) "No folder" else "Folder granted",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textMuted,
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = c.border)
        Row(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(10.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            OutlinedTextField(
                value = composerText,
                onValueChange = { composerText = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Start a new chat…", color = c.textSubtle) },
                maxLines = 5,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.surfaceSunken,
                    unfocusedContainerColor = c.surfaceSunken,
                    focusedBorderColor = c.text,
                    unfocusedBorderColor = c.borderStrong,
                    focusedTextColor = c.text,
                    unfocusedTextColor = c.text,
                    cursorColor = c.text,
                ),
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    if (composerText.isNotBlank()) {
                        onCreateAndOpen(composerText.trim())
                        composerText = ""
                    }
                },
                enabled = composerText.isNotBlank(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.primary,
                    contentColor = c.onPrimary,
                ),
            ) { Icon(Icons.Rounded.Send, contentDescription = "Send") }
        }
    }
}

@Composable
private fun ProjectListScreen(
    projects: List<ProjectEntity>,
    onOpen: (String) -> Unit,
    onNewProject: () -> Unit,
    onSettings: () -> Unit,
) {
    val c = forgeColors
    Box(Modifier.fillMaxSize().background(c.surfacePage)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Projects",
                    style = MaterialTheme.typography.title,
                    color = c.text,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                IconButton(onClick = onSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = c.textMuted)
                }
            }
            HorizontalDivider(color = c.border)

            if (projects.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No projects yet", style = MaterialTheme.typography.titleLg, color = c.text)
                        Spacer(Modifier.height(8.dp))
                        Text("Tap New project to create one", style = MaterialTheme.typography.body, color = c.textMuted)
                    }
                }
            } else {
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(projects, key = { it.id }) { p ->
                        Surface(
                            onClick = { onOpen(p.id) },
                            shape = RoundedCornerShape(20.dp),
                            color = c.surface,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Folder,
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
                                        if (p.folderUri == null) "No folder" else "Folder granted",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.textMuted,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onNewProject,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            containerColor = c.primary,
            contentColor = c.onPrimary,
            shape = CircleShape,
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("New project")
        }
    }
}

@Composable
private fun ProjectPickerScreen(
    title: String,
    projects: List<ProjectEntity>,
    onSelect: (String) -> Unit,
    onSettings: () -> Unit,
) {
    val c = forgeColors
    Column(Modifier.fillMaxSize().background(c.surfacePage).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.title,
                color = c.text,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            IconButton(onClick = onSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = c.textMuted)
            }
        }
        HorizontalDivider(color = c.border)

        if (projects.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No projects yet", style = MaterialTheme.typography.body, color = c.textMuted)
            }
        } else {
            LazyColumn(
                Modifier.weight(1f),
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
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                p.name,
                                style = MaterialTheme.typography.title,
                                color = c.text,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = c.textMuted)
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
    val c = forgeColors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceRaised,
        titleContentColor = c.text,
        textContentColor = c.text,
        shape = RoundedCornerShape(28.dp),
        title = { Text("New project", style = MaterialTheme.typography.titleLg) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = c.surfaceSunken,
                        unfocusedContainerColor = c.surfaceSunken,
                        focusedBorderColor = c.text,
                        unfocusedBorderColor = c.borderStrong,
                        focusedTextColor = c.text,
                        unfocusedTextColor = c.text,
                        cursorColor = c.text,
                    ),
                )
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("Instructions (optional)") },
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = c.surfaceSunken,
                        unfocusedContainerColor = c.surfaceSunken,
                        focusedBorderColor = c.text,
                        unfocusedBorderColor = c.borderStrong,
                        focusedTextColor = c.text,
                        unfocusedTextColor = c.text,
                        cursorColor = c.text,
                    ),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = { onCreate(name.trim(), instructions.trim()) },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.primary,
                    contentColor = c.onPrimary,
                ),
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.textMuted) }
        },
    )
}
