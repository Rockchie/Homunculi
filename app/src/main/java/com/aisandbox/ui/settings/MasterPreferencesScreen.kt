package com.aisandbox.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aisandbox.data.db.UserPreferenceEntity
import com.aisandbox.di.AppContainer
import kotlinx.coroutines.launch

/* The master preferences document is ONE user_preferences row. It is rendered as
   its own section of every chat's system prompt, so it is edited here as a whole
   document instead of as a list of key/value rows. */
const val MASTER_PREFERENCES_KEY = "master_preferences"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MasterPreferencesScreen(container: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        text = container.database.userPreferenceDao().getValue(MASTER_PREFERENCES_KEY) ?: ""
        loaded = true
    }

    BackHandler { onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Master preferences") },
                navigationIcon = { IconButton(onClick = onBack) { Text("←") } },
                actions = {
                    TextButton(
                        enabled = loaded,
                        onClick = {
                            scope.launch {
                                container.database.userPreferenceDao().upsert(
                                    UserPreferenceEntity(
                                        MASTER_PREFERENCES_KEY,
                                        text,
                                        System.currentTimeMillis(),
                                    )
                                )
                                saved = true
                            }
                        },
                    ) { Text("Save") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Standing instructions injected into every chat's system prompt. The agent may only change this after you agree to it.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    saved = false
                },
                modifier = Modifier.fillMaxWidth().weight(1f),
                label = { Text("What the user wants from you") },
                placeholder = { Text("e.g.\n- Prefer small, focused commits\n- Explain trade-offs before refactoring") },
                supportingText = { Text(if (saved) "Saved" else "${text.length} characters") },
            )
        }
    }
}
