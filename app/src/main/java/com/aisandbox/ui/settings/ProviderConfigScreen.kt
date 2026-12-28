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
