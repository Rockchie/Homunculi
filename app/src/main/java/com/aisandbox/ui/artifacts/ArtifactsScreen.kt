package com.aisandbox.ui.artifacts

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aisandbox.artifacts.ArtifactRecord
import com.aisandbox.artifacts.ArtifactStore
import com.aisandbox.data.db.ProjectEntity
import com.aisandbox.di.AppContainer
import com.aisandbox.fs.FileEntry
import com.aisandbox.ui.workspace.WorkspacePaneMode
import com.aisandbox.ui.workspace.WorkspaceScreen
import design.forge.forgeColors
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
    /* The agent's one-line note from core.register_artifact. Only registered
       items have one; a guessed file leaves it blank. */
    val note: String = "",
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
    onBack: (() -> Unit)? = null,
) {
    val c = forgeColors
    /* The agent decides what is an artifact. The folder scan below only fills in
       what it never registered, so nothing built before this existed is lost. */
    val artifactStore = remember(container) { ArtifactStore(container.appContext) }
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
        items = if (folder == null) {
            emptyList()
        } else {
            scanArtifacts(container, Uri.parse(folder), artifactStore.list(project.id))
        }
        loading = false
    }

    if (openHtmlPath != null) {
        // Back gesture returns to the artifact list, not out of the app.
        BackHandler { openHtmlPath = null }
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
                initialEntry = openHtmlPath,
            )
        }
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.surfacePage)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = c.text)
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(
                    "Artifacts",
                    style = MaterialTheme.typography.title,
                    color = c.text,
                )
                Text(
                    project.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = {
                scope.launch {
                    loading = true
                    items = project.folderUri?.let { uri ->
                        scanArtifacts(container, Uri.parse(uri), artifactStore.list(project.id))
                    } ?: emptyList()
                    loading = false
                }
            }) { Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = c.textMuted) }
        }
        HorizontalDivider(color = c.border)

        statusMsg?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = c.textMuted,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        when {
            project.folderUri == null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Grant a folder first", color = c.textMuted)
                }
            }
            loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.text)
                }
            }
            items.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No artifacts yet", style = MaterialTheme.typography.title, color = c.text)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "What the agent registers will appear here, along with any HTML pages and ZIPs it built.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textMuted,
                        )
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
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
    val c = forgeColors
    Surface(
        modifier = Modifier.fillMaxWidth().then(
            if (item.isHtml) Modifier.clickable { onOpenHtml() } else Modifier
        ),
        shape = RoundedCornerShape(20.dp),
        color = c.surface,
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(46.dp)
                    .background(c.surfaceSunken, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    when (item.kind.lowercase()) {
                        "html", "htm", "page", "demo", "game" -> Icons.Rounded.Web
                        "zip" -> Icons.Rounded.FolderZip
                        "photo" -> Icons.Rounded.Image
                        "video" -> Icons.Rounded.PlayArrow
                        "audio" -> Icons.Rounded.MusicNote
                        else -> Icons.Rounded.Description
                    },
                    contentDescription = null,
                    tint = c.textMuted,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.displayName,
                    style = MaterialTheme.typography.title,
                    color = c.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${item.category} · ${item.kind} · ${item.sizeLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.entry.relativePath.contains('/')) {
                    Text(
                        item.entry.relativePath,
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                /* The one-line note the agent attached when it registered this
                   artifact — the reason it thinks the item is worth a look. */
                if (item.note.isNotBlank()) {
                    Text(
                        item.note,
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                if (item.isHtml) {
                    TextButton(onClick = onOpenHtml) { Text("Open", color = c.text) }
                }
                TextButton(onClick = onSave) { Text("Save", color = c.textMuted) }
            }
        }
    }
}

private suspend fun scanArtifacts(
    container: AppContainer,
    folderUri: Uri,
    registered: List<ArtifactRecord> = emptyList(),
): List<ArtifactItem> =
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
        val byPath = all.associateBy { it.relativePath }

        /* What the agent registered comes first and carries its own kind and
           title. A registered path that no longer exists still shows, so a
           broken build is visible instead of silently missing. */
        val agentItems = registered.reversed().map { rec ->
            val entry = byPath[rec.path] ?: FileEntry(
                name = rec.path.substringAfterLast('/'),
                isDirectory = false,
                sizeBytes = 0L,
                relativePath = rec.path,
                lastModified = 0L,
            )
            val ext = entry.name.substringAfterLast('.', "").lowercase()
            val isHtml = ext == "html" || ext == "htm"
            ArtifactItem(
                entry = entry,
                kind = rec.kind.ifBlank { "other" },
                category = "artefact",
                displayName = rec.title.ifBlank {
                    if (isHtml) entry.name.removeSuffix(".$ext") else entry.name
                },
                sizeLabel = if (entry.sizeBytes > 0) formatSize(entry.sizeBytes) else "—",
                isHtml = isHtml,
                note = rec.note,
            )
        }
        val taken = agentItems.map { it.entry.relativePath }.toSet()

        /* Fallback for anything the agent never registered: still guessed from
           the extension, as before. */
        val allowed = setOf("html", "htm", "zip")
        val scanned = all.filter { e ->
            val ext = e.name.substringAfterLast('.', "").lowercase()
            ext in allowed && e.relativePath !in taken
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
        agentItems + scanned
    }
