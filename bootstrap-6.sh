#!/usr/bin/env bash
set -euo pipefail

mkdir -p app/src/main/java/com/aisandbox/ui/{shell,preview,settings}

cat > app/src/main/java/com/aisandbox/ui/shell/AdaptiveShell.kt <<'EOF'
package com.aisandbox.ui.shell

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker

@Composable
fun rememberFoldingFeature(): FoldingFeature? {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() } ?: return null
    val tracker = remember(activity) { WindowInfoTracker.getOrCreate(activity) }
    val layoutInfo by tracker.windowLayoutInfo(activity).collectAsState(initial = null)
    return layoutInfo?.displayFeatures?.filterIsInstance<FoldingFeature>()?.firstOrNull()
}

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
fun AdaptiveShell(
    chatPane: @Composable () -> Unit,
    filesPane: @Composable () -> Unit,
    previewPane: @Composable () -> Unit,
) {
    val folding = rememberFoldingFeature()
    val widthDp = LocalConfiguration.current.screenWidthDp
    val isHalfOpened = folding?.state == FoldingFeature.State.HALF_OPENED
    val isHorizontal = folding?.orientation == FoldingFeature.Orientation.HORIZONTAL

    when {
        isHalfOpened && isHorizontal -> Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { previewPane() }
            HorizontalDivider(Modifier.padding(vertical = 2.dp))
            Row(Modifier.weight(1f)) {
                Box(Modifier.weight(1f)) { chatPane() }
                VerticalDivider(Modifier.padding(horizontal = 2.dp))
                Box(Modifier.weight(1f)) { filesPane() }
            }
        }
        isHalfOpened -> Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { chatPane() }
            VerticalDivider(Modifier.padding(horizontal = 2.dp))
            Column(Modifier.weight(1f)) {
                Box(Modifier.weight(1.5f)) { previewPane() }
                HorizontalDivider(Modifier.padding(vertical = 2.dp))
                Box(Modifier.weight(1f)) { filesPane() }
            }
        }
        widthDp >= 840 -> Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { chatPane() }
            VerticalDivider()
            Box(Modifier.weight(1f)) { filesPane() }
            VerticalDivider()
            Box(Modifier.weight(1.2f)) { previewPane() }
        }
        widthDp >= 600 -> TwoPane(chatPane, filesPane, previewPane)
        else -> SinglePane(chatPane, filesPane, previewPane)
    }
}

@Composable
private fun TwoPane(chat: @Composable () -> Unit, files: @Composable () -> Unit, preview: @Composable () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) { chat() }
        VerticalDivider()
        Column(Modifier.weight(1f)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Files") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Preview") })
            }
            Box(Modifier.fillMaxSize()) { if (tab == 0) files() else preview() }
        }
    }
}

@Composable
private fun SinglePane(chat: @Composable () -> Unit, files: @Composable () -> Unit, preview: @Composable () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (tab) { 0 -> chat(); 1 -> files(); 2 -> preview() }
        }
        NavigationBar {
            NavigationBarItem(selected = tab == 0, onClick = { tab = 0 },
                icon = { Text("C") }, label = { Text("Chat") })
            NavigationBarItem(selected = tab == 1, onClick = { tab = 1 },
                icon = { Text("F") }, label = { Text("Files") })
            NavigationBarItem(selected = tab == 2, onClick = { tab = 2 },
                icon = { Text("P") }, label = { Text("Preview") })
        }
    }
}
EOF

cat > app/src/main/java/com/aisandbox/ui/preview/PreviewPane.kt <<'EOF'
package com.aisandbox.ui.preview

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.aisandbox.preview.PreviewManager

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PreviewPane(
    session: PreviewManager.PreviewSession?,
    onConsoleLog: (String) -> Unit,
) {
    if (session == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No active preview")
        }
        return
    }

    var lastNonce by remember(session.projectId) { mutableIntStateOf(session.reloadNonce) }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                addJavascriptInterface(ConsoleBridge(onConsoleLog), "AiSandboxBridge")
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        view?.evaluateJavascript(CONSOLE_PATCH_JS, null)
                    }
                }
                loadUrl(session.url)
            }
        },
        update = { view ->
            if (session.reloadNonce != lastNonce) {
                lastNonce = session.reloadNonce
                view.loadUrl(session.url)
            }
        },
    )
}

