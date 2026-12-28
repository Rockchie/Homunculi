package com.aisandbox.ui.workspace

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aisandbox.di.AppContainer
import com.aisandbox.ui.preview.PreviewPane
import com.aisandbox.ui.shell.AdaptiveShell

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceScreen(
    projectId: String,
    onBack: () -> Unit,
    container: AppContainer,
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
                    FilesPane(
                        vm = vm,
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
