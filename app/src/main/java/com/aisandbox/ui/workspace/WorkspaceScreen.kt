package com.aisandbox.ui.workspace

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aisandbox.di.AppContainer
import com.aisandbox.ui.preview.PreviewPane
import com.aisandbox.ui.shell.VerticalResizeHandle

enum class WorkspacePaneMode { CHAT_ONLY, PREVIEW_ONLY, FULLSCREEN }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceScreen(
    projectId: String,
    onBack: () -> Unit,
    container: AppContainer,
    paneMode: WorkspacePaneMode,
    chatOpen: Boolean = false,
    onToggleChat: () -> Unit = {},
    onToggleFullscreen: () -> Unit = {},
    fullscreen: Boolean = false,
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
    var showConsole by remember { mutableStateOf(false) }

    when (paneMode) {
        WorkspacePaneMode.CHAT_ONLY -> {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                ChatPane(
                    vm = vm,
                    modifier = Modifier.fillMaxSize(),
                    onBack = onBack,
                    onGrantFolder = { folderPicker.launch(null) },
                )
            }
        }

        WorkspacePaneMode.PREVIEW_ONLY -> {
            var chatWeight by remember { mutableFloatStateOf(0.42f) }
            val chatOn = chatOpen && !fullscreen

            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Compact preview toolbar
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!fullscreen) {
                        IconButton(onClick = onBack) { Text("←") }
                    }
                    Text(
                        project?.name ?: "Artifacts",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (folderUri == null) {
                        TextButton(onClick = { folderPicker.launch(null) }) { Text("Grant") }
                    }
                    if (previewSession != null) {
                        TextButton(onClick = { showConsole = !showConsole }) {
                            Text(if (showConsole) "Hide logs" else "Logs")
                        }
                        TextButton(onClick = vm::refreshPreview) { Text("↻") }
                        TextButton(onClick = vm::stopPreview) { Text("■") }
                    }
                    if (!fullscreen) {
                        TextButton(onClick = onToggleChat) {
                            Text(if (chatOpen) "💬 Hide" else "💬 Chat")
                        }
                        TextButton(onClick = onToggleFullscreen) { Text("⛶") }
                    } else {
                        TextButton(onClick = onToggleFullscreen) { Text("Exit ⛶") }
                    }
                }
                HorizontalDivider()

                Row(Modifier.fillMaxSize()) {
                    if (chatOn) {
                        Box(Modifier.weight(chatWeight).fillMaxHeight()) {
                            ChatPane(
                                vm = vm,
                                onGrantFolder = { folderPicker.launch(null) },
                            )
                        }
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .width(10.dp)
                                .pointerInputResize { delta ->
                                    chatWeight = (chatWeight + delta / 1000f).coerceIn(0.25f, 0.5f)
                                }
                        ) {
                            VerticalDivider()
                        }
                    }
                    Box(
                        Modifier
                            .weight(if (chatOn) (1f - chatWeight) else 1f)
                            .fillMaxHeight()
                            .clipToBounds()
                    ) {
                        PreviewPane(
                            session = previewSession,
                            hasFolder = folderUri != null,
                            consoleLogs = consoleLogs,
                            showConsole = showConsole,
                            onConsoleLog = vm::handleConsoleLog,
                            onStart = vm::startPreview,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        WorkspacePaneMode.FULLSCREEN -> {
            // handled by PREVIEW_ONLY + fullscreen=true path; kept for enum completeness
            WorkspaceScreen(
                projectId = projectId,
                onBack = onBack,
                container = container,
                paneMode = WorkspacePaneMode.PREVIEW_ONLY,
                chatOpen = false,
                onToggleChat = {},
                onToggleFullscreen = onToggleFullscreen,
                fullscreen = true,
            )
        }
    }
}

@Composable
private fun Modifier.pointerInputResize(onDrag: (Float) -> Unit): Modifier {
    return this.then(
        androidx.compose.ui.input.pointer.pointerInput(Unit) {
            androidx.compose.foundation.gestures.detectDragGestures { _, amount ->
                onDrag(amount.x)
            }
        }
    )
}