private class ConsoleBridge(private val onLog: (String) -> Unit) {
    @JavascriptInterface fun log(msg: String) { onLog("[log] $msg") }
    @JavascriptInterface fun warn(msg: String) { onLog("[warn] $msg") }
    @JavascriptInterface fun error(msg: String) { onLog("[error] $msg") }
}

private const val CONSOLE_PATCH_JS = """
(function() {
  if (window.__aiSandboxPatched) return;
  window.__aiSandboxPatched = true;
  function fmt(args) {
    return Array.from(args).map(function(x) {
      try { return typeof x === 'object' ? JSON.stringify(x) : String(x); }
      catch (e) { return String(x); }
    }).join(' ');
  }
  const oLog = console.log, oWarn = console.warn, oErr = console.error;
  console.log   = function() { window.AiSandboxBridge.log(fmt(arguments));   oLog.apply(console, arguments); };
  console.warn  = function() { window.AiSandboxBridge.warn(fmt(arguments));  oWarn.apply(console, arguments); };
  console.error = function() { window.AiSandboxBridge.error(fmt(arguments)); oErr.apply(console, arguments); };
  window.addEventListener('error', function(e) {
    window.AiSandboxBridge.error('Uncaught: ' + e.message);
  });
  window.addEventListener('unhandledrejection', function(e) {
    window.AiSandboxBridge.error('Unhandled rejection: ' + (e.reason && e.reason.message || e.reason));
  });
})();
"""
EOF

