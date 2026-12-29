package com.aisandbox.ui.workspace

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aisandbox.di.AppContainer
import com.aisandbox.ui.preview.PreviewPane
import com.aisandbox.ui.shell.AdaptiveShell
import kotlinx.coroutines.launch

enum class WorkspacePaneMode { FULL, CHAT_ONLY, PREVIEW_AND_FILES }
private enum class RightTab { PREVIEW, CODE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceScreen(
    projectId: String,
    onBack: () -> Unit,
    container: AppContainer,
    paneMode: WorkspacePaneMode = WorkspacePaneMode.FULL,
) {
    val vm: WorkspaceViewModel = viewModel(
        key = "ws:$projectId",
        factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return WorkspaceViewModel(
                    projectId = projectId,
                    projects = container.projectRepo,
                    threads = container.threadRepo,
                    orchestrator = container.orchestrator,
                    safBroker = container.safBroker,
                    previewManager = container.previewManager,
                    db = container.database,
                    appContext = container.appContext,
                ) as T
            }
        },
    )

    val project by vm.project.collectAsState()
    val previewSession by vm.previewSession.collectAsState()
    val consoleLogs by vm.consoleLogs.collectAsState()

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> if (uri != null) vm.setFolder(uri) }

    val folderUri = project?.folderUri

    when (paneMode) {
        WorkspacePaneMode.CHAT_ONLY -> {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) { Text("←") }
                    Text(
                        project?.name ?: "Workspace",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (folderUri == null) {
                        TextButton(onClick = { folderPicker.launch(null) }) { Text("Grant folder") }
                    }
                }
                HorizontalDivider()
                ChatPane(vm, Modifier.weight(1f).fillMaxWidth())
            }
        }

        WorkspacePaneMode.PREVIEW_AND_FILES -> {
            var openFile by remember(projectId) { mutableStateOf<String?>(null) }
            var rightTab by remember(projectId) { mutableStateOf(RightTab.PREVIEW) }
            val currentFile = openFile

            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (currentFile != null) {
                        IconButton(onClick = { openFile = null }) { Text("←") }
                    }
                    Text(
                        currentFile ?: "Files",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (currentFile != null) {
                        TextButton(
                            onClick = { rightTab = RightTab.PREVIEW },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = if (rightTab == RightTab.PREVIEW)
                                    MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        ) { Text("Preview") }
                        TextButton(
                            onClick = { rightTab = RightTab.CODE },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = if (rightTab == RightTab.CODE)
                                    MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        ) { Text("Code") }
                    } else if (folderUri == null) {
                        TextButton(onClick = { folderPicker.launch(null) }) { Text("Grant folder") }
                    }
                }
                HorizontalDivider()

                if (currentFile == null) {
                    FilesListPane(
                        vm = vm,
                        folderUri = folderUri,
                        onFileOpen = {
                            openFile = it
                            rightTab = RightTab.PREVIEW
                        },
                        onGrantFolder = { folderPicker.launch(null) },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    when (rightTab) {
                        RightTab.PREVIEW -> {
                            Box(Modifier.fillMaxSize().clipToBounds()) {
                                PreviewPane(
                                    session = previewSession,
                                    hasFolder = folderUri != null,
                                    consoleLogs = consoleLogs,
                                    onConsoleLog = vm::handleConsoleLog,
                                    onStart = vm::startPreview,
                                    onRefresh = vm::refreshPreview,
                                    onStop = vm::stopPreview,
                                    onClearLogs = vm::clearConsoleLogs,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        RightTab.CODE -> {
                            FileEditorPane(
                                vm = vm,
                                folderUri = folderUri,
                                path = currentFile,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }

        WorkspacePaneMode.FULL -> {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text(project?.name ?: "Workspace") },
                        navigationIcon = { IconButton(onClick = onBack) { Text("←") } },
                        actions = {
                            if (folderUri == null) {
                                TextButton(onClick = { folderPicker.launch(null) }) { Text("Grant folder") }
                            }
                        },
                    )
                },
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    AdaptiveShell(
                        chatPane = { ChatPane(vm) },
                        filesPane = {
                            FilesListPane(
                                vm = vm,
                                folderUri = folderUri,
                                onFileOpen = { },
                                onGrantFolder = { folderPicker.launch(null) },
                            )
                        },
                        previewPane = {
                            PreviewPane(
                                session = previewSession,
                                hasFolder = folderUri != null,
                                consoleLogs = consoleLogs,
                                onConsoleLog = vm::handleConsoleLog,
                                onStart = vm::startPreview,
                                onRefresh = vm::refreshPreview,
                                onStop = vm::stopPreview,
                                onClearLogs = vm::clearConsoleLogs,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FilesListPane(
    vm: WorkspaceViewModel,
    folderUri: String?,
    onFileOpen: (String) -> Unit,
    onGrantFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val refreshTick by vm.refreshTick.collectAsState()
    val scope = rememberCoroutineScope()
    var currentPath by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    suspend fun refresh() {
        val uri = folderUri ?: return
        loading = true
        try {
            entries = vm.listFiles(Uri.parse(uri), currentPath)
        } catch (_: Throwable) {
            entries = emptyList()
        } finally {
            loading = false
        }
    }

    LaunchedEffect(currentPath, folderUri, refreshTick) { refresh() }

    if (folderUri == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No folder granted", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Button(onClick = onGrantFolder) { Text("Grant folder") }
            }
        }
        return
    }

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (currentPath.isNotEmpty()) {
                TextButton(onClick = { currentPath = currentPath.substringBeforeLast('/', "") }) {
                    Text("↑ up")
                }
            }
            Text(
                currentPath.ifEmpty { "root" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = { scope.launch { refresh() } }) { Text("↻") }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        HorizontalDivider()

        if (entries.isEmpty() && !loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Folder is empty",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val sorted = remember(entries) {
                entries.sortedWith(compareBy({ !it.endsWith("/") }, { it.lowercase() }))
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(sorted, key = { it }) { entry ->
                    val isDir = entry.endsWith("/")
                    val name = entry.trimEnd('/')
                    val childPath = if (currentPath.isEmpty()) name else "$currentPath/$name"
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (isDir) currentPath = childPath else onFileOpen(childPath)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (isDir) "📁" else "📄", modifier = Modifier.padding(end = 10.dp))
                        Text(
                            name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (isDir) {
                            Text(
                                "›",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                }
            }
        }
    }
}

@Composable
private fun FileEditorPane(
    vm: WorkspaceViewModel,
    folderUri: String?,
    path: String,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var content by remember(path, folderUri) { mutableStateOf("") }
    var original by remember(path, folderUri) { mutableStateOf("") }
    var loading by remember(path, folderUri) { mutableStateOf(true) }
    var saving by remember(path, folderUri) { mutableStateOf(false) }
    var loadError by remember(path, folderUri) { mutableStateOf<String?>(null) }

    LaunchedEffect(path, folderUri) {
        loading = true
        loadError = null
        val uri = folderUri
        val text = if (uri != null) vm.readFile(Uri.parse(uri), path) else null
        if (text == null) {
            content = ""
            original = ""
            loadError = "File not found, binary, or too large to edit"
        } else if (text.length > 200_000) {
            content = ""
            original = ""
            loadError = "File too large to edit (${text.length} chars)"
        } else {
            content = text
            original = text
        }
        loading = false
    }

    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                path,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (folderUri != null && loadError == null && content != original && !saving) {
                Button(onClick = {
                    scope.launch {
                        saving = true
                        val ok = vm.writeFile(Uri.parse(folderUri), path, content)
                        saving = false
                        if (ok) original = content
                    }
                }) { Text("Save") }
            }
        }
        HorizontalDivider()
        when {
            loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            loadError != null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        loadError ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
            else -> {
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                )
            }
        }
    }
}
