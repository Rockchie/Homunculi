package com.aisandbox.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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

    var showProviderDialog by remember { mutableStateOf(false) }
    var showAgentDialog by remember { mutableStateOf(false) }
    var editingProvider by remember { mutableStateOf<ProviderConfigEntity?>(null) }
    var editingAgent by remember { mutableStateOf<AgentEntity?>(null) }
    var showPreferences by remember { mutableStateOf(false) }

    /* The master preferences editor needs the whole screen for a long document,
       so it replaces Settings instead of opening in a dialog. It handles its own
       back gesture while it is open. */
    if (showPreferences) {
        MasterPreferencesScreen(container) { showPreferences = false }
        return
    }

    /* Back gesture closes Settings instead of the app. The dialogs are separate
       windows, so they take back first while one is open. */
    BackHandler { onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Text("←") } },
            )
        },
        floatingActionButton = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExtendedFloatingActionButton(
                    onClick = {
                        editingAgent = null
                        showAgentDialog = true
                    },
                    icon = { Text("+") },
                    text = { Text("Agent") },
                )
                ExtendedFloatingActionButton(
                    onClick = {
                        editingProvider = null
                        showProviderDialog = true
                    },
                    icon = { Text("+") },
                    text = { Text("Provider") },
                )
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { showPreferences = true }
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Master preferences", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Standing instructions injected into every chat",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            item { Text("Providers", style = MaterialTheme.typography.titleMedium) }
            items(providers, key = { it.id }) { p ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        editingProvider = p
                        showProviderDialog = true
                    }
                ) {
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
                Text(
                    "Agents",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
            items(agents, key = { it.id }) { a ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        editingAgent = a
                        showAgentDialog = true
                    }
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            a.name + (if (a.isDefault) " (default)" else ""),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text("Model: ${a.model}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Max turns per batch: ${a.maxTurns} (up to 5 batches per run)",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }

    if (showProviderDialog) {
        val existing = editingProvider
        var name by remember(existing?.id) { mutableStateOf(existing?.displayName ?: "") }
        var baseUrl by remember(existing?.id) { mutableStateOf(existing?.baseUrl ?: "https://api.deepseek.com/v1") }
        var apiKey by remember(existing?.id) { mutableStateOf("") }
        var model by remember(existing?.id) { mutableStateOf(existing?.defaultModel ?: "deepseek-chat") }
        var type by remember(existing?.id) { mutableStateOf(existing?.providerType ?: "openai-compatible") }

        AlertDialog(
            onDismissRequest = { showProviderDialog = false },
            title = { Text(if (existing == null) "Add provider" else "Edit provider") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it },
                        label = { Text("Display name") }, singleLine = true,
                    )
                    OutlinedTextField(
                        value = baseUrl, onValueChange = { baseUrl = it },
                        label = { Text("Base URL") }, singleLine = true,
                    )
                    OutlinedTextField(
                        value = apiKey, onValueChange = { apiKey = it },
                        label = {
                            Text(
                                if (existing != null && container.credentialStore.has(existing.apiKeyRef))
                                    "API key (leave blank to keep)"
                                else "API key"
                            )
                        },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = model, onValueChange = { model = it },
                        label = { Text("Default model") },
                        supportingText = { Text("DeepSeek: deepseek-chat · OpenRouter: anthropic/claude-sonnet-4.5") },
                        singleLine = true,
                    )
                    Text(
                        "Provider type: $type",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank() &&
                        (existing != null || apiKey.isNotBlank())
                    ) {
                        scope.launch {
                            if (existing == null) {
                                val keyRef = "provider_${System.currentTimeMillis()}"
                                container.credentialStore.put(keyRef, apiKey)
                                val providerId = UUID.randomUUID().toString()
                                container.database.providerConfigDao().insert(
                                    ProviderConfigEntity(
                                        id = providerId,
                                        displayName = name.trim(),
                                        providerType = "openai-compatible",
                                        baseUrl = baseUrl.trim().trimEnd('/'),
                                        apiKeyRef = keyRef,
                                        defaultModel = model.trim(),
                                        extraHeadersJson = null,
                                        enabled = true,
                                        createdAt = System.currentTimeMillis(),
                                    )
                                )
                                val hasDefault = container.database.agentDao().getDefault() != null
                                container.database.agentDao().insert(
                                    AgentEntity(
                                        id = UUID.randomUUID().toString(),
                                        name = "${name.trim()} agent",
                                        providerId = providerId,
                                        model = model.trim(),
                                        systemPrompt = "You are a helpful coding assistant working in an Android IDE.",
                                        temperature = null,
                                        allowedCapabilitiesJson = """["project.files.read","project.files.write","project.files.delete","preview.control","preview.read","preferences.write","module.read","module.write"]""",
                                        contextLimit = null,
                                        maxTurns = 80,
                                        isDefault = !hasDefault,
                                        createdAt = System.currentTimeMillis(),
                                    )
                                )
                            } else {
                                if (apiKey.isNotBlank()) {
                                    container.credentialStore.put(existing.apiKeyRef, apiKey)
                                }
                                container.database.providerConfigDao().insert(
                                    existing.copy(
                                        displayName = name.trim(),
                                        baseUrl = baseUrl.trim().trimEnd('/'),
                                        defaultModel = model.trim(),
                                    )
                                )
                            }
                            showProviderDialog = false
                        }
                    }
                }) { Text(if (existing == null) "Add" else "Save") }
            },
            dismissButton = {
                Row {
                    if (existing != null) {
                        TextButton(onClick = {
                            scope.launch {
                                container.database.providerConfigDao().delete(existing)
                                container.credentialStore.delete(existing.apiKeyRef)
                                showProviderDialog = false
                            }
                        }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                    TextButton(onClick = { showProviderDialog = false }) { Text("Cancel") }
                }
            },
        )
    }

    if (showAgentDialog) {
        val existing = editingAgent
        var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
        var model by remember(existing?.id) { mutableStateOf(existing?.model ?: "deepseek-chat") }
        var systemPrompt by remember(existing?.id) {
            mutableStateOf(existing?.systemPrompt ?: "You are a helpful coding assistant working in an Android IDE.")
        }
        var maxTurns by remember(existing?.id) { mutableStateOf((existing?.maxTurns ?: 80).toString()) }
        var isDefault by remember(existing?.id) { mutableStateOf(existing?.isDefault ?: false) }
        var providerIndex by remember(existing?.id) {
            mutableIntStateOf(
                providers.indexOfFirst { it.id == existing?.providerId }.coerceAtLeast(0)
            )
        }

        AlertDialog(
            onDismissRequest = { showAgentDialog = false },
            title = { Text(if (existing == null) "Add agent" else "Edit agent") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (providers.isEmpty()) {
                        Text("Add a provider first.")
                    } else {
                        Text("Provider: ${providers[providerIndex].displayName}",
                            style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                providerIndex = (providerIndex - 1 + providers.size) % providers.size
                            }) { Text("◀") }
                            TextButton(onClick = {
                                providerIndex = (providerIndex + 1) % providers.size
                            }) { Text("▶") }
                        }
                    }
                    OutlinedTextField(
                        value = name, onValueChange = { name = it },
                        label = { Text("Name") }, singleLine = true,
                    )
                    OutlinedTextField(
                        value = model, onValueChange = { model = it },
                        label = { Text("Model") },
                        supportingText = { Text("deepseek-chat · deepseek-reasoner") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = systemPrompt, onValueChange = { systemPrompt = it },
                        label = { Text("System prompt") }, maxLines = 4,
                    )
                    OutlinedTextField(
                        value = maxTurns,
                        onValueChange = { maxTurns = it.filter { c -> c.isDigit() } },
                        label = { Text("Max turns per batch") },
                        supportingText = { Text("Auto-continues up to 5 batches (max 5× turns)") },
                        singleLine = true,
                    )
                    Row {
                        Checkbox(checked = isDefault, onCheckedChange = { isDefault = it })
                        Text("Default agent", modifier = Modifier.padding(top = 12.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = providers.isNotEmpty() && name.isNotBlank() && model.isNotBlank(),
                    onClick = {
                        scope.launch {
                            val chosenProvider = providers[providerIndex]
                            val turns = maxTurns.toIntOrNull()?.coerceIn(1, 500) ?: 80
                            if (isDefault) {
                                val snapshot = agents
                                snapshot.forEach { a ->
                                    if (a.isDefault) container.database.agentDao().insert(a.copy(isDefault = false))
                                }
                            }
                            if (existing == null) {
                                container.database.agentDao().insert(
                                    AgentEntity(
                                        id = UUID.randomUUID().toString(),
                                        name = name.trim(),
                                        providerId = chosenProvider.id,
                                        model = model.trim(),
                                        systemPrompt = systemPrompt,
                                        temperature = null,
                                        allowedCapabilitiesJson = """["project.files.read","project.files.write","project.files.delete","preview.control","preview.read","preferences.write","module.read","module.write"]""",
                                        contextLimit = null,
                                        maxTurns = turns,
                                        isDefault = isDefault || container.database.agentDao().getDefault() == null,
                                        createdAt = System.currentTimeMillis(),
                                    )
                                )
                            } else {
                                container.database.agentDao().insert(
                                    existing.copy(
                                        name = name.trim(),
                                        providerId = chosenProvider.id,
                                        model = model.trim(),
                                        systemPrompt = systemPrompt,
                                        maxTurns = turns,
                                        isDefault = isDefault || existing.isDefault,
                                    )
                                )
                            }
                            showAgentDialog = false
                        }
                    }
                ) { Text(if (existing == null) "Add" else "Save") }
            },
            dismissButton = {
                Row {
                    if (existing != null) {
                        TextButton(onClick = {
                            scope.launch {
                                container.database.agentDao().delete(existing)
                                showAgentDialog = false
                            }
                        }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                    TextButton(onClick = { showAgentDialog = false }) { Text("Cancel") }
                }
            },
        )
    }
}