cat > app/src/main/java/com/aisandbox/ui/projects/ProjectListScreen.kt <<'EOF'
package com.aisandbox.ui.projects

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectListScreen(
    vm: ProjectListViewModel,
    onOpenProject: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val projects by vm.items.collectAsState()
    var showDialog by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Homunculi") },
                actions = { IconButton(onClick = onOpenSettings) { Text("Settings") } },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showDialog = true },
                icon = { Text("+") },
                text = { Text("New project") },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(projects, key = { it.id }) { p ->
                Card(modifier = Modifier.fillMaxWidth().clickable { onOpenProject(p.id) }) {
                    Column(Modifier.padding(16.dp)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        if (p.folderUri == null) {
                            Text("No folder granted", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("New project") },
            text = {
                Column {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") })
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = instructions, onValueChange = { instructions = it },
                        label = { Text("Instructions (optional)") }, maxLines = 3,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) {
                        vm.create(name.trim(), instructions.trim()) { id ->
                            showDialog = false; name = ""; instructions = ""
                            onOpenProject(id)
                        }
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Cancel") } },
        )
    }
}
EOF

cat > app/src/main/java/com/aisandbox/ui/workspace/ChatPane.kt <<'EOF'
package com.aisandbox.ui.workspace

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aisandbox.data.db.MessageEntity

@Composable
fun ChatPane(vm: WorkspaceViewModel, modifier: Modifier = Modifier) {
    val messages by vm.messages.collectAsState()
    val isRunning by vm.isRunning.collectAsState()
    val pendingTool by vm.pendingTool.collectAsState()
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    Column(modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(messages, key = { it.id }) { msg -> MessageBubble(msg) }
            if (isRunning) {
                item {
                    Text(
                        pendingTool?.let { "running $it" } ?: "Thinking...",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
        }
        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Message agent...") },
                enabled = !isRunning,
                maxLines = 5,
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { if (input.isNotBlank()) { vm.send(input.trim()); input = "" } },
                enabled = input.isNotBlank() && !isRunning,
            ) { Text("Send") }
        }
    }
}

@Composable
private fun MessageBubble(msg: MessageEntity) {
    val isUser = msg.role == "user"
    val isTool = msg.role == "tool"
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = when {
                isUser -> MaterialTheme.colorScheme.primaryContainer
                isTool -> MaterialTheme.colorScheme.tertiaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.widthIn(max = 460.dp),
        ) {
            Column(Modifier.padding(10.dp)) {
                if (isTool) Text("tool", style = MaterialTheme.typography.labelSmall)
                Text(msg.content ?: "", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
EOF

cat > app/src/main/java/com/aisandbox/ui/workspace/FilesPane.kt <<'EOF'
package com.aisandbox.ui.workspace

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun FilesPane(vm: WorkspaceViewModel, modifier: Modifier = Modifier) {
    val project by vm.project.collectAsState()
    val scope = rememberCoroutineScope()
    var currentPath by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<String>>(emptyList()) }
    var editingPath by remember { mutableStateOf<String?>(null) }
    var editingContent by remember { mutableStateOf("") }
    val folderUri = project?.folderUri

    suspend fun refresh() {
        if (folderUri == null) { entries = emptyList(); return }
        entries = vm.listFiles(Uri.parse(folderUri), currentPath)
    }

    LaunchedEffect(currentPath, folderUri) { refresh() }

    if (folderUri == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No folder granted", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }

    if (editingPath != null) {
        Column(modifier.fillMaxSize().padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { editingPath = null }) { Text("back") }
                Text(editingPath!!, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Button(onClick = {
                    scope.launch {
                        vm.writeFile(Uri.parse(folderUri), editingPath!!, editingContent)
                        editingPath = null
                        refresh()
                    }
                }) { Text("Save") }
            }
            OutlinedTextField(
                value = editingContent,
                onValueChange = { editingContent = it },
                modifier = Modifier.fillMaxSize(),
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
            )
        }
    } else {
        Column(modifier.fillMaxSize()) {
            if (currentPath.isNotEmpty()) {
                TextButton(
                    onClick = { currentPath = currentPath.substringBeforeLast('/', "") },
                    modifier = Modifier.padding(4.dp),
                ) { Text("parent") }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(entries) { entry ->
                    val isDir = entry.endsWith("/")
                    val name = entry.trimEnd('/')
                    val childPath = if (currentPath.isEmpty()) name else "$currentPath/$name"
                    ListItem(
                        headlineContent = { Text(name) },
                        supportingContent = if (isDir) ({ Text("dir") }) else null,
                        modifier = Modifier.clickable {
                            if (isDir) currentPath = childPath
                            else scope.launch {
                                editingPath = childPath
                                editingContent = vm.readFile(Uri.parse(folderUri), childPath) ?: ""
                            }
                        },
                    )
                }
            }
        }
    }
}
EOF

cat > app/src/main/java/com/aisandbox/ui/workspace/WorkspaceScreen.kt <<'EOF'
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
    val error by vm.error.collectAsState()

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> if (uri != null) vm.setFolder(uri) }

    val folderUri = project?.folderUri

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(project?.name ?: "Workspace") },
                navigationIcon = { IconButton(onClick = onBack) { Text("back") } },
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
                filesPane = { FilesPane(vm) },
                previewPane = {
                    PreviewPane(session = previewSession, onConsoleLog = vm::handleConsoleLog)
                },
            )
        }
    }

    error?.let { msg ->
        AlertDialog(
            onDismissRequest = { vm.clearError() },
            title = { Text("Error") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { vm.clearError() }) { Text("OK") } },
        )
    }
}
EOF

