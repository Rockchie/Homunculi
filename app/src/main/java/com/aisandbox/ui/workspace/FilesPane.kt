package com.aisandbox.ui.workspace

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun FilesPane(
    vm: WorkspaceViewModel,
    onGrantFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val project by vm.project.collectAsState()
    val refreshTick by vm.refreshTick.collectAsState()
    val scope = rememberCoroutineScope()

    var currentPath by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var editingPath by remember { mutableStateOf<String?>(null) }
    var editingContent by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    val folderUri = project?.folderUri
    val folderLabel = remember(folderUri) {
        folderUri?.let { Uri.parse(it).lastPathSegment?.substringAfterLast(':') ?: "Project folder" }
            ?: "No folder"
    }

    suspend fun refresh() {
        val uri = folderUri ?: return
        loading = true
        loadError = null
        try {
            entries = vm.listFiles(Uri.parse(uri), currentPath)
        } catch (t: Throwable) {
            loadError = t.message ?: "Failed to list files"
            entries = emptyList()
        } finally {
            loading = false
        }
    }

    LaunchedEffect(currentPath, folderUri, refreshTick) { refresh() }

    Column(modifier.fillMaxSize()) {
        PaneHeader(
            title = "Files",
            subtitle = if (folderUri == null) folderLabel else "$folderLabel / ${currentPath.ifEmpty { "root" }}",
            actions = {
                if (folderUri != null) {
                    TextButton(onClick = { scope.launch { refresh() } }) { Text("↻") }
                }
            },
        )
        HorizontalDivider()

        if (folderUri == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp),
                ) {
                    Text("No folder granted", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Grant a folder so the agent can read and write project files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onGrantFolder) { Text("Grant folder") }
                }
            }
            return@Column
        }

        val editing = editingPath
        if (editing != null) {
            Column(Modifier.fillMaxSize().padding(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { editingPath = null }) { Text("← back") }
                    Text(
                        editing,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                saving = true
                                val ok = vm.writeFile(Uri.parse(folderUri), editing, editingContent)
                                saving = false
                                if (ok) {
                                    editingPath = null
                                    refresh()
                                } else {
                                    loadError = "Save failed"
                                }
                            }
                        },
                        enabled = !saving,
                    ) { Text(if (saving) "Saving…" else "Save") }
                }
                OutlinedTextField(
                    value = editingContent,
                    onValueChange = { editingContent = it },
                    modifier = Modifier.fillMaxSize(),
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                )
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                if (loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                loadError?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(8.dp),
                    )
                }
                if (currentPath.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            currentPath = currentPath.substringBeforeLast('/', "")
                        },
                        modifier = Modifier.padding(horizontal = 8.dp),
                    ) { Text("↑ parent") }
                }

                if (entries.isEmpty() && !loading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp),
                        ) {
                            Text("Folder is empty", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Ask the agent to write files, or tap ↻ to refresh.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                                    .clickable {
                                        if (isDir) {
                                            currentPath = childPath
                                        } else {
                                            scope.launch {
                                                editingPath = childPath
                                                editingContent = vm.readFile(Uri.parse(folderUri), childPath) ?: ""
                                            }
                                        }
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            ) {
                                Row(
                                    Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        if (isDir) "▸" else "•",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isDir) {
                                        Text(
                                            "dir",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
}
