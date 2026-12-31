package com.aisandbox.ui.workspace

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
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
import com.aisandbox.ui.preview.HiddenPreviewHost
import com.aisandbox.ui.preview.PreviewPane
import com.aisandbox.ui.shell.VerticalResizeHandle
import design.forge.forgeColors

enum class WorkspacePaneMode { CHAT_ONLY, PREVIEW_ONLY, FULLSCREEN }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceScreen(
    projectId: String,
    threadId: String? = null,
    onBack: () -> Unit,
    container: AppContainer,
    paneMode: WorkspacePaneMode,
    chatOpen: Boolean = false,
    onToggleChat: () -> Unit = {},
    onToggleFullscreen: () -> Unit = {},
    fullscreen: Boolean = false,
    initialEntry: String? = null,
) {
    val vmKey = "ws:$projectId:${threadId ?: "root"}"
    val vm: WorkspaceViewModel = viewModel(
        key = vmKey,
        factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return WorkspaceViewModel(
                    projectId = projectId,
                    requestedThreadId = threadId ?: "",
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
    val isRunning by vm.isRunning.collectAsState()
    val c = forgeColors

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> if (uri != null) vm.setFolder(uri) }

    val folderUri = project?.folderUri
    var showConsole by remember { mutableStateOf(false) }

    /* The system back gesture goes one page back instead of finishing the
       activity: out of fullscreen first, otherwise back to the list you came
       from. A screen composed inside this one — the artifact overlay in
       ChatPane, for instance — registers its own handler later and therefore
       wins, which is the order we want. */
    BackHandler(enabled = paneMode != WorkspacePaneMode.FULLSCREEN) {
        if (fullscreen) onToggleFullscreen() else onBack()
    }

    var autoStarted by remember(projectId, initialEntry) { mutableStateOf(false) }
    LaunchedEffect(paneMode, folderUri, previewSession) {
        if (paneMode == WorkspacePaneMode.PREVIEW_ONLY &&
            folderUri != null &&
            previewSession == null &&
            !autoStarted
        ) {
            autoStarted = true
            // An artifact tapped elsewhere names its own entry, so the preview
            // opens that page rather than whatever auto-detection found.
            if (initialEntry != null) vm.startPreviewWithEntry(initialEntry) else vm.startPreview()
        }
    }

    when (paneMode) {
        WorkspacePaneMode.CHAT_ONLY -> {
            Box(Modifier.fillMaxSize().background(c.surfacePage)) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    ChatPane(
                        vm = vm,
                        modifier = Modifier.fillMaxSize(),
                        onBack = onBack,
                        onGrantFolder = { folderPicker.launch(null) },
                    )
                }
                if (isRunning) {
                    HiddenPreviewHost(
                        session = previewSession,
                        onConsoleLog = vm::handleConsoleLog,
                    )
                }
            }
        }

        WorkspacePaneMode.PREVIEW_ONLY -> {
            var chatWeight by remember { mutableFloatStateOf(0.42f) }
            val chatOn = chatOpen && !fullscreen

            Column(
                Modifier.fillMaxSize().background(c.surfacePage)
                    .statusBarsPadding().navigationBarsPadding()
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!fullscreen) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = c.text)
                        }
                    }
                    Text(
                        project?.name ?: "Workspace",
                        style = MaterialTheme.typography.title,
                        color = c.text,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (folderUri == null) {
                        TextButton(onClick = { folderPicker.launch(null) }) { Text("Grant", color = c.text) }
                    }
                    if (previewSession != null) {
                        IconButton(onClick = { showConsole = !showConsole }) {
                            Icon(
                                Icons.Rounded.Terminal,
                                contentDescription = "Console",
                                tint = if (showConsole) c.text else c.textMuted,
                            )
                        }
                        IconButton(onClick = vm::refreshPreview) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = c.textMuted)
                        }
                        IconButton(onClick = vm::stopPreview) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Stop", tint = c.textMuted)
                        }
                    }
                    if (!fullscreen) {
                        IconButton(onClick = onToggleChat) {
                            Icon(
                                Icons.Rounded.ChatBubbleOutline,
                                contentDescription = "Chat",
                                tint = if (chatOpen) c.text else c.textMuted,
                            )
                        }
                        IconButton(onClick = onToggleFullscreen) {
                            Icon(Icons.Rounded.Fullscreen, contentDescription = "Fullscreen", tint = c.textMuted)
                        }
                    } else {
                        IconButton(onClick = onToggleFullscreen) {
                            Icon(Icons.Rounded.FullscreenExit, contentDescription = "Exit fullscreen", tint = c.text)
                        }
                    }
                }
                HorizontalDivider(color = c.border)

                Row(Modifier.fillMaxSize()) {
                    if (chatOn) {
                        Box(Modifier.weight(chatWeight).fillMaxHeight().background(c.surfacePage)) {
                            ChatPane(
                                vm = vm,
                                onGrantFolder = { folderPicker.launch(null) },
                            )
                        }
                        VerticalResizeHandle(
                            modifier = Modifier.fillMaxHeight().width(10.dp),
                            onDrag = { delta ->
                                chatWeight = (chatWeight + delta / 1000f).coerceIn(0.25f, 0.5f)
                            },
                        )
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
            WorkspaceScreen(
                projectId = projectId,
                threadId = threadId,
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