cat > app/src/main/java/com/aisandbox/ui/settings/ProviderConfigScreen.kt <<'EOF'
package com.aisandbox.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aisandbox.data.db.AgentEntity
import com.aisandbox.data.db.ProviderConfigEntity
import com.aisandbox.di.AppContainer
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProviderConfigScreen(container: AppContainer, onBack: () -> Unit) {
    val providers by container.database.providerConfigDao().observeAll()
        .collectAsState(initial = emptyList())
    val agents by container.database.agentDao().observeAll()
        .collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var showDialog by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("https://openrouter.ai/api/v1") }
    var apiKey by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Text("back") } },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showDialog = true },
                icon = { Text("+") },
                text = { Text("Provider") },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { Text("Providers", style = MaterialTheme.typography.titleMedium) }
            items(providers, key = { it.id }) { p ->
                Card {
                    Column(Modifier.padding(12.dp)) {
                        Text(p.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(p.baseUrl, style = MaterialTheme.typography.bodySmall)
                        Text("Model: ${p.defaultModel}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "API key: ${if (container.credentialStore.has(p.apiKeyRef)) "set" else "missing"}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            item {
                Text("Agents", style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 16.dp))
            }
            items(agents, key = { it.id }) { a ->
                Card {
                    Column(Modifier.padding(12.dp)) {
                        Text(a.name + (if (a.isDefault) " (default)" else ""),
                            style = MaterialTheme.typography.titleMedium)
                        Text("Model: ${a.model}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Add provider") },
            text = {
                Column {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display name") })
                    OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Base URL") })
                    OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("API key") })
                    OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Default model") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank() && baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()) {
                        scope.launch {
                            val keyRef = "provider_${System.currentTimeMillis()}"
                            container.credentialStore.put(keyRef, apiKey)
                            val providerId = UUID.randomUUID().toString()
                            container.database.providerConfigDao().insert(ProviderConfigEntity(
                                id = providerId, displayName = name, providerType = "openai-compatible",
                                baseUrl = baseUrl.trimEnd('/'), apiKeyRef = keyRef, defaultModel = model,
                                extraHeadersJson = null, enabled = true,
                                createdAt = System.currentTimeMillis(),
                            ))
                            val hasDefault = container.database.agentDao().getDefault() != null
                            container.database.agentDao().insert(AgentEntity(
                                id = UUID.randomUUID().toString(),
                                name = "$name agent",
                                providerId = providerId, model = model,
                                systemPrompt = "You are a helpful coding assistant working in an Android IDE.",
                                temperature = null,
                                allowedCapabilitiesJson = """["project.files.read","project.files.write","project.files.delete","preview.control","preview.read","preferences.write"]""",
                                contextLimit = null, maxTurns = 20,
                                isDefault = !hasDefault,
                                createdAt = System.currentTimeMillis(),
                            ))
                            showDialog = false
                            name = ""; baseUrl = "https://openrouter.ai/api/v1"; apiKey = ""; model = ""
                        }
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Cancel") } },
        )
    }
}
EOF

cat > app/src/main/java/com/aisandbox/ui/AppNav.kt <<'EOF'
package com.aisandbox.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.aisandbox.di.AppContainer
import com.aisandbox.ui.projects.ProjectListScreen
import com.aisandbox.ui.projects.ProjectListViewModel
import com.aisandbox.ui.settings.ProviderConfigScreen
import com.aisandbox.ui.workspace.WorkspaceScreen

@Composable
fun AppNav(container: AppContainer) {
    val nav = rememberNavController()
    NavHost(nav, startDestination = "projects") {
        composable("projects") {
            val vm: ProjectListViewModel = viewModel(factory = object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    @Suppress("UNCHECKED_CAST")
                    return ProjectListViewModel(container.projectRepo) as T
                }
            })
            ProjectListScreen(
                vm = vm,
                onOpenProject = { nav.navigate("workspace/$it") },
                onOpenSettings = { nav.navigate("settings") },
            )
        }
        composable("workspace/{projectId}") { back ->
            val id = back.arguments?.getString("projectId") ?: return@composable
            WorkspaceScreen(projectId = id, onBack = { nav.popBackStack() }, container = container)
        }
        composable("settings") {
            ProviderConfigScreen(container = container, onBack = { nav.popBackStack() })
        }
    }
}
EOF

cat > app/src/main/java/com/aisandbox/MainActivity.kt <<'EOF'
package com.aisandbox

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.aisandbox.ui.AppNav

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as AiSandboxApp).container
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) { AppNav(container) }
            }
        }
    }
}
EOF

echo "bootstrap-6 complete."
