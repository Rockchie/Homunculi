package com.aisandbox.ui.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import design.forge.forgeColors

/* Every run snapshots the project folder first, so a bad turn can be undone.
   This lists those snapshots newest first with a Restore button each — the same
   full-screen-over-the-chat pattern as ThreadSheet and ArtifactOverlay, back
   arrow top-left and the system back gesture both close it. */
@Composable
fun CheckpointOverlay(
    vm: WorkspaceViewModel,
    onClose: () -> Unit,
) {
    val c = forgeColors
    val checkpoints by vm.checkpoints.collectAsState()
    var busyId by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { vm.loadCheckpoints() }

    Column(
        Modifier.fillMaxSize().background(c.surfacePage)
            .statusBarsPadding().navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back to chat", tint = c.text)
            }
            Text(
                "Checkpoints",
                style = MaterialTheme.typography.title,
                color = c.text,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            IconButton(onClick = { vm.loadCheckpoints() }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = c.textMuted)
            }
        }
        HorizontalDivider(color = c.border)

        notice?.let { msg ->
            Surface(
                color = c.surfaceSunken,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp),
            ) {
                Text(
                    msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.text,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (checkpoints.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp),
                ) {
                    Text("No checkpoints yet", style = MaterialTheme.typography.title, color = c.text)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "One is taken before each run.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textMuted,
                    )
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(checkpoints, key = { it.id }) { cp ->
                    Surface(
                        color = c.surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.History,
                                contentDescription = null,
                                tint = c.textMuted,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    cp.label.ifBlank { "Snapshot" },
                                    style = MaterialTheme.typography.title,
                                    color = c.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    ageLabel(cp.createdAt) + " · " + cp.fileCount + " files · " + sizeLabel(cp.totalBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (busyId == cp.id) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = c.primary,
                                )
                            } else {
                                TextButton(
                                    onClick = {
                                        busyId = cp.id
                                        notice = null
                                        vm.restoreCheckpoint(cp.id) { ok, message ->
                                            busyId = null
                                            notice = message ?: if (ok) "Restored" else "Restore failed"
                                        }
                                    },
                                    enabled = busyId == null,
                                ) { Text("Restore", color = c.text) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun ageLabel(at: Long): String {
    val minutes = ((System.currentTimeMillis() - at) / 60_000L).coerceAtLeast(0L)
    return when {
        minutes < 1L -> "just now"
        minutes < 60L -> "$minutes min ago"
        minutes < 1440L -> "${minutes / 60} h ago"
        else -> "${minutes / 1440} d ago"
    }
}

private fun sizeLabel(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "${bytes / 1024L} KB"
    else -> "$bytes B"
}
