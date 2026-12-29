package com.aisandbox.ui.artifacts

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aisandbox.data.db.ProjectEntity
import com.aisandbox.di.AppContainer
import com.aisandbox.fs.FileEntry
import com.aisandbox.ui.workspace.WorkspacePaneMode
import com.aisandbox.ui.workspace.WorkspaceScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

data class ArtifactItem(
    val entry: FileEntry,
    val kind: String,
    val category: String,
    val displayName: String,
    val sizeLabel: String,
    val isHtml: Boolean,
)

private val SKIP_DIRS = setOf("node_modules", ".git", ".idea", "__MACOSX")

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> String.format(Locale.US, "%.0f kB", bytes / 1024.0)
    bytes > 0 -> "$bytes B"
    else -> "—"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtifactsScreen(
    project: ProjectEntity,
    container: AppContainer,
) {
    var items by remember { mutableStateOf<List<ArtifactItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var openHtmlPath by remember { mutableStateOf<String?>(null) }
    var pendingDownloadPath by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destUri ->
        val src = pendingDownloadPath
        pendingDownloadPath = null
        if (destUri != null && src != null) {
            val folderUri = project.folderUri
            if (folderUri != null) {
                scope.launch {
                    val ok = container.safBroker.exportFile(Uri.parse(folderUri), src, destUri)
                    statusMsg = if (ok) "Saved to device" else "Save failed"
                }
            }
        }
    }

    LaunchedEffect(project.id, project.folderUri) {
        loading = true
        val folder = project.folderUri
        items = if (folder == null) emptyList() else scanArtifacts(container, Uri.parse(folder))
        loading = false
    }

    if (openHtmlPath != null) {
        Box(Modifier.fillMaxSize()) {
            WorkspaceScreen(
                projectId = project.id,
                onBack = { openHtmlPath = null },
                container = container,
                paneMode = WorkspacePaneMode.PREVIEW_ONLY,
                chatOpen = false,
                onToggleChat = {},
                onToggleFullscreen = {},
                fullscreen = false,
            )
        }
        return
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Artifacts — ${project.name}",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = {
                scope.launch {
                    loading = true
                    items = project.folderUri?.let { scanArtifacts(container, Uri.parse(it)) } ?: emptyList()
                    loading = false
                }
            }) { Text("↻") }
        }
        HorizontalDivider()

        statusMsg?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        when {
            project.folderUri == null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Grant a folder first", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            items.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No artifacts yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Built HTML pages and ZIPs will appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(items, key = { it.entry.relativePath }) { item ->
                        ArtifactCard(
                            item = item,
                            onOpenHtml = { openHtmlPath = item.entry.relativePath },
                            onSave = {
                                pendingDownloadPath = item.entry.relativePath
                                saveLauncher.launch(item.entry.name)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtifactCard(
    item: ArtifactItem,
    onOpenHtml: () -> Unit,
    onSave: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().then(
            if (item.isHtml) Modifier.clickable { onOpenHtml() } else Modifier
        ),
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = when (item.kind) {
                    "HTML" -> MaterialTheme.colorScheme.tertiaryContainer
                    "ZIP" -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        when (item.kind) {
                            "HTML" -> "🌐"
                            "ZIP" -> "🗜"
                            else -> "📄"
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${item.category} · ${item.kind} · ${item.sizeLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.entry.relativePath.contains('/')) {
                    Text(
                        item.entry.relativePath,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                if (item.isHtml) {
                    TextButton(onClick = onOpenHtml) { Text("Open") }
                }
                TextButton(onClick = onSave) { Text("Save") }
            }
        }
    }
}

private suspend fun scanArtifacts(container: AppContainer, folderUri: Uri): List<ArtifactItem> =
    withContext(Dispatchers.IO) {
        val all = mutableListOf<FileEntry>()
        suspend fun walk(path: String, depth: Int) {
            if (depth > 4) return
            val entries = try { container.safBroker.listFilesDetailed(folderUri, path) } catch (_: Throwable) { emptyList() }
            for (e in entries) {
                if (e.isDirectory) {
                    if (e.name.lowercase() in SKIP_DIRS) continue
                    walk(e.relativePath, depth + 1)
                } else {
                    all += e
                }
            }
        }
        walk("", 0)

        val allowed = setOf("html", "htm", "zip")
        all.filter { e ->
            val ext = e.name.substringAfterLast('.', "").lowercase()
            ext in allowed
        }
            .sortedWith(
                compareByDescending<FileEntry> { it.lastModified }
                    .thenByDescending { it.sizeBytes }
            )
            .take(60)
            .map { e ->
                val ext = e.name.substringAfterLast('.', "").lowercase()
                val kind = when (ext) {
                    "htm" -> "HTML"
                    else -> ext.uppercase(Locale.US)
                }
                val category = when (ext) {
                    "html", "htm" -> "Code"
                    "zip" -> "Archive"
                    else -> "File"
                }
                val displayName = if (ext == "html" || ext == "htm") e.name.removeSuffix(".$ext") else e.name
                ArtifactItem(
                    entry = e,
                    kind = kind,
                    category = category,
                    displayName = displayName,
                    sizeLabel = formatSize(e.sizeBytes),
                    isHtml = ext == "html" || ext == "htm",
                )
            }
    }
