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
